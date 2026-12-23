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

    /** Opens one consistent read snapshot for the address profile. The session closes it. */
    default Snapshot open(CancellationToken token) {
        throw new UnsupportedOperationException("This source supplies only building identifiers");
    }

    /** One building row per entrance, or a null entrance for a building without one. */
    record Building(int egid, int municipality, int status, int category, Entrance entrance) {}
    /** A register entrance. A missing house number or street may be null. */
    record Entrance(int edid, String street, String number, int postcode, String locality, boolean official) {}

    /** Synchronous, session-owned selections. Postcode and identifier lookups cross municipal boundaries. */
    interface Snapshot extends AutoCloseable {
        void municipality(int bfs, java.util.function.Consumer<Building> visitor);
        void building(int egid, java.util.function.Consumer<Building> visitor);
        void postcode(int code, java.util.function.Consumer<Building> visitor);
        @Override void close();
    }
}
