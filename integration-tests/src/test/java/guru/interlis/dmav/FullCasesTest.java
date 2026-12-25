package guru.interlis.dmav;

import guru.interlis.gwr.SqliteGwrSource;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.file.Path;
import java.util.*;

import static guru.interlis.dmav.FullCase.SUITE;
import static guru.interlis.validation.ValidationCoverage.ConstraintStatus.CHECKED;
import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FullCasesTest {
    private static final Path REFERENCES = SUITE.resolve("references");
    private final Map<Key, TestPlans> plans = new HashMap<>();
    private record Key(String profile, Optional<String> register) { }

    List<FullCase> cases() throws Exception {
        var filter = System.getProperty("dmav.case");
        var pairs = FullCase.all().stream().filter(c -> filter == null
                || filter.equalsIgnoreCase(c.rule()) || filter.equalsIgnoreCase(c.topic())).toList();
        assertFalse(pairs.isEmpty(), () -> "Unknown DMAV case " + filter);
        return pairs;
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void fullTransfersDemonstrateOneRule(FullCase pair) throws Exception {
        var registers = pair.references().stream().filter(r -> r.endsWith(".sqlite")).toList();
        assertTrue(registers.size() <= 1, pair.toString());
        var register = registers.stream().findFirst();
        var key = new Key(pair.profile(), register);
        if (!plans.containsKey(key)) {
            var source = register.map(r -> new SqliteGwrSource(REFERENCES.resolve(r))).orElse(null);
            plans.put(key, TestPlans.prepare(pair.profile(), source));
        }
        check(pair, plans.get(key), "valid.xtf", pair.positive());
        check(pair, plans.get(key), "invalid.xtf", pair.negative());
    }

    private void check(FullCase pair, TestPlans plan, String file, List<String> expected) throws Exception {
        var primary = pair.directory().resolve(file);
        var references = pair.references().stream().filter(r -> !r.endsWith(".sqlite")).map(REFERENCES::resolve).toList();
        var report = plan.validate(List.of(primary), references);
        assertEquals(report.detectedDiagnostics(), report.examples().size(), "Truncated diagnostics " + primary);
        var actual = new ArrayList<String>();
        for (var issue : report.examples()) {
            actual.add(issue.severity() + ":" + plan.validation().declarationName(issue.rule().declaration()).last());
        }
        boolean checked = false;
        for (var row : report.coverage().constraints()) {
            var rule = plan.validation().declarationName(row.constraint()).last();
            if (row.status() != CHECKED) actual.add(row.status() + ":" + rule);
            else if (rule.equals(pair.rule())) checked = true;
        }
        assertEquals(expected.stream().sorted().toList(), actual.stream().sorted().toList(), primary.toString());
        assertTrue(checked, () -> "Unchecked " + primary);
    }
}
