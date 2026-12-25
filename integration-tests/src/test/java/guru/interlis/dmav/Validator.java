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
                "-Xmx512m", "--module-path", HOME.resolve("validator/lib").toString(),
                "-m", "guru.interlis.validator.cli/guru.interlis.validator.cli.Main"));
        if (userHome != null) command.add(1, "-Duser.home=" + userHome);
        command.addAll(args);
        return report(cwd, expected, command);
    }

    static JsonObject dmav(int expected, List<String> args) {
        var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Ddmav.home=" + HOME, "-cp", HOME.resolve("lib/*") + java.io.File.pathSeparator + HOME.resolve("validator/lib/*"),
                "guru.interlis.dmav.Main", "validate", "--json"));
        command.addAll(args);
        return report(Models.DATA, expected, command);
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
