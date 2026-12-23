package guru.interlis.dmav;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.ZipFile;

import static java.nio.file.StandardCopyOption.*;

/** Resolves the GWR source once in the launcher, before starting the offline validator. */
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
                .resolve(source);
    }

    Path resolve(String source) throws IOException {
        boolean remote = source.startsWith("https://") || source.startsWith("http://");
        Path local = null;
        if (!remote) {
            local = (source.startsWith("file:/") ? Path.of(URI.create(source))
                    : Path.of(source.startsWith("file:") ? source.substring(5) : source)).toRealPath();
            if (!Files.isRegularFile(local)) throw new IOException("Expected a GWR file: " + local);
            if (sqlite(local)) return local;
        }
        var dir = Files.createDirectories(cache.resolve(key(remote ? source : local.toUri().toString())));
        var target = dir.resolve("data.sqlite");
        try (var channel = FileChannel.open(dir.resolve("refresh.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = channel.lock()) {
            if (Files.isRegularFile(target)) {
                long stamp = Files.getLastModifiedTime(target).toMillis();
                if (remote ? stamp + TTL >= clock.millis() : stamp >= Files.getLastModifiedTime(local).toMillis())
                    return target;
            }
            var temp = Files.createTempFile(dir, "dump-", ".tmp");
            try {
                if (remote) download(URI.create(source), temp);
                else extract(local, temp);
                if (!sqlite(temp)) throw new IOException("Expected SQLite in GWR dump");
                Files.setLastModifiedTime(temp, remote ? FileTime.fromMillis(clock.millis())
                        : Files.getLastModifiedTime(local));
                Files.move(temp, target, ATOMIC_MOVE, REPLACE_EXISTING);
                return target;
            } finally {
                Files.deleteIfExists(temp);
            }
        }
    }

    private static String key(String source) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(source.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static boolean sqlite(Path file) throws IOException {
        try (var input = Files.newInputStream(file)) {
            return Arrays.equals(SQLITE, input.readNBytes(SQLITE.length));
        }
    }

    private static void download(URI source, Path temp) throws IOException {
        var connection = (HttpURLConnection) source.toURL().openConnection();
        connection.setConnectTimeout(30_000);
        connection.setReadTimeout(120_000);
        connection.setUseCaches(false);
        try {
            if (connection.getResponseCode() != 200)
                throw new IOException("GWR download failed: HTTP " + connection.getResponseCode());
            try (var input = connection.getInputStream()) {
                long count = Files.copy(input, temp, REPLACE_EXISTING);
                long expected = connection.getContentLengthLong();
                if (expected >= 0 && count != expected) throw new IOException("Incomplete GWR download");
            }
        } finally {
            connection.disconnect();
        }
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
            try (var in = new CheckedInputStream(zip.getInputStream(entry), new CRC32())) {
                long count = Files.copy(in, output, REPLACE_EXISTING);
                if (count != entry.getSize() || in.getChecksum().getValue() != entry.getCrc())
                    throw new IOException("Incomplete GWR archive");
            }
        }
    }
}
