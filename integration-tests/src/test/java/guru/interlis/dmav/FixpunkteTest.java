package guru.interlis.dmav;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static guru.interlis.dmav.Validator.run;
import static org.junit.jupiter.api.Assertions.*;

class FixpunkteTest {
    private static final Path DATA = Models.DATA;

    @Test
    void checksFullFixpointBasketsWithAndWithoutLocalToleranceAreas(@TempDir Path temp) throws Exception {
        var original = Files.readString(DATA.resolve("FixpunkteKategorie3.xtf"));
        Files.writeString(temp.resolve("CH031151.xtf"), original.replace(">1075.184<", ">0.000<"));
        Files.writeString(temp.resolve("CH033551.xtf"), original.replace(">873.987<", ">0.000<"));
        var expected = Set.of("CH031252", "CH031253", "CH031254", "CH031255", "CH031256",
                "CH031454", "CH031455", "CH031456", "CH031457", "CH031458",
                "CH033652", "CH033653", "CH033654", "CH033655", "CH033656",
                "CH033852", "CH033853", "CH033854", "CH033855", "CH033856");
        for (var storage : List.of("memory", "file-pool", "mvstore")) {
            for (var name : List.of("FixpunkteKategorie3", "CH031151", "CH033551")) {
                var clean = name.equals("FixpunkteKategorie3");
                var file = clean ? "FixpunkteKategorie3.xtf" : temp.resolve(name + ".xtf").toString();
                var result = run(DATA, clean ? 5 : 1, "--repository", Models.STRICT.toString(), "--storage", storage,
                        "--validation-model", "DMAV_FixpunkteKategorie3_Validierung_V1_1", file);
                assertTrue(result.get("completed").getAsBoolean());
                assertEquals(119, result.get("objects").getAsInt());
                if (clean) assertEquals(0, result.get("violations").getAsInt());
                else assertViolation(result, name, name.equals("CH031151") ? "ce59ae4d-719f-4a84-875e-8327b8173b3e"
                        : "891fbd78-c4c4-4f18-b222-4ab8e43ed9a5");
                var outcomes = result.getAsJsonArray("viewConstraints").asList().stream()
                        .map(entry -> entry.getAsJsonObject())
                        .filter(row -> row.get("constraint").getAsString().endsWith(".CH031151")
                                || row.get("constraint").getAsString().endsWith(".CH033551"))
                        .collect(Collectors.toMap(row -> row.get("constraint").getAsString().substring(
                                        row.get("constraint").getAsString().lastIndexOf('.') + 1)
                                + "/" + row.get("status").getAsString(), row -> row.get("occurrences").getAsInt()));
                assertEquals(java.util.Map.of("CH031151/CHECKED", 113, "CH031151/UNDEFINED_BY_DATA", 1,
                        "CH033551/CHECKED", 1), outcomes);
                var unchecked = result.getAsJsonArray("unchecked");
                assertEquals(20, unchecked.size(), unchecked::toString);
                assertEquals(expected, unchecked.asList().stream().map(entry -> {
                    var message = entry.getAsString();
                    assertTrue(message.startsWith("MISSING_RUNTIME_CONTEXT "), message);
                    assertFalse(message.contains("missing functions"), message);
                    int start = message.indexOf(".CH") + 1;
                    return message.substring(start, start + 8);
                }).collect(Collectors.toSet()));

                var complete = run(DATA, clean ? 0 : 1, "--repository", Models.STRICT.toString(), "--storage", storage,
                        "--validation-model", "DMAV_FixpunkteKategorie3_Validierung_V1_1",
                        "--refdata", "Toleranzstufen.xtf", file);
                assertEquals(119, complete.get("objects").getAsInt());
                assertTrue(complete.getAsJsonArray("unchecked").isEmpty(), complete::toString);
                assertEquals(result.get("diagnostics"), complete.get("diagnostics"));
                assertEquals(result.get("violations"), complete.get("violations"));
                var spatial = complete.getAsJsonArray("viewConstraints").asList().stream()
                        .map(entry -> entry.getAsJsonObject())
                        .filter(entry -> expected.stream().anyMatch(code ->
                                entry.get("constraint").getAsString().endsWith("." + code))).toList();
                assertEquals(20, spatial.size());
                for (var entry : spatial) {
                    assertEquals("CHECKED", entry.get("status").getAsString(), entry::toString);
                    assertEquals(entry.get("view").getAsString().endsWith(".v_LFP3") ? 114 : 1,
                            entry.get("occurrences").getAsInt());
                }
            }
        }
    }

    @Test
    void requiresActualSuppliedToleranceBasketsAndACompleteScope(@TempDir Path temp) throws Exception {
        var headerOnly = Files.readString(DATA.resolve("Toleranzstufen.xtf"));
        Files.writeString(temp.resolve("empty.xtf"), headerOnly.substring(0, headerOnly.indexOf("<ts:Toleranzstufen "))
                + headerOnly.substring(headerOnly.indexOf("</ili:datasection>")));
        for (var options : List.of(List.of("--refdata", temp.resolve("empty.xtf").toString()),
                List.of("--refdata", "Toleranzstufen.xtf", "--partial"))) {
            var args = new java.util.ArrayList<>(List.of("--repository", Models.STRICT.toString(), "--validation-model",
                    "DMAV_FixpunkteKategorie3_Validierung_V1_1", "FixpunkteKategorie3.xtf"));
            args.addAll(options);
            var result = run(DATA, 5, args.toArray(String[]::new));
            assertEquals(20, result.getAsJsonArray("unchecked").asList().stream().filter(message ->
                    message.getAsString().startsWith("MISSING_RUNTIME_CONTEXT DMAV_FixpunkteKategorie3_")).count());
        }
    }

    @Test
    void unsupportedOrUnboundFilterKeepsItsFourRulesOpen(@TempDir Path temp) throws Exception {
        var model = "DMAV_FixpunkteKategorie3_Validierung_V1_1";
        var source = Files.readString(Models.STRICT.resolve(model + ".ili"));
        for (var condition : List.of("Toleranzstufe == #TS6", "unknown == #TS3",
                "Toleranzstufe == #TS3 trailing", "Toleranzstufe == #TS3 OR Fiktiv")) {
            Files.writeString(temp.resolve(model + ".ili"), source.replace("Toleranzstufe == #TS3", condition));
            var result = run(DATA, 5, "--repository", temp.toString(), "--repository", Models.STRICT.toString(),
                    "--validation-model", model, "--refdata", "Toleranzstufen.xtf", "FixpunkteKategorie3.xtf");
            var gaps = result.getAsJsonArray("unchecked");
            assertEquals(4, gaps.size(), gaps::toString);
            assertEquals(Set.of("CH031254", "CH031456", "CH033654", "CH033854"), gaps.asList().stream()
                    .map(entry -> entry.getAsString().substring(entry.getAsString().lastIndexOf('.') + 1))
                    .collect(Collectors.toSet()));
        }
    }

    @Test
    void exactAccuracyLimitsViolateOnlyTheFourRulesOfTheContainingZone(@TempDir Path temp) throws Exception {
        var reference = Files.readString(DATA.resolve("Toleranzstufen.xtf"));
        var points = Files.readString(DATA.resolve("FixpunkteKategorie3.xtf"));
        var lfp = "ce59ae4d-719f-4a84-875e-8327b8173b3e";
        var hfp = "891fbd78-c4c4-4f18-b222-4ab8e43ed9a5";
        // These two original points lie in TS3. Vary that zone's class while preserving its geometry.
        for (int level = 1; level <= 5; level++) {
            var zones = Files.writeString(temp.resolve("areas.xtf"),
                    reference.replace(">TS3</ts:Toleranzstufe>", ">TS" + level + "</ts:Toleranzstufe>"));
            var modified = accuracy(points, lfp, level < 4 ? "0.150" : "0.300", level < 4 ? "0.240" : "0.450");
            var data = Files.writeString(temp.resolve("points.xtf"), accuracy(modified, hfp,
                    List.of("0.300", "0.300", "0.600", "1.500", "3.000").get(level - 1), "0.021"));
            var result = run(DATA, 1, "--repository", Models.STRICT.toString(), "--validation-model",
                    "DMAV_FixpunkteKategorie3_Validierung_V1_1", "--refdata", zones.toString(), data.toString());
            assertTrue(result.getAsJsonArray("unchecked").isEmpty());
            assertEquals(4, result.get("violations").getAsInt(), result::toString);
            var violations = result.getAsJsonArray("diagnostics").asList().stream()
                    .map(entry -> entry.getAsJsonObject()).collect(Collectors.toMap(
                            error -> error.getAsJsonObject("ruleLocation").get("declaration").getAsString(),
                            error -> error.getAsJsonObject("location").get("tid").getAsString()));
            assertEquals(java.util.Map.of("CH03125" + (1 + level), lfp, "CH03145" + (3 + level), lfp,
                    "CH03365" + (1 + level), hfp, "CH03385" + (1 + level), hfp), violations);
        }
    }

    private static String accuracy(String points, String tid, String horizontal, String vertical) {
        int start = points.indexOf(tid);
        assertTrue(start > 0);
        return points.substring(0, start) + points.substring(start)
                .replaceFirst("<ns1:Lagegenauigkeit>[^<]+", "<ns1:Lagegenauigkeit>" + horizontal)
                .replaceFirst("<ns1:Hoehengenauigkeit>[^<]+", "<ns1:Hoehengenauigkeit>" + vertical);
    }

    private static void assertViolation(JsonObject result, String declaration, String tid) {
        assertEquals(1, result.get("violations").getAsInt(), result::toString);
        var error = result.getAsJsonArray("diagnostics").get(0).getAsJsonObject();
        assertEquals("MANDATORY_CONSTRAINT_FALSE", error.get("code").getAsString());
        assertEquals(tid, error.getAsJsonObject("location").get("tid").getAsString());
        assertEquals(declaration, error.getAsJsonObject("ruleLocation").get("declaration").getAsString());
    }

}
