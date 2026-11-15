package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.PowerGridState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.CombatModuleCatalog;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrbitalCombatPowerStatusTest {
    @Test
    void reportsRatedCombatDemandAndBatterySupportBeyondGeneration() {
        var gun = CombatModuleCatalog.module(CombatModuleCatalog.GUN);
        var stationGun = new StationModule("gun", "Gun", StationModule.TYPE_DEFENSIVE_PLATFORM,
                1, gun.dryMassKg(), gun.powerDrawKw(), 0, Map.of(), "technician", 1, true)
                .withCombatModule(gun);
        var station = station(List.of(stationGun), gun.powerDrawKw(), 40);
        var state = GameState.builder().powerGrids(List.of(new PowerGridState("station", 40,
                2, 38, 100, 75, false, 1.25))).build();

        var status = OrbitalCombatPowerStatus.forStation(state, station);

        assertEquals(62, status.projectedDemandKw(), 1e-9);
        assertEquals(40, status.generationKw(), 1e-9);
        assertEquals(22, status.requiredBatterySupportKw(), 1e-9);
        assertEquals(1.25, status.batteryUsedLastUpdateKwh(), 1e-9);
        assertFalse(status.emergencyPowerActive());
        assertTrue(status.displayText().contains("battery support required at rated load"));
        assertTrue(status.displayText().contains("battery used in latest combat update: 1.25 kWh"));
        assertTrue(status.displayText().contains("emergency power/brownout: inactive"));
    }

    @Test
    void reportsEmergencyPowerDuringCombatBrownout() {
        var gun = CombatModuleCatalog.module(CombatModuleCatalog.GUN);
        var stationGun = new StationModule("gun", "Gun", StationModule.TYPE_DEFENSIVE_PLATFORM,
                1, gun.dryMassKg(), gun.powerDrawKw(), 0, Map.of(), "technician", 1, true)
                .withCombatModule(gun);
        var station = station(List.of(stationGun), gun.powerDrawKw(), 0);
        var state = GameState.builder().powerGrids(List.of(new PowerGridState("station", 0,
                2, -2, 100, 75, true, 1.25))).build();

        var status = OrbitalCombatPowerStatus.forStation(state, station);

        assertTrue(status.emergencyPowerActive());
        assertTrue(status.displayText().contains("emergency power/brownout: ACTIVE"));
    }

    @Test
    void reportsApplicationDefinedBatteryDischargeLimit() {
        var gun = CombatModuleCatalog.module(CombatModuleCatalog.GUN);
        var stationGun = new StationModule("gun", "Gun", StationModule.TYPE_DEFENSIVE_PLATFORM,
                1, gun.dryMassKg(), gun.powerDrawKw(), 0, Map.of(), "technician", 1, true)
                .withCombatModule(gun);
        var battery = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_power_storage").module();
        var station = station(List.of(stationGun, battery), gun.powerDrawKw(), 0);

        var status = OrbitalCombatPowerStatus.forStation(GameState.builder().build(), station);

        assertEquals(400, status.availableBatteryDischargeKw(), 1e-9);
        assertTrue(status.displayText().contains("installed battery discharge limit: 400.0 kW"));
    }

    @Test
    void includesPoweredDrawWhenInstalledCombatModuleIsOffline() {
        var gun = CombatModuleCatalog.module(CombatModuleCatalog.GUN);
        var stationGun = new StationModule("gun", "Gun", StationModule.TYPE_DEFENSIVE_PLATFORM,
                1, gun.dryMassKg(), gun.powerDrawKw(), 0, Map.of(), "technician", 1, false)
                .withCombatModule(gun);
        var station = station(List.of(stationGun), 0, 40);

        var status = OrbitalCombatPowerStatus.forStation(GameState.builder().build(), station);

        assertEquals(62, status.projectedDemandKw(), 1e-9);
        assertEquals(22, status.requiredBatterySupportKw(), 1e-9);
    }

    @Test
    void omitsCombatDemandForStationsWithoutCombatSystems() {
        assertNull(OrbitalCombatPowerStatus.forStation(GameState.builder().build(), station(List.of(), 0, 40)));
    }

    private OrbitalStation station(List<StationModule> modules, double demandKw, double generationKw) {
        return new OrbitalStation("station", "Station", "sol", "earth", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, modules, Map.of(), generationKw, demandKw,
                0, 0, 100, 100, "steel", 1, true);
    }
}
