package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.PowerGridState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.ShipyardTechnology;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class OrbitalBatteryStatusTest {
    @Test
    void reportsSavedChargeAndInstalledOnlineCapacity() {
        var battery = ShipyardTechnology.stationModuleTemplate("orbital_power_storage").module();
        var station = station(List.of(battery));
        var state = GameState.builder().orbitalStations(List.of(station))
                .powerGrids(List.of(new PowerGridState("station", 0, 0, 0,
                        1000, 375, false))).build();

        var status = OrbitalBatteryStatus.forStation(state, station);

        assertEquals(375, status.storedKwh(), 1e-9);
        assertEquals(1000, status.capacityKwh(), 1e-9);
        assertEquals(200, status.chargeLimitKw(), 1e-9);
        assertEquals(400, status.dischargeLimitKw(), 1e-9);
        assertEquals("Battery charge: 375 / 1,000 kWh | charge limit: 200.0 kW | discharge limit: 400.0 kW",
                status.displayText());
    }

    @Test
    void omitsStatusWhenStationHasNoOnlineStorage() {
        var station = station(List.of());

        assertNull(OrbitalBatteryStatus.forStation(GameState.builder().build(), station));
    }

    @Test
    void ignoresCachedGridCapacityWhenNoBatteryIsInstalled() {
        var station = station(List.of());
        var state = GameState.builder().powerGrids(List.of(new PowerGridState("station", 0, 0, 0,
                1000, 375, true))).build();

        assertNull(OrbitalBatteryStatus.forStation(state, station));
    }

    @Test
    void reportsCapacityButNoTransferRateWhenInstalledBatteryIsOffline() {
        var battery = ShipyardTechnology.stationModuleTemplate("orbital_power_storage").module();
        var offlineBattery = new com.spaceconquest.engine.macrostructure.StationModule(battery.id(), battery.name(),
                battery.type(), battery.slotSize(), battery.dryMassKg(), battery.powerDrawKw(), battery.powerOutputKw(),
                battery.powerStorageCapacityKwh(), battery.materialInputs(), battery.workforceProfessionId(),
                battery.requiredWorkers(), false, battery.paidWorkers(), battery.dailyWageCostsCredits(),
                battery.cargoCapacityKg(), battery.fuelStorageCapacityKg(), battery.habitationSupportCapacity(),
                battery.foodProductionCapacityKgPerDay(), battery.cultivationFacilityCapacitySlots(),
                battery.resourceRecovery(), battery.combatModule(), battery.combatDamage(), battery.powerFuelMaterialId(),
                battery.powerFuelKgPerDay(), battery.productionApplicationId(), battery.powerStorageChargeKw(),
                battery.powerStorageDischargeKw());
        var station = station(List.of(offlineBattery));
        var state = GameState.builder().orbitalStations(List.of(station)).powerGrids(List.of(new PowerGridState(
                "station", 0, 0, 0, 1000, 375, true))).build();

        var status = OrbitalBatteryStatus.forStation(state, station);

        assertEquals(375, status.storedKwh(), 1e-9);
        assertEquals(1000, status.capacityKwh(), 1e-9);
        assertEquals(0, status.chargeLimitKw(), 1e-9);
        assertEquals(0, status.dischargeLimitKw(), 1e-9);
    }

    private OrbitalStation station(List<com.spaceconquest.engine.macrostructure.StationModule> modules) {
        return new OrbitalStation("station", "Station", "sol", "earth", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, modules, Map.of(), 0, 0,
                0, 0, 100, 100, "steel", 1, true);
    }
}
