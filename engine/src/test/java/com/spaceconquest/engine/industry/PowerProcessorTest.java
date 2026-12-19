package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.GameState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class PowerProcessorTest {

    private PowerProcessor powerProcessor;

    @BeforeEach
    public void setUp() {
        powerProcessor = new PowerProcessor();
    }

    @Test
    public void testPowerSurplusChargesBattery() {
        // Gen: 1000 kW, Demand: 600 kW, Net: +400 kW, Battery initial: 200 kWh, Max: 1000 kWh
        PowerGridState grid = powerProcessor.balanceGrid("earth", 1000.0, 600.0, 200.0, 1000.0);

        assertEquals(400.0, grid.netBalanceKw(), 0.001);
        assertEquals(1000.0, grid.currentStoredKwh(), 0.001);
        assertFalse(grid.isDeficitBrownoutActive());
    }

    @Test
    public void testPowerDeficitDischargesBatteryBuffer() {
        // Gen: 500 kW, Demand: 700 kW, Net: -200 kW, Battery initial: 500 kWh
        PowerGridState grid = powerProcessor.balanceGrid("mars", 500.0, 700.0, 500.0, 1000.0);

        assertEquals(-200.0, grid.netBalanceKw(), 0.001);
        assertEquals(0.0, grid.currentStoredKwh(), 0.001);
        assertTrue(grid.isDeficitBrownoutActive());
    }

    @Test
    public void testBatteryDepletionTriggersBrownout() {
        // Gen: 200 kW, Demand: 800 kW, Net: -600 kW, Battery initial: 100 kWh
        PowerGridState grid = powerProcessor.balanceGrid("luna", 200.0, 800.0, 100.0, 500.0);

        assertEquals(-600.0, grid.netBalanceKw(), 0.001);
        assertEquals(0.0, grid.currentStoredKwh(), 0.001);
        assertTrue(grid.isDeficitBrownoutActive(), "Empty battery during deficit must trigger brownout");
    }

    @Test
    void orbitalStorageModuleAddsCapacityToItsStationGrid() {
        var module = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_power_storage").module();
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station", "Station", "sys",
                "orbit", "empire", com.spaceconquest.engine.macrostructure.OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                20, List.of(module), Map.of(), 0, 100, 0, 0, 100, 100, "steel", 1, true);
        var state = GameState.builder().orbitalStations(List.of(station)).build();

        var result = powerProcessor.balanceDay(state, Map.of("station", 0.0), Map.of());

        assertEquals(1000, result.grids().getFirst().batteryCapacityKwh(), 1e-9);
        assertEquals(100, result.grids().getFirst().totalDemandKw(), 1e-9);
    }

    @Test
    void orbitalBatteryOnlySuppliesPowerAfterSurplusHasChargedIt() {
        var module = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_power_storage").module();
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station", "Station", "sys",
                "orbit", "empire", com.spaceconquest.engine.macrostructure.OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                20, List.of(module), Map.of(), 0, 100, 0, 0, 100, 100, "steel", 1, true);
        GameState empty = GameState.builder().orbitalStations(List.of(station)).build();

        var uncharged = powerProcessor.balanceDay(empty, Map.of("station", 0.0), Map.of())
                .grids().getFirst();
        assertEquals(0, uncharged.currentStoredKwh(), 1e-9);
        assertTrue(uncharged.isDeficitBrownoutActive());

        GameState unchargedState = empty.toBuilder().powerGrids(List.of(uncharged)).build();
        var charging = powerProcessor.balanceDay(unchargedState, Map.of("station", 110.0), Map.of())
                .grids().getFirst();
        assertEquals(216, charging.currentStoredKwh(), 1e-9,
                "the station storage charge path applies the 90% charging efficiency");

        GameState chargedState = empty.toBuilder().powerGrids(List.of(charging)).build();
        var discharging = powerProcessor.balanceDay(chargedState, Map.of("station", 91.0), Map.of())
                .grids().getFirst();
        assertEquals(0, discharging.currentStoredKwh(), 1e-9);
        assertFalse(discharging.isDeficitBrownoutActive());
    }

    @Test
    void orbitalBatteryDispatchRespectsItsPowerRateWhenCoveringStationLoads() {
        var control = new com.spaceconquest.engine.macrostructure.StationModule("control", "Control",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_CONTROL, 1, 100, 10, 0,
                Map.of(), "technician", 0, true);
        var battery = new com.spaceconquest.engine.macrostructure.StationModule("battery", "Battery",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_POWER, 1, 100, 0, 0,
                100, Map.of(), "technician", 0, true, 0, 0, 0, 0, 0, 0, 0,
                null, null, null, null, 0, null, 1, 1);
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station", "Station", "sys",
                "orbit", "empire", com.spaceconquest.engine.macrostructure.OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                4, List.of(control, battery), Map.of(), 0, 10, 0, 0, 100, 100, "steel", 1, true);
        var state = GameState.builder().orbitalStations(List.of(station))
                .powerGrids(List.of(new PowerGridState("station", 0, 10, -10, 100, 100, false))).build();

        var result = powerProcessor.balanceDay(state, Map.of("station", 0.0), Map.of())
                .grids().getFirst();

        assertEquals(76, result.currentStoredKwh(), 1e-9,
                "a 1 kW discharge limit supplies 24 kWh over one day");
        assertTrue(result.isDeficitBrownoutActive(),
                "stored energy cannot cover a 10 kW load through a 1 kW battery output");
    }

    @Test
    public void testEmergencyLoadSheddingProtectsFarmsAndLifeSupport() {
        IndustrialFacility heavyFoundry = new IndustrialFacility(
                "fac_foundry", "earth", "refining_blast_furnace", "emp_terran",
                IndustrialFacility.PUBLIC_STATE, 2, 50, "industrial_worker", false, 0.0
        );

        IndustrialFacility hydroFarm = new IndustrialFacility(
                "fac_farm", "earth", "hydroponic_growth_array", "emp_terran",
                IndustrialFacility.PUBLIC_STATE, 1, 20, "farmer", false, 0.0
        );

        List<IndustrialFacility> processed = powerProcessor.applyEmergencyLoadShedding(
                List.of(heavyFoundry, hydroFarm), true
        );

        assertEquals(2, processed.size());

        IndustrialFacility updatedFoundry = processed.stream().filter(f -> f.id().equals("fac_foundry")).findFirst().orElseThrow();
        IndustrialFacility updatedFarm = processed.stream().filter(f -> f.id().equals("fac_farm")).findFirst().orElseThrow();

        assertEquals(0, updatedFoundry.allocatedWorkers(), "Heavy foundry should have workers idled during brownout");
        assertEquals(20, updatedFarm.allocatedWorkers(), "Hydroponic farm should remain fully operational");
    }

    @Test
    void gridAllocatesLimitedGenerationToFoodBeforeSmelting() throws Exception {
        IndustrialFacility farm = new IndustrialFacility("farm", "earth", "industrial_soil_cultivation",
                "empire", IndustrialFacility.PUBLIC_STATE, 1, 100, "farmer", false, 0.0);
        IndustrialFacility smelter = new IndustrialFacility("smelter", "earth", "pyro_iron_smelting",
                "empire", IndustrialFacility.PUBLIC_STATE, 1, 100, "industrial_worker", false, 0.0);
        GameState state = GameState.builder().industrialFacilities(List.of(farm, smelter).stream().map(com.spaceconquest.engine.scenario.ScenarioFactoryAssets::commission).toList())
                .solarSystems(com.spaceconquest.engine.DataModelLoader.loadSolarSystems())
                .empires(List.of(new com.spaceconquest.engine.Empire("empire", "Empire", "human", "Individualist", 10000, 0,
                        List.of("sol"), List.of(), Map.of(), List.of("industrial_production", "industrial_soil_cultivation", "pyro_iron_smelting"), List.of())))
                .commercialHubs(List.of(new com.spaceconquest.engine.CommercialHub("hub", "earth", 0, 10000, 2000, 10,
                        Map.of("nitrates", new com.spaceconquest.engine.MarketOrder("nitrates", 100, 0, 1, 0),
                                "phosphates", new com.spaceconquest.engine.MarketOrder("phosphates", 100, 0, 1, 0),
                                "potash", new com.spaceconquest.engine.MarketOrder("potash", 100, 0, 1, 0),
                                "field_crop_seed_stock", new com.spaceconquest.engine.MarketOrder("field_crop_seed_stock", 100, 0, 1, 0),
                                "iron_ore", new com.spaceconquest.engine.MarketOrder("iron_ore", 1000, 0, 1, 0),
                                "carbon", new com.spaceconquest.engine.MarketOrder("carbon", 200, 0, 1, 0)))))
                .powerGrids(List.of(new PowerGridState("earth", 99_000.0, 1_000.0, 98_000.0,
                        0.0, 0.0, false))).build();

        var result = powerProcessor.balanceDay(state, Map.of("earth", 25.0 / 48),
                Map.of("farm", 100, "smelter", 100));
        assertEquals(100, result.poweredWorkers().get("farm"));
        assertEquals(0, result.poweredWorkers().get("smelter"));
        assertEquals(24, result.productionEnergyKwh().get("farm"), 0.001);
        assertEquals(1, result.grids().getFirst().totalGenerationKw(), 0.001);
        assertTrue(result.grids().getFirst().isDeficitBrownoutActive());
    }

    @Test
    void equalPriorityFactoriesShareLimitedPowerAfterBilledBaselineLoads() throws Exception {
        String application = "fleet_liquid_supply_storage";
        var recipe = IndustryRecipeCatalog.find(application);
        var first = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("module_a",
                "earth", application, "empire", IndustrialFacility.PUBLIC_STATE, 1, 200,
                recipe.work().equipment().operatorProfession(), false, 0));
        var second = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("module_b",
                "earth", application, "empire", IndustrialFacility.PUBLIC_STATE, 1, 200,
                recipe.work().equipment().operatorProfession(), false, 0));
        var empire = new com.spaceconquest.engine.Empire("empire", "Empire", "human", "Individualist", 1e9, 0,
                List.of("sol"), List.of(), Map.of(), List.of("electricity", "rocketry", "industrial_production",
                "fleet_supply_systems", application), List.of());
        var hub = new com.spaceconquest.engine.CommercialHub("hub", "earth", 0, 1e12, 1e12, 10,
                Map.of("steel", new com.spaceconquest.engine.MarketOrder("steel", 4000, 0, 1, 0),
                        "refined_aluminum", new com.spaceconquest.engine.MarketOrder("refined_aluminum", 1000, 0, 1, 0),
                        "mod_bulk_liquid_supply_tank", new com.spaceconquest.engine.MarketOrder("mod_bulk_liquid_supply_tank", 0, 1e12, 1, 0)));
        var systems = com.spaceconquest.engine.DataModelLoader.loadSolarSystems();
        var state = GameState.builder().solarSystems(systems).empires(List.of(empire))
                .industrialFacilities(List.of(first, second)).commercialHubs(List.of(hub)).build();
        double firstRequest = ProductionWork.requestedKw(state, first, first.allocatedWorkers());
        double secondRequest = ProductionWork.requestedKw(state, second, second.allocatedWorkers());
        assertTrue(firstRequest > 0);
        long population = systems.stream().filter(system -> system.id().equals("sol")).flatMap(system -> system.planets().stream())
                .filter(planet -> planet.id().equals("earth")).flatMap(planet -> planet.populations().stream())
                .mapToLong(com.spaceconquest.engine.Population::totalCount).sum();
        double baselineKw = PowerBillingProcessor.householdDemandKwh(empire, population) / 24.0;
        baselineKw += (com.spaceconquest.engine.economy.PlanetaryTransportPolicy.dailyElectricityDemandKwh(
                com.spaceconquest.engine.economy.PlanetaryTransportPolicy.PERSONNEL, population)
                + com.spaceconquest.engine.economy.PlanetaryTransportPolicy.dailyElectricityDemandKwh(
                com.spaceconquest.engine.economy.PlanetaryTransportPolicy.GOODS, population)) / 24.0;
        var result = powerProcessor.balanceDay(state, Map.of("earth", baselineKw + firstRequest),
                Map.of("module_a", first.allocatedWorkers(), "module_b", second.allocatedWorkers()));

        assertEquals(0.5, result.productionEnergyKwh().get("module_a") / (firstRequest * 24), 1e-6);
        assertEquals(0.5, result.productionEnergyKwh().get("module_b") / (secondRequest * 24), 1e-6);
        assertEquals(first.allocatedWorkers() / 2, result.poweredWorkers().get("module_a"));
        assertEquals(second.allocatedWorkers() / 2, result.poweredWorkers().get("module_b"));
        assertEquals(com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(baselineKw + firstRequest),
                result.grids().getFirst().totalGenerationKw(), 1e-9);
        assertEquals(com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(baselineKw + firstRequest + secondRequest),
                result.grids().getFirst().totalDemandKw(), 1e-9,
                "only resident/transport baseline demand and actual facility loads should reach dispatch");
    }

}
