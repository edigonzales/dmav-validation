package guru.interlis.dmav;

import guru.interlis.compiler.*;
import guru.interlis.execution.CancellationToken;
import guru.interlis.model.CompiledSchema;
import guru.interlis.source.*;
import guru.interlis.syntax.*;
import guru.interlis.validation.*;
import guru.interlis.repository.DatasetIndex;
import guru.interlis.validation.host.*;
import guru.interlis.validation.functions.MathFunctions;
import guru.interlis.validation.functions.TextFunctions;
import guru.interlis.validation.functions.ElementsFunctions;
import guru.interlis.validation.functions.ObjectPoolFunctions;
import guru.interlis.dmav.topology.DmavTopologyFunctions;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Compiles a flat offline profile using the public compiler and validation SDK. */
final class Models {
    static final Path HOME = Path.of(System.getProperty("dmav.home")).toAbsolutePath();
    static final Path DATA = HOME.resolve("testsuite/datasets");
    static final Path STRICT = HOME.resolve("models/strict");
    static final Path ORIGINAL = HOME.resolve("models/original");
    private static final CancellationToken TOKEN = CancellationToken.none();

    private Models() { }

    static EffectiveValidationConfiguration profile(String name) throws java.io.IOException {
        var index = new DatasetIndex(List.of(HOME.resolve("config")), TOKEN);
        return new ConfigurationResolver(HOME, index).resolve(
                Optional.of("ilidata:dmav.validation." + name + ".v1_1"), Map.of(), TOKEN);
    }

    static RuntimeBindings bindings(CompiledSchema schema) {
        return registry(schema).bindings();
    }

    static FunctionRegistry registry(CompiledSchema schema) {
        var registry = new FunctionRegistry(schema);
        new MathFunctions().register(registry);
        new TextFunctions().register(registry);
        new ElementsFunctions().register(registry);
        new ObjectPoolFunctions().register(registry);
        new DmavTopologyFunctions().register(registry);
        return registry;
    }

    static RuntimeBindings addressBindings(CompiledSchema schema, guru.interlis.gwr.GwrSource source) {
        var registry = registry(schema);
        new guru.interlis.gwr.GwrFunctions(source).register(registry);
        var parameter = schema.queries().findQualifiedName(guru.interlis.model.QualifiedName.of(
                "DMAV_GwrRuntime_V1_0", "Municipality")).getFirst();
        return new RuntimeBindings(Map.of(parameter, new guru.interlis.transfer.TransferValue.NumberValue(
                "449", java.math.BigDecimal.valueOf(449))), registry.bindings().functions());
    }

    static CompiledSchema compile(String... roots) throws Exception {
        return compile(STRICT, List.of(roots));
    }

    static CompiledSchema compile(Path directory, List<String> models, Path... additional) throws Exception {
        var sources = new LinkedHashMap<SourceId, SourceText>();
        try (var files = Files.list(directory)) {
            for (var file : java.util.stream.Stream.concat(files, Arrays.stream(additional)).filter(p -> p.toString().endsWith(".ili")).sorted().toList()) {
                var id = new SourceId(file.toUri().toString());
                sources.put(id, new SourceText(id, new SourceRevision(1), Files.readString(file)));
            }
        }
        var syntax = SyntaxServices.create();
        var uses = new ArrayList<ImportSite>();
        var locations = new HashMap<String, ModelLocation>();
        for (var source : sources.values()) {
            var parsed = syntax.parse(source, ParseOptions.defaults(ParseMode.EDITOR), TOKEN);
            for (var model : parsed.root().models()) {
                if (locations.put(model.name(), new ModelLocation(source.id(), source.revision(), model.name(),
                        Optional.of(model.modelVersion()), model.range().startOffset())) != null) throw new IllegalArgumentException("Duplicate model " + model.name());
                for (var use : model.imports()) {
                    if (!use.modelName().equals("INTERLIS")) {
                        uses.add(new ImportSite(use.range(), model.name(), use.modelName()));
                    }
                }
            }
        }
        var imports = uses.stream().map(use -> new ImportBinding(use,
                new ImportResolution.Resolved(locations.get(use.importedModel())))).toList();
        var roots = models.stream()
                .<ModelSelector>map(name -> new ModelSelector.ByName(name, Optional.empty(), Optional.empty())).toList();
        var inputs = SourceSet.of(sources, imports, List.of(), new ResolutionFingerprint("dmav"));
        var request = new CompilationRequest(roots, inputs, CompilerOptions.defaults());
        var outcome = CompilerEngines.create().compile(request, TOKEN);
        if (!(outcome instanceof CompilationOutcome.Succeeded compiled)) {
            throw new IllegalArgumentException(outcome instanceof CompilationOutcome.Rejected rejected
                    ? rejected.analysis().diagnostics().toString() : outcome.toString());
        }
        return compiled.schema();
    }
}
