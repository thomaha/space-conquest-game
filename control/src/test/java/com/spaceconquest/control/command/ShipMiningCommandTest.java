package com.spaceconquest.control.command;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.AsteroidBeltPosition;
import com.spaceconquest.engine.industry.GeologicalDeposit;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.ship.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ShipMiningCommandTest {
    @Test void miningOrdersAreStagedValidatedAndAppliedInQueueOrder() {
        var initial = world();
        var queue = new CommandQueue();
        var anyResource = new StartShipMiningCommand("owner", "miner", "belt", " ");

        assertTrue(anyResource.validate(initial));
        queue.submit(anyResource);
        assertTrue(initial.shipMiningState().orders().isEmpty());
        var started = queue.drainAndExecute(initial);
        var anyOrder = started.shipMiningState().orders().get("miner");
        assertNotNull(anyOrder);
        assertNull(anyOrder.preferredMaterialId());
        assertEquals("Queued", anyOrder.status());

        var rejected = new StartShipMiningCommand("owner", "miner", "belt", "cobalt_ore");
        assertFalse(rejected.validate(started));
        assertEquals(started, rejected.apply(started));
        var receipt = queue.submitTracked(rejected);
        assertEquals(started, queue.drainAndExecute(started));
        assertEquals(CommandOutcome.REJECTED, receipt.join());

        assertFalse(new CancelShipMiningCommand("intruder", "miner").validate(started));
        queue.submit(new CancelShipMiningCommand("owner", "miner"));
        assertEquals("Queued", started.shipMiningState().orders().get("miner").status());
        var cancelled = queue.drainAndExecute(started);
        assertEquals("Cancelled", cancelled.shipMiningState().orders().get("miner").status());

        var specificResource = new StartShipMiningCommand("owner", "miner", "belt", "nickel_ore");
        assertTrue(specificResource.validate(cancelled));
        queue.submit(specificResource);
        var restarted = queue.drainAndExecute(cancelled);
        assertEquals("nickel_ore", restarted.shipMiningState().orders().get("miner").preferredMaterialId());
        assertEquals(1_000, restarted.geologicalDeposits().getFirst().remainingVolumeKg(), 1e-9);
    }

    @Test void miningOrdersRejectForeignOwnersAndUnresearchedShips() {
        var state = world();
        assertFalse(new StartShipMiningCommand("intruder", "miner", "belt").validate(state));
        var unresearched = state.withEmpires(List.of(new Empire("owner", "Owner", "human", "Individualist",
                10_000, 0, List.of("system"), List.of(), Map.of(), List.of("rocketry", "electricity"), List.of())));
        assertFalse(new StartShipMiningCommand("owner", "miner", "belt").validate(unresearched));
    }

    @Test void independentShipCanReceiveMiningOrderWithoutFleetMembership() {
        var fleetState = world();
        var fleet = fleetState.fleets().getFirst();
        var independent = new IndependentShip(fleet.ships().getFirst(), fleet.currentSystemId(),
                fleet.coordinateX(), fleet.coordinateY(), fleet.location(), null);
        var state = fleetState.toBuilder().fleets(List.of()).independentShips(List.of(independent)).build();
        var command = new StartShipMiningCommand("owner", "miner", "belt");

        assertTrue(command.validate(state));
        var started = command.apply(state);
        assertEquals("Queued", started.shipMiningState().orders().get("miner").status());
        assertTrue(started.fleets().isEmpty());
        assertEquals(1, started.independentShips().size());
    }

    @Test void acceptedMiningOrderKeepsWorkingAfterAutonomousShipLosesCentralContact() {
        var initial = world();
        var fleet = initial.fleets().getFirst();
        var base = new AsteroidMiningBase("base", "Mining base", "belt", "system", "owner", 10_000,
                OreInventory.empty(), Map.of("rp1_kerosene", 280.0, "liquid_oxygen", 720.0));
        initial = initial.toBuilder().fleets(List.of(fleet)).asteroidMiningBases(List.of(base)).build();
        var started = new StartShipMiningCommand("owner", "miner", "vein").apply(initial);
        var previous = started.shipDesigns().getFirst();
        var modules = new java.util.ArrayList<>(previous.equippedModuleIds());
        modules.add("mod_uncrewed_control_module");
        var installation = new ShipComponentInstallation("miner/control", ShipComponentCatalog.module("mod_uncrewed_control_module"),
                "", new ShipProductionReceipt(Map.of(), 0), 0);
        var sourceAssembly = previous.assembly();
        var installations = new java.util.ArrayList<>(sourceAssembly.installations());
        installations.add(installation);
        var assembly = new ShipBlueprintAssembly(sourceAssembly.frame(), sourceAssembly.armor(), sourceAssembly.integration(), installations);
        var autonomous = new ShipDesign(previous.id(), previous.name(), previous.ownerEntityId(), previous.role(),
                previous.hullMaterialId(), modules, previous.armorMaterialId(), previous.armorThicknessCm(),
                previous.totalDryMassKg(), previous.maxCargoMassKg(), previous.fuelCapacityKg(), previous.powerBalanceKw(),
                previous.calculatedStructuralIntegrity(), previous.minLaunchThrustRequiredN(), previous.totalThrustN(),
                previous.isValidForLaunch(), previous.isProprietaryCorporateDesign(), previous.manufacturingProfile(),
                previous.powerProfile(), previous.sensorProfile(), previous.combatModules(), previous.hullFrame(), assembly,
                previous.missionProfile());
        var disconnected = started.withShipDesigns(List.of(autonomous));
        assertFalse(com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(disconnected, "miner"));

        var advanced = ShipMiningProcessor.powerAndAdvance(disconnected);

        assertEquals("Travelling to asteroid deposit", advanced.shipMiningState().orders().get("miner").status());
    }

    private GameState world() {
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("nickel_ore"), List.of(), SolarRadiation.AU_KM * .1);
        var system = new SolarSystem("system", "System", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG,
                1_392_700, "yellow", List.of(), List.of(belt));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 10_000, 0,
                List.of("system"), List.of(), Map.of(),
                List.of("space_mining", "ship_mining_arrays", "rocketry", "electricity", "industrial_production"), List.of());
        var mining = ShipMiningModuleCatalog.module("mod_ship_mining_array");
        var solar = ShipComponentCatalog.module(ShipComponentCatalog.SOLAR_ARRAY_ID);
        var drive = PropulsionCatalog.module("mod_chemical_rocket");
        var modules = List.of(mining, solar, drive);
        var assembly = new ShipBlueprintAssembly(new ShipProductionReceipt(Map.of(), 0),
                new ShipProductionReceipt(Map.of(), 0), new ShipProductionReceipt(Map.of(), 0), List.of(
                install("mining", mining, "ship_mining_arrays"), install("solar", solar, "solar_power"),
                install("drive", drive, "rocketry")));
        var design = new ShipDesign("design", "Miner", "owner", ShipRole.MINING_SHIP, "steel",
                modules.stream().map(ShipModule::id).toList(), "steel", 0, 10_000, 1_000, 1_000, 400,
                1, 0, 10_000, true, false, ShipManufacturingProfile.baseline(), ShipPowerProfile.capture(modules),
                null, Map.of(), null, assembly);
        var ship = new ShipInstance("miner", design.id(), "owner", 100, 0, 1_000, Map.of(), 0, "",
                ShipInstance.MODE_CONSCIOUS, ShipPowerState.empty(), null).withOreInventory(OreInventory.empty());
        var fleet = new Fleet("fleet", "Miner", "owner", system.id(), "", 0, 0, 0, false, "PASSIVE",
                List.of(ship), FleetLocation.at(FleetLocation.Site.deepSpace(belt.id())));
        var deposit = new GeologicalDeposit("vein", belt.id(), "nickel_ore", 1_000, 1_000, 1, true,
                "owner", null, new AsteroidBeltPosition(10, 0, 0));
        return GameState.builder().solarSystems(List.of(system)).empires(List.of(owner)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).geologicalDeposits(List.of(deposit)).build();
    }

    private ShipComponentInstallation install(String slot, ShipModule module, String technology) {
        return new ShipComponentInstallation("miner/" + slot, module, technology,
                new ShipProductionReceipt(Map.of(), 0), 0);
    }
}
