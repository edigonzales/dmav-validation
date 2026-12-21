package guru.interlis.gwr;

import guru.interlis.execution.CancellationToken;
import guru.interlis.model.TypeKind;
import guru.interlis.transfer.TransferValue;
import guru.interlis.validation.*;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Register lookups for IliValidGwr_V1_0, with session-local municipality indexes. */
public final class GwrFunctions implements ValidationFunctionProvider {
    private final GwrSource source;

    /** ServiceLoader entry point. The distribution supplies the explicit local database path. */
    public GwrFunctions() {
        this(new SqliteGwrSource(Path.of(Objects.requireNonNull(System.getProperty("guru.interlis.gwr.database"),
                "Missing guru.interlis.gwr.database"))));
    }

    /** Registers the supplied non-null, read-only source for SDK use. */
    public GwrFunctions(GwrSource source) {
        this.source = Objects.requireNonNull(source);
    }

    @Override public void register(FunctionRegistry registry) {
        if (registry.hasModel("IliValidGwr_V1_0", "20250811")) {
            registry.register("IliValidGwr_V1_0.egidExistsInGWR", "20250811",
                    List.of(TypeKind.NUMERIC, TypeKind.NUMERIC), TypeKind.BOOLEAN,
                    "guru.interlis.gwr", "1", new Exists(source));
        }
    }

    private record Buildings(Set<Integer> ids) { }

    private record Exists(GwrSource source) implements ValidationFunction {
        @Override public boolean requiresDataset() { return true; }
        @Override public boolean deterministic() { return true; }

        @Override public TransferValue evaluate(List<TransferValue> arguments, FunctionContext context,
                                                CancellationToken cancellation) {
            if (!(arguments.get(0) instanceof TransferValue.NumberValue egid)
                    || !(arguments.get(1) instanceof TransferValue.NumberValue number))
                return TransferValue.Undefined.INSTANCE;
            int municipality = number.exactValue().intValueExact();
            var buildings = context.prepareArgument(1, municipality, Buildings.class,
                    () -> new Buildings(source.buildings(municipality, cancellation)));
            return new TransferValue.BooleanValue(buildings.ids().contains(egid.exactValue().intValueExact()));
        }
    }
}
