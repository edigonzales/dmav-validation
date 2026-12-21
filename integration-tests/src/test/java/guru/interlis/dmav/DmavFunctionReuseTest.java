package guru.interlis.dmav;

import guru.interlis.execution.CancellationToken;
import guru.interlis.model.CompiledSchema;
import guru.interlis.model.FunctionCallExpression;
import guru.interlis.model.QualifiedName;
import guru.interlis.model.SymbolRef;
import guru.interlis.transfer.TransferPlanner;
import guru.interlis.transfer.TransferPlanningResult;
import guru.interlis.transfer.TransferValue;
import guru.interlis.validation.*;
import guru.interlis.dmav.topology.DmavTopologyFunctions;
import guru.interlis.validation.functions.ObjectPoolFunctions;
import guru.interlis.validation.jts.JtsGeometryEngine;
import guru.interlis.xtf24.Xtf24Reader;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class DmavFunctionReuseTest {
    private static final Path DATA = Models.DATA;
    private static final CancellationToken TOKEN = CancellationToken.none();

    @Test
    void sharesSelectionsAcrossBothViewsAndDiscardsThemBetweenSessions() throws Exception {
        var points = DATA.resolve("FixpunkteKategorie3.xtf");
        var zones = DATA.resolve("Toleranzstufen.xtf");
        var validation = "DMAV_FixpunkteKategorie3_Validierung_V1_1";
        var schema = Models.compile(validation);
        var primary = schema.queries().findQualifiedName(QualifiedName.of("DMAV_FixpunkteAVKategorie3_V1_1"));
        var roots = new ArrayList<>(primary);
        roots.addAll(schema.queries().findQualifiedName(QualifiedName.of("DMAV_Toleranzstufen_V1_1")));
        var transfer = assertInstanceOf(TransferPlanningResult.Ready.class,
                TransferPlanner.plan(schema, TransferPlanner.Names.ORIGINAL, roots)).plan();
        var registry = new FunctionRegistry(schema);
        new ObjectPoolFunctions().register(registry);
        new DmavTopologyFunctions().register(registry);
        var calls = new HashMap<String, Integer>();
        var functions = new HashMap<SymbolRef, FunctionBinding>();
        registry.bindings().functions().forEach((ref, binding) -> {
            var name = binding.signature().name().value();
            var provider = binding.implementation();
            functions.put(ref, new FunctionBinding(binding.signature(), "observed", "1", new ValidationFunction() {
                @Override public boolean requiresDataset() { return provider.requiresDataset(); }
                @Override public boolean deterministic() { return provider.deterministic(); }
                @Override public ValidationFunction prepare(CompiledSchema schema, FunctionCallExpression call) {
                    var prepared = provider.prepare(schema, call);
                    return (args, context, token) -> {
                        calls.merge(name, 1, Integer::sum);
                        return prepared.evaluate(args, context, token);
                    };
                }
                @Override public TransferValue evaluate(List<TransferValue> args, FunctionContext ctx, CancellationToken t) {
                    return fail("Not prepared");
                }
            }));
        });
        var engine = new CountingEngine();
        var bindings = new RuntimeBindings(Map.of(), functions).withGeometry(engine);
        var plan = assertInstanceOf(ValidationPlanningResult.Ready.class, ValidationPlanner.plan(transfer,
                ValidationProfile.DATASET, bindings, primary,
                schema.queries().findQualifiedName(QualifiedName.of(validation)))).plan();
        for (var separate : List.of(true, false)) {
            calls.clear();
            engine.sizes.clear();
            engine.lookups = 0;
            var reference = Files.readString(zones);
            if (!separate) reference = reference.replace(">TS2<", ">TS3<").replace(">TS4<", ">TS3<");
            try (var storage = new InMemoryValidationStorage();
                 var session = DatasetValidator.session(plan, DatasetOptions.defaults(), storage);
                 var data = new Xtf24Reader(transfer, Files.newInputStream(points));
                 var areas = new Xtf24Reader(transfer, new ByteArrayInputStream(reference.getBytes(java.nio.charset.StandardCharsets.UTF_8)))) {
                session.readInput(new InputDescriptor(new InputId("points"), InputRole.PRIMARY), data, TOKEN);
                session.readInput(new InputDescriptor(new InputId("zones"), InputRole.REFERENCE), areas, TOKEN);
                var report = session.finish(TOKEN);
                assertEquals(0, report.detectedViolations());
                assertEquals(1150, report.coverage().constraints().stream()
                        .filter(row -> plan.declarationName(row.constraint()).last().matches("CH03(12|14|36|38).*"))
                        .filter(row -> row.status() == ValidationCoverage.ConstraintStatus.CHECKED)
                        .mapToLong(ValidationCoverage.ConstraintCount::occurrences).sum());
                assertEquals(Map.of("allObjects", 1, "filter", 5, "isInside", 1150), calls);
                assertEquals(separate ? List.of(3, 5, 3) : List.of(11), engine.sizes);
                assertEquals(115 * engine.sizes.size(), engine.lookups);
            }
        }
    }

    private static final class CountingEngine implements GeometryEngine {
        final List<Integer> sizes = new ArrayList<>();
        int lookups;
        final GeometryEngine delegate = JtsGeometryEngine.standard();

        @Override public Optional<SurfaceIndex> prepareSurfaces(List<Input> surfaces, Runnable checkpoint) {
            sizes.add(surfaces.size());
            return delegate.prepareSurfaces(surfaces, checkpoint).map(index -> (point, tolerance, visit) -> {
                lookups++;
                assertEquals(0, new java.math.BigDecimal("0.0000005").compareTo(tolerance),
                        "The model specifies a 1 mm point grid irrespective of the XTF spelling");
                return index.covers(point, tolerance, visit);
            });
        }

        @Override public Check checkValue(Input value, Control control) { return delegate.checkValue(value, control); }
        @Override public Measurement measure(Measure operation, Input value, Control control) {
            return delegate.measure(operation, value, control);
        }
        @Override public Check checkCoverage(Source source, CoveragePurpose purpose, Control control) {
            return delegate.checkCoverage(source, purpose, control);
        }
    }
}
