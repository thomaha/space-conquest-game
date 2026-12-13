package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.ship.*;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Spinner;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class AsteroidMiningBaseCardTest {
    @BeforeAll static void start() throws Exception {
        var ready = new CompletableFuture<Void>();
        try { Platform.startup(() -> ready.complete(null)); }
        catch (IllegalStateException running) { ready.complete(null); }
        ready.get(5, TimeUnit.SECONDS);
    }
    private void fx(Runnable action) throws Exception {
        var done = new CompletableFuture<Void>();
        Platform.runLater(() -> { try { action.run(); done.complete(null); } catch (Throwable failure) { done.completeExceptionally(failure); } });
        done.get(10, TimeUnit.SECONDS);
    }

    @Test void beltCardQueuesAssayedUnloadingAndLoadingWithoutChangingItsSnapshot() throws Exception {
        var initialState = beltWorld(false);
        var controller = new HumanController();
        var current = new AtomicReference<>(initialState);
        var feedback = new Label();
        fx(() -> {
            var card = AsteroidMiningBaseCard.create(initialState, initialState.fleets().getFirst(), "owner", current::get, controller, feedback);
            assertNotNull(card);
            assertNotNull(card.lookup("#asteroid-base-empty"));
            assertNotNull(card.lookup("#asteroid-base-mining-heading"));
            assertNotNull(card.lookup("#asteroid-base-no-miner"));
            ((Button) card.lookup("#asteroid-base-unload")).fire();
            assertEquals(1, controller.getCommandQueue().size());
            assertEquals(0, initialState.asteroidMiningBases().getFirst().storedKg());
        });
        var state = controller.getCommandQueue().drainAndExecute(initialState);
        assertEquals(1, state.asteroidMiningBases().getFirst().storedKg(), 1e-9);
        current.set(state);
        var loadedState = state;
        fx(() -> {
            var card = AsteroidMiningBaseCard.create(loadedState, loadedState.fleets().getFirst(), "owner", current::get, controller, feedback);
            ((Button) card.lookup("#asteroid-base-load")).fire();
            assertEquals(1, controller.getCommandQueue().size());
            assertEquals(1, loadedState.asteroidMiningBases().getFirst().storedKg(), 1e-9);
        });
        state = controller.getCommandQueue().drainAndExecute(state);
        assertEquals(0, state.asteroidMiningBases().getFirst().storedKg(), 1e-9);
        assertEquals(1000, state.fleets().getFirst().ships().getFirst().oreInventory().massKg("nickel_ore"), 1e-9);
    }

    @Test void genericMiningStationSummaryShowsItsCivilianHangarAndFuelCapacity() throws Exception {
        var initial = beltWorld(false);
        var blueprint = ShipyardTechnology.stationBlueprint("asteroid_mining_station");
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station", "Mining station",
                "belt-system", "belt", "owner", "PUBLIC_STATE", blueprint.occupiedSlots(), blueprint.modules(),
                Map.of(), 0, 0, 0, 0, 100, 100, "steel", 0, true);
        var state = initial.toBuilder().asteroidMiningBases(List.of()).orbitalStations(List.of(station)).build();
        fx(() -> {
            var card = AsteroidMiningBaseCard.create(state, state.fleets().getFirst(), "owner",
                    () -> state, new HumanController(), new Label());
            var services = (Label) card.lookup("#asteroid-base-station-services");
            assertNotNull(services);
            assertTrue(services.getText().contains(LocalizationCatalog.text("ui.common.installed")));
            assertTrue(services.getText().contains(String.format(java.util.Locale.getDefault(), "%,.0f",
                    station.fuelStorageCapacityKg())));
        });
    }

    @SuppressWarnings("unchecked")
    @Test void beltCardQueuesRefuelingFromStoredBasePropellant() throws Exception {
        var initialState = fuelBeltWorld();
        var controller = new HumanController();
        var feedback = new Label();
        fx(() -> {
            var card = AsteroidMiningBaseCard.create(initialState, initialState.fleets().getFirst(), "owner",
                    () -> initialState, controller, feedback);
            var quantity = (Spinner<Double>) card.lookup("#asteroid-base-refuel-quantity");
            assertEquals(1000.0, ((javafx.scene.control.SpinnerValueFactory.DoubleSpinnerValueFactory)
                    quantity.getValueFactory()).getMax(), 1e-9);
            quantity.getValueFactory().setValue(1000.0);
            assertEquals(1000.0, quantity.getValue(), 1e-9);
            assertFalse(((Button) card.lookup("#asteroid-base-refuel")).isDisabled());
            ((Button) card.lookup("#asteroid-base-refuel")).fire();
            assertEquals(1, controller.getCommandQueue().size());
            assertEquals(0, initialState.fleets().getFirst().ships().getFirst().currentFuelKg());
        });
        var state = controller.getCommandQueue().drainAndExecute(initialState);
        assertEquals(1000, state.fleets().getFirst().ships().getFirst().currentFuelKg(), 1e-9);
        assertEquals(0, state.asteroidMiningBases().getFirst().storedFuelKg(), 1e-9);
    }

    @Test void constructionControlRequiresResearchAndQueuesBeforeAllMaterialsArrive() throws Exception {
        var state = beltWorld(true);
        var beforeResearch = state;
        var controller = new HumanController();
        var feedback = new Label();
        fx(() -> {
            var card = AsteroidMiningBaseCard.create(beforeResearch, beforeResearch.fleets().getFirst(), "owner",
                    () -> beforeResearch, controller, feedback);
            assertNotNull(card.lookup("#asteroid-base-research-required"));
        });

        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0, List.of("belt-system"),
                List.of(), Map.of(), List.of("space_mining", "rocketry", "space_stations", "orbital_station_assembly", "robotics",
                "asteroid_belt_logistics",
                com.spaceconquest.engine.technology.AsteroidMiningBaseCatalog.APPLICATION_ID,
                com.spaceconquest.engine.ship.ShipyardTechnology.REUSABLE_ORBITAL_CONSTRUCTION_APPLICATION), List.of());
        state = state.withEmpires(List.of(owner));
        var researched = state;
        fx(() -> {
            var card = AsteroidMiningBaseCard.create(researched, researched.fleets().getFirst(), "owner",
                    () -> researched, controller, feedback);
            var build = (Button) card.lookup("#asteroid-base-build");
            @SuppressWarnings("rawtypes") var order = (ComboBox) card.lookup("#asteroid-base-constructor-order");
            assertTrue(((Label) card.lookup("#asteroid-base-constructor-requirement"))
                    .getText().contains("ready"));
            assertNull(card.lookup("#asteroid-base-no-builder"));
            order.getSelectionModel().select(1);
            assertFalse(build.isDisabled());
            build.fire();
            assertEquals(1, controller.getCommandQueue().size());
            assertFalse(feedback.getText().isBlank());
        });
        assertTrue(state.constructionProjects().isEmpty());
        state = controller.getCommandQueue().drainAndExecute(state);
        assertEquals(1, state.constructionProjects().size());
        assertEquals(com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject
                        .ConstructorDeliveryOrder.UNLOAD_ALL_AND_RELEASE,
                state.constructionProjects().getFirst().constructorDeliveryOrder());
        assertEquals(ShipyardTechnology.reusableConstructionModuleMassKg(),
                state.fleets().getFirst().ships().getFirst().storedCargoKg()
                        .get(ShipyardTechnology.reusableConstructionModuleId()));
    }

    @Test void recoveredConstructionStockCanBeLoadedForTransport() throws Exception {
        var initial = beltWorld(false);
        var base = initial.asteroidMiningBases().getFirst().addStoredMaterials(Map.of("refined_iron", 200.0));
        var state = initial.toBuilder().asteroidMiningBases(List.of(base)).build();
        var controller = new HumanController();
        fx(() -> {
            var card = AsteroidMiningBaseCard.create(state, state.fleets().getFirst(), "owner",
                    () -> state, controller, new Label());
            @SuppressWarnings("unchecked") var materials = (ComboBox<String>) card.lookup("#asteroid-base-transfer-material");
            @SuppressWarnings("unchecked") var quantity = (Spinner<Double>) card.lookup("#asteroid-base-load-quantity");
            materials.setValue("refined_iron");
            quantity.getValueFactory().setValue(50.0);
            ((Button) card.lookup("#asteroid-base-load")).fire();
            assertEquals(1, controller.getCommandQueue().size());
        });
        var moved = controller.getCommandQueue().drainAndExecute(state);
        assertEquals(150.0, moved.asteroidMiningBases().getFirst().storedMaterialKg("refined_iron"), 1e-9);
        assertEquals(50.0, moved.fleets().getFirst().ships().getFirst().storedCargoKg().get("refined_iron"), 1e-9);
        assertEquals(1000.0, moved.fleets().getFirst().ships().getFirst().oreInventory().massKg("nickel_ore"), 1e-9);
        assertEquals(0.0, moved.fleets().getFirst().ships().getFirst().oreInventory().massKg("refined_iron"), 1e-9);
    }

    @Test void constructionPickerIncludesIndependentConstructorAtTheBelt() throws Exception {
        var initial = beltWorld(true);
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0,
                List.of("belt-system"), List.of(), Map.of(), List.of("space_mining", "rocketry", "space_stations",
                "orbital_station_assembly", "robotics", "asteroid_belt_logistics",
                com.spaceconquest.engine.technology.AsteroidMiningBaseCatalog.APPLICATION_ID,
                ShipyardTechnology.REUSABLE_ORBITAL_CONSTRUCTION_APPLICATION), List.of());
        var ship = new ShipInstance("solo-builder", "design", "owner", 100, 0, 0,
                Map.of(ShipyardTechnology.reusableConstructionModuleId(),
                        ShipyardTechnology.reusableConstructionModuleMassKg()));
        var independent = new IndependentShip(ship, "belt-system", 0, 0,
                FleetLocation.at(FleetLocation.Site.deepSpace("belt")), null);
        var state = initial.withEmpires(List.of(owner)).withIndependentShips(List.of(independent));
        var controller = new HumanController();
        fx(() -> {
            var card = AsteroidMiningBaseCard.create(state, state.fleets().getFirst(), "owner",
                    () -> state, controller, new Label());
            @SuppressWarnings("rawtypes") var builders = (ComboBox) card.lookup("#asteroid-base-builder");
            assertEquals(2, builders.getItems().size());
            builders.getSelectionModel().select(1);
            ((Button) card.lookup("#asteroid-base-build")).fire();
            assertEquals(1, controller.getCommandQueue().size());
        });
        var queued = controller.getCommandQueue().drainAndExecute(state);
        assertEquals("solo-builder", queued.constructionProjects().getFirst().constructionShipId());
    }

    @Test void constructionStatusListsRemainingMaterialByType() throws Exception {
        var initial = beltWorld(true);
        var capability = com.spaceconquest.engine.technology.AsteroidMiningBaseCatalog.capability();
        var requirement = capability.constructionMaterialsKg().entrySet().iterator().next();
        var consumed = Map.of(requirement.getKey(), requirement.getValue() / 2.0);
        var project = new com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject(
                "progress-project", "builder", "belt-system", "belt",
                com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject.TYPE_ORBITAL_STATION,
                2, capability.constructionWork(), "owner", capability.constructionMaterialsKg(), consumed,
                "Outer depot", "PRIVATE", null, null, 0, null, 0, 0, false, null, "asteroid_mining_station");
        var state = initial.withConstructionProjects(List.of(project));
        fx(() -> {
            var card = AsteroidMiningBaseCard.create(state, state.fleets().getFirst(), "owner",
                    () -> state, new HumanController(), new Label());
            var remaining = card.lookup("#asteroid-base-construction-remaining-"
                    + requirement.getKey().replaceAll("[^A-Za-z0-9_-]", "_"));
            assertNotNull(remaining);
            assertTrue(((Label) remaining).getText().contains(
                    MaterialDisplayNames.name(requirement.getKey())));
            assertTrue(((Label) remaining).getText().contains(
                    String.format(java.util.Locale.ROOT, "%,.0f kg", requirement.getValue() / 2.0)));
        });
    }

    @Test void constructionPanelRecognizesOneShotConstructorAsAvailable() throws Exception {
        var initial = beltWorld(true);
        var builderFleet = initial.fleets().getFirst();
        var builder = builderFleet.ships().getFirst();
        var cargo = new java.util.HashMap<>(builder.storedCargoKg());
        cargo.remove(ShipyardTechnology.reusableConstructionModuleId());
        var oneShot = ShipyardTechnology.yard(ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
        String packageId = oneShot.materialsKg().keySet().iterator().next();
        double packageMass = oneShot.materialsKg().get(packageId);
        cargo.put(packageId, packageMass);
        var withoutModule = builderFleet.withShips(List.of(builder.withCargo(cargo)));
        var state = initial.withFleets(List.of(withoutModule)).withEmpires(List.of(new Empire("owner", "Owner",
                "human", "Individualist", 0, 0, List.of("belt-system"), List.of(), Map.of(), List.of(
                "space_mining", "rocketry", "space_stations", "orbital_station_assembly", "robotics", "asteroid_belt_logistics",
                com.spaceconquest.engine.technology.AsteroidMiningBaseCatalog.APPLICATION_ID), List.of())));
        var controller = new HumanController();
        fx(() -> {
            var card = AsteroidMiningBaseCard.create(state, state.fleets().getFirst(), "owner",
                    () -> state, controller, new Label());
            assertTrue(((Label) card.lookup("#asteroid-base-constructor-requirement"))
                    .getText().contains("ready"));
            assertTrue(((Label) card.lookup("#asteroid-base-requirement-" + packageId))
                    .getText().contains(String.format(java.util.Locale.ROOT, "%,.0f / %,.0f kg", packageMass, packageMass)));
            var build = (Button) card.lookup("#asteroid-base-build");
            assertFalse(build.isDisabled());
            build.fire();
            assertEquals(1, controller.getCommandQueue().size());
        });
        var queued = controller.getCommandQueue().drainAndExecute(state);
        assertTrue(queued.constructionProjects().getFirst().requiredMaterialsKg().containsKey(packageId));
    }

    @Test void completedConstructorBacklogShowsStoredUsableRecyclableAndAssayedMass() throws Exception {
        var initial = beltWorld(false);
        var ore = new OreInventory(List.of(new OreLot("nickel_ore", "belt-vein", 12,
                new OreAssay(Map.of("Ni", 80.0, "Fe", 20.0)))));
        var project = new com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject("backlog",
                "", "belt-system", "belt", com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject
                .TYPE_ORBITAL_STATION, 1, 1, "owner", Map.of(), Map.of(), "Mining base", "PRIVATE",
                null, null, 0, "steel", 0, 0, true, null, "asteroid_mining_station").withDeliveryState(true,
                Map.of("steel", 100.0, "nickel_ore", 12.0), Map.of("steel_scrap", 200.0), ore);
        var state = initial.withConstructionProjects(List.of(project));
        var controller = new HumanController();
        fx(() -> {
            var card = AsteroidMiningBaseCard.create(state, state.fleets().getFirst(), "owner",
                    () -> state, controller, new Label());
            assertEquals("Constructor stock waiting for storage",
                    ((Label) card.lookup("#construction-backlog-heading")).getText());
            assertTrue(((Label) card.lookup("#construction-backlog-usable")).getText().contains("112 kg"));
            assertTrue(((Label) card.lookup("#construction-backlog-recyclable")).getText().contains("200 kg"));
            assertTrue(((Label) card.lookup("#construction-backlog-assayed-ore")).getText().contains("12 kg"));
              assertTrue(((Label) card.lookup("#construction-backlog-transfer-capacity")).getText()
                      .contains("Selected material available: 12 kg"));
              assertTrue(((Label) card.lookup("#construction-backlog-transfer-capacity")).getText()
                      .contains("Selected ship cargo space free:"));
              @SuppressWarnings("unchecked") var quantity = (javafx.scene.control.Spinner<Double>)
                      card.lookup("#construction-backlog-quantity");
              assertEquals(12.0, ((javafx.scene.control.SpinnerValueFactory.DoubleSpinnerValueFactory)
                      quantity.getValueFactory()).getMax(), 1e-9);
            var load = (Button) card.lookup("#construction-backlog-load");
            assertFalse(load.isDisabled());
            load.fire();
            assertEquals(1, controller.getCommandQueue().size());
        });
    }

    @Test void baseStorageTransferCanSelectIndependentShipCargo() throws Exception {
        var initial = beltWorld(false);
        var independentShip = new ShipInstance("solo-freighter", "design", "owner", 100, 0, 0,
                Map.of("steel_scrap", 30.0));
        var independent = new IndependentShip(independentShip, "belt-system", 0, 0,
                FleetLocation.at(FleetLocation.Site.deepSpace("belt")), null);
        var state = initial.withIndependentShips(List.of(independent));
        var controller = new HumanController();
        fx(() -> {
            var card = AsteroidMiningBaseCard.create(state, state.fleets().getFirst(), "owner",
                    () -> state, controller, new Label());
            @SuppressWarnings("unchecked") var ships = (ComboBox<Object>) card.lookup("#asteroid-base-transfer-ship");
            assertEquals(2, ships.getItems().size());
            ships.getSelectionModel().select(1);
            @SuppressWarnings("unchecked") var amount = (Spinner<Double>)
                    card.lookup("#asteroid-base-unload-quantity");
            assertEquals(30.0, ((javafx.scene.control.SpinnerValueFactory.DoubleSpinnerValueFactory)
                    amount.getValueFactory()).getMax(), 1e-9);
            @SuppressWarnings("unchecked") var materials = (ComboBox<String>)
                    card.lookup("#asteroid-base-transfer-material");
            assertTrue(materials.getItems().contains("steel_scrap"));
            materials.getSelectionModel().select("steel_scrap");
            var unload = (Button) card.lookup("#asteroid-base-unload");
            assertFalse(unload.isDisabled());
            unload.fire();
            assertEquals(1, controller.getCommandQueue().size());
        });
    }

    @Test void fleetViewOffersBeltsAsLocalDestinationsAndEmbedsTheLogisticsCard() throws Exception {
        var state = beltWorld(false);
        fx(() -> {
            var view = new FleetManagementView(null);
            view.setPlayerEmpireId("owner");
            view.setHumanController(new HumanController());
            view.initializeAfterConstruction();
            view.updateData(state);
            view.show();
            new javafx.scene.Scene(view.getRoot());
            view.getRoot().applyCss();
            view.getRoot().layout();
            @SuppressWarnings("unchecked") var sites = (ComboBox<FleetLocation.Site>) view.getRoot().lookup("#fleet-local-destination");
            assertTrue(sites.getItems().contains(FleetLocation.Site.deepSpace("belt")));
            assertTrue(sites.getConverter().toString(FleetLocation.Site.deepSpace("belt")).contains("Outer belt"));
            var card = view.getRoot().lookup("#asteroid-base-card");
            assertNotNull(card);
            assertTrue(((VBox) card).getStylesheets().stream().anyMatch(value -> value.contains("accessible-ui.css")));
        });
    }

    @Test void miningOrderShowsTargetServiceFuelReserveAndCargoDiagnostics() throws Exception {
        var initial = beltWorld(false);
        var design = new ShipDesign("design", "Mining ship", "owner", ShipRole.MINING_SHIP, "steel",
                List.of("mod_ship_mining_array"), "steel", 0, 5000, 5000, 100, 0, 1, 0, 0, true, false);
        var originalShip = initial.fleets().getFirst().ships().getFirst();
        var ship = new ShipInstance(originalShip.id(), design.id(), "owner", 100, 0, 42,
                originalShip.storedCargoKg(), 0, "", ShipInstance.MODE_CONSCIOUS, null, null, null,
                originalShip.oreInventory());
        var destination = FleetLocation.Site.deepSpace("service-belt");
        var fleet = initial.fleets().getFirst().withShips(List.of(ship))
                .withLocation(initial.fleets().getFirst().location().depart(destination, 2));
        var hub = new CommercialHub("market", "service-belt", 0, 10_000, 0, 10, Map.of());
        var selectedDecision = new ShipMiningDecision("vein", "nickel_ore", "market", 1_200,
                100, 200, 900, true, "Positive projected return");
        var skippedDecision = new ShipMiningDecision("iron-vein", "iron_ore", "market", 0,
                100, 0, -100, false, "Sale value does not cover miner delivery fuel");
        var order = new ShipMiningOrder("owner", ship.id(), "belt", null, 2, 1000,
                "Returning to mining service point | planned service: commercial hub market", "vein")
                .withEconomicDecisions(selectedDecision, skippedDecision);
        var state = initial.withShipDesigns(List.of(design)).withFleets(List.of(fleet))
                .withCommercialHubs(List.of(hub)).toBuilder()
                .shipMiningState(new ShipMiningState(Map.of(ship.id(), order))).build();
        var feedback = new Label();

        fx(() -> {
            var card = AsteroidMiningBaseCard.create(state, fleet, "owner", () -> state, null, feedback);
            var status = (Label) card.lookup("#asteroid-mining-order-status");
            assertTrue(status.getText().contains("Target: " + MaterialDisplayNames.name("nickel_ore") + " deposit"));
            assertTrue(status.getText().contains("Service destination: "
                    + LocalizationCatalog.format("ui.asteroid_mining.commercial_hub_at",
                    LocalizationCatalog.text("ui.corporations.unknown_headquarters"))));
            assertTrue(status.getText().contains("planned return service: "
                    + LocalizationCatalog.format("ui.asteroid_mining.commercial_hub_at",
                    LocalizationCatalog.text("ui.corporations.unknown_headquarters"))), status.getText());
            assertTrue(status.getText().contains("42 / 100 kg"));
            assertTrue(status.getText().contains("5 kg protected reserve"));
            assertTrue(status.getText().contains("1,000 / 5,000 kg"));
            assertTrue(status.getText().contains("Selected find: " + MaterialDisplayNames.name("nickel_ore") + " deposit via"));
            assertTrue(status.getText().contains("sale 1,200.0 ₵ - miner fuel 100.0 ₵ - freight 200.0 ₵ = net 900.0 ₵"));
            assertTrue(status.getText().contains("Last skipped find: " + MaterialDisplayNames.name("iron_ore") + " deposit via"));
            assertFalse(status.getText().contains("iron-vein"));
            assertFalse(status.getText().contains("nickel_ore"));
        });
    }

    @Test void miningOrderShowsSpecificServiceWaitReasonFromSnapshot() throws Exception {
        var initial = beltWorld(false);
        var design = new ShipDesign("mining-design", "Mining ship", "owner", ShipRole.MINING_SHIP, "steel",
                List.of("mod_ship_mining_array"), "steel", 0, 5000, 5000, 100, 0, 1, 0, 0, true, false);
        var originalFleet = initial.fleets().getFirst();
        var originalShip = originalFleet.ships().getFirst();
        var ship = new ShipInstance(originalShip.id(), design.id(), "owner", 100, 0, 100,
                originalShip.storedCargoKg(), 0, "", ShipInstance.MODE_CONSCIOUS, null, null, null,
                originalShip.oreInventory());
        var fleet = originalFleet.withShips(List.of(ship));
        var order = new ShipMiningOrder("owner", ship.id(), "belt", null, 1, 1000,
                "Waiting: nearest commercial hub storage is full", "vein");
        var state = initial.withShipDesigns(List.of(design)).withFleets(List.of(fleet)).toBuilder()
                .shipMiningState(new ShipMiningState(Map.of(ship.id(), order))).build();
        var feedback = new Label();

        fx(() -> {
            var card = AsteroidMiningBaseCard.create(state, fleet, "owner", () -> state, null, feedback);
            var status = (Label) card.lookup("#asteroid-mining-order-status");
            assertTrue(status.getText().contains("Order: Waiting: Nearest commercial hub storage is full"));
            assertTrue(status.getText().contains("Service status: Nearest commercial hub storage is full"));
        });
    }

    @Test void miningControlsQueueAnyAndSpecificOrdersAndAllowRestartAfterCancellation() throws Exception {
        var initial = miningWorld();
        var controller = new HumanController();
        var feedback = new Label();
        fx(() -> {
            var card = AsteroidMiningBaseCard.create(initial, initial.fleets().getFirst(), "owner",
                    () -> initial, controller, feedback);
            var resources = (ComboBox<?>) card.lookup("#asteroid-mining-resource");
            assertEquals(2, resources.getItems().size());
            assertFalse(((Button) card.lookup("#asteroid-mining-start")).isDisabled());
            ((Button) card.lookup("#asteroid-mining-start")).fire();
            assertEquals(1, controller.getCommandQueue().size());
            assertTrue(initial.shipMiningState().orders().isEmpty());
        });
        var started = controller.getCommandQueue().drainAndExecute(initial);
        assertNull(started.shipMiningState().orders().get("miner").preferredMaterialId());
        var current = new AtomicReference<>(started);
        fx(() -> {
            var card = AsteroidMiningBaseCard.create(started, started.fleets().getFirst(), "owner",
                    current::get, controller, feedback);
            ((Button) card.lookup("#asteroid-mining-cancel")).fire();
            assertEquals(1, controller.getCommandQueue().size());
            assertEquals("Queued", started.shipMiningState().orders().get("miner").status());
        });
        var cancelled = controller.getCommandQueue().drainAndExecute(started);
        assertEquals("Cancelled", cancelled.shipMiningState().orders().get("miner").status());
        current.set(cancelled);
        fx(() -> {
            var card = AsteroidMiningBaseCard.create(cancelled, cancelled.fleets().getFirst(), "owner",
                    current::get, controller, feedback);
            var resources = (ComboBox<?>) card.lookup("#asteroid-mining-resource");
            resources.getSelectionModel().select(1);
            var start = (Button) card.lookup("#asteroid-mining-start");
            assertFalse(start.isDisabled());
            start.fire();
            assertEquals(1, controller.getCommandQueue().size());
            assertEquals("Cancelled", cancelled.shipMiningState().orders().get("miner").status());
        });
        var restarted = controller.getCommandQueue().drainAndExecute(cancelled);
        assertEquals("nickel_ore", restarted.shipMiningState().orders().get("miner").preferredMaterialId());
    }

    private GameState beltWorld(boolean builder) {
        String role = builder ? ShipRole.CONSTRUCTION_SHIP : ShipRole.CARGO_TRANSPORT;
        var materials = new java.util.HashMap<String, Double>();
        if (builder) {
            materials.putAll(com.spaceconquest.engine.technology.AsteroidMiningBaseCatalog.capability()
                    .constructionMaterialsKg());
            materials.put(ShipyardTechnology.reusableConstructionModuleId(),
                    ShipyardTechnology.reusableConstructionModuleMassKg());
        } else materials.put("nickel_ore", 1000.0);
        var ore = builder ? OreInventory.empty() : new OreInventory(List.of(new OreLot("nickel_ore", "vein", 1000,
                new OreAssay(Map.of("Fe", 40.0, "Ni", 60.0)))));
        var ship = new ShipInstance(builder ? "builder" : "miner", "design", "owner", 100, 0, 0,
                materials, 0, "", ShipInstance.MODE_CONSCIOUS, null, null, null, ore);
        var fleet = new Fleet("fleet", "Belt fleet", "owner", "belt-system", "", 0, 0, 0, false,
                "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.deepSpace("belt")),
                "", 0, 0, 0, 0, 0, Map.of(), null, Map.of());
        var belt = new AsteroidBelt("belt", "Outer belt", "", List.of("nickel_ore"), List.of(), 50_000_000.0);
        var system = new SolarSystem("belt-system", "Belt system", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of(belt));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0, List.of("belt-system"),
                List.of(), Map.of(), List.of(), List.of());
        var design = constructionShipDesign(role);
        var deposits = builder ? List.<GeologicalDeposit>of()
                : List.of(new GeologicalDeposit("vein", "belt", "nickel_ore", 1000, 1000, 1, true, "owner"));
        var bases = builder ? List.<AsteroidMiningBase>of()
                : List.of(new AsteroidMiningBase("base", "Outer belt base", "belt", "belt-system", "owner",
                800, OreInventory.empty()));
        return GameState.builder().solarSystems(List.of(system)).empires(List.of(owner)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).geologicalDeposits(deposits).asteroidMiningBases(bases).build();
    }

    private ShipDesign constructionShipDesign(String role) {
        var module = new ShipModule("test_construction_module", "Test construction module", "SMALL", 1,
                100, 0, 0, 0, 1, Map.of(), Map.of("constructionWorkPerDay", 100.0));
        var empty = new ShipProductionReceipt(Map.of(), 0);
        var installation = new ShipComponentInstallation("construction", module, "test_application", empty, 0);
        var assembly = new ShipBlueprintAssembly(empty, empty, empty, List.of(installation));
        return new ShipDesign("design", "Belt ship", "owner", role, "steel", List.of(module.id()), "steel",
                0, 5000, 100_000, 0, 0, 1, 0, 0, true, false, ShipManufacturingProfile.baseline(),
                null, null, Map.of(), null, assembly, ShipMissionProfile.GENERAL_PURPOSE, null, null);
    }

    private GameState fuelBeltWorld() {
        var ship = new ShipInstance("ship", "design", "owner", 100, 0, 0, Map.of());
        var fleet = new Fleet("fleet", "Belt fleet", "owner", "belt-system", "", 0, 0, 0, false,
                "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.deepSpace("belt")));
        var belt = new AsteroidBelt("belt", "Outer belt", "", List.of("nickel_ore"), List.of(), 50_000_000.0);
        var system = new SolarSystem("belt-system", "Belt system", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of(belt));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0, List.of("belt-system"),
                List.of(), Map.of(), List.of(), List.of());
        var design = new ShipDesign("design", "Rocket", "owner", ShipRole.MINING_SHIP, "steel",
                List.of("mod_chemical_rocket"), "steel", 0, 5000, 10_000, 2000, 0, 1, 0, 0, true, false);
        var base = new AsteroidMiningBase("base", "Outer belt base", "belt", "belt-system", "owner", 5000,
                OreInventory.empty(), Map.of("rp1_kerosene", 280.0, "liquid_oxygen", 720.0));
        return GameState.builder().solarSystems(List.of(system)).empires(List.of(owner)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).asteroidMiningBases(List.of(base)).build();
    }

    private GameState miningWorld() {
        var state = beltWorld(false);
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0, List.of("belt-system"),
                List.of(), Map.of(), List.of("space_mining", "ship_mining_arrays", "rocketry", "electricity",
                "industrial_production"), List.of());
        var mining = ShipMiningModuleCatalog.module("mod_ship_mining_array");
        var solar = ShipComponentCatalog.module(ShipComponentCatalog.SOLAR_ARRAY_ID);
        var drive = PropulsionCatalog.module("mod_chemical_rocket");
        var modules = List.of(mining, solar, drive);
        var assembly = new ShipBlueprintAssembly(new ShipProductionReceipt(Map.of(), 0),
                new ShipProductionReceipt(Map.of(), 0), new ShipProductionReceipt(Map.of(), 0), List.of(
                installation("mining", mining, "ship_mining_arrays"), installation("solar", solar, "solar_power"),
                installation("drive", drive, "rocketry")));
        var design = new ShipDesign("mining-design", "Mining ship", "owner", ShipRole.MINING_SHIP, "steel",
                modules.stream().map(ShipModule::id).toList(), "steel", 0, 5_000, 5_000, 1_000, 400,
                1, 0, 10_000, true, false, ShipManufacturingProfile.baseline(), ShipPowerProfile.capture(modules),
                null, Map.of(), null, assembly);
        var existing = state.fleets().getFirst().ships().getFirst();
        var ship = new ShipInstance(existing.id(), design.id(), "owner", 100, 0, 1_000,
                existing.storedCargoKg(), 0, "", ShipInstance.MODE_CONSCIOUS, ShipPowerState.empty(), null)
                .withOreInventory(existing.oreInventory());
        var fleet = state.fleets().getFirst().withShips(List.of(ship));
        return state.withEmpires(List.of(owner)).withShipDesigns(List.of(design)).withFleets(List.of(fleet));
    }

    private ShipComponentInstallation installation(String slot, ShipModule module, String technology) {
        return new ShipComponentInstallation("miner/" + slot, module, technology,
                new ShipProductionReceipt(Map.of(), 0), 0);
    }
}
