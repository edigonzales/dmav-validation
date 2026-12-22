package guru.interlis.dmav.topology;

import guru.interlis.execution.CancellationToken;
import guru.interlis.model.AttributeSymbol;
import guru.interlis.model.CompiledSchema;
import guru.interlis.model.CoordinateType;
import guru.interlis.model.FunctionCallExpression;
import guru.interlis.model.GeometryType;
import guru.interlis.model.SymbolRef;
import guru.interlis.model.SymbolValueExpression;
import guru.interlis.model.TypeDescriptor;
import guru.interlis.model.TypeRef;
import guru.interlis.model.query.TypeRelations;
import guru.interlis.transfer.TransferGeometry;
import guru.interlis.transfer.TransferValue;
import guru.interlis.validation.FunctionContext;
import guru.interlis.validation.FunctionArguments;
import guru.interlis.validation.FunctionRegistry;
import guru.interlis.validation.GeometryEngine;
import guru.interlis.validation.ValidationFunction;
import guru.interlis.validation.ValidationFunctionProvider;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.function.IntConsumer;

import static guru.interlis.model.TypeKind.*;

/** Bound DMAV point, boundary and combined surface predicates. */
public final class DmavTopologyFunctions implements ValidationFunctionProvider {
    private final IntConsumer pointIndexBuilt;

    /** Creates a stateless provider. Registration is limited to the supported model version. */
    public DmavTopologyFunctions() { this(size -> {}); }

    /**
     * Reports the number of distinct positions once per completed reference index.
     * The non-null observer runs synchronously and must support concurrent sessions
     * if the host shares a plan. It receives no coordinates or object identifiers.
     */
    public DmavTopologyFunctions(IntConsumer pointIndexBuilt) {
        this.pointIndexBuilt = java.util.Objects.requireNonNull(pointIndexBuilt);
    }

    private static final String MODEL = "KGKCGC_DMAVTYM_Topologie_V1_1";
    private static final String VERSION = "2026-02-26";

    @Override public void register(FunctionRegistry registry) {
        if (registry.hasModel("DMAVTYM_Topologie_V1_0", "2024-05-15")) {
            registry.register("DMAVTYM_Topologie_V1_0.covers", "2024-05-15",
                    List.of(OBJECT_SET, ATTRIBUTE_PATH, STRUCTURE_VALUE, ATTRIBUTE_PATH),
                    BOOLEAN, "guru.interlis.dmav.topology", "1", new Coverage(false, null, null));
        }
        String references = "DMAV_Gebaeudeadressen_Funktionen_V1_0";
        if (registry.hasModel(references, "2026-12-22")) {
            registry.register(references + ".uniqueZip", "2026-12-22", List.of(COLLECTION), REFERENCE,
                    "guru.interlis.dmav.references", "1", new UniqueReference());
        }
        var local = VERSION + "-interlis-java.1";
        var version = registry.hasModel(MODEL, local) ? local : VERSION;
        if (!registry.hasModel(MODEL, version)) return;
        if (version.equals(local)) {
            registry.register(MODEL + ".isGeometrySpatiallyEqual", local,
                    List.of(OBJECT_SET, ATTRIBUTE_PATH, COLLECTION, ATTRIBUTE_PATH, NUMERIC),
                    BOOLEAN, "guru.interlis.dmav.topology", "1", new SpatialEquality(null, null));
        }
        registry.register(MODEL + ".pointInPoints", version,
                List.of(STRUCTURE_VALUE, ATTRIBUTE_PATH, STRUCTURE_VALUE, ATTRIBUTE_PATH),
                BOOLEAN, "guru.interlis.dmav.topology", "2", new Points(null, null, false, pointIndexBuilt));
        registry.register(MODEL + ".coversWithTolerance", version,
                List.of(STRUCTURE_VALUE, ATTRIBUTE_PATH, STRUCTURE_VALUE, ATTRIBUTE_PATH, NUMERIC),
                BOOLEAN, "guru.interlis.dmav.topology", "1", new Coverage(true, null, null));
        registry.register(MODEL + ".geometricFilter", version,
                List.of(STRUCTURE_VALUE, ATTRIBUTE_PATH, COLLECTION, ATTRIBUTE_PATH),
                COLLECTION, "guru.interlis.dmav.topology", "1", new GeometricFilter(null, null));
        registry.register(MODEL + ".isInside", version,
                List.of(STRUCTURE_VALUE, ATTRIBUTE_PATH, STRUCTURE_VALUE, ATTRIBUTE_PATH),
                BOOLEAN, "guru.interlis.dmav.topology", "1", new Inside());
    }

    private static Field field(CompiledSchema schema, FunctionCallExpression call, int index) {
        var graph = schema.semanticGraph();
        if (!(graph.expression(call.children().get(index)).orElseThrow() instanceof SymbolValueExpression symbol)
                || !(graph.symbol(symbol.target()).orElseThrow() instanceof AttributeSymbol attribute)) return null;
        var type = new TypeRelations(graph).resolveAliases(new TypeRef(schema.snapshotId(), attribute.declaredType()));
        return new Field(new SymbolRef(schema.snapshotId(), attribute.id()),
                graph.type(type.known().orElseThrow().effectiveType()).orElseThrow());
    }

    private static final class UniqueReference implements ValidationFunction {
        @Override public boolean requiresDataset() { return true; }
        @Override public TransferValue evaluate(List<TransferValue> args, FunctionContext context, CancellationToken token) {
            return context.uniqueReference(args.getFirst());
        }
    }

    private record GeometricFilter(SymbolRef coordinate, SymbolRef surface) implements ValidationFunction.WithObjectSets {
        @Override public boolean acceptsPopulation(int index) { return index == 2; }

        @Override public ValidationFunction prepare(CompiledSchema schema, FunctionCallExpression call) {
            var a = field(schema, call, 1);
            var b = field(schema, call, 3);
            if (a == null || b == null || !(a.type() instanceof CoordinateType point) || point.dimensions() < 2
                    || point.multiCoordinate() || !(b.type() instanceof GeometryType)) return this;
            return new GeometricFilter(a.reference(), b.reference());
        }

        @Override public TransferValue evaluateSets(FunctionArguments args, FunctionContext context, CancellationToken token) {
            if (coordinate == null) return context.unsupported();
            if (!(args.value(0) instanceof TransferValue.Structured row)
                    || !(context.attribute(row, coordinate) instanceof TransferGeometry.Coordinate point))
                return TransferValue.Undefined.INSTANCE;
            return args.coveringObjects(2, surface, point, context);
        }
    }

    private static final class Inside implements ValidationFunction {
        @Override public boolean requiresDataset() { return true; }

        @Override public ValidationFunction prepare(CompiledSchema schema, FunctionCallExpression call) {
            var point = field(schema, call, 1);
            var surface = field(schema, call, 3);
            if (point == null || surface == null || !(point.type() instanceof CoordinateType coordinate)
                    || coordinate.dimensions() < 2 || coordinate.multiCoordinate()
                    || !(surface.type() instanceof GeometryType)) return this;
            var minimum = coordinate.axes().getFirst().minimum();
            if (minimum.isEmpty()) return this;
            // Squaring q / sqrt(2) avoids rounding the tolerance at the boundary.
            var quantum = minimum.orElseThrow().exactValue().ulp();
            return new BoundInside(point.reference(), surface.reference(), quantum.pow(2).divide(BigDecimal.TWO));
        }

        @Override public TransferValue evaluate(List<TransferValue> args, FunctionContext context, CancellationToken token) {
            return context.unsupported();
        }
    }

    private record XY(BigDecimal x, BigDecimal y) {
        XY(TransferGeometry.Coordinate point) {
            this(point.ordinates().get(0).exactValue().stripTrailingZeros(),
                    point.ordinates().get(1).exactValue().stripTrailingZeros());
        }
    }

    private record PointIndex(HashSet<XY> points, boolean complete) {
        boolean contains(TransferGeometry value, FunctionContext context) {
            return switch (value) {
                case TransferGeometry.Coordinate point -> points.contains(new XY(point));
                case TransferGeometry.Polyline line -> line(line, context);
                case TransferGeometry.Surface surface -> surface(surface, context);
                case TransferGeometry.MultiPolyline lines -> lines.lines().stream().allMatch(l -> line(l, context));
                case TransferGeometry.MultiSurface surfaces -> surfaces.surfaces().stream().allMatch(s -> surface(s, context));
                case TransferGeometry.MultiCoordinate ignored -> {
                    context.unsupported();
                    yield false;
                }
            };
        }

        private boolean surface(TransferGeometry.Surface surface, FunctionContext context) {
            if (!ring(surface.shell(), context)) return false;
            for (var hole : surface.holes()) if (!ring(hole, context)) return false;
            return true;
        }

        private boolean ring(TransferGeometry.Ring ring, FunctionContext context) {
            for (var line : ring.lines()) if (!line(line, context)) return false;
            return true;
        }

        private boolean line(TransferGeometry.Polyline line, FunctionContext context) {
            for (var part : line.parts()) {
                if (!points.contains(new XY(part.start()))) return false;
                for (var segment : part.segments()) {
                    context.checkpoint();
                    // An arc support determines curvature. Only segment endpoints are survey points.
                    if (!points.contains(new XY(segment.end()))) return false;
                }
            }
            return true;
        }
    }

    private record Points(SymbolRef point, SymbolRef reference, boolean projected, IntConsumer indexBuilt) implements ValidationFunction {
        @Override public boolean requiresDataset() { return true; }

        @Override public ValidationFunction prepare(CompiledSchema schema, FunctionCallExpression call) {
            var a = field(schema, call, 1);
            if (a == null || !(a.type() instanceof GeometryType
                    || a.type() instanceof CoordinateType c && !c.multiCoordinate())) return this;
            var b = field(schema, call, 3);
            if (b != null && b.type() instanceof CoordinateType c && !c.multiCoordinate()) {
                return new Points(a.reference(), b.reference(), false, indexBuilt);
            }
            if (schema.semanticGraph().expression(call.children().get(3)).orElseThrow()
                    instanceof guru.interlis.model.UndefinedExpression) {
                var field = schema.queries().findQualifiedName(
                        guru.interlis.model.QualifiedName.of("Elements_V1_0", "ProjectedCoord2", "Value"));
                if (field.size() == 1) return new Points(a.reference(), field.getFirst(), true, indexBuilt);
            }
            return this;
        }

        @Override public TransferValue evaluate(List<TransferValue> args, FunctionContext context, CancellationToken token) {
            if (point == null) return context.unsupported();
            if (args.getFirst() == TransferValue.Undefined.INSTANCE) return TransferValue.Undefined.INSTANCE;
            if (args.get(2) == TransferValue.Undefined.INSTANCE) return new TransferValue.BooleanValue(false);
            var index = context.prepareArgument(2, reference, PointIndex.class, () -> build(args.get(2), context));
            for (var item : objects(args.getFirst())) {
                if (!(item instanceof TransferValue.Structured row)) return context.unsupported();
                var value = context.attribute(row, point);
                if (value == TransferValue.Undefined.INSTANCE) return value;
                if (!(value instanceof TransferGeometry geometry)) return context.unsupported();
                if (!index.contains(geometry, context)) {
                    return index.complete() ? new TransferValue.BooleanValue(false) : context.unsupported();
                }
            }
            return new TransferValue.BooleanValue(true);
        }

        private PointIndex build(TransferValue source, FunctionContext context) {
            var rows = objects(source);
            var points = HashSet.<XY>newHashSet(rows.size());
            boolean complete = true;
            for (var item : rows) {
                context.checkpoint();
                if (!(item instanceof TransferValue.Structured row)) {
                    context.unsupported();
                    continue;
                }
                var value = projected ? row.values().get(reference) : context.attribute(row, reference);
                if (value instanceof TransferGeometry.Coordinate position) points.add(new XY(position));
                else complete = false;
            }
            indexBuilt.accept(points.size());
            return new PointIndex(points, complete);
        }
    }

    private static List<TransferValue> objects(TransferValue value) {
        return value instanceof TransferValue.Repeated bag ? bag.values() : List.of(value);
    }

    private record Coverage(boolean tolerant, SymbolRef reference, SymbolRef target)
            implements ValidationFunction.WithObjectSets {
        @Override public ValidationFunction prepare(CompiledSchema schema, FunctionCallExpression call) {
            var a = field(schema, call, 1);
            var b = field(schema, call, 3);
            if (a == null || b == null || !(a.type() instanceof GeometryType) || !(b.type() instanceof GeometryType)) {
                return this;
            }
            return new Coverage(tolerant, a.reference(), b.reference());
        }

        @Override public TransferValue evaluateSets(FunctionArguments args, FunctionContext context, CancellationToken token) {
            if (reference == null || context.geometry().isEmpty()) return context.unsupported();
            if (!(args.value(2) instanceof TransferValue.Structured object)) return context.unsupported();
            var value = context.attribute(object, target);
            if (value == TransferValue.Undefined.INSTANCE) return value;
            if (!(value instanceof TransferGeometry geometry)) return context.unsupported();
            var lines = context.geometryInput(object, target, geometry);
            var index = context.prepareArgument(0, reference, GeometryEngine.LineIndex.class, () -> prepare(args, context));
            GeometryEngine.Check check;
            if (tolerant) {
                if (!(args.value(4) instanceof TransferValue.NumberValue distance)
                        || distance.exactValue().signum() < 0) return TransferValue.Undefined.INSTANCE;
                check = index.coversWithTolerance(lines, distance.exactValue(), context::checkpoint);
            } else {
                check = index.covers(lines, context::checkpoint);
            }
            return switch (check) {
                case VALID -> new TransferValue.BooleanValue(true);
                case INVALID -> new TransferValue.BooleanValue(false);
                default -> context.unsupported();
            };
        }

        private GeometryEngine.LineIndex prepare(FunctionArguments args, FunctionContext context) {
            var inputs = new ArrayList<GeometryEngine.Input>();
            if (args.isObjectSet(0)) {
                args.forEachObject(0, row -> {
                    if (row.attribute(reference) instanceof TransferGeometry geometry) {
                        inputs.add(row.geometryInput(reference, geometry));
                    } else row.unsupported();
                });
            } else {
                for (var item : objects(args.value(0))) {
                    if (item instanceof TransferValue.Structured row
                            && context.attribute(row, reference) instanceof TransferGeometry geometry) {
                        inputs.add(context.geometryInput(row, reference, geometry));
                    } else context.unsupported();
                }
            }
            var index = context.geometry().orElseThrow().prepareLines(inputs, context::checkpoint);
            if (index.isEmpty()) context.unsupported();
            return index.orElseThrow();
        }
    }

    private record SpatialEquality(SymbolRef left, SymbolRef right) implements ValidationFunction.WithObjectSets {
        @Override public ValidationFunction prepare(CompiledSchema schema, FunctionCallExpression call) {
            var a = field(schema, call, 1);
            var b = field(schema, call, 3);
            if (a == null || b == null || !(a.type() instanceof GeometryType) || !(b.type() instanceof GeometryType)) {
                return this;
            }
            return new SpatialEquality(a.reference(), b.reference());
        }

        @Override public TransferValue evaluateSets(FunctionArguments args, FunctionContext context, CancellationToken token) {
            if (left == null || !args.isObjectSet(0) || !(args.value(2) instanceof TransferValue.Repeated selection)
                    || !(args.value(4) instanceof TransferValue.NumberValue distance)
                    || distance.exactValue().signum() < 0 || context.geometry().isEmpty()) return context.unsupported();
            var engine = context.geometry().orElseThrow();
            var reference = context.prepareArgument(2, right, GeometryEngine.SurfaceUnion.class, () -> {
                var inputs = new ArrayList<GeometryEngine.Input>(selection.values().size());
                for (var value : selection.values()) {
                    context.checkpoint();
                    if (value instanceof TransferValue.Structured object
                            && context.attribute(object, right) instanceof TransferGeometry geometry) {
                        inputs.add(context.geometryInput(object, right, geometry));
                    } else context.unsupported();
                }
                return union(engine, inputs, context);
            });
            var inputs = new ArrayList<GeometryEngine.Input>();
            args.forEachObject(0, row -> {
                if (row.attribute(left) instanceof TransferGeometry geometry) {
                    inputs.add(row.geometryInput(left, geometry));
                } else row.unsupported();
            });
            var subject = union(engine, inputs, context);
            var control = new GeometryEngine.Control(context::checkpoint,
                    finding -> finding.geometryEvidence().ifPresent(context::evidence));
            return switch (subject.spatiallyEquals(reference, distance.exactValue(), control)) {
                case VALID -> new TransferValue.BooleanValue(true);
                case INVALID -> new TransferValue.BooleanValue(false);
                default -> context.unsupported();
            };
        }

        private GeometryEngine.SurfaceUnion union(GeometryEngine engine, List<GeometryEngine.Input> inputs,
                                                  FunctionContext context) {
            var prepared = engine.prepareSurfaceUnion(inputs, context::checkpoint);
            if (prepared.isEmpty()) context.unsupported();
            return prepared.orElseThrow();
        }
    }

    private record Field(SymbolRef reference, TypeDescriptor type) { }
    // A row's horizontal and vertical rules query the same surface set and coordinate.
    // Keep just the last result per selection, bounded independently of the point count.
    private static final class Selection {
        private final Optional<GeometryEngine.SurfaceIndex> index;
        private TransferGeometry.Coordinate lastPoint;
        private BigDecimal lastLimit;
        private TransferValue lastValue;

        Selection(Optional<GeometryEngine.SurfaceIndex> index) {
            this.index = index;
        }

        TransferValue covers(TransferGeometry.Coordinate point, BigDecimal limit, FunctionContext context) {
            if (index.isEmpty()) return context.unsupported();
            if (point.equals(lastPoint) && limit.equals(lastLimit)) return lastValue;
            var result = index.orElseThrow().covers(point, limit, context::checkpoint);
            if (result.isEmpty()) return context.unsupported();
            lastPoint = point;
            lastLimit = limit;
            lastValue = new TransferValue.BooleanValue(result.orElseThrow());
            return lastValue;
        }
    }

    private record BoundInside(SymbolRef pointField, SymbolRef surfaceField, BigDecimal toleranceSquared)
            implements ValidationFunction {
        @Override public TransferValue evaluate(List<TransferValue> args, FunctionContext context, CancellationToken token) {
            var first = args.getFirst();
            if (first instanceof TransferValue.Repeated set && set.values().size() == 1) first = set.values().getFirst();
            if (!(first instanceof TransferValue.Structured object)
                    || !(context.attribute(object, pointField) instanceof TransferGeometry.Coordinate point)
                    || args.get(2) == TransferValue.Undefined.INSTANCE) return TransferValue.Undefined.INSTANCE;
            var selection = context.prepareArgument(2, surfaceField, Selection.class, () -> prepare(args.get(2), context));
            return selection.covers(point, toleranceSquared, context);
        }

        private Selection prepare(TransferValue input, FunctionContext context) {
            var objects = input instanceof TransferValue.Repeated set ? set.values() : List.of(input);
            if (objects.isEmpty()) return new Selection(Optional.of((point, tolerance, visit) -> Optional.of(false)));
            var surfaces = new ArrayList<GeometryEngine.Input>(objects.size());
            for (var item : objects) {
                context.checkpoint();
                if (!(item instanceof TransferValue.Structured row)
                        || !(context.attribute(row, surfaceField) instanceof TransferGeometry geometry)) {
                    return new Selection(Optional.empty());
                }
                surfaces.add(context.geometryInput(surfaceField, geometry));
            }
            return new Selection(context.geometry().flatMap(engine ->
                    engine.prepareSurfaces(surfaces, context::checkpoint)));
        }
    }
}
