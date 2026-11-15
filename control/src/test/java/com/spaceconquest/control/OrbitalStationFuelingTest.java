package com.spaceconquest.control;

import com.spaceconquest.control.command.RefuelShipFromStationCommand;
import com.spaceconquest.control.command.StoreShipFuelAtStationCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class OrbitalStationFuelingTest {
    @Test void hangarHoldsAndTransfersFuelWithoutUsingFreightCapacity() throws Exception {
        var state = new SensorModuleTest().world(List.of("rocketry", "rocket_engines", "space_stations", "orbital_station_assembly"));
        var initial = state.orbitalStations().getFirst();
        var hangar = ShipyardTechnology.stationModuleTemplate("small_cargo_hangar").module();
        var modules = List.of(initial.modules().getFirst(), hangar);
        var station = new OrbitalStation(initial.id(), initial.name(), initial.systemId(), initial.planetOrbitId(),
                initial.ownerEntityId(), initial.ownershipType(), initial.totalSlots(), modules, Map.of(),
                initial.currentPowerGenerationKw(), hangar.powerDrawKw(), initial.currentShieldHealth(),
                initial.maxShieldHealth(), initial.currentHullHealth(), initial.maxHullHealth(),
                initial.armorMaterialId(), initial.armorThicknessCm(), true, initial.populations(),
                initial.parkingAltitudeKm(), initial.orbitalPhaseRadians(), initial.storedOreInventory(),
                Map.of("rp1_kerosene", 200.0, "liquid_oxygen", 1000.0));
        var design = new ShipDesign("fuel-test", "Fuel test", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of("mod_chemical_rocket"), "steel", 0, 1000, 1000, 1000,
                0, 1, 0, 1000, true, false);
        var ship = new ShipInstance("ship", design.id(), "owner", 100, 0, 0,
                Map.of("liquid_oxygen", 300.0), 0, "", ShipInstance.MODE_CONSCIOUS, null, null, null);
        var fleet = new Fleet("fleet", "Fleet", "owner", "sol", "", 0, 0, 0, false,
                "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.docked(station.id())));
        state = state.toBuilder().shipDesigns(List.of(design)).fleets(List.of(fleet))
                .orbitalStations(List.of(station)).build();

        var store = new StoreShipFuelAtStationCommand("owner", "ship", station.id(), "liquid_oxygen", 300);
        var autonomousDesign = new ShipDesign(design.id(), design.name(), design.ownerEntityId(), design.role(),
                design.hullMaterialId(), List.of("mod_uncrewed_control_module"), design.armorMaterialId(),
                design.armorThicknessCm(), design.totalDryMassKg(), design.maxCargoMassKg(), design.fuelCapacityKg(),
                design.powerBalanceKw(), design.calculatedStructuralIntegrity(), design.minLaunchThrustRequiredN(),
                design.totalThrustN(), design.isValidForLaunch(), design.isProprietaryCorporateDesign(),
                design.manufacturingProfile(), design.powerProfile());
        assertFalse(store.validate(state.withShipDesigns(List.of(autonomousDesign))));
        assertTrue(store.validate(state));
        state = store.apply(state);
        assertEquals(1300, state.orbitalStations().getFirst().storedFuelKg().get("liquid_oxygen"), 1e-9);
        assertEquals(0, state.orbitalStations().getFirst().storedCargoMassKg(), 1e-9);
        assertEquals(250_000, state.orbitalStations().getFirst().cargoCapacityKg(), 1e-9);
        assertEquals(100_000, state.orbitalStations().getFirst().fuelStorageCapacityKg(), 1e-9);

        var refuel = new RefuelShipFromStationCommand("owner", "ship", station.id(), 500);
        assertTrue(refuel.validate(state));
        state = refuel.apply(state);
        assertEquals(500, state.fleets().getFirst().ships().getFirst().currentFuelKg(), 1e-9);
        assertEquals(60, state.orbitalStations().getFirst().storedFuelKg().get("rp1_kerosene"), 1e-9);
        assertEquals(940, state.orbitalStations().getFirst().storedFuelKg().get("liquid_oxygen"), 1e-9);

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var loaded = mapper.readValue(
                mapper.writeValueAsBytes(
                        com.spaceconquest.engine.SaveGame.fromGameState(state, "now", 1, "now")),
                com.spaceconquest.engine.SaveGame.class).toGameState(0, "RUNNING");
        assertEquals(state.orbitalStations().getFirst().storedFuelKg(), loaded.orbitalStations().getFirst().storedFuelKg());

        var independent = new IndependentShip(ship, "sol", 0, 0,
                FleetLocation.at(FleetLocation.Site.docked(station.id())), null);
        var independentState = state.toBuilder().fleets(List.of()).independentShips(List.of(independent))
                .orbitalStations(List.of(station)).build();
        independentState = store.apply(independentState);
        assertEquals(1300, independentState.orbitalStations().getFirst().storedFuelKg().get("liquid_oxygen"), 1e-9);
        var soloRefuel = new RefuelShipFromStationCommand("owner", "ship", station.id(), 500);
        assertTrue(soloRefuel.validate(independentState));
        independentState = soloRefuel.apply(independentState);
        assertEquals(500, independentState.independentShips().getFirst().ship().currentFuelKg(), 1e-9);
        assertTrue(independentState.fleets().isEmpty());
    }
}
