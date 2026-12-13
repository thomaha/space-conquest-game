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
    static final String NEW_FACILITY = "__new_facility__";
    private DevelopedFactoryCard() {}
    static TitledPane create(GameState state, String owner, Supplier<GameState> current, Consumer<GameCommand> submit, Set<String> expanded) {
        var box = new VBox(8); var pane = new TitledPane(LocalizationCatalog.text("ui.industry.factory_card.title"), box);
        pane.setId("developed-factories"); pane.setExpanded(false);
        pane.expandedProperty().addListener((observable, old, open) -> {
            if (!open) { expanded.remove(pane.getId()); box.setUserData(new Object()); return; }
            expanded.add(pane.getId()); var request = new Object(); box.setUserData(request);
            box.getChildren().setAll(line(LocalizationCatalog.text("ui.industry.factory_card.loading_generations")));
            FrontendWorkPool.supplyAsync(() -> {
                try { return DataModelLoader.loadTechnologies(); }
                catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
            }).whenComplete((catalog, failure) -> Platform.runLater(() -> {
                if (current.get() != state || box.getUserData() != request) return;
                if (failure != null || state == null) box.getChildren().setAll(line(LocalizationCatalog.text("ui.industry.factory_card.generations_unavailable")));
                else render(box, state, owner, current, submit, catalog.stream().flatMap(t -> t.applications().stream())
                        .filter(a -> a.development() != null && a.development().generations().stream()
                                .anyMatch(DevelopmentDefinition.Generation::facility)).toList(), catalog);
            }));
        });
        pane.setExpanded(expanded.contains(pane.getId())); return pane;
    }
    static void render(VBox box, GameState state, String owner, Supplier<GameState> current,
                               Consumer<GameCommand> submit, List<TechnicalApplication> applications) {
        render(box, state, owner, current, submit, applications, List.of());
    }
    private static void render(VBox box, GameState state, String owner, Supplier<GameState> current,
                               Consumer<GameCommand> submit, List<TechnicalApplication> applications,
                               List<Technology> catalog) {
        box.getChildren().clear();
        if (applications.isEmpty()) { box.getChildren().add(line(LocalizationCatalog.text("ui.industry.factory_card.no_generations"))); return; }
        var app = new ComboBox<String>(); app.setId("factory-generation-application");
        applications.forEach(a -> app.getItems().add(a.id())); app.getSelectionModel().selectFirst();
        app.setMaxWidth(360); app.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return applications.stream().filter(a -> a.id().equals(id))
                    .map(a -> TechnologyDisplayNames.application(a.id())).findFirst()
                    .orElse(LocalizationCatalog.text("ui.technology.unknown_application")); }
            @Override public String fromString(String value) { return value; }
        });
        var body = new ComboBox<String>(); body.setId("factory-generation-site");
        state.commercialHubs().stream().map(CommercialHub::entityId).distinct().sorted().forEach(body.getItems()::add);
        body.getSelectionModel().selectFirst();
        body.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return CorporateDisplayNames.headquarters(state, id); }
            @Override public String fromString(String value) { return body.getItems().stream()
                    .filter(id -> CorporateDisplayNames.headquarters(state, id).equals(value)).findFirst().orElse(null); }
        });
        var target = new ComboBox<String>(); target.setId("factory-generation-target"); target.getItems().add(NEW_FACILITY);
        target.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return facilityChoiceName(state, id); }
            @Override public String fromString(String value) { return null; }
        });
        state.industrialFacilities().stream().filter(f -> f.ownerEntityId().equals(owner) && DevelopedFactory.installation(f) != null
                        && applications.stream().anyMatch(a -> a.id().equals(f.applicationId())))
                .map(IndustrialFacility::id).forEach(target.getItems()::add); target.getSelectionModel().selectFirst();
        var level = new ComboBox<Integer>(); level.setId("factory-generation-level");
        var size = new ComboBox<Integer>(); size.setId("factory-generation-size");
        var scientists = new Spinner<Integer>(1, 100000, 5); scientists.setId("factory-generation-scientists");
        var preview = new Button(LocalizationCatalog.text("ui.industry.factory_card.preview_construction")); preview.setId("factory-generation-preview");
        var build = new Button(LocalizationCatalog.text("ui.industry.factory_card.queue_construction")); build.setDisable(true);
        build.setId("factory-generation-build"); var research = new Button(LocalizationCatalog.text("ui.industry.factory_card.research_generation")); research.setId("factory-generation-research");
        var feedback = line(LocalizationCatalog.text("ui.industry.factory_card.level_zero_note"));
        Runnable researchAvailability = () -> {
            var selected = applications.stream().filter(candidate -> candidate.id().equals(app.getValue())).findFirst().orElse(null);
            var status = ResearchFeedback.developmentStatus(state, owner, selected,
                    level.getValue() == null ? 0 : level.getValue(), catalog);
            String blocker = FactoryResearchStatusDisplay.text(status, catalog);
            research.setDisable(level.getValue() == null || level.getValue() == 0 || !blocker.isEmpty());
            if (level.getValue() != null && level.getValue() > 0)
                feedback.setText(blocker.isEmpty() ? LocalizationCatalog.format("ui.industry.factory_card.generation_research_available", level.getValue()) : blocker);
        };
        var procure = new Button(LocalizationCatalog.text("ui.industry.factory_card.request_machinery_stock")); procure.setId("factory-generation-procure");
        procure.setOnAction(event -> {
            if (current.get() != state || body.getValue() == null || level.getValue() == null || size.getValue() == null) return;
            submit.accept(new RequestFactoryEquipmentStockCommand(owner, body.getValue(), app.getValue(), level.getValue(), size.getValue(),
                    NEW_FACILITY.equals(target.getValue()) ? null : target.getValue()));
            feedback.setText(LocalizationCatalog.text("ui.industry.factory_card.machinery_stock_requested"));
        });
        var pending = new BuildDevelopedFactoryCommand[1];
        feedback.setId("factory-generation-feedback");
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
        level.valueProperty().addListener((o, a, b) -> { sizes.run(); invalidate.run(); researchAvailability.run(); });
        levels.run();
        researchAvailability.run();
        app.valueProperty().addListener((o, a, b) -> researchAvailability.run());
        size.valueProperty().addListener((o, a, b) -> invalidate.run());
        target.valueProperty().addListener((o, a, b) -> {
            var existing = state.industrialFacilities().stream().filter(f -> f.id().equals(b)).findFirst().orElse(null);
            if (existing != null) {
                var installed = DevelopedFactory.installation(existing); app.setValue(existing.applicationId()); body.setValue(existing.planetId());
                level.setValue(installed.sophistication()); size.setValue(installed.size());
                feedback.setText(LocalizationCatalog.format("ui.industry.factory_card.current_installation",
                        installed.sophistication(), installed.size()));
            }
            invalidate.run();
        });
        preview.setOnAction(event -> {
            if (body.getValue() == null || level.getValue() == null || size.getValue() == null) return;
            var command = new BuildDevelopedFactoryCommand(owner, body.getValue(), app.getValue(), level.getValue(), size.getValue(),
                    NEW_FACILITY.equals(target.getValue()) ? null : target.getValue());
            var request = new Object(); box.setUserData(request); build.setDisable(true);
            feedback.setText(LocalizationCatalog.text("ui.industry.factory_card.checking_requirements"));
            FrontendWorkPool.supplyAsync(() -> command.quote(state)).whenComplete((quote, failure) -> Platform.runLater(() -> {
                if (current.get() != state || box.getUserData() != request) return;
                if (failure != null) { feedback.setText(LocalizationCatalog.text("ui.industry.factory_card.preview_unavailable")); return; }
                if (quote.valid()) {
                    double maintenance = estimatedDailyMaintenanceCredits(state, owner, body.getValue(), app.getValue(),
                            target.getValue(), quote.equipment());
                    feedback.setText(LocalizationCatalog.format("ui.industry.factory_card.preview_ready",
                            MaterialDisplayNames.quantitiesKg(quote.materialsKg()), quote.work()) + "\n"
                            + LocalizationCatalog.format("ui.industry.factory_card.daily_maintenance_estimate",
                            String.format(Locale.getDefault(), "%.2f", maintenance)));
                } else feedback.setText(FactoryQuoteBlockerDisplay.text(quote));
                pending[0] = quote.valid() ? command : null; build.setDisable(pending[0] == null);
            }));
        });
        build.setOnAction(event -> {
            if (current.get() == state && pending[0] != null) { submit.accept(pending[0]);
                feedback.setText(LocalizationCatalog.text("ui.industry.factory_card.construction_queued")); invalidate.run(); }
        });
        research.setOnAction(event -> {
            if (current.get() != state || level.getValue() == null || level.getValue() < 1) return;
            submit.accept(new StartResearchCommand(owner, app.getValue(), true, scientists.getValue(), null,
                    new ResearchGeneration(level.getValue(), false)));
            feedback.setText(LocalizationCatalog.text("ui.industry.factory_card.research_queued"));
        });
        box.getChildren().addAll(line(LocalizationCatalog.text("ui.industry.factory_card.application_and_site")), new FlowPane(8, 8, app, body),
                line(LocalizationCatalog.text("ui.industry.factory_card.new_or_existing")), target,
                new FlowPane(8, 8, line(LocalizationCatalog.text("ui.industry.factory_card.sophistication")), level,
                        line(LocalizationCatalog.text("ui.industry.factory_card.size")), size), new FlowPane(8, 8, procure, preview, build),
                new FlowPane(8, 8, line(LocalizationCatalog.text("ui.industry.factory_card.scientists")), scientists, research), feedback,
                decommissionControls(state, owner, current, submit, body));
        var specifications = new VBox(6); specifications.setId("factory-specification"); box.getChildren().add(specifications);
        Runnable refresh = () -> refreshSpecifications(specifications, state, owner, current, applications, app.getValue(), body.getValue(),
                level.getValue(), size.getValue(), target.getValue());
        app.valueProperty().addListener((o, a, b) -> refresh.run()); body.valueProperty().addListener((o, a, b) -> refresh.run());
        level.valueProperty().addListener((o, a, b) -> refresh.run()); size.valueProperty().addListener((o, a, b) -> refresh.run());
        target.valueProperty().addListener((o, a, b) -> refresh.run()); refresh.run();
    }
    private static VBox decommissionControls(GameState state, String owner, Supplier<GameState> current,
                                             Consumer<GameCommand> submit, ComboBox<String> body) {
        var panel = new VBox(4); var target = new ComboBox<String>(); target.setId("factory-decommission-target");
        target.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return facilityChoiceName(state, id); }
            @Override public String fromString(String value) { return null; }
        });
        var preview = new Button(LocalizationCatalog.text("ui.industry.factory_card.preview_recovery")); preview.setId("factory-decommission-preview");
        var decommission = new Button(LocalizationCatalog.text("ui.industry.factory_card.queue_decommission")); decommission.setId("factory-decommission-queue"); decommission.setDisable(true);
        var feedback = line(LocalizationCatalog.text("ui.industry.factory_card.select_factory_for_recovery"));
        var results = new VBox(4); results.setId("factory-decommission-results");
        Runnable refreshTargets = () -> {
            var selected = target.getValue();
            target.getItems().setAll(state.industrialFacilities().stream()
                    .filter(f -> f.ownerEntityId().equals(owner) && body.getValue() != null && body.getValue().equals(f.planetId())
                            && DevelopedFactory.installation(f) != null).map(IndustrialFacility::id).sorted().toList());
            if (selected != null && target.getItems().contains(selected)) target.setValue(selected); else target.getSelectionModel().selectFirst();
        };
        refreshTargets.run(); var pending = new DecommissionDevelopedFactoryCommand[1];
        target.valueProperty().addListener((o, a, b) -> { pending[0] = null; decommission.setDisable(true); results.getChildren().clear(); preview.setDisable(b == null); });
        body.valueProperty().addListener((o, a, b) -> refreshTargets.run()); preview.setDisable(target.getValue() == null);
        preview.setOnAction(event -> previewDecommission(state, owner, current, target, pending, decommission, feedback, results));
        decommission.setOnAction(event -> {
            if (current.get() != state || pending[0] == null) return;
            submit.accept(pending[0]); pending[0] = null; decommission.setDisable(true);
            feedback.setText(LocalizationCatalog.text("ui.industry.factory_card.decommission_queued"));
        });
        panel.getChildren().addAll(line(LocalizationCatalog.text("ui.industry.factory_card.decommission_heading")),
                new FlowPane(8, 8, target, preview, decommission), feedback, results);
        return panel;
    }
    static String facilityChoiceName(GameState state, String facilityId) {
        return IndustrialFacilityDisplayNames.name(state, facilityId);
    }

    static double estimatedDailyMaintenanceCredits(GameState state, String owner, String site, String application,
            String targetId, ProductionEquipment equipment) {
        if (state == null || equipment == null) return 0;
        var existing = state.industrialFacilities().stream().filter(f -> f.id().equals(targetId)).findFirst().orElse(null);
        String body = existing == null ? site : existing.planetId();
        var hubId = existing == null ? null : state.facilityMarketHubIds().get(existing.id());
        var hub = hubId == null
                ? state.commercialHubs().stream().filter(candidate -> candidate.entityId().equals(body)).findFirst().orElse(null)
                : state.commercialHubs().stream().filter(candidate -> candidate.id().equals(hubId)).findFirst().orElse(null);
        if (hub == null) return 0;
        String ownership = state.corporations().stream().anyMatch(corporation -> corporation.id().equals(owner))
                ? IndustrialFacility.PRIVATE_CORPORATE : IndustrialFacility.PUBLIC_STATE;
        var empire = state.empires().stream().filter(candidate -> candidate.id().equals(owner)).findFirst().orElse(null);
        if (empire != null && empire.societyStructure() != null
                && empire.societyStructure().toLowerCase(Locale.ROOT).contains("hive")) ownership = IndustrialFacility.HIVE_GRID;
        var preview = new IndustrialFacility("factory-maintenance-preview", body, application, owner, ownership,
                1, 0, equipment.operatorProfession(), false, 0, equipment);
        return FacilityMaintenancePolicy.dailyMaterialCostCredits(state, preview, hub);
    }
    private static void previewDecommission(GameState state, String owner, Supplier<GameState> current, ComboBox<String> target,
                                            DecommissionDevelopedFactoryCommand[] pending, Button decommission,
                                            Label feedback, VBox results) {
        var id = target.getValue(); if (id == null || current.get() != state) return;
        var command = new DecommissionDevelopedFactoryCommand(owner, id); var request = new Object();
        results.setUserData(request); pending[0] = null; decommission.setDisable(true);
        feedback.setText(LocalizationCatalog.text("ui.industry.factory_card.checking_recovery"));
        FrontendWorkPool.supplyAsync(() -> command.quote(state)).whenComplete((quote, failure) -> Platform.runLater(() -> {
            if (current.get() != state || results.getUserData() != request || !Objects.equals(target.getValue(), id)) return;
            if (failure != null) { feedback.setText(LocalizationCatalog.text("ui.industry.factory_card.recovery_unavailable")); return; }
            if (quote.sale() != null) results.getChildren().setAll(
                    line(LocalizationCatalog.format("ui.industry.factory_card.recovered_materials",
                            MaterialDisplayNames.quantitiesKg(quote.sale().materialsKg()))),
                    line(LocalizationCatalog.format("ui.industry.factory_card.recovery_proceeds",
                            String.format(Locale.getDefault(), "%.2f", quote.sale().credits()),
                            String.format(Locale.getDefault(), "%.2f", quote.sale().tariffCredits()))));
            else results.getChildren().clear();
            if (!quote.residualMaterialsKg().isEmpty()) results.getChildren().add(line(LocalizationCatalog.format(
                    "ui.industry.factory_card.unrecoverable_residue", MaterialDisplayNames.quantitiesKg(quote.residualMaterialsKg()))));
            if (quote.blockerData().isEmpty() && !quote.blockers().isEmpty())
                results.getChildren().add(line(LocalizationCatalog.text("ui.industry.decommission.unclassified_blocker")));
            quote.blockerData().stream().map(DecommissionBlockerDisplay::text)
                    .map(DevelopedFactoryCard::line).forEach(results.getChildren()::add);
            pending[0] = quote.ready() ? command : null; decommission.setDisable(pending[0] == null);
            feedback.setText(LocalizationCatalog.text(quote.ready() ? "ui.industry.factory_card.recovery_ready"
                    : "ui.industry.factory_card.decommission_needs_preparation"));
        }));
    }
    private static void refreshSpecifications(VBox box, GameState state, String owner, Supplier<GameState> current,
                                               List<TechnicalApplication> applications, String app, String body, Integer level, Integer size, String target) {
        var request = new Object(); box.setUserData(request); box.getChildren().setAll(line(LocalizationCatalog.text("ui.industry.factory_card.loading_specification")));
        if (level == null || size == null || body == null) return;
        var application = applications.stream().filter(a -> a.id().equals(app)).findFirst().orElseThrow();
        FrontendWorkPool.supplyAsync(() -> FactorySpecificationCard.describe(state, owner, body, application, level, size, target))
                .whenComplete((rows, failure) -> Platform.runLater(() -> {
                    if (current.get() != state || box.getUserData() != request) return;
                    if (failure != null) box.getChildren().setAll(line(LocalizationCatalog.text("ui.industry.factory_card.specification_unavailable")));
                    else box.getChildren().setAll(rows.stream().map(DevelopedFactoryCard::line).toList());
                }));
    }
    private static Label line(String text) { var label = new Label(text); label.setWrapText(true); label.setTextFill(javafx.scene.paint.Color.LIGHTCYAN); return label; }
}
