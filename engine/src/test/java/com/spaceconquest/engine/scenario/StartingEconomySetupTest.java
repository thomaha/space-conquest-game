package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StartingEconomySetupTest {
    @Test void maintenanceUsesSeparateStructuralAndEquipmentRates() {
        assertEquals(0.05, com.spaceconquest.engine.industry.ConstructionMaterialMaintenance
                .annualReplacementFraction(), 1e-12);
        assertEquals(0.005, com.spaceconquest.engine.industry.ConstructionMaterialMaintenance
                .structuralAnnualReplacementFraction(), 1e-12);
        assertEquals(0.05, com.spaceconquest.engine.industry.ConstructionMaterialMaintenance
                .equipmentAnnualReplacementFraction(), 1e-12);
    }

    @Test void openingHouseholdsReceiveAReserveBasedOnTheirFullLocalBasket() throws Exception {
        var state = new com.spaceconquest.engine.GalaxyGenerator().generateGameState(
                1, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var setup = StartingEconomySetup.load();
        var races = DataModelLoader.loadRaces().stream()
                .collect(java.util.stream.Collectors.toMap(com.spaceconquest.engine.Race::id, race -> race));
        var atmospheres = new java.util.HashMap<String, String>();
        state.solarSystems().forEach(system -> system.planets().forEach(planet -> {
            atmospheres.put(planet.id(), planet.atmosphere());
            planet.moons().forEach(moon -> atmospheres.put(moon.id(), moon.atmosphere()));
        }));
        var processor = new com.spaceconquest.engine.PopulationProcessor();
        var foodPolicy = com.spaceconquest.engine.economy.HouseholdNeedsPolicy.load();
        for (var account : state.householdAccounts()) {
            var race = races.get(account.raceId());
            double dailyCost = processor.calculateDailyMarketRequirements(account.headcount(), race,
                            atmospheres.get(account.bodyId())).entrySet().stream()
                    .mapToDouble(need -> need.getValue()
                            * com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(need.getKey())).sum();
            var nutrients = processor.calculateDailyNutrientRequirements(account.headcount(), race);
            for (boolean luxury : java.util.List.of(false, true)) {
                var food = luxury ? foodPolicy.luxuryFood() : foodPolicy.basicFood();
                dailyCost += foodPolicy.foodKg(luxury, account.professionId(), account.headcount(), nutrients)
                        * com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(food.materialId());
            }
            var demandPolicy = com.spaceconquest.engine.economy.HouseholdDemandPolicy.load();
            var openingGoods = StartingHouseholdEndowment.load().possessions(account.professionId(), account.headcount())
                    .retire(1, account.professionId());
            var durablePurchases = demandPolicy.purchases(account.professionId(), account.headcount(), openingGoods);
            dailyCost += durablePurchases.consumerKg()
                    * com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("consumer_goods")
                    + durablePurchases.luxuryKg()
                    * com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("luxury_goods");
            var serviceCategories = com.spaceconquest.engine.economy.ServiceCategoryPolicy.load();
            var servicePolicy = com.spaceconquest.engine.economy.ServiceSectorPolicy.load();
            dailyCost += serviceCategories.residentRequirementCredits(account.headcount(),
                    demandPolicy.stratum(account.professionId()))
                    * servicePolicy.householdServiceRequirementShare();
            var owner = state.empires().stream().filter(empire -> empire.id().equals(account.empireId())).findFirst().orElseThrow();
            dailyCost += com.spaceconquest.engine.industry.PowerBillingProcessor.householdDemandKwh(owner, account.headcount())
                    * com.spaceconquest.engine.industry.ElectricityPricingPolicy.current().openingReserveEstimateCreditsPerKwh();
            double required = Math.max(account.headcount() * setup.householdCreditsPerPerson(),
                    dailyCost * setup.householdLiquidityReserveDays());
            assertTrue(account.savingsCredits() + 1e-6 >= required,
                    account.professionId() + " must start with " + setup.householdLiquidityReserveDays()
                            + " days of full local-basket purchasing power");
        }
    }

    @Test void facilitiesWithUnavailableLocalProcessInputsAreNotSeeded() throws Exception {
        var earth = DataModelLoader.loadSolarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.id().equals("earth")).findFirst().orElseThrow();
        var dryHome = new Planet(earth.id(), earth.name(), earth.description(), earth.mass(), earth.gravity(),
                earth.distance(), earth.inclination(), earth.diameter(), earth.type(), earth.atmosphere(), false, 0,
                earth.resources().stream().filter(resource -> !resource.equals("water_ice")).toList(),
                earth.moons(), smallColonyPopulation(earth));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 100_000, 0,
                java.util.List.of("sol"), java.util.List.of(), java.util.Map.of(),
                GameStartScenario.PRE_SPACE_FLIGHT.startingTechnologies(), java.util.List.of());

        var assets = new StartingEconomySeeder(DataModelLoader.loadRaces()).createHomeAssets(
                owner, dryHome, GameStartScenario.PRE_SPACE_FLIGHT);

        assertTrue(assets.facilities().stream().noneMatch(f -> f.applicationId().equals("surface_water_treatment")));
        assertTrue(assets.facilities().stream().anyMatch(f -> f.applicationId().equals("ice_water_treatment")));
        assertTrue(assets.facilities().stream().noneMatch(f -> f.applicationId().equals("water_ice_mining")));
    }

    @Test void localIceEnablesTheConfiguredWaterSupplierFallback() throws Exception {
        var earth = DataModelLoader.loadSolarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.id().equals("earth")).findFirst().orElseThrow();
        var dryIceHome = new Planet(earth.id(), earth.name(), earth.description(), earth.mass(), earth.gravity(),
                earth.distance(), earth.inclination(), earth.diameter(), earth.type(), earth.atmosphere(), false, 0,
                java.util.stream.Stream.concat(earth.resources().stream(), java.util.stream.Stream.of("water_ice")).distinct().toList(),
                earth.moons(), smallColonyPopulation(earth));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 100_000, 0,
                java.util.List.of("sol"), java.util.List.of(), java.util.Map.of(),
                GameStartScenario.PRE_SPACE_FLIGHT.startingTechnologies(), java.util.List.of());

        var assets = new StartingEconomySeeder(DataModelLoader.loadRaces()).createHomeAssets(
                owner, dryIceHome, GameStartScenario.PRE_SPACE_FLIGHT);

        assertTrue(assets.facilities().stream().anyMatch(f -> f.applicationId().equals("water_ice_mining")));
        assertTrue(assets.facilities().stream().anyMatch(f -> f.applicationId().equals("ice_water_treatment")));
        assertTrue(assets.facilities().stream().noneMatch(f -> f.applicationId().equals("surface_water_treatment")));
    }

    @Test void configuredSupplierPriorityPrefersSurfaceWaterWhenBothSourcesAreAvailable() throws Exception {
        var earth = DataModelLoader.loadSolarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.id().equals("earth")).findFirst().orElseThrow();
        var owner = new Empire("owner", "Owner", "human", "Individualist", 100_000, 0,
                java.util.List.of("sol"), java.util.List.of(), java.util.Map.of(),
                GameStartScenario.PRE_SPACE_FLIGHT.startingTechnologies(), java.util.List.of());

        var assets = new StartingEconomySeeder(DataModelLoader.loadRaces()).createHomeAssets(
                owner, earth, GameStartScenario.PRE_SPACE_FLIGHT);

        assertTrue(assets.facilities().stream().anyMatch(f -> f.applicationId().equals("industrial_surface_water_treatment")));
        assertTrue(assets.facilities().stream().noneMatch(f -> f.applicationId().equals("ice_water_treatment")));
    }

    private java.util.List<com.spaceconquest.engine.Population> smallColonyPopulation(Planet referencePlanet) {
        String raceId = referencePlanet.populations().getFirst().raceId();
        return java.util.List.of(new com.spaceconquest.engine.Population(raceId, java.util.Map.of(30, 10_000L)));
    }

    @Test void everyStartingEraHasAUniqueConfiguredLineupAndCorporateOwners() {
        var setup = StartingEconomySetup.load();
        assertEquals(1, setup.materialReserveDays().get("purified_water"));
        assertEquals(60, setup.householdLiquidityReserveDays());
        for (var scenario : GameStartScenario.values()) assertFalse(setup.startingTechnologies(scenario).isEmpty(), scenario.toString());
        assertTrue(setup.startingTechnologies(GameStartScenario.PRE_SPACE_FLIGHT)
                .containsAll(Set.of("computers", "electronics", "machinery_manufacturing",
                        "machine_tool_manufacturing", "electronic_computers",
                        "precious_metal_production", "rare_earth_and_permanent_magnet_production")));
        var groups = setup.corporationGroups().stream().map(StartingEconomySetup.CorporationGroup::role)
                .collect(Collectors.toSet());
        assertEquals(Set.of("transport", "extraction", "agriculture", "manufacturing"), groups);
        for (var scenario : GameStartScenario.values()) {
            var facilities = setup.facilitiesFor(scenario);
            var ids = facilities.stream().map(StartingEconomySetup.Facility::id).toList();
            assertEquals(ids.size(), Set.copyOf(ids).size(), scenario + " has duplicate facility identifiers");
            assertTrue(facilities.stream().allMatch(f -> f.ownerRole().equals("public") || groups.contains(f.ownerRole())),
                    scenario + " has a facility without a configured owner");
            assertTrue(facilities.stream().anyMatch(f -> f.id().equals("methalox"))
                    == (scenario != GameStartScenario.PRE_SPACE_FLIGHT));
            assertTrue(facilities.stream().anyMatch(f -> f.id().equals("hydrolox"))
                    == (scenario == GameStartScenario.BASIC_WARP));
            assertTrue(facilities.stream().anyMatch(f -> f.application().equals("consumer_goods_mfg"))
                    == (scenario != GameStartScenario.ADVANCED_ROCKETRY),
                    scenario + " has an unexpected opening consumer-goods factory");
        }
    }

    @Test void contemporaryAssetsDoNotAssumeAnUncommissionedMagnetSupplyChain() throws Exception {
        var setup = StartingEconomySetup.load();
        var earth = DataModelLoader.loadSolarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.id().equals("earth")).findFirst().orElseThrow();
        var owner = new Empire("owner", "Owner", "human", "Individualist", 100_000, 0,
                java.util.List.of("sol"), java.util.List.of(), java.util.Map.of(),
                setup.startingTechnologies(GameStartScenario.PRE_SPACE_FLIGHT), java.util.List.of());
        var assets = new StartingEconomySeeder(DataModelLoader.loadRaces()).createHomeAssets(
                owner, earth, GameStartScenario.PRE_SPACE_FLIGHT);
        var activeApplications = assets.facilities().stream().map(IndustrialFacility::applicationId)
                .collect(Collectors.toSet());
        assertTrue(activeApplications.contains("luxury_goods_mfg"));
        var separatedMagnetProducts = Set.of("refined_lanthanum", "refined_cerium", "refined_neodymium",
                "refined_praseodymium", "refined_dysprosium", "magnet_grade_boron", "ndfeb_magnets");
        assertTrue(assets.facilities().stream().map(IndustrialFacility::applicationId)
                .map(DevelopmentKnowledge::definition).filter(java.util.Objects::nonNull)
                .map(definition -> definition.generation(1)).filter(java.util.Objects::nonNull)
                .map(generation -> generation.recipe()).filter(java.util.Objects::nonNull).noneMatch(recipe ->
                        recipe.outputsKg().keySet().stream().anyMatch(separatedMagnetProducts::contains)));
        var luxuryRecipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("luxury_goods_mfg");
        assertEquals("mixed_rare_earth_components", luxuryRecipe.defaultInputOptionId());
        assertTrue(luxuryRecipe.inputsKg().containsKey("refined_rare_earths"));
    }

    @Test void configuredWorkforceSuppliersProduceTheirDeclaredMaterials() {
        var setup = StartingEconomySetup.load();
        for (var scenario : GameStartScenario.values()) for (var facility : setup.facilitiesFor(scenario)) {
            if (facility.job() == null) continue;
            var output = setup.workforceOutputMaterials().get(facility.job());
            assertNotNull(output, facility.job());
            var recipe = DevelopmentKnowledge.definition(facility.application()).generation(1).recipe();
            assertNotNull(recipe, facility.application());
            assertTrue(recipe.outputsKg().containsKey(output), facility.application() + " must produce " + output);
        }
        setup.workforceSupplierPriority().forEach((material, jobs) -> jobs.forEach(job ->
                assertEquals(material, setup.workforceOutputMaterials().get(job), job + " supplier priority output")));
        for (var scenario : GameStartScenario.values())
            assertEquals(java.util.List.of("water", "ice_water"), setup.supplierPriority(scenario, "purified_water"));
    }
}
