package guru.interlis.dmav;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static guru.interlis.dmav.Validator.run;
import static org.junit.jupiter.api.Assertions.*;

class LandCoverAndBoundariesTest {
    private static final Path DATA = Models.DATA;
    private static final String BB = "DMAV_Bodenbedeckung_Validierung_V1_1";
    private static final String HH = "DMAV_HoheitsgrenzenAV_Validierung_V1_0";
    private static final String MEASUREMENTS = BB + ".Bodenbedeckung_Validierung.v_Messpunkt.CH043452";
    private static final String SAMPLE = "GebaeudeUndMesspunkte.xtf";
    private static final String BOUNDARIES = "HoheitsgrenzenAV.xtf";

    private static JsonObject validate(int exit, String... args) {
        var options = new ArrayList<>(List.of("--repository", Models.STRICT.toString(), "--refdata", "../references/dmav/Grundstuecke.xtf"));
        options.addAll(List.of(args));
        return run(DATA, exit, options.toArray(String[]::new));
    }

    @ParameterizedTest
    @ValueSource(strings = {"memory", "mvstore", "file-pool"})
    void fullTransfersCheckAllLocalRulesAndExposeOnlyMissingControlPoints(String storage) {
        var report = validate(5, "--storage", storage, "--validation-model", BB, "--validation-model", HH,
                "--refdata", "FixpunkteKategorie3.xtf", "Bodenbedeckung.xtf", BOUNDARIES);
        assertEquals(5417, report.get("objects").getAsInt());
        assertEquals(0, report.get("violations").getAsInt());
        assertTrue(report.getAsJsonArray("diagnostics").isEmpty());
        assertEquals(List.of("MISSING_RUNTIME_CONTEXT " + MEASUREMENTS),
                report.getAsJsonArray("unchecked").asList().stream().map(e -> e.getAsString()).toList());
        var checked = new HashMap<String, Integer>();
        int missing = 0;
        for (var entry : report.getAsJsonArray("viewConstraints")) {
            var row = entry.getAsJsonObject();
            String rule = row.get("constraint").getAsString();
            int count = row.get("occurrences").getAsInt();
            if (rule.equals(MEASUREMENTS)) {
                assertEquals("MISSING_RUNTIME_CONTEXT", row.get("status").getAsString());
                missing += count;
            } else {
                assertEquals("CHECKED", row.get("status").getAsString(), rule);
                assertNull(checked.put(rule.substring(rule.lastIndexOf('.') + 1), count));
            }
        }
        assertEquals(3861, missing);
        assertEquals(Map.of("CH080801", 1, "CH031101", 1, "CH030601", 1, "CH043451", 1,
                "CH043453", 1532, "GWRA09", 1532, "CH113051", 1, "CH120153", 1, "CH130153", 1), checked);
    }

    @Test
    void requiresRealBuildingIdsButChecksUniquenessAcrossProjectedBuildingsToo(@TempDir Path temp) throws Exception {
        var text = Files.readString(DATA.resolve(SAMPLE))
                .replace("<EGID>102</EGID>", "").replace("<EGID>104</EGID>", "<EGID>103</EGID>");
        var path = Files.writeString(temp.resolve(SAMPLE), text);
        var report = validate(1, "--validation-model", BB, path.toString());
        assertEquals(List.of("CH043453", "GWRA09"), errors(report));
        assertEquals(1, report.getAsJsonArray("unchecked").size());
        assertEquals(List.of("CH043451"), rules(report, "WARNING"));
    }

    @Test
    void projectedOverlapOnlyCountsWhenItBecomesReal(@TempDir Path temp) throws Exception {
        var text = Files.readString(DATA.resolve(SAMPLE)).replace(">projektiert<", ">real<");
        var file = Files.writeString(temp.resolve(SAMPLE), text);
        var report = validate(1, "--validation-model", BB, file.toString());
        assertEquals(List.of("CH080801"), errors(report));
        var finding = report.getAsJsonArray("diagnostics").asList().stream().map(e -> e.getAsJsonObject())
                .filter(row -> row.get("severity").getAsString().equals("ERROR")).findFirst().orElseThrow();
        assertEquals("GEOMETRY_AREA_OVERLAP", finding.getAsJsonObject("geometryEvidence").get("code").getAsString());
    }

    @Test
    void provesLocalPointCollisionsDespiteMissingExternalPopulations(@TempDir Path temp) throws Exception {
        var text = Files.readString(DATA.resolve(SAMPLE))
                .replace("<g:c1>2600000.000</g:c1><g:c2>1200000</g:c2>",
                        "<g:c1>2589514.365</g:c1><g:c2>1226440.023</g:c2>")
                .replace("<g:c1>2600002</g:c1><g:c2>1200000</g:c2>",
                        "<g:c1>2585908.803</g:c1><g:c2>1224231.906</g:c2>");
        var file = Files.writeString(temp.resolve(SAMPLE), text);
        var report = validate(1, "--validation-model", BB, "--refdata", "FixpunkteKategorie3.xtf", file.toString());
        assertEquals(List.of("CH043452", "CH043452"), errors(report));
        assertEquals("MISSING_RUNTIME_CONTEXT " + MEASUREMENTS, report.getAsJsonArray("unchecked").get(0).getAsString());
        var counts = report.getAsJsonArray("viewConstraints").asList().stream().map(e -> e.getAsJsonObject())
                .filter(row -> row.get("constraint").getAsString().equals(MEASUREMENTS))
                .collect(Collectors.toMap(row -> row.get("status").getAsString(), row -> row.get("occurrences").getAsInt()));
        assertEquals(Map.of("MISSING_RUNTIME_CONTEXT", 2, "CHECKED", 2), counts);
    }

    @Test
    void comparesNumericXYAndExcludesExpiredVersionsAndOneMillimetreOffsets() {
        var report = validate(1, "--validation-model", BB, "--refdata", "FixpunkteKategorie3.xtf",
                "--refdata", "../references/synthetic/Testfixpunkte.xtf", SAMPLE);
        assertTrue(report.getAsJsonArray("unchecked").isEmpty());
        assertEquals(List.of("CH043452", "CH043452"), errors(report));
        var ids = report.getAsJsonArray("diagnostics").asList().stream().map(e -> e.getAsJsonObject())
                .filter(row -> row.get("severity").getAsString().equals("ERROR"))
                .map(row -> row.getAsJsonObject("location").get("tid").getAsString()).collect(Collectors.toSet());
        assertEquals(Set.of("ce3ff5f6-e63c-47ea-9137-000000000005", "ce3ff5f6-e63c-47ea-9137-000000000006"), ids);
    }

    @Test
    void duplicateMunicipalSurfaceViolatesAreaPartitionEvenWithAnUnchangedUnion(@TempDir Path temp) throws Exception {
        var source = Files.readString(DATA.resolve(BOUNDARIES));
        int start = source.indexOf("<ns1:Gemeindegrenze ");
        int end = source.indexOf("<ns1:Bezirksgrenzabschnitt ");
        var duplicate = source.substring(start, end).replace("97ec42fd-6405-47d9-b85c-fe5b1c46fe6f",
                "a5914431-3c44-43da-9422-391abb418139");
        var file = Files.writeString(temp.resolve(BOUNDARIES), source.substring(0, end) + duplicate + source.substring(end));
        var report = validate(1, "--validation-model", HH, file.toString());
        assertEquals(List.of("CH031101"), errors(report));
        assertTrue(rules(report, "WARNING").isEmpty());
        assertTrue(report.getAsJsonArray("unchecked").isEmpty());
    }

    @Test
    void displacingAllBoundariesTogetherOnlyChangesTheirReferencePerimeter(@TempDir Path temp) throws Exception {
        var source = Files.readString(DATA.resolve(BOUNDARIES));
        var shifted = Pattern.compile("(<geom:[ac]1>)([0-9.]+)(<)").matcher(source)
                .replaceAll(m -> m.group(1) + new BigDecimal(m.group(2)).add(new BigDecimal("0.010")) + "<");
        var file = Files.writeString(temp.resolve(BOUNDARIES), shifted);
        var report = validate(0, "--validation-model", HH, file.toString());
        assertEquals(List.of("CH113051"), rules(report, "WARNING"));
        assertTrue(errors(report).isEmpty());
        assertTrue(report.getAsJsonArray("unchecked").isEmpty());
    }

    @Test
    void checksAllThreeOptionalMultilinesAgainstTheOwningSurface(@TempDir Path temp) throws Exception {
        var source = Files.readString(DATA.resolve(BOUNDARIES));
        int district = source.indexOf("<ns1:Bezirksgrenzabschnitt ");
        var line = source.substring(source.indexOf("<geom:polyline>", district),
                source.indexOf("</geom:polyline>", district) + "</geom:polyline>".length());
        int position = source.indexOf("<ns1:Entstehung ", source.indexOf("<ns1:Gemeindegrenze "));
        var fields = new StringBuilder();
        for (var name : List.of("Streitig", "Provisorisch", "Undefiniert")) {
            fields.append("<ns1:").append(name).append("><geom:multipolyline>").append(line)
                    .append("</geom:multipolyline></ns1:").append(name).append(">");
        }
        var file = temp.resolve(BOUNDARIES);
        String valid = source.substring(0, position) + fields + source.substring(position);
        Files.writeString(file, valid);
        var clean = validate(0, "--validation-model", HH, file.toString());
        assertTrue(clean.getAsJsonArray("unchecked").isEmpty());
        assertTrue(clean.getAsJsonArray("diagnostics").isEmpty());
        var displaced = fields.toString().replace(">2586839.632<", ">2586839.633<");
        Files.writeString(file, source.substring(0, position) + displaced + source.substring(position));
        var report = validate(1, "--validation-model", HH, file.toString());
        assertEquals(List.of("CH030701", "CH030702", "CH030703"), errors(report));
        assertTrue(report.getAsJsonArray("unchecked").isEmpty());
    }

    @Test
    void acceptsTwoMillimetresAtEitherEndpointAndRejectsThree(@TempDir Path temp) throws Exception {
        var source = Files.readString(DATA.resolve(BOUNDARIES));
        int district = source.indexOf("<ns1:Bezirksgrenzabschnitt ");
        int canton = source.indexOf("<ns1:Kantonsgrenzabschnitt ");
        var file = temp.resolve(BOUNDARIES);
        for (int mm : List.of(2, 3)) {
            String lines = source.substring(district, canton).replace(">2586839.632<", ">2586839.63" + (2 + mm) + "<")
                    + source.substring(canton).replace(">2588981.084<", ">2588981.08" + (4 + mm) + "<");
            Files.writeString(file, source.substring(0, district) + lines);
            var report = validate(mm == 2 ? 0 : 1, "--validation-model", HH, file.toString());
            assertEquals(mm == 2 ? List.of() : List.of("CH120153", "CH130153"), errors(report));
            assertTrue(report.getAsJsonArray("unchecked").isEmpty());
        }
    }

    private static List<String> errors(JsonObject result) {
        var errors = rules(result, "ERROR");
        assertEquals(result.get("violations").getAsInt(), errors.size());
        return errors;
    }

    private static List<String> rules(JsonObject result, String severity) {
        return result.getAsJsonArray("diagnostics").asList().stream().map(e -> e.getAsJsonObject())
                .filter(row -> row.get("severity").getAsString().equals(severity))
                .map(row -> row.getAsJsonObject("ruleLocation").get("declaration").getAsString()).sorted().toList();
    }
}
