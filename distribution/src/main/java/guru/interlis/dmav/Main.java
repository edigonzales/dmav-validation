package guru.interlis.dmav;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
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
                        dmav validate [--config SOURCE] [--model TOPIC] [--refdata FILE] [--storage memory|mvstore|file-pool] [--json] FILE...
                        dmav validate --profile strict-gwr --scope BFS --gwr FILE|URL|auto [options] FILE...
                        dmav validate [--config SOURCE] --explain-config [--json]
                        Options: --online-refdata --scope BFS --language CODE --data-repository DIR --refmapping SOURCE
                                 --ref-model NAME --repository DIR
                        dmav test [TOPIC|RULE|--all]
                        """);
                case "test" -> test(args);
                case "validate" -> validate(args);
                default -> throw new IllegalArgumentException("Expected validate or test");
            }
        } catch (IllegalArgumentException | IOException | XMLStreamException e) {
            System.err.println(e.getMessage());
            System.exit(2);
        } catch (InterruptedException cancelled) {
            Thread.currentThread().interrupt();
            System.exit(130);
        }
    }

    private static void validate(String[] args) throws IOException, XMLStreamException, InterruptedException {
        var topics = EnumSet.noneOf(Topic.class);
        var data = new ArrayList<String>();
        String profile = "strict";
        String scope = null;
        String config = null;
        boolean explain = false;
        String source = null;
        var unique = new HashSet<String>();
        var logs = new ArrayList<Path>();
        var command = new ArrayList<>(List.of(
                "-m", "guru.interlis.validator.cli/guru.interlis.validator.cli.Main", "--offline", "--plugin",
                HOME.resolve("plugins/dmav-topology.jar").toString()));
        boolean positional = false;
        for (int i = 1; i < args.length; i++) {
            var option = args[i];
            if (positional || !option.startsWith("-")) {
                data.add(option);
            } else if (option.equals("--")) {
                positional = true;
            } else if (option.equals("--online-refdata")) {
                command.remove("--offline");
                command.add("--offline-models");
                command.add(option);
            } else if (option.equals("--explain-config")) {
                explain = true;
                command.add(option);
            } else if (Set.of("--json", "--partial", "--verbose", "--strict-charset").contains(option)) {
                command.add(option);
            } else {
                if (++i == args.length) throw new IllegalArgumentException("Missing value for " + option);
                var value = args[i];
                if (Set.of("--config", "--scope", "--profile", "--gwr").contains(option) && !unique.add(option))
                    throw new IllegalArgumentException("Duplicate " + option);
                if (option.equals("--log") || option.equals("--xtflog")) logs.add(Path.of(value));
                switch (option) {
                    case "--config" -> config = value;
                    case "--scope" -> scope = value;
                    case "--gwr" -> source = value;
                    case "--profile" -> profile = value;
                    case "--model" -> topics.add(Topic.named(value));
                    case "--refdata", "--refmapping", "--ref-model", "--data-repository", "--language",
                            "--repository", "--storage", "--temp-dir", "--max-diagnostics", "--log", "--xtflog" ->
                            command.addAll(List.of(option, value));
                    default -> throw new IllegalArgumentException("Unknown option " + option);
                }
            }
        }
        if (scope != null) {
            if (!scope.matches("[0-9]{1,4}")) throw new IllegalArgumentException("Expected --scope BFS 0..9999");
            command.addAll(List.of("--scope", scope));
        }
        boolean explicit = !topics.isEmpty();
        var present = new HashSet<String>();
        for (var file : data) readModels(Path.of(file), present);
        if (topics.isEmpty()) {
            for (var t : Topic.values()) if (present.contains(t.data)) topics.add(t);
        }
        if (topics.isEmpty() && (!explain || !data.isEmpty())) throw new IllegalArgumentException("No supported primary DMAV 1.1 model");
        var launcher = new ArrayList<>(List.of(JAVA, "--module-path"));
        var libraries = HOME.resolve("validator/lib").toString();
        if (profile.equals("strict-gwr") && !explain) {
            if (source == null || source.isBlank())
                throw new IllegalArgumentException("strict-gwr requires --scope 0..9999 and --gwr FILE|URL|auto");
            if (!topics.contains(Topic.Einzelobjekte) && !topics.contains(Topic.Bodenbedeckung)
                    && !topics.contains(Topic.Gebaeudeadressen))
                throw new IllegalArgumentException("GWR requires Bodenbedeckung, Einzelobjekte or Gebaeudeadressen");
            var database = GwrDump.database(source);
            if (!Files.isRegularFile(database)) throw new IOException("Missing GWR database " + database);
            for (Path log : logs) {
                if (Files.exists(log) && Files.isSameFile(database, log))
                    throw new IllegalArgumentException("A log cannot overwrite the GWR database");
            }
            var plugin = HOME.resolve("plugins/gwr");
            launcher.addAll(List.of(libraries + File.pathSeparator + plugin.resolve("lib"),
                    "--add-modules", "org.xerial.sqlitejdbc", "--enable-native-access=org.xerial.sqlitejdbc",
                    "-Dguru.interlis.gwr.database=" + database.toRealPath()));
            command.addAll(List.of("--plugin", plugin.resolve("ilivalid-gwr.jar").toString(),
                    "--scope-parameter", "DMAV_GwrRuntime_V1_0.Municipality"));
        } else if ((profile.equals("strict") && source == null) || (explain && profile.equals("strict-gwr"))) {
            launcher.add(libraries);
        } else {
            throw new IllegalArgumentException("Use strict or strict-gwr with --scope and --gwr");
        }
        command.addAll(List.of("--repository", HOME.resolve("models").resolve(profile).toString(),
                "--data-repository", HOME.resolve("config").toString(),
                "--config", config != null ? config : profile.equals("strict-gwr")
                        ? "ilidata:dmav.validation.strict-gwr.v1_1" : "ilidata:dmav.validation.strict.v1_1"));
        for (var topic : topics) {
            if (!data.isEmpty() && !present.contains(topic.data)) throw new IllegalArgumentException("Missing input for " + topic.data);
            if (explicit) command.addAll(List.of("--validation-for", topic.data));
        }
        command.add("--");
        command.addAll(data);
        launcher.addAll(command);
        launch(launcher);
    }

    // Only inspect the header. Decoding the transfer remains the validator's job.
    private static void readModels(Path file, Set<String> names) throws IOException, XMLStreamException {
        var factory = XMLInputFactory.newDefaultFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        var ns = "http://www.interlis.ch/xtf/2.4/INTERLIS";
        try (var stream = Files.newInputStream(file)) {
            var xml = factory.createXMLStreamReader(stream);
            try {
                while (xml.hasNext()) {
                    int event = xml.next();
                    if (event == XMLStreamConstants.DTD) throw new XMLStreamException("DTD in " + file);
                    if (event != XMLStreamConstants.START_ELEMENT || !ns.equals(xml.getNamespaceURI())) continue;
                    if (xml.getLocalName().equals("datasection")) return;
                    if (xml.getLocalName().equals("model")) names.add(xml.getElementText().strip());
                }
            } finally {
                xml.close();
            }
        }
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
                integration ? "--select-package=guru.interlis.dmav"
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
