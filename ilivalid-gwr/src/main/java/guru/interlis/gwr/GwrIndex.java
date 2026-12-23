package guru.interlis.gwr;

import java.util.*;
import guru.interlis.gwr.GwrSource.*;

/** Municipal population plus selective lookups beyond its boundary, confined to one session. */
final class GwrIndex implements AutoCloseable {
    record Address(String street, String number, int postcode, String locality) {
        Address {
            street = street == null ? null : street.toUpperCase(Locale.ROOT);
            number = number == null ? "" : number.strip().toUpperCase(Locale.ROOT);
        }
    }
    private record Candidate(int egid, int edid, int status) {}
    private final Snapshot source;
    private final Map<Integer, Building> buildings = new HashMap<>();
    private final Map<Long, Entrance> entrances = new HashMap<>();
    private final Map<Integer, Integer> counts = new HashMap<>();
    private final Map<Integer, Set<String>> streets = new HashMap<>();
    private final Map<Address, List<Candidate>> addresses = new HashMap<>();
    private final Set<Integer> postcodes = new HashSet<>();

    GwrIndex(Snapshot source) { this.source = source; }

    private static long key(int egid, int edid) {
        return ((long) egid << 32) | Integer.toUnsignedLong(edid);
    }

    private void add(Building row) {
        buildings.putIfAbsent(row.egid(), row);
        var entrance = row.entrance();
        if (entrance == null) return;
        long key = key(row.egid(), entrance.edid());
        var previous = entrances.putIfAbsent(key, entrance);
        if (previous == null) counts.merge(row.egid(), 1, Integer::sum);
        else if (!previous.equals(entrance)) throw new IllegalStateException("Conflicting GWR entrance " + row.egid());
    }

    Set<String> municipality(int bfs) {
        return streets.computeIfAbsent(bfs, id -> {
            var names = new HashSet<String>();
            source.municipality(id, row -> {
                add(row);
                if (row.entrance() != null && row.entrance().street() != null) names.add(row.entrance().street());
            });
            return names;
        });
    }

    Building building(int egid) {
        if (!buildings.containsKey(egid)) {
            source.building(egid, this::add);
            buildings.putIfAbsent(egid, null);
        }
        return buildings.get(egid);
    }

    Entrance entrance(int egid, int edid) { return entrances.get(key(egid, edid)); }
    int count(int egid) { return counts.getOrDefault(egid, 0); }

    boolean complete(int bfs, Set<Integer> ids, Set<Integer> states) {
        municipality(bfs);
        for (var row : buildings.values()) {
            if (row != null && row.municipality() == bfs && (states.isEmpty() || states.contains(row.status()))
                    && !ids.contains(row.egid())) return false;
        }
        return true;
    }

    // A contradiction requires a matching address and no matching identifier among all candidates.
    boolean consistent(int egid, int edid, List<String> names, String number, int zip, String locality,
                       Set<Integer> states) {
        // A matching municipal pair already proves consistency, even for a shared postcode.
        var known = entrance(egid, edid);
        if (known != null && known.postcode() == zip && states.contains(buildings.get(egid).status())) {
            var expected = new Address(known.street(), known.number(), zip, known.locality());
            for (String name : names) {
                if (expected.equals(new Address(name, number, zip, locality))) return true;
            }
        }
        if (postcodes.add(zip)) {
            source.postcode(zip, row -> {
                var e = row.entrance();
                var address = new Address(e.street(), e.number(), zip, e.locality());
                addresses.computeIfAbsent(address, ignored -> new ArrayList<>())
                        .add(new Candidate(row.egid(), e.edid(), row.status()));
            });
        }
        boolean found = false;
        for (var name : names) {
            for (var match : addresses.getOrDefault(new Address(name, number, zip, locality), List.of())) {
                if (!states.contains(match.status())) continue;
                if (match.egid() == egid && match.edid() == edid) return true;
                found = true;
            }
        }
        return !found;
    }

    @Override public void close() { source.close(); }
}
