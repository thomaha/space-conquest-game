package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.*;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FactoryStaffingTest {
    @Test void onlyHighValueSaleableByproductsCanDriveProductionWithoutPrimaryDemand() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var facility = state.industrialFacilities().stream()
                .filter(f -> f.applicationId().equals("food_processing")).findFirst().orElseThrow();
        var recipe = IndustryRecipeCatalog.forFacility(state, facility);
        var hub = FacilityMarketAccess.hub(state, facility);
        var orders = new TreeMap<>(hub.activeOrders());
        var staple = orders.get("food_matrix");
        var biomass = orders.get("agricultural_biomass");
        orders.put("food_matrix", new MarketOrder("food_matrix",
                FactoryStaffing.replenishmentTargetKg(hub, recipe, "food_matrix"), staple.demandKg(),
                staple.pricePerKg(), staple.shortcomingScore()));
        orders.put("agricultural_biomass", new MarketOrder("agricultural_biomass", 0,
                biomass.demandKg(), biomass.pricePerKg(), biomass.shortcomingScore()));
        var adjustedHub = hub.withInventory(state.turn(), hub.currentStoredWeightKg(), orders);
        state = state.withCommercialHubs(state.commercialHubs().stream()
                .map(candidate -> candidate.id().equals(hub.id()) ? adjustedHub : candidate).toList());
        assertEquals(0, FactoryStaffing.replenishmentBatches(state, facility, recipe, adjustedHub));

        orders.put("agricultural_biomass", new MarketOrder("agricultural_biomass", 0,
                biomass.demandKg(), 1000, biomass.shortcomingScore()));
        var valuableByproductHub = adjustedHub.withInventory(state.turn(), adjustedHub.currentStoredWeightKg(), orders);
        assertTrue(FactoryStaffing.replenishmentBatches(state, facility, recipe, valuableByproductHub) > 0);

        orders.put("food_matrix", new MarketOrder("food_matrix",
                FactoryStaffing.replenishmentTargetKg(adjustedHub, recipe, "food_matrix") - 1,
                staple.demandKg(), staple.pricePerKg(), staple.shortcomingScore()));
        var stapleShortage = adjustedHub.withInventory(state.turn(), adjustedHub.currentStoredWeightKg(), orders);
        assertTrue(FactoryStaffing.replenishmentBatches(state, facility, recipe, stapleShortage) > 0);
    }

    @Test void availableMaterialsAndEnergyDeterminePaidCrewWithoutReducingInstalledCapacity() throws Exception {
        var state = world(); var facility = state.industrialFacilities().getFirst();
        var recipe = IndustryRecipeCatalog.find(facility.applicationId());
        var preview = FactoryStaffing.forAvailableWork(state, facility, recipe.work().energyKwhPerBatch());
        assertEquals(10, preview.allocatedWorkers());
        assertEquals(1000, facility.allocatedWorkers());
        assertSame(facility.productionEquipment(), preview.productionEquipment());
        assertTrue(ProductionWork.quote(state, preview, preview.allocatedWorkers()).batchesPerDay() >= 1);
        assertEquals(0, FactoryStaffing.forAvailableWork(state, facility, 0).allocatedWorkers());
        var hub = state.commercialHubs().getFirst();
        var missing = state.withCommercialHubs(List.of(hub.withInventory(0, 0, Map.of())));
        assertEquals(0, FactoryStaffing.forAvailableWork(missing, facility, 1e9).allocatedWorkers());
        var publicFacility = new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(), "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 1000, "industrial_worker", false, 0, facility.productionEquipment());
        assertEquals(0, FactoryStaffing.forAvailableWork(state, publicFacility, 0).allocatedWorkers());
        var service = new IndustrialFacility("service", "earth", "household_sewage_containment", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 1000, "industrial_worker", false, 0);
        assertSame(service, FactoryStaffing.forAvailableWork(state, service, 0));
    }

    @Test void stockedPublicCommodityPlantPausesPayrollAndRestartsWhenLocalStockFalls() throws Exception {
        var state = world(); var old = state.industrialFacilities().getFirst();
        var factory = new IndustrialFacility(old.id(), old.planetId(), old.applicationId(), "owner", IndustrialFacility.PUBLIC_STATE,
                old.tier(), old.allocatedWorkers(), old.workerProfessionId(), false, 0, old.productionEquipment());
        var hub = state.commercialHubs().getFirst(); var orders = new TreeMap<>(hub.activeOrders());
        orders.put("consumer_goods", new MarketOrder("consumer_goods", 30000, 1000, 100, 0));
        state = state.toBuilder().industrialFacilities(List.of(factory))
                .industryAccounts(List.of(IndustryAccount.empty(factory.id()).withOperatingCash(1e6)))
                .commercialHubs(List.of(hub.withInventory(0, 31000, orders))).build();
        var paused = BusinessOperatingPlan.prepare(state);
        assertEquals(0, paused.businessLedger().operatingDecisions().get(factory.id()).requestedWorkers());
        var payroll = new HouseholdEconomyProcessor().process(paused, DataModelLoader.loadRaces());
        assertEquals(0, payroll.paidWorkersByFacility().getOrDefault(factory.id(), 0));
        assertEquals(1e6, payroll.industryAccounts().getFirst().operatingCashCredits(), 1e-8);
        orders.put("consumer_goods", new MarketOrder("consumer_goods", 29000, 1000, 100, 0));
        var depleted = state.withCommercialHubs(List.of(hub.withInventory(0, 30000, orders)));
        assertEquals(10, FactoryStaffing.forAvailableWork(depleted, factory, 60000).allocatedWorkers());
        assertEquals(1000, factory.allocatedWorkers());
        var held = IndustryAccount.empty(factory.id()).withOperatingCash(1e6)
                .withPendingProduction(List.of(new PendingProduction(factory.applicationId(), 5, 1, Map.of("consumer_goods", 1000.0), null)));
        assertEquals(0, FactoryStaffing.forAvailableWork(depleted.withIndustryAccounts(List.of(held)), factory, 60000).allocatedWorkers());
    }

    @Test void operatingPlanAndSupplyQuoteUseTheSameSmallCrewAndStillPayForTheWholeInstalledCapital() throws Exception {
        var state = world(); var facility = state.industrialFacilities().getFirst(); var hub = state.commercialHubs().getFirst();
        var planned = BusinessOperatingPlan.prepare(state);
        var decision = planned.businessLedger().operatingDecisions().get(facility.id());
        assertTrue(decision.operate()); assertEquals(10, decision.requestedWorkers());
        var offer = com.spaceconquest.engine.market.FacilitySupplyPricing.offers(state, hub, .02).getFirst();
        double inputs = IndustryRecipeCatalog.find(facility.applicationId()).inputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
        assertEquals(inputs + 10 * Profession.getBaseWageForProfession("industrial_worker") + 80 + 60000 * .02,
                offer.operatingCosts(), 1e-7);
        assertEquals(com.spaceconquest.engine.market.FacilitySupplyPricing.capital(state, hub, facility)
                / com.spaceconquest.engine.market.SupplyPricingPolicy.current().capitalRecoveryDays(), offer.capitalReserve(), 1e-7);
        var payroll = new HouseholdEconomyProcessor().process(planned, DataModelLoader.loadRaces());
        assertEquals(10, payroll.paidWorkersByFacility().get(facility.id()));
        assertEquals(10 * Profession.getBaseWageForProfession("industrial_worker"), payroll.wagesByFacility().get(facility.id()), 1e-8);
        assertEquals(state.corporations().getFirst().liquidCapitalReserves() - payroll.wagesByFacility().get(facility.id()),
                payroll.corporations().getFirst().liquidCapitalReserves(), 1e-7);
    }

    @Test void autonomousExecutionStopsAtTheReplenishmentGapAndThenSellsRealOutput() throws Exception {
        var state = world(); var old = state.industrialFacilities().getFirst(); var equipment = old.productionEquipment();
        var automated = new ProductionEquipment(equipment.id(), equipment.processType(), equipment.workUnitsPerDay(),
                equipment.referenceOperators(), equipment.operatorProfession(), 1, 1, equipment.parallelLines(), equipment.installation());
        var factory = new IndustrialFacility(old.id(), old.planetId(), old.applicationId(), old.ownerEntityId(), old.ownershipType(),
                old.tier(), old.allocatedWorkers(), old.workerProfessionId(), false, 0, automated);
        var hub = state.commercialHubs().getFirst(); var orders = new TreeMap<>(hub.activeOrders());
        orders.put("consumer_goods", new MarketOrder("consumer_goods", 29500, 1000, 100, 0));
        state = state.toBuilder().industrialFacilities(List.of(factory))
                .commercialHubs(List.of(hub.withInventory(0, 30500, orders))).build();
        var result = new IndustryMarketProcessor().process(state, Map.of(), Map.of());
        var account = result.industryAccounts().getFirst();
        assertEquals(500, account.producedKg().get("consumer_goods"), 1e-8);
        assertEquals(500, account.soldKg().get("consumer_goods"), 1e-8);
        assertEquals(500, account.inputCostsCredits(), 1e-8);
        assertEquals(30000, result.hubs().getFirst().activeOrders().get("consumer_goods").supplyKg(), 1e-8);
        var filled = state.withCommercialHubs(result.hubs()).withIndustryAccounts(result.industryAccounts());
        var paused = new IndustryMarketProcessor().process(filled, Map.of(), Map.of());
        assertTrue(paused.industryAccounts().getFirst().producedKg().isEmpty());
        assertEquals(0, paused.industryAccounts().getFirst().inputCostsCredits());
    }

    private GameState world() throws Exception {
        var known = new ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(t -> { known.add(t.id()); t.applications().forEach(a -> known.add(a.id())); });
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var template = ProductionWork.initialEquipment("consumer_goods_mfg");
        var equipment = new ProductionEquipment(template.id(), template.processType(), template.workUnitsPerDay(), template.referenceOperators(),
                template.operatorProfession(), template.autonomousFraction(), template.operatorSkill(), 100);
        var factory = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", "consumer_goods_mfg", "corp",
                IndustrialFacility.PRIVATE_CORPORATE, 1, 1000, "industrial_worker", false, 0, equipment));
        var orders = new TreeMap<String, MarketOrder>();
        IndustryRecipeCatalog.find(factory.applicationId()).inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        orders.put("consumer_goods", new MarketOrder("consumer_goods", 0, 1000, 1e4, 0));
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner)).industrialFacilities(List.of(factory))
                .corporations(List.of(new Corporation("corp", "Corp", "owner", "earth", "CONSUMER", 1e9, List.of(factory.id()), List.of(), List.of())))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e9, 1000, 10, orders)
                        .withTransactionProfitMarginRate(0)))
                .powerGrids(List.of(new PowerGridState("earth", 0, 0, 0, 1e9, 1e9, false)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e9))).build();
    }
}
