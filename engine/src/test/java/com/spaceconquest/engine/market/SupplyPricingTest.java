package com.spaceconquest.engine.market;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.*;
import com.spaceconquest.engine.industry.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SupplyPricingTest {
    @Test void allCommoditiesUseSharedStockAndPriceHorizons() {
        assertEquals(30.0, MarketStockpilePolicy.priceTargetDays());
        assertEquals(30.0, MarketStockpilePolicy.refillHorizonDays());
    }

    @Test void marketPriceUsesInventoryCoverageAgainstTheSharedPriceHorizon() {
        var processor = new MarketProcessor();

        assertEquals(4.0, processor.calculateInventorySpotPrice(4, 3_000, 100), 1e-9,
                "thirty days of demand should match the reference price");
        assertEquals(8.0, processor.calculateInventorySpotPrice(4, 1_500, 100), 1e-9,
                "fifteen days of stock should signal a shortage");
        assertEquals(2.0, processor.calculateInventorySpotPrice(4, 6_000, 100), 1e-9,
                "sixty days of stock should signal a surplus");
    }

    @Test void priceTracksStockCoverageAgainstLocalProductionLeadTime() throws Exception {
        var state = world();
        var hub = state.commercialHubs().getFirst();
        var orders = new HashMap<>(hub.activeOrders());
        var food = orders.get("food_matrix");
        orders.put("food_matrix", new MarketOrder("food_matrix", food.demandKg() * 5,
                food.demandKg(), food.pricePerKg(), food.shortcomingScore()));
        var stocked = hub.withInventory(0, hub.currentStoredWeightKg() + food.demandKg() * 5, orders);
        var repriced = new MarketProcessor().updateCommercialHubs(state.withCommercialHubs(List.of(stocked)),
                List.of(stocked)).getFirst().activeOrders().get("food_matrix");
        double sameDaySpot = new MarketProcessor().calculateSpotPrice(MarketProcessor.basePricePerKg("food_matrix"),
                food.demandKg() * 5, food.demandKg());
        assertTrue(repriced.pricePerKg() > sameDaySpot,
                "food stock is above one day's demand but below its lead-time replenishment target");
    }

    @Test void incompleteSupplyBasketUsesOnlyTheVolumeWeightedCostOfAttainableOffers() {
        var cheap = new SupplyOffer("cheap", "purified_water", 90, 2, 1, 0, 0, 0);
        var expensive = new SupplyOffer("expensive", "purified_water", 10, 100, 1, 0, 0, 0);
        assertEquals(11.8, SupplyMarketPricing.replacementFloor(List.of(expensive, cheap), 1000), 1e-12);
        assertEquals(100, SupplyMarketPricing.replacementFloor(List.of(expensive, cheap), 95));
        assertEquals(2, SupplyMarketPricing.replacementFloor(List.of(expensive, cheap), 80));
        assertEquals(0, SupplyMarketPricing.replacementFloor(List.of(), 100));
        assertEquals(0, SupplyMarketPricing.replacementFloor(List.of(cheap), 0));
    }

    @Test void spotInflationDoesNotRevalueInstalledCapitalButActualOperatingInputsStillCostMore() throws Exception {
        var state = world(); var hub = state.commercialHubs().getFirst(); var facility = state.industrialFacilities().getFirst();
        double capital = FacilitySupplyPricing.capital(state, hub, facility);
        double receipts = totalReceipts(FacilitySupplyPricing.offers(state, hub, .5));
        var orders = new HashMap<>(hub.activeOrders());
        for (String id : List.of("steel", "refined_aluminum", "metalworking_tools_l0"))
            orders.put(id, new MarketOrder(id, 1e9, 1e9, 1e9, 0));
        var inflated = hub.withInventory(0, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders);
        var changed = state.withCommercialHubs(List.of(inflated));
        assertEquals(capital, FacilitySupplyPricing.capital(changed, inflated, facility), 1e-8);
        double inflatedReceipts = totalReceipts(FacilitySupplyPricing.offers(changed, inflated, .5));
        assertTrue(inflatedReceipts > receipts,
                "higher current prices for maintenance inputs raise operating quotes without revaluing installed capital");
        var co2 = orders.get("carbon_dioxide_gas");
        orders.put(co2.resourceId(), new MarketOrder(co2.resourceId(), co2.supplyKg(), co2.demandKg(), co2.pricePerKg() + 1, 0));
        var dearer = inflated.withInventory(0, inflated.currentStoredWeightKg(), orders);
        assertTrue(totalReceipts(FacilitySupplyPricing.offers(changed.withCommercialHubs(List.of(dearer)), dearer, .5))
                > inflatedReceipts);
        assertEquals(state.industryAccounts(), changed.industryAccounts());
    }
    @Test void computationalDustDoesNotSetAFullMarketReplacementPrice() throws Exception {
        var state = world(); var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
        String inputId = IndustryRecipeCatalog.find("hydroponic_growth_arrays").inputsKg().keySet().iterator().next();
        var scarceInput = orders.get(inputId);
        orders.put(inputId, new MarketOrder(inputId, 1e-20, scarceInput.demandKg(), scarceInput.pricePerKg(), 0));
        var exhausted = hub.withInventory(0, hub.currentStoredWeightKg(), orders);
        assertTrue(FacilitySupplyPricing.offers(state.withCommercialHubs(List.of(exhausted)), exhausted, .5).isEmpty());
        orders = new HashMap<>(hub.activeOrders());
        double buffer = MarketStockpilePolicy.baseTargetKg("food_matrix");
        double stocked = buffer - Math.ulp(buffer);
        orders.put("food_matrix", new MarketOrder("food_matrix", stocked, 100, 4, 0));
        var filled = state.withCommercialHubs(List.of(hub.withInventory(0, hub.currentStoredWeightKg() + stocked, orders)));
        double targetPrice = new MarketProcessor().calculateSpotPrice(4, stocked, 100);
        double postedPrice = new MarketProcessor().updateCommercialHubs(filled, filled.commercialHubs())
                .getFirst().activeOrders().get("food_matrix").pricePerKg();
        assertTrue(postedPrice < 4.0, "stock well above daily demand should ease the posted price");
        assertTrue(postedPrice > targetPrice);
    }

    @Test void dailyPriceMovesTowardShortageAndSurplusTargetsWithoutJumping() {
        var processor = new MarketProcessor();
        var policy = SupplyPricingPolicy.current();
        double shortageTarget = processor.calculateSpotPrice(10, 0, 100);
        double shortagePrice = policy.adjustMarketPrice(10, shortageTarget);
        assertTrue(shortagePrice > 10);
        assertTrue(shortagePrice < shortageTarget);

        double surplusTarget = processor.calculateSpotPrice(10, 200, 100);
        double recoveringPrice = policy.adjustMarketPrice(shortagePrice, surplusTarget);
        assertTrue(surplusTarget < recoveringPrice);
        assertTrue(recoveringPrice < shortagePrice);
    }

    @Test void tinySupplierQuoteOnlyInfluencesItsShareOfReplenishment() {
        var offer = new SupplyOffer("tiny", "steel", 8.8, 2_827_718.70, 1, 0, 0, 0);
        double signal = SupplyMarketPricing.replacementPriceSignal(1.4, List.of(offer), 8_000_000_000.0);

        assertTrue(signal > 1.4);
        assertTrue(signal < 1.401, "an 8.8 kg marginal quote must not price an 8 billion kg restock");
        assertEquals(2_827_718.70,
                SupplyMarketPricing.replacementPriceSignal(1.4, List.of(offer), 8.8), 1e-6);
    }

    @Test void supplierFloorMovesThePostedPriceAtTheConfiguredDailyRate() {
        var offer = new SupplyOffer("livestock", "animal_source_food", 5_900_000_000.0,
                20.28249566996252, 1, 0, 0, 0);

        assertEquals(20.28249566996252,
                SupplyMarketPricing.replacementPriceSignal(16.56, List.of(offer), 8_946_642_411.0), 1e-9);

        var order = new MarketOrder("animal_source_food", 0, 8_946_642_411.0, 16.56, 0);
        var hub = new CommercialHub("hub", "site", 0, 1e12, 0, 10, Map.of(order.resourceId(), order));
        var repriced = SupplyMarketPricing.reprice(new MarketProcessor(), hub, order, Map.of(), List.of(offer));

        double refillTarget = MarketStockpilePolicy.targetStockKg(order,
                MarketStockpilePolicy.priceTargetDays() + offer.deliveryDays());
        double scarcityTarget = new MarketProcessor().calculateSpotPrice(
                MarketProcessor.basePricePerKg(order.resourceId()), order.supplyKg(), order.demandKg());
        double requestedKg = Math.min(order.demandKg(), Math.max(0, refillTarget - order.supplyKg()));
        double target = SupplyMarketPricing.replacementPriceSignal(scarcityTarget, List.of(offer), requestedKg);
        double expected = Math.max(SupplyPricingPolicy.current().adjustMarketPrice(order.pricePerKg(), target),
                offer.retailPricePerKg());
        assertEquals(expected, repriced.pricePerKg(), 1e-9);
        assertTrue(repriced.pricePerKg() > offer.retailPricePerKg(),
                "severe market shortage can move the posted price above a supplier cost floor");
    }

    @Test void supplierCostFloorAppliesWithOpeningWaterInventory() {
        var order = new MarketOrder("purified_water", 39_000, 1_300, 0.0027, 0);
        var hub = new CommercialHub("hub", "body", 0, 100_000, 39_000, 10,
                Map.of(order.resourceId(), order));
        var offer = new SupplyOffer("water-plant", "purified_water", 1_300, 0.0036, 1, 1, 1, 0);

        var repriced = SupplyMarketPricing.reprice(new MarketProcessor(), hub, order, Map.of(),
                List.of(offer), true);

        assertEquals(offer.retailPricePerKg(), repriced.pricePerKg(), 1e-9,
                "opening inventory must not suppress the daily flow's viable supplier price");
    }

    @Test void smallSurplusesEaseSupplierSupportWithoutACliff() {
        var offer = new SupplyOffer("mill", "steel", 100, 1.25, 1, 1, 1, 0);
        var processor = new MarketProcessor();
        java.util.function.IntToDoubleFunction priceAt = stock -> {
            var order = new MarketOrder("steel", stock, 100, 0.90, 0);
            var hub = new CommercialHub("hub", "body", 0, 100_000, stock, 10, Map.of("steel", order));
            return SupplyMarketPricing.reprice(processor, hub, order, Map.of(), List.of(offer)).pricePerKg();
        };
        assertEquals(priceAt.applyAsDouble(3300), priceAt.applyAsDouble(3301), 1e-5);
        assertTrue(priceAt.applyAsDouble(4500) < priceAt.applyAsDouble(3301));
        assertTrue(priceAt.applyAsDouble(6000) < 0.90);
    }

    @Test void viableSupplierPriceAppliesAtTheNormalMarketReserve() {
        var order = new MarketOrder("steel", 3_000, 100, 0.90, 0);
        var hub = new CommercialHub("hub", "body", 0, 100_000, 3_000, 10,
                Map.of(order.resourceId(), order));
        var offer = new SupplyOffer("steel-plant", "steel", 100, 1.25, 1, 1, 1, 0);

        var repriced = SupplyMarketPricing.reprice(new MarketProcessor(), hub, order, Map.of(), List.of(offer));

        assertEquals(offer.retailPricePerKg(), repriced.pricePerKg(), 1e-9,
                "the normal safety stock must not force daily producers to sell below their operating cost");
    }

    @Test void refillTargetDoesNotCreateAFalseDailyShortagePrice() {
        String material = "steel";
        var order = new MarketOrder(material, 2_000, 100, 10, 0);
        var hub = new CommercialHub("hub", "site", 0, 10_000, 0, 10, Map.of(material, order));

        var repriced = SupplyMarketPricing.reprice(new MarketProcessor(), hub, order, Map.of(), List.of());

        assertTrue(repriced.pricePerKg() < order.pricePerKg(),
                "stock above the shared ten-day price horizon should ease price");
    }

    @Test void shortagePriceCanRiseAboveTheSupplierCostFloor() {
        var offer = new SupplyOffer("steel-maker", "steel", 1000, .50, 1, 100, 10, .20);
        var order = new MarketOrder("steel", 0, 100, .90, 0);
        var hub = new CommercialHub("hub", "site", 0, 1e12, 0, 10, Map.of("steel", order));

        var repriced = SupplyMarketPricing.reprice(new MarketProcessor(), hub, order, Map.of(), List.of(offer));

        assertTrue(repriced.pricePerKg() > offer.retailPricePerKg());
        assertTrue(repriced.pricePerKg() > order.pricePerKg(),
                "unmet purchase demand should lift price above the supplier's cost floor");
    }

    @Test void fixedFacilityCostsAreAllocatedByTheShareOfInstalledCapacityQuoted() {
        assertEquals(.0003, FacilitySupplyPricing.fixedCostShare(3, 10_000), 1e-12);
        assertEquals(.5, FacilitySupplyPricing.fixedCostShare(5, 10), 1e-12);
        assertEquals(1, FacilitySupplyPricing.fixedCostShare(12, 10), 1e-12);
        assertEquals(0, FacilitySupplyPricing.fixedCostShare(3, 0), 1e-12);
    }

    @Test void plantsOwnedByOneBusinessPoolCostsBeforeQuotingTheirElectricity() throws Exception {
        var state = world(); var generator = state.industrialFacilities().getLast();
        var second = new IndustrialFacility("small-plant", generator.planetId(), generator.applicationId(), generator.ownerEntityId(),
                generator.ownershipType(), generator.tier(), generator.allocatedWorkers(), generator.workerProfessionId(), false, 0, generator.productionEquipment());
        state = state.toBuilder().industrialFacilities(List.of(generator, second)).build();
        var accounts = List.of(new IndustryAccount(generator.id(), Map.of(), Map.of(), Map.of(), 100, 1000, 0, 0, 100000, 0).withPaidWorkers(100),
                new IndustryAccount(second.id(), Map.of(), Map.of(), Map.of(), 0, 1000, 0, 0, 1, 0).withPaidWorkers(1));
        var balance = new PowerProcessor.DayResult(List.of(new PowerGridState("site", 100001.0 / 24, 100001.0 / 24, 0, 0, 0, false)), Map.of());
        double reserve = 2 * FacilitySupplyPricing.capital(state, state.commercialHubs().getFirst(), generator)
                / SupplyPricingPolicy.current().capitalRecoveryDays();
        double materialMaintenance = com.spaceconquest.engine.industry.FacilityMaintenancePolicy
                .dailyMaterialCostCredits(state, generator, state.commercialHubs().getFirst());
        double serviceCosts = factoryServiceCost(generator, accounts.getFirst().paidWorkers())
                + factoryServiceCost(second, accounts.getLast().paidWorkers());
        double costs = 2100 + 2 * (FacilitySupplyPricing.declaredMaintenance(generator) + materialMaintenance)
                + serviceCosts;
        double expected = SupplyPricingPolicy.current().costCoveringReceipts(costs, reserve, .25) / 100001;
        assertEquals(expected, GridSupplyPricing.tariffs(state, accounts, balance).get("site"), 5e-6);
        var idlePlant = new IndustryAccount(second.id(), Map.of(), Map.of(), Map.of(), 0, 1000, 0, 0, 0, 0);
        var idleBalance = new PowerProcessor.DayResult(List.of(new PowerGridState("site", 100000.0 / 24, 100000.0 / 24, 0, 0, 0, false)), Map.of());
        double idleServiceCosts = factoryServiceCost(generator, accounts.getFirst().paidWorkers());
        double idleCosts = 2100 + 2 * (FacilitySupplyPricing.declaredMaintenance(generator) + materialMaintenance)
                + idleServiceCosts;
        assertEquals(SupplyPricingPolicy.current().costCoveringReceipts(idleCosts, reserve, .25) / 100000,
                GridSupplyPricing.tariffs(state, List.of(accounts.getFirst(), idlePlant), idleBalance).get("site"), 5e-6);
    }

    @Test void targetMarginFormulaAppliesTaxToProfitAndFundsCapitalAfterTax() {
        var policy = SupplyPricingPolicy.current();
        double receipts = policy.targetMarginReceipts(100, 20, .25);
        double tax = (receipts - 100) * .25;
        assertEquals(receipts * policy.investmentTargetNetMargin(), receipts - 100 - tax - 20, 1e-10);
        assertTrue(policy.targetMarginReceipts(100, 20, .4) > receipts);
        assertEquals(Double.POSITIVE_INFINITY, policy.targetMarginReceipts(100, 20, 1));
    }

    @Test void supplierCostFloorCoversCostsAndAfterTaxCapitalWithoutAddingAProfitTarget() {
        var policy = SupplyPricingPolicy.current();
        assertEquals(100 + 20 / .75, policy.costCoveringReceipts(100, 20, .25), 1e-10);
        assertEquals(100, policy.costCoveringReceipts(100, 0, .25), 1e-10);
        assertEquals(Double.POSITIVE_INFINITY, policy.costCoveringReceipts(100, 20, 1));
    }

    @Test void realizedCorporateTaxSettlementPreservesTheQuotedNetMarginAndHonorsExistingLosses() throws Exception {
        var state = world(); var system = state.solarSystems().getFirst(); var p = system.planets().getFirst();
        var inhabited = new Planet(p.id(), p.name(), p.description(), p.mass(), p.gravity(), p.distance(), p.inclination(), p.diameter(),
                p.type(), p.atmosphere(), p.hasLiquidWater(), p.waterLevel(), p.resources(), p.moons(), List.of(new Population("human", Map.of(25, 1L))));
        double receipts = SupplyPricingPolicy.current().targetMarginReceipts(100, 20, .25);
        state = state.toBuilder().turn(365).solarSystems(List.of(new SolarSystem(system.id(), system.name(), system.description(), system.x(), system.y(), system.z(),
                system.sunMass(), system.sunDiameter(), system.sunColor(), List.of(inhabited), system.asteroidBelts())))
                .industryAccounts(List.of(new IndustryAccount("farm", Map.of(), Map.of(), Map.of(), 100, 0, receipts, 0, 0, 0))).build();
        var taxed = new CorporateProfitTaxProcessor().process(state);
        double paid = taxed.accounts().getFirst().paidTaxCredits();
        assertEquals((receipts - 100) * .25, paid, 1e-9);
        assertEquals(receipts * SupplyPricingPolicy.current().investmentTargetNetMargin(), receipts - 100 - paid - 20, 1e-9);
        assertEquals(paid, taxed.collectedByBody().get("site"), 1e-9);
        var sheltered = new CorporateProfitTaxProcessor().process(state.toBuilder().corporateTaxAccounts(
                List.of(new CorporateTaxAccount("corp", 1000, 0, 0, 0, 0))).build());
        assertEquals(0, sheltered.accounts().getFirst().assessedTaxCredits());
    }

    @Test void mixedPrimaryOutputsShareOneCostFloorAndSpeculativeByproductsDoNotReduceIt() throws Exception {
        var state = world(); var hub = state.commercialHubs().getFirst();
        var offers = FacilitySupplyPricing.offers(state, hub, .5);
        assertEquals(Set.of("food_matrix", "harvested_crops"), offers.stream().map(SupplyOffer::materialId).collect(java.util.stream.Collectors.toSet()));
        double receipts = offers.stream().mapToDouble(o -> o.quantityKg() * o.retailPricePerKg() * IndustryMarketProcessor.WHOLESALE_SHARE).sum();
        double operating = offers.stream().mapToDouble(SupplyOffer::operatingCosts).sum();
        double reserve = offers.stream().mapToDouble(SupplyOffer::capitalReserve).sum();
        assertEquals(0, receipts - operating - (receipts - operating) * .25 - reserve, 1e-7);
        var orders = new HashMap<>(hub.activeOrders());
        orders.put("oxygen_gas", new MarketOrder("oxygen_gas", 0, 1e9, MarketProcessor.basePricePerKg("oxygen_gas"), 0));
        orders.put("cultivation_residue", new MarketOrder("cultivation_residue", 0, 1e9, 1e6, 0));
        var changed = hub.withInventory(0, hub.currentStoredWeightKg(), orders);
        assertEquals(offers, FacilitySupplyPricing.offers(state.withCommercialHubs(List.of(changed)), changed, .5));
    }

    @Test void inputPricesCarryUpstreamCostsOnceAndMissingInputsOrFundsRemoveTheOffer() throws Exception {
        var state = world(); var hub = state.commercialHubs().getFirst();
        var firstOffers = FacilitySupplyPricing.offers(state, hub, .5);
        double first = totalReceipts(firstOffers);
        var orders = new HashMap<>(hub.activeOrders()); var co2 = orders.get("carbon_dioxide_gas");
        orders.put(co2.resourceId(), new MarketOrder(co2.resourceId(), co2.supplyKg(), co2.demandKg(), co2.pricePerKg() + 1, 0));
        var changed = hub.withInventory(0, hub.currentStoredWeightKg(), orders);
        var secondOffers = FacilitySupplyPricing.offers(state.withCommercialHubs(List.of(changed)), changed, .5);
        double second = totalReceipts(secondOffers);
        assertTrue(second > first, "higher priced carbon dioxide raises the producer's sales quote");
        assertTrue(totalOperatingCosts(secondOffers) > totalOperatingCosts(firstOffers));
        assertCostCover(firstOffers);
        assertCostCover(secondOffers);
        String inputId = IndustryRecipeCatalog.find("hydroponic_growth_arrays").inputsKg().keySet().iterator().next();
        orders.put(inputId, new MarketOrder(inputId, 0, 100, MarketProcessor.basePricePerKg(inputId), 0));
        changed = hub.withInventory(0, hub.currentStoredWeightKg(), orders);
        assertTrue(FacilitySupplyPricing.offers(state.withCommercialHubs(List.of(changed)), changed, .5).isEmpty());
        var c = state.corporations().getFirst();
        var poor = state.toBuilder().corporations(List.of(new Corporation(c.id(), c.name(), c.empireId(), c.headquartersEntityId(),
                c.marketOrientation(), 0, c.ownedFacilityIds(), c.ownedShipIds(), c.claimedVeinIds()))).build();
        assertTrue(FacilitySupplyPricing.offers(poor, hub, .5).isEmpty());
    }

    @Test void insolventSupplierStillContributesItsServiceAdjustedCostToMarketPriceSignal() throws Exception {
        var funded = world();
        var hub = funded.commercialHubs().getFirst();
        var facility = funded.industrialFacilities().getFirst();
        var corporation = funded.corporations().getFirst();
        var insolvent = funded.toBuilder().corporations(List.of(new Corporation(corporation.id(), corporation.name(),
                corporation.empireId(), corporation.headquartersEntityId(), corporation.marketOrientation(), 0,
                corporation.ownedFacilityIds(), corporation.ownedShipIds(), corporation.claimedVeinIds()))).build();
        var powerBudget = Map.of(facility.id(), 1e12);
        var insolventOffers = FacilitySupplyPricing.offers(insolvent, hub, .5, powerBudget, facility.id(), null);
        var priceSignals = FacilitySupplyPricing.priceSignalOffers(insolvent, hub, .5,
                powerBudget, List.of(facility),
                FacilitySupplyPricing.quoteIndexes(insolvent));
        var fundedOffers = FacilitySupplyPricing.offers(funded, hub, .5, powerBudget, facility.id(), null);

        assertTrue(insolventOffers.isEmpty(), "production offers still require working capital");
        assertFalse(priceSignals.isEmpty(), "cash balance must not erase replacement-cost information");
        assertEquals(fundedOffers, priceSignals,
                "market price discovery should preserve the same recipe, service efficiency and cost calculation");
    }

    @Test void legacySupplierCapacityIncludesTheSurplusServiceEfficiencyBonus() throws Exception {
        var state = world();
        var facility = state.industrialFacilities().getFirst();
        var recipe = IndustryRecipeCatalog.find(facility.applicationId());
        var plan = IndustryRecipeCatalog.planForFacility(state, facility);
        var surplusServices = com.spaceconquest.engine.economy.ServiceDeliveryRecord.empty(facility.planetId())
                .settleAgainstRequirement(0, 0, 0, 0, 0, 0L, 1, 1, 2, 0);
        var surplusState = state.toBuilder().businessLedger(state.businessLedger()
                .withServiceDeliveryRecord(facility.planetId(), surplusServices)).build();
        double withoutServices = facility.allocatedWorkers() * facility.getEffectiveThroughputMultiplier()
                * com.spaceconquest.engine.technology.ApplicationProduction.modifiersForFacility(surplusState, facility)
                .effectMultiplier() * recipe.technologyMultiplier(state, facility.ownerEntityId())
                / recipe.workersPerBatch();
        double serviceFactor = ServiceSectorPolicy.load().efficiencyMultiplier(
                surplusState.businessLedger().serviceCoverageRatio(facility.planetId(), recipe.applicationId()));
        double quotedLegacyBatches = FacilitySupplyPricing.ratedBatches(
                surplusState, facility, plan, recipe, false);

        assertEquals(withoutServices * serviceFactor, quotedLegacyBatches, 1e-9,
                "legacy price quotes must include the service-driven efficiency bonus");
        assertEquals(1.3, serviceFactor, 1e-9);
    }

    @Test void discardedConsumerGoodsResidueIsPricedAsLowCostByproduct() throws Exception {
        var state = world();
        var hub = state.commercialHubs().getFirst();
        var recipe = IndustryRecipeCatalog.find("consumer_goods_refurbishment");
        var facility = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                new IndustrialFacility("refurbisher", "site", recipe.applicationId(), "corp",
                        IndustrialFacility.PRIVATE_CORPORATE, 1, 10, "industrial_worker", false, 0));
        var orders = new HashMap<>(hub.activeOrders());
        recipe.inputsKg().forEach((id, kg) -> orders.put(id,
                new MarketOrder(id, Math.max(100_000, kg * 100), 0, MarketProcessor.basePricePerKg(id), 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, 0, 100_000,
                MarketProcessor.basePricePerKg(id), 0)));
        var suppliedHub = hub.withInventory(0, hub.currentStoredWeightKg()
                + orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders);
        var facilities = new ArrayList<>(state.industrialFacilities());
        facilities.add(facility);
        state = state.toBuilder().industrialFacilities(facilities).commercialHubs(List.of(suppliedHub)).build();

        var offers = FacilitySupplyPricing.offers(state, suppliedHub, .02, Map.of(facility.id(), 1e12),
                List.of(facility), "consumer_goods_refurbishment_residue");
        var residue = offers.stream().filter(offer -> offer.materialId()
                .equals("consumer_goods_refurbishment_residue")).findFirst().orElseThrow();
        var refurbishedGoods = offers.stream().filter(offer -> offer.materialId().equals("consumer_goods"))
                .findFirst().orElseThrow();

        assertEquals(.01, MarketProcessor.basePricePerKg("consumer_goods_refurbishment_residue"), 1e-12);
        assertEquals(.01 / MarketCreditPolicy.WHOLESALE_SHARE, residue.retailPricePerKg(), 1e-12);
        assertEquals(0, residue.operatingCosts());
        assertEquals(0, residue.capitalReserve());
        assertTrue(refurbishedGoods.operatingCosts() > 0,
                "primary refurbished output continues to carry the factory's operating costs");
    }

    @Test void scrapPricesCapAtPureMaterialValueWhileOtherMaterialsStillRespondToScarcity() throws Exception {
        var hub = world().commercialHubs().getFirst();
        var processor = new MarketProcessor();
        var copperScrap = new MarketOrder("copper_scrap", 0, 10_000, 8.0, 0);
        var copperPrice = SupplyMarketPricing.reprice(processor, hub, copperScrap, Map.of(), List.of());
        var aluminumScrap = new MarketOrder("aluminum_scrap", 0, 10_000, 1.8, 0);
        var aluminumPrice = SupplyMarketPricing.reprice(processor, hub, aluminumScrap, Map.of(), List.of());
        var byproduct = new MarketOrder("carbon_dioxide_gas", 0, 10_000, 2.0, 0);
        var byproductPrice = SupplyMarketPricing.reprice(processor, hub, byproduct, Map.of(), List.of());

        assertEquals(CommodityReferencePrices.maximumMarketPricePerKg("copper_scrap"),
                copperPrice.pricePerKg(), 1e-9);
        assertTrue(aluminumPrice.pricePerKg() <= 2.35);
        assertTrue(byproductPrice.pricePerKg() > 2.0,
                "valuable byproducts keep normal scarcity-based pricing");
    }

    @Test void nativeSurfaceWaterPriceUsesDailyFlowInsteadOfWarehouseHorizon() throws Exception {
        var hub = world().commercialHubs().getFirst();
        var processor = new MarketProcessor();
        var water = new MarketOrder("purified_water", 500, 1_000, 0.06, 0);
        var inventoryPrice = SupplyMarketPricing.reprice(processor, hub, water, Map.of(), List.of());
        var flowPrice = SupplyMarketPricing.reprice(processor, hub, water, Map.of(), List.of(), true);

        assertEquals(0.06, inventoryPrice.pricePerKg(), 1e-9,
                "a ten-day inventory signal treats half a day of water as an extreme shortage");
        assertTrue(flowPrice.pricePerKg() < inventoryPrice.pricePerKg(),
                "surface water availability is compared with one day of demand");
    }

    @Test void allScrapUsesRecoverableMaterialValueAsItsPriceCeiling() throws Exception {
        var materials = DataModelLoader.loadMaterials();
        var scrap = materials.stream().filter(material -> material.id().endsWith("_scrap")).toList();
        assertFalse(scrap.isEmpty());
        for (var material : scrap) {
            double ceiling = CommodityReferencePrices.maximumMarketPricePerKg(material.id());
            double recoverable = OrePricing.value(material.id(), OreAssay.standard(material.id()), null);
            assertTrue(Double.isFinite(ceiling) && ceiling >= 0,
                    material.id() + " should have a finite scrap ceiling");
            if (recoverable > 0) assertEquals(recoverable, ceiling, 1e-9,
                    material.id() + " should be capped at its recoverable pure-material value");
        }
        assertEquals(Double.POSITIVE_INFINITY,
                CommodityReferencePrices.maximumMarketPricePerKg("distillers_grains"),
                "valuable process coproducts continue to respond to scarcity");
    }

    @Test void dayFourSbrQuoteShowsItsPriceSignalAgainstCurrentInputAndOutputPrices() {
        var engine = new SpaceConquestEngine(GameStartScenario.PRE_SPACE_FLIGHT, 10, 20261213L);
        for (int day = 0; day < 4; day++) engine.stepTurn();
        var state = engine.getGameState();
        var facility = state.industrialFacilities().stream()
                .filter(item -> "sbr_polymerization".equals(item.applicationId())).findFirst().orElseThrow();
        var hub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility);
        var forecast = GridSupplyPricing.forecast(state);
        var offers = FacilitySupplyPricing.priceSignalOffers(state, hub,
                forecast.tariffs().getOrDefault(facility.planetId(), .02), forecast.priceSignalEnergyKwh(),
                List.of(facility), FacilitySupplyPricing.quoteIndexes(state));
        double fundedEnergy = forecast.productionEnergyKwh().getOrDefault(facility.id(), 0.0);
        double priceSignalEnergy = forecast.priceSignalEnergyKwh().getOrDefault(facility.id(), 0.0);
        assertTrue(fundedEnergy > 0, "the current day-four scenario supplies the running SBR plant");
        assertTrue(priceSignalEnergy >= fundedEnergy,
                "the full-capacity price signal includes funded power and any available expansion load");
        assertFalse(offers.isEmpty(), "surplus grid power should preserve a cost signal for the underfunded plant");
        System.out.println("SBR day 4 price diagnostic energy="
                + forecast.productionEnergyKwh().getOrDefault(facility.id(), 0.0) + " grids="
                + state.powerGrids().stream().filter(grid -> facility.planetId().equals(grid.entityId())).toList()
                + " priceSignalEnergy=" + forecast.priceSignalEnergyKwh().get(facility.id())
                + " market="
                + hub.activeOrders().get("synthetic_rubber").pricePerKg() + " cash="
                + FacilitySupplyPricing.cash(state, facility) + " quotes=" + offers);
    }

    @Test void anActivePowerLimitedFactoryRestoresDemandBackedLoadInTheNextGridForecast() throws Exception {
        var state = world();
        var facility = state.industrialFacilities().stream().filter(item -> "farm".equals(item.id()))
                .findFirst().orElseThrow();
        var demandBacked = FactoryStaffing.forAvailableWork(state, facility, Double.POSITIVE_INFINITY);
        assertTrue(demandBacked.allocatedWorkers() > 1);
        var previous = new BusinessOperatingPlan.Decision(1, true, "order-backed capacity", 100, 100,
                List.of(new ProductionConstraints.Constraint("Electricity", "kWh", 1000, 100)));
        var constrained = state.toBuilder().businessLedger(state.businessLedger()
                .withDecisions(Map.of(facility.id(), previous))).build();

        var forecast = GridSupplyPricing.forecast(constrained);

        double restoredEnergy = forecast.productionEnergyKwh().getOrDefault(facility.id(), 0.0);
        assertTrue(restoredEnergy > ProductionWork.quote(constrained, facility, 1).energyKwh(),
                "the grid should forecast enough demand-backed load to let a power-limited line recover");
    }

    @Test void spareGridPowerIsNotReservedForProductionWithNoMarketDemand() throws Exception {
        var state = com.spaceconquest.engine.economy.BusinessTestWorld.create("hydroponic_growth_arrays");
        var producer = state.industrialFacilities().stream()
                .filter(facility -> "producer".equals(facility.id())).findFirst().orElseThrow();
        var facilities = state.industrialFacilities().stream().map(facility -> facility.id().equals(producer.id())
                ? new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(), facility.ownerEntityId(),
                        facility.ownershipType(), facility.tier(), facility.allocatedWorkers(), facility.workerProfessionId(),
                        facility.isUndergoingExpansion(), facility.expansionProgress(), facility.productionEquipment())
                : facility).toList();
        var corporations = state.corporations().stream().map(corporation -> corporation.id().equals("producer-owner")
                ? new Corporation(corporation.id(), corporation.name(), corporation.empireId(),
                        corporation.headquartersEntityId(), corporation.marketOrientation(), 0,
                        corporation.ownedFacilityIds(), corporation.ownedShipIds(), corporation.claimedVeinIds())
                : corporation).toList();
        var hub = state.commercialHubs().getFirst();
        var orders = new HashMap<>(hub.activeOrders());
        IndustryRecipeCatalog.find(producer.applicationId()).outputsKg().keySet().forEach(material ->
                orders.put(material, new MarketOrder(material, 1_000_000_000, 0,
                        MarketProcessor.basePricePerKg(material), 0)));
        hub = hub.withInventory(state.turn(), orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders);
        var stocked = state.toBuilder().industrialFacilities(facilities).corporations(corporations)
                .commercialHubs(List.of(hub)).build();

        var forecast = GridSupplyPricing.forecast(stocked);

        assertTrue(forecast.tariffs().containsKey(producer.planetId()), "the fixture must expose its local grid");
        assertEquals(forecast.productionEnergyKwh().getOrDefault(producer.id(), 0.0),
                forecast.priceSignalEnergyKwh().getOrDefault(producer.id(), 0.0), 1e-6,
                "unused grid capacity must not be held by a producer whose market outputs already exceed target");
    }

    @Test void heldFacilityInputsKeepProductionQuotesAvailableWhenMarketStocksRunOut() throws Exception {
        var market = Map.of("feed", new MaterialGradePolicy.MarketStock(0, 2));
        var held = Map.of("feed", 12.0);
        var requirements = Map.of("feed", 1.0);
        var unavailable = MaterialGradePolicy.planMarketInputs(requirements, 12, market,
                MaterialGradePolicy.catalog());
        var accessible = MaterialGradePolicy.includeHeldStock(market, held, (id, quantity) -> 2);
        var supplied = MaterialGradePolicy.planMarketInputs(requirements, 12, accessible,
                MaterialGradePolicy.catalog());

        assertEquals(0, unavailable.batches());
        assertEquals(12, supplied.batches());
        assertEquals(24, supplied.costCredits());
    }

    @Test void scarceFoodCanExceedTheOldCapWhileQuotesNeverCreateStockCashOrGuaranteedSales() throws Exception {
        var state = world(); var hubs = new MarketProcessor().updateCommercialHubs(state, state.commercialHubs());
        assertTrue(hubs.getFirst().activeOrders().get("food_matrix").pricePerKg() > 8);
        assertEquals(0, hubs.getFirst().activeOrders().get("food_matrix").supplyKg());
        assertEquals(1e7, state.marketAccounts().getFirst().unsettledSalesCredits());
        var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
        orders.put("food_matrix", new MarketOrder("food_matrix", 1e6, 100, 4, 0));
        var abundant = state.withCommercialHubs(List.of(hub.withInventory(0, hub.currentStoredWeightKg() + 1e6, orders)));
        assertTrue(new MarketProcessor().updateCommercialHubs(abundant, abundant.commercialHubs()).getFirst()
                .activeOrders().get("food_matrix").pricePerKg() < 4);
        assertTrue(state.industryAccounts().stream().allMatch(a -> a.soldKg().isEmpty()));
    }

    @Test void anInstalledFarmWithoutAvailableGridEnergyCannotAdvertiseProduction() throws Exception {
        var state = world(); var farm = state.industrialFacilities().getFirst();
        var unpowered = state.toBuilder().industrialFacilities(List.of(farm)).build();
        assertTrue(FacilitySupplyPricing.offers(unpowered, unpowered.commercialHubs().getFirst(), .02).isEmpty());
        assertEquals(0, unpowered.commercialHubs().getFirst().activeOrders().get("food_matrix").supplyKg());
    }

    @Test void dynamicGridTariffQuotesCoverProviderCostsTaxCapitalAndMaterialMaintenance() throws Exception {
        var state = world(); var f = state.industrialFacilities().getFirst();
        var generator = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("generator", "site", "nuclear_power_app", "corp", "PRIVATE_CORPORATE", 1, 100, "technician", false, 0));
        state = state.toBuilder().industrialFacilities(List.of(f, generator)).build();
        var workers = Map.of(f.id(), 4, generator.id(), 100); var wages = Map.of(f.id(), 40.0, generator.id(), 2500.0);
        var power = new PowerGenerationProcessor().process(state, workers, wages);
        var ready = state.toBuilder().corporations(power.corporations()).commercialHubs(power.hubs()).marketAccounts(power.marketAccounts())
                .industryAccounts(power.industryAccounts()).build();
        var balance = new PowerProcessor().balanceDay(ready, power.generationKw(), workers);
        var tariffs = GridSupplyPricing.tariffs(ready, power.accounts(), balance);
        assertTrue(tariffs.get("site") > 0);
        var billing = new PowerBillingProcessor().process(ready, balance, power.accounts(), workers);
        double generatedKwh = power.accounts().stream().mapToDouble(IndustryAccount::generatedKwh).sum();
        double soldKwh = Math.min(generatedKwh, balance.grids().getFirst().totalDemandKw() * 24);
        double quotedReceipts = tariffs.get("site") * soldKwh;
        double materialMaintenance = com.spaceconquest.engine.industry.FacilityMaintenancePolicy
                .dailyMaterialCostCredits(ready, generator, ready.commercialHubs().getFirst());
        double cost = power.accounts().getFirst().inputCostsCredits() + 2500
                + FacilitySupplyPricing.declaredMaintenance(generator) + materialMaintenance
                + factoryServiceCost(generator, power.accounts().getFirst().paidWorkers());
        double reserves = FacilitySupplyPricing.capital(ready, ready.commercialHubs().getFirst(), generator) / SupplyPricingPolicy.current().capitalRecoveryDays();
        assertEquals(0, quotedReceipts - cost - .25 * (quotedReceipts - cost) - reserves, 1e-6);
        assertTrue(billing.productionEnergy().get("farm").pricedKwh() > 0);
    }

    @Test void electricityTariffAddsDataDefinedPremiumAsGridShortageGrows() {
        var policy = com.spaceconquest.engine.industry.ElectricityPricingPolicy.current();
        assertEquals(1.0, policy.scarcityMultiplier(100, 100));
        assertTrue(policy.scarcityMultiplier(100, 50) > 1.0);
        assertEquals(1 + policy.shortagePremiumAtFullDeficit(), policy.scarcityMultiplier(100, 0));
        assertEquals(10 + 20 * policy.dailyTariffAdjustmentFraction(), policy.adjustTariff(10, 30));
        var prior = new com.spaceconquest.engine.industry.PowerGridState("site", 0, 0, 0, 0, 0,
                false, 0, false, false, 10);
        var state = GameState.builder().powerGrids(List.of(prior)).build();
        var quote = GridSupplyPricing.tariffs(state, List.of(),
                new com.spaceconquest.engine.industry.PowerProcessor.DayResult(List.of(prior), Map.of()));
        assertEquals(10 * (1 - policy.dailyTariffAdjustmentFraction()), quote.get("site"));
        var settled = new com.spaceconquest.engine.industry.PowerBillingProcessor().process(
                state, new com.spaceconquest.engine.industry.PowerProcessor.DayResult(List.of(prior), Map.of()),
                List.of(), Map.of(), quote);
        assertEquals(quote.get("site"), settled.grids().getFirst().electricityTariffCreditsPerKwh());
        assertEquals(0.0, com.spaceconquest.engine.industry.GridSupplyPricing.price(
                GameState.builder().build(), "no-grid"));
    }

    @Test void electricityScarcityPremiumFallsWhenTheSameGenerationMovesFromDeficitToSurplus() throws Exception {
        var state = world();
        var farm = state.industrialFacilities().getFirst();
        var generator = state.industrialFacilities().stream()
                .filter(facility -> facility.id().equals("generator")).findFirst().orElseThrow();
        var workers = Map.of(farm.id(), 4, generator.id(), 100);
        var wages = Map.of(farm.id(), 40.0, generator.id(), 2500.0);
        var power = new com.spaceconquest.engine.industry.PowerGenerationProcessor()
                .process(state, workers, wages);
        double generationKw = power.generationKw().get("site");
        assertTrue(generationKw > 0);
        var noPriorTariff = state.toBuilder().powerGrids(List.of()).build();
        var deficit = new com.spaceconquest.engine.industry.PowerGridState("site", generationKw,
                generationKw * 1.5, -generationKw * .5, 0, 0, true);
        var surplus = new com.spaceconquest.engine.industry.PowerGridState("site", generationKw,
                generationKw * .5, generationKw * .5, 0, 0, false);
        var shortageQuote = com.spaceconquest.engine.industry.GridSupplyPricing.tariffs(noPriorTariff,
                power.accounts(), new com.spaceconquest.engine.industry.PowerProcessor.DayResult(List.of(deficit), Map.of()));
        var surplusQuote = com.spaceconquest.engine.industry.GridSupplyPricing.tariffs(noPriorTariff,
                power.accounts(), new com.spaceconquest.engine.industry.PowerProcessor.DayResult(List.of(surplus), Map.of()));
        assertTrue(shortageQuote.get("site") > surplusQuote.get("site"),
                () -> "Expected tariff to fall when the same supplier moves from deficit to surplus: "
                        + shortageQuote + " versus " + surplusQuote);
    }

    private double totalReceipts(List<SupplyOffer> offers) { return offers.stream().mapToDouble(o -> o.quantityKg() * o.retailPricePerKg() * .8).sum(); }
    private double totalOperatingCosts(List<SupplyOffer> offers) {
        return offers.stream().mapToDouble(SupplyOffer::operatingCosts).sum();
    }
    private void assertCostCover(List<SupplyOffer> offers) {
        for (var offer : offers) {
            if (offer.operatingCosts() == 0 && offer.capitalReserve() == 0) continue;
            double receipts = offer.quantityKg() * offer.retailPricePerKg() * IndustryMarketProcessor.WHOLESALE_SHARE;
            double net = receipts - offer.operatingCosts()
                    - (receipts - offer.operatingCosts()) * offer.profitTaxRate() - offer.capitalReserve();
            assertEquals(0, net, 1e-7,
                    offer.materialId() + " should cover operating costs, tax and replacement reserve");
        }
    }
    private double factoryServiceCost(IndustrialFacility facility, double paidWorkers) {
        var categories = ServiceCategoryPolicy.load();
        return FactoryServicePurchasePolicy.baselineCostCredits(categories, facility.applicationId(), paidWorkers);
    }
    private GameState world() throws Exception {
        var known = new ArrayList<String>(); DataModelLoader.loadTechnologies().forEach(t -> { known.add(t.id()); t.applications().forEach(a -> known.add(a.id())); });
        var empire = new Empire("owner", "Owner", "human", "Individualist", 1e8, .25, List.of("sol"), List.of(), Map.of(), known, List.of());
        var corporation = new Corporation("corp", "Grower", "owner", "site", "AGRICULTURE", 1e8, List.of("farm"), List.of(), List.of());
        var planet = new Planet("site", "Dry site", "", 5.97e24, 9.81, SolarRadiation.AU_KM, 0, 12742, "barren", "none", false, 0, List.of(), List.of(), List.of());
        var recipe = IndustryRecipeCatalog.find("hydroponic_growth_arrays"); var orders = new HashMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg * 20, 100, MarketProcessor.basePricePerKg(id), 0)));
        orders.put("refined_uranium", new MarketOrder("refined_uranium", 10000, 0, 100, 0));
        orders.put("food_matrix", new MarketOrder("food_matrix", 0, 100, 4, 0));
        orders.put("harvested_crops", new MarketOrder("harvested_crops", 0, 100, 2, 0));
        var hub = new CommercialHub("hub", "site", 0, 1e8, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders);
        var facility = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("farm", "site", recipe.applicationId(), "corp", "PRIVATE_CORPORATE", 1, 4, "farmer", false, 0));
        return GameState.builder().solarSystems(List.of(new SolarSystem("sol", "Sol", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG, 1392700,
                        "yellow", List.of(planet), List.of()))).empires(List.of(empire)).corporations(List.of(corporation))
                .industrialFacilities(List.of(facility, com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("generator", "site", "nuclear_power_app", "corp", "PRIVATE_CORPORATE", 1, 100, "technician", false, 0))))
                .commercialHubs(List.of(hub)).marketAccounts(List.of(new MarketAccount("hub", 1e7))).build();
    }
}
