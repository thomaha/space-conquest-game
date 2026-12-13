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
            assertEquals(List.of("Existing factories", "Build factories", "Construction projects", "Infrastructure and supply", "Artisan activity"),
                    tabs.getTabs().stream().map(Tab::getText).toList());
            @SuppressWarnings("unchecked") var list = (ListView<Object>) view.getRoot().lookup("#industry-factory-list");
            assertEquals(3, list.getItems().size());
            @SuppressWarnings("unchecked") var sites = (ComboBox<String>) view.getRoot().lookup("#industry-location");
            assertNotEquals("earth", sites.getConverter().toString("earth"));
            sites.setValue("mars");
            assertEquals(2, list.getItems().size());
            var search = (TextField) view.getRoot().lookup("#industry-search"); search.setText("factory-199");
            assertEquals(1, list.getItems().size());
            assertNotNull(view.getRoot().lookup("#industry-production-group-details"));
            view.updateData(state.withTurn(1));
            view.getRoot().applyCss(); view.getRoot().layout();
            @SuppressWarnings("unchecked") var refreshed = (ListView<Object>) view.getRoot().lookup("#industry-factory-list");
            assertEquals(1, refreshed.getItems().size());
            assertEquals("factory-199", ((TextField) view.getRoot().lookup("#industry-search")).getText());
            assertNotNull(view.getRoot().lookup("#industry-add-production-line"));
            assertEquals(4, ((VBox) view.getRoot().lookup("#industry-production-group-details")).getChildren().size());
            assertEquals(facilities, state.industrialFacilities());
        });
    }
    @Test void factoryGroupShowsIndependentSizedLinesAndCanAddAnotherWithoutUpgradingExistingLines() throws Exception {
        var first = factory("level-1-large", "earth", "owner");
        var second = resized(factory("level-1-small", "earth", "owner"), 3);
        var state = world().withIndustrialFacilities(List.of(first, second));
        fx(() -> {
            var view = new IndustryView(null); view.initializeAfterConstruction(); view.setPlayerEmpireId("owner");
            view.updateData(state); view.show(); new javafx.scene.Scene(view.getRoot(), 920, 700);
            view.getRoot().applyCss(); view.getRoot().layout();
            @SuppressWarnings("unchecked") var list = (ListView<Object>) view.getRoot().lookup("#industry-factory-list");
            assertEquals(1, list.getItems().size());
            assertTrue(list.lookupAll(".list-cell").stream().filter(ListCell.class::isInstance)
                    .map(node -> ((ListCell<?>) node).getText()).filter(Objects::nonNull)
                    .anyMatch(text -> text.contains("Level 1, size 1: 22% capacity")
                            && text.contains("line ×1")
                            && text.contains("Level 1, size 3: 78% capacity")
                            && text.contains("line ×1")));
            @SuppressWarnings("unchecked") var lines = (ComboBox<IndustrialFacility>) view.getRoot().lookup("#industry-production-line-selector");
            assertEquals(2, lines.getItems().size());
            lines.setValue(second);
            var detail = (VBox) view.getRoot().lookup("#industry-selected-production-line");
            assertEquals("level-1-small", ((VBox) detail.getChildren().get(1)).getUserData());
            view.updateData(state.withTurn(1)); view.getRoot().applyCss(); view.getRoot().layout();
            @SuppressWarnings("unchecked") var refreshedLines = (ComboBox<IndustrialFacility>) view.getRoot().lookup("#industry-production-line-selector");
            assertEquals("level-1-small", refreshedLines.getValue().id(), "line selection should survive daily refresh");
            var add = (Button) view.getRoot().lookup("#industry-add-production-line"); add.fire();
            assertEquals(1, ((TabPane) view.getRoot().lookup("#industry-tabs")).getSelectionModel().getSelectedIndex());
        });
    }
    @Test void addingACorporateProductionLineKeepsTheCorporationAsOwnerAndFundingSource() throws Exception {
        var facility = factory("company-steel", "earth", "company");
        var state = world().withIndustrialFacilities(List.of(facility));
        assertTrue(FactoryBuildBrowser.controlledSite(state, "company", "earth"));
        assertFalse(FactoryBuildBrowser.controlledSite(state, "unknown-owner", "earth"));
        fx(() -> {
            var view = new IndustryView(null); view.initializeAfterConstruction(); view.setPlayerEmpireId("owner");
            view.updateData(state); view.show(); new javafx.scene.Scene(view.getRoot(), 920, 700);
            view.getRoot().applyCss(); view.getRoot().layout();
            @SuppressWarnings("unchecked") var list = (ListView<Object>) view.getRoot().lookup("#industry-factory-list");
            assertEquals(1, list.getItems().size());
            assertTrue(((Label) ((VBox) view.getRoot().lookup("#industry-production-group-details")).getChildren().getFirst())
                    .getText().contains("Company"));
            ((Button) view.getRoot().lookup("#industry-add-production-line")).fire();
            assertEquals("earth", ((ComboBox<?>) view.getRoot().lookup("#factory-build-site")).getValue());
            assertEquals("Construction owner: Company", ((Label) view.getRoot().lookup("#factory-build-owner")).getText());
        });
    }
    @Test void constructionCatalogDistinguishesResearchAndActualLocalStock() throws Exception {
        var state = world();
        var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
        for (String material : DataModelLoader.loadMaterials().stream().map(Material::id).toList())
            orders.put(material, new MarketOrder(material, 1e12, 0, 1, 0));
        state = state.withCommercialHubs(List.of(hub.withInventory(0,
                orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
        var quote = DevelopedFactory.quote(state, "owner", "earth", "alloy_steel", 1, 1, null);
        assertTrue(quote.valid(), quote.blocker());
        var choices = FactoryBuildBrowser.choices(state, "owner", "earth");
        var steel = choices.stream().filter(c -> c.application().id().equals("alloy_steel")).findFirst().orElseThrow();
        assertTrue(steel.researched(), steel.status()); assertTrue(steel.stocked(), steel.status());
        assertEquals(LocalizationCatalog.text("ui.industry.build.choice.stock_ready"), steel.status());
        var unknown = choices.stream().filter(c -> c.application().id().equals("guided_missile_mfg")).findFirst().orElseThrow();
        assertFalse(unknown.researched()); assertFalse(unknown.stocked());
        var materialCatalog = DataModelLoader.loadMaterials();
        var missingMaterial = quote.materialsKg().keySet().stream().filter(id -> materialCatalog.stream()
                .filter(material -> material.id().equals(id)).anyMatch(material -> material.equipment() == null)).findFirst().orElseThrow();
        var stockedHub = state.commercialHubs().getFirst();
        var dryOrders = new HashMap<>(stockedHub.activeOrders());
        MaterialGradePolicy.qualifyingMaterialIds(missingMaterial, DataModelLoader.loadMaterials()).forEach(dryOrders::remove);
        var dry = state.withCommercialHubs(List.of(stockedHub.withInventory(0,
                dryOrders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), dryOrders)));
        var missing = FactoryBuildBrowser.choices(dry, "owner", "earth").stream().filter(c -> c.application().id().equals("alloy_steel")).findFirst().orElseThrow();
        assertTrue(missing.researched()); assertFalse(missing.stocked());
        assertEquals(LocalizationCatalog.text("ui.industry.build.choice.materials_needed"), missing.status());
    }
    @Test void factoryQuoteBlockersUseLocalizedTypedReasonsAndParameters() {
        var equipment = new DevelopedFactory.BlockerData(DevelopedFactory.BlockerCode.EQUIPMENT_MISSING,
                "metalworking", 2, 1234.5);
        var quote = new DevelopedFactory.Quote("legacy diagnostic", Map.of(), null, 0, equipment);
        assertEquals(LocalizationCatalog.format("ui.industry.build.blocker.equipment_missing", "metalworking", 2, "1,234.50"),
                FactoryQuoteBlockerDisplay.text(quote));
        assertEquals(LocalizationCatalog.text("ui.industry.equipment.type.unknown"),
                EquipmentTypeDisplayNames.name("FUTURE_INTERNAL_TYPE"));
        var site = new DevelopedFactory.Quote("legacy diagnostic", Map.of(), null, 0,
                new DevelopedFactory.BlockerData(DevelopedFactory.BlockerCode.SITE_UNAVAILABLE, "", 0, 0));
        assertEquals(LocalizationCatalog.text("ui.industry.build.blocker.site_unavailable"), FactoryQuoteBlockerDisplay.text(site));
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
            @SuppressWarnings("unchecked") var scope = (ComboBox<String>) panel.get().lookup("#factory-build-filter"); scope.setValue("all");
            assertEquals(LocalizationCatalog.text("ui.industry.build.filter.all"), scope.getConverter().toString(scope.getValue()));
            assertEquals("all", selection.filter);
            @SuppressWarnings("unchecked") var type = (ComboBox<String>) panel.get().lookup("#factory-build-type");
            assertEquals("all", type.getValue());
            assertEquals(LocalizationCatalog.text("ui.industry.facility_type.all"), type.getConverter().toString(type.getValue()));
            assertEquals(LocalizationCatalog.text("ui.industry.facility_type.factory"), type.getConverter().toString("factory"));
            ((TextField) panel.get().lookup("#factory-build-search")).setText("guided_missile_mfg");
            assertEquals(1, list.getItems().size()); assertFalse(list.getItems().getFirst().researched());
            assertEquals("guided_missile_mfg", selection.application);
        });
    }
    @Test void specificationsShowSizeBasedBillsAndOnlyAdditionalExpansionMachinery() throws Exception {
        var state = world(); var facility = factory("steel", "earth", "owner"); state = state.withIndustrialFacilities(List.of(facility));
        var app = DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream()).filter(a -> a.id().equals("alloy_steel")).findFirst().orElseThrow();
        String text = String.join("\n", FactorySpecificationCard.describe(state, "owner", "earth", app, 1, 2, "steel"));
        assertTrue(text.contains("Size 2")); assertTrue(text.contains("1.90×")); assertTrue(text.contains("Additional expansion requirements"));
        assertTrue(text.contains("metalworking equipment, level 0+: 13,500,000.00"));
        assertTrue(text.contains("kWh per batch"));
        assertTrue(text.contains("Shared local construction crew: 1,000 Industrial worker"));
        assertTrue(text.contains("Reusable construction-team equipment: 100,000.00 kg Bootstrap metalworking tools"));
        assertEquals(1, DevelopedFactory.installation(facility).size());
    }
    private IndustrialFacility factory(String id, String site, String owner) {
        return ScenarioFactoryAssets.commission(new IndustrialFacility(id, site, "alloy_steel", owner, IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0));
    }
    private IndustrialFacility resized(IndustrialFacility facility, int size) {
        var old = DevelopedFactory.installation(facility);
        var installation = new FactoryInstallation(old.sophistication(), size, old.machinery(), old.retiredMachinery(),
                old.embodiedMaterialsKg(), old.constructionRecoveryOutputsKgPerInputKg(),
                old.constructionRecoveryResidualKgPerInputKg(), old.installedMaterialGradeMassKg(),
                old.installedMaterialSourcesKg(), old.constructionMaterialReceipts());
        return new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(), facility.ownerEntityId(),
                facility.ownershipType(), facility.tier(), facility.allocatedWorkers(), facility.workerProfessionId(),
                facility.isUndergoingExpansion(), facility.expansionProgress(), facility.productionEquipment().withInstallation(installation));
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
