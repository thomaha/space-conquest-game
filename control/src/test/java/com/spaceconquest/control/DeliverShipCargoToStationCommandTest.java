package com.spaceconquest.control;

import com.spaceconquest.control.command.DeliverShipCargoToStationCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GalaxyGenerator;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.logistics.TradeCargo;
import com.spaceconquest.engine.logistics.TradeRoute;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.IndependentShip;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeliverShipCargoToStationCommandTest {
    @Test
    void dockedShipLoadsGasFromPhysicalStationCargoWithinCapacity() {
        GameState state = stationLoadState(Map.of("oxygen_gas", 100.0), 1000);
        var command = new com.spaceconquest.control.command.LoadShipCargoFromStationCommand(
                "ship", "station", "oxygen_gas", 25);

        assertTrue(command.validate(state));
        GameState loaded = command.apply(state);

        assertEquals(75, loaded.orbitalStations().getFirst().storedCargoKg().get("oxygen_gas"), 1e-9);
        assertEquals(25, loaded.fleets().getFirst().ships().getFirst().storedCargoKg().get("oxygen_gas"), 1e-9);
    }

    @Test
    void cargoTransferIsRejectedWhenAnotherShipOccupiesTheOnlyDockingPort() {
        GameState state = stationLoadState(Map.of("oxygen_gas", 100.0), 1000);
        var station = state.orbitalStations().getFirst();
        var design = state.shipDesigns().getFirst();
        var otherShip = new ShipInstance("a-second-ship", design.id(), "empire", 100, 0, 0,
                Map.of(), 1, "human", ShipInstance.MODE_CONSCIOUS);
        var otherFleet = new Fleet("a-second-fleet", "Second ship", "empire", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(otherShip), FleetLocation.at(FleetLocation.Site.docked(station.id())));
        state = state.withFleets(java.util.stream.Stream.concat(state.fleets().stream(),
                java.util.stream.Stream.of(otherFleet)).toList());
        var command = new com.spaceconquest.control.command.LoadShipCargoFromStationCommand(
                "ship", station.id(), "oxygen_gas", 25);

        assertFalse(command.validate(state));
        assertEquals(100, state.orbitalStations().getFirst().storedCargoKg().get("oxygen_gas"), 1e-9);
    }

    @Test
    void staffedDocksideCanLoadSuppliesOntoUncommandableDisabledShip() {
        GameState state = stationLoadState(Map.of("oxygen_gas", 100.0), 1000);
        var design = state.shipDesigns().getFirst();
        var autonomous = new ShipDesign(design.id(), design.name(), design.ownerEntityId(), design.role(),
                design.hullMaterialId(), List.of("mod_uncrewed_control_module"), design.armorMaterialId(),
                design.armorThicknessCm(), design.totalDryMassKg(), design.maxCargoMassKg(), design.fuelCapacityKg(),
                design.powerBalanceKw(), design.calculatedStructuralIntegrity(), 0, 0, false, false);
        var ship = new ShipInstance("ship", design.id(), "empire", 0, 0, 0, Map.of(), 0, "",
                ShipInstance.MODE_CONSCIOUS);
        var fleet = state.fleets().getFirst().withShips(List.of(ship));
        state = state.withShipDesigns(List.of(autonomous)).withFleets(List.of(fleet));
        assertFalse(com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, ship.id()));

        var command = new com.spaceconquest.control.command.LoadShipCargoFromStationCommand(
                ship.id(), "station", "oxygen_gas", 25);
        assertTrue(command.validate(state));
        assertEquals(25, command.apply(state).fleets().getFirst().ships().getFirst()
                .storedCargoKg().get("oxygen_gas"), 1e-9);
    }

    @Test
    void dockedShipCannotLoadBeyondCargoCapacityOrFromAnotherOwner() {
        GameState full = stationLoadState(Map.of("oxygen_gas", 100.0), 20)
                .withFleets(List.of(new Fleet("fleet", "Ship", "empire", "sol", "", 0, 0, 0,
                        false, "PASSIVE", List.of(new ShipInstance("ship", "design", "empire", 100,
                        0, 0, Map.of("steel", 20.0), 1, "human", ShipInstance.MODE_CONSCIOUS)),
                        FleetLocation.at(FleetLocation.Site.docked("station")))));
        var command = new com.spaceconquest.control.command.LoadShipCargoFromStationCommand(
                "ship", "station", "oxygen_gas", 1);
        assertFalse(command.validate(full));

        GameState owned = stationLoadState(Map.of("oxygen_gas", 100.0), 1000);
        var station = owned.orbitalStations().getFirst();
        var foreign = new OrbitalStation(station.id(), station.name(), station.systemId(), station.planetOrbitId(),
                "foreign", station.ownershipType(), station.totalSlots(), station.modules(), station.storedCargoKg(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        assertFalse(command.validate(owned.withOrbitalStations(List.of(foreign))));
    }

    @Test
    void stationLoadingPreservesOreAssayAndOrigin() {
        var assay = new OreAssay(Map.of("iron", 68.0, "oxygen", 32.0));
        var ore = new OreInventory(List.of(new OreLot("iron_ore", "deposit-9", 100, assay)));
        GameState state = stationLoadState(Map.of("iron_ore", 100.0), 1000);
        var originalStation = state.orbitalStations().getFirst();
        var station = originalStation.withCargoAndOre(originalStation.storedCargoKg(), ore);
        state = state.withOrbitalStations(List.of(station));
        var command = new com.spaceconquest.control.command.LoadShipCargoFromStationCommand(
                "ship", "station", "iron_ore", 40);

        GameState loaded = command.apply(state);
        var shipOre = loaded.fleets().getFirst().ships().getFirst().oreInventory();
        assertEquals(40, shipOre.massKg("iron_ore"), 1e-9);
        assertEquals("deposit-9", shipOre.lots().getFirst().originId());
        assertTrue(assay.sameComposition(shipOre.lots().getFirst().assay()));
        assertEquals(60, loaded.orbitalStations().getFirst().storedOreInventory().massKg("iron_ore"), 1e-9);
    }

    private GameState stationLoadState(Map<String, Double> stock, double shipCargoCapacityKg) {
        var storage = new StationModule("storage", "Cargo storage", StationModule.TYPE_STORAGE, 1,
                100, 0, 0, Map.of(), "", 0, true, 0, 0, 1000, 0, 0);
        var station = new OrbitalStation("station", "Orbital station", "sol", "earth", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 5, List.of(storage, dockingPort()), stock,
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var design = new ShipDesign("design", "Crewed ship", "empire", ShipRole.CARGO_TRANSPORT,
                "steel", List.of("mod_crewed_command_capsule"), "steel", 0, 100, shipCargoCapacityKg,
                0, 0, 1, 0, 0, true, false);
        var ship = new ShipInstance("ship", design.id(), "empire", 100, 0, 0, Map.of(), 1,
                "human", ShipInstance.MODE_CONSCIOUS);
        var fleet = new Fleet("fleet", "Ship", "empire", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship)).withLocation(FleetLocation.at(FleetLocation.Site.docked("station")));
        return GameState.builder().shipDesigns(List.of(design)).fleets(List.of(fleet))
                .orbitalStations(List.of(station)).build();
    }

    private StationModule dockingPort() {
        return new StationModule("docking-port", "Docking port", StationModule.TYPE_DOCKING_PORT,
                1, 100, 0, 0, Map.of(), "", 0, true, 0, 0, 0, 0, 0);
    }

    @Test
    void contemporaryResearchOrbitalAcceptsProvisionResupplyWithoutMarketServices() throws Exception {
        var opening = new GalaxyGenerator().generateGameState(1, 1, GameStartScenario.PRE_SPACE_FLIGHT);
        var station = opening.orbitalStations().getFirst();
        double openingSupplies = station.storedCargoMassKg();
        var dockedFleet = opening.fleets().stream().filter(item -> item.ownerEntityId().equals(station.ownerEntityId())
                && item.location().isAt(FleetLocation.Site.docked(station.id()))).findFirst().orElseThrow();
        var ship = dockedFleet.ships().getFirst().withCargo(Map.of("food_matrix", 4000.0));
        var resupplyFleet = dockedFleet.withShips(List.of(ship));
        var state = opening.withFleets(opening.fleets().stream().map(item -> item.id().equals(dockedFleet.id())
                ? resupplyFleet : item).toList());
        var command = new DeliverShipCargoToStationCommand(ship.id(), station.id());

        assertTrue(command.validate(state));
        var updated = command.apply(state);

        assertEquals(3000.0, updated.orbitalStations().getFirst().storedCargoMassKg(), 1e-6);
        assertEquals(4000.0 - (3000.0 - openingSupplies), updated.fleets().stream()
                .filter(item -> item.id().equals(resupplyFleet.id())).findFirst().orElseThrow()
                .ships().getFirst().storedCargoKg().get("food_matrix"), 1e-6);
        assertFalse(updated.commercialHubs().stream().anyMatch(hub -> hub.entityId().equals(station.id())));
    }

    @Test
    void contemporaryStartIncludesAResearchableAndPhysicallyDockedResupplyCraft() throws Exception {
        var opening = new GalaxyGenerator().generateGameState(1, 1, GameStartScenario.PRE_SPACE_FLIGHT);
        var station = opening.orbitalStations().getFirst();
        var fleet = opening.fleets().stream().filter(item -> item.ownerEntityId().equals(station.ownerEntityId())
                && item.location().isAt(FleetLocation.Site.docked(station.id()))).findFirst().orElseThrow();
        var ship = fleet.ships().getFirst();
        var design = opening.shipDesigns().stream().filter(item -> item.id().equals(ship.designId())).findFirst().orElseThrow();
        assertTrue(opening.empires().stream().filter(empire -> empire.id().equals(station.ownerEntityId())).findFirst()
                .orElseThrow().unlockedTechIds().containsAll(List.of("rocket_engines", "rocket_propellant_tanks",
                        "pressurized_cargo_holds", "uncrewed_control_module_production")));
        assertTrue(design.equippedModuleIds().contains("mod_uncrewed_control_module"));
        assertTrue(ship.currentFuelKg() > 0);

        var readyStation = station.withCargoAndOre(Map.of(), OreInventory.empty());
        var ready = opening.withOrbitalStations(List.of(readyStation));
        var command = new DeliverShipCargoToStationCommand(ship.id(), station.id());
        double cargoBefore = ship.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum();
        assertTrue(command.validate(ready));
        var supplied = command.apply(ready);

        assertTrue(supplied.orbitalStations().getFirst().storedCargoKg().getOrDefault("food_matrix", 0.0) > 0);
        double cargoAfter = supplied.fleets().getFirst().ships().getFirst().storedCargoKg().values()
                .stream().mapToDouble(Double::doubleValue).sum();
        assertTrue(cargoAfter < cargoBefore);
        assertFalse(supplied.commercialHubs().stream().anyMatch(hub -> hub.entityId().equals(station.id())));
    }

    @Test
    void cargoDeliveryPreservesOreAssayAndProvenance() {
        var assay = new OreAssay(Map.of("iron", 68.0, "oxygen", 32.0));
        var ore = new OreInventory(List.of(new OreLot("iron_ore", "deposit-7", 500,
                assay)));
        var ship = new ShipInstance("miner", "miner-design", "empire", 100, 0, 0,
                Map.of("iron_ore", 500.0), 0, "", "CONSCIOUS", null, null, null, ore);
        var dockedShip = new IndependentShip(ship, "sol", 0, 0,
                FleetLocation.at(FleetLocation.Site.docked("station")), "ALL");
        var storage = new StationModule("storage", "Cargo storage", StationModule.TYPE_STORAGE, 1,
                100, 0, 0, Map.of(), "", 0, true, 0, 0, 1000, 0, 0, 0, 0, null, null, null);
        var station = new OrbitalStation("station", "Mining station", "sol", "earth", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 5, List.of(storage, dockingPort()), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var state = GameState.builder().orbitalStations(List.of(station))
                .independentShips(List.of(dockedShip)).build();

        var command = new DeliverShipCargoToStationCommand(ship.id(), station.id());
        assertTrue(command.validate(state));
        var updated = command.apply(state);

        var storedOre = updated.orbitalStations().getFirst().storedOreInventory();
        assertEquals(500, storedOre.massKg("iron_ore"), 1e-6);
        assertEquals("deposit-7", storedOre.lots().getFirst().originId());
        assertTrue(assay.sameComposition(storedOre.lots().getFirst().assay()));
        assertEquals(0, updated.independentShips().getFirst().ship().oreInventory().massKg("iron_ore"), 1e-6);
    }

    @Test
    void stationUnloadingLeavesCommittedFreightAboard() {
        var state = stationLoadState(Map.of(), 1000);
        var fleet = state.fleets().getFirst();
        var original = fleet.ships().getFirst();
        var ship = original.withCargo(Map.of("steel", 20.0));
        fleet = fleet.withShips(List.of(ship));
        var route = new TradeRoute("market-route", "Steel delivery", "empire", "origin", "destination",
                "steel", 20, 0, 100, List.of(ship.id()), 0, true)
                .withLoadedManifest(Map.of("steel", new TradeCargo(15, 30)));
        state = state.withFleets(List.of(fleet)).withTradeRoutes(List.of(route));
        var command = new DeliverShipCargoToStationCommand(ship.id(), "station");

        assertTrue(command.validate(state));
        var unloaded = command.apply(state);

        assertEquals(5, unloaded.orbitalStations().getFirst().storedCargoKg().get("steel"), 1e-9);
        assertEquals(15, unloaded.fleets().getFirst().ships().getFirst().storedCargoKg().get("steel"), 1e-9);
        assertEquals(15, unloaded.tradeRoutes().getFirst().onboardKg(), 1e-9);
        assertEquals(new TradeCargo(15, 30), unloaded.tradeRoutes().getFirst().cargoManifest().get("steel"));
    }

    @Test
    void dockedAutomatedShipCanUnloadCargoWithoutRemoteCommandLink() {
        var design = new ShipDesign("autonomous", "Autonomous freighter", "empire", ShipRole.CARGO_TRANSPORT,
                "steel", List.of("mod_uncrewed_control_module"), "steel", 0, 1000, 0, 0, 0,
                1, 0, 0, false, false);
        var ship = new ShipInstance("freighter", design.id(), "empire", 100, 0, 0, Map.of("steel", 20.0));
        var dockedShip = new IndependentShip(ship, "sol", 0, 0,
                FleetLocation.at(FleetLocation.Site.docked("station")), "ALL");
        var storage = new StationModule("storage", "Cargo storage", StationModule.TYPE_STORAGE, 1,
                100, 0, 0, Map.of(), "", 0, true, 0, 0, 1000, 0, 0, 0, 0, null, null, null);
        var station = new OrbitalStation("station", "Port", "sol", "earth", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 5, List.of(storage, dockingPort()), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var state = GameState.builder().shipDesigns(List.of(design)).orbitalStations(List.of(station))
                .independentShips(List.of(dockedShip)).build();

        var delivery = new DeliverShipCargoToStationCommand(ship.id(), station.id());
        assertTrue(delivery.validate(state));
        assertEquals(20, delivery.apply(state).orbitalStations().getFirst().storedCargoKg().get("steel"), 1e-9);
    }
}
