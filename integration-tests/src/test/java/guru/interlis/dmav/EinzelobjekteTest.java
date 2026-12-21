package guru.interlis.dmav;

import guru.interlis.execution.CancellationToken;
import guru.interlis.model.QualifiedName;
import guru.interlis.transfer.TransferPlan;
import guru.interlis.transfer.TransferPlanner;
import guru.interlis.transfer.TransferPlanningResult;
import guru.interlis.validation.*;
import guru.interlis.validation.jts.JtsGeometryEngine;
import guru.interlis.xtf24.Xtf24Reader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static guru.interlis.dmav.Validator.run;
import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EinzelobjekteTest {
    private static final Path DATA = Models.DATA;
    private static final String ORIGINAL = "DMAV_Einzelobjekte_Validierung_V1_1";
    private static final String VARIANT = "DMAV_Einzelobjekte_Validierung_ElementCount_V1_1";
    private static final String TOPIC = VARIANT + ".Einzelobjekte_Validierung.";
    private static final String POINT = "92543db1-a320-430e-8d94-9e04f0f0ecfb";
    private static final String LINE = "ea0fdde3-f2eb-4b0e-b8c5-80464cc68cea";
    private static final String AREA = "b554a433-2518-4708-98ad-b1b8638816d1";
    private static final CancellationToken TOKEN = CancellationToken.none();
    private TransferPlan transfer;
    private ValidationPlan plan;
    private String shapes;

    @BeforeAll
    void prepareLocalModel() throws Exception {
        var schema = Models.compile(VARIANT);
        var primary = schema.queries().findQualifiedName(QualifiedName.of("DMAV_Einzelobjekte_V1_1"));
        transfer = assertInstanceOf(TransferPlanningResult.Ready.class,
                TransferPlanner.plan(schema, TransferPlanner.Names.ORIGINAL, primary)).plan();
        var bindings = Models.bindings(schema).withGeometry(JtsGeometryEngine.standard());
        plan = assertInstanceOf(ValidationPlanningResult.Ready.class, ValidationPlanner.plan(transfer,
                ValidationProfile.DATASET, bindings, primary, schema.queries().findQualifiedName(QualifiedName.of(VARIANT)))).plan();
        shapes = Files.readString(DATA.resolve("Geometriearten.xtf"));
    }

    @Test
    void originalIsRejectedPreciselyAtItsStructureBagArguments() throws Exception {
        var result = run(DATA, 1, "--repository", Models.ORIGINAL.toString(),
                "--validation-model", ORIGINAL, "Einzelobjekte.xtf");
        assertEquals("compilation", result.get("phase").getAsString());
        assertFalse(result.get("diagnosticsTruncated").getAsBoolean());
        var original = Files.readString(Models.ORIGINAL.resolve(ORIGINAL + ".ili"));
        var offsets = Pattern.compile("objectCount\\((Flaechenelement|Linienelement|Punktelement)\\)")
                .matcher(original).results().map(match -> match.start(1)).collect(Collectors.toSet());
        assertEquals(81, offsets.size());
        for (var diagnostic : result.getAsJsonArray("diagnostics")) {
            var message = diagnostic.getAsJsonObject().get("message").getAsString();
            assertTrue(message.startsWith("ILI-SEM-0005 ") && message.contains("actual, value=COLLECTION")
                    && message.contains("expected, value=OBJECTS") && message.contains(ORIGINAL + ".ili:"), message);
            assertTrue(offsets.remove(Integer.parseInt(message.substring(message.lastIndexOf(':') + 1))), message);
        }
        assertTrue(offsets.isEmpty(), offsets::toString);

        var variant = Files.readString(Models.STRICT.resolve(VARIANT + ".ili"));
        assertEquals(body(original).replace("objectCount(", "INTERLIS.elementCount("),
                body(variant).replace(VARIANT, ORIGINAL));
    }

    private static String body(String model) {
        return model.substring(model.indexOf("IMPORTS ")).lines().map(String::stripTrailing).collect(Collectors.joining("\n"));
    }

    @Test
    void originalDataModelChecksEveryObjectForAtLeastOneGeometry() throws Exception {
        var report = validate(Files.readAllBytes(DATA.resolve("Einzelobjekte.xtf")));
        assertEquals(0, report.detectedViolations(), report.examples()::toString);
        assertChecked(report, "CH090701", 666);

        var empty = shapes.substring(0, shapes.indexOf("<Punktelement>"))
                + shapes.substring(shapes.indexOf("<Objektstatus>", shapes.indexOf("<Punktelement>")));
        var missing = validate(empty.replace(">Quelle<", ">Mast_Antenne<").getBytes(StandardCharsets.UTF_8));
        assertEquals(1, missing.detectedViolations(), missing.examples()::toString);
        var error = missing.examples().getFirst();
        assertEquals(ValidationCode.MANDATORY_CONSTRAINT_FALSE, error.code());
        assertEquals("CH090701", plan.declarationName(error.rule().declaration()).last());
        assertEquals(POINT, error.data().tid().orElseThrow().value());
    }

    @ParameterizedTest
    @ValueSource(strings = {"memory", "mvstore", "file-pool"})
    void reportsAllLocalChecksAndOnlyTheMissingPointComparison(String storage, @TempDir Path temp) throws Exception {
        var result = run(DATA, 5, "--repository", Models.STRICT.toString(), "--storage", storage,
                "--validation-model", VARIANT, "Einzelobjekte.xtf");
        assertEquals(1122, result.get("objects").getAsInt());
        assertEquals(0, result.get("violations").getAsInt());
        assertTrue(result.getAsJsonArray("diagnostics").isEmpty());
        var gap = TOPIC + "v_Messpunkt.CH054351";
        var unchecked = result.getAsJsonArray("unchecked");
        assertEquals(1, unchecked.size(), unchecked::toString);
        assertEquals("MISSING_RUNTIME_CONTEXT " + gap, unchecked.get(0).getAsString());
        var counts = result.getAsJsonArray("viewConstraints").asList().stream().map(entry -> entry.getAsJsonObject())
                .collect(Collectors.toMap(entry -> entry.get("constraint").getAsString(), entry -> entry));
        var open = counts.remove(gap);
        assertEquals(436, open.get("occurrences").getAsInt());
        assertEquals("MISSING_RUNTIME_CONTEXT", open.get("status").getAsString());
        assertEquals(37, counts.size());
        counts.forEach((name, entry) -> {
            assertTrue(name.startsWith(TOPIC + "v_Einzelobjekt.CH05"), name);
            assertEquals("CHECKED", entry.get("status").getAsString(), name);
            assertEquals(666, entry.get("occurrences").getAsInt(), name);
        });

        var wrong = Files.writeString(temp.resolve("PunktAlsRinnsal.xtf"), shapes.replace(">Quelle<", ">Rinnsal<"));
        var failure = run(DATA, 1, "--repository", Models.STRICT.toString(), "--storage", storage,
                "--validation-model", VARIANT, wrong.toString());
        assertEquals(unchecked, failure.get("unchecked"));
        assertEquals(1, failure.get("violations").getAsInt());
        var error = failure.getAsJsonArray("diagnostics").get(0).getAsJsonObject();
        assertEquals("MANDATORY_CONSTRAINT_FALSE", error.get("code").getAsString());
        assertEquals(POINT, error.getAsJsonObject("location").get("tid").getAsString());
        assertEquals("CH051151", error.getAsJsonObject("ruleLocation").get("declaration").getAsString());
    }

    enum Allowed { LINE, POINT, AREA, NO_POINT }

    @ParameterizedTest(name = "{0} {1} permits {2}")
    @CsvSource(textBlock = """
            CH051151, Rinnsal, LINE
            CH051152, schmaler_Weg, LINE
            CH051153, Druckleitung, LINE
            CH051154, Bahngeleise, LINE
            CH051155, Luftseilbahn, LINE
            CH051156, Gondelbahn_Sesselbahn, LINE
            CH051157, Materialseilbahn, LINE
            CH051158, Skilift, LINE
            CH051159, Faehre, LINE
            CH051160, Grotte_Hoehleneingang, POINT
            CH051161, wichtiger_Einzelbaum, POINT
            CH051162, Bildstock_Kruzifix, POINT
            CH051163, Quelle, POINT
            CH051164, Bezugspunkt, POINT
            CH051165, Achse, LINE
            CH051651, Unterstand, AREA
            CH051652, Hochkamin, AREA
            CH051653, schmale_bestockte_Flaeche, AREA
            CH051659, Silo_Turm_Gasometer, AREA
            CH051660, Landungssteg, NO_POINT
            CH052151, unterirdisches_Gebaeude, NO_POINT
            CH052152, eingedoltes_oeffentliches_Gewaesser, NO_POINT
            CH052153, wichtige_Treppe, NO_POINT
            CH052154, Tunnel_Unterfuehrung_Galerie, NO_POINT
            CH052155, Bruecke_Passerelle, NO_POINT
            CH052156, Bahnsteig, AREA
            CH052157, Brunnen, NO_POINT
            CH052158, Reservoir, NO_POINT
            CH052159, Pfeiler, NO_POINT
            CH052162, Uferverbauung, AREA
            CH052163, Schwelle, NO_POINT
            CH052164, Lawinenverbauung, LINE
            CH052165, massiver_Sockel, NO_POINT
            CH052166, Ruine_archaeologisches_Objekt, NO_POINT
            CH052171, Hochspannungsfreileitung, NO_POINT
            CH052177, Mauer, NO_POINT
            CH052178, uebriger_Gebaeudeteil, NO_POINT
            """)
    void checksPointLineAndAreaForTheSameFeatureKind(String rule, String kind, Allowed allowed) {
        var xml = shapes.replaceAll("<Einzelobjektart>[^<]+", "<Einzelobjektart>" + kind);
        var report = validate(xml.getBytes(StandardCharsets.UTF_8));
        assertChecked(report, rule, 3);
        var rejected = switch (allowed) {
            case POINT -> Set.of(LINE, AREA);
            case LINE -> Set.of(POINT, AREA);
            case AREA -> Set.of(POINT, LINE);
            case NO_POINT -> Set.of(POINT);
        };
        assertEquals(rejected.size(), report.detectedViolations(), report.examples()::toString);
        assertEquals(rejected, report.examples().stream().map(error -> {
            assertEquals(ValidationCode.MANDATORY_CONSTRAINT_FALSE, error.code());
            assertEquals(rule, plan.declarationName(error.rule().declaration()).last());
            return error.data().tid().orElseThrow().value();
        }).collect(Collectors.toSet()));
    }

    private void assertChecked(ValidationReport report, String name, int count) {
        var matches = report.coverage().constraints().stream()
                .filter(row -> plan.declarationName(row.constraint()).last().equals(name)).toList();
        assertEquals(1, matches.size(), matches::toString);
        assertEquals(ValidationCoverage.ConstraintStatus.CHECKED, matches.getFirst().status());
        assertEquals(count, matches.getFirst().occurrences());
    }

    private ValidationReport validate(byte[] bytes) {
        try (var store = new InMemoryValidationStorage();
             var session = DatasetValidator.session(plan, DatasetOptions.defaults(), store);
             var reader = new Xtf24Reader(transfer, new ByteArrayInputStream(bytes))) {
            session.readInput(new InputDescriptor(new InputId("objects"), InputRole.PRIMARY), reader, TOKEN);
            return session.finish(TOKEN);
        }
    }
}
