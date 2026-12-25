package guru.interlis.dmav;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import static guru.interlis.dmav.Models.*;
import static org.junit.jupiter.api.Assertions.*;

class PipelineTest {
    private static final String ORIGINAL_MODEL = "DMAV_Rohrleitungen_Validierung_V1_1";
    private static final String LOCAL = "DMAV_Rohrleitungen_Validierung_Inspection_V1_1";
    private static final String DATA_FILE = "Rohrleitungen.xtf";

    @Test void onlyTheLocalViewExpandsTheBag() throws Exception {
        var report = Validator.run(DATA, 1, "--repository", ORIGINAL.toString(),
                "--validation-model", ORIGINAL_MODEL, DATA_FILE);
        var original = Files.readString(ORIGINAL.resolve(ORIGINAL_MODEL + ".ili"));
        assertEquals("compilation", report.get("phase").getAsString());
        var errors = report.getAsJsonArray("diagnostics");
        assertEquals(1, errors.size());
        var message = errors.get(0).getAsJsonObject().get("message").getAsString();
        int offset = original.indexOf("Hoehengeometrie <> 0.0");
        assertTrue(message.startsWith("ILI-SEM-0001 ") && message.contains("Hoehengeometrie")
                && message.endsWith(ORIGINAL_MODEL + ".ili:" + offset), message);

        for (String profile : List.of("strict", "strict-gwr")) {
            assertEquals(List.of(LOCAL), Models.profile(profile).validationModels(List.of("DMAV_Rohrleitungen_V1_1")));
            var folder = HOME.resolve("models").resolve(profile);
            assertFalse(Files.exists(folder.resolve(ORIGINAL_MODEL + ".ili")));
            var local = Files.readString(folder.resolve(LOCAL + ".ili"));
            assertEquals(body(original).replace(ORIGINAL_MODEL, LOCAL)
                    .replace("PROJECTION OF DMAV_Rohrleitungen_V1_1.Rohrleitungen.Leitungsobjekt;",
                            "INSPECTION OF Punktelement~DMAV_Rohrleitungen_V1_1.Rohrleitungen.Leitungsobjekt->Punktelement;")
                    .replace("ALL OF Leitungsobjekt;", "ALL OF Punktelement;"), body(local));
        }
    }

    private static String body(String text) {
        return text.substring(text.indexOf("IMPORTS ")).lines().map(String::stripTrailing).collect(Collectors.joining("\n"));
    }

    @Test void undefinedHeightsAreAllowedInBothViews() {
        var report = Validator.technical(0, List.of(DATA_FILE));
        assertEquals(5, report.get("objects").getAsInt());
        assertTrue(report.getAsJsonArray("diagnostics").isEmpty());
        assertTrue(report.getAsJsonArray("unchecked").isEmpty());
        assertEquals(2, report.getAsJsonArray("viewConstraints").size());
        assertCoverage(report, "CH092551", "UNDEFINED_BY_DATA", 1);
        assertCoverage(report, "CH101503", "UNDEFINED_BY_DATA", 1);
    }

    private static void assertCoverage(JsonObject report, String id, String status, int count) {
        var rows = report.getAsJsonArray("viewConstraints").asList().stream().map(e -> e.getAsJsonObject())
                .filter(r -> r.get("constraint").getAsString().endsWith("." + id)
                        && status.equals(r.get("status").getAsString())).toList();
        assertEquals(1, rows.size(), report::toString);
        assertEquals(count, rows.getFirst().get("occurrences").getAsInt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"memory", "mvstore", "file-pool"})
    void repeatedZerosKeepTheirIndividualPositions(String storage, @TempDir Path temp) throws Exception {
        String xml = Files.readString(HOME.resolve("testsuite/cases/Rohrleitungen/CH092551/invalid.xtf"));
        int start = xml.indexOf("<rl:Punktelement>", xml.indexOf("</rl:Punktelement>"));
        String point = xml.substring(start, xml.indexOf("<rl:Entstehung ", start));
        var file = Files.writeString(temp.resolve("mixed.xtf"), xml.substring(0, start)
                + point.replace("<rl:Hoehengeometrie>0.000</rl:Hoehengeometrie>", "") + point + xml.substring(start));
        var report = Validator.technical(1, List.of("--storage", storage, file.toString()));
        assertEquals(2, report.get("violations").getAsInt());
        assertCoverage(report, "CH092551", "CHECKED", 3);
        assertCoverage(report, "CH092551", "UNDEFINED_BY_DATA", 1);
        assertCoverage(report, "CH101503", "CHECKED", 1);
        var issues = report.getAsJsonArray("diagnostics");
        assertEquals(2, issues.size());
        for (int i = 0; i < 2; i++) {
            var issue = issues.get(i).getAsJsonObject();
            assertEquals("CH092551", issue.getAsJsonObject("ruleLocation").get("declaration").getAsString());
            var location = issue.getAsJsonObject("location");
            assertEquals("75caf4f3-1d15-46f0-bed6-775dae27ff02", location.get("tid").getAsString());
            assertEquals("59a240f8-8e77-4206-9c2c-e1ad3212a482", location.get("bid").getAsString());
            assertEquals("/Punktelement[" + (i + 3) + "]", location.get("path").getAsString());
        }
    }

    @Test void emptyPointBagIsAllowedButOneGeometryIsRequired(@TempDir Path temp) throws Exception {
        var xml = Files.readString(DATA.resolve(DATA_FILE));
        int start = xml.indexOf("<rl:Linienelement>");
        String rest = xml.substring(xml.indexOf("<rl:Textposition>", start));
        Path file = temp.resolve("empty.xtf");
        Files.writeString(file, xml.substring(0, xml.indexOf("<rl:Punktelement>", start)) + rest);
        var valid = Validator.technical(0, List.of(file.toString()));
        assertEquals(1, valid.getAsJsonArray("viewConstraints").size());
        assertCoverage(valid, "CH101503", "UNDEFINED_BY_DATA", 1);
        Files.writeString(file, xml.substring(0, start) + rest);
        assertOnlyError(file, "CH100501");
    }

    @Test void visibleLinesMustFollowTheBoundary(@TempDir Path temp) throws Exception {
        var xml = Files.readString(DATA.resolve(DATA_FILE));
        int start = xml.indexOf("<rl:Sichtbar>");
        var file = Files.writeString(temp.resolve("line.xtf"), xml.substring(0, start)
                + xml.substring(start).replace("2587862.491", "2587863.491"));
        assertOnlyError(file, "CH100201");
    }

    private static void assertOnlyError(Path file, String rule) {
        var report = Validator.technical(1, List.of(file.toString()));
        var issues = report.getAsJsonArray("diagnostics");
        assertEquals(1, issues.size(), report::toString);
        assertEquals(rule, issues.get(0).getAsJsonObject().getAsJsonObject("ruleLocation").get("declaration").getAsString());
    }
}
