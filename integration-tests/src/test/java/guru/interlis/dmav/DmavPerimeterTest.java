package guru.interlis.dmav;

import guru.interlis.execution.CancellationToken;
import guru.interlis.model.QualifiedName;
import guru.interlis.transfer.TransferPlanner;
import guru.interlis.transfer.TransferPlanningResult;
import guru.interlis.validation.*;
import guru.interlis.validation.jts.JtsGeometryEngine;
import guru.interlis.xtf24.Xtf24Reader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import static guru.interlis.dmav.Validator.run;
import static org.junit.jupiter.api.Assertions.*;

class DmavPerimeterTest {
    private record Input(Path path, InputRole role) { }
    private static final Path DATA = Models.DATA;
    private static final String TS = "DMAV_Toleranzstufen_Validierung_V1_1";
    private static final String NK = "DMAV_Nomenklatur_Validierung_V1_1";
    private static final String ZONES = "Toleranzstufen.xtf";
    private static final String NAMES = "Nomenklatur.xtf";
    private static final String LAND = "../references/dmav/Grundstuecke.xtf";
    private static final CancellationToken TOKEN = CancellationToken.none();

    @Test
    void publishedTopologyStillRejectsAllAtEveryPerimeterCall() throws Exception {
        var result = run(DATA, 1, "--repository", Models.ORIGINAL.toString(),
                "--validation-model", TS, "--validation-model", NK,
                "--validation-model", "DMAV_Bodenbedeckung_Validierung_V1_1",
                "--validation-model", "DMAV_HoheitsgrenzenAV_Validierung_V1_0",
                ZONES, NAMES, "Bodenbedeckung.xtf", "HoheitsgrenzenAV.xtf");
        assertEquals("compilation", result.get("phase").getAsString());
        var expected = new HashSet<String>();
        for (var model : List.of(TS, NK, "DMAV_Bodenbedeckung_Validierung_V1_1",
                "DMAV_HoheitsgrenzenAV_Validierung_V1_0")) {
            var text = Files.readString(Models.ORIGINAL.resolve(model + ".ili"));
            expected.add(model + ".ili:" + text.indexOf("ALL, >>Geometrie"));
        }
        for (var item : result.getAsJsonArray("diagnostics")) {
            var msg = item.getAsJsonObject().get("message").getAsString();
            assertTrue(msg.startsWith("ILI-SEM-0005 ") && msg.contains("actual, value=OBJECT_SET")
                    && msg.contains("expected, value=STRUCTURE_VALUE"), msg);
            assertTrue(expected.remove(msg.substring(msg.lastIndexOf('/') + 1)), msg);
        }
        assertTrue(expected.isEmpty(), expected::toString);
    }

    @ParameterizedTest
    @ValueSource(strings = {"memory", "mvstore", "file-pool"})
    void eachViewChecksOneCompletePopulation(String storage) {
        var result = run(DATA, 0, "--repository", Models.STRICT.toString(),
                "--storage", storage, "--validation-model", TS, "--validation-model", NK,
                "--refdata", LAND, ZONES, NAMES);
        assertEquals(190, result.get("objects").getAsInt());
        assertTrue(result.getAsJsonArray("diagnostics").isEmpty());
        assertTrue(result.getAsJsonArray("unchecked").isEmpty());
        var expected = new HashSet<>(Set.of(TS + ".Toleranzstufen_Validierung.v_Toleranzstufe.CH160351",
                NK + ".Nomenklatur_Validierung.v_Flurname.CH070951"));
        for (var item : result.getAsJsonArray("viewConstraints")) {
            var row = item.getAsJsonObject();
            assertTrue(expected.remove(row.get("constraint").getAsString()), row::toString);
            assertEquals("CHECKED", row.get("status").getAsString());
            assertEquals(1, row.get("occurrences").getAsInt());
        }
        assertTrue(expected.isEmpty());
    }

    @Test
    void missingReferencePopulationRemainsOpen() {
        var result = run(DATA, 5, "--repository", Models.STRICT.toString(),
                "--validation-model", TS, "--validation-model", NK, ZONES, NAMES);
        assertTrue(result.getAsJsonArray("diagnostics").isEmpty());
        var gaps = result.getAsJsonArray("unchecked");
        assertEquals(2, gaps.size());
        for (var gap : gaps) assertTrue(gap.getAsString().startsWith("MISSING_RUNTIME_CONTEXT "));
    }

    @Test
    void brokenParentLinkCannotSilentlyExcludeLandFromTheReference(@TempDir Path temp) throws Exception {
        var source = Files.readString(DATA.resolve(LAND));
        var invalid = source.replace("Grundstueck ili:ref=\"5668dd79-1dfa-421f-9e6e-667714d6141c",
                "Grundstueck ili:ref=\"aa88dd79-1dfa-421f-9e6e-667714d6141c");
        assertNotEquals(source, invalid);
        var broken = Files.writeString(temp.resolve("Grundstuecke.xtf"), invalid);
        var result = run(DATA, 5, "--repository", Models.STRICT.toString(),
                "--validation-model", TS, "--validation-model", NK, "--refdata", broken.toString(), ZONES, NAMES);
        assertTrue(result.getAsJsonArray("diagnostics").isEmpty());
        var gaps = result.getAsJsonArray("unchecked");
        assertEquals(2, gaps.size());
        for (var gap : gaps) assertTrue(gap.getAsString().startsWith("INCOMPLETE_CONTEXT "));
    }

    @Test
    void localTopologySupportsTheExistingPointChecksInTheSameRun() {
        var result = run(DATA, 0, "--repository", Models.STRICT.toString(),
                "--validation-model", TS, "--validation-model", NK, "--validation-model",
                "DMAV_FixpunkteKategorie3_Validierung_V1_1", "--refdata", LAND,
                ZONES, NAMES, "FixpunkteKategorie3.xtf");
        assertEquals(309, result.get("objects").getAsInt());
        assertTrue(result.getAsJsonArray("diagnostics").isEmpty());
        assertTrue(result.getAsJsonArray("unchecked").isEmpty());
        var counts = result.getAsJsonArray("viewConstraints");
        assertTrue(counts.asList().stream().allMatch(row ->
                row.getAsJsonObject().get("status").getAsString().matches("CHECKED|UNDEFINED_BY_DATA")));
        assertEquals(24, counts.asList().stream().map(item ->
                item.getAsJsonObject().get("constraint").getAsString()).distinct().count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"CH160351", "CH070951"})
    void oneDisplacedPopulationProducesOneSpatialWarning(String id, @TempDir Path temp) throws Exception {
        boolean zones = id.equals("CH160351");
        var original = Files.readString(DATA.resolve(zones ? ZONES : NAMES));
        var displaced = Pattern.compile("(<(?:g|geom):[ac]1>)([0-9.]+)(<)").matcher(original)
                .replaceAll(m -> m.group(1) + new BigDecimal(m.group(2)).add(new BigDecimal("0.010")) + "<");
        var other = Files.writeString(temp.resolve("shift.xtf"), displaced).toString();
        var result = run(DATA, 0, "--repository", Models.STRICT.toString(),
                "--validation-model", TS, "--validation-model", NK, "--refdata", LAND,
                zones ? other : ZONES, zones ? NAMES : other);
        assertEquals(0, result.get("violations").getAsInt());
        assertTrue(result.getAsJsonArray("unchecked").isEmpty());
        var messages = result.getAsJsonArray("diagnostics");
        assertEquals(1, messages.size(), messages::toString);
        var warning = messages.get(0).getAsJsonObject();
        assertEquals("WARNING", warning.get("severity").getAsString());
        assertEquals("SET_CONSTRAINT_FALSE", warning.get("code").getAsString());
        assertEquals(id, warning.getAsJsonObject("ruleLocation").get("declaration").getAsString());
        var point = warning.getAsJsonObject("geometryEvidence").getAsJsonObject("witness");
        assertTrue(point.get("x").getAsDouble() > 2_500_000 && point.get("y").getAsDouble() > 1_200_000);
    }

    @Test
    void bothRulesShareOnlyTheFilteredLandUnionWithinEachSession() throws Exception {
        var inputs = new ArrayList<Input>();
        for (var name : List.of(ZONES, NAMES, LAND)) {
            inputs.add(new Input(DATA.resolve(name), name.equals(LAND) ? InputRole.REFERENCE : InputRole.PRIMARY));
        }
        var schema = Models.compile(TS, NK);
        var roots = List.of("DMAV_Toleranzstufen_V1_1", "DMAV_Nomenklatur_V1_1", "DMAV_Grundstuecke_V1_1")
                .stream().map(name -> schema.queries().findQualifiedName(QualifiedName.of(name)).getFirst()).toList();
        var transfer = assertInstanceOf(TransferPlanningResult.Ready.class,
                TransferPlanner.plan(schema, TransferPlanner.Names.ORIGINAL, roots)).plan();
        var engine = new CountingEngine();
        var bindings = Models.bindings(schema).withGeometry(engine);
        var additional = List.of(TS, NK).stream()
                .map(name -> schema.queries().findQualifiedName(QualifiedName.of(name)).getFirst()).toList();
        var plan = assertInstanceOf(ValidationPlanningResult.Ready.class, ValidationPlanner.plan(transfer,
                ValidationProfile.DATASET, bindings, roots.subList(0, 2), additional)).plan();
        for (int iteration = 0; iteration < 2; iteration++) {
            engine.sizes.clear();
            try (var storage = new InMemoryValidationStorage();
                 var session = DatasetValidator.session(plan, DatasetOptions.defaults(), storage)) {
                for (var input : iteration == 0 ? inputs : inputs.reversed()) {
                    try (var reader = new Xtf24Reader(transfer, Files.newInputStream(input.path()))) {
                        session.readInput(new InputDescriptor(new InputId(input.path().getFileName().toString()),
                                input.role()), reader, TOKEN);
                    }
                }
                var report = session.finish(TOKEN);
                assertEquals(0, report.detectedDiagnostics(), report.examples()::toString);
                assertEquals(List.of(11, 169, 1457), engine.sizes.stream().sorted().toList());
            }
        }
    }

    private static final class CountingEngine implements GeometryEngine {
        private final GeometryEngine delegate = JtsGeometryEngine.standard();
        private final List<Integer> sizes = new ArrayList<>();

        @Override public Optional<SurfaceUnion> prepareSurfaceUnion(List<Input> inputs, Runnable checkpoint) {
            sizes.add(inputs.size());
            assertTrue(inputs.stream().allMatch(i -> i.location().tid().isPresent()));
            return delegate.prepareSurfaceUnion(inputs, checkpoint);
        }
        @Override public Check checkValue(Input input, Control control) { return delegate.checkValue(input, control); }
        @Override public Check checkCoverage(Source s, CoveragePurpose p, Control c) { return delegate.checkCoverage(s, p, c); }
        @Override public Measurement measure(Measure op, Input in, Control c) { return delegate.measure(op, in, c); }
    }
}
