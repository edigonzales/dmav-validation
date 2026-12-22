package guru.interlis.dmav;

import guru.interlis.dmav.topology.DmavTopologyFunctions;
import guru.interlis.execution.CancellationToken;
import guru.interlis.model.*;
import guru.interlis.transfer.*;
import guru.interlis.validation.*;
import guru.interlis.validation.functions.*;
import guru.interlis.validation.host.TransferModels;
import guru.interlis.validation.jts.JtsGeometryEngine;
import guru.interlis.xtf24.Xtf24Reader;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static guru.interlis.dmav.Models.*;
import static org.junit.jupiter.api.Assertions.*;

class ParcelTest {
    private static final String CHECKS = "DMAV_Grundstuecke_Validierung_V1_1";
    private static final String MODEL = "DMAV_Grundstuecke_V1_1";
    private static final CancellationToken TOKEN = CancellationToken.none();

    @Test void keepsTheOfficialRulesAndIsolatesTheProjectionDeclaration() throws Exception {
        Models.compile(ORIGINAL, List.of(CHECKS));
        for (var profile : List.of(STRICT, HOME.resolve("models/strict-gwr"))) {
            assertEquals(-1, Files.mismatch(ORIGINAL.resolve(CHECKS + ".ili"), profile.resolve(CHECKS + ".ili")));
            assertEquals(-1, Files.mismatch(HOME.resolve("models/local/Elements_V1_0.ili"),
                    profile.resolve("Elements_V1_0.ili")));
        }
        assertEquals(-1, Files.mismatch(HOME.resolve("models/upstream/ilitools/Elements_V1_0.ili"),
                ORIGINAL.resolve("Elements_V1_0.ili")));
        assertEquals(List.of(CHECKS), Models.profile("strict-gwr").validationModels(List.of(MODEL)));
    }

    @Test void sharesProjectionsAndIndexesButNeverTheSumOrAnEarlierPopulation() throws Exception {
        var schema = Models.compile(CHECKS);
        var roots = TransferModels.withReferences(schema, List.of(MODEL));
        var transfer = assertInstanceOf(TransferPlanningResult.Ready.class,
                TransferPlanner.plan(schema, TransferPlanner.Names.ORIGINAL, roots)).plan();
        var sizes = new ArrayList<Integer>();
        var registry = new FunctionRegistry(schema);
        new ObjectPoolFunctions().register(registry);
        new ElementsFunctions().register(registry);
        new MathFunctions().register(registry);
        new TextFunctions().register(registry);
        new DmavTopologyFunctions(sizes::add).register(registry);
        var calls = new HashMap<String, Integer>();
        var functions = new HashMap<>(registry.bindings().functions());
        functions.replaceAll((ref, binding) -> {
            String name = binding.signature().name().value();
            if (!Set.of("allObjects", "filter", "sum", "concat", "valuesOfPathAnyStructure").contains(name)) return binding;
            return new FunctionBinding(binding.signature(), "counter", "1", new Counted(binding.implementation(), name, calls));
        });
        var runtime = new RuntimeBindings(Map.of(), functions).withGeometry(JtsGeometryEngine.standard());
        var plan = assertInstanceOf(ValidationPlanningResult.Ready.class,
                ValidationPlanner.plan(transfer, ValidationProfile.DATASET, runtime,
                        schema.queries().findQualifiedName(QualifiedName.of(MODEL)), schema.rootModels())).plan();
        for (boolean supplement : List.of(true, false)) {
            sizes.clear();
            calls.clear();
            try (var storage = new InMemoryValidationStorage();
                 var session = DatasetValidator.session(plan, DatasetOptions.defaults(), storage)) {
                var files = new ArrayList<>(List.of(DATA.resolve("../references/dmav/Grundstuecke.xtf"),
                        DATA.resolve("FixpunkteKategorie3.xtf")));
                if (supplement) files.add(DATA.resolve("../references/synthetic/Testfixpunkte.xtf"));
                for (Path file : files) {
                    var role = file.equals(files.getFirst()) ? InputRole.PRIMARY : InputRole.REFERENCE;
                    try (var reader = new Xtf24Reader(transfer, Files.newInputStream(file))) {
                        session.readInput(new InputDescriptor(new InputId(file.getFileName().toString()), role), reader, TOKEN);
                    }
                }
                var result = session.finish(TOKEN);
                assertEquals(0, result.detectedDiagnostics(), () -> result.examples().toString());
                var status = supplement ? ValidationCoverage.ConstraintStatus.CHECKED
                        : ValidationCoverage.ConstraintStatus.MISSING_RUNTIME_CONTEXT;
                assertTrue(result.coverage().constraints().stream().anyMatch(row ->
                        plan.declarationName(row.constraint()).last().equals("CH087351")
                                && row.status() == status && row.occurrences() == 12));
                assertEquals(supplement ? List.of(9747, 9749) : List.of(9747), sizes.stream().sorted().toList());
                assertEquals(4404, calls.get("sum"));
                assertEquals(supplement ? 4 : 2, calls.get("valuesOfPathAnyStructure"));
                assertEquals(supplement ? 3 : 1, calls.get("concat"));
                assertEquals(supplement ? 1 : 0, calls.getOrDefault("filter", 0));
                assertEquals(supplement ? 4 : 3, calls.get("allObjects"));
            }
        }
    }

    @Test void innerRingVerticesAlsoRequireSurveyPoints(@org.junit.jupiter.api.io.TempDir Path temp) throws Exception {
        var dir = HOME.resolve("testsuite/cases/Grundstuecke/CH086951");
        var data = Files.readString(dir.resolve("valid.xtf")).replace("</g:exterior>", """
                </g:exterior>
                <g:interior><g:polyline>
                  <g:coord><g:c1>2600000.2</g:c1><g:c2>1200000.2</g:c2></g:coord>
                  <g:coord><g:c1>2600000.2</g:c1><g:c2>1200000.6</g:c2></g:coord>
                  <g:coord><g:c1>2600000.6</g:c1><g:c2>1200000.2</g:c2></g:coord>
                  <g:coord><g:c1>2600000.2</g:c1><g:c2>1200000.2</g:c2></g:coord>
                </g:polyline></g:interior>
                """);
        var file = Files.writeString(temp.resolve("hole.xtf"), data);
        var report = Validator.dmav(0, List.of("--refmapping", dir.resolve("mapping.xtf").toString(), file.toString()));
        assertEquals(1, report.getAsJsonArray("diagnostics").size());
        var issue = report.getAsJsonArray("diagnostics").get(0).getAsJsonObject();
        assertEquals("CH086951", issue.getAsJsonObject("ruleLocation").get("declaration").getAsString());
        assertEquals("WARNING", issue.get("severity").getAsString());
    }

    @Test void leadingZeroAfterCountryCodeIsAllowedByThePublishedRule(@org.junit.jupiter.api.io.TempDir Path temp)
            throws Exception {
        var data = Files.readString(HOME.resolve("testsuite/cases/Grundstuecke/CH085554/valid.xtf"));
        var file = Files.writeString(temp.resolve("zero.xtf"), data.replace("CH999900000075", "CH000000000196"));
        var result = Validator.dmav(0, List.of(file.toString()));
        assertTrue(result.getAsJsonArray("diagnostics").isEmpty());
        assertEquals(2, result.getAsJsonArray("viewConstraints").asList().stream().filter(row ->
                row.getAsJsonObject().get("constraint").getAsString().matches(".*CH08555[14]")
                        && row.getAsJsonObject().get("status").getAsString().equals("CHECKED")).count());
    }

    private record Counted(ValidationFunction original, String name, Map<String, Integer> calls) implements ValidationFunction {
        @Override public boolean deterministic() { return original.deterministic(); }
        @Override public boolean requiresDataset() { return original.requiresDataset(); }
        @Override public boolean requiresRelations() { return original.requiresRelations(); }
        @Override public ValidationFunction prepare(CompiledSchema schema, FunctionCallExpression call) {
            return new Counted(original.prepare(schema, call), name, calls);
        }
        @Override public TransferValue evaluate(List<TransferValue> args, FunctionContext context, CancellationToken token) {
            calls.merge(name, 1, Integer::sum);
            return original.evaluate(args, context, token);
        }
    }
}
