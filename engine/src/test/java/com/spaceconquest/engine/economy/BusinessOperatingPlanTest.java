package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.industry.GridSupplyPricing;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.industry.ProductionWork;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BusinessOperatingPlanTest {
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
        assertEquals(10, restart.businessLedger().operatingDecisions().get(processor.id()).requestedWorkers());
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
