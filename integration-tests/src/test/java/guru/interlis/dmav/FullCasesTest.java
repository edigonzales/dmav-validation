package guru.interlis.dmav;

import guru.interlis.diagnostics.Severity;
import guru.interlis.gwr.SqliteGwrSource;
import guru.interlis.execution.CancellationToken;
import guru.interlis.model.CompiledSchema;
import guru.interlis.model.QualifiedName;
import guru.interlis.transfer.*;
import guru.interlis.validation.*;
import guru.interlis.validation.host.*;
import guru.interlis.validation.jts.JtsGeometryEngine;
import guru.interlis.xtf24.Xtf24Reader;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

import static guru.interlis.dmav.Models.*;
import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FullCasesTest {
    private static final Path SUITE = HOME.resolve("testsuite");
    private static final Path REFERENCES = SUITE.resolve("references");
    private final Map<Topic, Plans> plans = new EnumMap<>(Topic.class);
    private CompiledSchema schema;
    private CompiledSchema gwrSchema;
    private Plans addressPlan;

    static boolean addressGwr(String rule) {
        return rule.equals("GWRB01") || rule.equals("GWRB02")
                || rule.startsWith("GWRC") && !rule.equals("GWRC02a") && !rule.equals("GWRC02c");
    }

    static Plans addresses(guru.interlis.gwr.GwrSource source) throws Exception {
        String model = Topic.Gebaeudeadressen.data;
        var checks = Models.profile("strict-gwr").validationModels(List.of(model));
        var schema = Models.compile(HOME.resolve("models/strict-gwr"), checks);
        var transfer = assertInstanceOf(TransferPlanningResult.Ready.class, TransferPlanner.plan(
                schema, TransferPlanner.Names.ORIGINAL, TransferModels.withReferences(schema, List.of(model)))).plan();
        var bindings = Models.addressBindings(schema, source).withGeometry(JtsGeometryEngine.standard());
        var primary = schema.queries().findQualifiedName(QualifiedName.of(model));
        return new Plans(transfer, assertInstanceOf(ValidationPlanningResult.Ready.class, ValidationPlanner.plan(
                transfer, ValidationProfile.DATASET, bindings, primary, schema.rootModels())).plan());
    }
    private final Map<Path, ReferenceDataMapping> mappings = new HashMap<>();
    private final CancellationToken token = CancellationToken.none();
    private final EffectiveValidationConfiguration config;
    private final ReferenceDataMapping.Reader mappingReader;

    FullCasesTest() throws Exception {
        config = Models.profile("strict");
        mappingReader = new ReferenceDataMapping.Reader(token);
    }

    record Plans(TransferPlan transfer, ValidationPlan validation) { }

    Stream<Path> cases() throws Exception {
        String filter = System.getProperty("dmav.case");
        var cases = SUITE.resolve("cases");
        try (var dirs = Files.walk(cases, 2)) {
            var pairs = dirs.filter(Files::isDirectory).filter(p -> p.getNameCount() == cases.getNameCount() + 2)
                    .filter(p -> filter == null || filter.equalsIgnoreCase(p.getFileName().toString())
                            || filter.equalsIgnoreCase(p.getParent().getFileName().toString()))
                    .sorted().map(cases::relativize).toList();
            assertFalse(pairs.isEmpty(), () -> "Unknown DMAV case " + filter);
            if (filter == null) assertEquals(107, pairs.stream().map(Path::getFileName).distinct().count());
            return pairs.stream();
        }
    }

    private Plans prepare(Topic topic) {
        var primary = schema.queries().findQualifiedName(QualifiedName.of(topic.data));
        var roots = TransferModels.withReferences(schema, List.of(topic.data));
        var transfer = assertInstanceOf(TransferPlanningResult.Ready.class,
                TransferPlanner.plan(schema, TransferPlanner.Names.ORIGINAL, roots)).plan();
        var bindings = Models.bindings(schema).withGeometry(JtsGeometryEngine.standard());
        var additional = config.validationModels(List.of(topic.data)).stream()
                .flatMap(name -> schema.queries().findQualifiedName(QualifiedName.of(name)).stream()).toList();
        var plan = assertInstanceOf(ValidationPlanningResult.Ready.class, ValidationPlanner.plan(
                transfer, ValidationProfile.DATASET, bindings, primary, additional)).plan();
        return new Plans(transfer, plan);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void fullTransfersDemonstrateOneRule(Path relative) throws Exception {
        var dir = SUITE.resolve("cases").resolve(relative);
        var topic = Topic.named(dir.getParent().getFileName().toString());
        var rule = dir.getFileName().toString();
        Plans plan;
        boolean buildings = rule.equals("GWRC02a") || rule.equals("GWRC02c");
        if (addressGwr(rule)) {
            if (addressPlan == null) addressPlan = addresses(new SqliteGwrSource(REFERENCES.resolve("gwr/address-cases.sqlite")));
            plan = addressPlan;
        } else if (buildings) {
            if (gwrSchema == null) gwrSchema = GwrTest.schema();
            plan = GwrTest.plan(gwrSchema, new SqliteGwrSource(REFERENCES.resolve("gwr/buildings.sqlite")), 449);
        } else {
            if (schema == null) schema = Models.compile(STRICT, config.validationModels(Arrays.stream(Topic.values()).map(t -> t.data).toList()));
            plan = plans.computeIfAbsent(topic, this::prepare);
        }
        var mappingFile = dir.resolve("mapping.xtf");
        if (!Files.exists(mappingFile)) mappingFile = SUITE.resolve("mappings/" + topic.name() + ".xtf");
        ReferenceDataMapping mapping = null;
        if (!buildings && Files.exists(mappingFile)) {
            if (!mappings.containsKey(mappingFile)) mappings.put(mappingFile, mappingReader.read(List.of(mappingFile), token));
            mapping = mappings.get(mappingFile);
        }
        for (var valid : List.of(true, false)) {
            try (var store = new InMemoryValidationStorage();
                 var session = DatasetValidator.session(plan.validation(), DatasetOptions.defaults(), store)) {
                var primary = dir.resolve(valid ? "valid.xtf" : "invalid.xtf");
                var observed = new PrimaryTopics(plan.validation());
                try (var reader = new Xtf24Reader(plan.transfer(), Files.newInputStream(primary))) {
                    reader.observeEvents((event, ignored) -> {
                        if (event instanceof TransferEvent.StartBasket basket) observed.observe(InputRole.PRIMARY, basket);
                    });
                    session.readInput(new InputDescriptor(new InputId(primary.toString()), InputRole.PRIMARY), reader, token);
                }
                if (mapping != null) {
                    var selected = ReferenceDataResolver.select(mapping, config.index(), Optional.empty(), observed.names(), token);
                    assertTrue(selected.matched(), "Missing references for " + primary);
                    for (var file : selected.files()) {
                        try (var reader = new Xtf24Reader(plan.transfer(), Files.newInputStream(file))) {
                            reader.allowAdditionalHeaderModels();
                            session.readInput(new InputDescriptor(new InputId(file.toString()), InputRole.REFERENCE), reader, token);
                        }
                    }
                }
                if (topic == Topic.HoheitsgrenzenAV) {
                    var csv = REFERENCES.resolve("bfs/municipalities.csv");
                    try (var reader = new guru.interlis.csv.CsvReader(plan.transfer(), Files.newInputStream(csv),
                            config.csvSource("municipalities").options())) {
                        session.readInput(new InputDescriptor(new InputId(csv.toString()), InputRole.REFERENCE), reader, token);
                    }
                }
                var report = session.finish(CancellationToken.none());
                assertTrue(report.coverage().constraints().stream().anyMatch(row ->
                        plan.validation().declarationName(row.constraint()).last().equals(rule)
                        && row.status() == ValidationCoverage.ConstraintStatus.CHECKED && row.occurrences() > 0),
                        () -> "Unchecked " + primary + ": " + report.examples());
                // Some failcases also violate an unconditional or data-model rule.
                var companion = switch (rule) {
                    case "GWRC02" -> "GWRC03";
                    case "GWRC08" -> "GWRC09";
                    case "GWRA09a" -> "CH194651"; // duplicate real pairs also violate unconditional uniqueness
                    case "CH086852" -> "CH041402";
                    case "CH087252" -> "CH041802";
                    case "CH087652" -> "CH042202";
                    default -> null;
                };
                var expected = valid ? Set.<String>of() : companion == null ? Set.of(rule) : Set.of(rule, companion);
                int occurrences = !valid && Set.of("GWRB01", "GWRB02").contains(rule) ? 2 : expected.size();
                assertEquals(occurrences, report.detectedDiagnostics(), () -> primary + " " + report.examples());
                var actual = new HashSet<String>();
                for (var issue : report.examples()) {
                    var declaration = plan.validation().declarationName(issue.rule().declaration()).last();
                    actual.add(declaration);
                    boolean warning = Set.of("GWRB02", "GWRC04", "GWRC05", "GWRC07", "GWRC13",
                            "CH193851", "CH194451", "GWRB04", "GWRB05", "CH160351", "CH070951", "CH113051", "CH043451", "CH086951").contains(declaration);
                    assertEquals(warning ? Severity.WARNING : Severity.ERROR, issue.severity());
                }
                assertEquals(expected, actual, primary.toString());
                if (topic == Topic.Grundstuecke || topic == Topic.Rohrleitungen) {
                    assertTrue(report.coverage().constraints().stream().allMatch(row ->
                            row.status() == ValidationCoverage.ConstraintStatus.CHECKED
                            || row.status() == ValidationCoverage.ConstraintStatus.UNDEFINED_BY_DATA
                            && plan.validation().declarationName(row.constraint()).last().equals("CH085952")),
                            () -> primary + " " + report.coverage().constraints());
                }
            }
        }
    }
}
