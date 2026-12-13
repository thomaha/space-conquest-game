package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.LocalMaterialSales;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.galaxy.CommandLinkCoverage;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.market.MarketPurchaseQueue;
import com.spaceconquest.engine.ship.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ShipMiningProcessorTest {
    @Test void corporateMiningPrefersBeltWithOwnedGenericMiningStation() {
        var currentBelt = new AsteroidBelt("current-belt", "Current", "", List.of(), List.of(), 100_000_000.0);
        var stationBelt = new AsteroidBelt("station-belt", "Station belt", "", List.of(), List.of(), 200_000_000.0);
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1, 1, "yellow", List.of(),
                List.of(currentBelt, stationBelt));
        var modules = List.of(
                stationModule("logistics", StationModule.TYPE_LOGISTICS, 0, 0),
                stationModule("storage", StationModule.TYPE_STORAGE, 2_000, 0),
                stationModule("hangar", StationModule.TYPE_CIVILIAN_HANGAR, 0, 1_000));
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station", "Mining station",
                "system", "station-belt", "owner", "PUBLIC_STATE", 10, modules, Map.of(), 0, 0,
                0, 0, 100, 100, "steel", 0, true, List.of(), null, null, OreInventory.empty(), Map.of());
        var fleet = new Fleet("fleet", "Miner", "owner", "system", "", 0, 0, 0, false, "PASSIVE", List.of(),
                FleetLocation.at(FleetLocation.Site.deepSpace("current-belt")));
        var state = GameState.builder().solarSystems(List.of(system)).orbitalStations(List.of(station)).build();

        assertEquals("station-belt", ShipMiningProcessor.preferredCorporateBelt(
                state, "owner", fleet, "current-belt"));
        var disabledHangar = new StationModule("hangar", "hangar", StationModule.TYPE_CIVILIAN_HANGAR,
                1, 0, 0, 0, Map.of(), "", 0, false, 0, 0, 0, 1_000);
        var unavailable = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), station.modules().stream().map(module ->
                        StationModule.TYPE_CIVILIAN_HANGAR.equalsIgnoreCase(module.type())
                                ? disabledHangar : module).toList());
        assertEquals("current-belt", ShipMiningProcessor.preferredCorporateBelt(
                state.withOrbitalStations(List.of(unavailable)), "owner", fleet, "current-belt"));
    }

    @Test void anyResourceSearchSkipsUnprofitableFindsAndRetriesAfterMarketImproves() {
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("iron_ore", "nickel_ore"), List.of());
        var system = new SolarSystem("system", "System", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG,
                1_392_700, "yellow", List.of(), List.of(belt));
        var empire = new Empire("owner", "Owner", "human", "Individualist", 10_000, 0,
                List.of("system"), List.of(), Map.of(), List.of("space_mining", "ship_mining_arrays",
                "mod_ship_mining_array", "rocketry", "electricity", "industrial_production"), List.of());
        var ship = new ShipInstance("miner", "design", "owner", 100, 0, 15_000,
                Map.of(), 0, "", ShipInstance.MODE_CONSCIOUS, null, null, null)
                .withPowerState(new ShipPowerState(Map.of(), "rp1", "uranium", 0,
                        true, 1, 1, 0, 0, 0, 0, 0));
        var fleet = new Fleet("fleet", "Miner", "owner", "system", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.deepSpace("belt")));
        var miningModule = ShipMiningModuleCatalog.module("mod_ship_mining_array");
        var solarModule = ShipComponentCatalog.module(ShipComponentCatalog.SOLAR_ARRAY_ID);
        var driveModule = PropulsionCatalog.module("mod_chemical_rocket");
        var fuelTankModule = PropulsionCatalog.fuelTankModule();
        var controlModule = ShipApplicationProduction.technologyModule("mod_uncrewed_control_module");
        var assembly = new ShipBlueprintAssembly(new ShipProductionReceipt(Map.of(), 0),
                new ShipProductionReceipt(Map.of(), 0), new ShipProductionReceipt(Map.of(), 0), List.of(
                new ShipComponentInstallation("miner/drive", driveModule, "rocketry", new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/mining", miningModule, "ship_mining_arrays", new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/solar", solarModule, "solar_power", new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/fuel-tank", fuelTankModule, "rocketry", new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/control", controlModule, "uncrewed_control_module", new ShipProductionReceipt(Map.of(), 0), 0)));
        var design = new ShipDesign("design", "Miner", "owner", ShipRole.MINING_SHIP, "steel",
                List.of(driveModule.id(), miningModule.id(), solarModule.id(), fuelTankModule.id(), controlModule.id()), "steel", 0, 10_000,
                1000, 15_000, 400, 1, 0, 0, true, false, ShipManufacturingProfile.baseline(),
                ShipPowerProfile.capture(List.of(miningModule, solarModule, controlModule)), null, Map.of(), null, assembly);
        var hub = new CommercialHub("market", "belt", 0, 10_000, 0, 10, Map.of(
                "iron_ore", new MarketOrder("iron_ore", 0, 1000, 0, 0),
                "nickel_ore", new MarketOrder("nickel_ore", 0, 1000, 10, 1),
                "rp1_kerosene", new MarketOrder("rp1_kerosene", 280, 0, 1, 1),
                "liquid_oxygen", new MarketOrder("liquid_oxygen", 720, 0, 1, 1)));
        var iron = new GeologicalDeposit("iron-lot", "belt", "iron_ore", 10_000, 10_000, .1, true,
                "owner", null, null);
        var nickel = new GeologicalDeposit("nickel-lot", "belt", "nickel_ore", 10_000, 10_000, .1, true,
                "owner", null, null);
        var order = new ShipMiningOrder("owner", "miner", "belt", null, -1, 0, "Searching");
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(empire)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).commercialHubs(List.of(hub)).marketAccounts(List.of(
                        new com.spaceconquest.engine.economy.MarketAccount("market", 100_000)))
                .geologicalDeposits(List.of(iron, nickel))
                .shipMiningState(new ShipMiningState(Map.of("miner", order))).build();

        assertFalse(CommandLinkCoverage.shipCanReceiveOrders(state, "miner"),
                "The active autonomous miner has no command relay after its order was assigned");

        var found = ShipMiningProcessor.availableBeltLot(state, order, fleet, ship, design);
        var explicitIron = new ShipMiningOrder("owner", "miner", "belt", "iron_ore", -1, 0, "Target search");
        var requested = ShipMiningProcessor.availableBeltLot(state, explicitIron, fleet, ship, design);
        var nickelDecision = ShipMiningProcessor.assessCandidate(state, order, fleet, ship, design, nickel);
        var nickelSettlement = LocalMaterialSales.sell(state.turn(), hub.entityId(),
                new OreInventory(List.of(new OreLot("nickel_ore", nickel.id(), 1000,
                        nickel.effectiveAssay()))), new java.util.HashMap<>(Map.of(hub.id(), hub)),
                new java.util.HashMap<>(Map.of(hub.id(), state.marketAccounts().getFirst())));

        var noDemandOrders = new java.util.HashMap<>(hub.activeOrders());
        noDemandOrders.put("iron_ore", new MarketOrder("iron_ore", 0, 1000, 0, 0));
        noDemandOrders.put("nickel_ore", new MarketOrder("nickel_ore", 0, 1000, 0, 0));
        var noDemandHub = new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(),
                hub.storageCapacityKg(), hub.currentStoredWeightKg(), hub.logisticsRangeUnits(), noDemandOrders);
        var skippedState = state.withCommercialHubs(List.of(noDemandHub));
        var skipped = ShipMiningProcessor.availableBeltLot(skippedState, order, fleet, ship, design);
        var ironDecision = ShipMiningProcessor.assessCandidate(skippedState, order, fleet, ship, design, iron);
        var improvedOrders = new java.util.HashMap<>(noDemandOrders);
        improvedOrders.put("iron_ore", new MarketOrder("iron_ore", 0, 1000, 10, 1));
        var improvedHub = new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(),
                hub.storageCapacityKg(), hub.currentStoredWeightKg(), hub.logisticsRangeUnits(), improvedOrders);
        var improved = ShipMiningProcessor.availableBeltLot(
                skippedState.withCommercialHubs(List.of(improvedHub)), order, fleet, ship, design);

        assertEquals("nickel-lot", found.id());
        assertEquals("iron-lot", requested.id());
        assertTrue(nickelDecision.profitable());
        assertFalse(ironDecision.profitable());
        assertEquals(nickelSettlement.credits(), nickelDecision.saleCredits(), 1e-8);
        assertNull(skipped);
        assertEquals("iron-lot", improved.id());
        assertEquals(10_000, state.geologicalDeposits().stream().filter(item -> item.id().equals("iron-lot"))
                .findFirst().orElseThrow().remainingVolumeKg(), 1e-9);
        automaticMinerChangesResourceWhenMarketProfitChanges(state, nickel);
    }

    private void automaticMinerChangesResourceWhenMarketProfitChanges(GameState initial, GeologicalDeposit nickel) {
        GameState current = initial;
        for (int turn = 1; turn <= 30; turn++) {
            current = ShipMiningProcessor.powerAndAdvance(current.withTurn(turn));
            if (ShipMiningProcessor.fleet(current, "miner").ships().getFirst()
                    .storedCargoKg().getOrDefault("nickel_ore", 0.0) > 0) break;
            current = moveMiningFleet(current);
        }
        var order = current.shipMiningState().orders().get("miner");
        assertEquals(nickel.id(), order.selectedDepositId(),
                current.shipMiningState().orders().get("miner").status());
        var miner = ShipMiningProcessor.fleet(current, "miner").ships().getFirst();
        assertTrue(miner.storedCargoKg().getOrDefault("nickel_ore", 0.0) > 0, order.status());
        assertEquals(0, miner.storedCargoKg().getOrDefault("iron_ore", 0.0), 1e-9);
        double nickelRemaining = depositVolume(current, nickel.id());
        assertTrue(nickelRemaining < 10_000);
        assertEquals(10_000, depositVolume(current, "iron-lot"), 1e-9);

        var hub = current.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        orders.put("nickel_ore", new MarketOrder("nickel_ore", 0, 0, 0, 1));
        orders.put("iron_ore", new MarketOrder("iron_ore", 0, 1000, 10, 1));
        var updatedHub = new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(),
                hub.storageCapacityKg(), hub.currentStoredWeightKg(), hub.logisticsRangeUnits(), orders);
        long firstChangedTurn = current.turn() + 1;
        for (long turn = firstChangedTurn; turn < firstChangedTurn + 30; turn++) {
            current = ShipMiningProcessor.powerAndAdvance(current.withCommercialHubs(List.of(updatedHub)).withTurn(turn));
            miner = ShipMiningProcessor.fleet(current, "miner").ships().getFirst();
            if (miner.storedCargoKg().getOrDefault("iron_ore", 0.0) > 0) break;
            current = moveMiningFleet(current);
        }
        assertEquals("iron-lot", current.shipMiningState().orders().get("miner").selectedDepositId(),
                current.shipMiningState().orders().get("miner").status());
        assertTrue(miner.storedCargoKg().getOrDefault("iron_ore", 0.0) > 0);
        assertTrue(miner.storedCargoKg().getOrDefault("nickel_ore", 0.0) > 0);
        assertTrue(depositVolume(current, "iron-lot") < 10_000);
        assertEquals(nickelRemaining, depositVolume(current, nickel.id()), 1e-9);
    }

    private double depositVolume(GameState state, String id) {
        return state.geologicalDeposits().stream().filter(item -> item.id().equals(id)).findFirst()
                .orElseThrow().remainingVolumeKg();
    }

    private GameState moveMiningFleet(GameState state) {
        return state.withFleets(new FleetProcessor().processFleetMovements(state.fleets(), List.of(), List.of()));
    }

    @Test void corporateMinerResumesProfitableProspectingAfterLocalService() {
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("iron_ore", "nickel_ore"), List.of());
        var system = new SolarSystem("system", "System", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG,
                1_392_700, "yellow", List.of(), List.of(belt));
        var empire = new Empire("emp", "Empire", "human", "Individualist", 100_000, 0,
                List.of("system"), List.of(), Map.of(), List.of("rocketry", "electricity", "solar_power",
                "industrial_production", "space_mining", "ship_mining_arrays"), List.of());
        var corporation = new Corporation("owner", "Extractor", "emp", "home", "EXTRACTION", 100_000,
                List.of(), List.of("miner"), List.of());
        var mining = ShipMiningModuleCatalog.module("mod_ship_mining_array");
        var solar = ShipComponentCatalog.module(ShipComponentCatalog.SOLAR_ARRAY_ID);
        var drive = PropulsionCatalog.module("mod_chemical_rocket");
        var assembly = new ShipBlueprintAssembly(new ShipProductionReceipt(Map.of(), 0),
                new ShipProductionReceipt(Map.of(), 0), new ShipProductionReceipt(Map.of(), 0), List.of(
                new ShipComponentInstallation("miner/drive", drive, "rocketry", new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/mining", mining, "ship_mining_arrays", new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/solar", solar, "solar_power", new ShipProductionReceipt(Map.of(), 0), 0)));
        var design = new ShipDesign("design", "Miner", "owner", ShipRole.MINING_SHIP, "steel",
                List.of(drive.id(), mining.id(), solar.id()), "steel", 0, 10_000, 1_000, 1_000,
                400, 1, 0, 10_000, true, false, ShipManufacturingProfile.baseline(),
                ShipPowerProfile.capture(List.of(mining, solar)), null, Map.of(), null, assembly);
        var cargo = new OreInventory(List.of(new OreLot("nickel_ore", "previous-lot", 1_000,
                OreAssay.standard("nickel_ore"))));
        var ship = new ShipInstance("miner", design.id(), "owner", 100, 0, 500,
                Map.of("nickel_ore", 1_000.0), 0, "", ShipInstance.MODE_CONSCIOUS,
                ShipPowerState.empty(), null, null, cargo);
        var fleet = new Fleet("fleet", "Miner", "owner", "system", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.deepSpace("belt")));
        var hub = new CommercialHub("market", "belt", 0, 10_000, 0, 10, Map.of(
                "iron_ore", new MarketOrder("iron_ore", 0, 10_000, 0, 1),
                "nickel_ore", new MarketOrder("nickel_ore", 0, 10_000, 10, 1),
                "rp1_kerosene", new MarketOrder("rp1_kerosene", 10_000, 0, 1, 1),
                "liquid_oxygen", new MarketOrder("liquid_oxygen", 10_000, 0, 1, 1)));
        var previous = new GeologicalDeposit("previous-lot", "belt", "nickel_ore", 1_000, 0, 1, true, "owner");
        var iron = new GeologicalDeposit("iron-lot", "belt", "iron_ore", 1_000, 1_000, 1, true, "owner");
        var nextNickel = new GeologicalDeposit("nickel-lot-2", "belt", "nickel_ore", 1_000, 1_000, 1, true, "owner");
        var order = new ShipMiningOrder("owner", "miner", "belt", null, -1, 0, "Company mining order");
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(empire))
                .corporations(List.of(corporation)).shipDesigns(List.of(design)).fleets(List.of(fleet))
                .commercialHubs(List.of(hub)).marketAccounts(List.of(new com.spaceconquest.engine.economy.MarketAccount(
                        "market", 1_000_000))).geologicalDeposits(List.of(previous, iron, nextNickel))
                .shipMiningState(new ShipMiningState(Map.of("miner", order))).build();

        state = ShipMiningProcessor.powerAndAdvance(state.withTurn(1));
        order = state.shipMiningState().orders().get("miner");
        var resumedMiner = ShipMiningProcessor.fleet(state, "miner").ships().getFirst();
        assertNotNull(order.selectedDecision());
        assertEquals("nickel-lot-2", order.selectedDecision().depositId());
        assertTrue(order.selectedDecision().profitable());
        assertNotNull(order.skippedDecision());
        assertEquals("iron_ore", order.skippedDecision().materialId());
        assertFalse(order.skippedDecision().profitable());
        assertTrue(state.commercialHubs().getFirst().activeOrders().get("nickel_ore").supplyKg() > 0);
        assertTrue(depositVolume(state, nextNickel.id()) < nextNickel.remainingVolumeKg());
        assertEquals(1_000, resumedMiner.storedCargoKg().getOrDefault("nickel_ore", 0.0), 1e-9);
        assertEquals(design.fuelCapacityKg(), resumedMiner.currentFuelKg(), 1e-5);
        assertEquals(0, depositVolume(state, previous.id()), 1e-9);
        assertEquals(1_000, depositVolume(state, iron.id()), 1e-9);
    }

    @Test void minerWaitsWhenFuelCannotProtectItsReturnTrip() {
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("nickel_ore"), List.of());
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of(belt));
        var empire = new Empire("owner", "Owner", "human", "Individualist", 10_000, 0,
                List.of("system"), List.of(), Map.of(), List.of("space_mining", "ship_mining_arrays",
                "mod_ship_mining_array", "rocketry", "electricity", "industrial_production"), List.of());
        var ship = new ShipInstance("miner", "design", "owner", 100, 0, 1,
                Map.of(), 0, "", ShipInstance.MODE_CONSCIOUS, null, null, null, OreInventory.empty());
        var fleet = new Fleet("fleet", "Miner", "owner", "system", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.deepSpace("belt")));
        var miningModule = ShipMiningModuleCatalog.module("mod_ship_mining_array");
        var solarModule = ShipComponentCatalog.module(ShipComponentCatalog.SOLAR_ARRAY_ID);
        var driveModule = PropulsionCatalog.module("mod_chemical_rocket");
        var assembly = new ShipBlueprintAssembly(new ShipProductionReceipt(Map.of(), 0),
                new ShipProductionReceipt(Map.of(), 0), new ShipProductionReceipt(Map.of(), 0), List.of(
                new ShipComponentInstallation("miner/drive", driveModule, "rocketry",
                        new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/mining", miningModule, "ship_mining_arrays",
                        new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/solar", solarModule, "solar_power",
                        new ShipProductionReceipt(Map.of(), 0), 0)));
        var design = new ShipDesign("design", "Miner", "owner", ShipRole.MINING_SHIP, "steel",
                List.of(driveModule.id(), miningModule.id(), solarModule.id()), "steel", 0, 10_000,
                1000, 1000, 400, 1, 0, 0, true, false, ShipManufacturingProfile.baseline(),
                ShipPowerProfile.capture(List.of(miningModule, solarModule)), null, Map.of(), null, assembly);
        var hub = new CommercialHub("market", "belt", 0, 10_000, 1000, 10, Map.of(
                "nickel_ore", new MarketOrder("nickel_ore", 0, 1000, 10, 1)));
        var deposit = new GeologicalDeposit("lot", "belt", "nickel_ore", 1000, 1000, 1, true,
                "owner", null, new AsteroidBeltPosition(100_000, 0, 0));
        var order = new ShipMiningOrder("owner", "miner", "belt", null, -1, 0, "Target located", "lot");
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(empire)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).commercialHubs(List.of(hub)).marketAccounts(List.of(
                        new com.spaceconquest.engine.economy.MarketAccount("market", 100_000)))
                .geologicalDeposits(List.of(deposit)).shipMiningState(new ShipMiningState(Map.of("miner", order))).build();

        var waiting = ShipMiningProcessor.powerAndAdvance(state.withTurn(1));

        assertEquals(1000, waiting.geologicalDeposits().getFirst().remainingVolumeKg(), 1e-9);
        assertTrue(waiting.fleets().getFirst().ships().getFirst().oreInventory().lots().isEmpty());
        assertEquals("Waiting: nearest commercial hub lacks compatible fuel stock",
                waiting.shipMiningState().orders().get("miner").status());

    }

    @Test void minerUsesLocalCommercialHubWhenOwnedBaseIsUnavailable() {
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("nickel_ore"), List.of());
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of(belt));
        var empire = new Empire("owner", "Owner", "human", "Individualist", 10_000, 0,
                List.of("system"), List.of(), Map.of(), List.of("space_mining", "ship_mining_arrays", "rocketry"), List.of());
        var ship = new ShipInstance("miner", "design", "owner", 100, 0, 0,
                Map.of("nickel_ore", 1000.0), 0, "", ShipInstance.MODE_CONSCIOUS, null, null, null,
                new OreInventory(List.of(new OreLot("nickel_ore", "lot", 1000, OreAssay.standard("nickel_ore")))));
        var fleet = new Fleet("fleet", "Miner", "owner", "system", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.deepSpace("belt")));
        var design = new ShipDesign("design", "Miner", "owner", ShipRole.MINING_SHIP, "steel",
                List.of("mod_chemical_rocket"), "steel", 0, 5000, 1000, 100, 0, 1, 0, 0, true, false);
        var hub = new CommercialHub("market", "belt", 0, 10_000, 1000, 10, Map.of(
                "nickel_ore", new MarketOrder("nickel_ore", 0, 1000, 10, 1),
                "rp1_kerosene", new MarketOrder("rp1_kerosene", 280, 1000, 1, 1),
                "liquid_oxygen", new MarketOrder("liquid_oxygen", 720, 1000, 1, 1)));
        var deposit = new GeologicalDeposit("lot", "belt", "nickel_ore", 1000, 1000, 1, true, "owner");
        var fullBase = new AsteroidMiningBase("base", "Full Base", "belt", "system", "owner", 1000,
                new OreInventory(List.of(new OreLot("nickel_ore", "stored-lot", 1000,
                        OreAssay.standard("nickel_ore")))), Map.of());
        var order = new ShipMiningOrder("owner", "miner", "belt", null, -1, 1000, "Cargo hold full", "lot");
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(empire)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).commercialHubs(List.of(hub)).marketAccounts(List.of(new com.spaceconquest.engine.economy.MarketAccount("market", 100_000)))
                .geologicalDeposits(List.of(deposit)).asteroidMiningBases(List.of(fullBase))
                .shipMiningState(new ShipMiningState(Map.of("miner", order))).build();

        var purchases = MarketPurchaseQueue.openFor(state.withTurn(1));
        var serviced = ShipMiningProcessor.powerAndAdvance(state.withTurn(1), purchases);
        var settlement = purchases.finish();

        assertEquals(0, serviced.fleets().getFirst().ships().getFirst().storedCargoKg().getOrDefault("nickel_ore", 0.0), 1e-9);
        assertEquals(1000, serviced.commercialHubs().getFirst().activeOrders().get("nickel_ore").supplyKg(), 1e-9);
        assertEquals(design.fuelCapacityKg(), serviced.fleets().getFirst().ships().getFirst().currentFuelKg(), 1e-5);
        assertTrue(serviced.commercialHubs().getFirst().activeOrders().get("rp1_kerosene").supplyKg() < 280);
        assertTrue(serviced.commercialHubs().getFirst().activeOrders().get("liquid_oxygen").supplyKg() < 720);
        assertEquals(Set.of("rp1_kerosene", "liquid_oxygen"), settlement.receipts().stream()
                .map(MarketPurchaseQueue.Receipt::resourceId).collect(java.util.stream.Collectors.toSet()));

        var noBaseState = state.toBuilder().asteroidMiningBases(List.of()).build();
        var noBaseServiced = ShipMiningProcessor.powerAndAdvance(noBaseState.withTurn(1));
        var noBaseShip = noBaseServiced.fleets().getFirst().ships().getFirst();
        assertEquals(0, noBaseShip.storedCargoKg().getOrDefault("nickel_ore", 0.0), 1e-9);
        assertEquals(1000, noBaseServiced.commercialHubs().getFirst().activeOrders().get("nickel_ore").supplyKg(), 1e-9);
        assertEquals(design.fuelCapacityKg(), noBaseShip.currentFuelKg(), 1e-5);
        assertTrue(noBaseServiced.commercialHubs().getFirst().activeOrders().get("rp1_kerosene").supplyKg() < 280);
        assertTrue(noBaseServiced.commercialHubs().getFirst().activeOrders().get("liquid_oxygen").supplyKg() < 720);
    }

    @Test void minerWaitsForFarBuyerThenResumesWhenNearbyServiceOpens() {
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("nickel_ore"), List.of(), SolarRadiation.AU_KM);
        var farBelt = new AsteroidBelt("far-belt", "Far belt", "", List.of(), List.of(), 5_980_000_000.0);
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of(belt, farBelt));
        var empire = new Empire("owner", "Owner", "human", "Individualist", 10_000, 0,
                List.of("system"), List.of(), Map.of(), List.of("space_mining", "ship_mining_arrays", "rocketry"), List.of());
        var ship = new ShipInstance("miner", "design", "owner", 100, 0, 100,
                Map.of("nickel_ore", 1000.0), 0, "", ShipInstance.MODE_CONSCIOUS, null, null, null,
                new OreInventory(List.of(new OreLot("nickel_ore", "lot", 1000, OreAssay.standard("nickel_ore")))));
        var fleet = new Fleet("fleet", "Miner", "owner", "system", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.deepSpace("belt")));
        var design = new ShipDesign("design", "Miner", "owner", ShipRole.MINING_SHIP, "steel",
                List.of("mod_chemical_rocket"), "steel", 0, 5000, 1000, 100, 0, 1, 0, 0, true, false);
        var hub = new CommercialHub("market", "far-belt", 0, 10_000, 1000, 10,
                Map.of("nickel_ore", new MarketOrder("nickel_ore", 0, 1000, 10, 1)));
        var deposit = new GeologicalDeposit("lot", "belt", "nickel_ore", 1000, 1000, 1, true, "owner");
        var fullBase = new AsteroidMiningBase("base", "Full Base", "belt", "system", "owner", 1000,
                new OreInventory(List.of(new OreLot("nickel_ore", "stored-lot", 1000,
                        OreAssay.standard("nickel_ore")))), Map.of());
        var order = new ShipMiningOrder("owner", "miner", "belt", null, -1, 1000, "Cargo hold full", "lot");
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(empire)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).commercialHubs(List.of(hub)).marketAccounts(List.of(
                        new com.spaceconquest.engine.economy.MarketAccount("market", 100_000)))
                .geologicalDeposits(List.of(deposit)).asteroidMiningBases(List.of(fullBase))
                .shipMiningState(new ShipMiningState(Map.of("miner", order))).build();

        var waiting = ShipMiningProcessor.powerAndAdvance(state.withTurn(1));

        assertEquals(1000, waiting.fleets().getFirst().ships().getFirst().storedCargoKg().get("nickel_ore"), 1e-9);
        assertEquals("Waiting: nearest owned base storage is full",
                waiting.shipMiningState().orders().get("miner").status());

        var nearbyHub = new CommercialHub("nearby-market", "belt", 0, 10_000, 1000, 10, Map.of(
                "nickel_ore", new MarketOrder("nickel_ore", 0, 1000, 10, 1),
                "rp1_kerosene", new MarketOrder("rp1_kerosene", 280, 1000, 1, 1),
                "liquid_oxygen", new MarketOrder("liquid_oxygen", 720, 1000, 1, 1)));
        var reopened = waiting.withCommercialHubs(List.of(hub, nearbyHub)).withMarketAccounts(List.of(
                new com.spaceconquest.engine.economy.MarketAccount("market", 100_000),
                new com.spaceconquest.engine.economy.MarketAccount("nearby-market", 100_000)));
        var resumed = ShipMiningProcessor.powerAndAdvance(reopened.withTurn(2));

        var resumedShip = resumed.fleets().getFirst().ships().getFirst();
        assertEquals(0, resumedShip.storedCargoKg().getOrDefault("nickel_ore", 0.0), 1e-9);
        assertEquals(1000, resumed.commercialHubs().stream().filter(item -> item.id().equals("nearby-market"))
                .findFirst().orElseThrow().activeOrders().get("nickel_ore").supplyKg(), 1e-9);
        assertEquals(design.fuelCapacityKg(), resumedShip.currentFuelKg(), 1e-5);
    }

    @Test void fullMinerSellsToDemandBackedHubWithoutCashAndResumesItsOrder() {
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("nickel_ore"), List.of());
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of(belt));
        var empire = new Empire("owner", "Owner", "human", "Individualist", 10_000, 0,
                List.of("system"), List.of(), Map.of(), List.of("space_mining", "ship_mining_arrays", "rocketry"), List.of());
        var ship = new ShipInstance("miner", "design", "owner", 100, 0, 100,
                Map.of("nickel_ore", 1000.0), 0, "", ShipInstance.MODE_CONSCIOUS, null, null, null,
                new OreInventory(List.of(new OreLot("nickel_ore", "lot", 1000, OreAssay.standard("nickel_ore")))));
        var fleet = new Fleet("fleet", "Miner", "owner", "system", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.deepSpace("belt")));
        var miningModule = ShipMiningModuleCatalog.module("mod_ship_mining_array");
        var solarModule = ShipComponentCatalog.module(ShipComponentCatalog.SOLAR_ARRAY_ID);
        var driveModule = PropulsionCatalog.module("mod_chemical_rocket");
        var assembly = new ShipBlueprintAssembly(new ShipProductionReceipt(Map.of(), 0),
                new ShipProductionReceipt(Map.of(), 0), new ShipProductionReceipt(Map.of(), 0), List.of(
                new ShipComponentInstallation("miner/drive", driveModule, "rocketry", new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/mining", miningModule, "ship_mining_arrays", new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/solar", solarModule, "solar_power", new ShipProductionReceipt(Map.of(), 0), 0)));
        var design = new ShipDesign("design", "Miner", "owner", ShipRole.MINING_SHIP, "formed_ship_structure",
                List.of(driveModule.id(), miningModule.id(), solarModule.id()), "steel_armor_plate", 0, 5000,
                1000, 100, 0, 1, 0, 0, true, false, ShipManufacturingProfile.baseline(),
                ShipPowerProfile.capture(List.of(miningModule, solarModule)), null, Map.of(), null, assembly);
        var hub = new CommercialHub("market", "belt", 0, 10_000, 1000, 10, Map.of(
                "nickel_ore", new MarketOrder("nickel_ore", 0, 1000, 10, 1)));
        var order = new ShipMiningOrder("owner", "miner", "belt", null, -1, 1000, "Cargo hold full", "lot");
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(empire)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).commercialHubs(List.of(hub)).marketAccounts(List.of(
                        new com.spaceconquest.engine.economy.MarketAccount("market", 0)))
                .geologicalDeposits(List.of(new GeologicalDeposit("lot", "belt", "nickel_ore", 1000,
                        1000, 1, true, "owner")))
                .shipMiningState(new ShipMiningState(Map.of("miner", order))).build();

        var waiting = ShipMiningProcessor.powerAndAdvance(state.withTurn(1));

        assertEquals(1000, waiting.commercialHubs().getFirst().activeOrders().get("nickel_ore").supplyKg(), 1e-9);
        assertEquals(0, waiting.fleets().getFirst().ships().getFirst().storedCargoKg().getOrDefault("nickel_ore", 0.0), 1e-9);
        assertTrue(waiting.marketAccounts().getFirst().demandBackedCreditDebtCredits() > 0);
        assertNotEquals("Cancelled", waiting.shipMiningState().orders().get("miner").status());
    }

    @Test void fullMinerReportsWhenNearestCommercialHubStorageIsFull() {
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("nickel_ore"), List.of());
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of(belt));
        var empire = new Empire("owner", "Owner", "human", "Individualist", 10_000, 0,
                List.of("system"), List.of(), Map.of(), List.of("space_mining", "ship_mining_arrays", "rocketry"), List.of());
        var ship = new ShipInstance("miner", "design", "owner", 100, 0, 100,
                Map.of("nickel_ore", 1000.0), 0, "", ShipInstance.MODE_CONSCIOUS, null, null, null,
                new OreInventory(List.of(new OreLot("nickel_ore", "lot", 1000, OreAssay.standard("nickel_ore")))));
        var fleet = new Fleet("fleet", "Miner", "owner", "system", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.deepSpace("belt")));
        var design = new ShipDesign("design", "Miner", "owner", ShipRole.MINING_SHIP, "steel",
                List.of("mod_chemical_rocket"), "steel", 0, 5000, 1000, 100, 0, 1, 0, 0, true, false);
        var hub = new CommercialHub("market", "belt", 0, 10_000, 10_000, 10, Map.of(
                "nickel_ore", new MarketOrder("nickel_ore", 0, 1000, 10, 1)));
        var order = new ShipMiningOrder("owner", "miner", "belt", null, -1, 1000, "Cargo hold full", "lot");
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(empire)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).commercialHubs(List.of(hub)).marketAccounts(List.of(
                        new com.spaceconquest.engine.economy.MarketAccount("market", 100_000)))
                .geologicalDeposits(List.of(new GeologicalDeposit("lot", "belt", "nickel_ore", 1000,
                        1000, 1, true, "owner")))
                .shipMiningState(new ShipMiningState(Map.of("miner", order))).build();

        var waiting = ShipMiningProcessor.powerAndAdvance(state.withTurn(1));

        assertEquals("Waiting: nearest commercial hub storage is full",
                waiting.shipMiningState().orders().get("miner").status());
    }

    @Test void fullMinerReportsWhenFuelReserveCannotReachNearestService() {
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("nickel_ore"), List.of(), 403_900_000.0);
        var farBelt = new AsteroidBelt("far-belt", "Far belt", "", List.of(), List.of(), 5_980_000_000.0);
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of(belt, farBelt));
        var empire = new Empire("owner", "Owner", "human", "Individualist", 10_000, 0,
                List.of("system"), List.of(), Map.of(), List.of("space_mining", "ship_mining_arrays", "rocketry"), List.of());
        var ship = new ShipInstance("miner", "design", "owner", 100, 0, 1,
                Map.of("nickel_ore", 1000.0), 0, "", ShipInstance.MODE_CONSCIOUS, null, null, null,
                new OreInventory(List.of(new OreLot("nickel_ore", "lot", 1000, OreAssay.standard("nickel_ore")))));
        var fleet = new Fleet("fleet", "Miner", "owner", "system", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.deepSpace("lot")));
        var design = new ShipDesign("design", "Miner", "owner", ShipRole.MINING_SHIP, "steel",
                List.of("mod_chemical_rocket"), "steel", 0, 5000, 1000, 100, 0, 1, 0, 0, true, false);
        var hub = new CommercialHub("market", "far-belt", 0, 10_000, 0, 10, Map.of(
                "nickel_ore", new MarketOrder("nickel_ore", 0, 1000, 10, 1),
                "rp1_kerosene", new MarketOrder("rp1_kerosene", 280, 1000, 1, 1),
                "liquid_oxygen", new MarketOrder("liquid_oxygen", 720, 1000, 1, 1)));
        var order = new ShipMiningOrder("owner", "miner", "belt", null, -1, 1000, "Cargo hold full", "lot");
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(empire)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).commercialHubs(List.of(hub)).marketAccounts(List.of(
                        new com.spaceconquest.engine.economy.MarketAccount("market", 100_000)))
                .geologicalDeposits(List.of(new GeologicalDeposit("lot", "belt", "nickel_ore", 1000, 1000,
                        1, true, "owner", null, new AsteroidBeltPosition(100_000, 0, 0))))
                .shipMiningState(new ShipMiningState(Map.of("miner", order))).build();

        var waiting = ShipMiningProcessor.powerAndAdvance(state.withTurn(1));

        assertEquals("Waiting: protected fuel reserve cannot reach the nearest service point",
                waiting.shipMiningState().orders().get("miner").status());
    }

    @Test void fullMinerAutomaticallyUnloadsAssayedOreIntoItsBeltBase() {
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("nickel_ore"), List.of());
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of(belt));
        var deposit = new GeologicalDeposit("lot", "belt", "nickel_ore", 1000, 1000, 1, true, "owner");
        var assay = new OreAssay(Map.of("Ni", 60.0, "Fe", 40.0));
        var ship = new ShipInstance("miner", "design", "owner", 100, 0, 0, Map.of("nickel_ore", 1000.0),
                0, "", ShipInstance.MODE_CONSCIOUS, null, null, null,
                new OreInventory(List.of(new OreLot("nickel_ore", "lot", 1000, assay))));
        var fleet = new Fleet("fleet", "Miner", "owner", "system", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.deepSpace("belt")), "", 0, 0, 0, 0, 0, Map.of(), null, Map.of());
        var design = new ShipDesign("design", "Miner", "owner", ShipRole.MINING_SHIP, "steel", List.of("mod_chemical_rocket"), "steel",
                0, 5000, 1000, 100, 0, 1, 0, 0, true, false);
        var base = new AsteroidMiningBase("base", "Base", "belt", "system", "owner", 1500,
                OreInventory.empty(), Map.of("rp1_kerosene", 280.0, "liquid_oxygen", 720.0));
        var order = new ShipMiningOrder("owner", "miner", "belt", null, -1, 1000, "Cargo hold full");
        var state = GameState.builder().solarSystems(List.of(system)).shipDesigns(List.of(design)).fleets(List.of(fleet))
                .geologicalDeposits(List.of(deposit)).asteroidMiningBases(List.of(base))
                .shipMiningState(new ShipMiningState(Map.of("miner", order))).build();

        var delivered = ShipMiningProcessor.powerAndAdvance(state);

        assertEquals(500, delivered.asteroidMiningBases().getFirst().oreInventory().massKg("nickel_ore"), 1e-9);
        assertEquals(1400, delivered.asteroidMiningBases().getFirst().storedKg(), 1e-9);
        var updatedShip = delivered.fleets().getFirst().ships().getFirst();
        assertEquals(500, updatedShip.storedCargoKg().get("nickel_ore"), 1e-9);
        assertEquals(500, updatedShip.oreInventory().massKg("nickel_ore"), 1e-9);
        assertEquals(assay, updatedShip.oreInventory().lots().getFirst().assay());
        assertEquals(1000, delivered.shipMiningState().orders().get("miner").extractedKg(), 1e-9);
        assertEquals(100, updatedShip.currentFuelKg(), 1e-9);
        assertEquals(900, delivered.asteroidMiningBases().getFirst().storedFuelKg(), 1e-9);
    }

    @Test void fullMinerUsesGenericStationCargoAndFuelModules() {
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("nickel_ore"), List.of());
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of(belt));
        var assay = new OreAssay(Map.of("Ni", 60.0, "Fe", 40.0));
        var ship = new ShipInstance("miner", "design", "owner", 100, 0, 0, Map.of("nickel_ore", 1000.0),
                0, "", ShipInstance.MODE_CONSCIOUS, null, null, null,
                new OreInventory(List.of(new OreLot("nickel_ore", "lot", 1000, assay))));
        var fleet = new Fleet("fleet", "Miner", "owner", "system", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.docked("station")));
        var design = new ShipDesign("design", "Miner", "owner", ShipRole.MINING_SHIP, "steel",
                List.of("mod_chemical_rocket"), "steel", 0, 5000, 1000, 100, 0, 1, 0, 0, true, false);
        var modules = List.of(stationModule("hangar", StationModule.TYPE_CIVILIAN_HANGAR, 2000, 1000));
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station", "Mining station",
                "system", null, "owner", "PUBLIC_STATE", 10, modules, Map.of(), 0, 0, 0, 0,
                100, 100, "steel", 0, true, List.of(), null, null, OreInventory.empty(),
                Map.of("rp1_kerosene", 280.0, "liquid_oxygen", 720.0));
        var order = new ShipMiningOrder("owner", "miner", "belt", null, -1, 1000, "Cargo hold full", "lot");
        var state = GameState.builder().solarSystems(List.of(system)).shipDesigns(List.of(design)).fleets(List.of(fleet))
                .orbitalStations(List.of(station)).geologicalDeposits(List.of(new GeologicalDeposit("lot", "belt",
                        "nickel_ore", 1000, 1000, 1, true, "owner")))
                .shipMiningState(new ShipMiningState(Map.of("miner", order))).build();

        var delivered = ShipMiningProcessor.powerAndAdvance(state);

        var updatedStation = delivered.orbitalStations().getFirst();
        var updatedShip = delivered.fleets().getFirst().ships().getFirst();
        assertEquals(1000, updatedStation.storedCargoKg().get("nickel_ore"), 1e-9);
        assertEquals(1000, updatedStation.storedCargoMassKg(), 1e-9);
        assertEquals(1000, updatedStation.storedOreInventory().massKg("nickel_ore"), 1e-9);
        assertEquals(assay, updatedStation.storedOreInventory().lots().getFirst().assay());
        assertEquals(0, updatedShip.storedCargoKg().getOrDefault("nickel_ore", 0.0), 1e-9);
        assertEquals(100, updatedShip.currentFuelKg(), 1e-9);
        assertEquals(900, updatedStation.storedFuelMassKg(), 1e-9);

        var disabledHangar = new StationModule("hangar", "hangar", StationModule.TYPE_CIVILIAN_HANGAR,
                1, 0, 0, 0, Map.of(), "", 0, false, 0, 0, 2_000, 1_000);
        var unavailable = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), List.of(disabledHangar));
        var blocked = ShipMiningProcessor.powerAndAdvance(state.withOrbitalStations(List.of(unavailable)));
        assertEquals(1_000, blocked.fleets().getFirst().ships().getFirst().storedCargoKg().get("nickel_ore"), 1e-9);
        assertEquals(0, blocked.orbitalStations().getFirst().storedCargoMassKg(), 1e-9);
        assertEquals(1_000, blocked.orbitalStations().getFirst().storedFuelMassKg(), 1e-9);
    }

    private static StationModule stationModule(String id, String type, double cargoKg, double fuelKg) {
        var module = new StationModule(id, id, type, 1, 0, 0, 0, Map.of(), "", 0, true,
                0, 0, cargoKg, fuelKg);
        return StationModule.TYPE_CIVILIAN_HANGAR.equalsIgnoreCase(type)
                || StationModule.TYPE_MILITARY_HANGAR.equalsIgnoreCase(type)
                ? module.withShipBerthCapacitySlots(30)
                        .withServiceRates(new com.spaceconquest.engine.macrostructure.StationServiceRates(
                                1_000, 1_000, 1))
                        .withPayroll(100, 0)
                : module;
    }

}
