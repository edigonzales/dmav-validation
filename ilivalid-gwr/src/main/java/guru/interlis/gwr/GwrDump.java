package guru.interlis.gwr;

import java.io.*;
import guru.interlis.execution.CancellationToken;
import guru.interlis.validation.host.ResourceResolver;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.ZipFile;

import static java.nio.file.StandardCopyOption.*;

/** Resolves the GWR source once only when the schema requests GWR checks. */
final class GwrDump {
    static final long TTL = Duration.ofHours(12).toMillis();
    private static final String DEFAULT = "https://public.madd.bfs.admin.ch/ch.zip";
    private static final byte[] SQLITE = "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);
    private final Path cache;
    private final Clock clock;

    GwrDump(Path cache, Clock clock) {
        this.cache = cache;
        this.clock = clock;
    }

    private static String setting(String name) {
        return System.getProperty(name, System.getenv(name));
    }

    static Path database(String source) throws IOException {
        if ("auto".equals(source)) {
            var fixed = setting("ILIVALID_GWR_DUMP_HARDFILE");
            if (fixed != null) return Path.of(fixed).toRealPath();
            source = setting("ILIVALID_GWR_DUMP");
            if (source == null) source = DEFAULT;
        }
        return new GwrDump(Path.of(System.getProperty("user.home"), ".dmav", "gwr"), Clock.systemUTC())
                .resolve(source, Boolean.getBoolean("guru.interlis.gwr.online"));
    }

    Path resolve(String source, boolean online) throws IOException {
        boolean remote = source.startsWith("https://") || source.startsWith("http://");
        Path local = null;
        if (!remote) {
            local = (source.startsWith("file:/") ? Path.of(URI.create(source))
                    : Path.of(source.startsWith("file:") ? source.substring(5) : source)).toRealPath();
            if (!Files.isRegularFile(local)) throw new IOException("Expected a GWR file: " + local);
            if (sqlite(local)) return local;
        }
        var archive = local;
        var token = CancellationToken.none();
        return new ResourceResolver(cache, clock).refresh(remote ? source : archive.toUri().toString(),
                "data.sqlite", Duration.ofMillis(TTL), !remote || online, remote ? null : Files.getLastModifiedTime(archive),
                token, temp -> {
                    if (remote) download(URI.create(source), temp);
                    else extract(archive, temp);
                    if (!sqlite(temp)) throw new IOException("Expected SQLite in GWR dump");
                }).orElseThrow(() -> new IOException("GWR unavailable offline. Configure a local GWR file or enable --online-refdata"));
    }

    private static boolean sqlite(Path file) throws IOException {
        try (var input = Files.newInputStream(file)) {
            return Arrays.equals(SQLITE, input.readNBytes(SQLITE.length));
        }
    }

    private static void download(URI source, Path temp) throws IOException {
        ResourceResolver.download(source, temp, 32L << 30, CancellationToken.none());
        if (!sqlite(temp)) {
            var zip = Files.move(temp, temp.resolveSibling(temp.getFileName() + ".zip"));
            try {
                extract(zip, temp);
            } finally {
                Files.deleteIfExists(zip);
            }
        }
    }

    private static void extract(Path archive, Path output) throws IOException {
        try (var zip = new ZipFile(archive.toFile())) {
            var entry = zip.getEntry("data.sqlite");
            if (entry == null || entry.isDirectory()) throw new IOException("Missing data.sqlite in GWR archive");
            if (entry.getSize() < 0 || entry.getSize() > (32L << 30)) throw new IOException("Invalid SQLite size");
            try (var in = new CheckedInputStream(zip.getInputStream(entry), new CRC32())) {
                long count = Files.copy(in, output, REPLACE_EXISTING);
                if (count != entry.getSize() || in.getChecksum().getValue() != entry.getCrc())
                    throw new IOException("Incomplete GWR archive");
            }
        }
    }
}
