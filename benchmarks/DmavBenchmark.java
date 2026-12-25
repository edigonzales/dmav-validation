package guru.interlis.dmav;

import com.sun.management.ThreadMXBean;
import guru.interlis.csv.*;
import guru.interlis.execution.CancellationToken;
import guru.interlis.model.QualifiedName;
import guru.interlis.transfer.*;
import guru.interlis.validation.*;
import guru.interlis.validation.host.*;
import guru.interlis.repository.DatasetIndex;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import guru.interlis.dmav.topology.DmavTopologyFunctions;
import guru.interlis.validation.functions.ObjectPoolFunctions;
import guru.interlis.validation.jts.JtsGeometryEngine;
import guru.interlis.xtf24.Xtf24Reader;

import java.io.ByteArrayInputStream;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.util.*;

/** Compares validation plans on a shared transfer plan and XTF input. */
class DmavBenchmark {
    private static final CancellationToken TOKEN = CancellationToken.none();
    private static final ThreadMXBean ALLOCATION = ManagementFactory.getPlatformMXBean(ThreadMXBean.class);

    private static class Storage implements ValidationStorage, ValidationObjectTable {
        final InMemoryValidationStorage delegate = new InMemoryValidationStorage();
        int scans, loads;

        public ValidationTable table(StorageArea area) { return delegate.table(area); }
        public void close() { delegate.close(); }
        public void checkpoint() { delegate.checkpoint(); }
        public StorageUsage usage() { return delegate.usage(); }
        public ValidationObjectTable objects() { return this; }
        public boolean putIfAbsent(byte[] key, byte[] header, Optional<byte[]> payload) {
            return delegate.objects().putIfAbsent(key, header, payload);
        }
        public Optional<byte[]> getHeader(byte[] key) { return delegate.objects().getHeader(key); }
        public Optional<byte[]> getPayload(byte[] key) {
            loads++;
            return delegate.objects().getPayload(key);
        }
        public EntryCursor scanHeaders(byte[] start, Optional<byte[]> end) {
            scans++;
            return delegate.objects().scanHeaders(start, end);
        }
    }

    private record Sample(long nanos, long allocated, long stored, int scans, int loads) { }

    private static Sample run(TransferPlan transfer, ValidationPlan plan, byte[] input, boolean views) {
        long bytes = ALLOCATION.getCurrentThreadAllocatedBytes();
        long start = System.nanoTime();
        try (var storage = new Storage();
             var session = DatasetValidator.session(plan, DatasetOptions.defaults(), storage);
             var reader = new Xtf24Reader(transfer, new ByteArrayInputStream(input))) {
            session.readInput(new InputDescriptor(new InputId("test"), InputRole.PRIMARY), reader, TOKEN);
            var report = session.finish(TOKEN);
            long nanos = System.nanoTime() - start;
            long allocated = ALLOCATION.getCurrentThreadAllocatedBytes() - bytes;
            var constraints = report.coverage().constraints();
            // In DMAV the base model checks one rule per feature and two per survey point.
            long expected = 666 + 2 * 436 + (views ? 37 * 666 : 0);
            long checked = 0, open = 0;
            for (var entry : constraints) {
                if (entry.status() == ValidationCoverage.ConstraintStatus.CHECKED) {
                    checked += entry.occurrences();
                } else if (entry.status() == ValidationCoverage.ConstraintStatus.MISSING_RUNTIME_CONTEXT
                        && plan.declarationName(entry.constraint()).last().equals("CH054351")) {
                    open += entry.occurrences();
                } else throw new AssertionError(entry);
            }
            if (report.detectedViolations() != 0 || report.inspectedObjects() != 1122
                    || checked != expected || open != (views ? 436 : 0)) {
                throw new AssertionError(report.examples() + " " + constraints);
            }
            return new Sample(nanos, allocated, storage.usage().bytes(), storage.scans, storage.loads);
        }
    }

    public static void main(String[] args) throws Exception {
        if (ALLOCATION == null || !ALLOCATION.isThreadAllocatedMemorySupported()) {
            throw new UnsupportedOperationException("Requires JVM thread allocation counters");
        }
        ALLOCATION.setThreadAllocatedMemoryEnabled(true);
        if (Arrays.equals(args, new String[]{"--municipalities"})) {
            municipalities();
            return;
        }
        if (Arrays.equals(args, new String[]{"--addresses"})) {
            addresses();
            return;
        }
        if (args.length == 1 && Set.of("--pipelines", "--pipelines-mixed").contains(args[0])) {
            pipelines(args[0].equals("--pipelines-mixed"));
            return;
        }
        if (Arrays.equals(args, new String[]{"--parcels"})) {
            parcels();
            return;
        }
        if (Arrays.equals(args, new String[]{"--references"})) {
            references();
            return;
        }
        if (Arrays.equals(args, new String[]{"--einzelobjekte"})) {
            einzelobjekte();
            return;
        }
        if (Arrays.equals(args, new String[]{"--perimeter"}) || Arrays.equals(args, new String[]{"--land-cover"})) {
            perimeter(args[0].equals("--land-cover"));
            return;
        }
        throw new IllegalArgumentException("Expected --municipalities, --addresses, --pipelines, --pipelines-mixed, --parcels, --einzelobjekte, --perimeter, --land-cover or --references");
    }

    private static final class AddressGeometry implements GeometryEngine {
        private final GeometryEngine delegate = JtsGeometryEngine.standard();
        int indexes, inserted, queries, candidates, prepared;

        @Override public Check checkValue(Input input, Control control) { return delegate.checkValue(input, control); }
        @Override public Measurement measure(Measure op, Input input, Control control) {
            return delegate.measure(op, input, control);
        }
        @Override public Check checkCoverage(Source source, CoveragePurpose purpose, Control control) {
            return delegate.checkCoverage(source, purpose, control);
        }
        @Override public Optional<SurfaceIndex> prepareSurfaces(List<Input> inputs, Runnable checkpoint) {
            if (inputs.size() == 1 && inputs.getFirst().value() instanceof TransferGeometry.MultiSurface) prepared++;
            return delegate.prepareSurfaces(inputs, checkpoint);
        }
        @Override public Optional<SurfaceCandidates> surfaceCandidates() {
            indexes++;
            var index = delegate.surfaceCandidates().orElseThrow();
            return Optional.of(new SurfaceCandidates() {
                @Override public boolean add(int ordinal, TransferGeometry value, Runnable checkpoint) {
                    inserted++;
                    return index.add(ordinal, value, checkpoint);
                }
                @Override public List<Integer> query(TransferGeometry.Coordinate point, Runnable checkpoint) {
                    queries++;
                    var result = index.query(point, checkpoint);
                    candidates += result.size();
                    return result;
                }
            });
        }
    }

    private static void municipalities() throws Exception {
        var schema = Models.compile("DMAV_HoheitsgrenzenAV_Gemeinde_Validierung_V1_0");
        var model = "DMAV_HoheitsgrenzenAV_V1_0";
        var roots = TransferModels.withReferences(schema, List.of(model));
        var transfer = ((TransferPlanningResult.Ready) TransferPlanner.plan(schema, TransferPlanner.Names.ORIGINAL, roots)).plan();
        var primary = schema.queries().findQualifiedName(QualifiedName.of(model));
        var plans = new ArrayList<ValidationPlan>();
        for (var selected : List.of(List.<guru.interlis.model.SymbolRef>of(), schema.rootModels())) {
            plans.add(((ValidationPlanningResult.Ready) ValidationPlanner.plan(transfer, ValidationProfile.DATASET,
                    Models.bindings(schema), primary, selected)).plan());
        }
        var data = Files.readAllBytes(Models.DATA.resolve("HoheitsgrenzenAV.xtf"));
        var csv = Files.readAllBytes(Models.DATA.resolve("../references/bfs/municipalities.csv"));
        var options = Models.profile("strict").csvSource("municipalities").options();
        var xml = new java.io.ByteArrayOutputStream();
        try (var reader = new CsvReader(transfer, new ByteArrayInputStream(csv), options);
             var writer = new guru.interlis.xtf24.Xtf24Writer(transfer, xml)) {
            for (var e = reader.readNext(TOKEN); e.isPresent(); e = reader.readNext(TOKEN)) writer.write(e.get());
        }
        var xtf = xml.toByteArray();
        measure(List.of("baseline", "CH112352 CSV", "CH112352 equivalent XTF"), 4, 9, stage ->
                lookup(plans.get(stage == 0 ? 0 : 1), () -> new Xtf24Reader(transfer, new ByteArrayInputStream(data)),
                        () -> stage == 1 ? new CsvReader(transfer, new ByteArrayInputStream(csv), options)
                                : new Xtf24Reader(transfer, new ByteArrayInputStream(xtf)), "CH112352", stage == 0 ? 0 : 1));

        var synthetic = Models.compile(Models.STRICT, List.of("Lookup"), Models.HOME.resolve("benchmarks/Lookup.ili"));
        var both = TransferModels.withReferences(synthetic, List.of("Requests"));
        var mapping = ((TransferPlanningResult.Ready) TransferPlanner.plan(synthetic, TransferPlanner.Names.ORIGINAL, both)).plan();
        var plan = ((ValidationPlanningResult.Ready) ValidationPlanner.plan(mapping, ValidationProfile.DATASET,
                Models.bindings(synthetic), synthetic.queries().findQualifiedName(QualifiedName.of("Requests")),
                synthetic.rootModels())).plan();
        var query = CsvReadOptions.builder().targetClass("Requests.Queries.Request").build();
        var requests = new StringBuilder("Code,Name\n");
        var register = new StringBuilder("Level,BfsCode,Name\n");
        for (int i = 0; i < 100_000; i++) {
            var row = (1 + i % 9999) + ",Place" + i + "\n";
            register.append("3,").append(row);
            requests.append(row);
        }
        var all = requests.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var one = "Code,Name\n1,Place0\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var rows = register.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        measure(List.of("100k rows, 1 lookup", "100k rows, 100k lookups"), 1, 3, stage ->
                lookup(plan, () -> new CsvReader(mapping, new ByteArrayInputStream(stage == 0 ? one : all), query),
                        () -> new CsvReader(mapping, new ByteArrayInputStream(rows), options), "OneMatch", stage == 0 ? 1 : 100_000));
    }

    private static Sample lookup(ValidationPlan plan, java.util.function.Supplier<TransferReader> primary,
                                 java.util.function.Supplier<TransferReader> reference, String rule, int expected) {
        long bytes = ALLOCATION.getCurrentThreadAllocatedBytes();
        long start = System.nanoTime();
        try (var storage = new Storage();
             var session = DatasetValidator.session(plan, DatasetOptions.defaults(), storage)) {
            try (var input = primary.get()) {
                session.readInput(new InputDescriptor(new InputId("data"), InputRole.PRIMARY), input, TOKEN);
            }
            if (expected > 0) try (var input = reference.get()) {
                session.readInput(new InputDescriptor(new InputId("reference"), InputRole.REFERENCE), input, TOKEN);
            }
            var report = session.finish(TOKEN);
            var result = new Sample(System.nanoTime() - start, ALLOCATION.getCurrentThreadAllocatedBytes() - bytes,
                    storage.usage().bytes(), storage.scans, storage.loads);
            long checked = report.coverage().constraints().stream().filter(row ->
                    plan.declarationName(row.constraint()).last().equals(rule)
                    && row.status() == ValidationCoverage.ConstraintStatus.CHECKED)
                    .mapToLong(ValidationCoverage.ConstraintCount::occurrences).sum();
            if (report.detectedViolations() != 0 || checked != expected)
                throw new AssertionError(report.examples() + " checked=" + checked);
            return result;
        }
    }

    private static void addresses() throws Exception {
        var model = "DMAV_Gebaeudeadressen_V1_1";
        var checks = Models.profile("strict-gwr").validationModels(List.of(model));
        var schema = Models.compile(Models.HOME.resolve("models/strict-gwr"), checks);
        var roots = TransferModels.withReferences(schema, List.of(model));
        var transfer = ((TransferPlanningResult.Ready) TransferPlanner.plan(schema, TransferPlanner.Names.ORIGINAL, roots)).plan();
        var primary = schema.queries().findQualifiedName(QualifiedName.of(model));
        var extra = schema.queries().findQualifiedName(QualifiedName.of(
                Models.profile("strict").validationModels(List.of(model)).getFirst()));
        var geometry = new AddressGeometry();
        var bindings = Models.gwrBindings(schema, new guru.interlis.gwr.SqliteGwrSource(
                Models.HOME.resolve("testsuite/references/gwr/addresses.sqlite")), java.util.Optional.of("DMAV_GwrRuntime_V1_0.Municipality")).withGeometry(geometry);
        var plans = new ArrayList<ValidationPlan>();
        for (var selected : List.of(List.<guru.interlis.model.SymbolRef>of(), extra, schema.rootModels())) {
            plans.add(((ValidationPlanningResult.Ready) ValidationPlanner.plan(transfer, ValidationProfile.DATASET,
                    bindings, primary, selected)).plan());
        }
        var files = List.of(Files.readAllBytes(Models.DATA.resolve("Gebaeudeadressen.xtf")),
                Files.readAllBytes(Models.DATA.resolve("Bodenbedeckung.xtf")),
                Files.readAllBytes(Models.DATA.resolve("../references/swisstopo/OfficialIndexOfLocalities_449.xtf")));
        var lastStrict = new String[3];
        measure(List.of("addresses baseline", "addresses strict", "addresses strict-gwr"), 3, 7, stage -> {
            geometry.indexes = geometry.inserted = geometry.queries = geometry.candidates = geometry.prepared = 0;
            var allocated = ALLOCATION.getCurrentThreadAllocatedBytes();
            long start = System.nanoTime();
            try (var storage = new Storage();
                 var session = DatasetValidator.session(plans.get(stage), DatasetOptions.defaults(), storage)) {
                for (int i = 0; i < files.size(); i++) {
                    try (var reader = new Xtf24Reader(transfer, new ByteArrayInputStream(files.get(i)))) {
                        reader.allowAdditionalHeaderModels();
                        session.readInput(new InputDescriptor(new InputId("input" + i),
                                i == 0 ? InputRole.PRIMARY : InputRole.REFERENCE), reader, TOKEN);
                    }
                }
                var report = session.finish(TOKEN);
                var sample = new Sample(System.nanoTime() - start, ALLOCATION.getCurrentThreadAllocatedBytes() - allocated,
                        storage.usage().bytes(), storage.scans, storage.loads);
                long count = report.coverage().constraints().stream().filter(row ->
                        plans.get(stage).declarationName(row.constraint()).toString().contains("Gebaeudeadressen")
                        && plans.get(stage).declarationName(row.constraint()).toString().contains("_Validierung_")
                        && row.status() == ValidationCoverage.ConstraintStatus.CHECKED)
                        .mapToLong(ValidationCoverage.ConstraintCount::occurrences).sum();
                if (report.detectedDiagnostics() != 0 || report.inspectedObjects() != 1030 || count != (stage == 2 ? 19426 : stage * 11100)
                        || geometry.indexes != Math.min(stage, 1) || geometry.inserted != Math.min(stage, 1) * 3 || geometry.prepared != Math.min(stage, 1) * 3
                        || geometry.queries != Math.min(stage, 1) * 925)
                    throw new AssertionError("checked=" + count + " indexes=" + geometry.indexes + " queries=" +
                            geometry.queries + " prepared=" + geometry.prepared + " inserted=" + geometry.inserted);
                lastStrict[stage] = "%d index, %d queries, %d candidates, %d prepared ZIP surfaces"
                        .formatted(geometry.indexes, geometry.queries, geometry.candidates, geometry.prepared);
                return sample;
            }
        });
        System.out.println("Strict: " + lastStrict[1] + ", strict-gwr: " + lastStrict[2]);
    }

    private static void pipelines(boolean mixed) throws Exception {
        var model = "DMAV_Rohrleitungen_V1_1";
        var check = "DMAV_Rohrleitungen_Validierung_Inspection_V1_1";
        var models = mixed ? List.of(model, "DMAV_Grundstuecke_V1_1", "DMAV_FixpunkteAVKategorie3_V1_1",
                "DMAV_Toleranzstufen_V1_1", "DMAV_Nomenklatur_V1_1", "DMAV_Einzelobjekte_V1_1",
                "DMAV_Bodenbedeckung_V1_1", "DMAV_HoheitsgrenzenAV_V1_0") : List.of(model);
        var checks = Models.profile("strict").validationModels(models);
        var schema = Models.compile(Models.STRICT, checks);
        var primary = models.stream().map(m -> schema.queries().findQualifiedName(QualifiedName.of(m)).getFirst()).toList();
        var roots = TransferModels.withReferences(schema, models);
        var transfer = ((TransferPlanningResult.Ready) TransferPlanner.plan(schema, TransferPlanner.Names.ORIGINAL, roots)).plan();
        var bindings = Models.bindings(schema).withGeometry(JtsGeometryEngine.standard());
        var plans = new ArrayList<ValidationPlan>();
        for (boolean enabled : List.of(false, true)) {
            var views = checks.stream().filter(name -> enabled || !name.equals(check))
                    .map(name -> schema.queries().findQualifiedName(QualifiedName.of(name)).getFirst()).toList();
            var ready = (ValidationPlanningResult.Ready) ValidationPlanner.plan(transfer, ValidationProfile.DATASET,
                    bindings, primary, views);
            plans.add(ready.plan());
        }
        var xml = Files.readString(Models.DATA.resolve("Rohrleitungen.xtf"));
        var files = new ArrayList<byte[]>();
        files.add(xml.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if (mixed) {
            for (var path : List.of("../references/dmav/Grundstuecke", "FixpunkteKategorie3", "Toleranzstufen",
                    "Nomenklatur", "Einzelobjekte", "Bodenbedeckung", "HoheitsgrenzenAV")) {
                files.add(Files.readAllBytes(Models.DATA.resolve(path + ".xtf")));
            }
            measurePipelines("mixed", transfer, plans, files, 19435, 1);
            return;
        }
        measurePipelines("base", transfer, plans, files, 5, 1);

        // Retain the mandatory fields and creation reference. Vary only the grouping of 5,000 points.
        int start = xml.indexOf("<rl:Leitungsobjekt ");
        int end = xml.indexOf("</rl:Leitungsobjekt>", start) + "</rl:Leitungsobjekt>".length();
        var head = xml.substring(start, xml.indexOf("<rl:Linienelement>", start));
        var tail = xml.substring(xml.indexOf("<rl:Entstehung ", start), end);
        var point = xml.substring(xml.indexOf("<rl:Punktelement>", start), xml.indexOf("<rl:Textposition>", start))
                .replace("<rl:SymbolOri>", "<rl:Hoehengeometrie>700</rl:Hoehengeometrie><rl:SymbolOri>");
        for (int owners : List.of(1, 5000)) {
            var rows = new StringBuilder(xml.substring(0, start));
            var points = point.repeat(5000 / owners);
            for (int i = 1; i <= owners; i++) {
                rows.append(head.replace("75caf4f3-1d15-46f0-bed6-775dae27ff02", new UUID(0, i).toString()))
                        .append(points).append(tail);
            }
            var bytes = rows.append(xml.substring(end)).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            measurePipelines("owners=" + owners, transfer, plans, List.of(bytes), owners + 4, 5000);
        }
    }

    private static void measurePipelines(String label, TransferPlan transfer, List<ValidationPlan> plans,
                                         List<byte[]> files, int objects, int points) {
        boolean mixed = files.size() > 1;
        measure(List.of(label + " baseline", label + " pipelines"), mixed ? 2 : 7, mixed ? 3 : 13, stage -> {
            var plan = plans.get(stage);
            long bytes = ALLOCATION.getCurrentThreadAllocatedBytes();
            long start = System.nanoTime();
            try (var storage = new Storage();
                 var session = DatasetValidator.session(plan, DatasetOptions.defaults(), storage)) {
                for (int i = 0; i < files.size(); i++) {
                    try (var reader = new Xtf24Reader(transfer, new ByteArrayInputStream(files.get(i)))) {
                        session.readInput(new InputDescriptor(new InputId("input" + i), InputRole.PRIMARY), reader, TOKEN);
                    }
                }
                var result = session.finish(TOKEN);
                var sample = new Sample(System.nanoTime() - start, ALLOCATION.getCurrentThreadAllocatedBytes() - bytes,
                        storage.usage().bytes(), storage.scans, storage.loads);
                long inspected = 0, survey = 0;
                for (var row : result.coverage().constraints()) {
                    var rule = plan.declarationName(row.constraint()).last();
                    if (!rule.equals("CH092551") && !rule.equals("CH101503")) continue;
                    var expected = rule.equals("CH092551") && points > 1
                            ? ValidationCoverage.ConstraintStatus.CHECKED : ValidationCoverage.ConstraintStatus.UNDEFINED_BY_DATA;
                    if (row.status() != expected) throw new AssertionError(row);
                    if (rule.equals("CH092551")) inspected += row.occurrences();
                    else survey += row.occurrences();
                }
                if (result.detectedDiagnostics() != 0 || result.inspectedObjects() != objects
                        || inspected != stage * points || survey != stage) throw new AssertionError(result);
                return sample;
            }
        });
    }

    private static void parcels() throws Exception {
        var model = "DMAV_Grundstuecke_V1_1";
        var checks = "DMAV_Grundstuecke_Validierung_V1_1";
        var schema = Models.compile(checks);
        var primary = schema.queries().findQualifiedName(QualifiedName.of(model));
        var roots = TransferModels.withReferences(schema, List.of(model));
        var transfer = ((TransferPlanningResult.Ready) TransferPlanner.plan(schema, TransferPlanner.Names.ORIGINAL, roots)).plan();
        var defaults = Models.bindings(schema);
        var plans = new ArrayList<ValidationPlan>();
        var engine = JtsGeometryEngine.standard();
        for (int stage = 0; stage < 4; stage++) {
            var functions = new HashMap<>(defaults.functions());
            if (stage < 3) functions.values().removeIf(f -> f.signature().name().value().equals("valuesOfPathAnyStructure"));
            if (stage < 2) functions.values().removeIf(f -> Set.of("sum", "substring").contains(f.signature().name().value()));
            var bindings = new RuntimeBindings(Map.of(), functions).withGeometry(engine);
            var ready = (ValidationPlanningResult.Ready) ValidationPlanner.plan(transfer, ValidationProfile.DATASET,
                    bindings, primary, stage == 0 ? List.of() : schema.rootModels());
            plans.add(ready.plan());
        }
        var parcels = Files.readAllBytes(Models.DATA.resolve("../references/dmav/Grundstuecke.xtf"));
        var points = Files.readAllBytes(Models.DATA.resolve("FixpunkteKategorie3.xtf"));
        measure(List.of("base", "numbers", "numbers+EGRID+sum", "all parcels"), 3, 7, stage -> {
            var plan = plans.get(stage);
            long bytes = ALLOCATION.getCurrentThreadAllocatedBytes();
            long start = System.nanoTime();
            try (var storage = new Storage();
                 var session = DatasetValidator.session(plan, DatasetOptions.defaults(), storage);
                 var data = new Xtf24Reader(transfer, new ByteArrayInputStream(parcels));
                 var ref = new Xtf24Reader(transfer, new ByteArrayInputStream(points))) {
                session.readInput(new InputDescriptor(new InputId("land"), InputRole.PRIMARY), data, TOKEN);
                session.readInput(new InputDescriptor(new InputId("LFP3"), InputRole.REFERENCE), ref, TOKEN);
                var report = session.finish(TOKEN);
                var sample = new Sample(System.nanoTime() - start, ALLOCATION.getCurrentThreadAllocatedBytes() - bytes,
                        storage.usage().bytes(), storage.scans, storage.loads);
                long checked = 0, undefined = 0, unsupported = 0, missing = 0;
                for (var row : report.coverage().constraints()) {
                    var name = plan.declarationName(row.constraint());
                    if (!name.toString().startsWith(checks + ".")) continue;
                    switch (row.status()) {
                        case CHECKED -> checked += row.occurrences();
                        case UNDEFINED_BY_DATA -> undefined += row.occurrences();
                        case UNSUPPORTED_VALUE -> unsupported += row.occurrences();
                        case MISSING_RUNTIME_CONTEXT -> missing += row.occurrences();
                        default -> throw new AssertionError(row);
                    }
                }
                if (report.detectedDiagnostics() != 0 || report.inspectedObjects() != 12582
                        || checked != List.of(0, 2940, 5878, 7336).get(stage)
                        || unsupported != List.of(0, 5874, 1470, 0).get(stage)
                        || undefined != (stage < 2 ? 0 : 1466) || missing != (stage == 3 ? 12 : 0)) {
                    throw new AssertionError("Unexpected parcel coverage at stage " + stage + " " + report.examples()
                            + " " + checked + "/" + unsupported + "/" + undefined + "/" + missing);
                }
                return sample;
            }
        });
    }

    private static void references() throws Exception {
        var dir = Models.HOME.resolve("testsuite");
        var model = "DMAV_FixpunkteAVKategorie3_V1_1";
        var checks = Models.profile("strict").validationModels(List.of(model));
        var schema = Models.compile(Models.STRICT, checks);
        var primary = schema.queries().findQualifiedName(QualifiedName.of(model));
        var roots = TransferModels.withReferences(schema, List.of(model));
        var transfer = ((TransferPlanningResult.Ready) TransferPlanner.plan(schema, TransferPlanner.Names.ORIGINAL, roots)).plan();
        var bindings = Models.bindings(schema).withGeometry(JtsGeometryEngine.standard());
        var plan = ((ValidationPlanningResult.Ready) ValidationPlanner.plan(transfer, ValidationProfile.DATASET,
                bindings, primary, schema.rootModels())).plan();
        var mappingReader = new ReferenceDataMapping.Reader(TOKEN);
        var points = Models.DATA.resolve("FixpunkteKategorie3.xtf");
        var zones = Models.DATA.resolve("Toleranzstufen.xtf").toRealPath();
        measure(List.of("direct", "mapping", "ilidata"), 4, 9, mode -> {
            long bytes = ALLOCATION.getCurrentThreadAllocatedBytes();
            long start = System.nanoTime();
            try (var storage = new Storage();
                 var session = DatasetValidator.session(plan, DatasetOptions.defaults(), storage)) {
                var observed = new PrimaryTopics(plan);
                var index = new DatasetIndex(mode == 2 ? List.of(dir) : List.of(), TOKEN);
                var mapping = mode == 0 ? null : mappingReader.read(List.of(dir.resolve(mode == 1
                        ? "mappings/FixpunkteKategorie3.xtf" : "mappings/Fixpunkte-Katalog.xtf")), TOKEN);
                try (var reader = new Xtf24Reader(transfer, Files.newInputStream(points))) {
                    reader.observeEvents((e, token) -> {
                        if (e instanceof TransferEvent.StartBasket b) observed.observe(InputRole.PRIMARY, b);
                    });
                    session.readInput(new InputDescriptor(new InputId("points"), InputRole.PRIMARY), reader, TOKEN);
                }
                var paths = mode == 0 ? List.of(zones) : ReferenceDataResolver.select(mapping, index, Optional.empty(),
                        observed.names(), TOKEN).files();
                if (!paths.equals(List.of(zones))) throw new AssertionError(paths);
                for (Path path : paths) {
                    try (var reader = new Xtf24Reader(transfer, Files.newInputStream(path))) {
                        session.readInput(new InputDescriptor(new InputId("zones"), InputRole.REFERENCE), reader, TOKEN);
                    }
                }
                var result = session.finish(TOKEN);
                var sample = new Sample(System.nanoTime() - start, ALLOCATION.getCurrentThreadAllocatedBytes() - bytes,
                        storage.usage().bytes(), storage.scans, storage.loads);
                var rules = new HashSet<String>();
                for (var count : result.coverage().constraints()) {
                    var name = plan.declarationName(count.constraint());
                    if (!name.toString().startsWith(checks.getFirst() + ".")) continue;
                    rules.add(name.last());
                    if (count.status() == ValidationCoverage.ConstraintStatus.CHECKED) continue;
                    if (count.status() != ValidationCoverage.ConstraintStatus.UNDEFINED_BY_DATA ||
                            !name.last().equals("CH031151") || count.occurrences() != 1) throw new AssertionError(count);
                }
                if (result.detectedDiagnostics() != 0 || result.inspectedObjects() != 119 || rules.size() != 22)
                    throw new AssertionError(result.examples() + " " + rules);
                return sample;
            } catch (IOException problem) {
                throw new UncheckedIOException(problem);
            }
        });
    }

    private static void einzelobjekte() throws Exception {
        var dir = Models.DATA;
        var model = "DMAV_Einzelobjekte_V1_1";
        var checks = "DMAV_Einzelobjekte_Validierung_ElementCount_V1_1";
        var schema = Models.compile(model, checks);
        var primary = schema.queries().findQualifiedName(QualifiedName.of(model));
        var additional = schema.queries().findQualifiedName(QualifiedName.of(checks));
        var transfer = ((TransferPlanningResult.Ready) TransferPlanner.plan(schema, TransferPlanner.Names.ORIGINAL, primary)).plan();
        var registry = new FunctionRegistry(schema);
        new ObjectPoolFunctions().register(registry);
        new DmavTopologyFunctions().register(registry);
        var bindings = registry.bindings().withGeometry(JtsGeometryEngine.standard());
        var plans = new ArrayList<ValidationPlan>();
        for (var selection : List.of(List.<guru.interlis.model.SymbolRef>of(), additional)) {
            var result = ValidationPlanner.plan(transfer, ValidationProfile.DATASET, bindings, primary, selection);
            plans.add(((ValidationPlanningResult.Ready) result).plan());
        }
        var bytes = Files.readAllBytes(dir.resolve("Einzelobjekte.xtf"));
        measure(List.of("baseline", checks), 5, 9, n -> run(transfer, plans.get(n), bytes, n != 0));
    }

    private static void perimeter(boolean landCover) throws Exception {
        var dir = Models.DATA;
        var checks = new ArrayList<String>();
        var models = new ArrayList<String>();
        var files = new ArrayList<byte[]>();
        if (landCover) {
            checks.addAll(List.of("DMAV_Bodenbedeckung_Validierung_V1_1", "DMAV_HoheitsgrenzenAV_Validierung_V1_0"));
            models.addAll(List.of("DMAV_Bodenbedeckung_V1_1", "DMAV_HoheitsgrenzenAV_V1_0"));
            files.add(Files.readAllBytes(dir.resolve("Bodenbedeckung.xtf")));
            files.add(Files.readAllBytes(dir.resolve("HoheitsgrenzenAV.xtf")));
        }
        checks.addAll(List.of("DMAV_Toleranzstufen_Validierung_V1_1", "DMAV_Nomenklatur_Validierung_V1_1"));
        models.addAll(List.of("DMAV_Toleranzstufen_V1_1", "DMAV_Nomenklatur_V1_1", "DMAV_Grundstuecke_V1_1"));
        files.add(Files.readAllBytes(dir.resolve("Toleranzstufen.xtf")));
        files.add(Files.readAllBytes(dir.resolve("Nomenklatur.xtf")));
        files.add(Files.readAllBytes(dir.resolve("../references/dmav/Grundstuecke.xtf")));
        if (landCover) {
            models.add("DMAV_FixpunkteAVKategorie3_V1_1");
            files.add(Files.readAllBytes(dir.resolve("FixpunkteKategorie3.xtf")));
        }
        var schema = Models.compile(Models.STRICT, checks);
        var roots = models.stream().map(n -> schema.queries().findQualifiedName(QualifiedName.of(n)).getFirst()).toList();
        var transfer = ((TransferPlanningResult.Ready) TransferPlanner.plan(schema, TransferPlanner.Names.ORIGINAL, roots)).plan();
        var registry = new FunctionRegistry(schema);
        new ObjectPoolFunctions().register(registry);
        new DmavTopologyFunctions().register(registry);
        var bindings = registry.bindings().withGeometry(JtsGeometryEngine.standard());
        var plans = new ArrayList<ValidationPlan>();
        var masks = landCover ? List.of(0, 1, 2, 3, 15) : List.of(0, 1, 2, 3);
        for (var mask : masks) {
            var views = java.util.stream.IntStream.range(0, checks.size()).filter(i -> (mask & (1 << i)) != 0)
                    .mapToObj(checks::get).map(n -> schema.queries().findQualifiedName(QualifiedName.of(n)).getFirst()).toList();
            var result = ValidationPlanner.plan(transfer, ValidationProfile.DATASET, bindings, roots.subList(0, checks.size()), views);
            plans.add(((ValidationPlanningResult.Ready) result).plan());
        }
        var labels = landCover ? List.of("baseline", "Bodenbedeckung", "Hoheitsgrenzen", "both", "all four")
                : List.of("baseline", "Toleranzstufen", "Nomenklatur", "both");
        measure(labels, landCover ? 2 : 3, landCover ? 3 : 7, n -> {
            var plan = plans.get(n);
            long bytes = ALLOCATION.getCurrentThreadAllocatedBytes();
            long start = System.nanoTime();
            try (var storage = new Storage();
                 var session = DatasetValidator.session(plan, DatasetOptions.defaults(), storage)) {
                for (int i = 0; i < files.size(); i++) {
                    var role = i >= checks.size() ? InputRole.REFERENCE : InputRole.PRIMARY;
                    try (var reader = new Xtf24Reader(transfer, new ByteArrayInputStream(files.get(i)))) {
                        session.readInput(new InputDescriptor(new InputId("input" + i), role), reader, TOKEN);
                    }
                }
                var report = session.finish(TOKEN);
                var sample = new Sample(System.nanoTime() - start, ALLOCATION.getCurrentThreadAllocatedBytes() - bytes,
                        storage.usage().bytes(), storage.scans, storage.loads);
                int actual = 0;
                long missing = 0;
                for (var count : report.coverage().constraints()) {
                    var name = plan.declarationName(count.constraint()).last();
                    if (name.equals("CH043452") && count.status() == ValidationCoverage.ConstraintStatus.MISSING_RUNTIME_CONTEXT) {
                        missing += count.occurrences();
                        continue;
                    }
                    if (count.status() != ValidationCoverage.ConstraintStatus.CHECKED) throw new AssertionError(count);
                    int bit = switch (name) {
                        case "CH043451" -> 1;
                        case "CH113051" -> 2;
                        case "CH160351" -> landCover ? 4 : 1;
                        case "CH070951" -> landCover ? 8 : 2;
                        default -> 0;
                    };
                    if (bit != 0 && count.occurrences() != 1) throw new AssertionError(count);
                    actual |= bit;
                }
                if (actual != masks.get(n) || missing != (landCover && (actual & 1) != 0 ? 3861 : 0)
                        || report.detectedDiagnostics() != 0 || report.inspectedObjects() != (landCover ? 5607 : 190)) {
                    throw new AssertionError(report);
                }
                return sample;
            }
        });
    }

    private static void measure(List<String> names, int warmup, int runs, java.util.function.IntFunction<Sample> run) {
        var samples = new Sample[names.size()][runs];
        for (int r = 0; r < warmup + runs; r++) {
            for (int j = 0; j < names.size(); j++) {
                int n = (r + j) % names.size();
                var sample = run.apply(n);
                if (r >= warmup) samples[n][r - warmup] = sample;
            }
        }
        for (int n = 0; n < names.size(); n++) {
            var times = Arrays.stream(samples[n]).mapToLong(Sample::nanos).sorted().toArray();
            var bytes = Arrays.stream(samples[n]).mapToLong(Sample::allocated).sorted().toArray();
            var sample = samples[n][0];
            System.out.printf(Locale.ROOT, "%s %.2f ms, %d bytes allocated, %d stored, %d scans, %d payload loads%n",
                    names.get(n), times[runs / 2] / 1e6, bytes[runs / 2], sample.stored(), sample.scans(), sample.loads());
        }
    }
}
