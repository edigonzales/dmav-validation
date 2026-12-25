package guru.interlis.dmav;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import static guru.interlis.dmav.Models.*;
import static org.junit.jupiter.api.Assertions.*;

class AddressTest {
    private static final String DATASET = "Gebaeudeadressen.xtf";
    private static final String ZIP = "../references/swisstopo/OfficialIndexOfLocalities_449.xtf";
    private static final String ORIGINAL_NAME = "DMAV_Gebaeudeadressen_Validierung_V1_1";

    @Test void strictCompilerStillRejectsBagAssignmentSetThisAndConflictingMetadata() {
        var report = Validator.run(DATA, 1, "--repository", ORIGINAL.toString(),
                "--validation-model", ORIGINAL_NAME, DATASET);
        assertEquals("compilation", report.get("phase").getAsString());
        var messages = report.getAsJsonArray("diagnostics").asList().stream()
                .map(e -> e.getAsJsonObject().get("message").getAsString()).toList();
        assertEquals(57, messages.size());
        assertEquals(55, messages.stream().filter(m -> m.contains("METAATTRIBUTE_CONFLICT")).count());
        assertEquals(1, messages.stream().filter(m -> m.contains("COLLECTION") && m.contains("REFERENCE")).count());
        assertEquals(1, messages.stream().filter(m -> m.contains("THIS") && m.contains("SET condition")).count());
    }

    @Test void onlyTheAddressBasketIsValidated() {
        var report = Validator.technical(0, List.of("--scope", "449", "--refmapping",
                "../mappings/Gebaeudeadressen-449.xtf", DATASET));
        assertEquals(1030, report.get("objects").getAsInt());
        assertEquals(2, report.getAsJsonArray("mappedReferences").size());
        assertTrue(report.getAsJsonArray("diagnostics").isEmpty());
        assertTrue(report.getAsJsonArray("unchecked").isEmpty());
        var rows = report.getAsJsonArray("viewConstraints");
        assertEquals(12, rows.size());
        for (var entry : rows) {
            var row = entry.getAsJsonObject();
            assertEquals("CHECKED", row.get("status").getAsString());
            assertEquals(925, row.get("occurrences").getAsInt());
        }
    }

    @Test void missingPopulationsDoNotCreateFalseViolations() {
        var report = Validator.technical(5, List.of(DATASET));
        assertEquals(0, report.get("violations").getAsInt());
        var gaps = report.getAsJsonArray("viewConstraints").asList().stream().map(e -> e.getAsJsonObject())
                .filter(row -> row.get("status").getAsString().equals("MISSING_RUNTIME_CONTEXT"))
                .collect(Collectors.toMap(row -> {
                    var rule = row.get("constraint").getAsString();
                    return rule.substring(rule.lastIndexOf('.') + 1);
                }, row -> row.get("occurrences").getAsInt()));
        assertEquals(java.util.Map.of("CH194254", 869, "GWRA17", 860, "GWRB05", 916), gaps);
    }

    @Test void addressKeyUsesTheLinkedLocalityAndZip(@TempDir Path temp) throws Exception {
        // Identical house number and localisation. Move the second point to a different postal area.
        var pair = DATA.resolve("../cases/Gebaeudeadressen/GWRB05/invalid.xtf");
        var source = Files.readString(pair);
        int start = source.lastIndexOf("<ga:Gebaeudeeingang ");
        var other = source.substring(start).replace("2589444.843", "2585959.910")
                .replace("1226287.713", "1224192.552").replace(">Bodenbedeckung<", ">Einzelobjekte<");
        var file = Files.writeString(temp.resolve("other.xtf"), source.substring(0, start) + other);
        // With identical ZIP4 values the Locality role must still distinguish these two addresses.
        var zips = Files.readString(DATA.resolve(ZIP)).replaceAll(":ZIP4>253[567]<", ":ZIP4>2535<");
        var reference = Files.writeString(temp.resolve("zips.xtf"), zips);
        var report = Validator.technical(0, List.of("--refdata", "Bodenbedeckung.xtf", "--refdata",
                reference.toString(), file.toString()));
        assertTrue(report.getAsJsonArray("diagnostics").isEmpty());
    }

    @Test void neitherAbsentNorAmbiguousSpatialMatchesPassUniqueness(@TempDir Path temp) throws Exception {
        var source = Files.readString(DATA.resolve(ZIP));
        var rows = source.lines().filter(line -> line.contains(":ZIP ili:tid=")).toList();
        assertEquals(3, rows.size());
        var empty = source;
        for (var row : rows) empty = empty.replace(row, "");
        var doubled = source;
        for (var row : rows) {
            var copy = row.replaceFirst("ili:tid=\"[^\"]+\"", "ili:tid=\"duplicate" + rows.indexOf(row) + "\"");
            doubled = doubled.replace(row, row + "\n" + copy);
        }
        for (boolean ambiguous : List.of(false, true)) {
            var file = Files.writeString(temp.resolve("test.xtf"), ambiguous ? doubled : empty);
            var report = Validator.technical(5, List.of("--refdata", "Bodenbedeckung.xtf", "--refdata", file.toString(),
                    "../cases/Gebaeudeadressen/GWRB05/invalid.xtf"));
            assertTrue(report.getAsJsonArray("diagnostics").isEmpty());
            var issue = report.getAsJsonArray("unchecked").get(0).getAsString();
            assertTrue(issue.contains("GWRB05") && issue.contains(ambiguous ?
                    "UNSUPPORTED_VALUE" : "MISSING_RUNTIME_CONTEXT"), issue);
        }
    }
}
