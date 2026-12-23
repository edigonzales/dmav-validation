package guru.interlis.gwr;

import guru.interlis.execution.CancellationToken;
import org.sqlite.SQLiteConfig;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Set;

/** Reads a local BFS SQLite snapshot without modifying it or creating missing files. */
public final class SqliteGwrSource implements GwrSource {
    private final Path file;

    /** Uses the given path, resolved at construction. No network or fallback database. */
    public SqliteGwrSource(Path file) {
        this.file = file.toAbsolutePath();
    }

    private java.sql.Connection connect(CancellationToken cancellation) throws SQLException {
        cancellation.throwIfCancellationRequested();
        if (!Files.isRegularFile(file)) throw new IllegalStateException("Missing GWR database " + file);
        var config = new SQLiteConfig();
        config.setReadOnly(true);
        return config.createConnection("jdbc:sqlite:" + file.toUri().toASCIIString());
    }

    @Override public Snapshot open(CancellationToken token) {
        try {
            var connection = connect(token);
            try {
                connection.setAutoCommit(false);
                return new Register(connection, token);
            } catch (SQLException | RuntimeException failure) {
                connection.close();
                throw failure;
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Cannot open GWR register " + file, error);
        }
    }

    private static final class Register implements Snapshot {
        private final java.sql.Connection connection;
        private final CancellationToken token;
        private final String select;

        Register(java.sql.Connection connection, CancellationToken token) throws SQLException {
            this.connection = connection;
            this.token = token;
            // Older extracts omit these two supplementary attributes.
            String category = column("building", "GKAT") ? "b.GKAT" : "NULL";
            String official = column("entrance", "DOFFADR") ? "e.DOFFADR" : "NULL";
            select = "SELECT b.EGID,b.GGDENR,b.GSTAT," + category +
                    ",e.EDID,e.STRNAME,e.DEINR,e.DPLZ4,e.DPLZNAME," + official +
                    " FROM building b LEFT JOIN entrance e ON e.EGID=b.EGID WHERE ";
        }

        private boolean column(String table, String name) throws SQLException {
            try (var stmt = connection.createStatement(); var rows = stmt.executeQuery("PRAGMA table_info(" + table + ")")) {
                while (rows.next()) if (name.equalsIgnoreCase(rows.getString("name"))) return true;
                return false;
            }
        }

        @Override public void municipality(int bfs, java.util.function.Consumer<Building> visitor) {
            read("b.GGDENR=?", bfs, visitor);
        }

        @Override public void building(int egid, java.util.function.Consumer<Building> visitor) {
            read("b.EGID=?", egid, visitor);
        }

        @Override public void postcode(int code, java.util.function.Consumer<Building> visitor) {
            read("e.DPLZ4=?", code, visitor);
        }

        private void read(String where, int key, java.util.function.Consumer<Building> visitor) {
            token.throwIfCancellationRequested();
            try (var query = connection.prepareStatement(select + where)) {
                query.setInt(1, key);
                try (var result = query.executeQuery()) {
                    while (result.next()) {
                        token.throwIfCancellationRequested();
                        var id = result.getString(5);
                        var entrance = id == null ? null : new Entrance(Integer.parseInt(id), result.getString(6),
                                result.getString(7), result.getInt(8), result.getString(9), !"0".equals(result.getString(10)));
                        visitor.accept(new Building(Integer.parseInt(result.getString(1)), Integer.parseInt(result.getString(2)),
                                Integer.parseInt(result.getString(3)), result.getInt(4), entrance));
                    }
                }
            } catch (SQLException | NumberFormatException error) {
                throw new IllegalStateException("Invalid GWR building or entrance data", error);
            }
        }

        @Override public void close() {
            try {
                connection.close();
            } catch (SQLException error) {
                throw new IllegalStateException("Cannot close GWR snapshot", error);
            }
        }
    }

    @Override public Set<Integer> buildings(int municipality, CancellationToken cancellation) {
        var ids = new HashSet<Integer>();
        try (var connection = connect(cancellation);
             var query = connection.prepareStatement("SELECT EGID FROM building WHERE GGDENR = ?")) {
            query.setInt(1, municipality);
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    cancellation.throwIfCancellationRequested();
                    var egid = Integer.parseInt(rows.getString(1));
                    if (egid < 0 || egid > 999999999) throw new IllegalStateException("Invalid EGID " + egid);
                    ids.add(egid);
                }
            }
        } catch (SQLException | NumberFormatException failure) {
            throw new IllegalStateException("Cannot read building(EGID, GGDENR) in " + file, failure);
        }
        return Set.copyOf(ids);
    }
}
