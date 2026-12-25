package guru.interlis.dmav;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

record FullCase(String topic, String rule, String profile, List<String> references, List<String> positive, List<String> negative) {
    static final Path SUITE = Models.HOME.resolve("testsuite");

    static List<FullCase> all() throws IOException {
        var cases = new ArrayList<FullCase>();
        var rules = new HashSet<String>();
        var expected = new HashSet<Path>();
        for (var line : Files.readAllLines(SUITE.resolve("cases.tsv")).stream().skip(1).toList()) {
            var fields = line.split("\t", -1);
            assertEquals(5, fields.length, line);
            var path = fields[0].split("/");
            assertEquals(2, path.length, line);
            assertTrue(rules.add(path[1]), "Duplicate rule " + line);
            var pair = new FullCase(path[0], path[1], fields[1], entries(fields[2]), entries(fields[3]), entries(fields[4]));
            assertTrue(pair.positive().stream().allMatch(i -> i.startsWith("UNDEFINED_BY_DATA:")), line);
            assertTrue(pair.negative().contains("ERROR:" + pair.rule())
                    || pair.negative().contains("WARNING:" + pair.rule()), line);
            cases.add(pair);
            expected.add(pair.directory().resolve("valid.xtf"));
            expected.add(pair.directory().resolve("invalid.xtf"));
        }
        try (var files = Files.walk(SUITE.resolve("cases"))) {
            files.filter(p -> p.toString().endsWith(".xtf"))
                    .forEach(p -> assertTrue(expected.remove(p), () -> "Unlisted transfer " + p));
        }
        assertTrue(expected.isEmpty(), () -> "Missing transfers " + expected);
        return cases;
    }

    private static List<String> entries(String field) {
        return field.equals("-") ? List.of() : List.of(field.split(","));
    }

    Path directory() { return SUITE.resolve("cases").resolve(topic).resolve(rule); }
    @Override public String toString() { return topic + "/" + rule; }
}
