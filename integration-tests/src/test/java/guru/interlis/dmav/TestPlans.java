package guru.interlis.dmav;

import guru.interlis.csv.CsvReader;
import guru.interlis.execution.CancellationToken;
import guru.interlis.gwr.GwrSource;
import guru.interlis.model.QualifiedName;
import guru.interlis.repository.DatasetIndex;
import guru.interlis.transfer.*;
import guru.interlis.validation.*;
import guru.interlis.validation.host.ConfigurationResolver;
import guru.interlis.validation.host.TransferModels;
import guru.interlis.validation.jts.JtsGeometryEngine;
import guru.interlis.xtf24.Xtf24Reader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static guru.interlis.dmav.Models.HOME;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

record TestPlans(TransferPlan transfer, ValidationPlan validation) {
    private static final CancellationToken TOKEN = CancellationToken.none();

    static TestPlans prepare(String profile, GwrSource source) throws Exception {
        var index = new DatasetIndex(List.of(HOME.resolve("config")), TOKEN);
        var config = new ConfigurationResolver(HOME, index).resolve(
                Optional.of("config/profiles/" + profile + ".ini"), Map.of(), TOKEN);
        var models = config.values("models");
        var schema = Models.compile(HOME.resolve(source == null ? "models/strict" : "models/strict-gwr"),
                config.validationModels(models));
        var roots = TransferModels.withReferences(schema, models);
        var transfer = assertInstanceOf(TransferPlanningResult.Ready.class,
                TransferPlanner.plan(schema, TransferPlanner.Names.ORIGINAL, roots)).plan();
        var bindings = source == null ? Models.bindings(schema) : Models.gwrBindings(schema, source,
                config.values("scopeParameter").stream().findFirst());
        var primary = models.stream().flatMap(name -> schema.queries().findQualifiedName(QualifiedName.of(name)).stream()).toList();
        var validation = assertInstanceOf(ValidationPlanningResult.Ready.class, ValidationPlanner.plan(
                transfer, ValidationProfile.DATASET, bindings.withGeometry(JtsGeometryEngine.standard()),
                primary, schema.rootModels())).plan();
        return new TestPlans(transfer, validation);
    }

    ValidationReport validate(List<Path> primary, List<Path> references) throws Exception {
        try (var store = new InMemoryValidationStorage();
             var session = DatasetValidator.session(validation, DatasetOptions.defaults(), store)) {
            for (var file : primary) read(session, file, InputRole.PRIMARY);
            for (var file : references) read(session, file, InputRole.REFERENCE);
            return session.finish(TOKEN);
        }
    }

    private void read(DatasetValidationSession session, Path file, InputRole role) throws Exception {
        var input = new InputDescriptor(new InputId(file.toString()), role);
        try (var stream = Files.newInputStream(file)) {
            if (file.toString().endsWith(".csv")) {
                var csv = Models.profile("strict").csvSource("municipalities");
                try (var reader = new CsvReader(transfer, stream, csv.options())) {
                    session.readInput(input, reader, TOKEN);
                }
            } else {
                try (var reader = new Xtf24Reader(transfer, stream)) {
                    if (role == InputRole.REFERENCE) reader.allowAdditionalHeaderModels();
                    session.readInput(input, reader, TOKEN);
                }
            }
        }
    }
}
