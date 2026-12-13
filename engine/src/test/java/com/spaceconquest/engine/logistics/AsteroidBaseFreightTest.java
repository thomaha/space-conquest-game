package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.AsteroidBeltPosition;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.industry.GeologicalDeposit;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.market.MarketPurchaseQueue;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.FleetProcessor;
import com.spaceconquest.engine.ship.FleetPositioning;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import com.spaceconquest.engine.ship.ShipMiningModuleCatalog;
import com.spaceconquest.engine.ship.ShipComponentCatalog;
import com.spaceconquest.engine.ship.ShipBlueprintAssembly;
import com.spaceconquest.engine.ship.ShipComponentInstallation;
import com.spaceconquest.engine.ship.ShipProductionReceipt;
import com.spaceconquest.engine.ship.ShipPowerProfile;
import com.spaceconquest.engine.ship.ShipPowerState;
import com.spaceconquest.engine.ship.ShipManufacturingProfile;
import com.spaceconquest.engine.ship.ShipMiningProcessor;
import com.spaceconquest.engine.ship.PropulsionCatalog;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AsteroidBaseFreightTest {
    @Test
    void automaticMiningSkipsOreWithoutAProfitableFreightRoute() {
        var assay = new OreAssay(Map.of("Cu", 70.0, "Fe", 30.0));
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("copper_ore"), List.of(),
                SolarRadiation.AU_KM * .1);
        var buyerBelt = new AsteroidBelt("buyer-belt", "Buyer belt", "", List.of(), List.of(),
                SolarRadiation.AU_KM * .2);
        var system = new SolarSystem("system", "System", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG,
                1_392_700, "yellow", List.of(), List.of(belt, buyerBelt));
        var empire = new Empire("emp", "Empire", "human", "Individualist", 100_000, 0,
                List.of("system"), List.of(), Map.of(),
                List.of("rocketry", "electricity", "industrial_production", "space_mining", "ship_mining_arrays"), List.of());
        var corporation = new Corporation("corp", "Extractor", "emp", "home", "EXTRACTION", 100_000,
                List.of(), List.of("miner", "hauler"), List.of());
        var miningModule = ShipMiningModuleCatalog.module("mod_ship_mining_array");
        var solarModule = ShipComponentCatalog.module(ShipComponentCatalog.SOLAR_ARRAY_ID);
        var driveModule = PropulsionCatalog.module("mod_chemical_rocket");
        var fuelTankModule = PropulsionCatalog.fuelTankModule();
        var miningModules = List.of(miningModule, solarModule, driveModule, fuelTankModule);
        var assembly = new ShipBlueprintAssembly(new ShipProductionReceipt(Map.of(), 0),
                new ShipProductionReceipt(Map.of(), 0), new ShipProductionReceipt(Map.of(), 0), List.of(
                new ShipComponentInstallation("miner/mining", miningModule, "ship_mining_arrays",
                        new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/solar", solarModule, "solar_power",
                        new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/drive", driveModule, "rocketry",
                        new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/tank", fuelTankModule, "rocketry",
                        new ShipProductionReceipt(Map.of(), 0), 0)));
        var miningDesign = new ShipDesign("miner-design", "Miner", "corp", ShipRole.MINING_SHIP, "steel",
                miningModules.stream().map(item -> item.id()).toList(), "steel", 0, 10_000, 1_000,
                1_000, 400, 1, 0, 10_000, true, false, ShipManufacturingProfile.baseline(), ShipPowerProfile.capture(miningModules),
                null, Map.of(), null, assembly);
        var haulerDesign = new ShipDesign("hauler-design", "Hauler", "corp", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(driveModule.id(), solarModule.id()), "steel", 0, 6_500, 1_000,
                1_000, 120, 1, 0, 10_000, true, false, ShipManufacturingProfile.baseline(),
                ShipPowerProfile.capture(List.of(driveModule, solarModule)), null, Map.of(), null, null);
        var miner = new ShipInstance("miner", miningDesign.id(), "corp", 100, 0, 0, Map.of(), 0, "",
                ShipInstance.MODE_CONSCIOUS, ShipPowerState.empty(), null);
        var hauler = new ShipInstance("hauler", haulerDesign.id(), "corp", 100, 0, 1_000, Map.of(), 0, "",
                ShipInstance.MODE_CONSCIOUS, new ShipPowerState(Map.of(), "rp1", "uranium", 0,
                true, 1, 1, 0, 0, 0, 0, 0), null);
        var minerFleet = new Fleet("miner-fleet", "Miner", "corp", system.id(), "", 0, 0, 0,
                false, "PASSIVE", List.of(miner), FleetLocation.at(FleetLocation.Site.deepSpace(belt.id())));
        var haulerFleet = new Fleet("hauler-fleet", "Hauler", "corp", system.id(), "", 0, 0, 0,
                false, "PASSIVE", List.of(hauler), FleetLocation.at(FleetLocation.Site.deepSpace(belt.id())));
        var base = new AsteroidMiningBase("base", "Mining base", belt.id(), system.id(), "corp", 3_000,
                OreInventory.empty(), Map.of());
        var deposit = new GeologicalDeposit("vein", belt.id(), "copper_ore", 1_000, 1_000,
                1, true, "corp", assay, new AsteroidBeltPosition(10, 0, 0));
        var source = new CommercialHub("source-market", belt.id(), 0, 10_000, 0, 10,
                Map.of("copper_ore", new MarketOrder("copper_ore", 0, 0, 1, 0)));
        var buyer = new CommercialHub("buyer-market", buyerBelt.id(), 0, 10_000, 0, 10,
                Map.of("copper_ore", new MarketOrder("copper_ore", 0, 1_000, 1_000, 1)));
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(empire))
                .corporations(List.of(corporation)).shipDesigns(List.of(miningDesign, haulerDesign))
                .fleets(List.of(minerFleet, haulerFleet)).asteroidMiningBases(List.of(base))
                .geologicalDeposits(List.of(deposit)).commercialHubs(List.of(source, buyer))
                .marketAccounts(List.of(new MarketAccount(buyer.id(), 100_000)))
                .build();

        state = ShipMiningProcessor.powerAndAdvance(state.withTurn(1));
        assertEquals(1_000, state.geologicalDeposits().getFirst().remainingVolumeKg(), 1e-6);
        var order = state.shipMiningState().orders().get("miner");
        assertTrue(order.status().contains("no profitable receiver"), order.status());
        assertEquals(null, order.selectedDepositId());
        assertTrue(order.skippedDecision() != null);
        assertEquals("copper_ore", order.skippedDecision().materialId());
        assertEquals(0, state.asteroidMiningBases().getFirst().materialKg("copper_ore"), 1e-6);
    }

    @Test
    void playerMinerUsesCloserCommercialHubEvenWhenOwnedBaseExists() {
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("copper_ore"), List.of(), SolarRadiation.AU_KM * .1);
        var remoteBelt = new AsteroidBelt("remote-belt", "Remote belt", "", List.of("copper_ore"), List.of(),
                SolarRadiation.AU_KM * .2);
        var system = new SolarSystem("system", "System", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG,
                1_392_700, "yellow", List.of(), List.of(belt, remoteBelt));
        var empire = new Empire("owner", "Owner", "human", "Individualist", 100_000, 0,
                List.of("system"), List.of(), Map.of(), List.of("rocketry", "electricity", "industrial_production",
                "space_mining", "ship_mining_arrays"), List.of());
        var mining = ShipMiningModuleCatalog.module("mod_ship_mining_array");
        var solar = ShipComponentCatalog.module(ShipComponentCatalog.SOLAR_ARRAY_ID);
        var drive = PropulsionCatalog.module("mod_chemical_rocket");
        var modules = List.of(mining, solar, drive);
        var assembly = new ShipBlueprintAssembly(new ShipProductionReceipt(Map.of(), 0),
                new ShipProductionReceipt(Map.of(), 0), new ShipProductionReceipt(Map.of(), 0), List.of(
                new ShipComponentInstallation("miner/mining", mining, "ship_mining_arrays", new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/solar", solar, "solar_power", new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/drive", drive, "rocketry", new ShipProductionReceipt(Map.of(), 0), 0)));
        var design = new ShipDesign("design", "Miner", "owner", ShipRole.MINING_SHIP, "steel",
                modules.stream().map(item -> item.id()).toList(), "steel", 0, 10_000, 1_000, 1_000, 400,
                1, 0, 10_000, true, false, ShipManufacturingProfile.baseline(), ShipPowerProfile.capture(modules),
                null, Map.of(), null, assembly);
        var ship = new ShipInstance("miner", "design", "owner", 100, 0, 500, Map.of(), 0, "",
                ShipInstance.MODE_CONSCIOUS, ShipPowerState.empty(), null);
        var fleet = new Fleet("fleet", "Miner", "owner", system.id(), "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.deepSpace(belt.id())));
        var hub = new CommercialHub("market", belt.id(), 0, 20_000, 10_000, 10, Map.of(
                "copper_ore", new MarketOrder("copper_ore", 0, 1_000, 10, 1),
                "rp1_kerosene", new MarketOrder("rp1_kerosene", 2_800, 0, 1, 1),
                "liquid_oxygen", new MarketOrder("liquid_oxygen", 7_200, 0, 1, 1)));
        var remoteBase = new AsteroidMiningBase("remote-base", "Remote base", remoteBelt.id(), system.id(),
                "owner", 20_000, OreInventory.empty(), Map.of("rp1_kerosene", 2_800.0, "liquid_oxygen", 7_200.0));
        var deposit = new GeologicalDeposit("vein", belt.id(), "copper_ore", 1_000, 1_000, 1, true,
                "owner", new OreAssay(Map.of("Cu", 70.0, "Fe", 30.0)), new AsteroidBeltPosition(10, 0, 0));
        var order = new com.spaceconquest.engine.ship.ShipMiningOrder("owner", "miner", belt.id(), null,
                -1, 0, "Player order", deposit.id());
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(empire)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).commercialHubs(List.of(hub)).asteroidMiningBases(List.of(remoteBase))
                .marketAccounts(List.of(new MarketAccount(hub.id(), 1_000_000_000)))
                .geologicalDeposits(List.of(deposit)).shipMiningState(new com.spaceconquest.engine.ship.ShipMiningState(Map.of(ship.id(), order)))
                .build();
        boolean visitedDeposit = false;
        boolean returnedToHub = false;
        boolean continuedProspecting = false;
        for (int turn = 1; turn <= 40 && !continuedProspecting; turn++) {
            state = ShipMiningProcessor.powerAndAdvance(state.withTurn(turn));
            var currentOrder = state.shipMiningState().orders().get(ship.id());
            var currentFleet = ShipMiningProcessor.fleet(state, ship.id());
            visitedDeposit |= currentFleet.location().inTransit()
                    && deposit.id().equals(currentFleet.location().destination().entityId());
            returnedToHub |= currentOrder.status().startsWith("Returning to mining service point: commercial hub market");
            continuedProspecting = state.commercialHubs().getFirst().activeOrders().get("copper_ore").supplyKg() > 0
                    && currentOrder.selectedDepositId() != null && !deposit.id().equals(currentOrder.selectedDepositId());
            state = state.withFleets(new FleetProcessor().processFleetMovements(state.fleets(), List.of(), List.of()));
        }

        var servicedMiner = ShipMiningProcessor.fleet(state, ship.id()).ships().getFirst();
        assertTrue(visitedDeposit);
        assertTrue(returnedToHub);
        assertTrue(continuedProspecting, state.shipMiningState().orders().get(ship.id()).status());
        assertEquals(0, state.asteroidMiningBases().getFirst().materialKg("copper_ore"), 1e-6);
        assertTrue(state.commercialHubs().getFirst().activeOrders().get("copper_ore").supplyKg() > 0);
        assertTrue(servicedMiner.currentFuelKg() > 0);
        assertTrue(state.commercialHubs().getFirst().activeOrders().get("rp1_kerosene").supplyKg() < 2_800);
    }

    @Test
    void stationMarketMirrorsPhysicalOreAndFreightWithdrawalKeepsAssay() {
        var assay = new OreAssay(Map.of("Fe", 70.0, "Ni", 30.0));
        var inventory = new OreInventory(List.of(new OreLot("asteroid_ore", "lot-1", 100, assay)));
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("asteroid_ore"), List.of(), 400_000_000.0);
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1.0, 1.0, "yellow",
                List.of(), List.of(belt));
        var station = stationWithCargo("station", "system", "belt", "corp",
                Map.of("asteroid_ore", 100.0), inventory);
        var stationHub = new CommercialHub("station-hub", station.id(), 0, 3_000, 0, 10,
                Map.of("asteroid_ore", new MarketOrder("asteroid_ore", 0, 0, 1, 0)));
        var state = GameState.builder().solarSystems(List.of(system)).orbitalStations(List.of(station))
                .commercialHubs(List.of(stationHub)).build();

        var hub = new com.spaceconquest.engine.market.MarketDemandProcessor().refresh(state, List.of()).stream()
                .filter(item -> item.entityId().equals("station")).findFirst().orElseThrow();
        var listed = hub.activeOrders().get("asteroid_ore");
        assertEquals(100, listed.supplyKg());
        assertTrue(listed.oreInventory().assay("asteroid_ore", 100).sameComposition(assay));

        var withHub = state.withCommercialHubs(List.of(hub));
        var withdrawn = com.spaceconquest.engine.logistics.OrbitalStationFreight.replace(withHub,
                com.spaceconquest.engine.logistics.OrbitalStationFreight.remove(station, "asteroid_ore", 40));
        var remainder = withdrawn.orbitalStations().getFirst();
        var refreshedHub = new com.spaceconquest.engine.market.MarketDemandProcessor()
                .refresh(withdrawn, List.of()).getFirst();
        var refreshedOrder = refreshedHub.activeOrders().get("asteroid_ore");
        assertEquals(60, remainder.storedOreInventory().massKg("asteroid_ore"));
        assertEquals(60, refreshedOrder.supplyKg());
        assertTrue(refreshedOrder.oreInventory().assay("asteroid_ore", 60).sameComposition(assay));
    }

    @Test
    void stationMarketMirrorsRecoveredBulkMaterialsAndFreightWithdrawal() {
        var belt = new AsteroidBelt("belt", "Belt", "", List.of(), List.of(), 400_000_000.0);
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1.0, 1.0, "yellow",
                List.of(), List.of(belt));
        var station = stationWithCargo("station", "system", "belt", "corp",
                Map.of("orbital_construction_scrap", 120.0), OreInventory.empty());
        var stationHub = new CommercialHub("station-hub", station.id(), 0, 3_000, 0, 10,
                Map.of("orbital_construction_scrap", new MarketOrder("orbital_construction_scrap", 0, 0, 1, 0)));
        var state = GameState.builder().solarSystems(List.of(system)).orbitalStations(List.of(station))
                .commercialHubs(List.of(stationHub)).build();

        var hub = new com.spaceconquest.engine.market.MarketDemandProcessor().refresh(state, List.of()).stream()
                .filter(item -> item.entityId().equals("station")).findFirst().orElseThrow();
        var listed = hub.activeOrders().get("orbital_construction_scrap");
        assertEquals(120.0, listed.supplyKg(), 1e-9);

        var withHub = state.withCommercialHubs(List.of(hub));
        var withdrawnStation = com.spaceconquest.engine.logistics.OrbitalStationFreight.remove(
                station, "orbital_construction_scrap", 40.0);
        var withdrawn = com.spaceconquest.engine.logistics.OrbitalStationFreight.replace(withHub, withdrawnStation);
        var refreshed = new com.spaceconquest.engine.market.MarketDemandProcessor()
                .refresh(withdrawn, List.of()).getFirst();
        assertEquals(80.0, withdrawnStation.storedCargoKg().get("orbital_construction_scrap"), 1e-9);
        assertEquals(80.0, refreshed.activeOrders().get("orbital_construction_scrap").supplyKg(), 1e-9);
    }

    private static OrbitalStation stationWithCargo(String id, String systemId, String beltId, String ownerId,
            Map<String, Double> cargo, OreInventory ore) {
        var modules = List.of(
                freightStationModule("storage", StationModule.TYPE_STORAGE, 2_000),
                freightStationModule("hangar", StationModule.TYPE_CIVILIAN_HANGAR, 1_000),
                freightStationModule("commerce", StationModule.TYPE_COMMERCE, 0));
        return new OrbitalStation(id, "Mining station", systemId, beltId, ownerId,
                OrbitalStation.OWNERSHIP_PRIVATE_CORPORATE, 10, modules, Map.of(), 0, 0,
                100, 100, 100, 100, "steel", 0, true)
                .withCargoAndOre(cargo, ore);
    }

    @Test
    void extractionCorporationAutomaticallyAssignsAHaulerToFundedLocalDemand() {
        var assay = new OreAssay(Map.of("Fe", 70.0, "Ni", 30.0));
        var base = new AsteroidMiningBase("base", "Mining base", "source-belt", "system", "corp", 500,
                new OreInventory(List.of(new OreLot("copper_ore", "lot-1", 100, assay))));
        var sourceBelt = new AsteroidBelt("source-belt", "Source", "", List.of("copper_ore"), List.of(), 400_000_000.0);
        var targetBelt = new AsteroidBelt("target-belt", "Target", "", List.of(), List.of(), 500_000_000.0);
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1.0, 1.0, "yellow", List.of(),
                List.of(sourceBelt, targetBelt));
        var corporation = new Corporation("corp", "Extractor", "emp", "home", "EXTRACTION", 10_000,
                List.of(), List.of("hauler"), List.of());
        var design = new ShipDesign("hauler-design", "Hauler", "corp", ShipRole.CARGO_TRANSPORT, "steel", List.of(),
                "steel", 0, 100, 1_000, 100, 0, 1, 0, 0, true, false);
        var ship = new ShipInstance("hauler", design.id(), "corp", 100, 0, 100, Map.of());
        var fleet = new Fleet("fleet", "Hauler", "corp", "system", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.deepSpace("source-belt")));
        var source = new CommercialHub("source-market", "source-belt", 0, 500, 0, 10,
                Map.of("copper_ore", new MarketOrder("copper_ore", 100, 0, 1, 0,
                        base.oreInventory().take("copper_ore", 100, 100))));
        var buyer = new CommercialHub("buyer-market", "target-belt", 0, 500, 0, 10,
                Map.of("copper_ore", new MarketOrder("copper_ore", 0, 1_000, 1_000, 1)));
        var state = GameState.builder().solarSystems(List.of(system)).asteroidMiningBases(List.of(base))
                .commercialHubs(List.of(source, buyer)).corporations(List.of(corporation)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).marketAccounts(List.of(new MarketAccount("buyer-market", 100_000))).build();

        var result = new LogisticsProcessor().processTradeRoutes(state).state();
        var route = result.tradeRoutes().stream().filter(item -> item.name().startsWith("Belt freight:")).findFirst().orElseThrow();
        assertEquals("corp", route.ownerEntityId());
        assertEquals("source-market", route.originEntityId());
        assertEquals("buyer-market", route.destinationEntityId());
        assertEquals(List.of("hauler"), route.assignedFreighterIds());
    }

    @Test
    void extractionCorporationDispatchesOreStoredAtAConfiguredOrbitalStation() {
        var assay = new OreAssay(Map.of("Cu", 70.0, "Fe", 30.0));
        var targetBelt = new AsteroidBelt("target-belt", "Target", "", List.of(), List.of(), 500_000_000.0);
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of(targetBelt));
        var corporation = new Corporation("corp", "Extractor", "emp", "home", "EXTRACTION", 10_000,
                List.of(), List.of("hauler"), List.of());
        var design = new ShipDesign("hauler-design", "Hauler", "corp", ShipRole.CARGO_TRANSPORT, "steel", List.of(),
                "steel", 0, 100, 100, 0, 1, 0, 0, true, false);
        var ship = new ShipInstance("hauler", design.id(), "corp", 100, 0, 100, Map.of());
        var stationModules = List.of(
                freightStationModule("logistics", StationModule.TYPE_LOGISTICS, 0),
                freightStationModule("storage", StationModule.TYPE_STORAGE, 5_000),
                freightStationModule("hangar", StationModule.TYPE_CIVILIAN_HANGAR, 1_000),
                freightStationModule("commerce", StationModule.TYPE_COMMERCE, 0));
        var ore = new OreInventory(List.of(new OreLot("copper_ore", "lot-1", 100, assay)));
        var station = new OrbitalStation("station", "Mining station", "system", null, "corp",
                OrbitalStation.OWNERSHIP_PRIVATE_CORPORATE, 10, stationModules, Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true, List.of(), null, null, OreInventory.empty(), Map.of())
                .addOre(ore);
        var fleet = new Fleet("fleet", "Hauler", "corp", "system", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.docked("station")));
        var source = new CommercialHub("station-market", "station", 0, 5_000, 100, 10,
                Map.of("copper_ore", new MarketOrder("copper_ore", 100, 0, 1, 0, ore)));
        var buyer = new CommercialHub("buyer-market", "target-belt", 0, 5_000, 0, 10,
                Map.of("copper_ore", new MarketOrder("copper_ore", 0, 1_000, 1_000, 1)));
        var state = GameState.builder().solarSystems(List.of(system)).orbitalStations(List.of(station))
                .commercialHubs(List.of(source, buyer)).corporations(List.of(corporation)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).marketAccounts(List.of(new MarketAccount("buyer-market", 100_000))).build();

        var result = AsteroidMiningFreightPlanner.assign(state);

        var route = result.tradeRoutes().stream().findFirst().orElseThrow();
        assertEquals("station-market", route.originEntityId());
        assertEquals("buyer-market", route.destinationEntityId());
        assertEquals(List.of("hauler"), route.assignedFreighterIds());
        assertTrue(route.name().startsWith("Orbital station freight:"));
    }

    @Test
    void extractionCorporationDispatchesNonOreCargoStoredAtAnOrbitalStation() {
        var targetBelt = new AsteroidBelt("target-belt", "Target", "", List.of(), List.of(), 500_000_000.0);
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of(targetBelt));
        var corporation = new Corporation("corp", "Extractor", "emp", "home", "EXTRACTION", 10_000,
                List.of(), List.of("hauler"), List.of());
        var design = new ShipDesign("hauler-design", "Hauler", "corp", ShipRole.CARGO_TRANSPORT, "steel", List.of(),
                "steel", 0, 100, 100, 0, 1, 0, 0, true, false);
        var ship = new ShipInstance("hauler", design.id(), "corp", 100, 0, 100, Map.of());
        var stationModules = List.of(
                freightStationModule("logistics", StationModule.TYPE_LOGISTICS, 0),
                freightStationModule("storage", StationModule.TYPE_STORAGE, 5_000),
                freightStationModule("hangar", StationModule.TYPE_CIVILIAN_HANGAR, 1_000),
                freightStationModule("commerce", StationModule.TYPE_COMMERCE, 0));
        var station = new OrbitalStation("station", "Mining station", "system", null, "corp",
                OrbitalStation.OWNERSHIP_PRIVATE_CORPORATE, 10, stationModules, Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true, List.of(), null, null, OreInventory.empty(), Map.of())
                .withCargo(Map.of("steel", 100.0));
        var fleet = new Fleet("fleet", "Hauler", "corp", "system", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.docked("station")));
        var source = new CommercialHub("station-market", "station", 0, 5_000, 100, 10,
                Map.of("steel", new MarketOrder("steel", 100, 0, 1, 0)));
        var buyer = new CommercialHub("buyer-market", "target-belt", 0, 5_000, 0, 10,
                Map.of("steel", new MarketOrder("steel", 0, 1_000, 1_000, 1)));
        var state = GameState.builder().solarSystems(List.of(system)).orbitalStations(List.of(station))
                .commercialHubs(List.of(source, buyer)).corporations(List.of(corporation)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).marketAccounts(List.of(new MarketAccount("buyer-market", 100_000))).build();

        var result = AsteroidMiningFreightPlanner.assign(state);

        var route = result.tradeRoutes().stream().findFirst().orElseThrow();
        assertEquals("steel", route.materialId());
        assertEquals("station-market", route.originEntityId());
        assertEquals("buyer-market", route.destinationEntityId());
        assertEquals(List.of("hauler"), route.assignedFreighterIds());
    }

    private static StationModule freightStationModule(String id, String type, double cargoCapacityKg) {
        return new StationModule(id, id, type, 1, 0, 0, 0, Map.of(), "", 0, true,
                0, 0, cargoCapacityKg, 0);
    }

    @Test
    void corporateHaulerSelectsProfitableBaseOreAndSettlesTheAssayedSale() {
        var assay = new OreAssay(Map.of("Cu", 25.0, "Fe", 25.0, "O", 50.0));
        var ironAssay = new OreAssay(Map.of("Fe", 100.0));
        var baseInventory = new OreInventory(List.of(new OreLot("iron_ore", "iron-lot", 1_000, ironAssay),
                new OreLot("copper_ore", "lot-1", 1_000, assay)));
        var base = new AsteroidMiningBase("base", "Mining base", "belt", "system", "corp", 5_000,
                baseInventory);
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("copper_ore"), List.of());
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1.0, 1.0, "yellow", List.of(), List.of(belt));
        var remote = new SolarSystem("remote", "Remote", "", 1, 0, 0, 1.0, 1.0, "yellow", List.of(), List.of());
        var station = station("buyer-port", "remote");
        var corporation = new Corporation("corp", "Extractor", "emp", "home", "EXTRACTION", 10_000,
                List.of(), List.of("hauler"), List.of());
        var design = new ShipDesign("hauler-design", "Hauler", "corp", ShipRole.CARGO_TRANSPORT, "steel", List.of(),
                "steel", 0, 100, 1_000, 100, 0, 1, 0, 0, true, false);
        var ship = new ShipInstance("hauler", design.id(), "corp", 100, 0, 100, Map.of());
        var fleet = new Fleet("fleet", "Hauler", "corp", "system", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.deepSpace("belt")));
        var source = new CommercialHub("belt-market", "belt", 0, 5_000, 0, 10,
                Map.of("iron_ore", new MarketOrder("iron_ore", 1_000, 0, 1_000, 0,
                                new OreInventory(List.of(new OreLot("iron_ore", "iron-lot", 1_000, ironAssay)))),
                        "copper_ore", new MarketOrder("copper_ore", 1_000, 0, 50, 0,
                                new OreInventory(List.of(new OreLot("copper_ore", "lot-1", 1_000, assay))))));
        var buyer = new CommercialHub("buyer-market", station.id(), 0, 5_000, 0, 10,
                Map.of("iron_ore", new MarketOrder("iron_ore", 0, 1_000, 1, 1),
                        "copper_ore", new MarketOrder("copper_ore", 0, 1_000, 4, 1)));
        var empire = new Empire("emp", "Empire", "human", "Individualist", 100_000, 0,
                List.of("system", "remote"), List.of(), Map.of(),
                List.of("warp"), List.of());
        var state = GameState.builder().solarSystems(List.of(system, remote)).asteroidMiningBases(List.of(base))
                .orbitalStations(List.of(station)).commercialHubs(List.of(source, buyer)).empires(List.of(empire))
                .corporations(List.of(corporation)).shipDesigns(List.of(design)).fleets(List.of(fleet))
                .marketAccounts(List.of(new MarketAccount("buyer-market", 100_000))).build();
        var noWarp = new Empire("emp", "Empire", "human", "Individualist", 100_000, 0,
                List.of("system", "remote"), List.of(), Map.of(), List.of(), List.of());
        assertTrue(new LogisticsProcessor().processTradeRoutes(state.withEmpires(List.of(noWarp)))
                .state().tradeRoutes().isEmpty());
        var logistics = new LogisticsProcessor();
        var movement = new FleetProcessor();

        MarketPurchaseQueue purchases = MarketPurchaseQueue.openFor(state);
        state = logistics.processTradeRoutes(state, purchases).state();
        var route = state.tradeRoutes().getFirst();
        assertEquals(1, state.tradeRoutes().size());
        assertEquals("copper_ore", route.materialId());
        assertEquals(TradeRoute.DELIVERING, route.phase());
        assertEquals(0, purchases.availableStockKg("belt-market", "copper_ore"), 1e-8,
                "Base ore moved into a ship must be removed from same-day market availability");
        assertEquals(1_000, state.fleets().getFirst().ships().getFirst().storedCargoKg().get("copper_ore"), 1e-8);
        assertEquals(1_000, state.asteroidMiningBases().getFirst().materialKg("iron_ore"), 1e-8);
        assertEquals(0, state.asteroidMiningBases().getFirst().materialKg("copper_ore"), 1e-8);
        assertEquals(0, state.commercialHubs().getFirst().activeOrders().get("copper_ore").supplyKg(), 1e-8);

        double projectedFreightSale = -1;
        for (int day = 0; day < 10 && route.totalVolumeMovedKg() == 0; day++) {
            state = state.withFleets(movement.processFleetMovements(state.fleets(), List.of(station), List.of()));
            var carrierFleet = state.fleets().getFirst();
            if (FleetPositioning.atHub(state, carrierFleet, buyer)) {
                var carrierShip = carrierFleet.ships().getFirst();
                double carriedKg = carrierShip.storedCargoKg().getOrDefault("copper_ore", 0.0);
                var currentBuyer = state.commercialHubs().stream().filter(hub -> hub.id().equals("buyer-market"))
                        .findFirst().orElseThrow();
                projectedFreightSale = com.spaceconquest.engine.market.OrePricing.bidPrice(currentBuyer,
                        "copper_ore", carrierShip.oreInventory().assay("copper_ore", carriedKg))
                        * com.spaceconquest.engine.industry.IndustryMarketProcessor.WHOLESALE_SHARE
                        * Math.min(route.onboardKg(), carriedKg);
            }
            state = logistics.processTradeRoutes(state).state();
            route = state.tradeRoutes().getFirst();
        }
        assertEquals(1_000, route.totalVolumeMovedKg(), 1e-8);
        var delivered = state.commercialHubs().stream().filter(hub -> hub.id().equals("buyer-market"))
                .findFirst().orElseThrow().activeOrders().get("copper_ore");
        assertEquals(1_000, delivered.supplyKg(), 1e-8);
        assertTrue(delivered.oreInventory().assay("copper_ore", 1_000).sameComposition(assay));
        double remainingBuyerCash = state.marketAccounts().stream().filter(account -> account.hubId().equals("buyer-market"))
                .findFirst().orElseThrow().unsettledSalesCredits();
        double realizedSale = 100_000 - remainingBuyerCash;
        assertTrue(projectedFreightSale > 0);
        assertEquals(projectedFreightSale, realizedSale, 1e-8);
        assertEquals(20_000, remainingBuyerCash, 1e-8);
        assertEquals(0, state.fleets().getFirst().ships().getFirst().storedCargoKg().getOrDefault("copper_ore", 0.0), 1e-8);
        assertEquals(TradeRoute.RETURNING, route.phase());

        for (int day = 0; day < 10 && !FleetPositioning.atHub(state, state.fleets().getFirst(), source); day++) {
            state = state.withFleets(movement.processFleetMovements(state.fleets(), List.of(station), List.of()));
            state = logistics.processTradeRoutes(state).state();
            route = state.tradeRoutes().getFirst();
        }
        assertTrue(FleetPositioning.atHub(state, state.fleets().getFirst(), source));
        assertEquals(TradeRoute.LOADING, route.phase());

        var replacementOre = new OreInventory(List.of(new OreLot("copper_ore", "lot-2", 500, assay)));
        var stockedBase = state.asteroidMiningBases().getFirst().add(replacementOre);
        state = state.toBuilder().asteroidMiningBases(List.of(stockedBase)).build();
        state = AsteroidBaseFreight.refreshMarketStock(state, stockedBase, "copper_ore");
        state = buyerCopperOrder(state, 1_000, 2_000);

        state = state.withMarketAccounts(List.of(new MarketAccount("buyer-market", 0)));
        state = logistics.processTradeRoutes(state).state();
        route = state.tradeRoutes().getFirst();
        assertEquals(TradeRoute.LOADING, route.phase());
        assertEquals(500, state.asteroidMiningBases().getFirst().materialKg("copper_ore"), 1e-8);
        assertEquals(0, state.fleets().getFirst().ships().getFirst().storedCargoKg().getOrDefault("copper_ore", 0.0), 1e-8);

        state = state.withMarketAccounts(List.of(new MarketAccount("buyer-market", 100_000)));
        state = buyerCopperOrder(state, 1_000, 0);
        state = logistics.processTradeRoutes(state).state();
        route = state.tradeRoutes().getFirst();
        assertEquals(TradeRoute.LOADING, route.phase());
        assertEquals(500, state.asteroidMiningBases().getFirst().materialKg("copper_ore"), 1e-8);

        state = buyerCopperOrder(state, 1_000, 2_000);
        state = logistics.processTradeRoutes(state).state();
        route = state.tradeRoutes().getFirst();
        assertEquals(TradeRoute.DELIVERING, route.phase());
        assertEquals(500, state.fleets().getFirst().ships().getFirst().storedCargoKg().get("copper_ore"), 1e-8);
        assertEquals(0, state.asteroidMiningBases().getFirst().materialKg("copper_ore"), 1e-8);
    }

    @Test
    void corporateMinerUnloadsToBaseAndFreighterDeliversAssayedOre() {
        var assay = new OreAssay(Map.of("Cu", 70.0, "Fe", 30.0));
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("copper_ore"), List.of(), 400_000_000.0);
        var system = new SolarSystem("system", "System", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG,
                1_392_700, "yellow", List.of(), List.of(belt));
        var remote = new SolarSystem("remote", "Remote", "", 1, 0, 0, 1, 1, "yellow", List.of(), List.of());
        var station = station("buyer-port", "remote");
        var empire = new Empire("emp", "Empire", "human", "Individualist", 100_000, 0,
                List.of("system", "remote"), List.of(), Map.of(), List.of("warp", "rocketry", "electricity",
                "industrial_production", "space_mining", "ship_mining_arrays"), List.of());
        var corporation = new Corporation("owner", "Extractor", "emp", "home", "EXTRACTION", 10_000,
                List.of(), List.of("miner", "hauler"), List.of());
        var miningModule = ShipMiningModuleCatalog.module("mod_ship_mining_array");
        var solarModule = ShipComponentCatalog.module(ShipComponentCatalog.SOLAR_ARRAY_ID);
        var driveModule = PropulsionCatalog.module("mod_chemical_rocket");
        var fuelTankModule = PropulsionCatalog.fuelTankModule();
        var miningModules = List.of(miningModule, solarModule, driveModule, fuelTankModule);
        var minerAssembly = new ShipBlueprintAssembly(new ShipProductionReceipt(Map.of(), 0),
                new ShipProductionReceipt(Map.of(), 0), new ShipProductionReceipt(Map.of(), 0), List.of(
                new ShipComponentInstallation("miner/mining", miningModule, "ship_mining_arrays",
                        new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/solar", solarModule, "solar_power",
                        new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/drive", driveModule, "rocketry",
                        new ShipProductionReceipt(Map.of(), 0), 0),
                new ShipComponentInstallation("miner/tank", fuelTankModule, "rocketry",
                        new ShipProductionReceipt(Map.of(), 0), 0)));
        var minerDesign = new ShipDesign("miner-design", "Miner", "owner", ShipRole.MINING_SHIP, "steel",
                miningModules.stream().map(item -> item.id()).toList(), "steel", 0, 10_000, 1_000, 15_000,
                400, 1, 0, 10_000, true, false, ShipManufacturingProfile.baseline(),
                ShipPowerProfile.capture(List.of(miningModule, solarModule)), null, Map.of(), null, minerAssembly);
        var ore = new OreInventory(List.of(new OreLot("copper_ore", "copper-lot", 900, assay)));
        var miner = new ShipInstance("miner", minerDesign.id(), "owner", 100, 0, 15_000,
                Map.of("copper_ore", 900.0), 0, "", ShipInstance.MODE_CONSCIOUS,
                ShipPowerState.empty(),
                null, null, ore);
        var minerFleet = new Fleet("miner-fleet", "Miner", "owner", "system", "", 0, 0, 0,
                false, "PASSIVE", List.of(miner), FleetLocation.at(FleetLocation.Site.deepSpace("copper-lot")));
        var haulerDesign = new ShipDesign("hauler-design", "Hauler", "owner", ShipRole.CARGO_TRANSPORT, "steel",
                List.of(), "steel", 0, 100, 1_000, 100, 0, 1, 0, 0, true, false);
        var hauler = new ShipInstance("hauler", haulerDesign.id(), "owner", 100, 0, 100, Map.of());
        var haulerFleet = new Fleet("hauler-fleet", "Hauler", "owner", "system", "", 0, 0, 0,
                false, "PASSIVE", List.of(hauler), FleetLocation.at(FleetLocation.Site.deepSpace("belt")));
        var base = new AsteroidMiningBase("base", "Mining base", "belt", "system", "owner", 20_000,
                OreInventory.empty(), Map.of("rp1_kerosene", 4_200.0, "liquid_oxygen", 10_800.0));
        var source = new CommercialHub("belt-market", "belt", 0, 5_000, 0, 10,
                Map.of("copper_ore", new MarketOrder("copper_ore", 0, 0, 50, 0)));
        var buyer = new CommercialHub("buyer-market", station.id(), 0, 5_000, 0, 10,
                Map.of("copper_ore", new MarketOrder("copper_ore", 0, 1_000, 4, 1)));
        var miningOrder = new com.spaceconquest.engine.ship.ShipMiningOrder("owner", "miner", "copper-lot", null,
                -1, 900, "Target located");
        var deposit = new GeologicalDeposit("copper-lot", "belt", "copper_ore", 1_000, 100,
                1, true, "owner", assay, new AsteroidBeltPosition(10, 0, 0));
        var state = GameState.builder().solarSystems(List.of(system, remote)).empires(List.of(empire))
                .corporations(List.of(corporation))
                .shipDesigns(List.of(minerDesign, haulerDesign))
                .fleets(List.of(minerFleet, haulerFleet)).asteroidMiningBases(List.of(base))
                .orbitalStations(List.of(station)).commercialHubs(List.of(source, buyer))
                .marketAccounts(List.of(new MarketAccount("buyer-market", 100_000)))
                .geologicalDeposits(List.of(deposit))
                .shipMiningState(new com.spaceconquest.engine.ship.ShipMiningState(Map.of("miner", miningOrder))).build();

        state = com.spaceconquest.engine.ship.ShipMiningProcessor.powerAndAdvance(state.withTurn(1));
        assertEquals(0, state.geologicalDeposits().getFirst().remainingVolumeKg(), 1e-8,
                state.shipMiningState().orders().get("miner") + " fleet=" + state.fleets().getFirst().location());
        assertEquals(1_000, state.fleets().stream().filter(item -> item.id().equals("miner-fleet"))
                .findFirst().orElseThrow().ships().getFirst().storedCargoKg().get("copper_ore"), 1e-8);
        state = com.spaceconquest.engine.ship.ShipMiningProcessor.powerAndAdvance(state.withTurn(2));
        double baseFuelBeforeService = state.asteroidMiningBases().getFirst().fuelInventoryKg().values()
                .stream().mapToDouble(Double::doubleValue).sum();
        var miningMovement = new FleetProcessor();
        for (int day = 3; day <= 20 && state.asteroidMiningBases().getFirst().materialKg("copper_ore") < 1_000; day++) {
            state = state.withFleets(miningMovement.processFleetMovements(state.fleets(), List.of(station), List.of()));
            state = com.spaceconquest.engine.ship.ShipMiningProcessor.powerAndAdvance(state.withTurn(day));
        }
        assertEquals(1_000, state.asteroidMiningBases().getFirst().materialKg("copper_ore"), 1e-8,
                state.shipMiningState().orders().get("miner") + " base=" + state.asteroidMiningBases().getFirst());
        assertEquals(0, state.fleets().stream().filter(item -> item.id().equals("miner-fleet"))
                .findFirst().orElseThrow().ships().getFirst().storedCargoKg().getOrDefault("copper_ore", 0.0), 1e-8);
        var servicedMiner = state.fleets().stream().filter(item -> item.id().equals("miner-fleet"))
                .findFirst().orElseThrow().ships().getFirst();
        assertEquals(minerDesign.fuelCapacityKg(), servicedMiner.currentFuelKg(), 1e-8);
        double baseFuelAfterService = state.asteroidMiningBases().getFirst().fuelInventoryKg().values()
                .stream().mapToDouble(Double::doubleValue).sum();
        assertTrue(baseFuelAfterService < baseFuelBeforeService);
        double startingBuyerCash = state.marketAccounts().stream().filter(item -> item.hubId().equals("buyer-market"))
                .findFirst().orElseThrow().unsettledSalesCredits();
        var logistics = new LogisticsProcessor();
        var movement = new FleetProcessor();
        state = logistics.processTradeRoutes(state).state();
        var route = state.tradeRoutes().getFirst();
        assertEquals("copper_ore", route.materialId());
        for (int day = 0; day < 10 && route.totalVolumeMovedKg() == 0; day++) {
            state = state.withFleets(movement.processFleetMovements(state.fleets(), List.of(station), List.of()));
            state = logistics.processTradeRoutes(state).state();
            route = state.tradeRoutes().getFirst();
        }
        assertTrue(route.totalVolumeMovedKg() > 0);
        var delivered = state.commercialHubs().stream().filter(item -> item.id().equals("buyer-market"))
                .findFirst().orElseThrow().activeOrders().get("copper_ore");
        assertEquals(route.totalVolumeMovedKg(), delivered.supplyKg(), 1e-8);
        assertTrue(delivered.oreInventory().assay("copper_ore", delivered.supplyKg()).sameComposition(assay));
        double remainingBuyerCash = state.marketAccounts().stream().filter(item -> item.hubId().equals("buyer-market"))
                .findFirst().orElseThrow().unsettledSalesCredits();
        assertTrue(remainingBuyerCash < startingBuyerCash);
    }

    @Test
    void poweredFreightQuoteReconcilesSaleFuelAssetsAndRouteEconomics() {
        var assay = new OreAssay(Map.of("Cu", 70.0, "Fe", 30.0));
        var ore = new OreInventory(List.of(new OreLot("copper_ore", "ore-lot", 1_000, assay)));
        var stationModules = List.of(
                freightStationModule("logistics", StationModule.TYPE_LOGISTICS, 0),
                freightStationModule("storage", StationModule.TYPE_STORAGE, 100_000),
                freightStationModule("hangar", StationModule.TYPE_CIVILIAN_HANGAR, 10_000),
                freightStationModule("commerce", StationModule.TYPE_COMMERCE, 0));
        var source = new OrbitalStation("station_a", "Mining station", "a", null, "corp",
                OrbitalStation.OWNERSHIP_PRIVATE_CORPORATE, 10, stationModules, Map.of(), 0, 0,
                100, 100, 100, 100, "steel", 0, true, List.of(), null, null,
                OreInventory.empty(), Map.of()).addOre(ore);
        var target = station("station_c", "a");
        var profile = new ShipPowerProfile(0, 100, 0, 0, 0, 0, 5_000, 0, 1, 2, 0, .65,
                Map.of("rp1", new ShipPowerProfile.Fuel("rp1_kerosene", "liquid_oxygen", .28, 1.008)));
        var design = new ShipDesign("hauler-design", "Freighter", "corp", ShipRole.CARGO_TRANSPORT, "steel",
                List.of("mod_chemical_rocket"), "steel", 0, 1_000, 1_000, 1_000, 100, 1, 0,
                2_000, false, false, ShipManufacturingProfile.baseline(), profile);
        var power = new ShipPowerState(Map.of("rp1_kerosene", 1_120.0, "liquid_oxygen", 2_880.0),
                "rp1", "uranium", 0, true, 1, 1, 0, 0, 0, 0, 0);
        var ship = new ShipInstance("hauler", design.id(), "corp", 100, 0, 900, Map.of()).withPowerState(power);
        var fleet = new Fleet("fleet", "Freighter", "corp", "a", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.docked(source.id())));
        var sourceOrders = Map.of("copper_ore", new MarketOrder("copper_ore", 1_000, 0, 50, 0, ore),
                "rp1_kerosene", new MarketOrder("rp1_kerosene", 10_000, 0, 1, 0),
                "liquid_oxygen", new MarketOrder("liquid_oxygen", 10_000, 0, 1, 0));
        var sourceHub = new CommercialHub("source", source.id(), 0, 100_000, 20_100, 10, sourceOrders);
        var targetHub = new CommercialHub("destination", target.id(), 0, 100_000, 0, 10,
                Map.of("copper_ore", new MarketOrder("copper_ore", 0, 1_000, 10, 1),
                        "rp1_kerosene", new MarketOrder("rp1_kerosene", 10_000, 0, 1, 0),
                        "liquid_oxygen", new MarketOrder("liquid_oxygen", 10_000, 0, 1, 0)),
                Map.of("copper_ore", new com.spaceconquest.engine.market.HubStockTarget(0, 1_000, true)));
        var empire = new Empire("emp", "Empire", "human", "Individualist", 100_000, 0,
                List.of("a"), List.of(), Map.of(), List.of("rocketry"), List.of());
        var corporation = new Corporation("corp", "Extractor", "emp", source.id(), "EXTRACTION", 1_000_000,
                List.of(), List.of("hauler"), List.of());
        var state = GameState.builder().solarSystems(List.of(
                        new SolarSystem("a", "A", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of())))
                .orbitalStations(List.of(source, target))
                .commercialHubs(List.of(sourceHub, targetHub)).corporations(List.of(corporation)).empires(List.of(empire))
                .shipDesigns(List.of(design)).fleets(List.of(fleet)).marketAccounts(List.of(
                        new MarketAccount("source", 0), new MarketAccount("destination", 1_000_000))).build();
        double startingFuelAsset = workingFuelValue(state, fleet, sourceHub);
        assertTrue(TradeLegReadiness.inspect(state, fleet, targetHub).ready(),
                TradeLegReadiness.inspect(state, fleet, targetHub).explanation());
        var previewRoute = new TradeRoute("preview", "Preview", "corp", "source", "destination", "copper_ore",
                1_000_000_000, 0, 1_000_000_000, List.of("hauler"), 0, true);
        var previewState = state.withTradeRoutes(List.of(previewRoute));
        assertNotNull(new LogisticsProcessor().previewShipment(previewState, previewRoute, 1_000, false));
        assertNotNull(TradeShipmentSizing.quote(previewState, previewRoute, 1_000));
        var quote = AsteroidMiningFreightPlanner.bestBuyerEconomics(state, source, ore);
        assertNotNull(quote);
        assertEquals("destination", quote.buyerId());

        var logistics = new LogisticsProcessor();
        var movement = new FleetProcessor();
        double realizedSale = -1;
        for (int day = 0; day < 100 && realizedSale < 0; day++) {
            var routeBefore = state.tradeRoutes().stream().filter(item -> item.assignedFreighterIds().contains("hauler"))
                    .findFirst().orElse(null);
            var carrier = state.fleets().getFirst();
            if (routeBefore != null && TradeRoute.DELIVERING.equals(routeBefore.phase())
                    && FleetPositioning.atHub(state, carrier, targetHub)) {
                double cashBefore = state.marketAccounts().stream().filter(account -> account.hubId().equals("destination"))
                        .findFirst().orElseThrow().unsettledSalesCredits();
                state = logistics.processTradeRoutes(state).state();
                double cashAfter = state.marketAccounts().stream().filter(account -> account.hubId().equals("destination"))
                        .findFirst().orElseThrow().unsettledSalesCredits();
                realizedSale = cashBefore - cashAfter;
                break;
            }
            state = logistics.processTradeRoutes(state).state();
            state = state.withFleets(movement.processFleetMovements(state.fleets(), List.of(source, target), List.of()));
        }
        for (int day = 0; day < 100 && !FleetPositioning.atHub(state, state.fleets().getFirst(), sourceHub); day++) {
            state = logistics.processTradeRoutes(state).state();
            state = state.withFleets(movement.processFleetMovements(state.fleets(), List.of(source, target), List.of()));
        }
        var route = state.tradeRoutes().stream().filter(item -> item.totalVolumeMovedKg() > 0).findFirst().orElseThrow();
        assertEquals(quote.saleCredits() / 1_000, realizedSale / route.totalVolumeMovedKg(), .1);
        double endingFuelAsset = workingFuelValue(state, state.fleets().getFirst(), sourceHub);
        double retainedFuelValue = endingFuelAsset - startingFuelAsset;
        assertTrue(retainedFuelValue > 0, "Fuel bought before departure that remains unused is still a ship asset.");
        double assetAdjustedResult = route.cumulativeOperatingResultCredits() + retainedFuelValue;
        double realizedCostAfterFuelUse = realizedSale - assetAdjustedResult;
        double quoteConservatism = assetAdjustedResult - quote.netCredits();
        assertTrue(realizedCostAfterFuelUse >= 0);
        assertTrue(quoteConservatism >= 0 && quoteConservatism < 200,
                "The quote should conservatively reserve a modest margin above the route's realized economic cost.");
        assertTrue(quote.freightCostCredits() > realizedCostAfterFuelUse,
                "Quoted freight receipts include operating, replacement and margin reserves beyond consumed fuel.");
    }

    private double workingFuelValue(GameState state, Fleet fleet, CommercialHub market) {
        double value = 0;
        for (var ship : fleet.ships()) {
            var design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId()))
                    .findFirst().orElseThrow();
            var materials = new java.util.HashMap<String, Double>();
            var drive = PropulsionCatalog.mainDrive(design.equippedModuleIds());
            if (drive != null) materials.putAll(drive.propellantMaterials(ship.currentFuelKg()));
            ship.powerState().generatorMaterialsKg().forEach((id, kg) -> materials.merge(id, kg, Double::sum));
            for (var item : materials.entrySet()) {
                var order = market.activeOrders().get(item.getKey());
                if (order != null) value += item.getValue() * order.pricePerKg();
            }
        }
        return value;
    }

    private GameState buyerCopperOrder(GameState state, double supplyKg, double demandKg) {
        var buyer = state.commercialHubs().getLast();
        var orders = new java.util.HashMap<>(buyer.activeOrders());
        orders.put("copper_ore", new MarketOrder("copper_ore", supplyKg, demandKg, 4, 1,
                orders.get("copper_ore").oreInventory()));
        var updated = new CommercialHub(buyer.id(), buyer.entityId(), buyer.transactionTariffRate(),
                buyer.storageCapacityKg(), buyer.currentStoredWeightKg(), buyer.logisticsRangeUnits(), orders,
                buyer.stockTargets(), buyer.stockHistory(), buyer.reservedTradeFuel());
        return state.withCommercialHubs(List.of(state.commercialHubs().getFirst(), updated));
    }

    private OrbitalStation station(String id) { return station(id, "system"); }

    private OrbitalStation station(String id, String system) {
        var dockingPort = freightStationModule("docking-port", StationModule.TYPE_DOCKING_PORT, 0);
        var commerce = freightStationModule("commercial-hub", StationModule.TYPE_COMMERCE, 0);
        return new OrbitalStation(id, id, system, "", "corp", "PRIVATE_CORPORATE", 10, List.of(dockingPort, commerce), Map.of(),
                0, 0, 100, 100, 100, 100, "steel", 0, true);
    }
}
