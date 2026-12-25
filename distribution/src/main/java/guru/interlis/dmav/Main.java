package guru.interlis.dmav;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class Main {
    private static final Path HOME = Path.of(System.getProperty("dmav.home")).toAbsolutePath();
    private static final String JAVA = Path.of(System.getProperty("java.home"), "bin", "java").toString();

    private Main() { }

    public static void main(String[] args) {
        try {
            switch (args.length == 0 ? "--help" : args[0]) {
                case "--help", "-h" -> System.out.println("""
                        dmav profiles [--profiles FILE]
                        dmav validate --profile NAME --scope BFS [options] FILE
                        dmav validate --profile NAME --explain-config [--json]
                        Options: --profiles FILE --online-refdata --gwr FILE|URL|auto --data-repository DIR|HTTPS
                                 --storage memory|mvstore|file-pool --language CODE --log FILE --xtflog FILE --json
                        dmav test [TOPIC|RULE|--all]
                        """);
                case "profiles" -> {
                    if (args.length != 1 && !(args.length == 3 && args[1].equals("--profiles")))
                        throw new IllegalArgumentException("Expected profiles [--profiles FILE]");
                    profiles(args.length == 3 ? Path.of(args[2]) : PROFILES)
                            .forEach((name, profile) -> System.out.println(name + "\t" + profile.title()));
                }
                case "test" -> test(args);
                case "validate" -> validate(args);
                default -> throw new IllegalArgumentException("Expected validate or test");
            }
        } catch (IllegalArgumentException | IOException e) {
            System.err.println(e.getMessage());
            System.exit(2);
        } catch (InterruptedException cancelled) {
            Thread.currentThread().interrupt();
            System.exit(130);
        }
    }

    private static final Path CONFIG = HOME.resolve("config");
    private static final Path PROFILES = CONFIG.resolve("profiles.tsv");
    private record Profile(String title, String source) { }

    private static Map<String, Profile> profiles(Path list) throws IOException {
        var profiles = new LinkedHashMap<String, Profile>();
        int line = 0;
        for (var row : Files.readAllLines(list)) {
            line++;
            if (row.isBlank() || row.startsWith("#")) continue;
            var fields = row.split("\t", -1);
            if (fields.length != 3 || !fields[0].matches("[a-z0-9][a-z0-9-]*")
                    || fields[1].isBlank() || fields[2].isBlank() || profiles.containsKey(fields[0]))
                throw new IllegalArgumentException(list + ":" + line + " Expected unique name, title and INI source");
            profiles.put(fields[0], new Profile(fields[1], location(list, fields[2])));
        }
        return profiles;
    }

    private static String location(Path list, String value) {
        return value.startsWith("ilidata:") || value.startsWith("https:") || value.equals("auto")
                ? value : list.toAbsolutePath().resolveSibling(value).normalize().toString();
    }

    private static void validate(String[] args) throws IOException, InterruptedException {
        var data = new ArrayList<String>();
        var unique = new HashMap<String, String>();
        var command = new ArrayList<>(List.of("-m", "guru.interlis.validator.cli/guru.interlis.validator.cli.Main",
                "--offline-models", "--separate-models",
                "--repository", HOME.resolve("models/strict-gwr").toString(),
                "--data-repository", CONFIG.toString(),
                "--plugin", HOME.resolve("plugins/dmav-topology.jar").toString()));
        boolean positional = false, explain = false, online = false;
        for (int i = 1; i < args.length; i++) {
            var option = args[i];
            if (positional || !option.startsWith("-")) {
                data.add(option);
            } else if (option.equals("--")) {
                positional = true;
            } else if (Set.of("--json", "--verbose", "--strict-charset", "--explain-config", "--online-refdata").contains(option)) {
                if (option.equals("--explain-config")) explain = true;
                if (option.equals("--online-refdata")) online = true;
                command.add(option);
            } else {
                if (++i == args.length) throw new IllegalArgumentException("Missing value for " + option);
                var value = args[i];
                if (!option.equals("--data-repository") && unique.put(option, value) != null)
                    throw new IllegalArgumentException("Duplicate " + option);
                switch (option) {
                    case "--profiles", "--profile", "--gwr" -> { }
                    case "--scope", "--data-repository", "--language", "--storage", "--temp-dir",
                            "--max-diagnostics", "--log", "--xtflog" -> command.addAll(List.of(option, value));
                    default -> throw new IllegalArgumentException("Unknown option " + option);
                }
            }
        }
        if (!unique.containsKey("--profile")) throw new IllegalArgumentException("Missing --profile (see dmav profiles)");
        var list = Path.of(unique.getOrDefault("--profiles", PROFILES.toString()));
        var profile = profiles(list).get(unique.get("--profile"));
        if (profile == null) throw new IllegalArgumentException("Unknown --profile " + unique.get("--profile") + " (see dmav profiles)");
        if ((!explain || unique.containsKey("--scope")) && !unique.getOrDefault("--scope", "").matches("[0-9]{1,4}"))
            throw new IllegalArgumentException("Expected --scope BFS with 1 to 4 digits");
        if (data.size() > 1 || !explain && data.isEmpty()) throw new IllegalArgumentException("Expected exactly one transfer file");
        command.addAll(List.of("--config", profile.source()));
        var settings = new Properties();
        var installation = CONFIG.resolve("installation.properties");
        try (var reader = Files.newBufferedReader(installation)) { settings.load(reader); }
        for (var option : List.of("--log", "--xtflog")) {
            if (!unique.containsKey(option)) continue;
            var log = Path.of(unique.get(option));
            if (Files.exists(log) && (Files.isSameFile(list, log) || Files.isSameFile(installation, log)))
                throw new IllegalArgumentException("A log cannot overwrite the profile list or installation settings");
        }
        for (var key : List.of("data-repository", "refmapping")) {
            if (settings.containsKey(key)) command.addAll(List.of("--" + key, location(installation, settings.getProperty(key))));
        }
        var plugin = HOME.resolve("plugins/gwr");
        var launcher = new ArrayList<>(List.of(JAVA, "--module-path",
                HOME.resolve("validator/lib") + File.pathSeparator + plugin.resolve("lib"),
                "--add-modules", "org.xerial.sqlitejdbc", "--enable-native-access=org.xerial.sqlitejdbc"));
        command.addAll(List.of("--plugin", plugin.resolve("ilivalid-gwr.jar").toString()));
        String source = unique.getOrDefault("--gwr", location(installation, settings.getProperty("gwr", "auto")));
        launcher.add("-Dguru.interlis.gwr.source=" + source);
        if (online) launcher.add("-Dguru.interlis.gwr.online=true");
        for (var option : List.of("--log", "--xtflog"))
            if (unique.containsKey(option)) launcher.add("-Dguru.interlis.gwr." + option.substring(2) + "=" + unique.get(option));
        command.add("--");
        command.addAll(data);
        launcher.addAll(command);
        launch(launcher);
    }

    private static void test(String[] args) throws IOException, InterruptedException {
        if (args.length > 2) throw new IllegalArgumentException("Expected at most one topic or rule");
        var cp = String.join(File.pathSeparator, HOME.resolve("lib/*").toString(), HOME.resolve("tests/*").toString(),
                HOME.resolve("validator/lib/*").toString(), HOME.resolve("plugins/*").toString(),
                HOME.resolve("plugins/gwr/*").toString(), HOME.resolve("plugins/gwr/lib/*").toString());
        var command = new ArrayList<>(List.of(JAVA, "--enable-native-access=ALL-UNNAMED", "-Xmx768m", "-Ddmav.home=" + HOME));
        boolean integration = args.length == 2 && args[1].equals("--all");
        if (args.length == 2 && !integration) command.add("-Ddmav.case=" + args[1]);
        command.addAll(List.of("-cp", cp, "org.junit.platform.console.ConsoleLauncher", "execute",
                "--fail-if-no-tests", "--disable-ansi-colors",
                integration ? "--select-package=guru.interlis"
                        : "--select-class=guru.interlis.dmav.FullCasesTest"));
        launch(command);
    }

    private static void launch(List<String> command) throws IOException, InterruptedException {
        var child = new ProcessBuilder(command).inheritIO().start();
        try {
            System.exit(child.waitFor());
        } finally {
            if (child.isAlive()) child.destroyForcibly();
        }
    }
}
