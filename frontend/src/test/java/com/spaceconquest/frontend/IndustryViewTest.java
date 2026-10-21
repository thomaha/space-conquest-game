package com.spaceconquest.frontend;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class IndustryViewTest {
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
    @Test void existingFactoriesFilterOwnershipLocationAndSearchAndRetainSelectionAfterTicks() throws Exception {
        var facilities = new ArrayList<IndustrialFacility>();
        for (int i = 0; i < 200; i++) facilities.add(factory("factory-" + i, i % 2 == 0 ? "earth" : "mars", i == 199 ? "company" : "owner"));
        facilities.add(factory("foreign", "earth", "other"));
        var state = world().withIndustrialFacilities(facilities);
        fx(() -> {
            var view = new IndustryView(null); view.initializeAfterConstruction(); view.setPlayerEmpireId("owner"); view.updateData(state); view.show();
            new javafx.scene.Scene(view.getRoot(), 920, 700); view.getRoot().applyCss(); view.getRoot().layout();
            var tabs = (TabPane) view.getRoot().lookup("#industry-tabs");
            assertEquals(List.of("Existing factories", "Build factories", "Construction projects", "Infrastructure and supply"),
                    tabs.getTabs().stream().map(Tab::getText).toList());
            @SuppressWarnings("unchecked") var list = (ListView<IndustrialFacility>) view.getRoot().lookup("#industry-factory-list");
            assertEquals(200, list.getItems().size());
            @SuppressWarnings("unchecked") var sites = (ComboBox<String>) view.getRoot().lookup("#industry-location"); sites.setValue("mars");
            assertEquals(100, list.getItems().size());
            var search = (TextField) view.getRoot().lookup("#industry-search"); search.setText("factory-199");
            assertEquals(1, list.getItems().size()); assertEquals("company", list.getItems().getFirst().ownerEntityId());
            view.updateData(state.withTurn(1));
            view.getRoot().applyCss(); view.getRoot().layout();
            @SuppressWarnings("unchecked") var refreshed = (ListView<IndustrialFacility>) view.getRoot().lookup("#industry-factory-list");
            assertEquals("factory-199", refreshed.getSelectionModel().getSelectedItem().id());
            assertEquals("factory-199", ((TextField) view.getRoot().lookup("#industry-search")).getText());
            assertEquals(1, ((VBox) view.getRoot().lookup("#industry-factory-details")).getChildren().size());
            assertEquals(facilities, state.industrialFacilities());
        });
    }
    @Test void constructionCatalogDistinguishesResearchAndActualLocalStock() throws Exception {
        var state = world(); var choices = FactoryBuildBrowser.choices(state, "owner", "earth");
        var steel = choices.stream().filter(c -> c.application().id().equals("alloy_steel")).findFirst().orElseThrow();
        assertTrue(steel.researched()); assertTrue(steel.stocked()); assertEquals("Stock ready", steel.status());
        var unknown = choices.stream().filter(c -> c.application().id().equals("guided_missile_mfg")).findFirst().orElseThrow();
        assertFalse(unknown.researched()); assertFalse(unknown.stocked());
        var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders()); orders.remove("refined_iron");
        var dry = state.withCommercialHubs(List.of(hub.withInventory(0, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
        var missing = FactoryBuildBrowser.choices(dry, "owner", "earth").stream().filter(c -> c.application().id().equals("alloy_steel")).findFirst().orElseThrow();
        assertTrue(missing.researched()); assertFalse(missing.stocked()); assertEquals("Construction materials needed", missing.status());
    }
    @Test void buildBrowserSearchAndScopeExposeOnlyTheSelectedFactory() throws Exception {
        var state = world(); var selection = new FactoryBuildBrowser.Selection(); selection.application = "alloy_steel"; selection.site = "earth";
        var current = new AtomicReference<>(state); var panel = new AtomicReference<VBox>(); var ready = new CompletableFuture<Void>();
        fx(() -> {
            panel.set(FactoryBuildBrowser.create(state, "owner", current::get, command -> fail("Browsing must not submit commands"), selection));
            new javafx.scene.Scene(panel.get(), 920, 700); panel.get().applyCss(); panel.get().layout();
            @SuppressWarnings("unchecked") var list = (ListView<FactoryBuildBrowser.Choice>) panel.get().lookup("#factory-build-list");
            list.getItems().addListener((javafx.collections.ListChangeListener<FactoryBuildBrowser.Choice>) change -> { if (!list.getItems().isEmpty()) ready.complete(null); });
        });
        ready.get(10, TimeUnit.SECONDS);
        fx(() -> {
            ((TextField) panel.get().lookup("#factory-build-search")).setText("alloy_steel");
            @SuppressWarnings("unchecked") var list = (ListView<FactoryBuildBrowser.Choice>) panel.get().lookup("#factory-build-list");
            assertEquals(1, list.getItems().size());
            @SuppressWarnings("unchecked") var app = (ComboBox<String>) panel.get().lookup("#factory-generation-application");
            assertEquals(List.of("alloy_steel"), app.getItems());
            @SuppressWarnings("unchecked") var scope = (ComboBox<String>) panel.get().lookup("#factory-build-filter"); scope.setValue("All facilities");
            ((TextField) panel.get().lookup("#factory-build-search")).setText("guided_missile_mfg");
            assertEquals(1, list.getItems().size()); assertFalse(list.getItems().getFirst().researched());
            assertEquals("guided_missile_mfg", selection.application);
        });
    }
    @Test void specificationsShowSizeBasedBillsAndOnlyAdditionalExpansionMachinery() throws Exception {
        var state = world(); var facility = factory("steel", "earth", "owner"); state = state.withIndustrialFacilities(List.of(facility));
        var app = DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream()).filter(a -> a.id().equals("alloy_steel")).findFirst().orElseThrow();
        String text = String.join("\n", FactorySpecificationCard.describe(state, "owner", "earth", app, 1, 2, "steel"));
        assertTrue(text.contains("Size 2")); assertTrue(text.contains("1.50×")); assertTrue(text.contains("Additional expansion requirements"));
        assertTrue(text.contains("metalworking equipment, level 0+: 50.00")); assertTrue(text.contains("kWh/batch"));
        assertTrue(text.contains("Shared local construction crew: 10 industrial worker"));
        assertTrue(text.contains("Reusable construction-team equipment: 50.00 kg metalworking tools l0"));
        assertEquals(1, DevelopedFactory.installation(facility).size());
    }
    private IndustrialFacility factory(String id, String site, String owner) {
        return ScenarioFactoryAssets.commission(new IndustrialFacility(id, site, "alloy_steel", owner, IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0));
    }
    private GameState world() throws Exception {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0, List.of("sol"), List.of(), Map.of(),
                List.of("industrial_production", "pyro_iron_smelting", "alloy_steel"), List.of());
        var orders = new HashMap<String, MarketOrder>();
        for (String id : List.of("steel", "refined_iron", "refined_aluminum", "refined_copper", "silicon", "metalworking_tools_l0"))
            orders.put(id, new MarketOrder(id, 1e6, 0, 1, 0));
        return GameState.builder().empires(List.of(owner)).solarSystems(DataModelLoader.loadSolarSystems())
                .corporations(List.of(new Corporation("company", "Company", "owner", "earth", "INDUSTRY", 1e9, List.of(), List.of(), List.of())))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e9, 6e6, 10, orders))).build();
    }
}
