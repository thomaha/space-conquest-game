package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GalaxyGenerator;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.logistics.LaunchService;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.LocalTravel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StartingOrbitalAssetsTest {
    @Test
    void contemporaryStartSeedsOperationalOrbitAndRocketSupplyAtEachHomePlanet() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 1, GameStartScenario.PRE_SPACE_FLIGHT);
        var empire = state.empires().getFirst();
        var system = state.solarSystems().stream().filter(item -> empire.controlledSystemIds().contains(item.id()))
                .findFirst().orElseThrow();
        Planet home = homePlanet(system);
        assertFalse(system.asteroidBelts().isEmpty(),
                "the contemporary cradle system should offer at least one asteroid mining target");
        double homeFlux = com.spaceconquest.engine.SolarRadiation.factor(system, home.distance());
        if (com.spaceconquest.engine.SolarRadiation.luminosity(system) > 0) {
            assertTrue(homeFlux >= 1.0 / (1.37 * 1.37) - 1e-9,
                    "the contemporary cradle world should receive habitable-zone stellar flux");
            assertTrue(homeFlux <= 1.0 / (0.95 * 0.95) + 1e-9,
                    "the contemporary cradle world should remain inside the generated habitable zone");
        }

        var station = state.orbitalStations().stream().filter(item -> item.ownerEntityId().equals(empire.id()))
                .findFirst().orElseThrow();
        assertEquals(system.id(), station.systemId());
        assertEquals(home.id(), station.planetOrbitId());
        assertEquals(state.empires().size(), state.orbitalStations().size());
        var moduleIds = state.orbitalStations().stream().flatMap(item -> item.modules().stream())
                .map(StationModule::id).toList();
        assertEquals(moduleIds.size(), new java.util.HashSet<>(moduleIds).size());
        for (var otherEmpire : state.empires()) {
            var otherSystem = state.solarSystems().stream()
                    .filter(item -> item.id().equals(otherEmpire.controlledSystemIds().getFirst()))
                    .findFirst().orElseThrow();
            var otherHome = homePlanet(otherSystem);
            assertTrue(state.orbitalStations().stream().anyMatch(item -> item.ownerEntityId().equals(otherEmpire.id())
                    && item.systemId().equals(otherSystem.id()) && item.planetOrbitId().equals(otherHome.id())));
        }
        assertTrue(station.isOperational());
        assertTrue(station.modules().stream().anyMatch(module -> StationModule.TYPE_SOLAR_ARRAY.equals(module.type())));
        assertTrue(station.modules().stream().mapToDouble(StationModule::powerStorageCapacityKwh).sum() > 0,
                "The starting orbital needs stored power available for docked shuttle charging.");
        assertTrue(station.modules().stream().anyMatch(module -> StationModule.TYPE_THEORETICAL_PHYSICS_LAB.equals(module.type())));
        assertTrue(station.habitationCapacity() >= 6);
        assertEquals(6, station.populations().stream().mapToLong(com.spaceconquest.engine.Population::totalCount).sum());
        assertTrue(station.storedCargoMassKg() > 0, "the opening crew needs a physical provisions reserve");
        assertEquals(3000.0, station.cargoCapacityKg(), "provisions must fit for a small crew between resupply missions");
        assertEquals(3000.0, station.marketStorageCapacityKg(), "storage does not create a market without a commercial hub");
        assertFalse(station.modules().stream().anyMatch(module -> StationModule.TYPE_COMMERCE.equals(module.type())
                || StationModule.TYPE_CIVILIAN_HANGAR.equals(module.type())
                || StationModule.TYPE_MILITARY_HANGAR.equals(module.type())));
        assertTrue(station.modules().stream().anyMatch(module -> StationModule.TYPE_STORAGE.equals(module.type())
                && module.fuelStorageCapacityKg() == 0));
        assertFalse(state.commercialHubs().stream().anyMatch(hub -> hub.entityId().equals(station.id())));

        assertTrue(empire.unlockedTechIds().contains("space_stations"));
        assertTrue(empire.unlockedTechIds().containsAll(java.util.List.of("rocket_engines",
                "rocket_propellant_tanks", "pressurized_cargo_holds", "uncrewed_control_module_production")));
        var resupplyFleet = state.fleets().stream().filter(fleet -> fleet.ownerEntityId().equals(empire.id())
                && fleet.location().isAt(com.spaceconquest.engine.ship.FleetLocation.Site.docked(station.id())))
                .findFirst().orElseThrow(() -> new AssertionError("the opening orbital needs an actual docked resupply vessel"));
        var resupplyShip = resupplyFleet.ships().getFirst();
        var resupplyDesign = state.shipDesigns().stream().filter(design -> design.id().equals(resupplyShip.designId()))
                .findFirst().orElseThrow();
        assertTrue(resupplyDesign.equippedModuleIds().contains("mod_cargo_vault"));
        assertEquals(com.spaceconquest.engine.ship.ShipMissionProfile.ORBITAL_FREIGHT_SHUTTLE,
                resupplyDesign.missionProfile());
        assertEquals("frci_silica_tps_tile_stock", resupplyDesign.returnProtectionMaterialId());
        assertTrue(resupplyDesign.assembly().returnProtection().materialsKg()
                .containsKey("frci_silica_tps_tile_stock"));
        assertTrue(resupplyDesign.fuelCapacityKg() > 0);
        assertTrue(resupplyDesign.totalThrustN() > 0, "the resupply vessel should have its own maneuvering propulsion");
        assertTrue(resupplyShip.currentFuelKg() > 0);
        double outboundPropellant = LocalTravel.requiredPropellantKg(state, resupplyDesign, resupplyShip,
                FleetLocation.Site.surface(home.id()), FleetLocation.Site.docked(station.id()));
        double returnPropellant = LocalTravel.requiredPropellantKg(state, resupplyDesign, resupplyShip,
                FleetLocation.Site.docked(station.id()), FleetLocation.Site.surface(home.id()));
        assertTrue(resupplyShip.currentFuelKg() >= (outboundPropellant + returnPropellant) * 1.10,
                "opening shuttle fuel must cover its loaded surface-to-orbit delivery and return with a reserve");
        assertSame(state, com.spaceconquest.engine.ship.ShipFueling.refuel(
                state, resupplyShip.id(), station.id(), 100),
                "the docking vent has no market or hangar fuel service");
        assertTrue(resupplyShip.storedCargoKg().getOrDefault("food_matrix", 0.0) > 0);
        assertTrue(resupplyShip.storedCargoKg().getOrDefault("purified_water", 0.0) > 0);
        assertTrue(resupplyShip.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum()
                <= resupplyDesign.maxCargoMassKg());
        double launchPayloadKg = resupplyShip.currentFuelKg() + resupplyShip.storedCargoKg().values().stream()
                .mapToDouble(Double::doubleValue).sum();
        var shipLaunch = LaunchService.choose(state, home.id(), empire.id(), launchPayloadKg,
                false, true, resupplyDesign.totalDryMassKg(), LaunchService.Mode.ROCKET);
        assertNotNull(shipLaunch, "the starting rocket service should be able to launch the cargo spacecraft");
        assertTrue(state.industrialFacilities().stream().anyMatch(facility -> facility.planetId().equals(home.id())
                && facility.applicationId().equals("cargo_terminal")));
        var launchPad = state.industrialFacilities().stream().filter(facility -> facility.planetId().equals(home.id())
                && facility.applicationId().equals("cargo_terminal")).findFirst().orElseThrow();
        assertTrue(state.industryAccounts().stream().anyMatch(account -> account.facilityId().equals(launchPad.id())
                && account.publicSubsidyEnabled() && account.paidWorkers() == launchPad.allocatedWorkers()));
        assertTrue(com.spaceconquest.engine.industry.OperatingReservePolicy.forApplication("cargo_terminal")
                .automaticFunding(), "the public launch service should recover working capital from its owner's treasury");
        assertTrue(state.industrialFacilities().stream().anyMatch(facility -> facility.planetId().equals(home.id())
                && facility.applicationId().equals("solar_panel_manufacturing")));
        assertTrue(empire.unlockedTechIds().contains("solar_panel_manufacturing"));

        var plan = LaunchService.choose(state, home.id(), empire.id(), 100_000.0, false, false, 0.0,
                LaunchService.Mode.ROCKET);
        assertNotNull(plan, "the opening rocket service should be able to deliver a substantial cargo load");
        assertEquals(100_000.0, plan.payloadKg());
        assertTrue(plan.fuelKg() > 0);
    }

    @Test
    void openingOrbitalRunsLifeSupportWaterAndOxygenRecoveryOnTheDailyTick() {
        var engine = new com.spaceconquest.engine.SpaceConquestEngine(GameStartScenario.PRE_SPACE_FLIGHT);
        var stationId = engine.getGameState().orbitalStations().stream()
                .filter(station -> station.name().contains("research"))
                .map(com.spaceconquest.engine.macrostructure.OrbitalStation::id).findFirst().orElseThrow();

        engine.stepTurn();

        var station = engine.getGameState().orbitalStations().stream()
                .filter(item -> item.id().equals(stationId)).findFirst().orElseThrow();
        assertTrue(station.storedCargoKg().getOrDefault("household_wastewater_residue", 0.0) > 0,
                "station residents should produce stored wastewater residue from their provisions");
        assertTrue(station.storedCargoKg().getOrDefault("methane_gas", 0.0) > 0,
                "station life support should retain methane from recovered breathing oxygen");
    }

    @Test
    void contemporaryResupplyCraftUsesOrbitalPowerStorageInsteadOfItsOwnSolarArray() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 1, GameStartScenario.PRE_SPACE_FLIGHT);
        var engine = new com.spaceconquest.engine.SpaceConquestEngine(GameStartScenario.PRE_SPACE_FLIGHT);
        engine.applyGameState(state);
        var fleet = state.fleets().stream().filter(item -> item.name().contains("cargo spacecraft"))
                .findFirst().orElseThrow();

        engine.stepTurn();

        var current = engine.getGameState();
        var poweredShip = current.fleets().stream()
                .filter(item -> item.id().equals(fleet.id())).findFirst().orElseThrow().ships().getFirst();
        var design = current.shipDesigns().stream().filter(item -> item.id().equals(poweredShip.designId()))
                .findFirst().orElseThrow();
        assertFalse(design.equippedModuleIds().contains("mod_solar_array"),
                "The opening shuttle relies on port recharge rather than a modeled onboard panel.");
        assertEquals(0, poweredShip.powerState().batteryChargeKwh(), 1e-6,
                "A docked shuttle should not gain charge without an order that needs it.");
        assertTrue(current.powerGrids().stream().anyMatch(grid -> grid.entityId().equals(
                current.orbitalStations().getFirst().id()) && grid.currentStoredKwh() > 0),
                "The station should store its own solar surplus for docked shuttle charging.");
    }

    private Planet homePlanet(SolarSystem system) {
        return system.planets().stream().filter(planet -> !planet.populations().isEmpty())
                .max(java.util.Comparator.comparingLong(planet -> planet.populations().stream()
                        .mapToLong(population -> population.totalCount()).sum())).orElseThrow();
    }
}
