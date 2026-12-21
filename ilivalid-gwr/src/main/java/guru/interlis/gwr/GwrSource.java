package guru.interlis.gwr;

import guru.interlis.execution.CancellationToken;

import java.util.Set;

/** A host-supplied building register. Implementations may be shared by concurrent sessions. */
@FunctionalInterface
public interface GwrSource {
    /**
     * Reads all EGIDs in one municipality. The result is never null and must remain stable.
     * Report unavailable data as an exception, not as an empty municipality.
     */
    Set<Integer> buildings(int municipality, CancellationToken cancellation);
}
