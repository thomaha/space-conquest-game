package com.spaceconquest.frontend;

import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class DevelopedFactoryCardTest {
    private static TechnicalApplication application;
    @BeforeAll static void start() throws Exception {
        application = DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream())
                .filter(a -> a.id().equals("machine_tool_manufacturing")).findFirst().orElseThrow();
        var ready = new CountDownLatch(1);
        try { Platform.startup(ready::countDown); } catch (IllegalStateException running) { ready.countDown(); }
        assertTrue(ready.await(5, TimeUnit.SECONDS));
    }
    @Test void factoryApplicationsExposeTheirDefinedGenerationsAndSizesWithoutFactorySpecificControls() throws Exception {
        var apps = DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream())
                .filter(a -> a.development() != null && a.development().generations().stream().anyMatch(DevelopmentDefinition.Generation::facility)).toList();
        var state = GameState.builder().build(); var commands = new ArrayList<GameCommand>();
        fx(() -> {
            var box = new VBox(); DevelopedFactoryCard.render(box, state, "owner", () -> state, commands::add, apps);
            @SuppressWarnings("unchecked") var selector = (ComboBox<String>) box.lookup("#factory-generation-application");
            @SuppressWarnings("unchecked") var level = (ComboBox<Integer>) box.lookup("#factory-generation-level");
            @SuppressWarnings("unchecked") var size = (ComboBox<Integer>) box.lookup("#factory-generation-size");
            for (String app : List.of("pyro_iron_smelting", "alloy_steel", "copper_refining", "aluminum_refining", "silicon_refining",
                    "mining_outpost", "copper_ore_mining", "aluminum_ore_mining", "silicates_mining", "carbon_mining",
                    "nitrates_mining", "phosphates_mining", "potash_mining",
                    "rare_earth_fluorides_mining", "rare_earth_refining", "consumer_goods_mfg", "luxury_goods_mfg",
                    "hydrocarbons_mining", "rp1_refining", "hydrogen_liquefaction", "oxygen_liquefaction",
                    "uranium_refining", "thorium_refining", "water_isotope_separation",
                    "methane_ice_extraction", "methane_liquefaction", "carbon_monoxide_methanol_synthesis",
                    "uranium_ore_mining", "thorium_ore_mining",
                    "solar_power", "combustion_power", "coke_oven_gas_power", "nuclear_power_app", "hydropower", "wind_power", "thermoelectric_power",
                    "fusion_power_app", "antimatter_power_app", "water_ice_mining", "surface_water_treatment", "ice_water_treatment", "water_electrolysis",
                    "industrial_soil_cultivation", "industrial_biomass_cultivation", "hydroponic_growth_arrays", "automated_biosphere_macro_farms", "food_processing", "biomass_processing")) {
                assertTrue(selector.getItems().contains(app)); selector.setValue(app);
                var application = apps.stream().filter(candidate -> candidate.id().equals(app)).findFirst().orElseThrow();
                var generations = application.development().generations().stream()
                        .filter(DevelopmentDefinition.Generation::facility)
                        .sorted(Comparator.comparingInt(DevelopmentDefinition.Generation::level)).toList();
                assertEquals(generations.stream().map(DevelopmentDefinition.Generation::level).toList(), level.getItems());
                var selectedGeneration = generations.stream().filter(generation -> generation.level() == level.getValue())
                        .findFirst().orElseThrow();
                assertEquals(selectedGeneration.sizes().keySet().stream().sorted().toList(), size.getItems());
            }
            assertTrue(commands.isEmpty());
        });
    }

    @Test void factorySpecificationUsesLocalizedLabelsAndExternalNames() throws Exception {
        var app = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(candidate -> candidate.id().equals("machine_tool_manufacturing")).findFirst().orElseThrow();
        var rows = FactorySpecificationCard.describe(GameState.builder().build(), "owner", null, app, 1, 1,
                DevelopedFactoryCard.NEW_FACILITY);
        assertTrue(rows.stream().anyMatch(row -> row.startsWith("Reference crew:")));
        assertTrue(rows.stream().anyMatch(row -> row.startsWith("Construction work:")));
        assertTrue(rows.stream().noneMatch(row -> row.contains("⟦")));
    }

    @Test void maintenanceEstimateUsesTheQuotedLineBillAndCurrentSiteMarketPrices() {
        var installation = new FactoryInstallation(1, 1,
                List.of(new FactoryInstallation.Machine("metalworking_tools_l0", "MACHINING", 0, 100)),
                List.of(), Map.of("steel", 900.0), Map.of(), Map.of(), Map.of(), Map.of(), List.of());
        var equipment = new ProductionEquipment("preview-line", "PROCESSING", 100, 10,
                "industrial_worker", 0, 1, 1, installation);
        var cheapOrders = Map.of("steel", new MarketOrder("steel", 1_000, 0, 2, 0),
                "metalworking_tools_l0", new MarketOrder("metalworking_tools_l0", 1_000, 0, 5, 0));
        var cheapHub = new CommercialHub("earth-market", "earth", 0, 10_000, 1_000, 10, cheapOrders);
        var state = GameState.builder().commercialHubs(List.of(cheapHub)).build();
        var estimate = DevelopedFactoryCard.estimatedDailyMaintenanceCredits(state, "owner", "earth", "alloy_steel",
                DevelopedFactoryCard.NEW_FACILITY, equipment);
        var preview = new IndustrialFacility("expected-maintenance", "earth", "alloy_steel", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 0, "industrial_worker", false, 0, equipment);
        assertEquals(FacilityMaintenancePolicy.dailyMaterialCostCredits(state, preview, cheapHub), estimate, 1e-9);

        var expensiveOrders = Map.of("steel", new MarketOrder("steel", 1_000, 0, 4, 0),
                "metalworking_tools_l0", new MarketOrder("metalworking_tools_l0", 1_000, 0, 10, 0));
        var expensiveHub = new CommercialHub("earth-market", "earth", 0, 10_000, 1_000, 10, expensiveOrders);
        var expensiveState = state.withCommercialHubs(List.of(expensiveHub));
        assertTrue(DevelopedFactoryCard.estimatedDailyMaintenanceCredits(expensiveState, "owner", "earth", "alloy_steel",
                DevelopedFactoryCard.NEW_FACILITY, equipment) > estimate);
    }

    private void fx(Runnable action) throws Exception {
        var done = new CompletableFuture<Void>();
        Platform.runLater(() -> { try { action.run(); done.complete(null); } catch (Throwable failure) { done.completeExceptionally(failure); } });
        done.get(10, TimeUnit.SECONDS);
    }
    @Test void bootstrapPreviewQueuesACommandWithoutChangingTheSnapshotAndResearchCarriesItsGeneration() throws Exception {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e6, 0, List.of("sol"), List.of(), Map.of(),
                List.of("industrial_production"), List.of());
        var state = GameState.builder().empires(List.of(owner)).solarSystems(DataModelLoader.loadSolarSystems())
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 10000, 2000, 10,
                        Map.of("steel", new MarketOrder("steel", 1000, 0, 1, 0), "refined_copper", new MarketOrder("refined_copper", 1000, 0, 1, 0))))).build();
        var current = new AtomicReference<>(state); var box = new AtomicReference<VBox>(); var submitted = new ArrayList<GameCommand>();
        var ready = new CompletableFuture<Void>();
        fx(() -> {
            box.set(new VBox()); DevelopedFactoryCard.render(box.get(), state, "owner", current::get, submitted::add, List.of(application));
            var build = (Button) box.get().lookup("#factory-generation-build");
            assertTrue(build.isDisabled());
            assertTrue(((Button) box.get().lookup("#factory-generation-research")).isDisabled());
            build.disabledProperty().addListener((o, a, b) -> { if (!b) ready.complete(null); });
            ((Button) box.get().lookup("#factory-generation-preview")).fire();
        });
        ready.get(10, TimeUnit.SECONDS);
        fx(() -> {
            var feedback = (Label) box.get().lookup("#factory-generation-feedback");
            assertTrue(feedback.getText().contains("Estimated daily line maintenance at current local prices:"));
            ((Button) box.get().lookup("#factory-generation-build")).fire();
            assertEquals(1, submitted.size());
            var command = assertInstanceOf(BuildDevelopedFactoryCommand.class, submitted.getFirst());
            assertEquals(0, command.sophistication()); assertEquals(1, command.size());
            assertTrue(state.industrialFacilities().isEmpty());
            @SuppressWarnings("unchecked") var level = (ComboBox<Integer>) box.get().lookup("#factory-generation-level");
            level.setValue(1);
            @SuppressWarnings("unchecked") var size = (ComboBox<Integer>) box.get().lookup("#factory-generation-size");
            assertEquals(java.util.stream.IntStream.rangeClosed(1, 10).boxed().toList(), size.getItems());
            size.setValue(2);
            assertTrue(((Button) box.get().lookup("#factory-generation-build")).isDisabled());
            ((Button) box.get().lookup("#factory-generation-research")).fire();
            var research = assertInstanceOf(StartResearchCommand.class, submitted.getLast());
            assertEquals(new ResearchGeneration(1, false), research.generation());
            ((Button) box.get().lookup("#factory-generation-procure")).fire();
            var procurement = assertInstanceOf(RequestFactoryEquipmentStockCommand.class, submitted.getLast());
            assertEquals(1, procurement.sophistication());
            assertEquals(2, procurement.size());
            current.set(state.withTurn(1));
            ((Button) box.get().lookup("#factory-generation-research")).fire();
            assertEquals(3, submitted.size(), "A stale panel cannot submit an action");
        });
    }

    @Test void selectedBodyFactoryCanBeQuotedAndQueuedForDecommissioning() throws Exception {
        var factoryApp = DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream())
                .filter(a -> a.id().equals("uranium_groundwater_extraction")).findFirst().orElseThrow();
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0, List.of(), List.of(), Map.of(), List.of(), List.of());
        var installation = new FactoryInstallation(1, 1, List.of(), List.of(), Map.of("steel", 100.0),
                Map.of("steel", Map.of("steel_scrap", 1.0)), Map.of("steel", 0.0));
        var equipment = new ProductionEquipment("factory-line", "PROCESSING", 100, 10, "industrial_worker", 0, 1, 1, installation);
        var facility = new IndustrialFacility("factory", "earth", factoryApp.id(), "owner", IndustrialFacility.PUBLIC_STATE,
                1, 10, "industrial_worker", false, 0, equipment);
        var order = new MarketOrder("steel_scrap", 0, 1000, 1, 0);
        var hub = new CommercialHub("hub", "earth", 0, 1000, 0, 10, Map.of("steel_scrap", order));
        var state = GameState.builder().empires(List.of(owner)).industrialFacilities(List.of(facility)).commercialHubs(List.of(hub))
                .marketAccounts(List.of(new MarketAccount("hub", 1000))).build();
        assertTrue(IndustrialFacilityDisplayNames.name(state, "factory").contains("Uranium-bearing fluid extraction"));
        assertFalse(IndustrialFacilityDisplayNames.name(state, "factory").contains("[factory]"));
        var current = new AtomicReference<>(state); var box = new AtomicReference<VBox>(); var submitted = new ArrayList<GameCommand>();
        var ready = new CompletableFuture<Void>();
        fx(() -> {
            box.set(new VBox()); DevelopedFactoryCard.render(box.get(), state, "owner", current::get, submitted::add, List.of(factoryApp));
            @SuppressWarnings("unchecked") var target = (ComboBox<String>) box.get().lookup("#factory-decommission-target");
            assertEquals(List.of("factory"), target.getItems());
            assertTrue(target.getConverter().toString("factory").contains("Uranium-bearing fluid extraction"));
            assertFalse(target.getConverter().toString("factory").contains("factory"));
            var queue = (Button) box.get().lookup("#factory-decommission-queue");
            assertTrue(queue.isDisabled()); queue.disabledProperty().addListener((o, a, disabled) -> { if (!disabled) ready.complete(null); });
            ((Button) box.get().lookup("#factory-decommission-preview")).fire();
        });
        ready.get(10, TimeUnit.SECONDS);
        fx(() -> {
            ((Button) box.get().lookup("#factory-decommission-queue")).fire();
            assertInstanceOf(DecommissionDevelopedFactoryCommand.class, submitted.getFirst());
            assertEquals("factory", ((DecommissionDevelopedFactoryCommand) submitted.getFirst()).facilityId());
            assertEquals(1, state.industrialFacilities().size(), "The view only stages the action");
            current.set(state.withTurn(1));
            ((Button) box.get().lookup("#factory-decommission-preview")).fire();
            assertEquals(1, submitted.size(), "A stale panel cannot stage another action");
        });
    }
}
