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
    private record FactoryGroup(String ownerId, String bodyId, String applicationId,
                                List<IndustrialFacility> lines) {
        String key() { return ownerId + "\u0000" + bodyId + "\u0000" + applicationId; }
    }
    public static final class Selection {
        private int tab;
        private String factory = "", search = "", type = "all", status = "all";
        private String returnFactory = "", forceVisibleFactory = "", buildOwnerId = "", buildSite = "";
        private final PlanetCommodityTable.Selection commodity = new PlanetCommodityTable.Selection();
        private final FactoryBuildBrowser.Selection build = new FactoryBuildBrowser.Selection();
        private final LocalSupplyChainView.Selection chain = new LocalSupplyChainView.Selection();
    }
    private PlanetIndustryPanel() {}
    public static VBox create(GameState state, String owner, String body, Supplier<GameState> current,
                               Consumer<GameCommand> submit, Function<IndustrialFacility, VBox> details, Selection selection) {
        var root = new VBox(10); root.setId("planet-industry"); root.setMinSize(0, 0); AccessibleUi.apply(root);
        var local = state == null ? List.<IndustrialFacility>of() : state.industrialFacilities().stream()
                .filter(f -> f.planetId().equals(body))
                .filter(f -> !isPopulationInitiated(f))
                .sorted(Comparator.comparing((IndustrialFacility f) -> FacilityListGroups.type(f.applicationId()))
                        .thenComparing(IndustrialFacility::applicationId).thenComparing(IndustrialFacility::id)).toList();
        var groups = groups(local);
        root.getChildren().add(FactoryBuildBrowser.label(LocalizationCatalog.format("ui.planet.industry.title",
                local.size(), CorporateDisplayNames.headquarters(state, body))));
        var tabs = new TabPane(); tabs.setId("planet-industry-tabs"); tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        var existing = new Tab(LocalizationCatalog.text("ui.planet.industry.tabs.existing"));
        var build = new Tab(LocalizationCatalog.text("ui.planet.industry.tabs.build"));
        var commodities = new Tab(LocalizationCatalog.text("ui.planet.industry.tabs.commodities"));
        var chain = new Tab(LocalizationCatalog.text("ui.planet.industry.tabs.supply_chain")); chain.setId("planet-supply-chain-tab");
        var transport = new Tab(LocalizationCatalog.text("ui.planet.industry.tabs.transport")); transport.setId("planet-transport-tab");
        var artisans = new Tab(LocalizationCatalog.text("ui.planet.industry.tabs.artisans"));
        tabs.getTabs().addAll(existing, build, commodities, chain, transport, artisans); VBox.setVgrow(tabs, Priority.ALWAYS);
        Consumer<String> openFacility = id -> {
            var target = local.stream().filter(f -> f.id().equals(id)).findFirst();
            if (target.isEmpty()) return;
            selection.factory = id;
            selection.forceVisibleFactory = matches(state, target.get(), selection,
                    FacilityOperatingStatus.summarize(state, target.get())) ? "" : id;
            existing.setContent(null); tabs.getSelectionModel().select(existing);
        };
        Runnable show = () -> {
            selection.tab = tabs.getSelectionModel().getSelectedIndex(); var tab = tabs.getTabs().get(selection.tab);
            if (tab.getContent() != null) return;
            if (tab == existing) tab.setContent(existing(state, owner, local, groups, details, selection, submit, facility -> {
                selection.buildOwnerId = facility.ownerEntityId(); selection.buildSite = body;
                var installed = DevelopedFactory.installation(facility);
                selection.build.application = facility.applicationId(); selection.build.site = body;
                selection.build.target = facility.id(); selection.build.filter = "all"; selection.build.search = "";
                selection.build.type = "all";
                selection.build.generation = installed.sophistication(); selection.build.size = installed.size() + 1;
                build.setContent(null); tabs.getSelectionModel().select(build);
            }, facility -> {
                selection.chain.factory = facility.id(); chain.setContent(null); tabs.getSelectionModel().select(chain);
            }, facility -> {
                selection.buildOwnerId = facility.ownerEntityId(); selection.buildSite = body;
                selection.build.application = facility.applicationId(); selection.build.site = body;
                selection.build.target = DevelopedFactoryCard.NEW_FACILITY;
                selection.build.filter = "researched"; selection.build.search = ""; selection.build.type = "all";
                selection.build.generation = null; selection.build.size = null;
                build.setContent(null); tabs.getSelectionModel().select(build);
            }, material -> {
                selection.returnFactory = selection.factory; selection.commodity.material = material;
                selection.commodity.search = material.replace('_', ' ');
                commodities.setContent(null); tabs.getSelectionModel().select(commodities);
            }));
            else if (tab == build) tab.setContent(FactoryBuildBrowser.create(state,
                    selection.buildOwnerId.isBlank() ? owner : selection.buildOwnerId, current, submit, selection.build,
                    selection.buildSite.isBlank() ? body : selection.buildSite));
            else if (tab == chain) tab.setContent(LocalSupplyChainView.create(state, body, selection.factory, selection.chain, openFacility, (facility, material) -> {
                selection.returnFactory = facility; selection.commodity.material = material;
                selection.commodity.search = material.replace('_', ' '); commodities.setContent(null); tabs.getSelectionModel().select(commodities);
            }));
            else if (tab == transport) tab.setContent(SurfaceTransportPanel.create(state, owner, body, current, submit));
            else if (tab == artisans) tab.setContent(ArtisanActivityPanel.forBody(state, body));
            else tab.setContent(PlanetCommodityTable.create(state, body, selection.commodity,
                    selection.returnFactory.isEmpty() ? null : () -> openFacility.accept(selection.returnFactory), openFacility));
        };
        tabs.getSelectionModel().select(selection.tab);
        tabs.getSelectionModel().selectedIndexProperty().addListener((o, old, value) -> {
            if (old.intValue() == 1 && value.intValue() != 1) { selection.buildOwnerId = ""; selection.buildSite = ""; }
            show.run();
        });
        show.run(); root.getChildren().add(tabs); return root;
    }

    private static boolean isPopulationInitiated(IndustrialFacility facility) {
        var work = ProductionWork.definition(facility.applicationId());
        return work != null && work.populationInitiated();
    }
    private static VBox existing(GameState state, String owner, List<IndustrialFacility> local, List<FactoryGroup> groups,
                                  Function<IndustrialFacility, VBox> renderer, Selection selection, Consumer<GameCommand> submit,
                                  Consumer<IndustrialFacility> expand,
                                  Consumer<IndustrialFacility> showChain,
                                  Consumer<IndustrialFacility> addLine,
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
        var groupByLine = new HashMap<String, FactoryGroup>(); groups.forEach(group -> group.lines().forEach(line -> groupByLine.put(line.id(), group)));
        FacilityListGroups.configure(list, f -> FacilityListGroups.type(f.applicationId()), facility -> {
                var group = groupByLine.get(facility.id());
                var lines = group == null ? List.of(facility) : group.lines();
                return TechnologyDisplayNames.application(facility.applicationId()) + "\n"
                        + LocalizationCatalog.format("ui.industry.production_lines.count", lines.size())
                        + " | " + groupStatus(lines, statuses) + groupLineSummary(lines);
        }, facility -> groupByLine.getOrDefault(facility.id(), new FactoryGroup(facility.ownerEntityId(),
                facility.planetId(), facility.applicationId(), List.of(facility))).lines().stream()
                .anyMatch(line -> statuses.get(line.id()).needsAttention()));
        var detail = new VBox(8); detail.setId("planet-factory-details"); detail.setMinWidth(0);
        var scroll = new ScrollPane(detail); scroll.setMinWidth(0); scroll.setFitToWidth(true); scroll.setStyle("-fx-background: #101b30; -fx-background-color: transparent;");
        var split = IndustryLayout.columns(list, scroll, 30);
        list.getSelectionModel().selectedItemProperty().addListener((o, old, facility) -> {
            if (facility == null) return;
            var group = groupByLine.get(facility.id());
            var allLines = group == null ? List.of(facility) : group.lines();
            var matchingLines = allLines.stream()
                    .filter(line -> matches(state, line, selection, statuses.get(line.id()))).toList();
            if (allLines.stream().anyMatch(line -> line.id().equals(selection.forceVisibleFactory))
                    && matchingLines.stream().noneMatch(line -> line.id().equals(selection.forceVisibleFactory)))
                matchingLines = java.util.stream.Stream.concat(matchingLines.stream(),
                        allLines.stream().filter(line -> line.id().equals(selection.forceVisibleFactory))).toList();
            showFactoryLines(detail, facility, matchingLines, allLines, state, owner, renderer, selection, submit,
                    addLine,
                    statuses, expand, showChain, showCommodity);
        });
        Runnable filter = () -> {
            selection.search = search.getText(); selection.type = type.getValue(); selection.status = status.getValue();
            var rows = groups.stream().map(group -> {
                var matching = group.lines().stream()
                        .filter(line -> line.id().equals(selection.forceVisibleFactory)
                                || matches(state, line, selection, statuses.get(line.id()))).toList();
                if (matching.isEmpty()) return null;
                return matching.stream().filter(line -> line.id().equals(selection.factory)).findFirst().orElse(matching.getFirst());
            }).filter(Objects::nonNull).toList();
            list.getItems().setAll(rows); count.setText(LocalizationCatalog.format(
                    "ui.planet.industry.count", rows.size(), local.size()));
            list.getSelectionModel().select(rows.stream().filter(line -> {
                var group = groupByLine.get(line.id());
                return group != null && group.lines().stream().anyMatch(member -> member.id().equals(selection.factory));
            }).findFirst().orElse(null));
            if (list.getSelectionModel().getSelectedItem() == null && !rows.isEmpty()) list.getSelectionModel().selectFirst();
            if (rows.isEmpty()) detail.getChildren().setAll(FactoryBuildBrowser.label(
                    LocalizationCatalog.text("ui.planet.industry.no_matches")));
        };
        search.textProperty().addListener((o, old, value) -> { selection.forceVisibleFactory = ""; filter.run(); });
        type.valueProperty().addListener((o, old, value) -> { selection.forceVisibleFactory = ""; filter.run(); });
        status.valueProperty().addListener((o, old, value) -> { selection.forceVisibleFactory = ""; filter.run(); });
        filter.run(); box.getChildren().addAll(new FlowPane(8, 8, type, status, count), search, split); return box;
    }

    private static List<FactoryGroup> groups(List<IndustrialFacility> local) {
        return local.stream().collect(java.util.stream.Collectors.groupingBy(facility -> List.of(
                        facility.ownerEntityId(), facility.planetId(), facility.applicationId()),
                java.util.LinkedHashMap::new, java.util.stream.Collectors.toList()))
                .entrySet().stream().map(entry -> new FactoryGroup(entry.getKey().get(0), entry.getKey().get(1),
                        entry.getKey().get(2), entry.getValue().stream().sorted(Comparator
                        .comparingInt(PlanetIndustryPanel::lineGeneration).thenComparingInt(PlanetIndustryPanel::lineSize)
                        .thenComparing(IndustrialFacility::id)).toList())).toList();
    }

    private static String groupLineSummary(List<IndustrialFacility> lines) {
        double total = lines.stream().mapToDouble(PlanetIndustryPanel::ratedWorkPerDay).sum();
        String shown = lines.stream().limit(2).map(line -> {
            double share = total <= 0 ? 0 : ratedWorkPerDay(line) * 100 / total;
            return LocalizationCatalog.format("ui.industry.production_lines.mix_item", lineGeneration(line), lineSize(line),
                    lineCapacityScale(line),
                    String.format(Locale.getDefault(), "%.0f", share));
        }).collect(java.util.stream.Collectors.joining(" | "));
        if (lines.size() > 2) shown += " | +" + (lines.size() - 2);
        return "\n" + shown;
    }

    private static String groupStatus(List<IndustrialFacility> lines,
            Map<String, FacilityOperatingStatus.Summary> statuses) {
        if (lines.size() == 1) return statuses.get(lines.getFirst().id()).status();
        long attention = lines.stream().filter(line -> statuses.get(line.id()).needsAttention()).count();
        if (attention == 0) return LocalizationCatalog.format("ui.industry.production_lines.group_status.clear", lines.size());
        return LocalizationCatalog.format("ui.industry.production_lines.group_status", attention, lines.size());
    }

    private static double ratedWorkPerDay(IndustrialFacility line) {
        return line.productionEquipment() == null ? 0 : line.productionEquipment().ratedWorkPerDay();
    }

    private static int lineGeneration(IndustrialFacility line) {
        var installed = DevelopedFactory.installation(line);
        return installed == null ? line.tier() : installed.sophistication();
    }

    private static int lineSize(IndustrialFacility line) {
        var installed = DevelopedFactory.installation(line);
        return installed == null ? line.tier() : installed.size();
    }

    private static int lineCapacityScale(IndustrialFacility line) {
        return line.productionEquipment() == null ? 1 : line.productionEquipment().lineSize();
    }

    private static void showFactoryLines(VBox detail, IndustrialFacility selected, List<IndustrialFacility> lines,
            List<IndustrialFacility> allLines, GameState state, String owner,
            Function<IndustrialFacility, VBox> renderer, Selection selection,
            Consumer<GameCommand> submit, Consumer<IndustrialFacility> addLine,
            Map<String, FacilityOperatingStatus.Summary> statuses,
            Consumer<IndustrialFacility> expand, Consumer<IndustrialFacility> showChain,
            Consumer<String> showCommodity) {
        detail.getChildren().clear();
        if (lines.isEmpty()) return;
        detail.getChildren().add(FactoryBuildBrowser.label(FacilityOwnerDisplayNames.name(state, selected.ownerEntityId())));
        if (controllable(state, owner, selected.ownerEntityId())) {
            var addButton = new Button(LocalizationCatalog.text("ui.industry.production_lines.add"));
            addButton.setId("planet-add-production-line"); addButton.setOnAction(event -> addLine.accept(selected));
            detail.getChildren().add(addButton);
        }
        if (lines.size() > 1) {
            detail.getChildren().add(FactoryBuildBrowser.label(LocalizationCatalog.text("ui.industry.production_lines.section")));
            var selector = new ComboBox<IndustrialFacility>(); selector.setId("planet-production-line-selector");
            selector.getItems().setAll(lines);
            selector.setConverter(new javafx.util.StringConverter<>() {
                @Override public String toString(IndustrialFacility line) {
                    if (line == null) return "";
                    int number = allLines.indexOf(line) + 1;
                    return LocalizationCatalog.format("ui.industry.production_lines.selector_item", number,
                            lineGeneration(line), lineSize(line), lineCapacityScale(line));
                }
                @Override public IndustrialFacility fromString(String value) { return selector.getItems().stream()
                        .filter(line -> toString(line).equals(value)).findFirst().orElse(null); }
            });
            var preferred = lines.stream().filter(line -> line.id().equals(selection.factory)).findFirst()
                    .orElseGet(() -> lines.stream().filter(line -> line.id().equals(selected.id())).findFirst().orElse(lines.getFirst()));
            selector.setValue(preferred); detail.getChildren().add(selector);
            selector.valueProperty().addListener((observable, oldLine, line) -> {
                if (line != null) renderFacilityLine(detail, line, state, owner, renderer, selection, submit,
                        statuses, expand, showChain, showCommodity);
            });
            renderFacilityLine(detail, preferred, state, owner, renderer, selection, submit,
                    statuses, expand, showChain, showCommodity);
        } else {
            renderFacilityLine(detail, lines.getFirst(), state, owner, renderer, selection, submit,
                    statuses, expand, showChain, showCommodity);
        }
    }

    private static void renderFacilityLine(VBox detail, IndustrialFacility facility, GameState state, String owner,
            Function<IndustrialFacility, VBox> renderer, Selection selection, Consumer<GameCommand> submit,
            Map<String, FacilityOperatingStatus.Summary> statuses, Consumer<IndustrialFacility> expand,
            Consumer<IndustrialFacility> showChain, Consumer<String> showCommodity) {
        selection.factory = facility.id();
        var card = new VBox(8); card.setId("planet-selected-production-line");
        card.getChildren().addAll(statuses.get(facility.id()).card(showCommodity), renderer.apply(facility));
        if (canAssignMarket(state, owner, facility)) card.getChildren().add(marketAssignment(state, owner, facility, submit));
        var supply = new Hyperlink(LocalizationCatalog.text("ui.planet.industry.view_supply_chain"));
        supply.setId("planet-factory-supply-chain"); supply.setOnAction(event -> showChain.accept(facility)); card.getChildren().add(supply);
        var installed = DevelopedFactory.installation(facility);
        if (installed != null && controllable(state, owner, facility.ownerEntityId())) {
            var button = new Button(LocalizationCatalog.text("ui.industry.selected_facility.expand_factory"));
            button.setId("planet-factory-expand");
            button.setDisable(installed.size() >= 10 || facility.isUndergoingExpansion() || facility.tier() == 0
                    || state.expansionProjects().stream().anyMatch(project -> project.facilityId().equals(facility.id())));
            button.setOnAction(event -> expand.accept(facility)); card.getChildren().addFirst(button);
        }
        int oldCard = -1;
        for (int index = 0; index < detail.getChildren().size(); index++)
            if ("planet-selected-production-line".equals(detail.getChildren().get(index).getId())) oldCard = index;
        if (oldCard < 0) detail.getChildren().add(card); else detail.getChildren().set(oldCard, card);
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

    private static boolean controllable(GameState state, String empireId, String ownerEntityId) {
        var owner = com.spaceconquest.engine.economy.EconomicOwnership.empireFor(state, ownerEntityId);
        return owner != null && empireId.equals(owner.id());
    }

    private static boolean matches(GameState state, IndustrialFacility facility, Selection selection,
            FacilityOperatingStatus.Summary summary) {
        return FacilityListGroups.includes(selection.type, FacilityListGroups.type(facility.applicationId()))
                && (!"attention".equals(selection.status) || summary.needsAttention())
                && (!"awaiting".equals(selection.status) || summary.awaitingReport())
                && (TechnologyDisplayNames.application(facility.applicationId()) + " " + facility.applicationId() + " "
                + FacilityOwnerDisplayNames.name(state, facility.ownerEntityId()) + " " + facility.id())
                .toLowerCase(Locale.ROOT).contains(selection.search.strip().toLowerCase(Locale.ROOT));
    }
}
