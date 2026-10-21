package com.spaceconquest.frontend;

import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.*;

/** Snapshot-only generation controls. Catalog loading and stock quotes run outside the FX thread. */
final class DevelopedFactoryCard {
    private DevelopedFactoryCard() {}
    static TitledPane create(GameState state, String owner, Supplier<GameState> current, Consumer<GameCommand> submit, Set<String> expanded) {
        var box = new VBox(8); var pane = new TitledPane("Factory generations and installed equipment", box);
        pane.setId("developed-factories"); pane.setExpanded(false);
        pane.expandedProperty().addListener((observable, old, open) -> {
            if (!open) { expanded.remove(pane.getId()); box.setUserData(new Object()); return; }
            expanded.add(pane.getId()); var request = new Object(); box.setUserData(request);
            box.getChildren().setAll(line("Loading factory generations..."));
            CompletableFuture.supplyAsync(() -> {
                try { return DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream())
                        .filter(a -> a.development() != null && a.development().generations().stream().anyMatch(DevelopmentDefinition.Generation::facility)).toList(); }
                catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
            }).whenComplete((apps, failure) -> Platform.runLater(() -> {
                if (current.get() != state || box.getUserData() != request) return;
                if (failure != null || state == null) box.getChildren().setAll(line("Factory generations are unavailable."));
                else render(box, state, owner, current, submit, apps);
            }));
        });
        pane.setExpanded(expanded.contains(pane.getId())); return pane;
    }
    static void render(VBox box, GameState state, String owner, Supplier<GameState> current,
                               Consumer<GameCommand> submit, List<TechnicalApplication> applications) {
        box.getChildren().clear();
        if (applications.isEmpty()) { box.getChildren().add(line("No factory generation definitions available.")); return; }
        var app = new ComboBox<String>(); app.setId("factory-generation-application");
        applications.forEach(a -> app.getItems().add(a.id())); app.getSelectionModel().selectFirst();
        app.setMaxWidth(360); app.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return applications.stream().filter(a -> a.id().equals(id)).map(TechnicalApplication::name).findFirst().orElse(id); }
            @Override public String fromString(String value) { return value; }
        });
        var body = new ComboBox<String>(); body.setId("factory-generation-site");
        state.commercialHubs().stream().map(CommercialHub::entityId).distinct().sorted().forEach(body.getItems()::add);
        body.getSelectionModel().selectFirst();
        var target = new ComboBox<String>(); target.setId("factory-generation-target"); target.getItems().add("New facility");
        state.industrialFacilities().stream().filter(f -> f.ownerEntityId().equals(owner) && DevelopedFactory.installation(f) != null
                        && applications.stream().anyMatch(a -> a.id().equals(f.applicationId())))
                .map(IndustrialFacility::id).forEach(target.getItems()::add); target.getSelectionModel().selectFirst();
        var level = new ComboBox<Integer>(); level.setId("factory-generation-level");
        var size = new ComboBox<Integer>(); size.setId("factory-generation-size");
        var scientists = new Spinner<Integer>(1, 100000, 5); scientists.setId("factory-generation-scientists");
        var preview = new Button("Preview construction"); preview.setId("factory-generation-preview"); var build = new Button("Queue construction"); build.setDisable(true);
        build.setId("factory-generation-build"); var research = new Button("Research generation"); research.setId("factory-generation-research");
        var feedback = line("Level 0 workshops need no research. Tools move from stock into installed machinery.");
        var procure = new Button("Request machinery stock"); procure.setId("factory-generation-procure");
        procure.setOnAction(event -> {
            if (current.get() != state || body.getValue() == null || level.getValue() == null || size.getValue() == null) return;
            submit.accept(new RequestFactoryEquipmentStockCommand(owner, body.getValue(), app.getValue(), level.getValue(), size.getValue(),
                    "New facility".equals(target.getValue()) ? null : target.getValue()));
            feedback.setText("Machinery stock target requested for the next tick. Purchases require actual supplier stock and hub funds.");
        });
        var pending = new BuildDevelopedFactoryCommand[1];
        Runnable invalidate = () -> { pending[0] = null; build.setDisable(true); box.setUserData(new Object()); };
        Runnable levels = () -> {
            level.getItems().setAll(applications.stream().filter(a -> a.id().equals(app.getValue())).findFirst().orElseThrow()
                    .development().generations().stream().map(DevelopmentDefinition.Generation::level).sorted().toList());
            level.getSelectionModel().selectFirst(); invalidate.run();
        };
        Runnable sizes = () -> {
            var generation = applications.stream().filter(a -> a.id().equals(app.getValue())).findFirst().orElseThrow()
                    .development().generation(level.getValue() == null ? -1 : level.getValue());
            size.getItems().setAll(generation == null ? List.of() : generation.sizes().keySet().stream().sorted().toList());
            size.getSelectionModel().selectFirst();
        };
        app.valueProperty().addListener((o, a, b) -> levels.run());
        body.valueProperty().addListener((o, a, b) -> invalidate.run());
        level.valueProperty().addListener((o, a, b) -> { sizes.run(); invalidate.run(); research.setDisable(b == null || b == 0); });
        levels.run();
        research.setDisable(level.getValue() == 0);
        size.valueProperty().addListener((o, a, b) -> invalidate.run());
        target.valueProperty().addListener((o, a, b) -> {
            var existing = state.industrialFacilities().stream().filter(f -> f.id().equals(b)).findFirst().orElse(null);
            if (existing != null) {
                var installed = DevelopedFactory.installation(existing); app.setValue(existing.applicationId()); body.setValue(existing.planetId());
                level.setValue(installed.sophistication()); size.setValue(installed.size());
                feedback.setText("Current sophistication " + installed.sophistication() + ", size " + installed.size()
                        + ". Increase size or select a researched higher generation.");
            }
            invalidate.run();
        });
        preview.setOnAction(event -> {
            if (body.getValue() == null || level.getValue() == null || size.getValue() == null) return;
            var command = new BuildDevelopedFactoryCommand(owner, body.getValue(), app.getValue(), level.getValue(), size.getValue(),
                    "New facility".equals(target.getValue()) ? null : target.getValue());
            var request = new Object(); box.setUserData(request); build.setDisable(true); feedback.setText("Checking equipment and construction requirements...");
            CompletableFuture.supplyAsync(() -> command.quote(state)).whenComplete((quote, failure) -> Platform.runLater(() -> {
                if (current.get() != state || box.getUserData() != request) return;
                if (failure != null) { feedback.setText("Construction preview unavailable."); return; }
                feedback.setText(quote.valid() ? "Required stock: " + quote.materialsKg() + " kg. Work: " + quote.work() + "." : quote.blocker());
                pending[0] = quote.valid() ? command : null; build.setDisable(pending[0] == null);
            }));
        });
        build.setOnAction(event -> {
            if (current.get() == state && pending[0] != null) { submit.accept(pending[0]); feedback.setText("Construction requested for the next tick."); invalidate.run(); }
        });
        research.setOnAction(event -> {
            if (current.get() != state || level.getValue() == null || level.getValue() < 1) return;
            submit.accept(new StartResearchCommand(owner, app.getValue(), true, scientists.getValue(), null,
                    new ResearchGeneration(level.getValue(), false)));
            feedback.setText("Generation research requested for the next tick; prerequisites and funded scientists will be checked.");
        });
        box.getChildren().addAll(line("Application and build site"), new FlowPane(8, 8, app, body), line("New or existing factory"), target,
                new FlowPane(8, 8, line("Sophistication"), level, line("Size"), size), new FlowPane(8, 8, procure, preview, build),
                new FlowPane(8, 8, line("Scientists"), scientists, research), feedback);
        var specifications = new VBox(6); specifications.setId("factory-specification"); box.getChildren().add(specifications);
        Runnable refresh = () -> refreshSpecifications(specifications, state, owner, current, applications, app.getValue(), body.getValue(),
                level.getValue(), size.getValue(), target.getValue());
        app.valueProperty().addListener((o, a, b) -> refresh.run()); body.valueProperty().addListener((o, a, b) -> refresh.run());
        level.valueProperty().addListener((o, a, b) -> refresh.run()); size.valueProperty().addListener((o, a, b) -> refresh.run());
        target.valueProperty().addListener((o, a, b) -> refresh.run()); refresh.run();
    }
    private static void refreshSpecifications(VBox box, GameState state, String owner, Supplier<GameState> current,
                                               List<TechnicalApplication> applications, String app, String body, Integer level, Integer size, String target) {
        var request = new Object(); box.setUserData(request); box.getChildren().setAll(line("Loading factory specification..."));
        if (level == null || size == null || body == null) return;
        var application = applications.stream().filter(a -> a.id().equals(app)).findFirst().orElseThrow();
        CompletableFuture.supplyAsync(() -> FactorySpecificationCard.describe(state, owner, body, application, level, size, target))
                .whenComplete((rows, failure) -> Platform.runLater(() -> {
                    if (current.get() != state || box.getUserData() != request) return;
                    if (failure != null) box.getChildren().setAll(line("Factory specification unavailable."));
                    else box.getChildren().setAll(rows.stream().map(DevelopedFactoryCard::line).toList());
                }));
    }
    private static Label line(String text) { var label = new Label(text); label.setWrapText(true); label.setTextFill(javafx.scene.paint.Color.LIGHTCYAN); return label; }
}
