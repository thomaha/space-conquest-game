package com.spaceconquest.frontend;

import com.spaceconquest.control.command.GameCommand;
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
        private String factory = "", search = "", type = "All types", status = "All statuses";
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
        root.getChildren().add(FactoryBuildBrowser.label("Industries and facilities (" + local.size() + ") | " + body));
        var tabs = new TabPane(); tabs.setId("planet-industry-tabs"); tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        var existing = new Tab("Existing facilities"); var build = new Tab("Build facilities"); var commodities = new Tab("Local commodities");
        var chain = new Tab("Supply chain"); chain.setId("planet-supply-chain-tab");
        tabs.getTabs().addAll(existing, build, commodities, chain); VBox.setVgrow(tabs, Priority.ALWAYS);
        Consumer<String> openFacility = id -> {
            var target = local.stream().filter(f -> f.id().equals(id)).findFirst();
            if (target.isEmpty()) return;
            selection.factory = id;
            if (!matches(target.get(), selection, FacilityOperatingStatus.summarize(state, target.get()))) {
                selection.search = ""; selection.type = "All types"; selection.status = "All statuses";
            }
            existing.setContent(null); tabs.getSelectionModel().select(existing);
        };
        Runnable show = () -> {
            selection.tab = tabs.getSelectionModel().getSelectedIndex(); var tab = tabs.getTabs().get(selection.tab);
            if (tab.getContent() != null) return;
            if (tab == existing) tab.setContent(existing(state, owner, local, details, selection, facility -> {
                var installed = DevelopedFactory.installation(facility);
                selection.build.application = facility.applicationId(); selection.build.site = body;
                selection.build.target = facility.id(); selection.build.filter = "All facilities"; selection.build.search = "";
                selection.build.type = "All types";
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
            else tab.setContent(PlanetCommodityTable.create(state, body, selection.commodity,
                    selection.returnFactory.isEmpty() ? null : () -> openFacility.accept(selection.returnFactory), openFacility));
        };
        tabs.getSelectionModel().select(selection.tab);
        tabs.getSelectionModel().selectedIndexProperty().addListener((o, old, value) -> show.run());
        show.run(); root.getChildren().add(tabs); return root;
    }
    private static VBox existing(GameState state, String owner, List<IndustrialFacility> local,
                                  Function<IndustrialFacility, VBox> renderer, Selection selection, Consumer<IndustrialFacility> expand,
                                  Consumer<IndustrialFacility> showChain,
                                  Consumer<String> showCommodity) {
        var box = new VBox(8); var search = new TextField(selection.search); search.setId("planet-factory-search"); search.setPromptText("Find a facility on this body");
        var count = FactoryBuildBrowser.label(""); count.setId("planet-factory-count");
        var type = FacilityListGroups.filter("planet-factory-type", selection.type);
        var status = new ComboBox<String>(); status.setId("planet-factory-status");
        status.setAccessibleText("Operating status filter");
        status.setTooltip(new Tooltip("Needs attention shows recorded shortages, paused operations and limited production. Group counts follow the current filters."));
        status.getItems().setAll("All statuses", "Needs attention", "Awaiting reports"); status.setValue(selection.status);
        var list = new ListView<IndustrialFacility>(); list.setId("planet-factory-list");
        list.setStyle("-fx-control-inner-background: #15233b;");
        var statuses = new HashMap<String, FacilityOperatingStatus.Summary>();
        local.forEach(f -> statuses.put(f.id(), FacilityOperatingStatus.summarize(state, f)));
        FacilityListGroups.configure(list, f -> FacilityListGroups.type(f.applicationId()), facility -> {
                var installed = DevelopedFactory.installation(facility);
                return IndustryRecipeCatalog.applicationName(facility.applicationId()) + "\n"
                        + statuses.get(facility.id()).status()
                        + (installed == null ? "" : " | G" + installed.sophistication() + " · size " + installed.size());
        }, facility -> statuses.get(facility.id()).needsAttention());
        var detail = new VBox(8); detail.setId("planet-factory-details"); detail.setMinWidth(0);
        var scroll = new ScrollPane(detail); scroll.setMinWidth(0); scroll.setFitToWidth(true); scroll.setStyle("-fx-background: #101b30; -fx-background-color: transparent;");
        var split = IndustryLayout.columns(list, scroll, 30);
        list.getSelectionModel().selectedItemProperty().addListener((o, old, facility) -> {
            if (facility == null) return;
            selection.factory = facility.id(); detail.getChildren().setAll(statuses.get(facility.id()).card(showCommodity), renderer.apply(facility));
            var supply = new Hyperlink("View supply chain"); supply.setId("planet-factory-supply-chain");
            supply.setOnAction(event -> showChain.accept(facility)); detail.getChildren().addFirst(supply);
            var installed = DevelopedFactory.installation(facility);
            if (installed != null && facility.ownerEntityId().equals(owner)) {
                var button = new Button("Expand factory"); button.setId("planet-factory-expand");
                button.setDisable(installed.size() >= 10 || facility.isUndergoingExpansion() || facility.tier() == 0
                        || state.expansionProjects().stream().anyMatch(p -> p.facilityId().equals(facility.id())));
                button.setOnAction(event -> expand.accept(facility)); detail.getChildren().addFirst(button);
            }
        });
        Runnable filter = () -> {
            selection.search = search.getText(); selection.type = type.getValue(); selection.status = status.getValue();
            var rows = local.stream().filter(f -> matches(f, selection, statuses.get(f.id()))).toList();
            list.getItems().setAll(rows); count.setText(rows.size() + " listed / " + local.size() + " facilities on this body");
            list.getSelectionModel().select(rows.stream().filter(f -> f.id().equals(selection.factory)).findFirst().orElse(null));
            if (list.getSelectionModel().getSelectedItem() == null && !rows.isEmpty()) list.getSelectionModel().selectFirst();
            if (rows.isEmpty()) detail.getChildren().setAll(FactoryBuildBrowser.label("No facilities match these filters on this body."));
        };
        search.textProperty().addListener((o, old, value) -> filter.run()); type.valueProperty().addListener((o, old, value) -> filter.run());
        status.valueProperty().addListener((o, old, value) -> filter.run());
        filter.run(); box.getChildren().addAll(new FlowPane(8, 8, type, status, count), search, split); return box;
    }
    private static boolean matches(IndustrialFacility facility, Selection selection, FacilityOperatingStatus.Summary summary) {
        return FacilityListGroups.includes(selection.type, FacilityListGroups.type(facility.applicationId()))
                && (!"Needs attention".equals(selection.status) || summary.needsAttention())
                && (!"Awaiting reports".equals(selection.status) || summary.awaitingReport())
                && (IndustryRecipeCatalog.applicationName(facility.applicationId()) + " " + facility.applicationId() + " " + facility.id())
                .toLowerCase(Locale.ROOT).contains(selection.search.strip().toLowerCase(Locale.ROOT));
    }
}
