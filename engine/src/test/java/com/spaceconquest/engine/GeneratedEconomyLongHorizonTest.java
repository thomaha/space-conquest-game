package com.spaceconquest.engine;

import com.spaceconquest.engine.industry.IndustryAccount;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeneratedEconomyLongHorizonTest {
    @Test
    void openingServiceBaselineBridgesTheFirstUnfundedSettlement() {
        SpaceConquestEngine engine = new SpaceConquestEngine(GameStartScenario.PRE_SPACE_FLIGHT);
        GameState opening = engine.getGameState();
        String home = opening.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow().id();

        assertEquals(0.5, opening.businessLedger().serviceCoverageRatio(home), 1e-9);
        assertTrue(opening.industrialFacilities().stream()
                .filter(facility -> home.equals(facility.planetId()))
                .allMatch(facility -> Math.abs(opening.businessLedger()
                        .serviceCoverageRatio(home, facility.applicationId()) - 0.5) < 1e-9));
        for (int day = 1; day <= 2; day++) {
            engine.stepTurn();
            GameState state = engine.getGameState();
            assertTrue(state.householdAccounts().stream().filter(account -> home.equals(account.bodyId())
                            && account.headcount() > 0)
                    .allMatch(account -> Math.abs(account.wellbeing().generalServiceSatisfaction() - 0.5) < 1e-9));
        }
        assertTrue(engine.getGameState().businessLedger().serviceSectorAccount(home).paidWorkers() > 0);
    }

    @Test
    void fourMonthBalanceAuditTracksLiveSupplyAndNonnegativeInventory() {
        SpaceConquestEngine engine = new SpaceConquestEngine(GameStartScenario.PRE_SPACE_FLIGHT);
        GameState opening = engine.getGameState();
        String home = opening.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow().id();
        CommercialHub openingHub = opening.commercialHubs().stream()
                .filter(hub -> home.equals(hub.entityId())).findFirst().orElseThrow();
        double openingWater = openingHub.activeOrders().get("purified_water").supplyKg();
        double treatedWater = 0.0;
        double minimumBasicCoverage = 1.0;
        double minimumConsumerGoodsCoverage = 1.0;
        double minimumGeneralServiceCoverage = 1.0;
        int minimumServiceDay = 0;
        String minimumServiceHousehold = "";
        boolean shortageReported = false;
        for (int day = 1; day <= 120; day++) {
            engine.stepTurn();
            GameState state = engine.getGameState();
            for (CommercialHub hub : state.commercialHubs()) {
                double inventory = hub.activeOrders().values().stream()
                        .mapToDouble(MarketOrder::supplyKg).sum();
                assertEquals(inventory, hub.currentStoredWeightKg(),
                        Math.max(0.01, inventory * 0.000001), "day " + day + " hub " + hub.id());
                assertTrue(inventory >= -0.001);
                if (com.spaceconquest.engine.market.MarketStoragePolicy.capacityLimited(state, hub.entityId())) {
                    assertTrue(inventory <= hub.storageCapacityKg() + 0.001,
                            "day " + day + " hub " + hub.id() + " inventory " + inventory
                                    + " exceeds capacity " + hub.storageCapacityKg());
                }
                for (MarketOrder order : hub.activeOrders().values()) {
                    assertTrue(Double.isFinite(order.supplyKg()) && order.supplyKg() >= -0.001);
                }
            }
            for (var deposit : state.geologicalDeposits()) {
                assertTrue(deposit.remainingVolumeKg() >= -0.001);
                assertTrue(deposit.remainingVolumeKg() <= deposit.initialVolumeKg() + 0.001);
            }
            Map<String, IndustrialFacilityRef> facilities = state.industrialFacilities().stream()
                    .collect(java.util.stream.Collectors.toMap(
                            facility -> facility.id(), facility -> new IndustrialFacilityRef(
                                    facility.planetId(), facility.applicationId())));
            for (IndustryAccount account : state.industryAccounts()) {
                IndustrialFacilityRef facility = facilities.get(account.facilityId());
                if (facility == null || !home.equals(facility.bodyId())) continue;
                if ("industrial_surface_water_treatment".equals(facility.applicationId())) {
                    treatedWater += account.producedKg().getOrDefault("purified_water", 0.0);
                }
            }
            for (var household : state.householdAccounts()) {
                if (!home.equals(household.bodyId()) || household.headcount() <= 0) continue;
                boolean unmetBasic = household.unmetBasicKg().values().stream().anyMatch(value -> value > 0.001);
                if (unmetBasic) minimumBasicCoverage = 0.0;
                minimumConsumerGoodsCoverage = Math.min(minimumConsumerGoodsCoverage,
                        household.wellbeing().consumerGoodsSatisfaction());
                if (day >= 5 && household.wellbeing().generalServiceSatisfaction()
                        < minimumGeneralServiceCoverage) {
                    minimumGeneralServiceCoverage = household.wellbeing().generalServiceSatisfaction();
                    minimumServiceDay = day;
                    minimumServiceHousehold = household.key();
                }
                if (!shortageReported && unmetBasic) {
                    double foodStock = state.commercialHubs().stream()
                            .filter(hub -> home.equals(hub.entityId())).findFirst().orElseThrow()
                            .activeOrders().get("food_matrix").supplyKg();
                    System.out.printf("First need shortfall day %d household %s basic %s secondary %.3f "
                                    + "savings %.0f wage %.0f welfare %.0f food stock %.0f%n",
                            day, household.key(), household.unmetBasicKg(),
                            household.secondaryNeedsMetFraction(), household.savingsCredits(),
                            household.wageIncomeCredits(), household.welfareIncomeCredits(), foodStock);
                    shortageReported = true;
                }
            }
        }
        assertTrue(treatedWater > openingWater,
                "The homeworld must purify more water than its opening reserve");
        assertEquals(1.0, minimumBasicCoverage, 0.001,
                "Basic needs should remain funded and supplied through the four-month audit");
        var service = engine.getGameState().businessLedger().serviceSectorAccount(home);
        System.out.printf("Four-month homeworld audit: basic floor %.2f, consumer-goods floor %.2f, "
                        + "general-service floor after day 5 %.2f on day %d (%s), final services %.2f, "
                        + "workers %d, delivered %.0f/%.0f, cash %.0f, treated water %.0f kg%n",
                minimumBasicCoverage, minimumConsumerGoodsCoverage, minimumGeneralServiceCoverage,
                minimumServiceDay, minimumServiceHousehold, service.coverageRatio(), service.paidWorkers(),
                service.deliveredServiceUnits(), service.requiredServiceUnits(), service.cashCredits(), treatedWater);
        printEmploymentSummary(engine.getGameState());
    }

    private void printEmploymentSummary(GameState state) {
        var workingAgeAccounts = state.householdAccounts().stream()
                .filter(account -> account.headcount() > 0).toList();
        long workingAge = workingAgeAccounts.stream()
                .mapToLong(account -> account.employment().workingAge()).sum();
        long publicWorkers = workingAgeAccounts.stream()
                .mapToLong(account -> account.employment().publicWorkers()).sum();
        long industryWorkers = workingAgeAccounts.stream()
                .mapToLong(account -> account.employment().industryWorkers()).sum();
        long serviceWorkers = workingAgeAccounts.stream()
                .mapToLong(account -> account.employment().serviceWorkers()).sum();
        long artisanWorkers = workingAgeAccounts.stream()
                .mapToLong(account -> account.employment().artisanWorkers()).sum();
        long employedWorkers = publicWorkers + industryWorkers + serviceWorkers + artisanWorkers;
        long unemployedWorkers = workingAge - employedWorkers;
        System.out.printf("Day-120 employment: working-age %d, employed %d (public %d, industry %d, "
                        + "services %d, artisan %d), unemployed %d (%.1f%% of working-age workers)%n",
                workingAge, employedWorkers, publicWorkers, industryWorkers, serviceWorkers, artisanWorkers,
                unemployedWorkers, workingAge == 0 ? 0.0 : 100.0 * unemployedWorkers / workingAge);
    }

    private record IndustrialFacilityRef(String bodyId, String applicationId) {}
}
