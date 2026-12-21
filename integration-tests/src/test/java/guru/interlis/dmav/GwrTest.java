package guru.interlis.dmav;

import guru.interlis.execution.CancellationToken;
import guru.interlis.gwr.*;
import guru.interlis.model.CompiledSchema;
import guru.interlis.model.QualifiedName;
import guru.interlis.transfer.*;
import guru.interlis.validation.*;
import guru.interlis.validation.jts.JtsGeometryEngine;
import guru.interlis.xtf24.Xtf24Reader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static guru.interlis.dmav.Models.*;
import static org.junit.jupiter.api.Assertions.*;

class GwrTest {
    private static final List<Topic> TOPICS = List.of(Topic.Bodenbedeckung, Topic.Einzelobjekte);
    private static final Path DATABASE = HOME.resolve("testsuite/references/gwr/buildings.sqlite");

    static CompiledSchema schema() throws Exception {
        var models = TOPICS.stream().map(t -> t.data).toList();
        var extra = new ArrayList<>(Models.profile("strict-gwr").validationModels(models));
        extra.removeAll(Models.profile("strict").validationModels(models));
        assertEquals(2, extra.size());
        return Models.compile(HOME.resolve("models/strict-gwr"), extra);
    }

    static FullCasesTest.Plans plan(CompiledSchema schema, GwrSource source, Integer municipality) {
        var data = TOPICS.stream().map(t -> schema.queries().findQualifiedName(QualifiedName.of(t.data)).getFirst()).toList();
        var checks = schema.rootModels();
        var transfer = assertInstanceOf(TransferPlanningResult.Ready.class,
                TransferPlanner.plan(schema, TransferPlanner.Names.ORIGINAL, data)).plan();
        var registry = new FunctionRegistry(schema);
        new GwrFunctions(source).register(registry);
        var parameter = schema.queries().findQualifiedName(QualifiedName.of("DMAV_GwrRuntime_V1_0", "Municipality")).getFirst();
        var bindings = new RuntimeBindings(municipality == null ? Map.of() : Map.of(parameter,
                new TransferValue.NumberValue(municipality.toString(), BigDecimal.valueOf(municipality))),
                registry.bindings().functions()).withGeometry(JtsGeometryEngine.standard());
        var plan = assertInstanceOf(ValidationPlanningResult.Ready.class, ValidationPlanner.plan(
                transfer, ValidationProfile.DATASET, bindings, data, checks)).plan();
        return new FullCasesTest.Plans(transfer, plan);
    }

    private static ValidationReport evaluate(FullCasesTest.Plans plans) throws Exception {
        try (var storage = new InMemoryValidationStorage();
             var session = DatasetValidator.session(plans.validation(), DatasetOptions.defaults(), storage)) {
            for (var file : List.of(DATA.resolve("GebaeudeUndMesspunkte.xtf"),
                    HOME.resolve("testsuite/cases/Einzelobjekte/GWRC02c/valid.xtf"))) {
                try (var reader = new Xtf24Reader(plans.transfer(), Files.newInputStream(file))) {
                    session.readInput(new InputDescriptor(new InputId(file.getFileName().toString()), InputRole.PRIMARY),
                            reader, CancellationToken.none());
                }
            }
            return session.finish(CancellationToken.none());
        }
    }

    @Test
    void loadsMunicipalityOnceAcrossBothModelsAndDiscardsItAfterEachSession() throws Exception {
        var count = new AtomicInteger();
        var sqlite = new SqliteGwrSource(DATABASE);
        GwrSource source = (municipality, token) -> {
            count.incrementAndGet();
            return sqlite.buildings(municipality, token);
        };
        var schema = schema();
        var plan = plan(schema, source, 449);
        assertEquals(0, evaluate(plan).detectedDiagnostics());
        assertEquals(1, count.get());
        assertEquals(0, evaluate(plan).detectedDiagnostics());
        assertEquals(2, count.get());
        var wrong = evaluate(plan(schema, source, 450));
        assertEquals(4, wrong.detectedViolations());
        assertEquals(3, count.get());
        var missing = evaluate(plan(schema, source, null));
        assertEquals(0, missing.detectedViolations());
        assertEquals(4, missing.coverage().constraints().stream()
                .filter(row -> row.status() == ValidationCoverage.ConstraintStatus.MISSING_RUNTIME_CONTEXT)
                .mapToLong(ValidationCoverage.ConstraintCount::occurrences).sum());
        assertEquals(3, count.get());
    }

    @Test
    void missingAndInvalidDatabasesAreNotEmptyRegisters(@TempDir Path dir) throws Exception {
        var file = dir.resolve("missing.sqlite");
        var source = new SqliteGwrSource(file);
        assertThrows(IllegalStateException.class, () -> source.buildings(449, CancellationToken.none()));
        assertFalse(Files.exists(file));
        Files.writeString(file, "wrong format");
        assertThrows(IllegalStateException.class, () -> source.buildings(449, CancellationToken.none()));
        assertEquals("wrong format", Files.readString(file));
    }
}
