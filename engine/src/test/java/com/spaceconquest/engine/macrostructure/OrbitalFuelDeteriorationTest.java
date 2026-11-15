package com.spaceconquest.engine.macrostructure;

import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SaveGame;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OrbitalFuelDeteriorationTest {
    @Test
    void poweredStoragePreservesCryogenicFuel() {
        OrbitalStation station = station(true);

        OrbitalStation updated = OrbitalFuelDeterioration.advanceDay(station);

        assertEquals(1_000, updated.storedFuelKg().get("liquid_methane"), 1e-6);
        assertEquals(0, updated.storedFuelKg().getOrDefault("methane_gas", 0.0), 1e-6);
    }

    @Test
    void unconditionedFuelVaporizesAfterGraceAndMassIsCapturedAsGas() {
        OrbitalStation station = station(false);

        OrbitalStation updated = OrbitalFuelDeterioration.advanceDay(station);

        assertEquals(984.9625, updated.storedFuelKg().get("liquid_methane"), 0.01);
        assertEquals(15.0375, updated.storedFuelKg().get("methane_gas"), 0.01);
        assertEquals(1_000, updated.storedFuelMassKg(), 1e-6);
        assertEquals(24, updated.fuelPreservation().exposureHours().get("liquid_methane"), 1e-6);
    }

    @Test
    void stationFuelExposureSurvivesCurrentFormatSaveAndLoad() throws Exception {
        OrbitalStation station = OrbitalFuelDeterioration.advanceDay(station(false));
        GameState state = GameState.builder().orbitalStations(List.of(station)).build();
        ObjectMapper mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

        SaveGame save = SaveGame.fromGameState(state, "now", 1, "now");
        GameState restored = mapper.readValue(mapper.writeValueAsString(save), SaveGame.class)
                .toGameState(1, "RUNNING");

        assertEquals(station, restored.orbitalStations().getFirst());
    }

    private OrbitalStation station(boolean powered) {
        StationModule tanks = new StationModule("tank", "Propellant tanks", StationModule.TYPE_FUEL_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, powered, 0, 0, 0, 1_000);
        return new OrbitalStation("station", "Station", "sol", "orbit", "owner", "PUBLIC_STATE", 5,
                List.of(tanks), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 0, true,
                List.of(), null, 0.0, null, Map.of("liquid_methane", 1_000.0));
    }
}
