package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.industry.PowerGridState;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrbitalStationPowerProcessorTest {
    @Test
    void dailySurplusChargesStationBatteryButNeverPastCapacity() {
        var station = station(60, true);
        var grid = new PowerGridState(station.id(), 60, 30, 30, 100, 40, false);

        var result = process(station, grid);

        assertEquals(100, result.powerGrids().getFirst().batteryCapacityKwh(), 1e-9);
        assertEquals(100, result.powerGrids().getFirst().currentStoredKwh(), 1e-9);
    }

    @Test
    void dailyBatteryChargingRespectsItsDeclaredRate() {
        var station = station(60, true, 1);
        var grid = new PowerGridState(station.id(), 60, 30, 30, 100, 40, false);

        var result = process(station, grid);

        assertEquals(61.6, result.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "the 1 kW input limit stores 21.6 kWh after one day at 90% efficiency");
    }

    @Test
    void multipleBatteriesAddCapacityAndChargeRate() {
        var station = station(60, true, 1);
        var modules = new java.util.ArrayList<>(station.modules());
        modules.add(battery("battery-2", 100, 1, 4));
        station = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), modules);
        var grid = new PowerGridState(station.id(), 60, 30, 30, 200, 40, false);

        var result = process(station, grid);

        assertEquals(200, result.powerGrids().getFirst().batteryCapacityKwh(), 1e-9);
        assertEquals(83.2, result.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "two batteries store 43.2 kWh after one day at the combined 2 kW input limit");
    }

    @Test
    void batteryCapacityUsesEveryInstalledUnitWhenStoredChargeExceedsOneUnit() {
        var station = station(30, true, 1);
        var modules = new java.util.ArrayList<>(station.modules());
        modules.add(battery("battery-2", 100, 1, 4));
        station = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), modules);
        var grid = new PowerGridState(station.id(), 30, 30, 0, 0, 150, false);

        var result = process(station, grid);

        assertEquals(200, result.powerGrids().getFirst().batteryCapacityKwh(), 1e-9);
        assertEquals(150, result.powerGrids().getFirst().currentStoredKwh(), 1e-9);
    }

    @Test
    void removedBatteryCannotKeepCachedGridCapacityOrStoredCharge() {
        var station = station(30, true);
        var withoutBattery = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), station.modules().stream()
                .filter(module -> !module.id().equals("battery")).toList());
        var grid = new PowerGridState(withoutBattery.id(), 30, 30, 0, 100, 80, false);

        var result = process(withoutBattery, grid);

        assertEquals(0, result.powerGrids().getFirst().batteryCapacityKwh(), 1e-9);
        assertEquals(0, result.powerGrids().getFirst().currentStoredKwh(), 1e-9);
    }

    @Test
    void orbitalStorageRatesComeFromTheTechnologyTemplate() {
        var battery = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_power_storage").module();

        assertEquals(1000, battery.powerStorageCapacityKwh(), 1e-9);
        assertEquals(200, battery.powerStorageChargeKw(), 1e-9);
        assertEquals(400, battery.powerStorageDischargeKw(), 1e-9);
    }

    @Test
    void dailyBalanceDoesNotChargeBatteryWhenGenerationOnlyCoversActiveLoads() {
        var station = station(10, true);
        var grid = new PowerGridState(station.id(), 10, 30, -20, 100, 40, false);

        var result = process(station, grid);

        assertFalse(result.stations().getFirst().modules().stream()
                .filter(module -> module.id().equals("industry")).findFirst().orElseThrow().isOnline());
        assertEquals(40, result.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "battery should remain depleted when generation just covers loads left online");
    }

    @Test
    void dailyDeficitDischargesBatteryOnlyUpToItsRatedLimit() {
        var station = station(0, true);
        var grid = new PowerGridState(station.id(), 0, 30, -30, 100, 100, false);

        var result = process(station, grid);

        assertFalse(result.stations().getFirst().modules().stream()
                .filter(module -> module.id().equals("industry")).findFirst().orElseThrow().isOnline());
        assertEquals(4, result.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "the 4 kW discharge limit permits 96 kWh of use over one daily interval");
    }

    @Test
    void dailyDeficitCannotDischargeMoreThanStoredEnergy() {
        var station = station(0, true);
        var grid = new PowerGridState(station.id(), 0, 30, -30, 100, 40, false);

        var result = process(station, grid);

        assertEquals(0, result.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "the daily deficit cannot draw more than the 40 kWh actually stored");
    }

    @Test
    void brownoutUsesTheBatteryDischargeRateAsWellAsItsStoredEnergy() {
        var station = station(9.5, false, 0);
        var modules = station.modules().stream().map(module -> module.id().equals("battery")
                ? battery("battery", 100, 0, 0.25) : module).toList();
        station = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), modules);
        var grid = new PowerGridState(station.id(), 9.5, 10, -0.5, 100, 100, false);

        var result = process(station, grid);

        assertTrue(result.powerGrids().getFirst().isDeficitBrownoutActive(),
                "stored capacity cannot mask an active deficit when discharge power is too low");
        assertEquals(94, result.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "the installed 0.25 kW rate supplies 6 kWh across one day");
    }

    @Test
    void offlineBatteryKeepsChargeButProvidesNoDailyPower() {
        var station = station(0, false, 0);
        var modules = station.modules().stream().map(module -> module.id().equals("battery")
                ? battery("battery", 100, 1, 4, false) : module).toList();
        station = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), modules);
        var grid = new PowerGridState(station.id(), 0, 10, -10, 100, 100, false);

        var result = process(station, grid);

        assertEquals(100, result.powerGrids().getFirst().batteryCapacityKwh(), 1e-9);
        assertEquals(100, result.powerGrids().getFirst().currentStoredKwh(), 1e-9);
        assertTrue(result.powerGrids().getFirst().isDeficitBrownoutActive());
    }

    @Test
    void chargedBatteryCanRestartStationControlWithoutReactorOutput() {
        var control = new StationModule("control", "Control", StationModule.TYPE_CONTROL,
                1, 100, 10, 0, Map.of(), "technician", 0, false);
        var battery = battery("battery", 500, 1, 20);
        var station = new OrbitalStation("battery-restart", "Station", "sol", "", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 4, List.of(control, battery), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 1, false);
        var grid = new PowerGridState(station.id(), 0, 0, 0, 500, 500, false);

        var result = process(station, grid);

        assertTrue(result.stations().getFirst().isOperational());
        assertTrue(result.stations().getFirst().modules().getFirst().isOnline());
        assertEquals(10, result.stations().getFirst().currentPowerDemandKw(), 1e-9);
        assertEquals(260, result.powerGrids().getFirst().currentStoredKwh(), 1e-9);
        assertFalse(result.powerGrids().getFirst().isDeficitBrownoutActive());
    }

    @Test
    void insufficientReactorOutputDoesNotBurnFuelBeforeControlCanRestart() {
        var control = new StationModule("control", "Control", StationModule.TYPE_CONTROL,
                1, 100, 10, 0, Map.of(), "technician", 0, false);
        var reactor = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_fission_reactor").module().withPayroll(8, 0);
        var station = new OrbitalStation("partial-reactor-restart", "Station", "sol", "", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 12, List.of(control, reactor), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 1, false)
                .addFuel(Map.of("refined_uranium", 0.005));
        var grid = new PowerGridState(station.id(), 0, 0, 0, 0, 0, true);

        var result = process(station, grid);

        assertFalse(result.stations().getFirst().isOperational());
        assertFalse(result.stations().getFirst().modules().getFirst().isOnline());
        assertEquals(0, result.stations().getFirst().currentPowerGenerationKw(), 1e-9);
        assertEquals(0.005, result.stations().getFirst().storedFuelKg().get("refined_uranium"), 1e-9,
                "fuel is retained until the reactor can provide the control module's startup load");
    }

    @Test
    void insufficientStoredBatteryEnergyDoesNotDrainDuringFailedControlRestart() {
        var control = new StationModule("control", "Control", StationModule.TYPE_CONTROL,
                1, 100, 10, 0, Map.of(), "technician", 0, false);
        var battery = battery("battery", 500, 1, 20);
        var station = new OrbitalStation("partial-battery-restart", "Station", "sol", "", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 4, List.of(control, battery), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 1, false);
        var grid = new PowerGridState(station.id(), 0, 0, 0, 500, 100, false);

        var result = process(station, grid);

        assertFalse(result.stations().getFirst().isOperational());
        assertFalse(result.stations().getFirst().modules().getFirst().isOnline());
        assertEquals(100, result.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "insufficient energy for control startup must remain stored");
    }

    @Test
    void solarSurplusCanRestartControlAndChargeBattery() {
        var control = new StationModule("control", "Control", StationModule.TYPE_CONTROL,
                1, 100, 10, 0, Map.of(), "technician", 0, false);
        var solar = new StationModule("solar", "Solar array", StationModule.TYPE_SOLAR_ARRAY,
                1, 100, 0, 20, Map.of(), "technician", 0, true);
        var battery = battery("battery", 100, 1, 4);
        var station = new OrbitalStation("solar-control-restart", "Station", "sol", "", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 4, List.of(control, solar, battery), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 1, false);
        var system = new com.spaceconquest.engine.SolarSystem("sol", "Sol", "", 0, 0, 0,
                com.spaceconquest.engine.SolarRadiation.SOLAR_MASS_KG, 1_392_700, "yellow", List.of(), List.of());
        var grid = new PowerGridState(station.id(), 0, 0, 0, 100, 0, false);

        var result = process(station, grid, List.of(system));

        assertTrue(result.stations().getFirst().isOperational());
        assertEquals(20, result.stations().getFirst().currentPowerGenerationKw(), 1e-9);
        assertTrue(result.stations().getFirst().modules().getFirst().isOnline());
        assertEquals(21.6, result.powerGrids().getFirst().currentStoredKwh(), 1e-9);
    }

    @Test
    void batteryCoversSmallDailyShortfallWithoutSheddingIndustry() {
        var station = station(28, true);
        var grid = new PowerGridState(station.id(), 28, 30, -2, 100, 100, false);

        var result = process(station, grid);

        assertEquals(30, result.stations().getFirst().currentPowerDemandKw(), 1e-9,
                "production remains online while installed battery power covers its shortfall");
        assertEquals(52, result.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "the battery supplies only the 2 kW shortfall over the daily interval");
    }

    @Test
    void dailyBatteryDispatchShedsThenResumesIndustryAsChargeChanges() {
        var station = station(28, true);
        var grid = new PowerGridState(station.id(), 28, 30, -2, 100, 100, false);

        var firstDay = process(station, grid);
        assertEquals(52, firstDay.powerGrids().getFirst().currentStoredKwh(), 1e-9);
        assertTrue(firstDay.stations().getFirst().modules().stream()
                .filter(module -> module.id().equals("industry")).findFirst().orElseThrow().isOnline());

        var secondDay = process(firstDay.stations().getFirst(), firstDay.powerGrids().getFirst());
        assertEquals(4, secondDay.powerGrids().getFirst().currentStoredKwh(), 1e-9);

        var thirdDay = process(secondDay.stations().getFirst(), secondDay.powerGrids().getFirst());
        assertFalse(thirdDay.stations().getFirst().modules().stream()
                .filter(module -> module.id().equals("industry")).findFirst().orElseThrow().isOnline());
        assertEquals(100, thirdDay.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "surplus generation after shedding can recharge storage, limited by capacity");

        var fourthDay = process(thirdDay.stations().getFirst(), thirdDay.powerGrids().getFirst());
        assertTrue(fourthDay.stations().getFirst().modules().stream()
                .filter(module -> module.id().equals("industry")).findFirst().orElseThrow().isOnline());
        assertEquals(52, fourthDay.powerGrids().getFirst().currentStoredKwh(), 1e-9);
    }

    @Test
    void solarGenerationChargesBatteryOnlyFromActualIlluminatedSurplus() {
        var control = new StationModule("control", "Control", StationModule.TYPE_CONTROL,
                1, 100, 10, 0, Map.of(), "technician", 0, true);
        var solar = new StationModule("solar", "Solar array", StationModule.TYPE_SOLAR_ARRAY,
                1, 100, 0, 20, Map.of(), "technician", 0, true);
        var battery = battery("battery", 100, 1, 4);
        var station = new OrbitalStation("solar-station", "Solar station", "sol", "", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 10, List.of(control, solar, battery), Map.of(),
                0, 10, 0, 0, 100, 100, "steel", 1, true);
        var system = new com.spaceconquest.engine.SolarSystem("sol", "Sol", "", 0, 0, 0,
                com.spaceconquest.engine.SolarRadiation.SOLAR_MASS_KG, 1_392_700, "yellow", List.of(), List.of());
        var grid = new PowerGridState(station.id(), 0, 10, -10, 100, 0, false);

        var result = process(station, grid, List.of(system));

        assertEquals(20, result.stations().getFirst().currentPowerGenerationKw(), 1e-9);
        assertEquals(21.6, result.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "one day at the 1 kW charge input limit stores 21.6 kWh from actual solar surplus");
    }

    @Test
    void offlineSolarArrayDoesNotGenerateOrChargeStationBattery() {
        var control = new StationModule("control", "Control", StationModule.TYPE_CONTROL,
                1, 100, 10, 0, Map.of(), "technician", 0, true);
        var solar = new StationModule("solar", "Solar array", StationModule.TYPE_SOLAR_ARRAY,
                1, 100, 0, 20, Map.of(), "technician", 0, false);
        var battery = battery("battery", 100, 1, 4);
        var station = new OrbitalStation("offline-solar-station", "Offline solar station", "sol", "", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 10, List.of(control, solar, battery), Map.of(),
                0, 10, 0, 0, 100, 100, "steel", 1, true);
        var system = new com.spaceconquest.engine.SolarSystem("sol", "Sol", "", 0, 0, 0,
                com.spaceconquest.engine.SolarRadiation.SOLAR_MASS_KG, 1_392_700, "yellow", List.of(), List.of());
        var grid = new PowerGridState(station.id(), 20, 10, 10, 100, 100, false);

        var result = process(station, grid, List.of(system));

        assertEquals(0, result.stations().getFirst().currentPowerGenerationKw(), 1e-9);
        assertEquals(4, result.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "the battery supplies its rated 4 kW against the active control load for one day");
        assertTrue(result.powerGrids().getFirst().isDeficitBrownoutActive());
    }

    @Test
    void distantSolarOutputUsesBatteryOnlyForItsRatedShareOfTheLoadDeficit() {
        var control = new StationModule("control", "Control", StationModule.TYPE_CONTROL,
                1, 100, 10, 0, Map.of(), "technician", 0, true);
        var solar = new StationModule("solar", "Solar array", StationModule.TYPE_SOLAR_ARRAY,
                1, 100, 0, 20, Map.of(), "technician", 0, true);
        var battery = battery("battery", 100, 1, 1);
        var station = new OrbitalStation("distant-solar-station", "Distant solar station", "sol", "planet", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 10, List.of(control, solar, battery), Map.of(),
                0, 10, 0, 0, 100, 100, "steel", 1, true);
        var planet = new com.spaceconquest.engine.Planet("planet", "Distant planet", "", 1, 9.81,
                2 * com.spaceconquest.engine.SolarRadiation.AU_KM, 0, 12_000, "terrestrial", "none",
                false, 0, List.of(), List.of(), List.of());
        var system = new com.spaceconquest.engine.SolarSystem("sol", "Sol", "", 0, 0, 0,
                com.spaceconquest.engine.SolarRadiation.SOLAR_MASS_KG, 1_392_700, "yellow", List.of(planet), List.of());
        var grid = new PowerGridState(station.id(), 0, 10, -10, 100, 100, false);

        var result = process(station, grid, List.of(system));

        assertEquals(5, result.stations().getFirst().currentPowerGenerationKw(), 1e-9,
                "a panel at 2 AU produces one quarter of its 1 AU output");
        assertEquals(76, result.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "the 1 kW battery limit supplies 24 kWh against a 5 kW generation shortfall");
        assertTrue(result.powerGrids().getFirst().isDeficitBrownoutActive());
    }

    @Test
    void fuelLimitedReactorOutputSetsActualBatteryDischargeAndBrownout() {
        var control = new StationModule("control", "Control", StationModule.TYPE_CONTROL,
                1, 100, 10_000, 0, Map.of(), "technician", 0, true);
        var reactor = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_fission_reactor").module().withPayroll(8, 0);
        var battery = battery("battery", 100_000, 0, 2_000);
        var station = new OrbitalStation("fuel-station", "Fuel-limited station", "sol", "", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 10, List.of(control, reactor, battery), Map.of(),
                0, 10_000, 0, 0, 100, 100, "steel", 1, true).addFuel(Map.of("refined_uranium", 5.0));
        var grid = new PowerGridState(station.id(), 0, 10_000, -10_000, 100_000, 100_000, false);

        var result = process(station, grid);

        assertEquals(5_000, result.stations().getFirst().currentPowerGenerationKw(), 1e-9);
        assertEquals(52_000, result.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "the reactor's actual 5 MW output leaves a 5 MW load deficit, capped by the battery's 2 MW rate");
        assertTrue(result.powerGrids().getFirst().isDeficitBrownoutActive());
        assertEquals(0, result.stations().getFirst().storedFuelKg().getOrDefault("refined_uranium", 0.0), 1e-9,
                "the reactor consumes the remaining 5 kg of fuel while producing half its rated output");

        var exhausted = process(result.stations().getFirst(), result.powerGrids().getFirst());
        assertEquals(0, exhausted.stations().getFirst().currentPowerGenerationKw(), 1e-9);
        assertEquals(4_000, exhausted.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "the next day the battery supplies its rated 2 MW for 24 hours");
        assertTrue(exhausted.powerGrids().getFirst().isDeficitBrownoutActive());

        var refueledStation = exhausted.stations().getFirst().addFuel(Map.of("refined_uranium", 10.0));
        var restarted = process(refueledStation, exhausted.powerGrids().getFirst());
        assertEquals(10_000, restarted.stations().getFirst().currentPowerGenerationKw(), 1e-9);
        assertEquals(4_000, restarted.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "restored generation covers the load without drawing on or charging the battery");
        assertFalse(restarted.powerGrids().getFirst().isDeficitBrownoutActive());
    }

    @Test
    void dailyPowerPassDoesNotApplyAFullDayBatteryBalanceDuringCombat() {
        var station = station(0, true);
        var grid = new PowerGridState(station.id(), 0, 30, -30, 100, 40, false, 1.75);

        var result = new OrbitalStationPowerProcessor().process(List.of(station), List.of(grid), List.of(),
                new MacroStructureProcessor(), ignored -> true);

        assertFalse(result.stations().getFirst().modules().stream()
                .filter(module -> module.id().equals("industry")).findFirst().orElseThrow().isOnline());
        assertEquals(40, result.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "minute combat dispatch owns battery use while the daily pass advances");
        assertEquals(1.75, result.powerGrids().getFirst().lastCombatBatteryDrawKwh(), 1e-9,
                "the daily station pass should preserve the latest measured combat draw");
        assertTrue(result.powerGrids().getFirst().combatPowerDispatchActive());
    }

    @Test
    void combatDayConsumesReactorFuelWithoutApplyingDailyBatteryDischarge() {
        var control = new StationModule("control", "Control", StationModule.TYPE_CONTROL,
                1, 100, 10, 0, Map.of(), "technician", 0, true);
        var reactor = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_fission_reactor").module().withPayroll(8, 0);
        var station = new OrbitalStation("combat-fuel", "Station", "sol", "", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, List.of(control, reactor, battery("battery", 100, 1, 4)),
                Map.of(), 0, 10, 0, 0, 100, 100, "steel", 1, true)
                .addFuel(Map.of("refined_uranium", 20.0));
        var grid = new PowerGridState(station.id(), 0, 10, -10, 100, 40, true);

        var result = new OrbitalStationPowerProcessor().process(List.of(station), List.of(grid), List.of(),
                new MacroStructureProcessor(), ignored -> true);

        assertEquals(10, result.stations().getFirst().storedFuelKg().get("refined_uranium"), 1e-9);
        assertEquals(10_000, result.stations().getFirst().currentPowerGenerationKw(), 1e-9);
        assertEquals(40, result.powerGrids().getFirst().currentStoredKwh(), 1e-9);
    }

    private OrbitalStationPowerProcessor.Result process(OrbitalStation station, PowerGridState grid) {
        return process(station, grid, List.of());
    }

    private OrbitalStationPowerProcessor.Result process(OrbitalStation station, PowerGridState grid,
                                                         List<com.spaceconquest.engine.SolarSystem> systems) {
        var dispatch = new OrbitalStationPowerProcessor().process(List.of(station), List.of(grid), systems,
                new MacroStructureProcessor(), ignored -> false);
        var state = com.spaceconquest.engine.GameState.builder().orbitalStations(dispatch.stations())
                .powerGrids(dispatch.powerGrids()).build();
        var generation = Map.of(station.id(), dispatch.stations().getFirst().currentPowerGenerationKw());
        var balance = new com.spaceconquest.engine.industry.PowerProcessor().balanceDay(state, generation, Map.of());
        var billing = new com.spaceconquest.engine.industry.PowerBillingProcessor().process(state, balance,
                List.of(), Map.of(), Map.of());
        return new OrbitalStationPowerProcessor.Result(dispatch.stations(), billing.grids());
    }

    private OrbitalStation station(double generationKw, boolean industryOnline) {
        return station(generationKw, industryOnline, 20);
    }

    private OrbitalStation station(double generationKw, boolean industryOnline, double chargeRateKw) {
        var control = new StationModule("control", "Control", StationModule.TYPE_CONTROL,
                1, 100, 10, 0, Map.of(), "technician", 1, true);
        var generator = new StationModule("generator", "Generator", StationModule.TYPE_POWER,
                1, 100, 0, generationKw, Map.of(), "technician", 1, true);
        var industry = new StationModule("industry", "Orbital factory", StationModule.TYPE_ORBITAL_FACTORY,
                1, 100, 20, 0, 0, Map.of(), "industrial_worker", 1, industryOnline,
                1, 0, 0, 0, 0, 0, 0, null, null, null, null, 0, "orbital_copper_smelting");
        var battery = battery("battery", 100, chargeRateKw, 4);
        return new OrbitalStation("station-power", "Station", "sol", "deep-space", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 10, List.of(control, generator, industry, battery), Map.of(),
                generationKw, 30, 0, 0, 100, 100, "steel", 1, true);
    }

    private StationModule battery(String id, double capacityKwh, double chargeRateKw, double dischargeRateKw) {
        return battery(id, capacityKwh, chargeRateKw, dischargeRateKw, true);
    }

    private StationModule battery(String id, double capacityKwh, double chargeRateKw,
                                  double dischargeRateKw, boolean online) {
        return new StationModule(id, "Orbital battery", StationModule.TYPE_POWER,
                1, 100, 0, 0, capacityKwh, Map.of(), "technician", 0, online, 0, 0, 0, 0,
                0, 0, 0, null, null, null, null, 0, null, chargeRateKw, dischargeRateKw);
    }
}
