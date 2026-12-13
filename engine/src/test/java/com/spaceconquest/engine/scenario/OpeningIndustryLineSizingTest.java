package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GalaxyGenerator;
import com.spaceconquest.engine.industry.DevelopedFactory;
import com.spaceconquest.engine.industry.ProductionEquipment;
import com.spaceconquest.engine.industry.FacilityOperatingReadiness;
import com.spaceconquest.engine.industry.OperatingReservePolicy;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OpeningIndustryLineSizingTest {
    @Test void householdCapacityMultiplierPlansItsFullInputChain() throws Exception {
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
        var consumerRecipe = DevelopedFactory.recipe(plan.facility("consumer_goods_mfg"));
        double installedConsumerCapacityKg = consumerRecipe.outputsKg().get("consumer_goods")
                * plan.baseBatches("consumer_goods_mfg") * plan.units.get("consumer_goods_mfg");
        double fullCapacityBioPolymerDemand = consumerRecipe.inputsKg().get("bio_polymers")
                * installedConsumerCapacityKg / consumerRecipe.outputsKg().get("consumer_goods");

        assertTrue(plan.plannedOutputKgPerDay("bio_polymers") + 1e-6 >= fullCapacityBioPolymerDemand * 0.999,
                "The household production multiplier must recursively plan nearly all rated supplier input capacity: planned="
                        + plan.plannedOutputKgPerDay("bio_polymers") + ", required=" + fullCapacityBioPolymerDemand);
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

    @Test void openingPigIronReadinessRecognizesItsFundedInputBuffer() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var facility = state.industrialFacilities().stream()
                .filter(value -> value.applicationId().equals("pig_iron_refining"))
                .findFirst().orElseThrow();
        var quote = FacilityOperatingReadiness.inspect(state, facility.ownerEntityId(), facility.id());

        assertTrue(quote.dailyCostCredits() > 0,
                "Opening pig-iron refining should have a funded, demand-backed operating plan: " + quote.status());
        assertNotEquals(FacilityOperatingReadiness.Status.NO_INPUTS, quote.status(),
                "Readiness must count already purchased input stock at the facility");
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
        var readiness = FacilityOperatingReadiness.inspect(state, consumerGoods.ownerEntityId(), consumerGoods.id());
        assertEquals(FacilityOperatingReadiness.Status.FUNDED, readiness.status(),
                "Opening consumer-goods capacity should have its ten-day operating reserve");
    }
}
