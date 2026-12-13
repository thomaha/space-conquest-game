package com.spaceconquest.frontend;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class PlanetIndustryPanelTest {
    @BeforeAll static void start() throws Exception {
        DataModelLoader.loadTechnologies(); DataModelLoader.loadMaterials();
        var ready = new CountDownLatch(1);
        try { Platform.startup(ready::countDown); } catch (IllegalStateException running) { ready.countDown(); }
        assertTrue(ready.await(5, TimeUnit.SECONDS));
    }
    private void fx(Runnable action) throws Exception {
        var done = new CompletableFuture<Void>(); Platform.runLater(() -> {
            try { action.run(); done.complete(null); } catch (Throwable failure) { done.completeExceptionally(failure); }
        }); done.get(10, TimeUnit.SECONDS);
    }
    @Test void commodityTableUsesLocalizedUiFields() throws Exception {
        fx(() -> {
            var root = PlanetCommodityTable.create(GameState.builder().build(), "earth");
            new Scene(root, 900, 600); root.applyCss(); root.layout();
            var table = (TableView<PlanetCommodityTable.Row>) root.lookup("#planet-commodity-table");
            var search = (TextField) root.lookup("#planet-commodity-search");
            assertEquals(LocalizationCatalog.text("ui.planet.commodities.search.prompt"), search.getPromptText());
            assertEquals(LocalizationCatalog.text("ui.planet.commodities.search.accessible"), search.getAccessibleText());
            assertEquals(LocalizationCatalog.text("ui.planet.commodities.column.commodity"), table.getColumns().getFirst().getText());
            assertEquals(LocalizationCatalog.text("ui.planet.commodities.column.market_stock"), table.getColumns().get(2).getText());
            assertEquals(LocalizationCatalog.text("ui.planet.commodities.column.price"), table.getColumns().getLast().getText());
            assertEquals(LocalizationCatalog.text("ui.planet.commodities.empty"), ((Label) table.getPlaceholder()).getText());
            var producers = (VBox) root.lookup("#planet-commodity-producers");
            assertEquals(LocalizationCatalog.text("ui.planet.commodities.producers.select_prompt"),
                    ((Label) producers.getChildren().getFirst()).getText());
        });
    }
    @Test void selectedBodyLimitsExistingFactoriesAndLocksConstructionWithoutRequiringLocalMarketStock() throws Exception {
        var state = world(); var selection = new PlanetIndustryPanel.Selection();
        fx(() -> {
            var root = PlanetIndustryPanel.create(state, "owner", "mars", () -> state, command -> fail("Browsing cannot issue orders"),
                    f -> new VBox(new Label(f.id())), selection);
            new Scene(root, 800, 560); root.applyCss(); root.layout();
            var tabs = (TabPane) root.lookup("#planet-industry-tabs");
            assertEquals(List.of("Existing facilities", "Build facilities", "Local commodities", "Supply chain", "Transportation", "Artisan activity"),
                    tabs.getTabs().stream().map(Tab::getText).toList());
            @SuppressWarnings("unchecked") var list = (ListView<IndustrialFacility>) root.lookup("#planet-factory-list");
            assertEquals(List.of("mars-steel"), list.getItems().stream().map(IndustrialFacility::id).toList());
            tabs.getSelectionModel().select(1); root.applyCss(); root.layout();
            @SuppressWarnings("unchecked") var site = (ComboBox<String>) root.lookup("#factory-build-site");
            assertEquals(List.of("mars"), site.getItems()); assertEquals("mars", site.getValue()); assertTrue(site.isDisabled());
            var restored = PlanetIndustryPanel.create(state.withTurn(1), "owner", "mars", () -> state.withTurn(1),
                    command -> fail(), f -> new VBox(new Label(f.id())), selection);
            assertEquals(1, ((TabPane) restored.getChildren().get(1)).getSelectionModel().getSelectedIndex());
        });
        assertTrue(FactoryBuildBrowser.choices(state, "owner", "mars").stream().noneMatch(FactoryBuildBrowser.Choice::stocked));
        assertFalse(FactoryBuildBrowser.choices(state, "owner", "mars").stream()
                .anyMatch(choice -> choice.application().id().equals("artisanal_capture_fisheries")));
    }
    @Test void populationLedFisheriesAppearOutsideFactoryLists() throws Exception {
        var state = world();
        var fishery = new IndustrialFacility("artisanal-fishery", "earth", "artisanal_capture_fisheries", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 10, "fisher", false, 0);
        state = state.withIndustrialFacilities(List.of(state.industrialFacilities().getFirst(), fishery));
        var snapshot = state;
        fx(() -> {
            var root = PlanetIndustryPanel.create(snapshot, "owner", "earth", () -> snapshot, command -> fail(),
                    facility -> new VBox(new Label(facility.id())), new PlanetIndustryPanel.Selection());
            new Scene(root, 900, 650); root.applyCss(); root.layout();
            @SuppressWarnings("unchecked") var factories = (ListView<IndustrialFacility>) root.lookup("#planet-factory-list");
            assertFalse(factories.getItems().stream().anyMatch(facility -> facility.id().equals("artisanal-fishery")));
            var tabs = (TabPane) root.lookup("#planet-industry-tabs");
            tabs.getSelectionModel().select(5); root.applyCss(); root.layout();
            assertNull(root.lookup("#artisan-activity-artisanal_capture_fisheries"));
            assertNotNull(root.lookup("#artisan-activity-panel"));
        });
    }
    @Test void facilityMarketSelectionStagesACommandAndOffersOnlyCoLocatedHubs() throws Exception {
        var initial = world();
        var state = initial.withCommercialHubs(List.of(initial.commercialHubs().get(0),
                new CommercialHub("earth-market-secondary", "earth", 0, 1e6, 0, 10, Map.of()),
                initial.commercialHubs().get(1), initial.commercialHubs().get(2)));
        var staged = new ArrayList<com.spaceconquest.control.command.GameCommand>();
        fx(() -> {
            var root = PlanetIndustryPanel.create(state, "owner", "earth", () -> state, staged::add,
                    f -> new VBox(new Label(f.id())), new PlanetIndustryPanel.Selection());
            new Scene(root, 1000, 750); root.applyCss(); root.layout();
            @SuppressWarnings("unchecked") var markets = (ComboBox<String>) root.lookup("#facility-market-selector");
            assertEquals(List.of("", "earth-market", "earth-market-secondary"), markets.getItems());
            markets.setValue("earth-market-secondary");
            assertEquals(1, staged.size());
            assertEquals(new com.spaceconquest.control.command.SetFacilityMarketHubCommand(
                    "owner", "earth-steel", "earth-market-secondary"), staged.getFirst());
            assertEquals("earth-market", state.facilityMarketHubIds().get("earth-steel"),
                    "Changing the selector stages a command and does not mutate the snapshot");
        });
    }
    @Test void marketAssignmentControlIsHiddenForFacilitiesOutsideTheSelectedEmpire() throws Exception {
        var state = world().toBuilder().industrialFacilities(List.of(new IndustrialFacility("rival-factory", "earth",
                "alloy_steel", "rival", IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0))).build();
        fx(() -> {
            var root = PlanetIndustryPanel.create(state, "owner", "earth", () -> state, command -> fail(),
                    f -> new VBox(new Label(f.id())), new PlanetIndustryPanel.Selection());
            new Scene(root, 1000, 750); root.applyCss(); root.layout();
            assertNull(root.lookup("#facility-market-selector"));
        });
    }
    @Test void commodityRowsExcludeOtherBodiesAndSeparatePublicMarketStockFromFactoryHeldOutput() throws Exception {
        var state = world(); var rows = PlanetCommodityTable.rows(state, "earth");
        var iron = rows.stream().filter(r -> r.material().equals("refined_iron")).findFirst().orElseThrow();
        assertEquals(10, iron.marketStock()); assertEquals(4, iron.factoryStock()); assertEquals(3, iron.produced());
        assertEquals(1, iron.sold()); assertEquals(5, iron.demand());
        assertEquals(2, rows.stream().filter(r -> r.material().equals("oxygen_gas")).findFirst().orElseThrow().captured());
        assertTrue(rows.stream().noneMatch(r -> r.material().equals("refined_gold")), "Remote and orbital inventory must not appear locally");
        assertTrue(rows.stream().anyMatch(r -> r.material().equals("crude_steel") && r.marketStock() == 0), "An installed factory's missing commodities remain visible");
        assertEquals(state.industryAccounts(), world().industryAccounts());
    }
    @Test void commodityRowsReportCapturedGasSeparatelyFromMarketSales() throws Exception {
        var state = world();
        var account = state.industryAccounts().getFirst().withCapturedKg(Map.of("oxygen_gas", 2.0));
        var capturedState = state.toBuilder().industryAccounts(List.of(account)).build();
        var oxygen = PlanetCommodityTable.rows(capturedState, "earth").stream()
                .filter(row -> row.material().equals("oxygen_gas")).findFirst().orElseThrow();
        assertEquals(2, oxygen.captured());
        assertEquals(0, oxygen.sold());
    }
    @Test void listAndSelectedDetailsShowRecordedOperatingStatusAndBodyLocalInputs() throws Exception {
        var state = world();
        fx(() -> {
            var root = PlanetIndustryPanel.create(state, "owner", "earth", () -> state, c -> fail(),
                    f -> new VBox(new Label(f.id())), new PlanetIndustryPanel.Selection());
            new Scene(root, 1000, 750); root.applyCss(); root.layout();
            assertTrue(((Label) root.lookup("#facility-status-heading")).getText().contains("Producing"));
            assertTrue(root.lookupAll(".facility-item").stream().filter(Label.class::isInstance).map(Label.class::cast)
                    .anyMatch(label -> label.getText().contains("Producing") && label.getText().contains("size 1")));
            var status = (VBox) root.lookup("#facility-operating-status");
            var text = status.getChildren().stream().filter(Label.class::isInstance).map(Label.class::cast)
                    .map(Label::getText).collect(java.util.stream.Collectors.joining("\n"));
            assertTrue(text.contains("Pig iron: 0.00 kg of eligible stock locally"));
            assertFalse(text.contains("9,000"));
        });
    }
    @Test void groupedListIsLaidOutBeforeSelectionAndCountsOnlyMatchingFacilities() throws Exception {
        var facilities = new ArrayList<IndustrialFacility>();
        for (int i = 0; i < 35; i++) {
            String application = i < 17 ? "alloy_steel" : i < 27 ? "mining_outpost" : i < 32 ? "solar_power" : "cargo_terminal";
            facilities.add(new IndustrialFacility("facility-" + i, "earth", application, "owner",
                    IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0));
        }
        var state = GameState.builder().industrialFacilities(facilities).build();
        fx(() -> {
            var root = PlanetIndustryPanel.create(state, "owner", "earth", () -> state, c -> fail(),
                    f -> new VBox(new Label(f.id())), new PlanetIndustryPanel.Selection());
            new Scene(root, 1000, 750); root.applyCss(); root.layout();
            @SuppressWarnings("unchecked") var list = (ListView<IndustrialFacility>) root.lookup("#planet-factory-list");
            var count = (Label) root.lookup("#planet-factory-count");
            assertEquals(4, list.getItems().size());
            int visible = 0;
            for (var node : list.lookupAll(".list-cell")) {
                var cell = (ListCell<?>) node;
                if (!cell.isEmpty()) {
                    if (cell.getBoundsInParent().getMinY() < list.getHeight()) visible++;
                    assertTrue(cell.getHeight() < 120, "Rows must fit their final width before the first click");
                }
            }
            assertTrue(visible >= 4, "The initial viewport must fill with factory groups without clicking");
            assertTrue(list.lookupAll(".facility-group-heading").stream()
                    .anyMatch(node -> node instanceof Label label && label.getText().startsWith("Factories (1)")));
            for (int i = 0; i < 5; i++) {
                list.getSelectionModel().select(i); root.applyCss(); root.layout();
                assertEquals(4, list.getItems().size());
            }
            assertEquals("Factory groups listed: 4 | Production lines on this body: 35", count.getText());
            var search = (TextField) root.lookup("#planet-factory-search"); search.setText("facility-16");
            assertEquals(1, list.getItems().size());
            assertEquals("Factory groups listed: 1 | Production lines on this body: 35", count.getText());
            @SuppressWarnings("unchecked") var type = (ComboBox<String>) root.lookup("#planet-factory-type"); type.setValue("Mine");
            assertTrue(list.getItems().isEmpty());
            assertEquals("Factory groups listed: 0 | Production lines on this body: 35", count.getText());
            search.clear(); type.setValue("all"); root.applyCss(); root.layout();
            assertEquals(4, list.getItems().size());
            assertEquals("Factory groups listed: 4 | Production lines on this body: 35", count.getText());
        });
    }
    @Test void expansionOpensTheSameBodyAndRetainsItsSelectedFactoryAndNextSize() throws Exception {
        var state = world(); var selection = new PlanetIndustryPanel.Selection();
        var loaded = new CompletableFuture<Void>(); var holder = new java.util.concurrent.atomic.AtomicReference<VBox>();
        fx(() -> {
            var root = PlanetIndustryPanel.create(state, "owner", "earth", () -> state, command -> fail(), f -> new VBox(new Label(f.id())), selection);
            holder.set(root); new Scene(root, 800, 560); root.applyCss(); root.layout();
            ((Button) root.lookup("#planet-factory-expand")).fire(); root.applyCss(); root.layout();
            @SuppressWarnings("unchecked") var list = (ListView<FactoryBuildBrowser.Choice>) root.lookup("#factory-build-list");
            list.getItems().addListener((javafx.collections.ListChangeListener<FactoryBuildBrowser.Choice>) change -> { if (!list.getItems().isEmpty()) loaded.complete(null); });
        });
        loaded.get(10, TimeUnit.SECONDS);
        fx(() -> {
            var root = holder.get(); root.applyCss(); root.layout();
            @SuppressWarnings("unchecked") var target = (ComboBox<String>) root.lookup("#factory-generation-target");
            @SuppressWarnings("unchecked") var size = (ComboBox<Integer>) root.lookup("#factory-generation-size");
            @SuppressWarnings("unchecked") var body = (ComboBox<String>) root.lookup("#factory-generation-site");
            assertEquals("earth-steel", target.getValue()); assertEquals(2, size.getValue()); assertEquals("earth", body.getValue()); assertTrue(body.isDisabled());
            assertFalse(target.getItems().contains("mars-steel"));
        });
    }

    @Test void addingALineFromAPlanetFactoryOpensItsApplicationAtTheSameBody() throws Exception {
        var state = world(); var selection = new PlanetIndustryPanel.Selection();
        fx(() -> {
            var root = PlanetIndustryPanel.create(state, "owner", "earth", () -> state, command -> fail(),
                    facility -> new VBox(new Label(facility.id())), selection);
            new Scene(root, 1000, 750); root.applyCss(); root.layout();
            ((Button) root.lookup("#planet-add-production-line")).fire(); root.applyCss(); root.layout();
            assertEquals(1, ((TabPane) root.lookup("#planet-industry-tabs")).getSelectionModel().getSelectedIndex());
            assertNotNull(root.lookup("#factory-build-browser"));
            assertEquals("earth", ((ComboBox<?>) root.lookup("#factory-build-site")).getValue());
        });
    }

    @Test void attentionFilterCombinesWithSearchAndTypeAndSurvivesSnapshotRefresh() throws Exception {
        var facilities = List.of(factory("blocked", "earth"), factory("healthy", "earth"), factory("missing", "earth"),
                factory("remote", "mars"), new IndustrialFacility("farm", "earth", "industrial_soil_cultivation", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 10, "farmer", false, 0),
                new IndustrialFacility("building", "earth", "alloy_steel", "owner", IndustrialFacility.PUBLIC_STATE, 0, 10, "industrial_worker", false, 0));
        var accounts = List.of(statusAccount("blocked", Map.of()), statusAccount("healthy", Map.of("steel", 20.0)), statusAccount("farm", Map.of()));
        var state = GameState.builder().industrialFacilities(facilities).industryAccounts(accounts).build();
        var limit = new com.spaceconquest.engine.economy.BusinessOperatingPlan.Decision(10, true, "Input unavailable", 0, 0,
                List.of(new com.spaceconquest.engine.economy.ProductionConstraints.Constraint("Material", "refined_iron", 10, 0)));
        var snapshot = state.toBuilder().businessLedger(state.businessLedger().withDecisions(Map.of("blocked", limit, "farm", limit))).build();
        var selection = new PlanetIndustryPanel.Selection();
        fx(() -> {
            var root = PlanetIndustryPanel.create(snapshot, "owner", "earth", () -> snapshot, c -> fail(),
                    f -> new VBox(new Label(f.id())), selection);
            new Scene(root, 1000, 750); root.applyCss(); root.layout();
            @SuppressWarnings("unchecked") var list = (ListView<IndustrialFacility>) root.lookup("#planet-factory-list");
            @SuppressWarnings("unchecked") var filter = (ComboBox<String>) root.lookup("#planet-factory-status");
            @SuppressWarnings("unchecked") var type = (ComboBox<String>) root.lookup("#planet-factory-type");
            var count = (Label) root.lookup("#planet-factory-count");
            assertEquals(2, list.getItems().size());
            var factoryHeading = LocalizationCatalog.format("ui.industry.facility_group.heading",
                    LocalizationCatalog.text("ui.industry.facility_type.factory.plural"), 1)
                    + LocalizationCatalog.format("ui.industry.facility_group.attention", 1);
            assertTrue(root.lookupAll(".facility-group-heading").stream().anyMatch(n -> n instanceof Label label
                    && label.getText().equals(factoryHeading)));
            assertTrue(list.lookupAll(".facility-item").stream().filter(Label.class::isInstance).map(Label.class::cast)
                    .map(Label::getText).anyMatch(text -> text.contains("2 of 4 lines need attention")),
                    () -> list.lookupAll(".facility-item").stream().filter(Label.class::isInstance)
                            .map(Label.class::cast).map(Label::getText).toList().toString());
            filter.setValue("attention"); root.applyCss(); root.layout();
            assertEquals(List.of("blocked", "farm"), list.getItems().stream().map(IndustrialFacility::id).toList());
            assertEquals("Factory groups listed: 2 | Production lines on this body: 5", count.getText());
            var filteredFactoryHeading = LocalizationCatalog.format("ui.industry.facility_group.heading",
                    LocalizationCatalog.text("ui.industry.facility_type.factory.plural"), 1)
                    + LocalizationCatalog.format("ui.industry.facility_group.attention", 1);
            assertTrue(root.lookupAll(".facility-group-heading").stream().anyMatch(n -> n instanceof Label label
                    && label.getText().equals(filteredFactoryHeading)));
            type.setValue("farm"); assertEquals(List.of("farm"), list.getItems().stream().map(IndustrialFacility::id).toList());
            var search = (TextField) root.lookup("#planet-factory-search"); search.setText("missing");
            assertTrue(list.getItems().isEmpty()); assertNull(root.lookup("#facility-status-heading"));
            search.clear(); type.setValue("all"); filter.setValue("awaiting");
            assertEquals(List.of("missing"), list.getItems().stream().map(IndustrialFacility::id).toList());
            filter.setValue("attention"); list.getSelectionModel().selectLast();
            var refreshed = PlanetIndustryPanel.create(snapshot.withTurn(1), "owner", "earth", () -> snapshot,
                    c -> fail(), f -> new VBox(new Label(f.id())), selection);
            new Scene(refreshed, 1000, 750); refreshed.applyCss(); refreshed.layout();
            @SuppressWarnings("unchecked") var restored = (ListView<IndustrialFacility>) refreshed.lookup("#planet-factory-list");
            assertEquals("attention", ((ComboBox<?>) refreshed.lookup("#planet-factory-status")).getValue());
            assertEquals(List.of("blocked", "farm"), restored.getItems().stream().map(IndustrialFacility::id).toList());
            assertEquals("farm", restored.getSelectionModel().getSelectedItem().id());
            var recovered = snapshot.toBuilder().industryAccounts(List.of(statusAccount("blocked", Map.of("steel", 20.0)),
                    accounts.get(1), accounts.get(2))).businessLedger(snapshot.businessLedger().withDecisions(Map.of("farm", limit))).build();
            var updated = PlanetIndustryPanel.create(recovered, "owner", "earth", () -> recovered, c -> fail(),
                    f -> new VBox(new Label(f.id())), selection);
            new Scene(updated, 1000, 750); updated.applyCss(); updated.layout();
            assertEquals(List.of("blocked", "farm"), ((ListView<?>) updated.lookup("#planet-factory-list")).getItems().stream()
                    .map(IndustrialFacility.class::cast).map(IndustrialFacility::id).toList());
        });
    }
    private IndustryAccount statusAccount(String id, Map<String, Double> output) {
        return new IndustryAccount(id, Map.of(), output, Map.of(), 0, 0, 0, 0, 0, 0, 0, false, 0, 0, 10);
    }
    @Test void inputLinkOpensExactLocalCommodityAndReturnsToItsFacilityAcrossRefreshes() throws Exception {
        var base = world(); var facilities = new ArrayList<>(base.industrialFacilities()); facilities.add(factory("earth-steel-b", "earth"));
        var decision = new com.spaceconquest.engine.economy.BusinessOperatingPlan.Decision(10, true, "Material shortage", 0, 0,
                List.of(new com.spaceconquest.engine.economy.ProductionConstraints.Constraint("Material", "refined_iron", 20, 0)));
        var state = base.toBuilder().industrialFacilities(facilities)
                .businessLedger(base.businessLedger().withDecisions(Map.of("earth-steel", decision, "earth-steel-b", decision))).build();
        var selection = new PlanetIndustryPanel.Selection();
        fx(() -> {
            var root = PlanetIndustryPanel.create(state, "owner", "earth", () -> state, c -> fail("Navigation cannot issue orders"),
                    f -> new VBox(new Label(f.id())), selection);
            new Scene(root, 1000, 750); root.applyCss(); root.layout();
            var tabs = (TabPane) root.lookup("#planet-industry-tabs");
            tabs.getSelectionModel().select(2); root.applyCss(); root.layout();
            ((TextField) root.lookup("#planet-commodity-search")).setText("steel");
            tabs.getSelectionModel().select(0); root.applyCss(); root.layout();
            ((TextField) root.lookup("#planet-factory-search")).setText("earth-steel");
            @SuppressWarnings("unchecked") var type = (ComboBox<String>) root.lookup("#planet-factory-type"); type.setValue("factory");
            @SuppressWarnings("unchecked") var filter = (ComboBox<String>) root.lookup("#planet-factory-status"); filter.setValue("attention");
            @SuppressWarnings("unchecked") var list = (ListView<IndustrialFacility>) root.lookup("#planet-factory-list"); list.getSelectionModel().selectLast();
            @SuppressWarnings("unchecked") var lines = (ComboBox<IndustrialFacility>) root.lookup("#planet-production-line-selector");
            var selectedLine = lines.getItems().stream().filter(line -> line.id().equals("earth-steel-b")).findFirst().orElseThrow();
            lines.setValue(selectedLine);
            assertEquals("Line 2; gen 1; factory 1; line ×1", lines.getConverter().toString(selectedLine));
            ((Hyperlink) root.lookup("#facility-input-refined_iron")).fire(); root.applyCss(); root.layout();
            assertEquals(2, tabs.getSelectionModel().getSelectedIndex());
            assertEquals("refined iron", ((TextField) root.lookup("#planet-commodity-search")).getText());
            @SuppressWarnings("unchecked") var table = (TableView<PlanetCommodityTable.Row>) root.lookup("#planet-commodity-table");
            assertEquals(LocalizationCatalog.text("ui.planet.commodities.column.commodity"), table.getColumns().getFirst().getText());
            assertEquals(LocalizationCatalog.text("ui.planet.commodities.column.market_stock"), table.getColumns().get(2).getText());
            assertEquals(LocalizationCatalog.text("ui.planet.commodities.column.price"), table.getColumns().getLast().getText());
            assertEquals(1, table.getItems().size()); var row = table.getItems().getFirst();
            assertEquals("refined_iron", row.material()); assertEquals(10, row.marketStock());
            assertEquals(4, row.factoryStock()); assertEquals(3, row.produced()); assertEquals(5, row.demand());
            ((TextField) root.lookup("#planet-commodity-search")).clear(); assertTrue(table.getItems().size() > 1);
            ((Hyperlink) root.lookup("#planet-commodity-back")).fire(); root.applyCss(); root.layout();
            assertEquals(0, tabs.getSelectionModel().getSelectedIndex());
            @SuppressWarnings("unchecked") var returned = (ListView<IndustrialFacility>) root.lookup("#planet-factory-list");
            assertEquals("earth-steel-b", returned.getSelectionModel().getSelectedItem().id());
            assertEquals("earth-steel", ((TextField) root.lookup("#planet-factory-search")).getText());
            assertEquals("attention", ((ComboBox<?>) root.lookup("#planet-factory-status")).getValue());
            assertEquals("factory", ((ComboBox<?>) root.lookup("#planet-factory-type")).getValue());
            ((Hyperlink) root.lookup("#facility-input-refined_iron")).fire();
            var recovered = state.withTurn(1).toBuilder().businessLedger(state.businessLedger().withDecisions(Map.of()))
                    .industryAccounts(List.of(statusAccount("earth-steel-b", Map.of("steel", 20.0)))).build();
            var refreshed = PlanetIndustryPanel.create(recovered, "owner", "earth", () -> recovered, c -> fail(),
                    f -> new VBox(new Label(f.id())), selection);
            new Scene(refreshed, 1000, 750); refreshed.applyCss(); refreshed.layout();
            @SuppressWarnings("unchecked") var refreshedTable = (TableView<PlanetCommodityTable.Row>) refreshed.lookup("#planet-commodity-table");
            assertEquals(List.of("refined_iron"), refreshedTable.getItems().stream().map(PlanetCommodityTable.Row::material).toList());
            ((Hyperlink) refreshed.lookup("#planet-commodity-back")).fire(); refreshed.applyCss(); refreshed.layout();
            @SuppressWarnings("unchecked") var restored = (ListView<IndustrialFacility>) refreshed.lookup("#planet-factory-list");
            assertEquals("earth-steel-b", restored.getSelectionModel().getSelectedItem().id());
            assertEquals("attention", ((ComboBox<?>) refreshed.lookup("#planet-factory-status")).getValue());
        });
    }
    @Test void localCommodityRowsIncludeZeroStockGeneratorFuelAndSourceMaterials() {
        var facilities = List.of(new IndustrialFacility("mine", "earth", "mining_outpost", "owner", IndustrialFacility.PUBLIC_STATE,
                1, 10, "miner", false, 0), new IndustrialFacility("reactor", "earth", "nuclear_power_app", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0));
        var rows = PlanetCommodityTable.rows(GameState.builder().industrialFacilities(facilities).build(), "earth");
        for (String material : List.of("iron_ore", "refined_uranium")) {
            var row = rows.stream().filter(r -> r.material().equals(material)).findFirst().orElseThrow();
            assertEquals(0, row.marketStock()); assertEquals(0, row.produced()); assertEquals(0, row.demand());
        }
        assertTrue(PlanetCommodityTable.rows(GameState.builder().industrialFacilities(facilities).build(), "mars").isEmpty());
    }
    @Test void selectedCommodityShowsLocalProducerLinksAndRetainsFocusAcrossRefreshes() throws Exception {
        var base = world(); var accounts = new ArrayList<>(base.industryAccounts());
        accounts.add(statusAccount("earth-steel", Map.of("steel", 8.0)));
        var state = base.toBuilder().industryAccounts(List.of(accounts.get(1), accounts.getLast()))
                .commercialHubs(List.of(new CommercialHub("earth-market", "earth", 0, 1e6, 0, 10,
                        Map.of("refined_gold", new MarketOrder("refined_gold", 0, 5, 1, 0))))).build();
        var selection = new PlanetIndustryPanel.Selection();
        fx(() -> {
            var root = PlanetIndustryPanel.create(state, "owner", "earth", () -> state, c -> fail("Browsing cannot issue orders"),
                    f -> new VBox(new Label(f.id())), selection);
            new Scene(root, 1100, 800); root.applyCss(); root.layout();
            ((TextField) root.lookup("#planet-factory-search")).setText("does-not-match");
            var tabs = (TabPane) root.lookup("#planet-industry-tabs"); tabs.getSelectionModel().select(2); root.applyCss(); root.layout();
            @SuppressWarnings("unchecked") var table = (TableView<PlanetCommodityTable.Row>) root.lookup("#planet-commodity-table");
            table.getSelectionModel().select(table.getItems().stream().filter(r -> r.material().equals("steel")).findFirst().orElseThrow());
            var producer = (Hyperlink) root.lookup("#commodity-producer-earth-steel");
            assertNotNull(producer); assertTrue(producer.getText().contains("8.00 kg last day"));
            assertFalse(producer.getText().contains("earth-steel"));
            assertNull(root.lookup("#commodity-producer-mars-steel"));
            table.getSelectionModel().select(table.getItems().stream().filter(r -> r.material().equals("refined_gold")).findFirst().orElseThrow());
            var panel = (VBox) root.lookup("#planet-commodity-producers");
            assertTrue(panel.getChildren().stream().filter(Label.class::isInstance).map(Label.class::cast)
                    .anyMatch(label -> label.getText().contains("No existing facility on this body")));
            assertNull(root.lookup("#commodity-producer-earth-steel"));
            table.getSelectionModel().select(table.getItems().stream().filter(r -> r.material().equals("steel")).findFirst().orElseThrow());
            ((Hyperlink) root.lookup("#commodity-producer-earth-steel")).fire(); root.applyCss(); root.layout();
            assertEquals(0, tabs.getSelectionModel().getSelectedIndex());
            @SuppressWarnings("unchecked") var facilities = (ListView<IndustrialFacility>) root.lookup("#planet-factory-list");
            assertEquals("earth-steel", facilities.getSelectionModel().getSelectedItem().id());
            assertEquals("", ((TextField) root.lookup("#planet-factory-search")).getText());
            tabs.getSelectionModel().select(2);
            var next = state.withTurn(1).toBuilder().industryAccounts(List.of(statusAccount("earth-steel", Map.of("steel", 12.0)))).build();
            var refreshed = PlanetIndustryPanel.create(next, "owner", "earth", () -> next, c -> fail(),
                    f -> new VBox(new Label(f.id())), selection);
            new Scene(refreshed, 1100, 800); refreshed.applyCss(); refreshed.layout();
            @SuppressWarnings("unchecked") var restored = (TableView<PlanetCommodityTable.Row>) refreshed.lookup("#planet-commodity-table");
            assertEquals("steel", restored.getSelectionModel().getSelectedItem().material());
            assertTrue(((Hyperlink) refreshed.lookup("#commodity-producer-earth-steel")).getText()
                    .contains(LocalizationCatalog.format("ui.planet.commodities.producers.output_last_day", 12.0)));
            ((TextField) refreshed.lookup("#planet-commodity-search")).setText("no-matching-commodity");
            assertNull(refreshed.lookup("#commodity-producer-earth-steel"));
        });
    }
    private IndustrialFacility factory(String id, String body) {
        return ScenarioFactoryAssets.commission(new IndustrialFacility(id, body, "alloy_steel", "owner", IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0));
    }
    private GameState world() throws Exception {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0, List.of("sol"), List.of(), Map.of(),
                List.of("industrial_production", "pyro_iron_smelting", "alloy_steel"), List.of());
        var earth = new CommercialHub("earth-market", "earth", 0, 1e6, 10, 10, Map.of("refined_iron", new MarketOrder("refined_iron", 10, 5, 1, 0)));
        var remote = new CommercialHub("remote-market", "venus", 0, 1e6, 9000, 10,
                Map.of("refined_iron", new MarketOrder("refined_iron", 9000, 500, 1, 0), "refined_gold", new MarketOrder("refined_gold", 40, 0, 1, 0)));
        var orbital = new CommercialHub("orbital-market", "earth-port", 0, 1e6, 70, 10, Map.of("refined_gold", new MarketOrder("refined_gold", 70, 0, 1, 0)));
        return GameState.builder().empires(List.of(owner)).solarSystems(DataModelLoader.loadSolarSystems())
                .industrialFacilities(List.of(factory("earth-steel", "earth"), factory("mars-steel", "mars")))
                .commercialHubs(List.of(earth, remote, orbital))
                .industryAccounts(List.of(new IndustryAccount("earth-steel", Map.of("refined_iron", 4.0), Map.of("refined_iron", 3.0), Map.of("refined_iron", 1.0), 0, 0, 0, 0, 0, 0)
                                .withCapturedKg(Map.of("oxygen_gas", 2.0)),
                        new IndustryAccount("mars-steel", Map.of("refined_iron", 5000.0), Map.of("refined_iron", 1000.0), Map.of(), 0, 0, 0, 0, 0, 0))).build();
    }
}
