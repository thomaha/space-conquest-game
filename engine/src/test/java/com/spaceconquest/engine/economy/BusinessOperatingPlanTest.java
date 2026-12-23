package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.industry.GridSupplyPricing;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.IndustryMarketProcessor;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.industry.ProductionWork;
import com.spaceconquest.engine.market.MarketPurchaseQueue;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BusinessOperatingPlanTest {
    @Test void aSmallCapitalRecoveryGapCanNeverExcuseAnOperatingLoss() {
        assertTrue(new BusinessOperatingPlan.ProfitEstimate(97, 100, 92).funded());
        assertFalse(new BusinessOperatingPlan.ProfitEstimate(97, 100, 98).funded());
        assertFalse(new BusinessOperatingPlan.ProfitEstimate(90, 100, 80).funded());
        assertFalse(new BusinessOperatingPlan.ProfitEstimate(0, 0, 0).funded());
    }

    @Test
    void profitabilityThrottleUsesVisibleProductionLineCapacityPoints() {
        var equipment = new com.spaceconquest.engine.industry.ProductionEquipment("test", "manufacturing",
                1, 1, "industrial_worker", 0, 1, 4, null, 75);
        var facility = new IndustrialFacility("line", "earth", "consumer_goods_mfg", "owner",
                IndustrialFacility.PRIVATE_CORPORATE, 1, 100_000, "industrial_worker", false, 0, equipment);

        int points = OperatingCapacityPoints.forFacility(facility, facility.allocatedWorkers());

        assertEquals(400, points);
        assertEquals(250, OperatingCapacityPoints.workersAtPoint(100_000, 1, points));
        assertEquals(6_250, OperatingCapacityPoints.workersAtPoint(100_000, 25, points));
        assertEquals(100_000, OperatingCapacityPoints.workersAtPoint(100_000, points, points));
        assertEquals(25, OperatingCapacityPoints.pointAtOrBelowWorkers(100_000,
                OperatingCapacityPoints.workersAtPoint(100_000, 25, points), points));
        assertEquals(37, OperatingCapacityPoints.stepToward(25, 80));
        assertEquals(13, OperatingCapacityPoints.stepToward(25, 10));
        assertEquals(55, OperatingCapacityPoints.stepToward(37, 80));
        assertEquals(10, OperatingCapacityPoints.stepToward(13, 10));
        assertEquals(1, OperatingCapacityPoints.stepToward(0, 80));
        assertEquals(3, OperatingCapacityPoints.forFacility(facility, 3),
                "Small crews retain worker-level resolution instead of repeated capacity points");
        assertEquals(70, OperatingCapacityPoints.largestFundedPoint(100, point -> point >= 20 && point <= 70),
                "The search must find profitable capacity above an unprofitable minimum size");
    }

    @Test
    void factoryIdleStaffRetentionIsConfiguredByEmpirePolicy() {
        var policy = com.spaceconquest.engine.governance.EmpirePolicyCatalog.find("factory_idle_staffing");
        assertTrue(policy != null);
        assertEquals("retain_short_idle", policy.defaultOptionId());
        assertEquals(3, policy.options().stream().filter(option -> option.id().equals("retain_short_idle"))
                .findFirst().orElseThrow().values().get("maximumIdleDays"));
    }

    @Test
    void assignedPublicUtilityKeepsItsWorkforceWhenForecastPowerIsTemporarilyZero() {
        String application = "industrial_surface_water_treatment";
        var recipe = IndustryRecipeCatalog.find(application);
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("water", "earth", application,
                "owner", IndustrialFacility.PUBLIC_STATE, 1, 2, recipe.work().equipment().operatorProfession(), false, 0));
        var empire = new Empire("owner", "Owner", "human", "Individualist", 1_000_000, 0,
                List.of("sol"), List.of(), Map.of(), List.of("electricity", application), List.of());
        var state = GameState.builder().empires(List.of(empire)).industrialFacilities(List.of(facility)).build();

        var plan = BusinessOperatingPlan.prepare(state, new GridSupplyPricing.Forecast(Map.of(), Map.of()));
        var decision = plan.businessLedger().operatingDecisions().get(facility.id());

        assertTrue(decision.operate());
        assertEquals(2, decision.requestedWorkers());
    }

    @Test
    void stateCommodityFactoryOnlyPaysTheCrewNeededToReplenishLocalOrders() throws Exception {
        var state = BusinessTestWorld.create("industrial_soil_cultivation");
        var processor = state.industrialFacilities().stream()
                .filter(candidate -> candidate.id().equals("processor")).findFirst().orElseThrow();
        var publicProcessor = new IndustrialFacility(processor.id(), processor.planetId(), processor.applicationId(),
                "owner", IndustrialFacility.PUBLIC_STATE, processor.tier(), processor.allocatedWorkers(),
                processor.workerProfessionId(), false, 0, processor.productionEquipment());
        var accounts = new java.util.ArrayList<>(state.industryAccounts());
        accounts.removeIf(account -> account.facilityId().equals(processor.id()));
        accounts.add(IndustryAccount.empty(processor.id()).withOperatingCash(1_000_000));
        var hub = state.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        orders.put("food_matrix", new MarketOrder("food_matrix", 14_000, 100, 4, 0));
        orders.put("harvested_crops", new MarketOrder("harvested_crops", 100_000, 0, 2, 0));
        hub = hub.withInventory(0, hub.currentStoredWeightKg() + 100_000, orders);
        var facilities = state.industrialFacilities().stream()
                .map(value -> value.id().equals(processor.id()) ? publicProcessor : value).toList();
        state = state.toBuilder().industrialFacilities(facilities).industryAccounts(accounts)
                .commercialHubs(List.of(hub)).build();
        var forecast = new GridSupplyPricing.Forecast(Map.of("site", .02), Map.of(processor.id(), 1_000_000.0));

        var stocked = BusinessOperatingPlan.prepare(state, forecast);
        assertEquals(0, stocked.businessLedger().operatingDecisions().get(processor.id()).requestedWorkers());
        var payroll = new HouseholdEconomyProcessor().process(stocked, com.spaceconquest.engine.DataModelLoader.loadRaces());
        assertEquals(0, payroll.paidWorkersByFacility().getOrDefault(processor.id(), 0));
        assertEquals(1_000_000, payroll.industryAccounts().stream()
                .filter(account -> account.facilityId().equals(processor.id())).findFirst().orElseThrow().operatingCashCredits(), 1e-8);

        orders.put("food_matrix", new MarketOrder("food_matrix", 0, 100, 4, 0));
        var depleted = state.withCommercialHubs(List.of(hub.withInventory(0, hub.currentStoredWeightKg() - 14_000, orders)));
        var restart = BusinessOperatingPlan.prepare(depleted, forecast);
        assertEquals(2, restart.businessLedger().operatingDecisions().get(processor.id()).requestedWorkers(),
                "A small local deficit should restart only the minimum crew needed to serve it");
    }

    @Test
    void publicFoodProcessorDoesNotPayCrewOrRestockWhenMarketStockExceedsTarget() throws Exception {
        var state = BusinessTestWorld.create("industrial_soil_cultivation");
        var processor = state.industrialFacilities().stream()
                .filter(candidate -> candidate.id().equals("processor")).findFirst().orElseThrow();
        var publicProcessor = new IndustrialFacility(processor.id(), processor.planetId(), processor.applicationId(),
                "owner", IndustrialFacility.PUBLIC_STATE, processor.tier(), processor.allocatedWorkers(),
                processor.workerProfessionId(), false, 0, processor.productionEquipment());
        var hub = state.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        orders.put("food_matrix", new MarketOrder("food_matrix", 100_000_000, 14_000, 4, 0));
        orders.put("harvested_crops", new MarketOrder("harvested_crops", 100_000_000, 0, 2, 0));
        var stockedHub = hub.withInventory(0, 200_000_000, orders);
        var fundedAccounts = state.industryAccounts().stream().map(account -> account.facilityId().equals(processor.id())
                ? account.withOperatingCash(1_000_000).withDailyPayroll(10, 1000) : account).toList();
        state = state.toBuilder().industrialFacilities(state.industrialFacilities().stream()
                .map(value -> value.id().equals(processor.id()) ? publicProcessor : value).toList())
                .commercialHubs(List.of(stockedHub)).industryAccounts(fundedAccounts).build();
        var forecast = new GridSupplyPricing.Forecast(Map.of("site", .02), Map.of(processor.id(), 1_000_000.0));

        var plan = BusinessOperatingPlan.prepare(state, forecast);
        var decision = plan.businessLedger().operatingDecisions().get(processor.id());

        assertEquals(0, decision.requestedWorkers());
        assertFalse(decision.operate());
        var payroll = new HouseholdEconomyProcessor().process(plan, com.spaceconquest.engine.DataModelLoader.loadRaces());
        assertEquals(0, payroll.paidWorkersByFacility().getOrDefault(processor.id(), 0));
        var restocked = new IndustryMarketProcessor().replenishInputs(plan, payroll.paidWorkersByFacility(),
                MarketPurchaseQueue.openFor(plan));
        var account = restocked.industryAccounts().stream().filter(value -> value.facilityId().equals(processor.id()))
                .findFirst().orElseThrow();
        assertTrue(account.inputStockKg().isEmpty());
        assertEquals(1_000_000, account.operatingCashCredits(), 1e-8);
    }

    @Test
    void publicFoodProcessorRetainsPartOfItsCrewForABriefForecastIdlePeriod() throws Exception {
        var state = BusinessTestWorld.create("industrial_soil_cultivation");
        var processor = state.industrialFacilities().stream()
                .filter(candidate -> candidate.id().equals("processor")).findFirst().orElseThrow();
        var publicProcessor = new IndustrialFacility(processor.id(), processor.planetId(), processor.applicationId(),
                "owner", IndustrialFacility.PUBLIC_STATE, processor.tier(), processor.allocatedWorkers(),
                processor.workerProfessionId(), false, 0, processor.productionEquipment());
        var hub = state.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        var recipe = IndustryRecipeCatalog.find(processor.applicationId());
        double target = com.spaceconquest.engine.industry.FactoryStaffing.replenishmentTargetKg(hub, recipe, "food_matrix");
        orders.put("food_matrix", new MarketOrder("food_matrix", target + 50, 100, 4, 0));
        orders.put("harvested_crops", new MarketOrder("harvested_crops", 0, 0, 2, 0));
        var stockedHub = hub.withInventory(0, hub.currentStoredWeightKg() + target + 50, orders);
        var accounts = state.industryAccounts().stream().map(account -> account.facilityId().equals(processor.id())
                ? account.withOperatingCash(1_000_000).withDailyPayroll(10, 1000) : account).toList();
        state = state.toBuilder().industrialFacilities(state.industrialFacilities().stream()
                .map(value -> value.id().equals(processor.id()) ? publicProcessor : value).toList())
                .commercialHubs(List.of(stockedHub)).industryAccounts(accounts).build();
        var forecast = new GridSupplyPricing.Forecast(Map.of("site", .02), Map.of(processor.id(), 1_000_000.0));

        var plan = BusinessOperatingPlan.prepare(state, forecast);
        var decision = plan.businessLedger().operatingDecisions().get(processor.id());

        assertEquals(3, decision.requestedWorkers());
        assertFalse(decision.operate());
        var noPower = BusinessOperatingPlan.prepare(state, new GridSupplyPricing.Forecast(
                Map.of(hub.entityId(), .02), Map.of(processor.id(), 0.0)));
        assertEquals(0, noPower.businessLedger().operatingDecisions().get(processor.id()).requestedWorkers());
        var releasePolicy = new com.spaceconquest.engine.governance.EmpirePolicySetting(
                "owner", "factory_idle_staffing", "release_immediately");
        var releasedPlan = BusinessOperatingPlan.prepare(state.withEmpirePolicySettings(List.of(releasePolicy)), forecast);
        assertEquals(0, releasedPlan.businessLedger().operatingDecisions().get(processor.id()).requestedWorkers());
        var payroll = new HouseholdEconomyProcessor().process(plan, com.spaceconquest.engine.DataModelLoader.loadRaces());
        assertEquals(3, payroll.paidWorkersByFacility().getOrDefault(processor.id(), 0));
        var restocked = new IndustryMarketProcessor().replenishInputs(plan, payroll.paidWorkersByFacility(),
                MarketPurchaseQueue.openFor(plan));
        var account = restocked.industryAccounts().stream().filter(value -> value.facilityId().equals(processor.id()))
                .findFirst().orElseThrow();
        assertTrue(account.inputStockKg().isEmpty());
    }

    @Test
    void privateFoodProcessorCanAffordToRetainPartOfItsCrewDuringABriefIdlePeriod() throws Exception {
        var state = BusinessTestWorld.create("industrial_soil_cultivation");
        var processor = state.industrialFacilities().stream()
                .filter(candidate -> candidate.id().equals("processor")).findFirst().orElseThrow();
        var hub = state.commercialHubs().getFirst();
        var recipe = IndustryRecipeCatalog.find(processor.applicationId());
        double target = com.spaceconquest.engine.industry.FactoryStaffing.replenishmentTargetKg(hub, recipe, "food_matrix");
        var orders = new java.util.HashMap<>(hub.activeOrders());
        orders.put("food_matrix", new MarketOrder("food_matrix", target + 50, 100, 4, 0));
        orders.put("harvested_crops", new MarketOrder("harvested_crops", 0, 0, 2, 0));
        var stockedHub = hub.withInventory(0, target + 50, orders);
        var accounts = state.industryAccounts().stream().map(account -> account.facilityId().equals(processor.id())
                ? account.withDailyPayroll(10, 1000) : account).toList();
        state = state.toBuilder().commercialHubs(List.of(stockedHub)).industryAccounts(accounts).build();

        var plan = BusinessOperatingPlan.prepare(state, new GridSupplyPricing.Forecast(
                Map.of(hub.entityId(), .02), Map.of(processor.id(), 1_000_000.0)));
        var decision = plan.businessLedger().operatingDecisions().get(processor.id());

        assertEquals(3, decision.requestedWorkers());
        assertFalse(decision.operate());
        var releasePolicy = new com.spaceconquest.engine.governance.EmpirePolicySetting(
                "owner", "factory_idle_staffing", "release_immediately");
        var releasedState = state.withEmpirePolicySettings(List.of(releasePolicy));
        var releasedPlan = BusinessOperatingPlan.prepare(releasedState, new GridSupplyPricing.Forecast(
                Map.of(hub.entityId(), .02), Map.of(processor.id(), 1_000_000.0)));
        assertEquals(0, releasedPlan.businessLedger().operatingDecisions().get(processor.id()).requestedWorkers());
        var payroll = new HouseholdEconomyProcessor().process(plan, com.spaceconquest.engine.DataModelLoader.loadRaces());
        assertEquals(3, payroll.paidWorkersByFacility().getOrDefault(processor.id(), 0));
        var restocked = new IndustryMarketProcessor().replenishInputs(plan, payroll.paidWorkersByFacility(),
                MarketPurchaseQueue.openFor(plan));
        assertTrue(restocked.industryAccounts().stream().filter(value -> value.facilityId().equals(processor.id()))
                .findFirst().orElseThrow().inputStockKg().isEmpty());
    }

    @Test
    void publicFoodProcessorReleasesCrewWhenInputsNotSurplusOutputCauseThePause() throws Exception {
        var state = BusinessTestWorld.create("industrial_soil_cultivation");
        var processor = state.industrialFacilities().stream()
                .filter(candidate -> candidate.id().equals("processor")).findFirst().orElseThrow();
        var publicProcessor = new IndustrialFacility(processor.id(), processor.planetId(), processor.applicationId(),
                "owner", IndustrialFacility.PUBLIC_STATE, processor.tier(), processor.allocatedWorkers(),
                processor.workerProfessionId(), false, 0, processor.productionEquipment());
        var hub = state.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        orders.put("food_matrix", new MarketOrder("food_matrix", 0, 100, 4, 0));
        orders.put("harvested_crops", new MarketOrder("harvested_crops", 0, 100, 2, 0));
        var accounts = state.industryAccounts().stream().map(account -> account.facilityId().equals(processor.id())
                ? account.withOperatingCash(1_000_000).withDailyPayroll(10, 1000) : account).toList();
        state = state.toBuilder().industrialFacilities(state.industrialFacilities().stream()
                .map(value -> value.id().equals(processor.id()) ? publicProcessor : value).toList())
                .commercialHubs(List.of(hub.withInventory(0, 0, orders))).industryAccounts(accounts).build();
        var forecast = new GridSupplyPricing.Forecast(Map.of(hub.entityId(), .02),
                Map.of(processor.id(), 1_000_000.0));

        var plan = BusinessOperatingPlan.prepare(state, forecast);
        var decision = plan.businessLedger().operatingDecisions().get(processor.id());

        assertEquals(0, decision.requestedWorkers());
        assertFalse(decision.operate());
    }

    @Test
    void privateFarmCanCountCertifiedDemandBackedMarketCreditAsExpectedReceipts() throws Exception {
        var state = BusinessTestWorld.create("industrial_soil_cultivation");
        var facility = state.industrialFacilities().stream().filter(candidate -> candidate.id().equals("producer"))
                .findFirst().orElseThrow();
        var hub = state.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        orders.put("food_matrix", new MarketOrder("food_matrix", 0, 100_000, 100, 0));
        var fundedDemandHub = new com.spaceconquest.engine.CommercialHub(hub.id(), hub.entityId(),
                hub.transactionTariffRate(), hub.storageCapacityKg(), 0, hub.logisticsRangeUnits(), orders);
        state = state.toBuilder().commercialHubs(List.of(fundedDemandHub))
                .marketAccounts(List.of(new MarketAccount(hub.id(), 0, 0))).build();
        double energy = ProductionWork.quote(state, facility, facility.allocatedWorkers()).energyKwh();

        var plan = BusinessOperatingPlan.prepare(state, new GridSupplyPricing.Forecast(
                Map.of(hub.entityId(), 0.02), Map.of(facility.id(), energy)));
        var decision = plan.businessLedger().operatingDecisions().get(facility.id());

        assertTrue(decision.operate(), decision.reason());
        assertTrue(decision.expectedReceipts() > 0);
        assertEquals(0, plan.marketAccounts().getFirst().unsettledSalesCredits(), 0);
    }

    @Test
    void privateFactoryCostCoverUsesInstalledCapacityAfterDemandThrottle() throws Exception {
        var state = BusinessTestWorld.create("limestone_quarrying");
        state = state.toBuilder().geologicalDeposits(List.of(new com.spaceconquest.engine.industry.GeologicalDeposit(
                "limestone-deposit", "site", "limestone", 1_000_000_000, 1_000_000_000, 1,
                true, "producer-owner"))).build();
        var facility = state.industrialFacilities().stream().filter(candidate -> candidate.id().equals("producer"))
                .findFirst().orElseThrow();
        var hub = state.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        orders.put("limestone", new MarketOrder("limestone", 0, 100_000, 100, 0));
        hub = hub.withInventory(state.turn(), 0, orders);
        state = state.withCommercialHubs(List.of(hub));
        double energy = ProductionWork.quote(state, facility, facility.allocatedWorkers()).energyKwh();
        var forecast = new GridSupplyPricing.Forecast(Map.of(hub.entityId(), 0.02),
                Map.of(facility.id(), energy));

        var plan = BusinessOperatingPlan.prepare(state, forecast);
        var decision = plan.businessLedger().operatingDecisions().get(facility.id());
        var offer = com.spaceconquest.engine.market.FacilitySupplyPricing.offersAtWorkerLimit(state, hub, 0.02,
                forecast.priceSignalEnergyKwh(), facility.id(), plan.businessLedger()
                        .operatingDecisions().get(facility.id()).requestedWorkers()).stream()
                .filter(value -> value.materialId().equals("limestone")).findFirst().orElseThrow();
        double quotedReceipts = offer.quantityKg() * offer.retailPricePerKg()
                * IndustryMarketProcessor.WHOLESALE_SHARE;

        assertTrue(decision.operate(), decision.reason());
        assertTrue(offer.quantityKg() < facility.productionEquipment().effectiveLines() * 2_000_000,
                "Market inventory should throttle the quote below installed output capacity");
        assertEquals(quotedReceipts, decision.requiredReceipts(), 1e-5,
                "Funding estimate and executable quote must use the same installed-capacity cost share");
    }

    @Test
    void reducedWorkerQuoteAllocatesCapitalAgainstFullInstalledCapacity() throws Exception {
        var state = BusinessTestWorld.create("limestone_quarrying");
        state = state.toBuilder().geologicalDeposits(List.of(new com.spaceconquest.engine.industry.GeologicalDeposit(
                "limestone-deposit", "site", "limestone", 1_000_000_000, 1_000_000_000, 1,
                true, "producer-owner"))).build();
        var facility = state.industrialFacilities().stream().filter(candidate -> candidate.id().equals("producer"))
                .findFirst().orElseThrow();
        var hub = state.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        orders.put("limestone", new MarketOrder("limestone", 0, 1_000_000, 100, 0));
        hub = hub.withInventory(state.turn(), 0, orders);
        state = state.withCommercialHubs(List.of(hub));
        double energy = ProductionWork.quote(state, facility, facility.allocatedWorkers()).energyKwh();
        var forecast = new GridSupplyPricing.Forecast(Map.of(hub.entityId(), 0.02),
                Map.of(facility.id(), energy));
        var full = com.spaceconquest.engine.market.FacilitySupplyPricing.offers(state, hub, 0.02,
                forecast.priceSignalEnergyKwh(), facility.id()).getFirst();
        var reduced = com.spaceconquest.engine.market.FacilitySupplyPricing.offersAtWorkerLimit(state, hub,
                0.02, forecast.priceSignalEnergyKwh(), facility.id(), 10).getFirst();
        assertTrue(reduced.quantityKg() < full.quantityKg());
        assertTrue(reduced.capitalReserve() < full.capitalReserve());
        assertEquals(full.capitalReserve() * reduced.quantityKg() / full.quantityKg(), reduced.capitalReserve(), 1e-5,
                "Reduced staffing must lower its fixed-cost share using the original installed line capacity");
    }

    @Test
    void privateFactoryMovesOneFundedCapacityPointTowardHigherDemandPerDay() throws Exception {
        var state = BusinessTestWorld.create("industrial_soil_cultivation");
        var facility = state.industrialFacilities().stream().filter(candidate -> candidate.id().equals("producer"))
                .findFirst().orElseThrow();
        var hub = state.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        orders.put("food_matrix", new MarketOrder("food_matrix", 0, 100_000, 100, 0));
        var fundedHub = new com.spaceconquest.engine.CommercialHub(hub.id(), hub.entityId(),
                hub.transactionTariffRate(), hub.storageCapacityKg(), 0, hub.logisticsRangeUnits(), orders);
        state = state.toBuilder().commercialHubs(List.of(fundedHub))
                .marketAccounts(List.of(new MarketAccount(hub.id(), 0, 0))).build();
        var forecast = new GridSupplyPricing.Forecast(Map.of(hub.entityId(), .02),
                Map.of(facility.id(), 1_000_000.0));
        var desired = BusinessOperatingPlan.prepare(state, forecast).businessLedger().operatingDecisions()
                .get(facility.id());
        assertTrue(desired.operate(), desired.reason());

        int points = OperatingCapacityPoints.forFacility(facility, facility.allocatedWorkers());
        int desiredPoint = OperatingCapacityPoints.pointAtOrBelowWorkers(facility.allocatedWorkers(),
                desired.requestedWorkers(), points);
        int previousPoint = Math.max(0, desiredPoint - 2);
        int previousWorkers = OperatingCapacityPoints.workersAtPoint(facility.allocatedWorkers(), previousPoint, points);
        var previous = new BusinessOperatingPlan.Decision(previousWorkers, previousPoint > 0,
                "previous operating level", 1, 1);
        state = state.toBuilder().businessLedger(state.businessLedger().withDecisions(
                Map.of(facility.id(), previous))).build();

        var smoothed = BusinessOperatingPlan.prepare(state, forecast).businessLedger().operatingDecisions()
                .get(facility.id());

        int expectedPoint = OperatingCapacityPoints.stepToward(previousPoint, desiredPoint);
        assertEquals(OperatingCapacityPoints.workersAtPoint(facility.allocatedWorkers(), expectedPoint, points),
                smoothed.requestedWorkers());
        assertTrue(smoothed.operate());
    }

    @Test
    void privateFarmPlantsBeforeItsGrowingSeasonIsConsumedByMarketDemand() throws Exception {
        var state = BusinessTestWorld.create("industrial_soil_cultivation");
        var facility = state.industrialFacilities().stream().filter(candidate -> candidate.id().equals("producer"))
                .findFirst().orElseThrow();
        var hub = state.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        orders.put("food_matrix", new MarketOrder("food_matrix", 6_000_000, 100_000, 100, 0));
        var stockedHub = new com.spaceconquest.engine.CommercialHub(hub.id(), hub.entityId(),
                hub.transactionTariffRate(), hub.storageCapacityKg(), 6_000_000, hub.logisticsRangeUnits(), orders);
        state = state.toBuilder().commercialHubs(List.of(stockedHub))
                .marketAccounts(List.of(new MarketAccount(hub.id(), 0, 0))).build();
        double energy = ProductionWork.quote(state, facility, facility.allocatedWorkers()).energyKwh();

        var plan = BusinessOperatingPlan.prepare(state, new GridSupplyPricing.Forecast(
                Map.of(hub.entityId(), 0.02), Map.of(facility.id(), energy)));
        var decision = plan.businessLedger().operatingDecisions().get(facility.id());

        assertTrue(6_000_000 > 100_000 * com.spaceconquest.engine.market.MarketStockpilePolicy.refillHorizonDays());
        assertTrue(6_000_000 < 100_000 * IndustryRecipeCatalog.find(facility.applicationId()).farming().growingDays());
        assertTrue(decision.operate(), decision.reason());
        assertTrue(decision.expectedReceipts() > 0);
    }
}
