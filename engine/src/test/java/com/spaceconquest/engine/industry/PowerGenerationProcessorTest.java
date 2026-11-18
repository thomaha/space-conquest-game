package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.economy.MarketAccount;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PowerGenerationProcessorTest {
    private final PowerGenerationProcessor generator = new PowerGenerationProcessor();

    @Test
    void powerPlantTechnologiesAndFuelsExistInTheCatalogs() throws IOException {
        var technologies = DataModelLoader.loadTechnologies().stream().map(item -> item.id()).toList();
        var materials = DataModelLoader.loadMaterials().stream().map(item -> item.id()).toList();
        var applications = DataModelLoader.loadTechnologies().stream()
                .flatMap(item -> item.applications().stream()).map(item -> item.id()).toList();
        for (var entry : PowerPlantCatalog.all().entrySet()) {
            assertTrue(applications.contains(entry.getKey()), entry.getKey());
            assertTrue(technologies.contains(entry.getValue().requiredTechnology()), entry.getKey());
            assertTrue(entry.getValue().fuelMaterialId() == null
                    || materials.contains(entry.getValue().fuelMaterialId()), entry.getKey());
        }
    }

    @Test
    void staffedReactorPaysForFuelAndReplacesStoredGenerationEstimate() {
        GameState state = state(List.of("electricity", "nuclear_fission"), 10.0, 500.0);
        var result = generator.process(state, Map.of("reactor", 100), Map.of("reactor", 40.0), false);

        assertEquals(10_000.0, result.generationKw().get("earth"), 0.001);
        assertEquals(240_000.0, result.accounts().getFirst().generatedKwh(), 0.001);
        assertEquals(21.0, result.accounts().getFirst().inputCostsCredits(), 0.001);
        assertEquals(500.0, result.empires().getFirst().treasuryCredits(), 0.001);
        assertEquals(479.0, result.industryAccounts().getFirst().operatingCashCredits(), 0.001);
        assertEquals(0.0, result.hubs().getFirst().activeOrders().get("refined_uranium").supplyKg(), 0.001);
        assertEquals(21.0, result.marketAccounts().getFirst().unsettledSalesCredits(), 0.001);

        GameState fueled = state.toBuilder().empires(result.empires()).commercialHubs(result.hubs())
                .marketAccounts(result.marketAccounts()).build();
        var grid = new PowerProcessor().balanceDay(fueled, result.generationKw(), Map.of()).grids().getFirst();
        assertEquals(10_000.0, grid.totalGenerationKw(), 0.001);
        assertFalse(grid.isDeficitBrownoutActive());
    }

    @Test
    void generatorFuelFundingIncludesHubProfitMargin() {
        GameState state = state(List.of("electricity", "nuclear_fission"), 10.0, 22.0);
        var hub = state.commercialHubs().getFirst().withTransactionProfitMarginRate(0.10);
        state = state.toBuilder().commercialHubs(List.of(hub)).build();

        var result = generator.process(state, Map.of("reactor", 100), Map.of("reactor", 40.0), false);

        assertEquals(10_000.0, result.generationKw().get("earth"), 0.001);
        assertEquals(22.0, result.accounts().getFirst().inputCostsCredits(), 0.001);
        assertEquals(22.0, result.marketAccounts().getFirst().unsettledSalesCredits(), 0.001);
    }

    @Test
    void missingFuelOrResearchStopsGenerationAndCausesBrownout() {
        var noFuel = generator.process(state(List.of("electricity", "nuclear_fission"), 0.0, 500.0),
                Map.of("reactor", 100), Map.of());
        var noResearch = generator.process(state(List.of("electricity"), 10.0, 500.0),
                Map.of("reactor", 100), Map.of());
        assertEquals(0.0, noFuel.generationKw().get("earth"), 0.001);
        assertEquals(0.0, noResearch.generationKw().get("earth"), 0.001);
        assertTrue(new PowerProcessor().balanceDay(state(List.of("electricity"), 0.0, 500.0),
                noResearch.generationKw(), Map.of()).grids().getFirst().isDeficitBrownoutActive());
    }

    @Test
    void renewableCombustionAndFusionPlantsUseDistinctFuelRules() {
        GameState base = state(List.of("electricity", "nuclear_fusion", "solar_power", "combustion_power", "fusion_power_app"), 0.0, 500.0);
        IndustrialFacility solar = plant("solar", "solar_power");
        IndustrialFacility combustion = plant("burner", "combustion_power");
        IndustrialFacility fusion = plant("fusion", "fusion_power_app");
        CommercialHub hub = new CommercialHub("hub", "earth", 0.05, 1_000.0, 105.0, 10.0,
                Map.of("hydrocarbons", new MarketOrder("hydrocarbons", 100.0, 0.0, 2.0, 0.0),
                        "fusion_fuel_pellets", new MarketOrder("fusion_fuel_pellets", 5.0, 0.0, 2.0, 0.0)));
        GameState state = base.toBuilder().industrialFacilities(List.of(solar, combustion, fusion))
                .commercialHubs(List.of(hub))
                .industryAccounts(List.of(IndustryAccount.empty("solar").withOperatingCash(500.0),
                        IndustryAccount.empty("burner").withOperatingCash(500.0),
                        IndustryAccount.empty("fusion").withOperatingCash(500.0))).build();

        var result = generator.process(state, Map.of("solar", 100, "burner", 100, "fusion", 100), Map.of(), false);
        assertEquals(29_500.0, result.generationKw().get("earth"), 0.001);
        assertEquals(0.0, result.accounts().getFirst().generatedKwh(), 0.001);
        assertEquals(0.0, result.accounts().getFirst().inputCostsCredits(), 0.001);
        assertEquals(210.0, result.accounts().get(1).inputCostsCredits(), 0.001);
        assertEquals(10.5, result.accounts().get(2).inputCostsCredits(), 0.001);
        assertEquals(0.0, result.hubs().getFirst().activeOrders().get("hydrocarbons").supplyKg(), 0.001);
        assertEquals(0.0, result.hubs().getFirst().activeOrders().get("fusion_fuel_pellets").supplyKg(), 0.001);
    }

    @Test
    void cokeOvenGasPowerRequiresItsSteelmakingPrerequisiteAndConsumesLocalGas() {
        var applicationId = "coke_oven_gas_power";
        var owner = new com.spaceconquest.engine.Empire("empire", "Empire", "human", "Individualist", 100_000,
                0.2, List.of("sol"), List.of(), Map.of(),
                List.of("electricity", "industrial_production", applicationId), List.of());
        var plant = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "gas-generator", "earth", applicationId, "empire", IndustrialFacility.PUBLIC_STATE,
                1, 100, "technician", false, 0));
        var gas = new MarketOrder("coke_oven_gas", 25_000, 0, 0.5, 0);
        var hub = new CommercialHub("hub", "earth", 0, 100_000, 25_000, 10, Map.of("coke_oven_gas", gas));
        var state = GameState.builder().empires(List.of(owner)).industrialFacilities(List.of(plant))
                .commercialHubs(List.of(hub)).marketAccounts(List.of(new MarketAccount("hub", 0)))
                .industryAccounts(List.of(IndustryAccount.empty(plant.id()).withOperatingCash(100_000))).build();

        var blocked = generator.process(state, Map.of(plant.id(), 100), Map.of(), false);
        assertEquals(0, blocked.generationKw().get("earth"), 0.001);
        assertEquals(25_000, blocked.hubs().getFirst().activeOrders().get("coke_oven_gas").supplyKg(), 0.001);

        owner = new com.spaceconquest.engine.Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                owner.treasuryCredits(), owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(),
                owner.systemGovernorAssignments(), List.of("electricity", "industrial_production", "coke_production", applicationId),
                owner.activeShipDesignIds());
        var running = generator.process(state.toBuilder().empires(List.of(owner)).build(), Map.of(plant.id(), 100), Map.of(), false);
        assertEquals(4_500, running.generationKw().get("earth"), 0.001);
        assertEquals(5_000, running.hubs().getFirst().activeOrders().get("coke_oven_gas").supplyKg(), 0.001);
        assertEquals(10_500, running.accounts().getFirst().inputCostsCredits(), 0.001);
        assertEquals(108_000, running.accounts().getFirst().generatedKwh(), 0.001);
    }


    @Test
    void airlessDryMoonSupportsSolarButNotWindOrHydro() {
        Moon moon = new Moon("moon", "Moon", "", 1.0, 1.0, 384_400.0, 3_474.0,
                "none", false, 0.0, List.of(), List.of());
        Planet earth = new Planet("earth", "Earth", "", 1.0, 1.0, 149_600_000.0,
                0.0, 12_742.0, "terrestrial", "nitrogen_oxygen", true, 0.7,
                List.of(), List.of(moon), List.of());
        SolarSystem sol = new SolarSystem("sol", "Sol", "", 0.0, 0.0, 0.0,
                1.989e30, 1.0, "Yellow", List.of(earth), List.of());
        GameState state = state(List.of("electricity", "industrial_production", "electronics", "electronic_computers",
                        "solar_power", "solar_panel_manufacturing", "wind_power", "hydropower"), 0.0, 500.0).toBuilder()
                .solarSystems(List.of(sol))
                .industrialFacilities(List.of(plant("solar", "solar_power", "moon"),
                        plant("wind", "wind_power", "moon"),
                        plant("hydro", "hydropower", "moon"))).build();

        var result = generator.process(state, Map.of("solar", 100, "wind", 100, "hydro", 100), Map.of(), false);
        assertEquals(6_000.0, result.generationKw().get("moon"), 0.001);
        assertEquals(0.0, result.accounts().get(1).generatedKwh(), 0.001);
        assertEquals(0.0, result.accounts().get(2).generatedKwh(), 0.001);
    }

    @Test
    void orbitalStationGenerationAndModuleDemandJoinItsLocalIndustryGrid() {
        var solar = new com.spaceconquest.engine.macrostructure.StationModule("solar", "Solar array",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_SOLAR_ARRAY, 4, 2500,
                0, 500, Map.of(), "technician", 0, true);
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station", "Orbital base", "sol",
                "earth", "empire", "PUBLIC_STATE", 12, List.of(solar), Map.of(), 500, 100,
                0, 0, 1000, 1000, "steel", 0, true);
        var state = state(List.of("electricity", "solar_power"), 0, 500).toBuilder()
                .orbitalStations(List.of(station)).industrialFacilities(List.of()).build();

        var generated = generator.process(state, Map.of(), Map.of(), false);
        var grid = new PowerProcessor().balanceDay(state, generated.generationKw(), Map.of()).grids().stream()
                .filter(item -> item.entityId().equals(station.id())).findFirst().orElseThrow();

        assertEquals(500, generated.generationKw().get(station.id()), 0.001);
        assertEquals(100, grid.totalDemandKw(), 0.001);
        assertEquals(400, grid.netBalanceKw(), 0.001);
    }

    @Test void normalDispatchBuysOnlyFuelForDemandAndAvailableBatteryRoom() {
        var state = state(List.of("electricity", "nuclear_fission"), 10, 500).toBuilder()
                .powerGrids(List.of(new PowerGridState("earth", 0, 0, 0, 2000, 0, false))).build();
        var result = generator.process(state, Map.of("reactor", 100), Map.of());
        assertEquals(2000, result.accounts().getFirst().generatedKwh(), 1e-8);
        assertEquals(10.0 * 2000 / 240000 * 2 * 1.05, result.accounts().getFirst().inputCostsCredits(), 1e-8);
        var full = state.toBuilder().powerGrids(List.of(new PowerGridState("earth", 0, 0, 0, 2000, 2000, false))).build();
        var idle = generator.process(full, Map.of("reactor", 100), Map.of());
        assertEquals(0, idle.accounts().getFirst().generatedKwh());
        assertEquals(0, idle.accounts().getFirst().inputCostsCredits());
        assertEquals(10, idle.hubs().getFirst().activeOrders().get("refined_uranium").supplyKg());
    }

    @Test void protectedIndustrialLoadCanBootstrapDemandDrivenGeneration() {
        GameState base = state(List.of("electricity", "nuclear_fission",
                "surface_water_treatment", "industrial_surface_water_treatment"), 10.0, 500.0);
        IndustrialFacility water = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                new IndustrialFacility("water", "earth", "industrial_surface_water_treatment", "empire",
                        IndustrialFacility.PUBLIC_STATE, 1, 2, "technician", false, 0.0));
        GameState withWater = base.toBuilder().industrialFacilities(List.of(base.industrialFacilities().getFirst(), water))
                .industryAccounts(List.of(IndustryAccount.empty("reactor").withOperatingCash(500.0),
                        IndustryAccount.empty("water")))
                .facilityMarketHubIds(Map.of("reactor", "hub", "water", "hub"))
                .powerGrids(List.of(new PowerGridState("earth", 0.0, 0.0, 0.0, 0.0, 0.0, false)))
                .solarSystems(List.of(new SolarSystem("sol", "Sol", "", 0.0, 0.0, 0.0,
                        1.989e30, 1.0, "Yellow", List.of(new Planet("earth", "Earth", "", 1.0, 1.0,
                        149_600_000.0, 0.0, 12_742.0, "terrestrial", "nitrogen_oxygen", true, 0.7,
                        List.of(), List.of(), List.of())), List.of())))
                .build();
        assertTrue(FacilityManufacturingCapacity.canOperate(withWater, water),
                "commissioned water utility should be operable: " + DevelopedFactory.installation(water));
        var probe = new PowerProcessor().balanceDay(withWater, Map.of("earth", 10_000.0),
                Map.of("reactor", 100, "water", 2));
        assertTrue(probe.grids().getFirst().totalDemandKw() > 0.0,
                "fixture must represent the powered water load: " + probe);

        var result = generator.process(withWater, Map.of("reactor", 100), Map.of());

        assertTrue(result.generationKw().get("earth") > 0.0,
                "the protected water load must be forecast even before it has paid, powered workers: "
                        + result.generationKw() + " / " + result.accounts());
        assertTrue(result.accounts().getFirst().generatedKwh() > 0.0);
        assertTrue(result.accounts().getFirst().inputCostsCredits() > 0.0);
    }

    @Test void anUnfueledPlantDoesNotCurtailAnotherPlantsAvailableOutput() {
        var state = state(List.of("electricity", "nuclear_fission", "combustion_power"), 0, 500);
        var burner = plant("burner", "combustion_power");
        var hub = new CommercialHub("hub", "earth", 0, 1000, 100, 10,
                Map.of("hydrocarbons", new MarketOrder("hydrocarbons", 100, 0, 2, 0)));
        state = state.toBuilder().industrialFacilities(List.of(state.industrialFacilities().getFirst(), burner)).commercialHubs(List.of(hub))
                .industryAccounts(List.of(IndustryAccount.empty("reactor").withOperatingCash(500), IndustryAccount.empty("burner").withOperatingCash(500)))
                .powerGrids(List.of(new PowerGridState("earth", 0, 0, 0, 1000, 0, false))).build();
        var result = generator.process(state, Map.of("reactor", 100, "burner", 100), Map.of());
        assertEquals(1000, result.accounts().stream().mapToDouble(IndustryAccount::generatedKwh).sum(), 1e-8);
        assertEquals(0, result.accounts().getFirst().generatedKwh());
    }

    private IndustrialFacility plant(String id, String application) {
        return plant(id, application, "earth");
    }

    private IndustrialFacility plant(String id, String application, String bodyId) {
        return com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(id, bodyId, application, "empire",
                IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0.0));
    }

    private GameState state(List<String> tech, double fuelKg, double treasury) {
        var knowledge = new java.util.ArrayList<>(tech); knowledge.add("nuclear_power_app"); knowledge.add("industrial_production");
        Empire empire = new Empire("empire", "Empire", "human", "Individualist", treasury,
                0.2, List.of("sol"), List.of(), Map.of(), knowledge, List.of());
        IndustrialFacility reactor = plant("reactor", "nuclear_power_app");
        CommercialHub hub = new CommercialHub("hub", "earth", 0.05, 1_000.0, fuelKg, 10.0,
                Map.of("refined_uranium", new MarketOrder("refined_uranium", fuelKg, 0.0, 2.0, 0.0)));
        return GameState.builder().empires(List.of(empire)).industrialFacilities(List.of(reactor))
                .industryAccounts(List.of(IndustryAccount.empty("reactor").withOperatingCash(treasury)))
                .commercialHubs(List.of(hub)).marketAccounts(List.of(new MarketAccount("hub", 0.0)))
                .powerGrids(List.of(new PowerGridState("earth", 99_000.0, 5_000.0, 94_000.0,
                        0.0, 0.0, false))).build();
    }
}
