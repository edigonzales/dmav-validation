package guru.interlis.dmav;

import guru.interlis.execution.*;
import guru.interlis.gwr.*;
import guru.interlis.transfer.*;
import guru.interlis.validation.*;
import guru.interlis.xtf24.Xtf24Reader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import static guru.interlis.dmav.Models.DATA;
import static org.junit.jupiter.api.Assertions.*;

class GwrAddressTest {
    private static final String REGISTER = "../references/gwr/addresses.sqlite";
    private static final String MAPPING = "../mappings/Gebaeudeadressen.xtf";

    @ParameterizedTest
    @ValueSource(strings = {"memory", "mvstore", "file-pool"})
    void allEntrancesAndMunicipalSetAreChecked(String storage) {
        var report = Validator.dmav(0, List.of("--storage", storage, "--profile", "strict-gwr", "--scope", "449",
                "--gwr", REGISTER, "--refmapping", MAPPING, "Gebaeudeadressen.xtf"));
        assertEquals(1030, report.get("objects").getAsInt());
        assertTrue(report.getAsJsonArray("diagnostics").isEmpty());
        assertTrue(report.getAsJsonArray("unchecked").isEmpty());
        int checks = 0;
        for (var item : report.getAsJsonArray("viewConstraints")) {
            var row = item.getAsJsonObject();
            String name = row.get("constraint").getAsString();
            if (!name.contains("_Validierung_")) continue;
            assertEquals("CHECKED", row.get("status").getAsString(), name);
            assertEquals(name.endsWith(".GWRC04") ? 1 : 925, row.get("occurrences").getAsInt(), name);
            checks++;
        }
        assertEquals(22, checks);
    }

    @Test
    void missingLocalitiesLeaveOnlyPostalChecksOpen() {
        var report = Validator.dmav(5, List.of("--profile", "strict-gwr", "--scope", "449",
                "--gwr", "../references/gwr/address-cases.sqlite", "--refdata", "Bodenbedeckung.xtf",
                "../cases/Gebaeudeadressen/GWRC09/valid.xtf"));
        assertTrue(report.getAsJsonArray("diagnostics").isEmpty());
        var open = new java.util.HashSet<String>();
        for (var item : report.getAsJsonArray("unchecked")) {
            String entry = item.getAsString();
            assertTrue(entry.startsWith("MISSING_RUNTIME_CONTEXT "));
            open.add(entry.substring(entry.lastIndexOf('.') + 1));
        }
        assertEquals(Set.of("GWRC08", "GWRC09", "GWRB05"), open);
    }

    @ParameterizedTest
    @ValueSource(ints = {1010, 1080})
    void excludedCategoriesPermitFewerEntrances(int category, @TempDir Path dir) throws Exception {
        var db = Files.copy(DATA.resolve("../references/gwr/address-cases.sqlite"), dir.resolve("register.sqlite"));
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + db);
             var statement = connection.prepareStatement("UPDATE building SET GKAT=? WHERE EGID=502251938")) {
            statement.setInt(1, category);
            assertEquals(1, statement.executeUpdate());
        }
        var report = Validator.dmav(0, List.of("--profile", "strict-gwr", "--scope", "449",
                "--gwr", db.toString(), "--refmapping", MAPPING, "../cases/Gebaeudeadressen/GWRC13/invalid.xtf"));
        assertTrue(report.getAsJsonArray("diagnostics").isEmpty());
    }

    @Test
    void additionalAvEntranceDoesNotViolateLowerBound(@TempDir Path dir) throws Exception {
        var db = Files.copy(DATA.resolve("../references/gwr/address-cases.sqlite"), dir.resolve("register.sqlite"));
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + db);
             var statement = connection.createStatement()) {
            assertEquals(1, statement.executeUpdate("DELETE FROM entrance WHERE EGID=502251938 AND EDID=0"));
            assertEquals(1, statement.executeUpdate("UPDATE entrance SET DEINR='1b' WHERE EGID=103"));
        }
        var report = Validator.dmav(1, List.of("--profile", "strict-gwr", "--scope", "449",
                "--gwr", db.toString(), "--refmapping", MAPPING, "../cases/Gebaeudeadressen/GWRC09/valid.xtf"));
        var diagnostics = report.getAsJsonArray("diagnostics");
        assertEquals(1, diagnostics.size(), diagnostics::toString);
        assertEquals("GWRC03", diagnostics.get(0).getAsJsonObject().getAsJsonObject("ruleLocation")
                .get("declaration").getAsString());
    }

    @Test
    void oneMunicipalReadPerSessionIncludingCancellation() throws Exception {
        var source = new CountingSource();
        var plans = FullCasesTest.addresses(source);
        for (int i = 1; i <= 3; i++) {
            source.cancel = i == 2;
            if (source.cancel) assertThrows(OperationCancelledException.class, () -> run(plans));
            else assertEquals(0, run(plans).detectedDiagnostics());
            assertEquals(i, source.opens);
            assertEquals(i, source.reads);
            assertEquals(i, source.closes);
        }
    }

    private static ValidationReport run(FullCasesTest.Plans plans) throws Exception {
        try (var store = new InMemoryValidationStorage();
             var session = DatasetValidator.session(plans.validation(), DatasetOptions.defaults(), store)) {
            for (String file : List.of("Gebaeudeadressen.xtf", "Bodenbedeckung.xtf",
                    "../references/swisstopo/OfficialIndexOfLocalities_449.xtf")) {
                var role = file.equals("Gebaeudeadressen.xtf") ? InputRole.PRIMARY : InputRole.REFERENCE;
                try (var reader = new Xtf24Reader(plans.transfer(), Files.newInputStream(DATA.resolve(file)))) {
                    if (role == InputRole.REFERENCE) reader.allowAdditionalHeaderModels();
                    session.readInput(new InputDescriptor(new InputId(file), role), reader, CancellationToken.none());
                }
            }
            return session.finish(CancellationToken.none());
        }
    }

    private static final class CountingSource implements GwrSource {
        int opens, reads, closes;
        boolean cancel;
        @Override public Set<Integer> buildings(int municipality, CancellationToken token) {
            return fail("Unexpected separate identifier query");
        }
        @Override public Snapshot open(CancellationToken token) {
            opens++;
            var delegate = new SqliteGwrSource(DATA.resolve(REGISTER)).open(token);
            return new Snapshot() {
                @Override public void municipality(int bfs, Consumer<Building> visitor) {
                    reads++;
                    assertEquals(449, bfs);
                    if (cancel) CancellationToken.requested(CancellationReason.USER_REQUESTED).throwIfCancellationRequested();
                    delegate.municipality(bfs, visitor);
                }
                @Override public void postcode(int code, Consumer<Building> visitor) { fail("Unexpected postcode " + code); }
                @Override public void building(int egid, Consumer<Building> visitor) { fail("Unexpected EGID " + egid); }
                @Override public void close() { closes++; delegate.close(); }
            };
        }
    }
}
