package guru.interlis.gwr;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.time.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class GwrDumpTest {
    @TempDir Path cache;
    private final Path database = Path.of(System.getProperty("dmav.home")).resolve("testsuite/references/gwr/buildings.sqlite");
    private final Instant start = Instant.parse("2026-12-23T00:00:00Z");

    private GwrDump at(long millis) {
        return new GwrDump(cache, Clock.fixed(start.plusMillis(millis), ZoneOffset.UTC));
    }

    private byte[] archive(String name) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry(name));
            Files.copy(database, zip);
        }
        return bytes.toByteArray();
    }

    @Test void localArchiveUsesSourceTimestampAndDirectDatabaseNeverExpires() throws Exception {
        assertEquals(database.toRealPath(), at(0).resolve(database.toString(), false));
        var file = Files.write(cache.resolve("local.zip"), archive("data.sqlite"));
        Files.setLastModifiedTime(file, FileTime.from(start));
        var result = at(0).resolve(file.toUri().toString(), false);
        assertEquals(-1, Files.mismatch(database, result));
        Files.write(file, archive("wrong"));
        Files.setLastModifiedTime(file, FileTime.from(start));
        assertEquals(result, at(86_400_000).resolve(file.toString(), false));
        Files.setLastModifiedTime(file, FileTime.from(start.plusSeconds(1)));
        assertThrows(IOException.class, () -> at(0).resolve(file.toString(), false));
        assertEquals(-1, Files.mismatch(database, result));
    }

    @Test void refreshesOnlyAfterTwelveHoursAndRetriesFailedUpdates() throws Exception {
        var responses = new byte[][] {archive("data.sqlite"), archive("wrong"), Files.readAllBytes(database)};
        var requests = new AtomicInteger();
        try (var server = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))) {
            String url = "http://127.0.0.1:" + server.getLocalPort() + "/ch.zip";
            Thread.startVirtualThread(() -> {
                try {
                    while (!server.isClosed()) {
                        try (var socket = server.accept()) {
                            var reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                            while (reader.readLine() instanceof String line && !line.isEmpty()) { }
                            var data = responses[requests.getAndIncrement()];
                            var out = new DataOutputStream(socket.getOutputStream());
                            out.writeBytes("HTTP/1.1 200 OK\r\nConnection: close\r\nContent-Length: " + data.length + "\r\n\r\n");
                            out.write(data);
                        }
                    }
                } catch (IOException error) {
                    if (!server.isClosed()) throw new UncheckedIOException(error);
                }
            });
            var result = at(0).resolve(url, true);
            assertEquals(result, at(43_200_000).resolve(url, true));
            assertEquals(1, requests.get());
            assertThrows(IOException.class, () -> at(43_200_001).resolve(url, true));
            assertEquals(-1, Files.mismatch(database, result));
            assertEquals(start, Files.getLastModifiedTime(result).toInstant());
            assertEquals(result, at(43_200_002).resolve(url, true));
            assertEquals(3, requests.get());
            assertEquals(-1, Files.mismatch(database, result));
        }
    }
}
