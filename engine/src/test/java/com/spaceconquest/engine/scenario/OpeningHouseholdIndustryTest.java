package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.HouseholdDemandPolicy;
import com.spaceconquest.engine.industry.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OpeningHouseholdIndustryTest {
    @Test void openingPublicPowerPlantsUseOnlyTheirDeclaredInfrastructureFundingShare() throws Exception {
        var state = new GalaxyGenerator(2).generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var powerPlant = state.industrialFacilities().stream()
                .filter(f -> f.applicationId().equals("nuclear_power_app")
                        && IndustrialFacility.PUBLIC_STATE.equals(f.ownershipType()))
                .findFirst().orElseThrow();
        var account = state.industryAccounts().stream()
                .filter(a -> a.facilityId().equals(powerPlant.id())).findFirst().orElseThrow();
        assertTrue(account.publicSubsidyEnabled());
        assertEquals(0.25, OperatingReservePolicy.forApplication("nuclear_power_app").infrastructureFundingShare());
    }

    @Test void householdTargetHasACompleteLocalFundedChainIncludingLuxurySuppliers() throws Exception {
        var state = new GalaxyGenerator(2).generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var definition = OpeningIndustryDefinition.load().getFirst();
        var owner = state.empires().stream().filter(e -> e.id().equals(definition.empireId())).findFirst().orElseThrow();
        var assembly = state.industrialFacilities().stream().filter(f -> f.applicationId().equals("consumer_goods_mfg")
                && f.id().startsWith("opening:" + owner.id() + ":")).findFirst().orElseThrow();
        var body = state.solarSystems().stream().flatMap(s -> s.planets().stream())
                .filter(p -> p.id().equals(assembly.planetId())).findFirst().orElseThrow();
        var replacement = HouseholdDemandPolicy.load().replacementResidents(body.id(), body.populations());
        double target = definition.householdTarget(replacement).consumerKg();
        var recipe = IndustryRecipeCatalog.forFacility(state, assembly);
        double batches = ProductionWork.quote(state, assembly, assembly.allocatedWorkers()).batchesPerDay();
        double capacity = batches * recipe.outputsKg().get("consumer_goods");
        assertTrue(capacity >= target);
        var luxuryGoods = state.industrialFacilities().stream().filter(f -> f.planetId().equals(body.id())
                && f.applicationId().equals("luxury_goods_mfg")).findFirst().orElseThrow();
        assertTrue(state.industryAccounts().stream().anyMatch(account -> account.facilityId().equals(luxuryGoods.id())
                && account.operatingCashCredits() > 0));
        var local = state.industrialFacilities().stream().filter(f -> f.planetId().equals(body.id())).toList();
        assertTrue(local.stream().filter(f -> f.productionEquipment() != null)
                .allMatch(f -> f.productionEquipment().parallelLines() <= ProductionEquipment.MAX_PRODUCTION_LINES));
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        for (var facility : local) {
            if (!facility.id().startsWith("opening:")) continue;
            var r = IndustryRecipeCatalog.forFacility(state, facility); if (r == null) continue;
            double n = ProductionWork.quote(state, facility, facility.allocatedWorkers()).batchesPerDay();
            r.inputsKg().forEach((id, kg) -> inputs.merge(id, kg * n, Double::sum));
            r.outputsKg().forEach((id, kg) -> outputs.merge(id, kg * n, Double::sum));
        }
        for (String id : recipe.inputsKg().keySet())
            assertTrue(outputs.getOrDefault(id, 0.0) + Math.max(1e-6, inputs.get(id) * 1e-4) >= inputs.get(id),
                    id + " local capacity=" + outputs.getOrDefault(id, 0.0) + " required=" + inputs.get(id));
        var adults = new TreeMap<String, Long>(); var jobs = new TreeMap<String, Long>();
        body.populations().forEach(p -> p.toDemographics(body.id(), "", com.spaceconquest.engine.demographics.ColonyFocus.BALANCED)
                .cohorts().stream().filter(c -> c.ageBracket() >= 18 && c.ageBracket() < 65)
                .forEach(c -> adults.merge(c.professionId(), c.headcount(), Long::sum)));
        local.forEach(f -> jobs.merge(f.workerProfessionId(), (long) f.allocatedWorkers(), Long::sum));
        long minerJobs = jobs.getOrDefault("miner", 0L);
        assertTrue(minerJobs >= 15_000_000 && minerJobs <= 23_000_000,
                "contemporary opening industrial mining should be in a plausible range near 20M jobs, with artisanal miners counted separately: " + minerJobs
                        + " by facility=" + local.stream().filter(f -> f.workerProfessionId().equals("miner"))
                        .collect(java.util.stream.Collectors.groupingBy(IndustrialFacility::applicationId,
                                java.util.stream.Collectors.summingLong(f -> f.allocatedWorkers())))
                        + " daily output kg=" + local.stream().filter(f -> f.workerProfessionId().equals("miner"))
                        .collect(java.util.stream.Collectors.groupingBy(IndustrialFacility::applicationId,
                                java.util.stream.Collectors.summingDouble(f -> {
                                    var minerRecipe = IndustryRecipeCatalog.forFacility(state, f);
                                    return ProductionWork.quote(state, f, f.allocatedWorkers()).batchesPerDay()
                                            * minerRecipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
                                }))));
        jobs.forEach((profession, count) -> assertTrue(count <= adults.getOrDefault(profession, 0L),
                profession + " jobs=" + count + " adults=" + adults.getOrDefault(profession, 0L)));
        assertTrue(state.industryAccounts().stream().filter(a -> a.facilityId().equals(assembly.id()))
                .allMatch(a -> a.operatingCashCredits() > 0));
        var waterFacilities = local.stream().filter(f -> f.applicationId().equals("industrial_surface_water_treatment"))
                .toList();
        var races = DataModelLoader.loadRaces().stream().collect(java.util.stream.Collectors.toMap(Race::id, r -> r));
        var populationProcessor = new PopulationProcessor();
        double dailyWaterDemand = body.populations().stream().mapToDouble(population ->
                populationProcessor.calculateDailyMarketRequirements(population.totalCount(), races.get(population.raceId()),
                        body.atmosphere()).getOrDefault("purified_water", 0.0)).sum();
        double waterCapacity = waterFacilities.stream().mapToDouble(water ->
                ProductionWork.quote(state, water, water.allocatedWorkers()).batchesPerDay()
                        * IndustryRecipeCatalog.forFacility(state, water).outputsKg().get("purified_water")).sum();
        assertTrue(dailyWaterDemand > 0);
        assertTrue(waterCapacity >= dailyWaterDemand * definition.residentServiceCapacityFactor(),
                "opening water capacity=" + waterCapacity + " resident demand=" + dailyWaterDemand
                        + " workers=" + waterFacilities.stream().mapToInt(IndustrialFacility::allocatedWorkers).sum()
                        + " lines=" + waterFacilities.stream().mapToInt(f -> f.productionEquipment().parallelLines()).sum());
        int waterWorkers = waterFacilities.stream().mapToInt(IndustrialFacility::allocatedWorkers).sum();
        assertTrue(waterWorkers <= waterWorkerCeiling(body),
                "opening water staffing must remain below one worker per ten thousand residents: " + waterWorkers);
        assertTrue(owner.unlockedTechIds().contains("precious_contact_manufacturing"));
        assertFalse(owner.unlockedTechIds().contains("thorium_power_app"));
    }

    @Test void openingWaterCapacityIncludesResidentAndIndustrialDemand() throws Exception {
        var state = new GalaxyGenerator(2).generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var definition = OpeningIndustryDefinition.load().getFirst();
        var body = state.solarSystems().stream().flatMap(s -> s.planets().stream())
                .filter(p -> p.id().equals(state.industrialFacilities().stream()
                        .filter(f -> f.applicationId().equals("industrial_surface_water_treatment"))
                        .map(IndustrialFacility::planetId).findFirst().orElseThrow())).findFirst().orElseThrow();
        var waterFacilities = state.industrialFacilities().stream().filter(f -> f.planetId().equals(body.id())
                && f.applicationId().equals("industrial_surface_water_treatment")).toList();
        var races = DataModelLoader.loadRaces().stream().collect(java.util.stream.Collectors.toMap(Race::id, r -> r));
        var populationProcessor = new PopulationProcessor();
        double householdWater = body.populations().stream().mapToDouble(population ->
                populationProcessor.calculateDailyMarketRequirements(population.totalCount(), races.get(population.raceId()),
                        body.atmosphere()).getOrDefault("purified_water", 0.0)).sum();
        double industrialWater = state.industrialFacilities().stream()
                .filter(facility -> facility.planetId().equals(body.id())
                        && !definition.replaceApplications().contains(facility.applicationId()))
                .mapToDouble(facility -> {
                    var recipe = IndustryRecipeCatalog.forFacility(state, facility);
                    return recipe == null ? 0 : recipe.inputsKg().getOrDefault("purified_water", 0.0)
                            * ProductionWork.quote(state, facility, facility.allocatedWorkers()).batchesPerDay();
                }).sum();
        double capacity = waterFacilities.stream().mapToDouble(facility ->
                ProductionWork.quote(state, facility, facility.allocatedWorkers()).batchesPerDay()
                        * IndustryRecipeCatalog.forFacility(state, facility).outputsKg().get("purified_water")).sum();
        assertTrue(capacity >= householdWater * definition.residentServiceCapacityFactor() + industrialWater,
                "opening water capacity=" + capacity + " household demand=" + householdWater
                        + " industrial input demand=" + industrialWater + " water lines="
                        + waterFacilities.stream().mapToInt(f -> f.productionEquipment().parallelLines()).sum());
        int waterWorkers = waterFacilities.stream().mapToInt(IndustrialFacility::allocatedWorkers).sum();
        assertTrue(waterWorkers <= waterWorkerCeiling(body),
                "opening water staffing must remain below one worker per ten thousand residents: " + waterWorkers);
    }

    @Test void eligibleFoodTargetsIncludeTheirSharedSuppliersAndFiniteCropBridge() throws Exception {
        var state = new GalaxyGenerator(2).generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var definition = OpeningIndustryDefinition.load().getFirst();
        String prefix = "opening:" + definition.empireId() + ":";
        var district = state.industrialFacilities().stream().filter(f -> f.id().startsWith(prefix)).toList();
        var body = state.solarSystems().stream().flatMap(s -> s.planets().stream())
                .filter(p -> p.id().equals(district.getFirst().planetId())).findFirst().orElseThrow();
        var races = DataModelLoader.loadRaces().stream().collect(java.util.stream.Collectors.toMap(Race::id, r -> r));
        var desired = com.spaceconquest.engine.economy.HouseholdNeedsPolicy.load()
                .residentFood(body.id(), body.populations(), state.householdAccounts(), races);
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        for (var facility : district) {
            var recipe = IndustryRecipeCatalog.forFacility(state, facility); if (recipe == null) continue;
            double n = ProductionWork.quote(state, facility, facility.allocatedWorkers()).batchesPerDay();
            recipe.inputsKg().forEach((id, kg) -> inputs.merge(id, kg * n, Double::sum));
            recipe.outputsKg().forEach((id, kg) -> outputs.merge(id, kg * n, Double::sum));
        }
        desired.forEach((id, kg) -> {
            double required = kg * definition.householdProductionFractions().get(id) + inputs.getOrDefault(id, 0.0);
            double produced = outputs.getOrDefault(id, 0.0);
            assertTrue(produced + Math.max(1.0, required * 1e-6) >= required,
                    id + " produced=" + produced + " required=" + required);
        });
        assertTrue(outputs.get("food_matrix") >= inputs.get("food_matrix"));
        var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(body.id())).findFirst().orElseThrow();
        var cropOrder = hub.activeOrders().get("harvested_crops");
        assertTrue(cropOrder.demandKg() > 0);
        assertOpeningMarketBuffer(hub.activeOrders().get("pasture_forage"));
        double cropReserve = inputs.get("harvested_crops") * definition.inputReserveDays();
        assertTrue(cropOrder.supplyKg() + localInputStockKg(state, body.id(), "harvested_crops")
                + Math.max(1e-6, cropReserve * 1e-5) >= cropReserve,
                "opening crop supply should cover at least the configured input reserve");
        assertFalse(state.geologicalDeposits().stream().anyMatch(d -> d.materialId().equals("harvested_crops")));
        for (String app : List.of("food_processing", "fine_food_preparation", "exclusive_food_preparation")) {
            var facility = district.stream().filter(f -> f.applicationId().equals(app)).findFirst().orElseThrow();
            assertTrue(DevelopedFactory.canOperate(state, facility));
            assertTrue(state.industryAccounts().stream().anyMatch(a -> a.facilityId().equals(facility.id()) && a.operatingCashCredits() > 0));
        }
        double basicFoodCapacity = outputs.getOrDefault("food_matrix", 0.0);
        var populationProcessor = new PopulationProcessor();
        double basicFoodDemand = body.populations().stream().mapToDouble(population ->
                populationProcessor.calculateDailyMarketRequirements(population.totalCount(),
                        races.get(population.raceId()), body.atmosphere()).getOrDefault("food_matrix", 0.0)).sum();
        assertTrue(basicFoodCapacity + 1.0 >= basicFoodDemand * definition.residentServiceCapacityFactor(),
                "opening staple food capacity=" + basicFoodCapacity + " household demand=" + basicFoodDemand);
    }

    @Test void openingFieldCropSeedReserveCoversOneLocalGrowingCycle() throws Exception {
        var state = new GalaxyGenerator(2).generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var farms = state.industrialFacilities().stream()
                .filter(facility -> facility.applicationId().equals("industrial_soil_cultivation")).toList();
        assertFalse(farms.isEmpty());
        var farm = farms.getFirst();
        var recipe = IndustryRecipeCatalog.forFacility(state, farm);
        var localFarms = farms.stream().filter(facility -> facility.planetId().equals(farm.planetId())).toList();
        double dailySeedDemand = localFarms.stream().mapToDouble(facility -> {
            var farmRecipe = IndustryRecipeCatalog.forFacility(state, facility);
            return ProductionWork.quote(state, facility, facility.allocatedWorkers()).batchesPerDay()
                    * farmRecipe.inputsKg().get("field_crop_seed_stock");
        }).sum();
        assertTrue(dailySeedDemand > 0);
        var hub = state.commercialHubs().stream().filter(candidate -> candidate.entityId().equals(farm.planetId()))
                .findFirst().orElseThrow();
        var seedOrder = hub.activeOrders().get("field_crop_seed_stock");
        assertTrue(seedOrder.demandKg() + 1e-6 >= dailySeedDemand);
        assertTrue(seedOrder.supplyKg() + localInputStockKg(state, farm.planetId(), "field_crop_seed_stock") + 1e-3
                >= dailySeedDemand * recipe.farming().growingDays(),
                "opening seed stock must cover at least one local growing cycle");
        assertTrue(OpeningIndustryDefinition.load().getFirst().externalReserveDays()
                        .getOrDefault("field_crop_seed_stock", 0) >= recipe.farming().growingDays(),
                "the configured seed reserve horizon must cover the local growing cycle");
        assertFalse(state.commercialHubs().stream().filter(candidate -> !candidate.entityId().equals(farm.planetId()))
                .anyMatch(candidate -> candidate.activeOrders().containsKey("field_crop_seed_stock")
                        && candidate.activeOrders().get("field_crop_seed_stock").supplyKg() > 0));
    }

    private double localInputStockKg(GameState state, String bodyId, String materialId) {
        var localFacilityIds = state.industrialFacilities().stream().filter(f -> f.planetId().equals(bodyId))
                .map(IndustrialFacility::id).collect(java.util.stream.Collectors.toSet());
        return state.industryAccounts().stream().filter(a -> localFacilityIds.contains(a.facilityId()))
                .mapToDouble(a -> a.inputStockKg().getOrDefault(materialId, 0.0)).sum();
    }

    private void assertOpeningMarketBuffer(com.spaceconquest.engine.MarketOrder order) {
        assertNotNull(order);
        assertTrue(order.demandKg() > 0, order.resourceId() + " should have operating demand");
        double openingTarget = order.demandKg() * com.spaceconquest.engine.market.MarketStockpilePolicy.refillHorizonDays();
        double roundingTolerance = Math.max(1, openingTarget * 1e-9);
        assertTrue(order.supplyKg() + roundingTolerance >= openingTarget,
                order.resourceId() + " opening market stock=" + order.supplyKg() + " target=" + openingTarget);
    }

    private long waterWorkerCeiling(Planet body) {
        long residents = body.populations().stream().mapToLong(Population::totalCount).sum();
        return Math.max(1, (residents + 9_999) / 10_000);
    }
}
