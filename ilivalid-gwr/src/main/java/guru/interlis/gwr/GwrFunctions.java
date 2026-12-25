package guru.interlis.gwr;

import guru.interlis.execution.CancellationToken;
import guru.interlis.model.*;
import guru.interlis.transfer.TransferValue;
import guru.interlis.validation.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.*;
import static guru.interlis.model.TypeKind.*;
import static guru.interlis.transfer.TransferValue.Undefined.INSTANCE;

/** Shared, read-only register access. Each completed dataset owns its own snapshot. */
public final class GwrFunctions implements ValidationFunctionProvider {
    private static final String ORIGINAL = "IliValidGwr_V1_0";
    private static final String LOCAL = "IliValidGwrExtensions_V1_0";
    private final GwrSource source;

    /** ServiceLoader entry point. The distribution supplies the explicit local database path. */
    public GwrFunctions() {
        source = null;
    }

    /** Registers the supplied non-null, read-only source for SDK use. */
    public GwrFunctions(GwrSource source) { this.source = Objects.requireNonNull(source); }

    private static GwrSource configuredSource() {
        try {
            var path = GwrDump.database(System.getProperty("guru.interlis.gwr.source",
                    System.getProperty("guru.interlis.gwr.database", "auto")));
            for (String key : List.of("log", "xtflog")) {
                var log = System.getProperty("guru.interlis.gwr." + key);
                if (log != null && java.nio.file.Files.exists(Path.of(log)) && java.nio.file.Files.isSameFile(path, Path.of(log)))
                    throw new IllegalArgumentException("A log cannot overwrite the GWR database");
            }
            return new SqliteGwrSource(path);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException("GWR: " + e.getMessage(), e);
        }
    }

    @Override public void register(FunctionRegistry registry) {
        if (!registry.hasModel(ORIGINAL, "20250811")) return;
        var schema = registry.schema();
        var scope = schema.queries().findQualifiedName(QualifiedName.of("DMAV_GwrRuntime_V1_0", "Municipality"))
                .stream().findFirst();
        boolean addresses = registry.hasModel(LOCAL, "2026-12-23");
        if (source == null && scope.isEmpty() && System.getProperty("guru.interlis.gwr.database") == null) return;
        var access = new Access(source == null ? configuredSource() : source, scope, addresses);
        register(registry, ORIGINAL, "egidExistsInGWR", List.of(NUMERIC, NUMERIC), BOOLEAN, access, Op.EXISTS);
        register(registry, ORIGINAL, "edidExistsInGWR", List.of(NUMERIC, NUMERIC, NUMERIC), BOOLEAN, access, Op.PAIR);
        register(registry, ORIGINAL, "gebaeudeStatusGWR", List.of(NUMERIC), NUMERIC, access, Op.STATUS);
        register(registry, ORIGINAL, "gebaeudeCountEdidGWR", List.of(NUMERIC), NUMERIC, access, Op.COUNT);
        register(registry, ORIGINAL, "eingangStrassenbezeichnungGWR", List.of(NUMERIC, NUMERIC), TEXT, access, Op.STREET);
        registry.register(ORIGINAL + ".egidSetCompareGstatGWR", "20250811",
                List.of(OBJECT_SET, ATTRIBUTE_PATH, NUMERIC, COLLECTION), BOOLEAN, "guru.interlis.gwr", "2",
                new Complete(access, null));
        if (addresses) register(registry, LOCAL, "category", List.of(NUMERIC), NUMERIC, access, Op.CATEGORY);
        for (var model : addresses ? List.of(ORIGINAL, LOCAL) : List.of(ORIGINAL)) {
            register(registry, model, "strassenbezeichnungExistsInGWR", List.of(COLLECTION, NUMERIC), BOOLEAN, access, Op.NAMES);
            register(registry, model, "expectEgidEdidGWR", List.of(NUMERIC, NUMERIC, COLLECTION, TEXT, NUMERIC, TEXT, COLLECTION),
                    BOOLEAN, access, Op.IDENTIFIERS);
            register(registry, model, "expectAdresseGWR", List.of(COLLECTION, TEXT, NUMERIC, TEXT, NUMERIC, NUMERIC, COLLECTION),
                    BOOLEAN, access, Op.ADDRESS);
        }
    }

    private static void register(FunctionRegistry registry, String model, String name, List<TypeKind> types,
                                 TypeKind result, Access access, Op op) {
        registry.register(model + "." + name, model.equals(LOCAL) ? "2026-12-23" : "20250811",
                types, result, "guru.interlis.gwr", "2", new Lookup(access, op));
    }

    private enum Op { EXISTS, PAIR, STATUS, CATEGORY, COUNT, STREET, NAMES, IDENTIFIERS, ADDRESS }
    private record Buildings(Set<Integer> ids) {}
    private record Access(GwrSource source, Optional<SymbolRef> scope, boolean addresses) {
        GwrIndex index(FunctionContext context, CancellationToken token) {
            var index = context.sessionValue(this, GwrIndex.class, () -> new GwrIndex(source.open(token)));
            scope.flatMap(context::parameter).ifPresent(value -> index.municipality(integer(value)));
            return index;
        }
    }

    private static int integer(TransferValue value) {
        return ((TransferValue.NumberValue) value).exactValue().intValueExact();
    }
    private static String text(TransferValue value) {
        return value == INSTANCE ? null : ((TransferValue.Text) value).value();
    }
    private static TransferValue number(int value) {
        return new TransferValue.NumberValue(Integer.toString(value), BigDecimal.valueOf(value));
    }
    private static TransferValue bool(boolean value) { return new TransferValue.BooleanValue(value); }
    private static Set<Integer> states(TransferValue value) {
        var ids = new HashSet<Integer>();
        for (var item : ((TransferValue.Repeated) value).values()) ids.add(integer(item));
        return ids;
    }
    private static List<String> names(TransferValue value) {
        return ((TransferValue.Repeated) value).values().stream().map(GwrFunctions::text).toList();
    }

    private record Lookup(Access access, Op op) implements ValidationFunction {
        @Override public boolean requiresDataset() { return true; }
        @Override public TransferValue evaluate(List<TransferValue> a, FunctionContext c, CancellationToken token) {
            int optional = op == Op.IDENTIFIERS ? 3 : op == Op.ADDRESS ? 1 : -1;
            for (int i = 0; i < a.size(); i++) if (i != optional && a.get(i) == INSTANCE) return INSTANCE;
            if (op == Op.EXISTS && !access.addresses()) {
                int bfs = integer(a.get(1));
                var buildings = c.prepareArgument(1, bfs, Buildings.class,
                        () -> new Buildings(access.source().buildings(bfs, token)));
                return bool(buildings.ids().contains(integer(a.getFirst())));
            }
            var index = access.index(c, token);
            if (op == Op.NAMES) {
                var streets = index.municipality(integer(a.get(1)));
                var names = names(a.getFirst());
                return bool(!names.isEmpty() && streets.containsAll(names));
            }
            int id = integer(a.get(op == Op.ADDRESS ? 4 : 0));
            if (op == Op.IDENTIFIERS) {
                return bool(index.consistent(id, integer(a.get(1)), names(a.get(2)), text(a.get(3)),
                        integer(a.get(4)), text(a.get(5)), states(a.get(6))));
            }
            var building = index.building(id);
            if (op == Op.EXISTS || op == Op.PAIR) {
                return bool(building != null && building.municipality() == integer(a.getLast())
                        && (op == Op.EXISTS || index.entrance(id, integer(a.get(1))) != null));
            }
            if (op == Op.COUNT) return index.count(id) > 99 ? c.unsupported() : number(index.count(id));
            if (building == null) return INSTANCE;
            if (op == Op.STATUS) return number(building.status());
            if (op == Op.CATEGORY) return number(building.category());
            var e = index.entrance(id, integer(a.get(op == Op.ADDRESS ? 5 : 1)));
            if (e == null) return INSTANCE;
            if (op == Op.STREET) return e.street() == null ? INSTANCE : new TransferValue.Text(e.street());
            if (states(a.getLast()).contains(building.status())) return bool(true);
            var house = text(a.get(1));
            var expected = !e.official() && house == null ? null : e.number();
            var address = new GwrIndex.Address(e.street(), expected, e.postcode(), e.locality());
            return bool(names(a.getFirst()).stream().anyMatch(street ->
                    address.equals(new GwrIndex.Address(street, house, integer(a.get(2)), text(a.get(3))))));
        }
    }

    private record Complete(Access access, SymbolRef field) implements ValidationFunction.WithObjectSets {
        @Override public ValidationFunction prepare(CompiledSchema schema, FunctionCallExpression call) {
            var path = schema.semanticGraph().expression(call.children().get(1)).orElseThrow();
            return path instanceof SymbolValueExpression symbol
                    ? new Complete(access, new SymbolRef(schema.snapshotId(), symbol.target())) : this;
        }
        @Override public TransferValue evaluateSets(FunctionArguments args, FunctionContext c, CancellationToken token) {
            if (field == null) return c.unsupported();
            if (args.value(2) == INSTANCE || args.value(3) == INSTANCE) return INSTANCE;
            var ids = new HashSet<Integer>();
            args.forEachObject(0, row -> {
                var id = row.attribute(field);
                if (id != INSTANCE) ids.add(integer(id));
            });
            return bool(access.index(c, token).complete(integer(args.value(2)), ids, states(args.value(3))));
        }
    }
}
