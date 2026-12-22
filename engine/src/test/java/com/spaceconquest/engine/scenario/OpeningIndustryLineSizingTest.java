package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GalaxyGenerator;
import com.spaceconquest.engine.industry.DevelopedFactory;
import com.spaceconquest.engine.industry.ProductionEquipment;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.industry.FacilityMaintenancePolicy;
import com.spaceconquest.engine.industry.OperatingReservePolicy;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OpeningIndustryLineSizingTest {
    @Test void livestockSupplierIsOwnedByAgricultureCorporation() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var livestock = state.industrialFacilities().stream()
                .filter(facility -> facility.applicationId().equals("livestock_food_production"))
                .findFirst().orElseThrow();
        var agriculture = state.corporations().stream()
                .filter(corporation -> corporation.marketOrientation().equals("AGRICULTURE"))
                .findFirst().orElseThrow();

        assertEquals(com.spaceconquest.engine.industry.IndustrialFacility.PRIVATE_CORPORATE,
                livestock.ownershipType());
        assertEquals(agriculture.id(), livestock.ownerEntityId());
        assertTrue(agriculture.ownedFacilityIds().contains(livestock.id()));
        var account = state.industryAccounts().stream()
                .filter(value -> value.facilityId().equals(livestock.id())).findFirst().orElseThrow();
        assertEquals(0.0, account.operatingCashCredits(), 1e-9,
                "Private-facility working capital belongs to the corporation cash account");
        assertTrue(agriculture.liquidCapitalReserves() > 0,
                "The private operator needs usable opening funds for payroll and inputs");
        assertTrue(state.financialDebtLedger().journal().stream()
                .filter(batch -> batch.eventType().equals("OPENING_PRIVATE_FACILITY_OPERATING_CAPITAL"))
                .flatMap(batch -> batch.postings().stream())
                .anyMatch(posting -> posting.accountType().equals("CORPORATION")
                        && posting.accountId().equals(agriculture.id())
                        && posting.accountClass().equals("CASH")
                        && posting.debitCredits() > 0),
                "The opening funding journal should credit the actual private owner");
    }

    @Test void openingCapacityPlannerPlansFullHouseholdAndIndustrialInputChains() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var definition = OpeningIndustryDefinition.load().stream()
                .filter(value -> value.scenario() == GameStartScenario.PRE_SPACE_FLIGHT).findFirst().orElseThrow();
        String openingPrefix = "opening:" + definition.empireId() + ":";
        var planningState = state.toBuilder()
                .industrialFacilities(state.industrialFacilities().stream()
                        .filter(facility -> !facility.id().startsWith(openingPrefix)).toList())
                .industryAccounts(state.industryAccounts().stream()
                        .filter(account -> !account.facilityId().startsWith(openingPrefix)).toList())
                .geologicalDeposits(state.geologicalDeposits().stream()
                        .filter(deposit -> !deposit.id().startsWith(openingPrefix)).toList())
                .build();
        var home = planningState.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty()).max(java.util.Comparator.comparingLong(
                        planet -> planet.populations().stream().mapToLong(population -> population.totalCount()).sum()))
                .orElseThrow();
        var owner = planningState.empires().stream().filter(empire -> empire.id().equals(definition.empireId()))
                .findFirst().orElseThrow();

        var plan = new OpeningIndustryPlan(definition, planningState, owner, home);
        var existingFarm = planningState.industrialFacilities().stream()
                .filter(facility -> facility.planetId().equals(home.id())
                        && facility.applicationId().equals("industrial_soil_cultivation"))
                .findFirst().orElseThrow();
        var farmRecipe = IndustryRecipeCatalog.forFacility(planningState, existingFarm);
        double installedCropOutput = com.spaceconquest.engine.industry.ProductionWork.nominalBatches(
                planningState, existingFarm, farmRecipe) * farmRecipe.outputsKg().get("harvested_crops");
        assertEquals(installedCropOutput,
                plan.installedOutputKgPerDay.getOrDefault("harvested_crops", 0.0),
                Math.max(1e-6, installedCropOutput * 1e-9),
                "Existing output must count when opening capacity is planned for a non-resident supplier material");
        var consumerRecipe = DevelopedFactory.recipe(plan.facility("consumer_goods_mfg"));
        double installedConsumerCapacityKg = consumerRecipe.outputsKg().get("consumer_goods")
                * plan.baseBatches("consumer_goods_mfg") * plan.units.get("consumer_goods_mfg");
        double fullCapacityBioPolymerDemand = consumerRecipe.inputsKg().get("bio_polymers")
                * installedConsumerCapacityKg / consumerRecipe.outputsKg().get("consumer_goods");

        assertTrue(plan.plannedOutputKgPerDay("bio_polymers") + 1e-6 >= fullCapacityBioPolymerDemand * 0.999,
                "The household production multiplier must recursively plan nearly all rated supplier input capacity: planned="
                        + plan.plannedOutputKgPerDay("bio_polymers") + ", required=" + fullCapacityBioPolymerDemand);

        var cracker = DevelopmentKnowledge.definition("petrochemical_steam_cracking").generation(1).recipe();
        double crackerUnits = plan.units.getOrDefault("petrochemical_steam_cracking", 0);
        double naphthaRequirement = cracker.inputsKg().get("petrochemical_naphtha")
                * plan.plannedBatchesPerDay.getOrDefault("petrochemical_steam_cracking", 0.0);
        assertTrue(crackerUnits > 0, "Polymer roots should create opening cracker capacity");
        assertTrue(plan.plannedOutputKgPerDay("petrochemical_naphtha") + 1.0 >= naphthaRequirement,
                "Opening naphtha capacity must cover planned cracker input demand: planned="
                        + plan.plannedOutputKgPerDay("petrochemical_naphtha") + ", required=" + naphthaRequirement);
    }

    @Test void contemporaryFactoriesStartWithPaidLocalInputBuffers() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var consumer = state.industrialFacilities().stream()
                .filter(facility -> facility.applicationId().equals("consumer_goods_mfg"))
                .findFirst().orElseThrow();
        var account = state.industryAccounts().stream()
                .filter(value -> value.facilityId().equals(consumer.id())).findFirst().orElseThrow();
        assertFalse(account.inputStockKg().isEmpty(), "Opening factories need inputs before their first production phase");
        assertTrue(account.inputCostsCredits() > 0.0, "Opening input transfers must be paid from facility capital");
        var hub = state.commercialHubs().stream().filter(value -> value.entityId().equals(consumer.planetId()))
                .findFirst().orElseThrow();
        assertTrue(account.inputStockKg().entrySet().stream().allMatch(entry -> hub.activeOrders()
                .containsKey(entry.getKey())), "Factory buffers must use local hub stock");
        var luxuryGoods = state.industrialFacilities().stream()
                .filter(facility -> facility.applicationId().equals("luxury_goods_mfg"))
                .findFirst().orElseThrow(() -> new AssertionError("The contemporary start should seed luxury-goods production"));
        var luxuryAccount = state.industryAccounts().stream()
                .filter(value -> value.facilityId().equals(luxuryGoods.id())).findFirst().orElseThrow();
        assertTrue(luxuryAccount.inputStockKg().containsKey("refined_rare_earths"),
                "The seeded luxury-goods line needs its selected rare-earth input in its opening buffer");
        double transferredKg = hub.activeOrders().values().stream().mapToDouble(value -> value.supplyKg()).sum();
        double toleranceKg = Math.max(1e-6, Math.abs(transferredKg) * 1e-12);
        assertEquals(transferredKg, hub.currentStoredWeightKg(), toleranceKg,
                "Transferred stock must leave the hub inventory");

    }

    @Test void openingPigIronStartsFundedWithItsOwnInputBuffer() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var facility = state.industrialFacilities().stream()
                .filter(value -> value.applicationId().equals("pig_iron_refining"))
                .findFirst().orElseThrow();
        var account = state.industryAccounts().stream()
                .filter(value -> value.facilityId().equals(facility.id())).findFirst().orElseThrow();
        var corporation = state.corporations().stream()
                .filter(value -> value.id().equals(facility.ownerEntityId())).findFirst().orElseThrow();
        var recipe = IndustryRecipeCatalog.planForFacility(state, facility, account.inputStockKg()).recipe();

        assertEquals(com.spaceconquest.engine.industry.IndustrialFacility.PRIVATE_CORPORATE,
                facility.ownershipType());
        assertTrue(corporation.liquidCapitalReserves() > 0,
                "The private pig-iron operator needs opening working capital");
        assertTrue(account.paidWorkers() > 0,
                "Pig-iron production should begin with paid workers");
        assertNotNull(recipe);
        assertTrue(recipe.inputsKg().keySet().stream().allMatch(material ->
                        account.inputStockKg().getOrDefault(material, 0.0) > 0),
                "Opening pig-iron refining needs its own purchased input buffer");
    }

    @Test void openingMarketIncludesMachineToolMaintenanceDemandAndReserve() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var producer = state.industrialFacilities().stream()
                .filter(facility -> facility.applicationId().equals("machine_tool_manufacturing"))
                .findFirst().orElseThrow();
        var hub = state.commercialHubs().stream()
                .filter(candidate -> candidate.entityId().equals(producer.planetId()))
                .findFirst().orElseThrow();
        var machineToolOrder = hub.activeOrders().get("metalworking_tools_l1");
        var refreshedOrder = new com.spaceconquest.engine.market.MarketDemandProcessor()
                .refreshOpeningUse(state, com.spaceconquest.engine.DataModelLoader.loadRaces()).stream()
                .filter(candidate -> candidate.entityId().equals(producer.planetId()))
                .findFirst().orElseThrow().activeOrders().get("metalworking_tools_l1");
        double maintenanceKgPerDay = state.industrialFacilities().stream()
                .filter(facility -> facility.planetId().equals(producer.planetId()))
                .mapToDouble(facility -> com.spaceconquest.engine.industry.FacilityMaintenancePolicy
                        .dailyMaterialRequirements(state, facility).getOrDefault("metalworking_tools_l0", 0.0))
                .sum();
        double roundedMaintenanceKgPerDay = com.spaceconquest.engine.PhysicalUnitRounding
                .kilograms(maintenanceKgPerDay);

        assertNotNull(machineToolOrder);
        assertTrue(maintenanceKgPerDay > 0);
        assertTrue(machineToolOrder.demandKg() >= roundedMaintenanceKgPerDay,
                "Opening demand " + machineToolOrder.demandKg() + " must include "
                        + maintenanceKgPerDay + " kg/day of installed tool replacement; refresh reports "
                        + refreshedOrder.demandKg() + ", hub=" + hub.entityId() + ", opening stock="
                        + machineToolOrder.supplyKg() + ", refreshed stock=" + refreshedOrder.supplyKg());
        assertTrue(machineToolOrder.supplyKg() >= roundedMaintenanceKgPerDay
                        * com.spaceconquest.engine.market.MarketStockpilePolicy.refillHorizonDays(),
                "The mature opening market must carry its configured tool replacement reserve");
    }

    @Test void openingMachineToolCapacityCoversMaintenanceForRetainedAndNewFacilities() throws Exception {
        var generated = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var definition = OpeningIndustryDefinition.load().stream()
                .filter(value -> value.scenario() == GameStartScenario.PRE_SPACE_FLIGHT).findFirst().orElseThrow();
        String openingPrefix = "opening:" + definition.empireId() + ":";
        var state = generated.toBuilder()
                .industrialFacilities(generated.industrialFacilities().stream()
                        .filter(facility -> !facility.id().startsWith(openingPrefix)).toList())
                .industryAccounts(generated.industryAccounts().stream()
                        .filter(account -> !account.facilityId().startsWith(openingPrefix)).toList())
                .geologicalDeposits(generated.geologicalDeposits().stream()
                        .filter(deposit -> !deposit.id().startsWith(openingPrefix)).toList())
                .build();
        var home = state.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty()).max(java.util.Comparator.comparingLong(
                        planet -> planet.populations().stream().mapToLong(population -> population.totalCount()).sum()))
                .orElseThrow();
        var owner = state.empires().stream().filter(empire -> empire.id().equals(definition.empireId()))
                .findFirst().orElseThrow();
        var plan = new OpeningIndustryPlan(definition, state, owner, home);
        plan.balancePower();

        var coveredFacilities = new java.util.ArrayList<>(state.industrialFacilities().stream()
                .filter(facility -> facility.planetId().equals(home.id())
                        && !definition.replacesExistingFacility(facility.applicationId())).toList());
        coveredFacilities.addAll(plan.facilities());
        double requiredToolsKgPerDay = coveredFacilities.stream()
                .mapToDouble(facility -> FacilityMaintenancePolicy.dailyMaterialRequirements(state, facility).entrySet()
                        .stream().filter(entry -> entry.getKey().equals("metalworking_tools_l0")
                                || entry.getKey().equals("metalworking_tools_l1"))
                        .mapToDouble(java.util.Map.Entry::getValue).sum())
                .sum();
        var machineTools = DevelopmentKnowledge.definition("machine_tool_manufacturing").generation(1).recipe();
        double plannedToolCapacityKgPerDay = machineTools.outputsKg().get("metalworking_tools_l1")
                * plan.baseBatches("machine_tool_manufacturing")
                * plan.units.get("machine_tool_manufacturing");
        plannedToolCapacityKgPerDay += plan.installedOutputKgPerDay.getOrDefault("metalworking_tools_l1", 0.0);

        assertTrue(plannedToolCapacityKgPerDay >= requiredToolsKgPerDay,
                "Opening tool capacity " + plannedToolCapacityKgPerDay + " kg/day must cover retained and new "
                        + "facility maintenance of " + requiredToolsKgPerDay + " kg/day");
    }

    @Test void pigIronRefiningUsesItsDeclaredAutomaticOperatingReserve() throws Exception {
        var policy = OperatingReservePolicy.forFacilityApplication("pig_iron_refining");

        assertNotNull(policy);
        assertEquals(1_000_000_000_000_000.0, policy.maximumCashCredits(), 0.01);
        assertEquals(10, policy.targetDays());
        assertTrue(policy.automaticFunding());
    }

    @Test void openingWorldAggregatesUseAtMostTwentyProductionLinesPerFactory() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var equipped = state.industrialFacilities().stream()
                .filter(facility -> facility.productionEquipment() != null).toList();
        assertFalse(equipped.isEmpty());
        assertTrue(equipped.stream().allMatch(facility -> facility.productionEquipment().parallelLines()
                <= ProductionEquipment.MAX_PRODUCTION_LINES));
        int largestLine = equipped.stream().mapToInt(facility -> facility.productionEquipment().lineSize()).max().orElseThrow();
        assertTrue(largestLine <= ProductionEquipment.MAX_AGGREGATE_LINE_SIZE, "opening aggregate line size=" + largestLine);
        assertTrue(equipped.stream().anyMatch(facility -> facility.productionEquipment().lineSize() > 1),
                "Large opening sectors should scale line capacity instead of exposing thousands of lines");
        var consumerGoods = equipped.stream().filter(facility -> facility.applicationId().equals("consumer_goods_mfg"))
                .findFirst().orElseThrow();
        var machineTools = equipped.stream().filter(facility -> facility.applicationId().equals("machine_tool_manufacturing"))
                .findFirst().orElseThrow();
        var machineToolCrew = DevelopmentKnowledge.definition("machine_tool_manufacturing")
                .generation(1).equipmentTemplate("machine_tool_manufacturing").referenceWorkersByProfession();
        assertEquals(machineToolCrew, machineTools.productionEquipment().referenceWorkersByProfession(),
                "Opening capacity scaling and commissioning must retain the application crew mix");
        var consumerAccount = state.industryAccounts().stream()
                .filter(value -> value.facilityId().equals(consumerGoods.id())).findFirst().orElseThrow();
        var consumerOwner = state.corporations().stream()
                .filter(value -> value.id().equals(consumerGoods.ownerEntityId())).findFirst().orElseThrow();
        assertTrue(consumerOwner.liquidCapitalReserves() > 0,
                "The private consumer-goods operator needs opening working capital");
        assertTrue(consumerAccount.paidWorkers() > 0,
                "Opening consumer-goods capacity should begin with paid workers");
        assertFalse(consumerAccount.inputStockKg().isEmpty(),
                "Opening consumer-goods capacity should have local material buffers");
    }
}
