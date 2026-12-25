package guru.interlis.dmav;

import guru.interlis.execution.CancellationToken;
import guru.interlis.repository.DatasetIndex;
import guru.interlis.validation.host.ConfigurationResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static guru.interlis.dmav.Models.*;
import static org.junit.jupiter.api.Assertions.*;

class ProfileTest {
    private static final String LIST = "../examples/local/profiles.tsv";

    @Test void installedProfilesMatchPackagedFilesAndModelOverview() throws Exception {
        var folder = HOME.resolve("config");
        var token = CancellationToken.none();
        var resolver = new ConfigurationResolver(folder, new DatasetIndex(List.of(folder), token));
        var topics = new java.util.HashSet<String>();
        var overview = Files.readString(HOME.resolve("models/README.md"));
        for (var row : Files.readAllLines(folder.resolve("profiles.tsv"))) {
            if (row.startsWith("#")) continue;
            var fields = row.split("\t");
            assertEquals(3, fields.length);
            var profile = resolver.resolve(java.util.Optional.of(fields[2]), java.util.Map.of(), token);
            var models = profile.values("models");
            assertFalse(models.isEmpty());
            topics.addAll(models);
            assertTrue(overview.contains("`" + fields[0] + "`"));
            assertEquals(List.of("ANY"), profile.values("bannedBaskets"));
            var required = profile.values("mandatoryBaskets").getFirst().split(";");
            assertEquals(models, java.util.Arrays.stream(required).map(t -> t.split("[.]")[0]).toList());
            var checks = profile.validationModels(models);
            assertFalse(checks.isEmpty());
            assertEquals(checks.stream().anyMatch(n -> n.contains("Gwr_")), !profile.values("scopeParameter").isEmpty());
            for (var name : java.util.stream.Stream.concat(models.stream(), checks.stream()).toList()) {
                assertTrue(Files.isRegularFile(HOME.resolve("models/strict-gwr/" + name + ".ili")), name);
                assertTrue(overview.contains(name), name);
            }
        }
        assertEquals(9, topics.size());
    }

    @Test void starterRequiresOneSelectionOneMunicipalityAndOneTransfer() throws Exception {
        for (String options : List.of("--scope 449 x", "--profile lfp3 x", "--profile bad --scope 449 x",
                "--profile lfp3 --profile bb --scope 449 x", "--profile lfp3 --scope 449 --scope 450 x",
                "--profile lfp3 --scope 12345 x", "--profile lfp3 --scope 449 x y")) {
            var process = new ProcessBuilder(Validator.starter(List.of(options.split(" "))))
                    .redirectErrorStream(true).start();
            var output = new String(process.getInputStream().readAllBytes());
            assertEquals(2, process.waitFor(), output);
            assertTrue(output.contains("--profile") || output.contains("--scope") || output.contains("one transfer"), output);
        }
    }

    @Test void localProfileMatchesDirectCallAndDoesNotOpenGwr() {
        var file = "FixpunkteKategorie3.xtf";
        var result = Validator.dmav(0, List.of("--profiles", LIST, "--profile", "lfp3", "--scope", "449",
                "--gwr", "absent.sqlite", file));
        var direct = Validator.run(DATA, 0, "--repository", HOME.resolve("models/strict-gwr").toString(),
                "--config", "../examples/local/lfp3.ini", "--scope", "449", file);
        assertEquals(119, result.get("objects").getAsInt());
        for (String field : List.of("modelResults", "diagnostics", "viewConstraints", "mappedReferences", "unchecked"))
            assertEquals(direct.get(field), result.get(field), field);
        var unmatched = Validator.dmav(5, List.of("--profiles", LIST, "--profile", "lfp3", "--scope", "0449", file));
        assertFalse(unmatched.get("completed").getAsBoolean());
    }

    @Test void gwrProfileRequiresTheConfiguredRegister() {
        var file = "../cases/Einzelobjekte/GWRC02c/invalid.xtf";
        var result = Validator.dmav(1, List.of("--profile", "eo-gwr", "--scope", "449",
                "--gwr", "../references/gwr/buildings.sqlite", file));
        assertEquals(1, result.get("violations").getAsInt());
        assertTrue(result.get("diagnostics").toString().contains("GWRC02c"));
        var missing = Validator.dmav(3, List.of("--profile", "eo-gwr", "--scope", "449", "--gwr", "missing.sqlite", file));
        assertFalse(missing.get("completed").getAsBoolean());
        assertTrue(missing.get("diagnostics").toString().contains("GWR"));
    }

    @Test void deliveredGeometryNeverReplacesPublishedObjectWithSameBidAndOid(@TempDir Path dir) throws Exception {
        var file = "../examples/local/ga-bb.xtf";
        var published = Files.readString(DATA.resolve("Bodenbedeckung.xtf"));
        var delivery = Files.readString(DATA.resolve(file));
        for (var id : List.of("a5145375-7ad2-4272-a462-afdbdd858167", "8b5e0ab4-a4c4-43a6-b5f0-f2d870ce5c86"))
            assertTrue(delivery.contains(id) && published.contains(id));
        var log = dir.resolve("report.log");
        var xtf = dir.resolve("report.xtf");
        var result = Validator.dmav(0, List.of("--profile", "ga-bb", "--profiles", LIST, "--scope", "449",
                "--log", log.toString(), "--xtflog", xtf.toString(), file));
        assertEquals(6, result.get("objects").getAsInt());
        assertEquals(2, result.getAsJsonArray("modelResults").size());
        assertEquals(3, result.getAsJsonArray("mappedReferences").size());
        assertTrue(Files.readString(log).contains("Completed status=passed"));
        assertTrue(Files.readString(xtf).contains("DMAV_Gebaeudeadressen_V1_1 violations=0"));
        var empty = Files.writeString(dir.resolve("empty.xtf"), delivery.substring(0,
                delivery.indexOf("<ns1:BBNachfuehrung ")) + delivery.substring(delivery.lastIndexOf("</ns1:Bodenbedeckung>")));
        var same = Validator.dmav(0, List.of("--profile", "ga-bb", "--profiles", LIST, "--scope", "449", empty.toString()));
        assertEquals(4, same.get("objects").getAsInt());
        assertTrue(result.getAsJsonArray("diagnostics").isEmpty());
        var diagnostics = same.getAsJsonArray("diagnostics");
        assertEquals(1, diagnostics.size());
        var warning = diagnostics.get(0).getAsJsonObject();
        assertEquals("WARNING", warning.get("severity").getAsString());
        assertEquals("CH043451", warning.getAsJsonObject("ruleLocation").get("declaration").getAsString());
        for (var model : same.getAsJsonArray("modelResults")) {
            var row = model.getAsJsonObject();
            if (row.get("model").getAsString().equals("DMAV_Gebaeudeadressen_V1_1")) {
                assertEquals(4, row.get("objects").getAsInt());
                assertEquals(0, row.get("diagnostics").getAsInt());
                assertEquals(0, row.get("exitCode").getAsInt());
            } else {
                assertEquals(0, row.get("objects").getAsInt());
                assertEquals(1, row.get("diagnostics").getAsInt());
            }
        }
        var missing = Validator.dmav(1, List.of("--profile", "ga-bb", "--profiles", LIST, "--scope", "449",
                "../cases/Gebaeudeadressen/CH194254/valid.xtf"));
        assertTrue(missing.get("diagnostics").toString().contains("Missing mandatory basket"));
        var extra = Validator.dmav(1, List.of("--profile", "lfp3", "--scope", "449", file));
        assertTrue(extra.get("diagnostics").toString().contains("PRIMARY_MODEL_MISMATCH"));
    }
}
