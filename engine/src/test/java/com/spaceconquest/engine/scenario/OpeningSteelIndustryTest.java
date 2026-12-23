package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OpeningSteelIndustryTest {
    @Test void commodityReferencePricesUseApproximateEuroScaleForBulkMaterials() {
        assertEquals(0.90, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("steel"), 1e-9);
        assertEquals(0.68, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("crude_steel"), 1e-9);
        assertEquals(0.12, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("cement"), 1e-9);
        assertEquals(0.09, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("iron_ore"), 1e-9);
        assertEquals(0.50, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("pig_iron"), 1e-9);
        assertEquals(0.395, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("steel_scrap"), 1e-9);
        assertEquals(0.22, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("metallurgical_coal"), 1e-9);
        assertEquals(0.30, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("metallurgical_coke"), 1e-9);
        assertEquals(0.30, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("direct_reduced_iron"), 1e-9);
        assertEquals(0.065, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("oxygen_gas"), 1e-9);
        assertEquals(3.15, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("graphite_electrodes"), 1e-9);
        assertEquals(8.80, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("refined_copper"), 1e-9);
        assertEquals(1.0, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("unpriced_intermediate"), 1e-9);
    }

    @Test void steelmakingInputBillsMatchEuroAdjustedRouteBenchmarks() {
        assertEquals(0.306, steelRouteInputCostPerKg("pyro_iron_smelting"), 0.002);
        assertEquals(0.556, steelRouteInputCostPerKg("alloy_steel"), 0.003);
        assertEquals(0.419, steelRouteInputCostPerKg("electric_arc_steelmaking"), 0.003);
    }

    private static double steelRouteInputCostPerKg(String applicationId) {
        var recipe = IndustryRecipeCatalog.find(applicationId);
        double inputBill = recipe.inputsKg().entrySet().stream().mapToDouble(input ->
                input.getValue() * com.spaceconquest.engine.market.MarketProcessor
                        .basePricePerKg(input.getKey())).sum();
        double outputKg = recipe.outputsKg().getOrDefault("crude_steel", recipe.outputsKg().get("pig_iron"));
        return inputBill / outputKg;
    }

    @Test void contemporaryMachineryOutputAndWorkforceMatchGlobalReferenceScale() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var definition = OpeningIndustryDefinition.load().getFirst();
        var body = state.solarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> !planet.populations().isEmpty())
                .max(Comparator.comparingLong(planet -> planet.populations().stream()
                        .mapToLong(Population::totalCount).sum())).orElseThrow();
        long residents = body.populations().stream().mapToLong(Population::totalCount).sum();
        double annualMachineryTarget = definition.residentAnnualOutputKgPerResident()
                .get("machinery") * residents;
        var facility = state.industrialFacilities().stream()
                .filter(value -> value.applicationId().equals("machinery_manufacturing")).findFirst().orElseThrow();
        var work = ProductionWork.quote(state, facility, facility.allocatedWorkers());
        var recipe = DevelopmentKnowledge.definition("machinery_manufacturing").generation(1).recipe();

        assertEquals(28.5, definition.residentAnnualOutputKgPerResident().get("machinery"), 1e-9);
        assertEquals(48, recipe.workersPerBatch());
        assertEquals(48, recipe.work().equipment().referenceOperators());
        assertTrue(annualMachineryTarget >= 220_000_000_000.0
                && annualMachineryTarget <= 250_000_000_000.0,
                "Contemporary output target should fall within the global 220–250 Mt range: " + annualMachineryTarget);
        assertTrue(facility.allocatedWorkers() >= 30_000_000
                && facility.allocatedWorkers() <= 35_000_000,
                "The baseline machinery workforce should match the global 30–35M reference: "
                        + facility.allocatedWorkers());
        assertTrue(work.batchesPerDay() > 0);
    }

    @Test void contemporaryStartKnowsAndProducesItsDeclaredIndustrialEnablers() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var definition = OpeningIndustryDefinition.load().getFirst();
        var owner = state.empires().stream().filter(empire -> empire.id().equals(definition.empireId()))
                .findFirst().orElseThrow();
        var required = List.of("computers", "electronics", "robotics", "artificial_intelligence",
                "batteries", "civilian_sensor_arrays", "hydrocarbons_mining", "machinery_manufacturing",
                "machine_tool_manufacturing", "electronic_computers", "rocket_structural_materials",
                "photovoltaic_panels_and_spacecraft_arrays",
                "alloy_and_stainless_steel", "spacecraft_control_systems", "launch_facilities", "uncrewed_control_module_production",
                "crewed_command_capsule_production", "rocket_engines", "rocket_propellant_tanks");
        for (String technology : required) {
            assertTrue(owner.unlockedTechIds().contains(technology), technology + " should start researched");
            assertEquals(StartingEconomySetup.load().scenarioStartingGenerations().getOrDefault(GameStartScenario.PRE_SPACE_FLIGHT, Map.of())
                    .getOrDefault(technology, 1), state.developmentKnowledge().level(state, owner.id(), technology), technology);
        }
        assertTrue(owner.unlockedTechIds().contains("energy_weapons"),
                "Present-day laser applications should be available at the contemporary baseline");
        assertTrue(owner.unlockedTechIds().contains("laser_weapons"),
                "Laser technology already demonstrated today should be available at the basic level");
        assertEquals("launch_facilities", com.spaceconquest.engine.ship.ShipyardTechnology.application("surface_shipyard"));
        assertTrue(com.spaceconquest.engine.ship.ShipyardTechnology.yard("surface_shipyard").surface());
        assertEquals("space_stations", com.spaceconquest.engine.ship.ShipyardTechnology.application("SHIPYARD_GRID"));
        var factories = state.industrialFacilities().stream()
                .filter(facility -> facility.id().startsWith("opening:" + owner.id() + ":"))
                .collect(java.util.stream.Collectors.toMap(IndustrialFacility::applicationId, facility -> facility));
        for (String application : List.of("electronics", "machinery_manufacturing",
                "machine_tool_manufacturing", "electronic_computers", "batteries", "ship_structure_forming",
                "solar_panel_manufacturing",
                "civilian_sensor_arrays", "uncrewed_control_module_production",
                "crewed_command_capsule_production", "rocket_engines", "rocket_propellant_tanks")) {
            var factory = factories.get(application);
            assertNotNull(factory, application + " factory should be operating at game start");
            assertTrue(ProductionWork.quote(state, factory, factory.allocatedWorkers()).batchesPerDay() > 0,
                    application + " should have a production-capable workforce and equipment");
        }
        var batteryFactory = factories.get("lead_acid_battery_manufacturing");
        assertNotNull(batteryFactory, "The contemporary baseline should produce established lead-acid batteries");
        assertTrue(ProductionWork.quote(state, batteryFactory, batteryFactory.allocatedWorkers()).batchesPerDay() > 0);
        var laser = DevelopmentKnowledge.definition("laser_weapons").generation(1);
        assertEquals(Map.of("electronics", 1), laser.researchRequirements());
        assertEquals(Map.of("electronics", 1), laser.productRequirements());
        assertFalse(laser.constructionRequirements().containsKey("electronic_computers"),
                "A level-one laser module needs matching electronics, not a separate computer grade");
        assertEquals(Map.of("electronics", 1, "electronic_computers", 1),
                DevelopmentKnowledge.definition("civilian_sensor_arrays").generation(1).productRequirements());
        var catalog = DataModelLoader.loadTechnologies();
        var laserTechnology = catalog.stream().filter(technology -> technology.id().equals("energy_weapons"))
                .findFirst().orElseThrow();
        var laserApplication = laserTechnology.applications().stream()
                .filter(application -> application.id().equals("laser_weapons")).findFirst().orElseThrow();
        assertFalse(laserTechnology.requiredTechnologies().contains("energy_fields"));
        assertFalse(laserApplication.requiredTechnologies().contains("energy_fields"));
        assertEquals(Map.of("industrial_production", 1, "computers", 1, "electronics", 1),
                DevelopmentKnowledge.definition("robotics").generation(1).researchRequirements());
    }

    @Test void openingCementStocksCoverThePlannedConcreteWork() throws Exception {
        var state = new GalaxyGenerator(43L).generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var definition = OpeningIndustryDefinition.load().getFirst();
        var plan = openingPlan(state, definition);
        plan.balancePower();
        assertFalse(definition.residentAnnualOutputKgPerResident().containsKey("cement"));
        assertTrue(plan.dailyMaintenance.getOrDefault("precast_concrete", 0.0) > 0);
        var hub = state.commercialHubs().stream().filter(h -> plan.body.id().equals(h.entityId()))
                .findFirst().orElseThrow();
        var cement = hub.activeOrders().get("cement");
        double days = com.spaceconquest.engine.market.MarketStockpilePolicy.refillHorizonDays();
        assertTrue(cement.demandKg() > 0);
        assertEquals(cement.demandKg() * days, cement.supplyKg(), 1.0);
        assertTrue(cement.supplyKg() >= plan.dailyInputs.get("cement"),
                "Opening reserves must cover at least one day of planned cement inputs");
    }

    @Test void openingSupplierCapacityUsesBenchmarkAsFloorOverModeledUse() throws Exception {
        assertEquals(100, OpeningIndustryPlan.capacityTargetKgPerDay(40, 0, 100));
        assertEquals(140, OpeningIndustryPlan.capacityTargetKgPerDay(140, 0, 100));
        assertEquals(100, OpeningIndustryPlan.capacityTargetKgPerDay(40, 10, 100));
        assertEquals(50, OpeningIndustryPlan.capacityTargetKgPerDay(40, 10, 0));
        assertEquals(60, OpeningIndustryPlan.capacityTargetKgPerDay(40, 10, 100, 40));
        assertEquals(0, OpeningIndustryPlan.capacityTargetKgPerDay(40, 10, 100, 140));

        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var definition = OpeningIndustryDefinition.load().getFirst();
        var plan = openingPlan(state, definition);
        for (var entry : plan.residentOutputDemandKgPerDay.entrySet()) {
            String material = entry.getKey();
            double benchmark = entry.getValue();
            double otherRetainedDemand = Math.max(0.0, plan.retainedDemand.getOrDefault(material, 0.0) - benchmark);
            double expected = OpeningIndustryPlan.capacityTargetKgPerDay(
                    plan.dailyInputs.getOrDefault(material, 0.0), otherRetainedDemand, benchmark,
                    plan.installedOutputKgPerDay.getOrDefault(material, 0.0));
            var shares = definition.residentAnnualOutputSupplierShares().getOrDefault(material,
                    Map.of(definition.suppliers().get(material), 1.0));
            double installedCapacity = shares.entrySet().stream().mapToDouble(route -> {
                var recipe = DevelopmentKnowledge.definition(route.getKey()).generation(1).recipe();
                return recipe.outputsKg().get(material) * plan.baseBatches(route.getKey())
                        * plan.units.getOrDefault(route.getKey(), 0);
            }).sum();
            assertTrue(installedCapacity + 1e-6 >= expected,
                    material + " planned supplier capacity should cover the larger of benchmark and modeled use");
        }
        String steelSupplier = definition.suppliers().get("steel");
        double steelBatch = DevelopmentKnowledge.definition(steelSupplier).generation(1).recipe()
                .outputsKg().get("steel") * plan.baseBatches(steelSupplier);
        double steelCapacity = steelBatch * plan.units.getOrDefault(steelSupplier, 0);
        double steelBenchmark = plan.residentOutputDemandKgPerDay.get("steel");
        double steelOtherDemand = Math.max(0.0, plan.retainedDemand.getOrDefault("steel", 0.0) - steelBenchmark);
        double steelTarget = OpeningIndustryPlan.capacityTargetKgPerDay(
                plan.dailyInputs.getOrDefault("steel", 0.0), steelOtherDemand, steelBenchmark,
                plan.installedOutputKgPerDay.getOrDefault("steel", 0.0));
        assertTrue(steelCapacity - steelTarget < steelBatch + 1e-6,
                "Steel benchmark must not be installed again on top of modeled recipe use");
    }

    @Test void essentialFuelAndFoodProcessesRemainAvailableDuringBrownouts() {
        for (String application : List.of("natural_gas_extraction", "thermal_coal_mining",
                "industrial_soil_cultivation", "food_processing")) {
            var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(application);
            assertNotNull(recipe, application + " should have a data-defined production recipe");
            assertNotNull(recipe.infrastructure(), application + " should declare its grid priority");
            assertFalse(recipe.infrastructure().shedDuringBrownout(),
                    application + " sustains fuel supply or basic food and should not be fully load-shed");
        }
    }

    @Test void contemporaryFerriteProductionUsesOnlySupportedLocalBariteGeology() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var owner = state.empires().stream().filter(empire -> empire.id().equals("terran_confederation"))
                .findFirst().orElseThrow();
        var home = state.solarSystems().stream().filter(system -> owner.controlledSystemIds().contains(system.id()))
                .flatMap(system -> system.planets().stream()).filter(planet -> !planet.populations().isEmpty())
                .max(Comparator.comparingLong(planet -> planet.populations().stream()
                        .mapToLong(Population::totalCount).sum())).orElseThrow();
        var facilities = state.industrialFacilities().stream().filter(facility -> facility.planetId().equals(home.id()))
                .toList();
        boolean bariteAvailable = home.resources().contains("barite_ore");
        assertEquals(bariteAvailable, facilities.stream()
                .anyMatch(facility -> facility.applicationId().equals("ferrite_magnet_manufacturing")));
        boolean bariteDeposit = state.geologicalDeposits().stream().anyMatch(deposit -> deposit.planetId().equals(home.id())
                && deposit.materialId().equals("barite_ore") && deposit.remainingVolumeKg() > 0);
        assertEquals(bariteAvailable, bariteDeposit,
                "Barite-bearing homeworlds should retain their finite starting-geology deposit");
        assertFalse(state.geologicalDeposits().stream().anyMatch(deposit -> deposit.planetId().equals(home.id())
                        && deposit.materialId().equals("barite_ore")
                        && deposit.id().startsWith("opening:")),
                "Ferrite startup must consume the existing geology reserve instead of duplicating it");
        if (bariteAvailable) {
            var hub = state.commercialHubs().stream().filter(candidate -> candidate.entityId().equals(home.id()))
                    .findFirst().orElseThrow();
            var magnetAccount = state.industryAccounts().stream()
                    .filter(account -> account.facilityId().equals(facilities.stream()
                            .filter(facility -> facility.applicationId().equals("ferrite_magnet_manufacturing"))
                            .findFirst().orElseThrow().id())).findFirst().orElseThrow();
            for (String material : List.of("barium_carbonate", "iron_ore")) {
                assertTrue(hub.activeOrders().get(material).supplyKg() > 0
                                || magnetAccount.inputStockKg().getOrDefault(material, 0.0) > 0,
                        "Ferrite production requires a funded local supply of " + material);
            }
            var engine = new SpaceConquestEngine();
            engine.applyGameState(state);
            engine.stepTurn();
            var magnetFactory = engine.getGameState().industrialFacilities().stream()
                    .filter(facility -> facility.applicationId().equals("ferrite_magnet_manufacturing"))
                    .findFirst().orElseThrow();
            assertTrue(engine.getGameState().industryAccounts().stream()
                    .filter(account -> account.facilityId().equals(magnetFactory.id()))
                    .anyMatch(account -> account.producedKg().getOrDefault("ferrite_magnets", 0.0) > 0),
                    "A barite-supported Contemporary opening should produce ferrite from its planned suppliers");
        }
    }

    @Test void contemporaryOpeningIncludesFuelledNaturalGasPowerAndItsLocalSupply() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var owner = state.empires().stream().filter(empire -> empire.id().equals("terran_confederation"))
                .findFirst().orElseThrow();
        var home = state.solarSystems().stream().filter(system -> owner.controlledSystemIds().contains(system.id()))
                .flatMap(system -> system.planets().stream()).filter(planet -> !planet.populations().isEmpty())
                .max(Comparator.comparingLong(planet -> planet.populations().stream()
                        .mapToLong(Population::totalCount).sum())).orElseThrow();
        var facilities = state.industrialFacilities().stream().filter(facility -> facility.planetId().equals(home.id()))
                .toList();
        var gasPlant = facilities.stream().filter(facility -> facility.applicationId().equals("natural_gas_power"))
                .findFirst().orElseThrow();
        assertTrue(facilities.stream().anyMatch(facility -> facility.applicationId().equals("natural_gas_extraction")),
                "The opening gas plant must have local extraction capacity");
        assertTrue(state.geologicalDeposits().stream().anyMatch(deposit -> deposit.planetId().equals(home.id())
                && deposit.materialId().equals("natural_gas") && deposit.remainingVolumeKg() > 0),
                "Local gas extraction must have a finite deposit");
        var hub = state.commercialHubs().stream().filter(candidate -> candidate.entityId().equals(home.id()))
                .findFirst().orElseThrow();
        var gasOrder = hub.activeOrders().get("natural_gas");
        assertNotNull(gasOrder, "The plant's fuel demand and opening reserve must be represented at the local hub");
        assertTrue(gasOrder.supplyKg() > 0);
        assertTrue(gasOrder.demandKg() > 0);
        var plant = PowerPlantCatalog.forFacility(gasPlant);
        assertNotNull(plant);
        assertTrue(plant.kwPerTier() > 0);
        assertEquals(1, plant.requiredWorkers(), "A 4.5 MW gas generation unit should use a realistic operator crew");
        assertEquals(GenerationCapacity.workers(gasPlant, plant), gasPlant.allocatedWorkers(),
                "Opening power plants should staff every installed unit from the application worker requirement");
        assertTrue(plant.requiredWorkers() / (plant.kwPerTier() / 1000.0) <= 0.25,
                "Opening gas staffing should stay near the published 0.25 jobs/MW reference");
        assertTrue(state.industryAccounts().stream().filter(account -> account.facilityId().equals(gasPlant.id()))
                .anyMatch(com.spaceconquest.engine.industry.IndustryAccount::publicSubsidyEnabled),
                "The public opening gas utility must be eligible for its declared infrastructure funding share");
        var dispatch = new PowerGenerationProcessor().process(state,
                Map.of(gasPlant.id(), gasPlant.allocatedWorkers()), Map.of(), false);
        var dispatchedGas = dispatch.accounts().stream().filter(account -> account.facilityId().equals(gasPlant.id()))
                .findFirst().orElseThrow();
        assertTrue(dispatch.accounts().stream().filter(account -> account.facilityId().equals(gasPlant.id()))
                .anyMatch(account -> account.generatedKwh() > 0),
                "The locally supplied contemporary gas plant must be able to dispatch power: "+ dispatchedGas
                        + ", researched=" + PowerGenerationProcessor.researchAllows(state, gasPlant, plant)
                        + ", workers=" + gasPlant.allocatedWorkers() + ", supply=" + gasOrder.supplyKg());
    }

    @Test void contemporaryGasPlantFuelAndExtractionRemainAvailableDuringNormalDailySimulation() throws Exception {
        var engine = new SpaceConquestEngine();
        engine.applyGameState(new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT));
        var recyclingOutputs = Map.of("aluminum_scrap_refining", "refined_aluminum",
                "copper_scrap_refining", "refined_copper", "secondary_lead_smelting", "refined_lead");
        String openingPrefix = "opening:terran_confederation:";
        var observedRecycling = new HashSet<String>();
        var routesWithDemand = new HashSet<String>();
        var recyclingDiagnostics = new HashMap<String, String>();
        for (int day = 0; day < 3; day++) {
            engine.stepTurn();
            var daily = engine.getGameState();
            for (var route : recyclingOutputs.entrySet()) {
                var facility = daily.industrialFacilities().stream()
                        .filter(item -> item.id().startsWith(openingPrefix)
                                && item.applicationId().equals(route.getKey())).findFirst().orElseThrow();
                var account = daily.industryAccounts().stream().filter(item -> item.facilityId().equals(facility.id()))
                        .findFirst().orElseThrow();
                boolean produced = account.producedKg().getOrDefault(route.getValue(), 0.0) > 0;
                var receipt = account.refineryState().latestReceipt();
                boolean refined = receipt != null && receipt.batches() > 0
                        && receipt.productsKg().getOrDefault(route.getValue(), 0.0) > 0;
                var routeHub = daily.commercialHubs().stream()
                        .filter(candidate -> candidate.entityId().equals(facility.planetId())).findFirst().orElse(null);
                var outputOrder = routeHub == null ? null : routeHub.activeOrders().get(route.getValue());
                if (outputOrder != null && outputOrder.demandKg() > 0) routesWithDemand.add(route.getKey());
                recyclingDiagnostics.put(route.getKey(), "facility=" + facility.id() + "/"
                        + facility.applicationId() + "/" + facility.ownershipType() + "/tier=" + facility.tier()
                        + ", outputOrder=" + outputOrder
                        + ", workers=" + facility.allocatedWorkers()
                        + ", paid=" + account.paidWorkers() + ", input=" + account.inputStockKg()
                        + ", produced=" + account.producedKg() + ", sold=" + account.soldKg()
                        + ", inputsCost=" + account.inputCostsCredits() + ", wages=" + account.wageCostsCredits()
                        + ", sales=" + account.salesCredits() + ", cash=" + account.operatingCashCredits());
                if (produced || refined) observedRecycling.add(route.getKey());
            }
        }
        var state = engine.getGameState();
        var gasPlant = state.industrialFacilities().stream()
                .filter(facility -> facility.id().startsWith(openingPrefix)
                        && facility.applicationId().equals("natural_gas_power")).findFirst().orElseThrow();
        var municipalRecycling = state.planetaryBalanceSheets().stream()
                .filter(sheet -> sheet.planetId().equals(gasPlant.planetId())).findFirst().orElseThrow()
                .municipalMaterials().recoveredKg();
        var gasExtractor = state.industrialFacilities().stream()
                .filter(facility -> facility.id().startsWith(openingPrefix)
                        && facility.applicationId().equals("natural_gas_extraction")).findFirst().orElseThrow();
        var gasSupply = state.industryAccounts().stream().filter(account -> account.facilityId().equals(gasExtractor.id()))
                .anyMatch(account -> account.producedKg().getOrDefault("natural_gas", 0.0) > 0
                        || account.soldKg().getOrDefault("natural_gas", 0.0) > 0);
        var homeGrid = state.powerGrids().stream().filter(grid -> grid.entityId().equals(gasPlant.planetId()))
                .findFirst().orElseThrow();
        long population = state.solarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.id().equals(gasPlant.planetId()))
                .flatMap(planet -> planet.populations().stream()).mapToLong(Population::totalCount).sum();
        double residentialDemandKw = PowerBillingProcessor.householdDemandKwh(state.empires().getFirst(), population) / 24.0;
        assertTrue(homeGrid.totalDemandKw() >= residentialDemandKw,
                "Grid demand must include the benchmarked household electricity load");
        assertTrue(homeGrid.totalGenerationKw() > 0,
                "The opening mix should generate power even if the initial grid remains undersupplied");
        assertEquals(homeGrid.netBalanceKw() < 0 && homeGrid.currentStoredKwh() <= 1e-9,
                homeGrid.isDeficitBrownoutActive(),
                "The settled startup grid's brownout flag must match its final deficit and battery state");
        var gasAccount = state.industryAccounts().stream()
                .filter(account -> account.facilityId().equals(gasExtractor.id())).findFirst().orElseThrow();
        assertTrue(gasSupply, "The opening extractor should replenish local fuel during ordinary simulation: "
                + gasAccount + ", gas order=" + state.commercialHubs().stream()
                .filter(candidate -> candidate.entityId().equals(gasPlant.planetId())).findFirst().orElseThrow()
                .activeOrders().get("natural_gas"));
        assertNotNull(PowerPlantCatalog.forFacility(gasPlant),
                "The daily dispatcher may leave gas generation idle when other local plants cover demand");
        assertTrue(observedRecycling.containsAll(routesWithDemand),
                "Every secondary metal route with funded output demand should operate from finite opening scrap; "
                        + "observed=" + observedRecycling + ", demanded=" + routesWithDemand
                        + ", diagnostics=" + recyclingDiagnostics);
        assertTrue(municipalRecycling.values().stream().allMatch(value -> Double.isFinite(value) && value >= 0),
                "Municipal maintenance recovery should remain finite and nonnegative");
        var definition = OpeningIndustryDefinition.load().getFirst();
        long residents = state.solarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.id().equals(gasPlant.planetId())).flatMap(planet -> planet.populations().stream())
                .mapToLong(Population::totalCount).sum();
        var homeHub = state.commercialHubs().stream().filter(item -> item.entityId().equals(gasPlant.planetId()))
                .findFirst().orElseThrow();
        var installedApplications = state.industrialFacilities().stream()
                .filter(facility -> facility.planetId().equals(gasPlant.planetId()))
                .map(IndustrialFacility::applicationId).collect(java.util.stream.Collectors.toSet());
        var missingOpeningRoots = new HashSet<>(definition.roots().keySet());
        missingOpeningRoots.removeAll(installedApplications);
        for (String target : List.of("refined_aluminum", "refined_copper", "refined_lead")) {
            double expected = definition.residentAnnualOutputKgPerResident().get(target) * residents / 365.0;
            double demand = homeHub.activeOrders().get(target).demandKg();
            assertTrue(Math.round(demand) >= Math.round(expected),
                    target + " opening output demand should survive normal daily market refresh: expected="
                            + expected + ", actual=" + demand + ", residents=" + residents
                            + ", missingRoots=" + missingOpeningRoots);
        }
    }

    @Test void contemporaryPanelProductionFundsLocalSolarPlantConstruction() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var factory = state.industrialFacilities().stream()
                .filter(f -> f.id().startsWith("opening:terran_confederation:")
                        && f.applicationId().equals("solar_panel_manufacturing")).findFirst().orElseThrow();
        var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(factory.planetId()))
                .findFirst().orElseThrow();
        var orders = new HashMap<>(hub.activeOrders());
        var recipe = IndustryRecipeCatalog.find(factory.applicationId());
        recipe.inputsKg().forEach((id, kg) -> {
            var input = orders.get(id);
            double supply = Math.max(input == null ? 0 : input.supplyKg(), kg * 0.7);
            double inputPrice = input == null ? com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(id)
                    : input.pricePerKg();
            orders.put(id, new MarketOrder(id, supply, input == null ? 0 : input.demandKg(), inputPrice,
                    input == null ? 0 : input.shortcomingScore()));
        });
        var existing = orders.get("photovoltaic_panel_stock");
        double price = existing == null ? com.spaceconquest.engine.market.MarketProcessor
                .basePricePerKg("photovoltaic_panel_stock")
                : existing.pricePerKg();
        orders.put("photovoltaic_panel_stock", new MarketOrder("photovoltaic_panel_stock",
                existing == null ? 0 : existing.supplyKg(), 100_000, price,
                existing == null ? 0 : existing.shortcomingScore()));
        var stockTargets = new HashMap<>(hub.stockTargets());
        stockTargets.put("photovoltaic_panel_stock",
                new com.spaceconquest.engine.market.HubStockTarget(0, 100_000, true));
        double stockedWeight = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        var stockedHub = hub.withInventory(state.turn(), stockedWeight, orders)
                .withStockTargets(stockTargets);
        state = state.withCommercialHubs(state.commercialHubs().stream()
                .map(item -> item.id().equals(hub.id()) ? stockedHub : item).toList());
        var grid = state.powerGrids().stream().filter(item -> item.entityId().equals(factory.planetId()))
                .findFirst().orElseThrow();
        double generation = Math.max(grid.totalGenerationKw(), grid.totalDemandKw() * 2 + 1_000_000);
        var poweredGrid = new com.spaceconquest.engine.industry.PowerGridState(grid.entityId(), generation,
                grid.totalDemandKw(), generation - grid.totalDemandKw(), grid.batteryCapacityKwh(),
                grid.currentStoredKwh(), false, grid.lastCombatBatteryDrawKwh(),
                grid.combatIndustrySuspended(), grid.combatPowerDispatchActive());
        state = state.toBuilder().powerGrids(state.powerGrids().stream()
                .map(item -> item.entityId().equals(factory.planetId()) ? poweredGrid : item).toList())
                .industrialFacilities(List.of(factory)).build();
        var marketInputs = MaterialGradePolicy.planMarketInputs(recipe.inputsKg(), 0.7,
                MaterialGradePolicy.marketStock(state, factory, stockedHub), DataModelLoader.loadMaterials());
        assertTrue(marketInputs.batches() > 0, marketInputs.toString());
        assertTrue(FactoryStaffing.replenishmentBatches(state, factory, recipe, stockedHub) > 0,
                stockedHub.stockTargets().get("photovoltaic_panel_stock").toString());
        assertTrue(ProductionWork.quote(state, factory, factory.allocatedWorkers()).batchesPerDay() > 0,
                ProductionWork.quote(state, factory, factory.allocatedWorkers()).toString());
        var workers = Map.of(factory.id(), factory.allocatedWorkers());
        double quotedEnergy = ProductionWork.quote(state, factory, factory.allocatedWorkers()).energyKwh();
        var energy = Map.of(factory.id(), new ProductionWork.EnergyBudget(quotedEnergy, 0));
        var production = new IndustryMarketProcessor().process(state, workers, Map.of(), workers, energy);
        var account = production.industryAccounts().stream()
                .filter(item -> item.facilityId().equals(factory.id())).findFirst().orElseThrow();
        assertTrue(account.producedKg().getOrDefault("photovoltaic_panel_stock", 0.0) > 0, account.toString());
        assertTrue(account.soldKg().getOrDefault("photovoltaic_panel_stock", 0.0) > 0);

        var settled = state.toBuilder().empires(production.empires()).corporations(production.corporations())
                .commercialHubs(production.hubs()).marketAccounts(production.marketAccounts())
                .industryAccounts(production.industryAccounts()).geologicalDeposits(production.deposits())
                .businessLedger(production.businessLedger()).build();
        var bill = PowerPlantCatalog.find("solar_power").constructionMaterialsKg();
        var construction = ConstructionProgress.advance(settled, factory.planetId(), factory.ownerEntityId(),
                bill, Map.of(), 0, 1, 1);
        assertTrue(construction.consumedKg().getOrDefault("photovoltaic_panel_stock", 0.0) > 0);
        assertTrue(construction.state().commercialHubs().stream().filter(item -> item.id().equals(hub.id()))
                .findFirst().orElseThrow().activeOrders().get("photovoltaic_panel_stock").supplyKg()
                < production.hubs().stream().filter(item -> item.id().equals(hub.id())).findFirst().orElseThrow()
                .activeOrders().get("photovoltaic_panel_stock").supplyKg());
    }

    @Test void contemporaryHomeStartsWithADataPlannedFundedSteelChainAndFiniteLocalScrap() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var definition = OpeningIndustryDefinition.load().getFirst();
        var owner = state.empires().stream().filter(e -> e.id().equals(definition.empireId())).findFirst().orElseThrow();
        String prefix = "opening:" + owner.id() + ":";
        var facilities = state.industrialFacilities().stream().filter(f -> f.id().startsWith(prefix)).toList();
        assertFalse(facilities.isEmpty());
        var body = facilities.getFirst().planetId();
        var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(body)).findFirst().orElseThrow();
        var byApp = new HashMap<String, IndustrialFacility>();
        facilities.forEach(f -> byApp.put(f.applicationId(), f));
        assertTrue(byApp.keySet().containsAll(definition.roots().keySet()));
        var panelFactory = byApp.get("solar_panel_manufacturing");
        assertNotNull(panelFactory, "The contemporary start should include a photovoltaic panel factory");
        assertEquals(body, panelFactory.planetId(), "The factory must be on the local homeworld");
        var plan = openingPlan(state, definition);
        var needs = new HashMap<String, Double>();
        var outputs = new HashMap<String, Double>();
        double industrialKw = 0;
        for (var facility : facilities) {
            assertEquals(1, DevelopedFactory.installation(facility).size());
            assertTrue(facility.allocatedWorkers() <= facility.productionEquipment().referenceCrew(),
                    facility.applicationId() + " opening staffing must not exceed installed crew capacity");
            assertTrue(DevelopedFactory.canOperate(state, facility), facility.applicationId() + " requirements="
                    + DevelopmentKnowledge.definition(facility.applicationId()).generation(1).productRequirements()
                    + " installed=" + DevelopedFactory.installation(facility).machinery());
            assertTrue(state.industryAccounts().stream().anyMatch(a -> a.facilityId().equals(facility.id())),
                    facility.applicationId() + " should have a funded operating account");
            var generation = DevelopmentKnowledge.definition(facility.applicationId()).generation(1);
            if (generation.recipe() == null) {
                if (generation.powerPlant().fuelMaterialId() != null)
                    needs.merge(generation.powerPlant().fuelMaterialId(), generation.powerPlant().fuelKgPerTierDay()
                            * facility.productionEquipment().effectiveLines(), Double::sum);
                continue;
            }
            var account = state.industryAccounts().stream()
                    .filter(value -> value.facilityId().equals(facility.id())).findFirst().orElseThrow();
            var recipe = IndustryRecipeCatalog.planForFacility(state, facility, account.inputStockKg()).recipe();
            if (recipe == null) continue;
            var work = ProductionWork.quote(state, facility, facility.allocatedWorkers());
            assertTrue(work.batchesPerDay() > 0, facility.applicationId() + ": " + work.blocker());
            double batches = facility.productionEquipment().ratedWorkPerDay() / recipe.work().workPerBatch();
            if (recipe.work().minimumProcessingDays() > 0) batches = Math.min(batches,
                    facility.productionEquipment().effectiveLines() / recipe.work().minimumProcessingDays());
            double ratedBatches = batches;
            recipe.inputsKg().forEach((id, kg) -> needs.merge(id, kg * ratedBatches, Double::sum));
            recipe.outputsKg().forEach((id, kg) -> outputs.merge(id, kg * ratedBatches, Double::sum));
            industrialKw += PowerProcessor.requestedIndustryKw(facility, facility.allocatedWorkers());
            for (var input : recipe.inputSources()) if (input.source() == ProcessInput.Source.DEPOSIT) {
                double plannedBatches = plan.baseBatches(facility.applicationId())
                        * plan.units.getOrDefault(facility.applicationId(), 0);
                double reserve = state.geologicalDeposits().stream().filter(d -> d.planetId().equals(body)
                        && d.materialId().equals(input.materialId()) && d.isDiscovered())
                        .mapToDouble(GeologicalDeposit::remainingVolumeKg).sum();
                double expectedReserve = input.kgPerBatch() * plannedBatches * definition.depositReserveDays();
                assertTrue(reserve + 1.0 >= expectedReserve,
                        facility.applicationId() + " needs a finite local reserve of " + input.materialId()
                                + ": expected=" + expectedReserve + ", actual=" + reserve + ", batches=" + plannedBatches
                                + ", units=" + plan.units.get(facility.applicationId()) + ", deposits="
                                + state.geologicalDeposits().stream().filter(d -> d.planetId().equals(body)
                                && d.materialId().equals(input.materialId())).toList());
            }
        }
        assertTrue(outputs.getOrDefault("photovoltaic_panel_stock", 0.0) > 0,
                "The opening factory should supply panel stock for local solar stations");
        assertTrue(outputs.getOrDefault("ship_battery_pack_equipment_l1", 0.0) > 0,
                "The opening industry should produce level-one lithium-ion battery packs");
        assertTrue(outputs.getOrDefault("formed_ship_structure", 0.0) > 0,
                "The contemporary opening district should produce ship structural stock");
        assertTrue(outputs.getOrDefault("civilian_sensor_equipment_l1", 0.0) > 0,
                "The contemporary opening district should produce level-one civilian sensor arrays");
        assertTrue(outputs.getOrDefault("mod_uncrewed_control_module", 0.0) > 0,
                "The contemporary opening district should produce uncrewed control modules");
        assertTrue(outputs.getOrDefault("mod_crewed_command_capsule", 0.0) > 0,
                "The contemporary opening district should produce Apollo-style crewed capsules");
        assertTrue(outputs.getOrDefault("mod_chemical_rocket", 0.0) > 0,
                "The contemporary opening district should produce level-one chemical rocket engines");
        assertTrue(outputs.getOrDefault("rp1_lox_tank_equipment_l1", 0.0) > 0,
                "The contemporary opening district should produce kerolox tank modules");
        for (var need : needs.entrySet()) {
            assertNotNull(need.getKey(), "opening demand must not contain an unspecified material");
            if (definition.residentWasteServices().containsValue(need.getKey())) {
                assertEquals(0, hub.activeOrders().get(need.getKey()).supplyKg(), 1e-9, "No fabricated opening household waste");
                continue;
            }
            var order = hub.activeOrders().get(need.getKey());
            assertTrue(order != null && order.supplyKg() > 0
                            || bufferedAtOperatingLine(state, facilities, need.getKey())
                            || hasFundedLocalSupplier(state, facilities, definition.suppliers().get(need.getKey())),
                    need.getKey() + " must have local market supply, a paid input buffer or a funded local supplier");
            if (definition.coproductMaterials().contains(need.getKey())) {
                assertTrue(plan.plannedOutputKgPerDay(need.getKey()) > 0,
                        need.getKey() + " should be seeded only from planned production of its co-product source");
                continue;
            }
            if (!definition.externalReserveDays().containsKey(need.getKey())) {
                String supplier = definition.suppliers().get(need.getKey());
                assertNotNull(supplier, "opening input must have an explicit supplier: " + need.getKey());
                assertTrue(byApp.containsKey(supplier) || order != null && order.supplyKg() > 0
                                || bufferedAtOperatingLine(state, facilities, need.getKey()),
                        need.getKey() + " needs an operating supplier or an existing local supply reserve");
            }
        }
        plan.dailyInputs.forEach((material, kg) -> {
            if (plan.residentSources.containsKey(material) || definition.externalReserveDays().containsKey(material)) return;
            double plannedOutput = plan.plannedOutputKgPerDay(material);
            assertTrue(outputs.getOrDefault(material, 0.0) + 1e-4 >= plannedOutput, material
                    + " output=" + outputs.getOrDefault(material, 0.0) + " planned output=" + plannedOutput);
        });
        plan.residentOutputDemandKgPerDay.forEach((material, benchmark) -> {
            String supplier = definition.suppliers().get(material);
            var suppliers = definition.residentAnnualOutputSupplierShares().get(material);
            boolean hasPlannedSupplier = suppliers == null
                    ? supplier != null && plan.units.getOrDefault(supplier, 0) > 0
                    : suppliers.keySet().stream().anyMatch(application -> plan.units.getOrDefault(application, 0) > 0);
            if (!hasPlannedSupplier) return;
            assertTrue(outputs.getOrDefault(material, 0.0)
                            + plan.installedOutputKgPerDay.getOrDefault(material, 0.0) + 1e-4 >= benchmark,
                    material + " installed and planned local output should cover its population-scaled benchmark");
        });
        double steelScrapReserve = hub.activeOrders().get("steel_scrap").supplyKg()
                + bufferedInputKg(state, facilities, "steel_scrap");
        assertTrue(steelScrapReserve + 1.0
                        >= plan.dailyInputs.get("steel_scrap") * definition.externalReserveDays().get("steel_scrap"),
                "The hub should retain the configured finite steel-scrap reserve: supply="
                        + hub.activeOrders().get("steel_scrap").supplyKg() + ", demand="
                        + plan.dailyInputs.get("steel_scrap") + ", buffered="
                        + bufferedInputKg(state, facilities, "steel_scrap") + ", reserveDays="
                        + definition.externalReserveDays().get("steel_scrap"));
        for (String scrap : List.of("aluminum_scrap", "copper_scrap")) {
            assertTrue(plan.dailyInputs.getOrDefault(scrap, 0.0) > 0, scrap + " must feed its secondary metal route");
            assertTrue(byApp.containsKey(scrap.equals("aluminum_scrap")
                    ? "aluminum_scrap_refining" : "copper_scrap_refining"));
            assertTrue(hub.activeOrders().get(scrap).supplyKg() + bufferedInputKg(state, facilities, scrap) + 1.0
                            >= plan.dailyInputs.get(scrap) * definition.externalReserveDays().get(scrap),
                    "Opening recycled-metal feed must be a finite physical reserve across market and paid buffers");
            assertFalse(state.geologicalDeposits().stream().anyMatch(d -> d.materialId().equals(scrap)));
        }
        assertEquals(0.35, definition.residentAnnualOutputSupplierShares().get("refined_aluminum")
                .get("aluminum_scrap_refining"), 1e-9);
        for (String target : List.of("refined_aluminum", "refined_copper", "refined_lead")) {
            assertTrue(hub.activeOrders().get(target).demandKg() + 1.0 >= plan.residentOutputDemandKgPerDay.get(target),
                    target + " benchmark output must be represented as a local market sink: demand="
                            + hub.activeOrders().get(target).demandKg() + ", benchmark="
                            + plan.residentOutputDemandKgPerDay.get(target));
        }
        assertEquals(0.166, definition.residentAnnualOutputSupplierShares().get("refined_copper")
                .get("copper_scrap_refining"), 1e-9);
        assertTrue(byApp.containsKey("lead_battery_dismantling"));
        assertTrue(byApp.containsKey("secondary_lead_smelting"));
        assertEquals(0.675, definition.residentAnnualOutputSupplierShares().get("refined_lead")
                .get("secondary_lead_smelting"), 1e-9);
        assertTrue(hub.activeOrders().get("spent_lead_acid_batteries").supplyKg()
                        + bufferedInputKg(state, facilities, "spent_lead_acid_batteries") + 1.0
                        >= plan.dailyInputs.get("spent_lead_acid_batteries")
                        * definition.externalReserveDays().get("spent_lead_acid_batteries"),
                "Spent batteries must have a finite reserve across market stock and paid line buffers");
        assertFalse(state.geologicalDeposits().stream().anyMatch(d -> d.materialId().equals("spent_lead_acid_batteries")));
        assertFalse(state.geologicalDeposits().stream().anyMatch(d -> d.materialId().equals("steel_scrap")));
        double generationCapacityKw = facilities.stream().filter(f -> PowerPlantCatalog.forFacility(f) != null)
                .mapToDouble(f -> PowerPlantCatalog.forFacility(f).kwPerTier()
                        * f.productionEquipment().effectiveLines()
                        * PowerGenerationProcessor.environmentFactor(state.solarSystems(), f)).sum();
        long population = state.solarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.id().equals(body)).flatMap(planet -> planet.populations().stream())
                .mapToLong(Population::totalCount).sum();
        double referenceGenerationKw = ElectricityDemandReference.load().grossAverageKwPerPerson() * population;
        double requiredGenerationKw = Math.max(industrialKw, referenceGenerationKw) * definition.powerReserveFactor();
        var powerBreakdown = facilities.stream().filter(f -> PowerPlantCatalog.forFacility(f) != null)
                .map(f -> f.applicationId() + "=" + PowerPlantCatalog.forFacility(f).kwPerTier()
                        * f.productionEquipment().effectiveLines()
                        * PowerGenerationProcessor.environmentFactor(state.solarSystems(), f))
                .toList();
        assertTrue(generationCapacityKw >= requiredGenerationKw,
                "Opening generation capacity " + generationCapacityKw + " kW is below " + requiredGenerationKw
                        + " kW; industrial=" + industrialKw + ", population=" + referenceGenerationKw
                        + ", plants=" + powerBreakdown);
        assertTrue(owner.treasuryCredits() > 0);
        assertFalse(owner.unlockedTechIds().contains("thorium_fuel_preparation"));
        assertFalse(owner.unlockedTechIds().contains("thorium_power_app"));
        assertFalse(owner.unlockedTechIds().contains("ship_thorium_fuel_systems"));
        assertTrue(owner.unlockedTechIds().contains("household_wastewater_treatment"));
        assertTrue(owner.unlockedTechIds().contains("household_water_polishing"));
        assertTrue(owner.unlockedTechIds().contains("household_sewage_containment"));
        var waterPolicy = com.spaceconquest.engine.economy.HouseholdWaterPolicy.load();
        var races = DataModelLoader.loadRaces().stream().collect(java.util.stream.Collectors.toMap(Race::id, r -> r));
        var home = state.solarSystems().stream().flatMap(s -> s.planets().stream()).filter(p -> p.id().equals(body)).findFirst().orElseThrow();
        double domesticWater = home.populations().stream().mapToDouble(p -> waterPolicy.requiredKg(p.totalCount(), races.get(p.raceId()))).sum();
        assertTrue(outputs.getOrDefault("purified_water", 0.0) >= plan.dailyInputs.getOrDefault("purified_water", 0.0) + domesticWater);
        var sanitation = byApp.get("household_sewage_containment");
        assertNotNull(sanitation);
        assertTrue(IndustryRecipeCatalog.find(sanitation.applicationId()).inputsKg().get("household_wastewater")
                * sanitation.productionEquipment().effectiveLines() >= domesticWater * waterPolicy.wastewaterFraction());
        assertFalse(state.industrialFacilities().stream().anyMatch(f -> f.applicationId().equals("household_wastewater_treatment")
                || f.applicationId().equals("household_water_polishing")));
        assertFalse(byApp.containsKey("thorium_refining"), "A market listing is not a thorium production capability");
        assertTrue(state.marketAccounts().stream().anyMatch(a -> a.hubId().equals(hub.id()) && a.unsettledSalesCredits() > 0));
        assertSame(state, OpeningIndustrySeeder.apply(state, GameStartScenario.PRE_SPACE_FLIGHT), "Opening assets must not replay");
        assertSame(state, OpeningIndustrySeeder.apply(state, GameStartScenario.ADVANCED_ROCKETRY));
    }


    @Test void openingReservesTransferExistingCapitalAndRejectAnUnaffordableDistrict() throws Exception {
        var generated = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var definition = OpeningIndustryDefinition.load().getFirst();
        String prefix = "opening:" + definition.empireId() + ":";
        var base = generated.toBuilder()
                .industrialFacilities(generated.industrialFacilities().stream().filter(f -> !f.id().startsWith(prefix)).toList())
                .industryAccounts(generated.industryAccounts().stream().filter(a -> !a.facilityId().startsWith(prefix)).toList())
                .geologicalDeposits(generated.geologicalDeposits().stream().filter(d -> !d.id().startsWith(prefix)).toList()).build();
        double budget = 5_100_000_000_000.0;
        base = withTreasury(base, definition.empireId(), budget);
        var plan = openingPlan(base, definition);
        assertTrue(plan.plannedBatchesPerDay.get("silver_refining") < plan.baseBatches("silver_refining"),
                "The silver supplier chain should operate at its planned flow, below its installed nameplate capacity");
        double before = cash(base);
        var funded = OpeningIndustrySeeder.apply(base, GameStartScenario.PRE_SPACE_FLIGHT);
        assertEquals(before, cash(funded), 0.01, "Facility and buyer reserves must debit the treasury");
        var owner = funded.empires().stream().filter(e -> e.id().equals(definition.empireId())).findFirst().orElseThrow();
        assertTrue(owner.treasuryCredits() >= budget * definition.treasuryReserveFraction());
        assertTrue(owner.treasuryCredits() < budget);
        var unaffordable = withTreasury(base, definition.empireId(), 1);
        var failure = assertThrows(IllegalArgumentException.class,
                () -> OpeningIndustrySeeder.apply(unaffordable, GameStartScenario.PRE_SPACE_FLIGHT));
        assertTrue(failure.getMessage().contains("available 0.75"));
        assertTrue(failure.getMessage().contains("Opening industry exceeds available scenario working capital"));
        assertEquals(1, unaffordable.empires().stream().filter(e -> e.id().equals(definition.empireId()))
                .findFirst().orElseThrow().treasuryCredits(), "Rejected setup must leave its input unchanged");
    }

    private OpeningIndustryPlan openingPlan(GameState state, OpeningIndustryDefinition definition) {
        String prefix = "opening:" + definition.empireId() + ":";
        var base = state.toBuilder()
                .industrialFacilities(state.industrialFacilities().stream().filter(f -> !f.id().startsWith(prefix)).toList())
                .industryAccounts(state.industryAccounts().stream().filter(a -> !a.facilityId().startsWith(prefix)).toList())
                .geologicalDeposits(state.geologicalDeposits().stream().filter(d -> !d.id().startsWith(prefix)).toList()).build();
        var owner = base.empires().stream().filter(e -> e.id().equals(definition.empireId())).findFirst().orElseThrow();
        var body = base.solarSystems().stream().filter(system -> owner.controlledSystemIds().contains(system.id()))
                .flatMap(system -> system.planets().stream()).filter(planet -> !planet.populations().isEmpty())
                .max(Comparator.comparingLong(planet -> planet.populations().stream()
                        .mapToLong(Population::totalCount).sum())).orElseThrow();
        return new OpeningIndustryPlan(definition, base, owner, body);
    }

    private boolean bufferedAtOperatingLine(GameState state, List<IndustrialFacility> facilities, String material) {
        var facilityIds = facilities.stream().filter(facility -> {
            var recipe = IndustryRecipeCatalog.forFacility(state, facility);
            return recipe != null && (recipe.inputsKg().containsKey(material)
                    || recipe.inputOptions().stream().anyMatch(option -> option.materialsKg().containsKey(material)));
        }).map(IndustrialFacility::id).collect(java.util.stream.Collectors.toSet());
        return state.industryAccounts().stream().filter(account -> facilityIds.contains(account.facilityId()))
                .anyMatch(account -> account.inputStockKg().getOrDefault(material, 0.0) > 0);
    }

    private double bufferedInputKg(GameState state, List<IndustrialFacility> facilities, String material) {
        var facilityIds = facilities.stream().filter(facility -> {
            var recipe = IndustryRecipeCatalog.forFacility(state, facility);
            return recipe != null && (recipe.inputsKg().containsKey(material)
                    || recipe.inputOptions().stream().anyMatch(option -> option.materialsKg().containsKey(material)));
        }).map(IndustrialFacility::id).collect(java.util.stream.Collectors.toSet());
        return state.industryAccounts().stream().filter(account -> facilityIds.contains(account.facilityId()))
                .mapToDouble(account -> account.inputStockKg().getOrDefault(material, 0.0)).sum();
    }

    private boolean hasFundedLocalSupplier(GameState state, List<IndustrialFacility> facilities, String supplier) {
        if (supplier == null) return false;
        return facilities.stream().filter(facility -> facility.applicationId().equals(supplier))
                .anyMatch(facility -> state.industryAccounts().stream()
                        .anyMatch(account -> account.facilityId().equals(facility.id())));
    }

    private GameState withTreasury(GameState state, String ownerId, double credits) {
        return state.withEmpires(state.empires().stream().map(e -> !e.id().equals(ownerId) ? e
                : new Empire(e.id(), e.name(), e.raceId(), e.societyStructure(), credits, e.corporateTaxRate(),
                e.controlledSystemIds(), e.ministries(), e.systemGovernorAssignments(), e.unlockedTechIds(), e.activeShipDesignIds())).toList());
    }

    private double cash(GameState state) {
        return state.empires().stream().mapToDouble(Empire::treasuryCredits).sum()
                + state.industryAccounts().stream().mapToDouble(IndustryAccount::operatingCashCredits).sum()
                + state.marketAccounts().stream().mapToDouble(com.spaceconquest.engine.economy.MarketAccount::unsettledSalesCredits).sum();
    }
}

