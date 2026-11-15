package com.spaceconquest.engine.combat;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.PowerGridState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.ShipDesign;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class StationCombatParticipantPowerTest {
    @Test
    void stationArmorMaterialAndThicknessReachSharedWeaponPenetrationResolution() {
        var steelDesign = stationCombatDesign("steel", 10);
        var inconelDesign = stationCombatDesign("inconel_alloy", 10);
        assertNotNull(steelDesign);
        assertNotNull(inconelDesign);
        assertEquals("steel", steelDesign.armorMaterialId());
        assertEquals(10, steelDesign.armorThicknessCm());
        var laser = com.spaceconquest.engine.ship.CombatModuleCatalog.module(
                com.spaceconquest.engine.ship.CombatModuleCatalog.LASER);
        double steelDamage = stationArmorHit(steelDesign, laser);
        double inconelDamage = stationArmorHit(inconelDesign, laser);
        assertTrue(inconelDamage < steelDamage);
    }

    private ShipDesign stationCombatDesign(String armorMaterial, double armorThickness) {
        var gun = com.spaceconquest.engine.ship.CombatModuleCatalog.module(
                com.spaceconquest.engine.ship.CombatModuleCatalog.GUN);
        var mount = new StationModule("weapon", "Station weapon", StationModule.TYPE_DEFENSIVE_PLATFORM,
                1, gun.dryMassKg(), gun.powerDrawKw(), 0, Map.of(), "technician", 1, true)
                .withCombatModule(gun);
        var station = new OrbitalStation("station-" + armorMaterial, "Test station", "sol", "orbit", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 1, List.of(mount), Map.of(), 0, 0, 0, 0,
                1000, 1000, armorMaterial, armorThickness, true);
        var state = GameState.builder().orbitalStations(List.of(station)).build();
        return StationCombatParticipant.designs(state).stream().findFirst().orElse(null);
    }

    private double stationArmorHit(ShipDesign design, com.spaceconquest.engine.ship.ShipModule laser) {
        var target = new com.spaceconquest.engine.ship.ShipInstance("station-target", design.id(), "empire",
                1000, 0, 0, Map.of());
        return WeaponImpactResolver.resolve(target, design,
                new com.spaceconquest.engine.ship.WeaponHit(laser, 100, 0), "ALL").hullDamage();
    }

    @Test
    void combatStartupIncludesOrbitalFactoryProcessLoadBeforeSparingIndustry() {
        var gun = com.spaceconquest.engine.ship.CombatModuleCatalog.module(
                com.spaceconquest.engine.ship.CombatModuleCatalog.GUN);
        var weapon = new StationModule("weapon", "Station gun", StationModule.TYPE_DEFENSIVE_PLATFORM,
                1, gun.dryMassKg(), gun.powerDrawKw(), 0, Map.of(), "technician", 1, true)
                .withCombatModule(gun);
        var industry = new StationModule("factory", "Orbital factory", StationModule.TYPE_ORBITAL_FACTORY,
                1, 1000, 20, 0, 0, Map.of(), "industrial_worker", 1, true,
                0, 0, 0, 0, 0, 0, 0, null, null, null, null, 0, "orbital_copper_smelting");
        var lifeSupport = new StationModule("life-support", "Life support", StationModule.TYPE_LIFE_SUPPORT,
                1, 100, 10, 0, Map.of(), "technician", 1, true);
        double moduleDemand = weapon.powerDrawKw() + industry.powerDrawKw() + lifeSupport.powerDrawKw();
        double combatLoad = StationCombatPowerDemand.moduleLoadKw(weapon);
        double generation = moduleDemand + combatLoad + 1;
        var station = new OrbitalStation("station", "Station", "sol", "orbit", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 8, List.of(weapon, industry, lifeSupport), Map.of(),
                generation, moduleDemand, 0, 0, 1000, 1000, "steel", 1, true);
        var grid = new PowerGridState(station.id(), generation, moduleDemand + 2,
                generation - moduleDemand - 2, 0, 0, false);
        var state = GameState.builder().orbitalStations(List.of(station)).powerGrids(List.of(grid)).build();

        var prepared = StationCombatParticipant.prepareForCombat(state, station.id());

        assertFalse(prepared.orbitalStations().getFirst().modules().stream()
                .filter(module -> module.id().equals("factory")).findFirst().orElseThrow().isOnline(),
                "factory process demand must be displaced when combat weapon loads exceed available generation");
        assertTrue(prepared.orbitalStations().getFirst().modules().stream()
                .filter(module -> module.id().equals("weapon")).findFirst().orElseThrow().isOnline());
        assertTrue(prepared.powerGrids().getFirst().combatIndustrySuspended());
    }

    @Test
    void recoveryUsesInstalledBatteryCapacityBeforeCalculatingSupport() {
        var control = new StationModule("control", "Control", StationModule.TYPE_CONTROL,
                1, 100, 10, 0, Map.of(), "technician", 0, true);
        var battery = new StationModule("battery", "Replacement battery", StationModule.TYPE_POWER,
                1, 100, 0, 0, 1, Map.of(), "technician", 0, true,
                0, 0, 0, 0, 0, 0, 0, null, null, null, null, 0, null, 0, 400);
        var station = new OrbitalStation("station", "Station", "sol", "", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 4, List.of(control, battery), Map.of(),
                0, 10, 0, 0, 100, 100, "steel", 1, true);
        var staleGrid = new PowerGridState(station.id(), 0, 10, -10, 500, 500, true);
        var state = GameState.builder().orbitalStations(List.of(station)).powerGrids(List.of(staleGrid)).build();

        var recovered = StationCombatParticipant.resumeAfterCombat(state, station.id());
        var grid = recovered.powerGrids().getFirst();

        assertTrue(grid.isDeficitBrownoutActive(), "one kWh cannot support the 10 kW station load for a day");
        assertEquals(1, grid.batteryCapacityKwh(), 1e-9);
        assertEquals(1, grid.currentStoredKwh(), 1e-9);
    }
}
