package com.spaceconquest.frontend;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class LocalSupplyChainViewTest {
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

    @Test void supplyChainShortageLabelsResolveConstraintNamesWithoutShowingUnknownInternalValues() {
        assertEquals("Material", LocalSupplyChainView.constraintName("Material"));
        assertEquals("Rated generator fuel", LocalSupplyChainView.constraintName("Rated generator fuel"));
        assertEquals(LocalizationCatalog.text("ui.industry.constraint.other"),
                LocalSupplyChainView.constraintName("Future internal constraint"));
    }

    @Test void supplyChainCountsHigherGradeMarketStockForLowerGradeInputs() throws Exception {
        var factory = facility("rocket-factory", "methalox_rocket_engines", "earth");
        var hub = new CommercialHub("earth-market", "earth", 0, 10000, 100, 10,
                Map.of("electronics_l2", new MarketOrder("electronics_l2", 100, 0, 3, 0)));
        var secondHub = new CommercialHub("earth-market-two", "earth", 0, 10000, 900, 10,
                Map.of("electronics_l2", new MarketOrder("electronics_l2", 900, 0, 3, 0)));
        var state = GameState.builder().industrialFacilities(List.of(factory)).commercialHubs(List.of(hub, secondHub)).build();

        var stage = LocalSupplyChain.build(state, "earth", factory.id()).stages().getFirst();
        var electronics = stage.inputs().stream().filter(input -> input.material().equals("electronics"))
                .findFirst().orElseThrow();

        assertEquals(100, electronics.availableKg());
        assertTrue(electronics.producers().isEmpty());
    }

    @Test void planetSupplyChainShowsLocalCapacityCoverageAndReportedShortagesWithReadOnlyNavigation() throws Exception {
        var state = world(); var model = LocalSupplyChain.build(state, "earth", "finish");
        var facilityNames = LocalSupplyChain.facilityNames(state.industrialFacilities().stream()
                .filter(f -> f.planetId().equals("earth"))
                .sorted(Comparator.comparing(IndustrialFacility::applicationId).thenComparing(IndustrialFacility::id)).toList());
        assertNotEquals(facilityNames.get("bof"), facilityNames.get("bof-two"));
        assertFalse(facilityNames.get("bof").contains("bof"));
        assertFalse(model.stages().stream().anyMatch(s -> s.name().equals(s.facility())));
        assertFalse(model.truncated());
        assertEquals(model.stages().size(), model.stages().stream().map(LocalSupplyChain.Stage::facility).distinct().count());
        assertTrue(model.stages().stream().anyMatch(s -> s.facility().equals("coal")));
        assertFalse(model.stages().stream().anyMatch(s -> s.facility().equals("remote")));
        var stage = model.stages().stream().filter(s -> s.facility().equals("bof")).findFirst().orElseThrow();
        var scrap = stage.inputs().stream().filter(i -> i.material().equals("steel_scrap")).findFirst().orElseThrow();
        assertEquals(125000, scrap.requiredKg()); assertEquals(250000, scrap.localDemandKg());
        assertEquals(1250000, scrap.availableKg()); assertEquals(5, scrap.days());
        assertEquals(20000, scrap.localOutputKg()); assertEquals(List.of("finish"), scrap.producers());
        assertTrue(stage.capacity().outputs().stream().anyMatch(rate -> rate.kgPerDay() == 1_000_000));
        assertEquals(List.of(new LocalSupplyChain.Shortage("Material", "steel_scrap")), stage.report().shortages());
        var empty = state.withCommercialHubs(List.of(hub("earth", 0)));
        assertEquals(0, LocalSupplyChain.build(empty, "earth", "bof").stages().getFirst().inputs().stream()
                .filter(i -> i.material().equals("steel_scrap")).findFirst().orElseThrow().days());
        var root = new AtomicReference<VBox>(); var loaded = new CompletableFuture<Void>();
        fx(() -> {
            var panel = PlanetIndustryPanel.create(state, "owner", "earth", () -> state, command -> fail("Browsing cannot issue orders"),
                    f -> new VBox(new Label(f.id())), new PlanetIndustryPanel.Selection());
            root.set(panel); new Scene(panel, 1100, 850); panel.applyCss(); panel.layout();
            @SuppressWarnings("unchecked") var existing = (ListView<IndustrialFacility>) panel.lookup("#planet-factory-list");
            existing.getSelectionModel().select(existing.getItems().stream().filter(f -> f.id().equals("finish")).findFirst().orElseThrow());
            ((Hyperlink) panel.lookup("#planet-factory-supply-chain")).fire(); panel.applyCss(); panel.layout();
            var tabs = (TabPane) panel.lookup("#planet-industry-tabs"); assertEquals("Supply chain", tabs.getSelectionModel().getSelectedItem().getText());
            @SuppressWarnings("unchecked") var list = (ListView<LocalSupplyChain.Stage>) panel.lookup("#supply-chain-stages");
            list.getItems().addListener((ListChangeListener<LocalSupplyChain.Stage>) change -> { if (!list.getItems().isEmpty()) loaded.complete(null); });
            if (!list.getItems().isEmpty()) loaded.complete(null);
        });
        loaded.get(10, TimeUnit.SECONDS);
        fx(() -> {
            var panel = root.get(); panel.applyCss(); panel.layout();
            assertTrue(((Label) panel.lookup("#supply-chain-note")).getText().contains(
                    "The same market stock can appear in several facility views and is not reserved"));
            @SuppressWarnings("unchecked") var stages = (ListView<LocalSupplyChain.Stage>) panel.lookup("#supply-chain-stages");
            @SuppressWarnings("unchecked") var facilitySelector = (ComboBox<IndustrialFacility>) panel.lookup("#supply-chain-root");
            assertFalse(facilitySelector.getConverter().toString(facilitySelector.getItems().stream()
                    .filter(f -> f.id().equals("bof")).findFirst().orElseThrow()).contains("bof"));
            stages.getSelectionModel().select(stages.getItems().stream().filter(s -> s.facility().equals("bof")).findFirst().orElseThrow());
            panel.applyCss(); panel.layout();
            @SuppressWarnings("unchecked") var inputs = (TableView<LocalSupplyChain.Input>) panel.lookup("#supply-chain-inputs");
            assertEquals(LocalizationCatalog.text("ui.planet.supply_chain.column.input_source"), inputs.getColumns().getFirst().getText());
            assertEquals(LocalizationCatalog.text("ui.planet.supply_chain.column.local_supply"), inputs.getColumns().getLast().getText());
            inputs.getSelectionModel().select(inputs.getItems().stream().filter(i -> i.material().equals("steel_scrap")).findFirst().orElseThrow());
            assertTrue(((Label) panel.lookup("#supply-chain-status")).getText().contains("Waiting for inputs"));
            assertEquals("5.00", inputs.getColumns().get(3).getCellData(inputs.getSelectionModel().getSelectedItem()));
            assertEquals(LocalizationCatalog.text("ui.planet.supply_chain.below_demand"), inputs.getColumns().get(4).getCellData(inputs.getSelectionModel().getSelectedItem()));
            ((Hyperlink) panel.lookup("#supply-chain-open-commodity")).fire(); panel.applyCss(); panel.layout();
            assertEquals(2, ((TabPane) panel.lookup("#planet-industry-tabs")).getSelectionModel().getSelectedIndex());
            ((Hyperlink) panel.lookup("#planet-commodity-back")).fire(); panel.applyCss(); panel.layout();
            @SuppressWarnings("unchecked") var facilities = (ListView<IndustrialFacility>) panel.lookup("#planet-factory-list");
            assertEquals("bof", facilities.getSelectionModel().getSelectedItem().id());
        });
        assertEquals(1250000, state.commercialHubs().getFirst().activeOrders().get("steel_scrap").supplyKg());
    }

    private GameState world() {
        var facilities = new ArrayList<IndustrialFacility>();
        var apps = Map.of("finish", "steel_casting_rolling", "bof", "alloy_steel", "bof-two", "alloy_steel",
                "blast", "pyro_iron_smelting", "coke", "coke_production", "coal", "metallurgical_coal_mining",
                "quarry", "limestone_quarrying", "oxygen", "water_electrolysis", "water", "surface_water_treatment", "power", "solar_power");
        apps.forEach((id, app) -> facilities.add(facility(id, app, "earth")));
        facilities.add(facility("remote", "alloy_steel", "mars"));
        var state = GameState.builder().industrialFacilities(facilities).commercialHubs(List.of(hub("earth", 1250000), hub("mars", 9e12), hub("earth-orbit", 9e12)))
                .industryAccounts(List.of(new IndustryAccount("bof", Map.of("steel_scrap", 9e12), Map.of(), Map.of(), 0, 0, 0, 0, 0, 0))).build();
        var decision = new BusinessOperatingPlan.Decision(1000, true, "Recorded input shortage", 0, 0,
                List.of(new ProductionConstraints.Constraint("Material", "steel_scrap", 125000, 0)));
        return state.toBuilder().businessLedger(state.businessLedger().withDecisions(Map.of("bof", decision))).build();
    }
    private IndustrialFacility facility(String id, String app, String body) {
        return ScenarioFactoryAssets.commission(new IndustrialFacility(id, body, app, "owner", IndustrialFacility.PUBLIC_STATE,
                1, 1, "industrial_worker", false, 0));
    }
    private CommercialHub hub(String body, double scrap) {
        return new CommercialHub(body + "-market", body, 0, 1e15, scrap, 10, Map.of("steel_scrap", new MarketOrder("steel_scrap", scrap, 0, 1, 0)));
    }
}
