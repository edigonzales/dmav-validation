package guru.interlis.dmav;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.*;
import java.util.stream.Collectors;

import static guru.interlis.dmav.Models.*;
import static org.junit.jupiter.api.Assertions.*;

class DistributionTest {
    private static final List<String> DATASET = List.of("--refdata", "../references/dmav/Grundstuecke.xtf",
            "FixpunkteKategorie3.xtf", "Toleranzstufen.xtf", "Nomenklatur.xtf",
            "Einzelobjekte.xtf", "Bodenbedeckung.xtf", "HoheitsgrenzenAV.xtf");

    @ParameterizedTest
    @ValueSource(strings = {"memory", "mvstore", "file-pool"})
    void ninePrimaryModelsUseLocalitiesOnlyAsReference(String storage) throws Exception {
        var args = new ArrayList<>(List.of("--storage", storage, "--refmapping", "../mappings/Gebaeudeadressen.xtf",
                "Gebaeudeadressen.xtf", "Rohrleitungen.xtf"));
        args.addAll(DATASET.subList(1, DATASET.size()));
        assertCoverage(args, false, true);
    }

    @Test
    void allNineModelsWithMunicipalRegister() throws Exception {
        var args = new ArrayList<>(List.of("--profile", "strict-gwr", "--scope", "449",
                "--gwr", "../references/gwr/addresses.sqlite", "--refmapping", "../mappings/Gebaeudeadressen.xtf",
                "Gebaeudeadressen.xtf", "Rohrleitungen.xtf"));
        args.addAll(DATASET.subList(1, DATASET.size()));
        assertCoverage(args, true, true);
    }

    @Test
    void referenceTransferContainsTheCompleteLandBasket() throws Exception {
        int count = 0;
        try (var stream = Files.newInputStream(DATA.resolve("../references/dmav/Grundstuecke.xtf"))) {
            var reader = XMLInputFactory.newDefaultFactory().createXMLStreamReader(stream);
            while (reader.hasNext()) {
                if (reader.next() == XMLStreamConstants.START_ELEMENT
                        && reader.getAttributeValue("http://www.interlis.ch/xtf/2.4/INTERLIS", "tid") != null) count++;
            }
            reader.close();
        }
        assertEquals(12_582, count);
    }

    @ParameterizedTest
    @ValueSource(strings = {"memory", "mvstore", "file-pool"})
    void sixModelDatasetPreservesCoverageAndOnlyTwoOpenRules(String storage) throws Exception {
        var args = new ArrayList<>(List.of("--storage", storage));
        args.addAll(DATASET);
        assertCoverage(args, false);
    }

    @ParameterizedTest
    @ValueSource(strings = {"memory", "mvstore", "file-pool"})
    void sevenModelsReadEachPrimaryExactlyOnce(String storage) throws Exception {
        var args = new ArrayList<>(List.of("--storage", storage));
        // A mapped file that already belongs to the primaries must not be opened again.
        if (storage.equals("memory")) args.addAll(List.of("--refmapping", "../mappings/Grundbestand-Lokal.xtf", "--scope", "449"));
        args.addAll(DATASET.subList(1, DATASET.size()));
        assertCoverage(args, false, true);
    }

    @ParameterizedTest
    @ValueSource(strings = {"memory", "mvstore", "file-pool"})
    void eightModelsAddTwoUndefinedHeightsAndNoOpenRules(String storage) throws Exception {
        var args = new ArrayList<>(List.of("--storage", storage, "Rohrleitungen.xtf"));
        args.addAll(DATASET.subList(1, DATASET.size()));
        assertCoverage(args, false, true);
    }

    @Test
    void scopeSelectsOnlyLfp3ForTheRealParcelBasket() {
        var report = Validator.dmav(5, List.of("--scope", "449", "--refmapping",
                "../mappings/Grundstuecke-449.xtf", "../references/dmav/Grundstuecke.xtf"));
        assertEquals(12582, report.get("objects").getAsInt());
        assertEquals(1, report.getAsJsonArray("mappedReferences").size());
        assertTrue(report.getAsJsonArray("mappedReferences").get(0).getAsString().endsWith("FixpunkteKategorie3.xtf"));
        assertEquals(1, report.getAsJsonArray("unchecked").size());
        assertTrue(report.getAsJsonArray("unchecked").get(0).getAsString().endsWith(".CH087351"));
        assertTrue(report.getAsJsonArray("diagnostics").isEmpty());
    }

    @Test
    void missingVertexIsAWarningButAnIncorrectSumIsAnError() {
        var warning = Validator.dmav(0, List.of("--refmapping", "../cases/Grundstuecke/CH086951/mapping.xtf",
                "../cases/Grundstuecke/CH086951/invalid.xtf"));
        assertEquals(0, warning.get("violations").getAsInt());
        assertEquals("WARNING", warning.getAsJsonArray("diagnostics").get(0).getAsJsonObject().get("severity").getAsString());
        var error = Validator.dmav(1, List.of("../cases/Grundstuecke/CH085952/invalid.xtf"));
        assertEquals(1, error.get("violations").getAsInt());
        assertEquals("CH085952", error.getAsJsonArray("diagnostics").get(0).getAsJsonObject()
                .getAsJsonObject("ruleLocation").get("declaration").getAsString());
    }

    @Test
    void syntheticRegisterCoversAllBuildingIdsWhileBothPointRulesRemainOpen(@TempDir Path temp) throws Exception {
        // Only checks profile integration. Independent EGIDs and wrong municipalities use separate FULL cases.
        var database = temp.resolve("test register.sqlite");
        try (var db = DriverManager.getConnection("jdbc:sqlite:" + database);
             var statement = db.createStatement();
             var stream = Files.newInputStream(DATA.resolve("Bodenbedeckung.xtf"))) {
            statement.execute("CREATE TABLE building (EGID INTEGER PRIMARY KEY, GGDENR INTEGER NOT NULL)");
            try (var insert = db.prepareStatement("INSERT INTO building VALUES (?, 449)")) {
                var reader = XMLInputFactory.newDefaultFactory().createXMLStreamReader(stream);
                while (reader.hasNext()) {
                    if (reader.next() == XMLStreamConstants.START_ELEMENT && reader.getLocalName().equals("EGID")) {
                        insert.setInt(1, Integer.parseInt(reader.getElementText()));
                        insert.addBatch();
                    }
                }
                reader.close();
                db.setAutoCommit(false);
                assertEquals(863, insert.executeBatch().length);
                db.commit();
            }
        }
        var args = new ArrayList<>(List.of("--profile", "strict-gwr", "--scope", "449", "--gwr", database.toString()));
        args.addAll(DATASET);
        assertCoverage(args, true);
    }

    private void assertCoverage(List<String> args, boolean gwr) throws Exception {
        assertCoverage(args, gwr, false);
    }

    private void assertCoverage(List<String> args, boolean gwr, boolean parcels) throws Exception {
        if (!args.contains("--config")) args.addAll(List.of("--config", gwr ? "../municipalities-gwr.ini" : "../municipalities.ini"));
        var report = Validator.dmav(5, args);
        boolean pipes = args.contains("Rohrleitungen.xtf");
        boolean addresses = args.contains("Gebaeudeadressen.xtf");
        assertEquals((parcels ? 19430 : 6848) + (pipes ? 5 : 0) + (addresses ? 1030 : 0), report.get("objects").getAsInt());
        if (parcels) {
            var inputs = report.getAsJsonArray("inputs");
            assertEquals(addresses ? 11 : pipes ? 9 : 8, inputs.size());
            for (var entry : inputs) {
                var input = entry.getAsJsonObject();
                boolean zip = addresses && input.get("path").getAsString().endsWith("OfficialIndexOfLocalities_449.xtf");
                assertEquals(zip || input.get("format").getAsString().equals("csv") ? "reference" : "primary", input.get("role").getAsString());
            }
        }
        assertEquals(0, report.get("violations").getAsInt());
        assertTrue(report.getAsJsonArray("diagnostics").isEmpty());
        assertEquals(parcels ? 3 : 2, report.getAsJsonArray("unchecked").size());
        var rules = new HashSet<String>();
        var parcelChecks = new HashMap<String, Integer>();
        var missing = new HashMap<String,Integer>();
        var undefined = new HashMap<String,Integer>();
        for (var entry : report.getAsJsonArray("viewConstraints")) {
            var row = entry.getAsJsonObject();
            var name = row.get("constraint").getAsString();
            if (!name.contains("_Validierung_")) continue;
            var rule = name.substring(name.lastIndexOf('.') + 1);
            rules.add(rule);
            int count = row.get("occurrences").getAsInt();
            switch (row.get("status").getAsString()) {
                case "CHECKED" -> {
                    assertTrue(count > 0);
                    if (name.startsWith("DMAV_Gebaeudeadressen_Validierung_")) assertEquals(925, count);
                    if (name.startsWith("DMAV_Grundstuecke_Validierung_")) parcelChecks.merge(rule, count, Integer::sum);
                }
                case "MISSING_RUNTIME_CONTEXT" -> missing.merge(rule, count, Integer::sum);
                case "UNDEFINED_BY_DATA" -> undefined.merge(rule, count, Integer::sum);
                default -> fail(row.toString());
            }
        }
        var cases = HOME.resolve("testsuite/cases");
        try (var paths = Files.walk(cases, 2)) {
            assertEquals(paths.filter(Files::isDirectory).filter(p -> p.getNameCount() == cases.getNameCount() + 2)
                    .filter(p -> parcels || !p.getParent().getFileName().toString().equals("Grundstuecke"))
                    .filter(p -> addresses || !p.getParent().getFileName().toString().equals("Gebaeudeadressen"))
                    .filter(p -> pipes || !p.getParent().getFileName().toString().equals("Rohrleitungen"))
                    .map(p -> p.getFileName().toString()).filter(id -> gwr || !(FullCasesTest.addressGwr(id) || id.equals("GWRC02a") || id.equals("GWRC02c")))
                    // No Bergwerk occurrences in the full municipal basket.
                    .filter(id -> !Set.of("CH087651", "CH087652").contains(id))
                    .collect(Collectors.toSet()), rules);
        }
        assertEquals(70 + (gwr ? 2 : 0) + (parcels ? 9 : 0) + (pipes ? 2 : 0) + (addresses ? (gwr ? 22 : 12) : 0), rules.size());
        if (parcels) {
            assertEquals(Map.of("CH085554", 1468, "CH085551", 1468, "CH085952", 2, "CH086951", 1458,
                    "CH086852", 1458, "CH086851", 1458, "CH087251", 12, "CH087252", 12), parcelChecks);
            assertEquals(Map.of("CH043452", 3861, "CH054351", 436, "CH087351", 12), missing);
            assertEquals(pipes ? Map.of("CH031151", 1, "CH085952", 1466, "CH092551", 1, "CH101503", 1)
                    : Map.of("CH031151", 1, "CH085952", 1466), undefined);
        } else {
            assertTrue(parcelChecks.isEmpty());
            assertEquals(Map.of("CH043452", 3861, "CH054351", 436), missing);
            assertEquals(Map.of("CH031151", 1), undefined);
        }
    }

    @Test
    void localGwrProfileLoadsBothPluginsAndPreservesTheFailingObject() {
        var report = Validator.dmav(1, List.of("--profile", "strict-gwr", "--scope", "449",
                "--gwr", "../references/gwr/buildings.sqlite", "--refdata", "../references/synthetic/Liegenschaft.xtf",
                "../cases/Bodenbedeckung/GWRC02a/valid.xtf", "../cases/Einzelobjekte/GWRC02c/invalid.xtf"));
        assertTrue(report.getAsJsonArray("unchecked").isEmpty());
        assertEquals(1, report.get("violations").getAsInt());
        var diagnostic = report.getAsJsonArray("diagnostics").get(0).getAsJsonObject();
        assertEquals("GWRC02c", diagnostic.getAsJsonObject("ruleLocation").get("declaration").getAsString());
        assertEquals("92543db1-a320-430e-8d94-9e04f0f0ecfb", diagnostic.getAsJsonObject("location").get("tid").getAsString());
    }

    @Test
    void genericValidatorHasNoImplicitTopologyProvider() {
        var report = Validator.invoke(DATA, 5, List.of("--offline", "--json", "--repository", STRICT.toString(),
                "--config", HOME.resolve("config/dmav.ini").toString(), "--refdata", "Toleranzstufen.xtf",
                "FixpunkteKategorie3.xtf"));
        var unchecked = report.getAsJsonArray("unchecked");
        assertEquals(20, unchecked.size());
        for (var gap : unchecked) assertTrue(gap.getAsString().contains("isInside"), gap::toString);
    }

    @Test
    void ownConfigurationIsTheOnlyEntryPointAndMayInheritThePackagedProfile(@TempDir Path dir) throws Exception {
        var user = dir.resolve("custom.ini");
        Files.writeString(user, "[interlis.validator]\nscope=449");
        var args = List.of("--explain-config", "--config", user.toString(), "FixpunkteKategorie3.xtf");
        var own = Validator.dmav(0, args);
        assertEquals(0, own.getAsJsonArray("validationModels").size());
        Files.writeString(user, "[CONFIGURATION]\nbaseConfig=ilidata:dmav.validation.strict.v1_1");
        var inherited = Validator.dmav(0, args);
        assertEquals(1, inherited.getAsJsonArray("validationModels").size());
        assertEquals("DMAV_FixpunkteKategorie3_Validierung_V1_1",
                inherited.getAsJsonArray("validationModels").get(0).getAsString());
        var gwr = Validator.dmav(0, List.of("--profile", "strict-gwr", "--explain-config", "--model", "Einzelobjekte"));
        assertEquals(2, gwr.getAsJsonArray("validationModels").size());
    }

    @Test
    void solothurnExampleUsesOnlyTheConfiguredMunicipalityAndLocalCatalogue() {
        var args = List.of("--config", "../examples/sogis/fixpunkte.ini", "--data-repository", "..",
                "--scope", "449", "FixpunkteKategorie3.xtf");
        var report = Validator.dmav(0, args);
        assertEquals(119, report.get("objects").getAsInt());
        assertEquals(1, report.getAsJsonArray("mappedReferences").size());
        assertEquals("449", report.get("validationScope").getAsString());
        var other = new ArrayList<>(args);
        other.set(other.indexOf("449"), "450");
        var incomplete = Validator.dmav(5, other);
        assertFalse(incomplete.get("completed").getAsBoolean());
        assertFalse(incomplete.has("violations"));
    }

    @Test
    void mappingAndLocalCatalogueSelectTheSameLandDataset() throws Exception {
        var mapped = new ArrayList<>(List.of("--config", "../examples/geowerkstatt/meta.ini",
                "--scope", "449", "--data-repository", ".."));
        mapped.addAll(DATASET.subList(2, DATASET.size()));
        assertCoverage(mapped, false);
        var directMapping = new ArrayList<>(List.of("--refmapping", "../mappings/Grundbestand-Lokal.xtf",
                "--scope", "449"));
        directMapping.addAll(DATASET.subList(2, DATASET.size()));
        assertCoverage(directMapping, false);
    }

    @Test
    void frenchMessageComesFromTheOriginalModel() {
        var report = Validator.dmav(1, List.of("--language", "fr", "--refmapping",
                "../mappings/FixpunkteKategorie3.xtf", "../cases/FixpunkteKategorie3/CH031151/invalid.xtf"));
        assertEquals("(CH031151) GeometrieAltitude ne peut pas être égale à 0.0",
                report.getAsJsonArray("diagnostics").get(0).getAsJsonObject().get("message").getAsString());
    }
}
