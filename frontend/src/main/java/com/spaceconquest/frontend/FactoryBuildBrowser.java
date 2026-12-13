package com.spaceconquest.frontend;

import com.spaceconquest.control.command.GameCommand;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.text.Collator;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.*;

/** Searchable construction catalog. Selection is local UI state; quotes use immutable snapshots. */
final class FactoryBuildBrowser {
    static final class Selection {
        String site = "", application = "", search = "", filter = "researched",
                target = DevelopedFactoryCard.NEW_FACILITY, type = "all";
        Integer generation, size;
    }
    record Choice(TechnicalApplication application, String status, boolean researched, boolean stocked, String facilityType) {
        Choice(TechnicalApplication application, String status, boolean researched, boolean stocked) { this(application, status, researched, stocked, application.id()); }
        @Override public String toString() { return TechnologyDisplayNames.application(application.id(), application.name()) + "\n" + status; }
    }
    private FactoryBuildBrowser() {}
    static VBox create(GameState state, String owner, Supplier<GameState> current, Consumer<GameCommand> submit, Selection selection) {
        return create(state, owner, current, submit, selection, null);
    }
    static VBox create(GameState state, String owner, Supplier<GameState> current, Consumer<GameCommand> submit, Selection selection, String fixedSite) {
        var root = new VBox(10); root.setId("factory-build-browser"); root.setMinSize(0, 0); AccessibleUi.apply(root);
        if (state == null) { root.getChildren().add(label(LocalizationCatalog.text("ui.industry.build.no_snapshot"))); return root; }
        var site = new ComboBox<String>(); site.setId("factory-build-site");
        if (fixedSite != null) { site.getItems().add(fixedSite); selection.site = fixedSite; site.setDisable(true); }
        else state.commercialHubs().stream().map(CommercialHub::entityId).distinct().filter(id -> controlledSite(state, owner, id)).sorted().forEach(site.getItems()::add);
        site.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return CorporateDisplayNames.headquarters(state, id); }
            @Override public String fromString(String value) { return site.getItems().stream()
                    .filter(id -> CorporateDisplayNames.headquarters(state, id).equals(value)).findFirst().orElse(null); }
        });
        site.setValue(site.getItems().contains(selection.site) ? selection.site : site.getItems().stream().findFirst().orElse(null));
        selection.site = site.getValue();
        var ownerLabel = label(LocalizationCatalog.format("ui.industry.build.owner", FacilityOwnerDisplayNames.name(state, owner)));
        ownerLabel.setId("factory-build-owner");
        var search = new TextField(selection.search); search.setId("factory-build-search");
        search.setPromptText(LocalizationCatalog.text("ui.industry.build.search.prompt"));
        search.setAccessibleText(LocalizationCatalog.text("ui.industry.build.search.accessible"));
        var filter = new ComboBox<String>(); filter.setId("factory-build-filter");
        filter.getItems().setAll("researched", "stocked", "all");
        filter.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return id == null ? "" : LocalizationCatalog.text("ui.industry.build.filter." + id); }
            @Override public String fromString(String value) { return filter.getItems().stream().filter(id -> toString(id).equals(value)).findFirst().orElse(null); }
        });
        filter.setValue(filter.getItems().contains(selection.filter) ? selection.filter : "researched");
        var type = FacilityListGroups.filter("factory-build-type", selection.type);
        var list = new ListView<Choice>(); list.setId("factory-build-list");
        FacilityListGroups.configure(list, choice -> FacilityListGroups.type(choice.application()), Choice::toString);
        list.setStyle("-fx-control-inner-background: #15233b;");
        var detail = new VBox(10); detail.setId("factory-build-detail");
        var scroll = new ScrollPane(detail); scroll.setMinWidth(0); scroll.setFitToWidth(true); scroll.setStyle("-fx-background: #101b30; -fx-background-color: transparent;");
        var split = IndustryLayout.columns(list, scroll, 34);
        var summary = label(LocalizationCatalog.text("ui.industry.build.loading")); summary.setId("factory-build-summary");
        root.getChildren().addAll(new FlowPane(8, 8, label(LocalizationCatalog.text("ui.industry.build.site")), site,
                ownerLabel, filter, type),
                search, summary, split);
        final List<Choice> choices = new ArrayList<>();
        Runnable filterRows = () -> {
            selection.search = search.getText(); selection.filter = filter.getValue(); selection.type = type.getValue();
            String query = selection.search.strip().toLowerCase(Locale.ROOT);
            var rows = choices.stream().filter(choice -> FacilityListGroups.includes(selection.type, FacilityListGroups.type(choice.application())))
                    .filter(choice -> matches(choice, query))
                    .filter(choice -> "all".equals(selection.filter) || choice.researched())
                    .filter(choice -> !"stocked".equals(selection.filter) || choice.stocked()).toList();
            list.getItems().setAll(rows);
            list.getSelectionModel().select(rows.stream().filter(row -> row.facilityType().equals(selection.application)).findFirst().orElse(null));
            if (list.getSelectionModel().getSelectedItem() == null && !rows.isEmpty()) list.getSelectionModel().selectFirst();
            if (rows.isEmpty()) detail.getChildren().setAll(label(LocalizationCatalog.text("ui.industry.build.no_matches")));
            summary.setText(LocalizationCatalog.format("ui.industry.build.summary", rows.size()));
        };
        list.getSelectionModel().selectedItemProperty().addListener((o, old, choice) -> {
            if (choice != null) renderDetail(detail, state, owner, current, submit, selection, choice);
        });
        search.textProperty().addListener((o, old, value) -> filterRows.run());
        filter.valueProperty().addListener((o, old, value) -> filterRows.run());
        type.valueProperty().addListener((o, old, value) -> filterRows.run());
        Runnable load = () -> {
            selection.site = site.getValue(); var request = new Object(); root.setUserData(request);
            list.getItems().clear(); detail.getChildren().setAll(label(LocalizationCatalog.text("ui.industry.build.checking")));
            String requestedSite = selection.site;
            FrontendWorkPool.supplyAsync(() -> choices(state, owner, requestedSite)).whenComplete((rows, failure) -> Platform.runLater(() -> {
                if (current.get() != state || root.getUserData() != request) return;
                if (failure != null) { summary.setText(LocalizationCatalog.text("ui.industry.build.unavailable")); return; }
                choices.clear(); choices.addAll(rows); filterRows.run();
            }));
        };
        site.valueProperty().addListener((o, old, value) -> load.run()); load.run(); return root;
    }
    static boolean matches(Choice choice, String query) {
        var app = choice.application();
        return (TechnologyDisplayNames.application(app.id(), app.name()) + " " + app.id() + " " + (app.productionRecipe() == null ? "" : app.productionRecipe().outputsKg().keySet().stream().map(MaterialDisplayNames::name).toList()))
                .toLowerCase(Locale.ROOT).contains(query);
    }
    static boolean controlledSite(GameState state, String owner, String site) {
        String system = ConstructionMaterials.systemForBody(state, site);
        if (system == null) system = state.orbitalStations().stream().filter(s -> s.id().equals(site)).map(s -> s.systemId()).findFirst().orElse(null);
        return com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.canConstruct(state, owner, system);
    }
    static List<Choice> choices(GameState state, String owner, String site) {
        try {
            var result = new ArrayList<Choice>();
            for (var technology : DataModelLoader.loadTechnologies()) for (var app : technology.applications()) {
                var productionWork = com.spaceconquest.engine.industry.ProductionWork.definition(app.id());
                if (productionWork != null && productionWork.populationInitiated()) continue;
                var definition = app.development();
                if (definition == null || definition.generations().stream().noneMatch(DevelopmentDefinition.Generation::facility)) {
                    result.addAll(TransportFacilityCard.choices(state, owner, site, app)); continue;
                }
                int known = state.developmentKnowledge().level(state, owner, app.id());
                int level = definition.generation(known) != null ? known : definition.generations().getFirst().level();
                var generation = definition.generation(level);
                boolean researched = (level == 0 || known >= level)
                        && state.developmentKnowledge().meets(state, owner, generation.constructionRequirements());
                var quote = DevelopedFactory.quote(state, owner, site, app.id(), level, 1, null);
                var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(site)).findFirst().orElse(null);
                boolean stocked = researched && quote.valid() && hub != null && quote.materialsKg().entrySet().stream()
                        .allMatch(entry -> hub.activeOrders().containsKey(entry.getKey())
                                && hub.activeOrders().get(entry.getKey()).supplyKg() + 1e-6 >= entry.getValue());
                String status = !researched ? LocalizationCatalog.text("ui.industry.build.choice.research_required")
                        : !quote.valid() ? FactoryQuoteBlockerDisplay.text(quote) : stocked ? LocalizationCatalog.text("ui.industry.build.choice.stock_ready")
                        : LocalizationCatalog.text("ui.industry.build.choice.materials_needed");
                result.add(new Choice(app, status, researched, stocked));
            }
            Collator names = Collator.getInstance(Locale.getDefault());
            result.sort(Comparator.comparing((Choice choice) -> FacilityListGroups.type(choice.application()))
                    .thenComparing(choice -> TechnologyDisplayNames.application(choice.application().id()), names)
                    .thenComparing(choice -> choice.application().id())
                    .thenComparing(Choice::facilityType)); return List.copyOf(result);
        } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
    }
    private static void renderDetail(VBox detail, GameState state, String owner, Supplier<GameState> current,
                                     Consumer<GameCommand> submit, Selection selection, Choice choice) {
        boolean changed = !selection.application.equals(choice.facilityType());
        selection.application = choice.facilityType();
        if (changed) { selection.generation = null; selection.size = null; selection.target = DevelopedFactoryCard.NEW_FACILITY; }
        detail.getChildren().clear();
        if (choice.application().development() == null) { TransportFacilityCard.render(detail, state, owner, selection.site, current, submit, choice); return; }
        DevelopedFactoryCard.render(detail, state, owner, current, submit, List.of(choice.application()));
        @SuppressWarnings("unchecked") var site = (ComboBox<String>) detail.lookup("#factory-generation-site");
        @SuppressWarnings("unchecked") var generation = (ComboBox<Integer>) detail.lookup("#factory-generation-level");
        @SuppressWarnings("unchecked") var size = (ComboBox<Integer>) detail.lookup("#factory-generation-size");
        @SuppressWarnings("unchecked") var target = (ComboBox<String>) detail.lookup("#factory-generation-target");
        site.setValue(selection.site);
        target.getItems().removeIf(id -> !DevelopedFactoryCard.NEW_FACILITY.equals(id) && state.industrialFacilities().stream()
                .noneMatch(f -> f.id().equals(id) && f.planetId().equals(selection.site)));
        if (target.getItems().contains(selection.target)) target.setValue(selection.target);
        int known = state.developmentKnowledge().level(state, owner, choice.application().id());
        if (selection.generation == null && generation.getItems().contains(known)) generation.setValue(known);
        if (selection.generation != null && generation.getItems().contains(selection.generation)) generation.setValue(selection.generation);
        if (selection.size != null && size.getItems().contains(selection.size)) size.setValue(selection.size);
        generation.valueProperty().addListener((o, old, value) -> selection.generation = value);
        size.valueProperty().addListener((o, old, value) -> selection.size = value);
        target.valueProperty().addListener((o, old, value) -> selection.target = value);
        site.setDisable(true);
    }
    static Label label(String text) { var label = new Label(text); label.setWrapText(true); label.setTextFill(javafx.scene.paint.Color.LIGHTCYAN); return label; }
}
