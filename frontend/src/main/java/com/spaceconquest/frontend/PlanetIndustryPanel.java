package com.spaceconquest.frontend;

import com.spaceconquest.control.command.GameCommand;
import com.spaceconquest.control.command.SetFacilityMarketHubCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;
import java.util.function.*;

/** Planet-local navigation. Only UI selections persist here; game changes remain queued commands. */
public final class PlanetIndustryPanel {
    public static final class Selection {
        private int tab;
        private String factory = "", search = "", type = "all", status = "all";
        private String returnFactory = "";
        private final PlanetCommodityTable.Selection commodity = new PlanetCommodityTable.Selection();
        private final FactoryBuildBrowser.Selection build = new FactoryBuildBrowser.Selection();
        private final LocalSupplyChainView.Selection chain = new LocalSupplyChainView.Selection();
    }
    private PlanetIndustryPanel() {}
    public static VBox create(GameState state, String owner, String body, Supplier<GameState> current,
                               Consumer<GameCommand> submit, Function<IndustrialFacility, VBox> details, Selection selection) {
        var root = new VBox(10); root.setId("planet-industry"); root.setMinSize(0, 0); AccessibleUi.apply(root);
        var local = state == null ? List.<IndustrialFacility>of() : state.industrialFacilities().stream()
                .filter(f -> f.planetId().equals(body)).sorted(Comparator.comparing((IndustrialFacility f) -> FacilityListGroups.type(f.applicationId()))
                        .thenComparing(IndustrialFacility::applicationId).thenComparing(IndustrialFacility::id)).toList();
        root.getChildren().add(FactoryBuildBrowser.label(LocalizationCatalog.format("ui.planet.industry.title",
                local.size(), CorporateDisplayNames.headquarters(state, body))));
        var tabs = new TabPane(); tabs.setId("planet-industry-tabs"); tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        var existing = new Tab(LocalizationCatalog.text("ui.planet.industry.tabs.existing"));
        var build = new Tab(LocalizationCatalog.text("ui.planet.industry.tabs.build"));
        var commodities = new Tab(LocalizationCatalog.text("ui.planet.industry.tabs.commodities"));
        var chain = new Tab(LocalizationCatalog.text("ui.planet.industry.tabs.supply_chain")); chain.setId("planet-supply-chain-tab");
        var transport = new Tab(LocalizationCatalog.text("ui.planet.industry.tabs.transport")); transport.setId("planet-transport-tab");
        tabs.getTabs().addAll(existing, build, commodities, chain, transport); VBox.setVgrow(tabs, Priority.ALWAYS);
        Consumer<String> openFacility = id -> {
            var target = local.stream().filter(f -> f.id().equals(id)).findFirst();
            if (target.isEmpty()) return;
            selection.factory = id;
            if (!matches(target.get(), selection, FacilityOperatingStatus.summarize(state, target.get()))) {
                selection.search = ""; selection.type = "all"; selection.status = "all";
            }
            existing.setContent(null); tabs.getSelectionModel().select(existing);
        };
        Runnable show = () -> {
            selection.tab = tabs.getSelectionModel().getSelectedIndex(); var tab = tabs.getTabs().get(selection.tab);
            if (tab.getContent() != null) return;
            if (tab == existing) tab.setContent(existing(state, owner, local, details, selection, submit, facility -> {
                var installed = DevelopedFactory.installation(facility);
                selection.build.application = facility.applicationId(); selection.build.site = body;
                selection.build.target = facility.id(); selection.build.filter = "all"; selection.build.search = "";
                selection.build.type = "all";
                selection.build.generation = installed.sophistication(); selection.build.size = installed.size() + 1;
                build.setContent(null); tabs.getSelectionModel().select(build);
            }, facility -> {
                selection.chain.factory = facility.id(); chain.setContent(null); tabs.getSelectionModel().select(chain);
            }, material -> {
                selection.returnFactory = selection.factory; selection.commodity.material = material;
                selection.commodity.search = material.replace('_', ' ');
                commodities.setContent(null); tabs.getSelectionModel().select(commodities);
            }));
            else if (tab == build) tab.setContent(FactoryBuildBrowser.create(state, owner, current, submit, selection.build, body));
            else if (tab == chain) tab.setContent(LocalSupplyChainView.create(state, body, selection.factory, selection.chain, openFacility, (facility, material) -> {
                selection.returnFactory = facility; selection.commodity.material = material;
                selection.commodity.search = material.replace('_', ' '); commodities.setContent(null); tabs.getSelectionModel().select(commodities);
            }));
            else if (tab == transport) tab.setContent(SurfaceTransportPanel.create(state, owner, body, current, submit));
            else tab.setContent(PlanetCommodityTable.create(state, body, selection.commodity,
                    selection.returnFactory.isEmpty() ? null : () -> openFacility.accept(selection.returnFactory), openFacility));
        };
        tabs.getSelectionModel().select(selection.tab);
        tabs.getSelectionModel().selectedIndexProperty().addListener((o, old, value) -> show.run());
        show.run(); root.getChildren().add(tabs); return root;
    }
    private static VBox existing(GameState state, String owner, List<IndustrialFacility> local,
                                  Function<IndustrialFacility, VBox> renderer, Selection selection, Consumer<GameCommand> submit,
                                  Consumer<IndustrialFacility> expand,
                                  Consumer<IndustrialFacility> showChain,
                                  Consumer<String> showCommodity) {
        var box = new VBox(8); var search = new TextField(selection.search); search.setId("planet-factory-search");
        search.setPromptText(LocalizationCatalog.text("ui.planet.industry.search_prompt"));
        var count = FactoryBuildBrowser.label(""); count.setId("planet-factory-count");
        var type = FacilityListGroups.filter("planet-factory-type", selection.type);
        var status = new ComboBox<String>(); status.setId("planet-factory-status");
        status.setAccessibleText(LocalizationCatalog.text("ui.planet.industry.status_filter"));
        status.setTooltip(new Tooltip(LocalizationCatalog.text("ui.planet.industry.status_tooltip")));
        status.getItems().setAll("all", "attention", "awaiting");
        status.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return id == null ? "" : LocalizationCatalog.text("ui.planet.industry.status." + id); }
            @Override public String fromString(String value) { return status.getItems().stream()
                    .filter(id -> toString(id).equals(value)).findFirst().orElse(null); }
        });
        status.setValue(status.getItems().contains(selection.status) ? selection.status : "all");
        var list = new ListView<IndustrialFacility>(); list.setId("planet-factory-list");
        list.setStyle("-fx-control-inner-background: #15233b;");
        var statuses = new HashMap<String, FacilityOperatingStatus.Summary>();
        local.forEach(f -> statuses.put(f.id(), FacilityOperatingStatus.summarize(state, f)));
        FacilityListGroups.configure(list, f -> FacilityListGroups.type(f.applicationId()), facility -> {
                var installed = DevelopedFactory.installation(facility);
                return TechnologyDisplayNames.application(facility.applicationId()) + "\n"
                        + statuses.get(facility.id()).status()
                        + (installed == null ? "" : " | G" + installed.sophistication() + " · size " + installed.size());
        }, facility -> statuses.get(facility.id()).needsAttention());
        var detail = new VBox(8); detail.setId("planet-factory-details"); detail.setMinWidth(0);
        var scroll = new ScrollPane(detail); scroll.setMinWidth(0); scroll.setFitToWidth(true); scroll.setStyle("-fx-background: #101b30; -fx-background-color: transparent;");
        var split = IndustryLayout.columns(list, scroll, 30);
        list.getSelectionModel().selectedItemProperty().addListener((o, old, facility) -> {
            if (facility == null) return;
            selection.factory = facility.id(); detail.getChildren().setAll(statuses.get(facility.id()).card(showCommodity), renderer.apply(facility));
            if (canAssignMarket(state, owner, facility))
                detail.getChildren().add(marketAssignment(state, owner, facility, submit));
            var supply = new Hyperlink(LocalizationCatalog.text("ui.planet.industry.view_supply_chain"));
            supply.setId("planet-factory-supply-chain");
            supply.setOnAction(event -> showChain.accept(facility)); detail.getChildren().addFirst(supply);
            var installed = DevelopedFactory.installation(facility);
            if (installed != null && facility.ownerEntityId().equals(owner)) {
                var button = new Button(LocalizationCatalog.text("ui.industry.selected_facility.expand_factory"));
                button.setId("planet-factory-expand");
                button.setDisable(installed.size() >= 10 || facility.isUndergoingExpansion() || facility.tier() == 0
                        || state.expansionProjects().stream().anyMatch(p -> p.facilityId().equals(facility.id())));
                button.setOnAction(event -> expand.accept(facility)); detail.getChildren().addFirst(button);
            }
        });
        Runnable filter = () -> {
            selection.search = search.getText(); selection.type = type.getValue(); selection.status = status.getValue();
            var rows = local.stream().filter(f -> matches(f, selection, statuses.get(f.id()))).toList();
            list.getItems().setAll(rows); count.setText(LocalizationCatalog.format(
                    "ui.planet.industry.count", rows.size(), local.size()));
            list.getSelectionModel().select(rows.stream().filter(f -> f.id().equals(selection.factory)).findFirst().orElse(null));
            if (list.getSelectionModel().getSelectedItem() == null && !rows.isEmpty()) list.getSelectionModel().selectFirst();
            if (rows.isEmpty()) detail.getChildren().setAll(FactoryBuildBrowser.label(
                    LocalizationCatalog.text("ui.planet.industry.no_matches")));
        };
        search.textProperty().addListener((o, old, value) -> filter.run()); type.valueProperty().addListener((o, old, value) -> filter.run());
        status.valueProperty().addListener((o, old, value) -> filter.run());
        filter.run(); box.getChildren().addAll(new FlowPane(8, 8, type, status, count), search, split); return box;
    }

    private static VBox marketAssignment(GameState state, String empireId, IndustrialFacility facility,
                                         Consumer<GameCommand> submit) {
        var card = new VBox(5);
        card.setId("facility-market-assignment");
        card.getChildren().add(FactoryBuildBrowser.label(LocalizationCatalog.text("ui.industry.market.assignment")));
        var selector = new ComboBox<String>();
        selector.setId("facility-market-selector");
        selector.setMaxWidth(Double.MAX_VALUE);
        var hubs = LocalIndustryMarket.eligible(state, facility);
        selector.getItems().add("");
        hubs.forEach(hub -> selector.getItems().add(hub.id()));
        selector.setAccessibleText(LocalizationCatalog.text("ui.industry.market.assignment"));
        selector.setTooltip(new Tooltip(LocalizationCatalog.text("ui.industry.market.assignment")));
        selector.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) {
                if (id == null || id.isBlank()) return LocalizationCatalog.text("ui.industry.market.none");
                return hubs.stream().filter(hub -> hub.id().equals(id)).findFirst()
                        .map(hub -> LocalIndustryMarket.displayName(state, facility, hub)).orElse("");
            }
            @Override public String fromString(String value) {
                return selector.getItems().stream().filter(id -> toString(id).equals(value)).findFirst().orElse(null);
            }
        });
        String current = state.facilityMarketHubIds().getOrDefault(facility.id(), "");
        selector.setValue(selector.getItems().contains(current) ? current : "");
        selector.setDisable(hubs.isEmpty());
        selector.valueProperty().addListener((observable, oldId, hubId) -> {
            if (hubId != null && !Objects.equals(oldId, hubId))
                submit.accept(new SetFacilityMarketHubCommand(empireId, facility.id(), hubId));
        });
        card.getChildren().add(selector);
        return card;
    }

    private static boolean canAssignMarket(GameState state, String empireId, IndustrialFacility facility) {
        if (state == null || empireId == null || empireId.isBlank() || facility == null) return false;
        var owner = com.spaceconquest.engine.economy.EconomicOwnership.empireFor(state, facility.ownerEntityId());
        if (owner == null || !empireId.equals(owner.id())) return false;
        String systemId = com.spaceconquest.engine.industry.ConstructionMaterials.systemForBody(state, facility.planetId());
        return systemId != null && owner.controlledSystemIds().contains(systemId);
    }
    private static boolean matches(IndustrialFacility facility, Selection selection, FacilityOperatingStatus.Summary summary) {
        return FacilityListGroups.includes(selection.type, FacilityListGroups.type(facility.applicationId()))
                && (!"attention".equals(selection.status) || summary.needsAttention())
                && (!"awaiting".equals(selection.status) || summary.awaitingReport())
                && (TechnologyDisplayNames.application(facility.applicationId()) + " " + facility.applicationId() + " " + facility.id())
                .toLowerCase(Locale.ROOT).contains(selection.search.strip().toLowerCase(Locale.ROOT));
    }
}
