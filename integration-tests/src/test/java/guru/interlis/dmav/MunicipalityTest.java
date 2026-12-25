package guru.interlis.dmav;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.nio.file.*;
import java.util.List;

import static guru.interlis.dmav.Models.*;
import static org.junit.jupiter.api.Assertions.*;

class MunicipalityTest {
    @TempDir Path temp;

    @ParameterizedTest
    @CsvSource({"false,0,1", "false,1,0", "false,2,1", "true,0,5", "true,1,0", "true,2,1"})
    void missingAreaAndDuplicateMunicipalities(boolean fictitious, int matches, int exit) throws Exception {
        var file = temp.resolve("area.xtf");
        var xml = Files.readString(DATA.resolve("../cases/HoheitsgrenzenAV/CH112352/valid.xtf"));
        String name = "L’Île-d'Oex";
        Files.writeString(file, xml.replace("Sauge", name).replaceFirst(">false<", ">" + fictitious + "<"));
        // Same code in a district, different code with same name, and wrong case are never matches.
        Files.writeString(temp.resolve("register.csv"), "Name,BfsCode,Level\n" + name + ",449,2\n" +
                name + ",450,3\n" + name.toLowerCase(java.util.Locale.ROOT) + ",449,3\n" +
                (name + ",449,3\n").repeat(matches));
        var config = Files.writeString(temp.resolve("local.ini"),
                "[CONFIGURATION]\nbaseConfig=ilidata:dmav.validation.strict.v1_1\n" +
                "[interlis.validator.datasource.municipalities]\nsource=file:register.csv\n");
        var report = Validator.dmav(exit, List.of("--config", config.toString(), "--refmapping",
                "../mappings/HoheitsgrenzenAV.xtf", file.toString()));
        assertEquals(exit == 1 ? 1 : 0, report.get("violations").getAsInt());
        var open = report.getAsJsonArray("unchecked");
        assertEquals(exit == 5 ? 1 : 0, open.size());
        if (exit == 5) assertTrue(open.get(0).getAsString().endsWith(".CH112352"));
        if (exit == 1) assertEquals("CH112352", report.getAsJsonArray("diagnostics").get(0)
                .getAsJsonObject().getAsJsonObject("ruleLocation").get("declaration").getAsString());
    }

    @Test void onlyRefreshOnExplicitRequestAndReuseAcrossProcesses() throws Exception {
        var config = temp.resolve("download.ini");
        var args = List.of("--offline-models", "--json", "--plugin", HOME.resolve("plugins/dmav-topology.jar").toString(),
                "--repository", STRICT.toString(), "--config", config.toString(),
                "--refdata", "datasource:municipalities", "HoheitsgrenzenAV.xtf");
        var online = new java.util.ArrayList<>(args);
        online.add("--online-refdata");
        try (var server = new java.net.ServerSocket(0, 2, java.net.InetAddress.getByName("127.0.0.1"))) {
            server.setSoTimeout(15000);
            Files.writeString(config, """
                    [PARAMETER]
                    additionalModels=DMAV_HoheitsgrenzenAV_Gemeinde_Validierung_V1_0
                    [interlis.validator.datasource.municipalities]
                    format=csv
                    class=BFS_Municipalities_V1.Register.AdministrativeUnit
                    source=http://127.0.0.1:%d/communes?date=${today:dd-MM-yyyy}
                    map.Name=Name
                    map.Level=Level
                    map.BfsCode=BfsCode
                    """.formatted(server.getLocalPort()));
            try (var pool = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
                var response = pool.submit(() -> {
                    try (var socket = server.accept()) {
                        socket.setSoTimeout(5000);
                        var reader = new java.io.BufferedReader(new java.io.InputStreamReader(socket.getInputStream()));
                        var request = reader.readLine();
                        while (!reader.readLine().isEmpty()) { }
                        var body = "Level,Name,BfsCode\n3,Sauge,0449\n";
                        socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Length: " + body.length()
                                + "\r\n\r\n" + body).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                        return request;
                    }
                });
                com.google.gson.JsonObject report;
                try {
                    report = Validator.invoke(DATA, 0, online, temp);
                } finally {
                    server.close();
                }
                assertTrue(response.get().matches("GET /communes\\?date=\\d{2}-\\d{2}-\\d{4} HTTP/.*"));
                assertTrue(report.getAsJsonArray("unchecked").isEmpty());
                assertEquals(2, report.getAsJsonArray("inputs").size());
            }
        }
        var cached = Validator.invoke(DATA, 0, args, temp);
        assertEquals("csv", cached.getAsJsonArray("inputs").get(1).getAsJsonObject().get("format").getAsString());
    }

    @Test void unknownNamedSourceIsAConfigurationError() {
        var result = Validator.dmav(2, List.of("--refdata", "datasource:unknown", "HoheitsgrenzenAV.xtf"));
        assertTrue(result.get("diagnostics").toString().contains("datasource:unknown"));
    }

    @Test void noDownloadWithoutPermission() throws Exception {
        var config = Files.writeString(temp.resolve("local.ini"),
                "[CONFIGURATION]\nbaseConfig=ilidata:dmav.validation.strict.v1_1\n" +
                "[interlis.validator.datasource.municipalities]\nsource=https://example.invalid/" +
                java.util.UUID.randomUUID() + ".csv\n");
        var report = Validator.dmav(5, List.of("--config", config.toString(), "--refmapping",
                "../mappings/HoheitsgrenzenAV.xtf", "HoheitsgrenzenAV.xtf"));
        assertEquals("municipalities", report.getAsJsonArray("unavailableSources").get(0).getAsString());
        assertEquals(1, report.getAsJsonArray("unchecked").size());
        assertTrue(report.getAsJsonArray("unchecked").get(0).getAsString().endsWith(".CH112352"));
        assertEquals(0, report.get("violations").getAsInt());
    }

    @Test void explicitNamedMappingReadsTheCsvOnce() throws Exception {
        var mapping = Files.writeString(temp.resolve("map.xtf"),
                Files.readString(DATA.resolve("../mappings/HoheitsgrenzenAV.xtf"))
                        .replace("file:../references/dmav/Grundstuecke.xtf", "datasource:municipalities"));
        var config = Files.writeString(temp.resolve("local.ini"),
                "[CONFIGURATION]\nbaseConfig=" + DATA.resolve("../municipalities.ini") +
                "\n[interlis.validator.datasource.municipalities]\ntopic=NULL\n");
        var report = Validator.dmav(0, List.of("--config", config.toString(), "--refmapping", mapping.toString(),
                "--refdata", "../references/dmav/Grundstuecke.xtf", "HoheitsgrenzenAV.xtf"));
        assertTrue(report.getAsJsonArray("unchecked").isEmpty());
        assertEquals(3, report.getAsJsonArray("inputs").size());
        assertEquals("csv", report.getAsJsonArray("inputs").get(2).getAsJsonObject().get("format").getAsString());
    }
}
