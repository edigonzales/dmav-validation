package guru.interlis.dmav;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static guru.interlis.dmav.Models.HOME;
import static org.junit.jupiter.api.Assertions.*;

/** Run the installed modular CLI, including its own plugin discovery and exit codes. */
final class Validator {
    private Validator() { }

    static JsonObject run(Path cwd, int expected, String... args) {
        var options = new ArrayList<>(List.of("--offline", "--json",
                "--plugin", HOME.resolve("plugins/dmav-topology.jar").toString()));
        options.addAll(List.of(args));
        return invoke(cwd, expected, options);
    }

    static JsonObject invoke(Path cwd, int expected, List<String> args) {
        return invoke(cwd, expected, args, null);
    }

    static JsonObject invoke(Path cwd, int expected, List<String> args, Path userHome) {
        var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Xmx768m", "--module-path", HOME.resolve("validator/lib").toString(),
                "-m", "guru.interlis.validator.cli/guru.interlis.validator.cli.Main"));
        if (userHome != null) command.add(1, "-Duser.home=" + userHome);
        command.addAll(args);
        return report(cwd, expected, command);
    }

    /** Exercises the generic validator's shared dataset mode, including multiple files. */
    static JsonObject technical(int expected, List<String> args) {
        var options = new ArrayList<>(List.of("--offline", "--json", "--repository", HOME.resolve("models/strict-gwr").toString(),
                "--data-repository", HOME.resolve("config").toString(), "--plugin", HOME.resolve("plugins/dmav-topology.jar").toString()));
        var remaining = new ArrayList<>(args);
        int gwr = remaining.indexOf("--gwr");
        if (!remaining.contains("--config")) options.addAll(List.of("--config",
                HOME.resolve(gwr < 0 ? "config/dmav.ini" : "config/dmav-gwr.ini").toString()));
        if (gwr < 0) {
            options.addAll(remaining);
            return invoke(Models.DATA, expected, options);
        }
        remaining.remove(gwr);
        var source = remaining.remove(gwr);
        var plugin = HOME.resolve("plugins/gwr");
        var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Xmx768m", "-Dguru.interlis.gwr.database=" + source, "--module-path",
                HOME.resolve("validator/lib") + java.io.File.pathSeparator + plugin.resolve("lib"),
                "--add-modules", "org.xerial.sqlitejdbc", "--enable-native-access=org.xerial.sqlitejdbc",
                "-m", "guru.interlis.validator.cli/guru.interlis.validator.cli.Main",
                "--plugin", plugin.resolve("ilivalid-gwr.jar").toString(),
                "--scope-parameter", "DMAV_GwrRuntime_V1_0.Municipality"));
        command.addAll(options);
        command.addAll(remaining);
        return report(Models.DATA, expected, command);
    }

    static JsonObject dmav(int expected, List<String> args) {
        return report(Models.DATA, expected, starter(args));
    }

    static List<String> starter(List<String> args) {
        var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Ddmav.home=" + HOME, "-cp", HOME.resolve("lib/*") + java.io.File.pathSeparator + HOME.resolve("validator/lib/*"),
                "guru.interlis.dmav.Main", "validate", "--json"));
        command.addAll(args);
        return command;
    }

    private static JsonObject report(Path cwd, int expected, List<String> command) {
        try {
            var output = Files.createTempFile("dmav-report-", ".json");
            try {
                var process = new ProcessBuilder(command).directory(cwd.toFile())
                        .redirectOutput(output.toFile()).redirectError(ProcessBuilder.Redirect.INHERIT).start();
                try {
                    assertTrue(process.waitFor(120, TimeUnit.SECONDS), "Validator timed out");
                    var text = Files.readString(output);
                    assertEquals(expected, process.exitValue(), text);
                    var json = JsonParser.parseString(text).getAsJsonObject();
                    assertEquals(expected, json.get("exitCode").getAsInt());
                    return json;
                } finally {
                    if (process.isAlive()) {
                        process.descendants().forEach(ProcessHandle::destroyForcibly);
                        process.destroyForcibly().waitFor();
                    }
                }
            } finally {
                Files.deleteIfExists(output);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError(interrupted);
        } catch (IOException failure) {
            throw new AssertionError(failure);
        }
    }
}
