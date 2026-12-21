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

    @Override public Set<Integer> buildings(int municipality, CancellationToken cancellation) {
        cancellation.throwIfCancellationRequested();
        if (!Files.isRegularFile(file)) throw new IllegalStateException("Missing GWR database " + file);
        var config = new SQLiteConfig();
        config.setReadOnly(true);
        var ids = new HashSet<Integer>();
        try (var connection = config.createConnection("jdbc:sqlite:" + file.toUri().toASCIIString());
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
