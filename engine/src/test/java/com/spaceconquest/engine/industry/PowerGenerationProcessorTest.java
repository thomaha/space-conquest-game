package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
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
        assertTrue(PowerPlantCatalog.find("geothermal_power") != null,
                "the geothermal power application should be present in the plant catalog");
        for (var entry : PowerPlantCatalog.all().entrySet()) {
            assertTrue(applications.contains(entry.getKey()), entry.getKey());
            assertTrue(technologies.contains(entry.getValue().requiredTechnology()), entry.getKey());
            assertTrue(entry.getValue().fuelMaterialId() == null
                    || materials.contains(entry.getValue().fuelMaterialId()), entry.getKey());
        }
        assertEquals(PowerPlantCatalog.DispatchMode.BALANCING,
                PowerPlantCatalog.find("natural_gas_power").dispatchMode());
        assertEquals(PowerPlantCatalog.DispatchMode.BALANCING,
                PowerPlantCatalog.find("hydropower").dispatchMode());
        assertEquals(PowerPlantCatalog.DispatchMode.PRIORITY, PowerPlantCatalog.find("solar_power").dispatchMode());
        assertEquals(PowerPlantCatalog.DispatchMode.PRIORITY, PowerPlantCatalog.find("wind_power").dispatchMode());
    }

    @Test
    void naturalGasAndHydroFillOnlyTheResidualAfterFirmGeneration() {
        var state = state(List.of("electricity", "nuclear_fission", "natural_gas_energy",
                "natural_gas_power", "hydropower", "solar_power", "solar_panel_manufacturing"),
                10.0, 100_000.0);
        var reactor = state.industrialFacilities().getFirst();
        var solar = plant("solar", "solar_power");
        var gas = plant("gas", "natural_gas_power");
        var hydro = plant("hydro", "hydropower");
        var hub = new CommercialHub("hub", "earth", 0.05, 100_000, 15_130, 10,
                Map.of("natural_gas", new MarketOrder("natural_gas", 15_120, 0, 0.001, 0),
                        "refined_uranium", new MarketOrder("refined_uranium", 10, 0, 2, 0)));
        var population = new com.spaceconquest.engine.Population("human", Map.of(20, 100_000L));
        var earth = new Planet("earth", "Earth", "", 1, 1, 149_600_000, 0, 12_742,
                "terrestrial", "nitrogen_oxygen", true, 0.7, List.of(), List.of(), List.of(population));
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.989e30, 1.0,
                "Yellow", List.of(earth), List.of());
        state = state.toBuilder().industrialFacilities(List.of(reactor, solar, gas, hydro))
                .industryAccounts(List.of(IndustryAccount.empty(reactor.id()).withOperatingCash(100_000),
                        IndustryAccount.empty(solar.id()).withOperatingCash(100_000),
                        IndustryAccount.empty(gas.id()).withOperatingCash(100_000),
                        IndustryAccount.empty(hydro.id()).withOperatingCash(100_000)))
                .commercialHubs(List.of(hub)).marketAccounts(List.of(new MarketAccount("hub", 0)))
                .solarSystems(List.of(system))
                .powerGrids(List.of(new PowerGridState("earth", 0, 20_000, -20_000, 0, 0, false))).build();

        var workers = Map.of(reactor.id(), 100, solar.id(), 100, "gas", 100, "hydro", 100);
        var full = generator.process(state, workers, Map.of(), false);
        var fullOutputByFacility = full.accounts().stream().collect(java.util.stream.Collectors.toMap(
                IndustryAccount::facilityId, account -> account.generatedKwh() / 24));
        var fullGrid = new PowerProcessor().balanceDay(state, full.generationKw(), workers).grids().getFirst();
        var result = generator.process(state, workers, Map.of());
        double firmKw = result.accounts().stream().filter(account -> account.facilityId().equals(reactor.id()))
                .mapToDouble(IndustryAccount::generatedKwh).sum() / 24;
        double solarKw = result.accounts().stream().filter(account -> account.facilityId().equals(solar.id()))
                .mapToDouble(IndustryAccount::generatedKwh).sum() / 24;
        double gasKw = result.accounts().stream().filter(account -> account.facilityId().equals("gas"))
                .mapToDouble(IndustryAccount::generatedKwh).sum() / 24;
        double hydroKw = result.accounts().stream().filter(account -> account.facilityId().equals("hydro"))
                .mapToDouble(IndustryAccount::generatedKwh).sum() / 24;
        var grid = new PowerProcessor().balanceDay(state, result.generationKw(), Map.of()).grids().getFirst();

        assertTrue(fullGrid.totalDemandKw() > fullOutputByFacility.get(reactor.id()),
                "fixture load must exceed firm generation");
        assertEquals(fullOutputByFacility.get(reactor.id()), firmKw, 0.01,
                "firm nuclear generation should run at its available output before balancing plants");
        assertEquals(fullOutputByFacility.get(solar.id()), solarKw, 0.01,
                "available solar output should be used before firm and balancing generation");
        assertTrue(gasKw > 0 && gasKw < fullOutputByFacility.get("gas"),
                "gas should supply only its share of the residual load: gas=" + gasKw
                        + ", full=" + fullOutputByFacility + ", result=" + result.generationKw());
        assertTrue(hydroKw > 0 && hydroKw < fullOutputByFacility.get("hydro"),
                "hydro should supply only its share of the residual load");
        assertEquals(grid.totalDemandKw(), result.generationKw().get("earth"), 0.01,
                "flexible plants should bring generation up to the forecast grid demand");
    }

    @Test
    void priorityRenewablesAreCurtailedBeforeFirmAndBalancingPlants() {
        var base = state(List.of("electricity", "nuclear_fission", "natural_gas_energy", "natural_gas_power",
                        "solar_power", "solar_panel_manufacturing", "electronics", "electronic_computers"),
                10.0, 100_000.0);
        var reactor = base.industrialFacilities().getFirst();
        var solar = plant("solar", "solar_power");
        var gas = plant("gas", "natural_gas_power");
        var population = new com.spaceconquest.engine.Population("human", Map.of(20, 1_000L));
        var earth = new Planet("earth", "Earth", "", 1, 1, 149_600_000, 0, 12_742,
                "terrestrial", "nitrogen_oxygen", true, 0.7, List.of(), List.of(), List.of(population));
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.989e30, 1.0,
                "Yellow", List.of(earth), List.of());
        var gasOrder = new MarketOrder("natural_gas", 17_200, 0, 0.001, 0);
        var gasHub = new CommercialHub("hub", "earth", 0.05, 100_000, 17_200, 10,
                Map.of("refined_uranium", new MarketOrder("refined_uranium", 10, 0, 2, 0),
                        "natural_gas", gasOrder));
        var state = base.toBuilder().industrialFacilities(List.of(reactor, solar, gas))
                .industryAccounts(List.of(IndustryAccount.empty(reactor.id()).withOperatingCash(100_000),
                        IndustryAccount.empty(solar.id()).withOperatingCash(100_000),
                        IndustryAccount.empty(gas.id()).withOperatingCash(100_000)))
                .commercialHubs(List.of(gasHub))
                .solarSystems(List.of(system))
                .powerGrids(List.of(new PowerGridState("earth", 0, 0, 0, 0, 0, false))).build();
        var workers = Map.of(reactor.id(), 100, solar.id(), 100, gas.id(), 100);
        var loadGrid = new PowerProcessor().balanceDay(state, Map.of("earth", 15_000.0), workers).grids().getFirst();
        assertTrue(loadGrid.totalDemandKw() > 0 && loadGrid.totalDemandKw() < 6_000,
                "fixture population load should be below the available solar output");

        var result = generator.process(state, workers, Map.of());

        double reactorKw = result.accounts().stream().filter(account -> account.facilityId().equals(reactor.id()))
                .mapToDouble(IndustryAccount::generatedKwh).sum() / 24;
        double solarKw = result.accounts().stream().filter(account -> account.facilityId().equals(solar.id()))
                .mapToDouble(IndustryAccount::generatedKwh).sum() / 24;
        double gasKw = result.accounts().stream().filter(account -> account.facilityId().equals(gas.id()))
                .mapToDouble(IndustryAccount::generatedKwh).sum() / 24;
        assertEquals(0.0, reactorKw, 0.001, "firm capacity should stay idle while priority output can cover demand");
        assertEquals(0.0, gasKw, 0.001, "balancing generation should stay idle while priority output can cover demand");
        assertEquals(loadGrid.totalDemandKw(), solarKw, 0.01,
                "priority renewable output should be curtailed to the local load");
        assertEquals(17_200.0, result.hubs().getFirst().activeOrders().get("natural_gas").supplyKg(), 0.001,
                "an idle balancing plant should not consume its fuel reserve");
    }

    @Test
    void independentCorporationCanQualifyItsPowerPlantWithItsOwnResearch() throws IOException {
        var source = plant("reactor", "nuclear_power_app");
        var facility = new IndustrialFacility(source.id(), source.planetId(), source.applicationId(), "corp",
                IndustrialFacility.PRIVATE_CORPORATE, source.tier(), source.allocatedWorkers(),
                source.workerProfessionId(), false, 0, source.productionEquipment());
        var corporation = new Corporation("corp", "Independent", null, "earth", "ENERGY",
                100_000, List.of(), List.of(), List.of());
        var applicationOwner = DataModelLoader.loadTechnologies().stream()
                .filter(technology -> technology.applications().stream()
                        .anyMatch(application -> application.id().equals(facility.applicationId())))
                .findFirst().orElseThrow();
        var application = applicationOwner.applications().stream()
                .filter(value -> value.id().equals(facility.applicationId())).findFirst().orElseThrow();
        var knowledge = com.spaceconquest.engine.technology.DevelopmentKnowledge.empty()
                .learn("corp", "electricity", 1).learn("corp", "nuclear_fission", 1)
                .learn("corp", applicationOwner.id(), 1).learn("corp", facility.applicationId(), 1);
        for (String prerequisite : applicationOwner.requiredTechnologies())
            knowledge = knowledge.learn("corp", prerequisite, 1);
        for (String prerequisite : application.requiredTechnologies())
            knowledge = knowledge.learn("corp", prerequisite, 1);
        var state = GameState.builder().corporations(List.of(corporation))
                .developmentKnowledge(knowledge).industrialFacilities(List.of(facility)).build();

        assertTrue(PowerGenerationProcessor.researchAllows(state, facility,
                PowerPlantCatalog.forFacility(facility)));
    }

    @Test
    void geothermalPotentialOnlyScalesAResearchedBuiltAndStaffedPlant() {
        GameState base = state(List.of("electricity", "geothermal_energy", "geothermal_power"),
                0.0, 100_000.0);
        var plant = plant("geothermal", "geothermal_power");
        var earth = planetWithGeothermalIndex(1.0);
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.989e30, 1.0,
                "Yellow", List.of(earth), List.of());
        var built = base.toBuilder().industrialFacilities(List.of(plant))
                .industryAccounts(List.of(IndustryAccount.empty(plant.id()).withOperatingCash(100_000)))
                .solarSystems(List.of(system)).build();

        var output = generator.process(built, Map.of(plant.id(), 100), Map.of(), false);
        assertEquals(5_000.0, output.generationKw().get("earth"), 0.001);

        var volcanicallyActiveEarth = planetWithGeothermalIndex(1.0, true);
        var activeVolcanismState = built.toBuilder().solarSystems(List.of(new SolarSystem(
                "sol", "Sol", "", 0, 0, 0, 1.989e30, 1.0, "Yellow",
                List.of(volcanicallyActiveEarth), List.of()))).build();
        var activeVolcanismOutput = generator.process(activeVolcanismState,
                Map.of(plant.id(), 100), Map.of(), false);
        assertEquals(output.generationKw().get("earth"), activeVolcanismOutput.generationKw().get("earth"),
                0.001, "volcanism status must not replace the geothermal site index");

        var highPotential = base.toBuilder().industrialFacilities(List.of(plant))
                .industryAccounts(List.of(IndustryAccount.empty(plant.id()).withOperatingCash(100_000)))
                .solarSystems(List.of(new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.989e30, 1.0,
                        "Yellow", List.of(planetWithGeothermalIndex(2.0)), List.of()))).build();
        var higherOutput = generator.process(highPotential, Map.of(plant.id(), 100), Map.of(), false);
        assertEquals(10_000.0, higherOutput.generationKw().get("earth"), 0.001);

        var largerPlant = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                new IndustrialFacility(plant.id(), plant.planetId(), plant.applicationId(), plant.ownerEntityId(),
                        plant.ownershipType(), plant.tier(), plant.allocatedWorkers(), plant.workerProfessionId(),
                        plant.isUndergoingExpansion(), plant.expansionProgress()), Map.of(), Map.of(), 1, 2);
        var largerPlantState = built.toBuilder().industrialFacilities(List.of(largerPlant))
                .industryAccounts(List.of(IndustryAccount.empty(largerPlant.id()).withOperatingCash(100_000))).build();
        var largerPlantOutput = generator.process(largerPlantState, Map.of(largerPlant.id(), 100), Map.of(), false);
        assertEquals(5_000.0 * com.spaceconquest.engine.industry.FactorySizing.multiplier(2),
                largerPlantOutput.generationKw().get("earth"), 0.001,
                "a size-two plant should scale output with its installed capacity multiplier");

        var unbuilt = base.toBuilder().solarSystems(List.of(system)).build();
        var noPlant = generator.process(unbuilt, Map.of(), Map.of(), false);
        assertEquals(0.0, noPlant.generationKw().getOrDefault("earth", 0.0), 0.001);

        var noPotential = base.toBuilder().industrialFacilities(List.of(plant))
                .industryAccounts(List.of(IndustryAccount.empty(plant.id()).withOperatingCash(100_000)))
                .solarSystems(List.of(new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.989e30, 1.0,
                        "Yellow", List.of(planetWithGeothermalIndex(0.0)), List.of()))).build();
        var noResource = generator.process(noPotential, Map.of(plant.id(), 100), Map.of(), false);
        assertEquals(0.0, noResource.generationKw().get("earth"), 0.001);
    }

    @Test
    void tidalGeothermalPotentialCanPowerAPlantOnAnActiveMoon() {
        var base = state(List.of("electricity", "geothermal_energy", "geothermal_power"), 0.0, 100_000.0);
        var plant = plant("moon-geothermal", "geothermal_power", "moon");
        var moon = new Moon("moon", "Active moon", "", 8.9e22, 1.2, 4 * 139_820.0, 3_000,
                "trace_nitrogen", false, 0, List.of(), List.of(), 1.5);
        var gasGiant = new Planet("giant", "Gas giant", "", 1.898e27, 24.8, 778_000_000,
                0, 139_820, "gas_giant", "hydrogen", false, 0, List.of(), List.of(moon), List.of(), 0);
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.989e30, 1.0,
                "Yellow", List.of(gasGiant), List.of());
        var orbitalState = base.toBuilder().solarSystems(List.of(system)).industrialFacilities(List.of(plant))
                .industryAccounts(List.of(IndustryAccount.empty(plant.id()).withOperatingCash(100_000))).build();

        var output = generator.process(orbitalState, Map.of(plant.id(), 100), Map.of(), false);

        assertEquals(7_500.0, output.generationKw().get("moon"), 0.001);
    }

    private Planet planetWithGeothermalIndex(double index) {
        return planetWithGeothermalIndex(index, false);
    }

    private Planet planetWithGeothermalIndex(double index, boolean activeVolcanism) {
        return new Planet("earth", "Earth", "", 1.0, 1.0, 149_600_000.0,
                0.0, 12_742.0, "terrestrial", "nitrogen_oxygen", true, 0.7,
                List.of(), List.of(), List.of(), index, activeVolcanism);
    }

    @Test
    void staffedReactorPaysForFuelAndReplacesStoredGenerationEstimate() {
        GameState state = state(List.of("electricity", "nuclear_fission"), 10.0, 500.0);
        var result = generator.process(state, Map.of("reactor", 100), Map.of("reactor", 40.0), false);

        assertEquals(10_000.0, result.generationKw().get("earth"), 0.001);
        assertEquals(240_000.0, result.accounts().getFirst().generatedKwh(), 0.001);
        assertEquals(2.01, result.accounts().getFirst().inputCostsCredits(), 0.001);
        assertEquals(500.0, result.empires().getFirst().treasuryCredits(), 0.001);
        assertEquals(497.99, result.industryAccounts().getFirst().operatingCashCredits(), 0.001);
        assertEquals(9.0, result.hubs().getFirst().activeOrders().get("refined_uranium").supplyKg(), 0.001);
        assertEquals(2.01, result.marketAccounts().getFirst().unsettledSalesCredits(), 0.001);

        GameState fueled = state.toBuilder().empires(result.empires()).commercialHubs(result.hubs())
                .marketAccounts(result.marketAccounts()).build();
        var grid = new PowerProcessor().balanceDay(fueled, result.generationKw(), Map.of()).grids().getFirst();
        assertEquals(10_000.0, grid.totalGenerationKw(), 0.001);
        assertFalse(grid.isDeficitBrownoutActive());
    }

    @Test
    void generatorRunsOnlyTheCapacityCoveredByItsMaintenance() {
        var initial = state(List.of("electricity", "nuclear_fission"), 10.0, 500.0)
                .toBuilder().industryAccounts(List.of(IndustryAccount.empty("reactor")
                        .withOperatingCash(500).withAssetConditionFraction(0.4))).build();

        var result = generator.process(initial, Map.of("reactor", 100), Map.of(), false);

        assertEquals(4_000.0, result.generationKw().get("earth"), 0.001);
        assertEquals(96_000.0, result.accounts().getFirst().generatedKwh(), 0.001);
        assertEquals(0.0, result.accounts().getFirst().inputCostsCredits(), 0.001,
                "the 0.4 kg/day draw rounds to zero at whole-kilogram resolution");
    }

    @Test
    void generatorFuelFundingIncludesHubProfitMargin() {
        GameState state = state(List.of("electricity", "nuclear_fission"), 10.0, 22.0);
        var hub = state.commercialHubs().getFirst().withTransactionProfitMarginRate(0.10);
        state = state.toBuilder().commercialHubs(List.of(hub)).build();

        var result = generator.process(state, Map.of("reactor", 100), Map.of("reactor", 40.0), false);

        assertEquals(10_000.0, result.generationKw().get("earth"), 0.001);
        assertEquals(2.2, result.accounts().getFirst().inputCostsCredits(), 0.001);
        assertEquals(2.2, result.marketAccounts().getFirst().unsettledSalesCredits(), 0.001);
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
        assertEquals(201.0, result.accounts().get(1).inputCostsCredits(), 0.001);
        assertEquals(10.05, result.accounts().get(2).inputCostsCredits(), 0.001);
        assertEquals(0.0, result.hubs().getFirst().activeOrders().get("hydrocarbons").supplyKg(), 0.001);
        assertEquals(0.0, result.hubs().getFirst().activeOrders().get("fusion_fuel_pellets").supplyKg(), 0.001);
    }

    @Test
    void thermalPowerPlantRequiresCoalAndUsesItsDeclaredHeatRate() {
        GameState base = state(List.of("electricity", "thermoelectric_power"), 0.0, 100_000.0);
        var coalPlant = plant("coal-plant", "thermoelectric_power");
        var unfueled = base.toBuilder().industrialFacilities(List.of(coalPlant))
                .industryAccounts(List.of(IndustryAccount.empty(coalPlant.id()).withOperatingCash(100_000)))
                .build();
        var noCoal = generator.process(unfueled, Map.of(coalPlant.id(), 100), Map.of(), false);
        assertEquals(0.0, noCoal.generationKw().get("earth"), 0.001);

        var coalHub = new CommercialHub("hub", "earth", 0.05, 100_000.0, 43_200.0, 10.0,
                Map.of("thermal_coal", new MarketOrder("thermal_coal", 43_200.0, 0.0, 0.001, 0.0)));
        var fueled = unfueled.toBuilder().commercialHubs(List.of(coalHub)).build();
        var generation = generator.process(fueled, Map.of(coalPlant.id(), 100), Map.of(), false);
        assertEquals(4_500.0, generation.generationKw().get("earth"), 0.001);
        assertEquals(0.0, generation.hubs().getFirst().activeOrders().get("thermal_coal").supplyKg(), 0.001);
    }

    @Test
    void naturalGasPlantConsumesLocallySuppliedGasAtItsDeclaredHeatRate() {
        GameState base = state(List.of("electricity", "natural_gas_energy", "natural_gas_power"),
                0.0, 100_000.0);
        var plant = plant("gas-plant", "natural_gas_power");
        var emptyHub = new CommercialHub("hub", "earth", 0.05, 100_000.0, 0.0, 10.0,
                Map.of("natural_gas", new MarketOrder("natural_gas", 0.0, 0.0, 0.001, 0.0)));
        var setup = base.toBuilder().industrialFacilities(List.of(plant))
                .industryAccounts(List.of(IndustryAccount.empty(plant.id()).withOperatingCash(100_000)))
                .commercialHubs(List.of(emptyHub)).build();
        var absentFuel = generator.process(setup, Map.of(plant.id(), 100), Map.of(), false);
        assertEquals(0.0, absentFuel.generationKw().get("earth"), 0.001);

        var gasHub = new CommercialHub("hub", "earth", 0.05, 100_000.0, 15_120.0, 10.0,
                Map.of("natural_gas", new MarketOrder("natural_gas", 15_120.0, 0.0, 0.001, 0.0)));
        var fueled = setup.toBuilder().commercialHubs(List.of(gasHub)).build();
        var generation = generator.process(fueled, Map.of(plant.id(), 100), Map.of(), false);
        assertEquals(4_500.0, generation.generationKw().get("earth"), 0.001);
        assertEquals(0.0, generation.hubs().getFirst().activeOrders().get("natural_gas").supplyKg(), 0.001);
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
        assertEquals(10_050, running.accounts().getFirst().inputCostsCredits(), 0.001);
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
        assertEquals(1992, result.accounts().getFirst().generatedKwh(), 1e-8);
        assertEquals(0.0, result.accounts().getFirst().inputCostsCredits(), 1e-8,
                "sub-kilogram nuclear fuel demand rounds to zero");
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
        assertEquals(0.0, result.accounts().getFirst().inputCostsCredits(), 1e-8,
                "the protected low-load request needs less than one kilogram of fuel");
    }

    @Test void activeSheddableFactoryDemandCanBootstrapDemandDrivenGeneration() {
        GameState base = state(List.of("electricity", "nuclear_fission", "industrial_production",
                "consumer_goods_mfg", "pyro_iron_smelting", "alloy_steel"), 10.0, 100_000.0);
        IndustrialFacility steel = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                new IndustrialFacility("steel", "earth", "alloy_steel", "empire",
                        IndustrialFacility.PUBLIC_STATE, 1, 1_000, "industrial_worker", false, 0.0));
        var activeOrder = new com.spaceconquest.engine.economy.BusinessOperatingPlan.Decision(
                500, true, "active order", 100_000, 100_000);
        GameState withSteel = base.toBuilder().industrialFacilities(List.of(base.industrialFacilities().getFirst(), steel))
                .industryAccounts(List.of(IndustryAccount.empty("reactor").withOperatingCash(100_000),
                        IndustryAccount.empty("steel").withOperatingCash(100_000)))
                .businessLedger(base.businessLedger().withDecisions(Map.of("steel", activeOrder)))
                .powerGrids(List.of(new PowerGridState("earth", 0, 0, 0, 0, 0, false))).build();

        var result = generator.process(withSteel, Map.of("reactor", 100), Map.of());
        var balance = new PowerProcessor().balanceDay(withSteel, result.generationKw(),
                Map.of("reactor", 100, "steel", 1_000));
        double fullStaffDemandKwh = ProductionWork.requestedKw(withSteel, steel, 1_000) * 24;

        assertTrue(result.generationKw().getOrDefault("earth", 0.0) > 0,
                "demand-driven generation should see active industrial demand before its workers are paid: "
                        + result.generationKw() + ", canOperate=" + FacilityManufacturingCapacity.canOperate(withSteel, steel)
                        + ", decision=" + withSteel.businessLedger().operatingDecisions().get("steel")
                        + ", definition=" + PowerProcessor.factoryDefinition(steel));
        assertEquals(fullStaffDemandKwh, balance.productionEnergyKwh().getOrDefault("steel", 0.0), 0.01,
                "an active order should forecast assigned capacity even if the previous operating decision was throttled");
    }

    @Test void protectedLoadWithNoOperatingDecisionDoesNotKeepGenerationRunning() {
        GameState base = state(List.of("electricity", "nuclear_fission",
                "surface_water_treatment", "industrial_surface_water_treatment"), 10.0, 500.0);
        IndustrialFacility water = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                new IndustrialFacility("water", "earth", "industrial_surface_water_treatment", "empire",
                        IndustrialFacility.PUBLIC_STATE, 1, 2, "technician", false, 0.0));
        var noWork = new com.spaceconquest.engine.economy.BusinessOperatingPlan.Decision(
                0, false, "no order", 0, 0);
        GameState withIdleWater = base.toBuilder().industrialFacilities(List.of(base.industrialFacilities().getFirst(), water))
                .industryAccounts(List.of(IndustryAccount.empty("reactor").withOperatingCash(500.0),
                        IndustryAccount.empty("water")))
                .facilityMarketHubIds(Map.of("reactor", "hub", "water", "hub"))
                .businessLedger(base.businessLedger().withDecisions(Map.of("water", noWork)))
                .powerGrids(List.of(new PowerGridState("earth", 0.0, 0.0, 0.0, 0.0, 0.0, false)))
                .solarSystems(List.of(new SolarSystem("sol", "Sol", "", 0.0, 0.0, 0.0,
                        1.989e30, 1.0, "Yellow", List.of(new Planet("earth", "Earth", "", 1.0, 1.0,
                        149_600_000.0, 0.0, 12_742.0, "terrestrial", "nitrogen_oxygen", true, 0.7,
                        List.of(), List.of(), List.of())), List.of())))
                .build();

        var result = generator.process(withIdleWater, Map.of("reactor", 100), Map.of());

        assertEquals(0.0, result.generationKw().getOrDefault("earth", 0.0), 1e-8,
                "an explicit no-work decision should not be projected as protected grid demand");
        assertEquals(0.0, result.accounts().getFirst().generatedKwh(), 1e-8);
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
        assertEquals(1008, result.accounts().stream().mapToDouble(IndustryAccount::generatedKwh).sum(), 1e-8);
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
