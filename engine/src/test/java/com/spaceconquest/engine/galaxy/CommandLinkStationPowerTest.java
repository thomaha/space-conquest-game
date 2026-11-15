package com.spaceconquest.engine.galaxy;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.SensorModuleCatalog;
import com.spaceconquest.engine.ship.ShipyardTechnology;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandLinkStationPowerTest {
    @Test
    void offlineAutomatedControlCoreCannotRelayOrders() {
        var onlineCore = ShipyardTechnology.stationModuleTemplate("automated_control_core").module();
        var staffedCore = new StationModule("staffed-control", "Crewed command core", StationModule.TYPE_CONTROL,
                1, 100, 0, 0, Map.of(), "bureaucrat", 1, true, 1, 0);
        var target = station("target", "", "owner", List.of(onlineCore,
                SensorModuleCatalog.stationModule(SensorModuleCatalog.BASIC)), List.of());
        var staffedRelay = station("relay", "", "owner", List.of(staffedCore, onlineCore),
                List.of(new Population("human", Map.of(20, 10L))));
        var state = world(target, staffedRelay);

        assertTrue(CommandLinkCoverage.canReceiveStationOrders(state, target));

        var offlineRelay = station("relay", "", "owner", List.of(staffedCore, withOnline(onlineCore, false)),
                List.of(new Population("human", Map.of(20, 10L))));
        var disconnected = world(target, offlineRelay);

        assertFalse(CommandLinkCoverage.canReceiveStationOrders(disconnected, target));
    }

    private GameState world(OrbitalStation target, OrbitalStation relay) {
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.989e30,
                1_392_700, "yellow", List.of(), List.of());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        return GameState.builder().solarSystems(List.of(system)).empires(List.of(owner))
                .orbitalStations(List.of(target, relay)).build();
    }

    private OrbitalStation station(String id, String orbit, String owner, List<StationModule> modules,
                                   List<Population> population) {
        return new OrbitalStation(id, id, "sol", orbit, owner, OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                10, modules, Map.of(), 0, 0, 0, 0, 1000, 1000, "steel", 0, true, population);
    }

    private StationModule withOnline(StationModule module, boolean online) {
        return new StationModule(module.id(), module.name(), module.type(), module.slotSize(), module.dryMassKg(),
                module.powerDrawKw(), module.powerOutputKw(), module.powerStorageCapacityKwh(), module.materialInputs(),
                module.workforceProfessionId(), module.requiredWorkers(), online, online ? module.paidWorkers() : 0,
                online ? module.dailyWageCostsCredits() : 0, module.cargoCapacityKg(), module.fuelStorageCapacityKg(),
                module.habitationSupportCapacity(), module.foodProductionCapacityKgPerDay(),
                module.cultivationFacilityCapacitySlots(), module.resourceRecovery(), module.combatModule(),
                module.combatDamage(), module.powerFuelMaterialId(), module.powerFuelKgPerDay(),
                module.productionApplicationId());
    }
}
