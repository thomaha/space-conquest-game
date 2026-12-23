package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.*;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FactoryStaffingTest {
    @Test void industrialCoProductsDoNotSetPrimaryProductionDemand() {
        assertByproduct("magnesium_dolomite_calcination", "carbon_dioxide_gas");
        assertByproduct("magnesium_lime_calcination", "carbon_dioxide_gas");
        assertByproduct("magnesium_refining", "carbon_dioxide_gas");
        assertByproduct("magnesium_refining", "kiln_water_vapor");
        assertByproduct("magnesium_refining", "magnesium_refining_residue");
        assertByproduct("coke_production", "anode_pitch");
        assertByproduct("zinc_ore_roasting", "sulfur_dioxide_gas");
        assertByproduct("zinc_refining", "oxygen_gas");
        assertByproduct("petrochemical_steam_cracking", "benzene");
        assertByproduct("petrochemical_steam_cracking", "hydrogen_gas");
        assertByproduct("thermal_carbon_black", "hydrogen_gas");
        assertByproduct("ndfeb_magnet_manufacturing", "sorted_ndfeb_scrap");
        assertByproduct("dysprosium_calcium_reduction", "fluorite");
        assertByproduct("dysprosium_calcium_reduction", "dysprosium_calcium_reduction_residue");
        assertByproduct("magnet_boron_reduction", "alumina");
        assertByproduct("magnet_boron_reduction", "magnet_boron_reduction_residue");
        assertByproduct("neodymium_separation", "carbon_dioxide_gas");
        assertByproduct("neodymium_separation", "neodymium_separation_residue");
        assertByproduct("praseodymium_electrolysis", "carbon_dioxide_gas");
        assertByproduct("praseodymium_electrolysis", "praseodymium_electrolysis_residue");
        assertByproduct("silver_base_metal_co_recovery", "precious_process_water");
        assertByproduct("silver_base_metal_co_recovery", "silver_base_metal_co_recovery_residue");
        assertByproduct("silver_parkes_recovery", "silver_parkes_recovery_residue");
    }

    private static void assertByproduct(String applicationId, String materialId) {
        var recipe = IndustryRecipeCatalog.find(applicationId);
        assertTrue(recipe.outputsKg().containsKey(materialId));
        assertTrue(recipe.infrastructure().byproductMaterialIds().contains(materialId));
        assertFalse(recipe.primaryOutputMaterials().contains(materialId));
    }

    @Test void multiOutputProductionUsesTheTightestPrimaryOutputDemand() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var facility = state.industrialFacilities().stream()
                .filter(value -> value.applicationId().equals("petrochemical_steam_cracking"))
                .findFirst().orElseThrow();
        var recipe = IndustryRecipeCatalog.forFacility(state, facility);
        var hub = FacilityMarketAccess.hub(state, facility);
        var orders = new TreeMap<>(hub.activeOrders());
        int demandMultiplier = 1;
        for (var output : recipe.outputsKg().entrySet()) {
            var order = orders.get(output.getKey());
            double price = order == null
                    ? com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(output.getKey())
                    : order.pricePerKg();
            double shortcoming = order == null ? 0 : order.shortcomingScore();
            if (recipe.infrastructure().byproductMaterialIds().contains(output.getKey())) {
                orders.put(output.getKey(), new MarketOrder(output.getKey(), 1e15, 0,
                        price, shortcoming));
            } else {
                orders.put(output.getKey(), new MarketOrder(output.getKey(), 0,
                        output.getValue() * demandMultiplier++, price, shortcoming));
            }
        }
        var constrainedHub = hub.withInventory(state.turn(), 0, orders);
        state = state.withCommercialHubs(state.commercialHubs().stream()
                .map(value -> value.id().equals(hub.id()) ? constrainedHub : value).toList());
        assertEquals(1.0, FactoryStaffing.replenishmentBatches(state, facility, recipe, constrainedHub), 1e-9);
    }

    @Test void thermalCarbonBlackHydrogenDemandDoesNotThrottleCarbonBlackProduction() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var facility = state.industrialFacilities().stream()
                .filter(value -> value.applicationId().equals("thermal_carbon_black"))
                .findFirst().orElseThrow();
        var recipe = IndustryRecipeCatalog.forFacility(state, facility);
        var hub = FacilityMarketAccess.hub(state, facility);
        var orders = new TreeMap<>(hub.activeOrders());
        orders.put("carbon_black", new MarketOrder("carbon_black", 0, 30_000, 1, 0));
        orders.put("hydrogen_gas", new MarketOrder("hydrogen_gas", 0, 1, 1, 0));
        var constrainedHub = hub.withInventory(state.turn(), 0, orders);

        assertEquals(1.0, FactoryStaffing.replenishmentBatches(state, facility, recipe, constrainedHub), 1e-9);
    }

    @Test void magnetScrapDemandDoesNotThrottleMagnetProduction() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var facility = state.industrialFacilities().stream()
                .filter(value -> value.applicationId().equals("ndfeb_magnet_manufacturing"))
                .findFirst().orElseThrow();
        var recipe = IndustryRecipeCatalog.forFacility(state, facility);
        var hub = FacilityMarketAccess.hub(state, facility);
        var orders = new TreeMap<>(hub.activeOrders());
        double magnetBatch = recipe.outputsKg().get("ndfeb_magnets");
        orders.put("ndfeb_magnets", new MarketOrder("ndfeb_magnets", 0, magnetBatch, 1, 0));
        orders.put("sorted_ndfeb_scrap", new MarketOrder("sorted_ndfeb_scrap", 0, 1, 1, 0));
        var constrainedHub = hub.withInventory(state.turn(), 0, orders);

        assertEquals(1.0, FactoryStaffing.replenishmentBatches(state, facility, recipe, constrainedHub), 1e-9);
    }

    @Test void productionDoesNotDoubleCountMarketStockRefillDemand() {
        assertEquals(1000, FactoryStaffing.demandResponsiveOutputKg(1000, 30_000, 30_000), 1e-9);
        assertEquals(30_000.0 / 30_500 * 1000,
                FactoryStaffing.demandResponsiveOutputKg(1000, 30_000, 30_500), 1e-9);
        assertEquals(1000, FactoryStaffing.demandResponsiveOutputKg(1000, 30_000, 15_000), 1e-9);
        assertEquals(1000, FactoryStaffing.demandResponsiveOutputKg(1000, 30_000, 0), 1e-9);
        double stockRefill = 30_000.0 / com.spaceconquest.engine.market.MarketStockpilePolicy.refillHorizonDays();
        assertEquals(stockRefill, FactoryStaffing.demandResponsiveOutputKg(0, 30_000, 0), 1e-9);
        assertEquals(0, FactoryStaffing.demandResponsiveOutputKg(0, 30_000, 30_000), 1e-9);
    }

    @Test void nativeSurfaceWaterPlantsKeepServingDailyFlowWithOpeningInventory() throws Exception {
        var state = com.spaceconquest.engine.economy.BusinessTestWorld.create("industrial_surface_water_treatment");
        var facility = state.industrialFacilities().stream()
                .filter(value -> value.applicationId().equals("industrial_surface_water_treatment"))
                .findFirst().orElseThrow();
        var recipe = IndustryRecipeCatalog.find(facility.applicationId());
        var hub = state.commercialHubs().getFirst();
        var orders = new TreeMap<>(hub.activeOrders());
        orders.put("purified_water", new MarketOrder("purified_water", 2_000_000, 1_000_000, 1, 0));
        var stockedHub = hub.withInventory(state.turn(), 2_000_000, orders);
        state = state.withCommercialHubs(List.of(stockedHub));

        assertEquals(0.1, FactoryStaffing.replenishmentBatches(state, facility, recipe, stockedHub), 1e-9);
        assertTrue(FactoryStaffing.forAvailableWork(state, facility, 1e9).allocatedWorkers() > 0);

        orders.put("purified_water", new MarketOrder("purified_water", 0, 1_000_000, 1, 0));
        var depletedHub = hub.withInventory(state.turn(), 0, orders);
        assertEquals(0.1, FactoryStaffing.replenishmentBatches(state, facility, recipe, depletedHub), 1e-9);
    }

    @Test void farmingReplenishmentIncludesCropLeadAndMarketRefillHorizons() throws Exception {
        var recipe = IndustryRecipeCatalog.find("industrial_soil_cultivation");
        double horizon = com.spaceconquest.engine.market.MarketStockpilePolicy.refillHorizonDays()
                + recipe.farming().growingDays();
        assertEquals(horizon,
                FactoryStaffing.replenishmentHorizonDays(recipe));

        var state = com.spaceconquest.engine.economy.BusinessTestWorld.create("managed_pasture_forage");
        var facility = state.industrialFacilities().stream()
                .filter(value -> value.applicationId().equals("managed_pasture_forage")).findFirst().orElseThrow();
        var hub = FacilityMarketAccess.hub(state, facility);
        var order = hub.activeOrders().get("pasture_forage");
        assertEquals(com.spaceconquest.engine.market.MarketStockpilePolicy.targetStockKg(order, horizon),
                FactoryStaffing.replenishmentTargetKg(hub, IndustryRecipeCatalog.find(facility.applicationId()),
                        "pasture_forage"), 1e-9);

        var explicitTarget = hub.withStockTargets(Map.of("pasture_forage",
                new com.spaceconquest.engine.market.HubStockTarget(500, 1000, false)));
        assertEquals(1000 + order.demandKg() * recipe.farming().growingDays(),
                FactoryStaffing.replenishmentTargetKg(explicitTarget,
                        IndustryRecipeCatalog.find(facility.applicationId()), "pasture_forage"), 1e-9);
    }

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
                FactoryStaffing.replenishmentTargetKg(hub, recipe, "food_matrix"), 0,
                staple.pricePerKg(), staple.shortcomingScore()));
        orders.put("agricultural_biomass", new MarketOrder("agricultural_biomass", 0,
                biomass.demandKg(), biomass.pricePerKg(), biomass.shortcomingScore()));
        var adjustedHub = hub.withInventory(state.turn(), hub.currentStoredWeightKg(), orders);
        state = state.withCommercialHubs(state.commercialHubs().stream()
                .map(candidate -> candidate.id().equals(hub.id()) ? adjustedHub : candidate).toList());
        assertEquals(0, FactoryStaffing.replenishmentBatches(state, facility, recipe, adjustedHub));

        orders.put("agricultural_biomass", new MarketOrder("agricultural_biomass", 0,
                biomass.demandKg(), staple.pricePerKg() * 2, biomass.shortcomingScore()));
        var higherUnitPriceLowValue = adjustedHub.withInventory(state.turn(), adjustedHub.currentStoredWeightKg(), orders);
        assertEquals(0, FactoryStaffing.replenishmentBatches(state, facility, recipe, higherUnitPriceLowValue),
                "A smaller byproduct should not drive the whole process on unit price alone");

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

    @Test void bufferedFactoryInputsSupportStaffingAfterMarketStockRunsOut() throws Exception {
        var state = world();
        var facility = state.industrialFacilities().getFirst();
        var recipe = IndustryRecipeCatalog.find(facility.applicationId());
        var hub = state.commercialHubs().getFirst();
        var orders = new TreeMap<>(hub.activeOrders());
        recipe.inputsKg().keySet().forEach(orders::remove);
        var emptyMarket = hub.withInventory(0, 0, orders);
        var withoutBuffer = state.withCommercialHubs(List.of(emptyMarket));
        assertEquals(0, FactoryStaffing.forAvailableWork(withoutBuffer, facility, 1e9).allocatedWorkers());
        state = withoutBuffer.withIndustryAccounts(List.of(IndustryAccount.empty(facility.id())
                .withOperatingCash(1e6).withInputStockKg(recipe.inputsKg())));

        assertTrue(FactoryStaffing.forAvailableWork(state, facility, 1e9).allocatedWorkers() > 0);
    }

    @Test void stockedPublicCommodityPlantScalesPayrollWithDailyDemand() throws Exception {
        var state = world(); var old = state.industrialFacilities().getFirst();
        var factory = new IndustrialFacility(old.id(), old.planetId(), old.applicationId(), "owner", IndustrialFacility.PUBLIC_STATE,
                old.tier(), old.allocatedWorkers(), old.workerProfessionId(), false, 0, old.productionEquipment());
        var hub = state.commercialHubs().getFirst(); var orders = new TreeMap<>(hub.activeOrders());
        orders.put("consumer_goods", new MarketOrder("consumer_goods", 30000, 1000, 100, 0));
        state = state.toBuilder().industrialFacilities(List.of(factory))
                .industryAccounts(List.of(IndustryAccount.empty(factory.id()).withOperatingCash(1e6)))
                .commercialHubs(List.of(hub.withInventory(0, 31000, orders))).build();
        var power = new GridSupplyPricing.Forecast(Map.of("earth", .02), Map.of(factory.id(), 60000.0));
        var steady = BusinessOperatingPlan.prepare(state, power);
        assertEquals(10, steady.businessLedger().operatingDecisions().get(factory.id()).requestedWorkers());
        var payroll = new HouseholdEconomyProcessor().process(steady, DataModelLoader.loadRaces());
        assertEquals(10, payroll.paidWorkersByFacility().getOrDefault(factory.id(), 0));
        assertTrue(payroll.industryAccounts().getFirst().operatingCashCredits() < 1e6);
        orders.put("consumer_goods", new MarketOrder("consumer_goods", 29000, 1000, 100, 0));
        var depleted = state.withCommercialHubs(List.of(hub.withInventory(0, 30000, orders)));
        assertEquals(10, FactoryStaffing.forAvailableWork(depleted, factory, 60000).allocatedWorkers());
        assertEquals(1000, factory.allocatedWorkers());
        var held = IndustryAccount.empty(factory.id()).withOperatingCash(1e6)
                .withPendingProduction(List.of(new PendingProduction(factory.applicationId(), 5, 1, Map.of("consumer_goods", 1000.0), null)));
        assertTrue(FactoryStaffing.forAvailableWork(depleted.withIndustryAccounts(List.of(held)), factory, 60000)
                .allocatedWorkers() < factory.allocatedWorkers());
    }

    @Test void infrastructureFundedPublicFactoriesStillScaleStaffToDemandAndAvailableInputs() throws Exception {
        var state = com.spaceconquest.engine.economy.BusinessTestWorld.create("machinery_manufacturing");
        var original = state.industrialFacilities().stream()
                .filter(value -> value.applicationId().equals("machinery_manufacturing")).findFirst().orElseThrow();
        var factory = new IndustrialFacility(original.id(), original.planetId(), original.applicationId(), "owner",
                IndustrialFacility.PUBLIC_STATE, original.tier(), original.allocatedWorkers(), original.workerProfessionId(),
                false, 0, original.productionEquipment());
        var hub = state.commercialHubs().getFirst();
        var orders = new TreeMap<>(hub.activeOrders());
        var output = orders.get("machinery");
        orders.put("machinery", new MarketOrder("machinery", 0, 100, output.pricePerKg(), 0));
        double stock = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        hub = hub.withInventory(state.turn(), stock, orders);
        state = state.toBuilder().industrialFacilities(List.of(factory))
                .industryAccounts(List.of(IndustryAccount.empty(factory.id()).withOperatingCash(1e9)))
                .commercialHubs(List.of(hub)).build();
        var forecast = new GridSupplyPricing.Forecast(Map.of("site", .02), Map.of(factory.id(), 1e9));

        var demandPlan = BusinessOperatingPlan.prepare(state, forecast).businessLedger()
                .operatingDecisions().get(factory.id());
        assertTrue(demandPlan.requestedWorkers() > 0);
        assertTrue(demandPlan.requestedWorkers() < factory.allocatedWorkers());

        orders.put("polypropylene", new MarketOrder("polypropylene", 0, 0,
                orders.get("polypropylene").pricePerKg(), 0));
        stock = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        var noPolypropylene = state.withCommercialHubs(List.of(hub.withInventory(state.turn(), stock, orders)));
        var blockedPlan = BusinessOperatingPlan.prepare(noPolypropylene, forecast).businessLedger()
                .operatingDecisions().get(factory.id());
        assertEquals(0, blockedPlan.requestedWorkers());
    }

    @Test void publicFactoryCanPlanWorkersAgainstGridSurplusBeforeItIsActuallyDispatched() throws Exception {
        var state = world(); var original = state.industrialFacilities().getFirst();
        var factory = new IndustrialFacility(original.id(), original.planetId(), original.applicationId(), "owner",
                IndustrialFacility.PUBLIC_STATE, original.tier(), original.allocatedWorkers(), original.workerProfessionId(),
                false, 0, original.productionEquipment());
        var hub = state.commercialHubs().getFirst();
        state = state.toBuilder().industrialFacilities(List.of(factory))
                .industryAccounts(List.of(IndustryAccount.empty(factory.id()).withOperatingCash(1e9)))
                .commercialHubs(List.of(hub)).build();
        var forecast = new GridSupplyPricing.Forecast(Map.of("site", .02), Map.of(factory.id(), 0.0),
                Map.of(factory.id(), 60_000.0));

        var decision = BusinessOperatingPlan.prepare(state, forecast).businessLedger()
                .operatingDecisions().get(factory.id());

        assertNotNull(decision);
        assertTrue(decision.requestedWorkers() > 0,
                "surplus grid capacity must allow an idle production line to request enough workers to use it");
    }

    @Test void operatingPlanAndSupplyQuoteUseTheSameSmallCrewAndAllocateInstalledCapital() throws Exception {
        var state = world(); var facility = state.industrialFacilities().getFirst(); var hub = state.commercialHubs().getFirst();
        var power = new GridSupplyPricing.Forecast(Map.of("earth", .02), Map.of("factory", 60000.0));
        var planned = BusinessOperatingPlan.prepare(state, power);
        var decision = planned.businessLedger().operatingDecisions().get(facility.id());
        assertTrue(decision.operate()); assertEquals(10, decision.requestedWorkers());
        var offer = com.spaceconquest.engine.market.FacilitySupplyPricing.offers(state, hub, .02,
                Map.of("factory", 60000.0)).getFirst();
        assertTrue(offer.operatingCosts() > 10 * Profession.getBaseWageForProfession("industrial_worker") + 80);
        double fullCapitalReserve = com.spaceconquest.engine.market.FacilitySupplyPricing.capital(state, hub, facility)
                / com.spaceconquest.engine.market.SupplyPricingPolicy.current().capitalRecoveryDays();
        double quotedBatches = offer.quantityKg()
                / IndustryRecipeCatalog.find(facility.applicationId()).outputsKg().get(offer.materialId());
        double installedBatches = ProductionWork.quote(state, facility, facility.allocatedWorkers()).batchesPerDay();
        double capitalShare = Math.clamp(quotedBatches / installedBatches, 0, 1);
        assertEquals(fullCapitalReserve * capitalShare, offer.capitalReserve(), 1e-7);
        var payroll = new HouseholdEconomyProcessor().process(planned, DataModelLoader.loadRaces());
        assertEquals(10, payroll.paidWorkersByFacility().get(facility.id()));
        assertEquals(10 * Profession.getBaseWageForProfession("industrial_worker"), payroll.wagesByFacility().get(facility.id()), 1e-8);
        assertEquals(state.corporations().getFirst().liquidCapitalReserves() - payroll.wagesByFacility().get(facility.id()),
                payroll.corporations().getFirst().liquidCapitalReserves(), 1e-7);
    }

    @Test void autonomousExecutionContinuesAtDailyDemandAfterStockTargetIsReached() throws Exception {
        var state = world(); var old = state.industrialFacilities().getFirst(); var equipment = old.productionEquipment();
        var automated = new ProductionEquipment(equipment.id(), equipment.processType(), equipment.workUnitsPerDay(),
                equipment.referenceOperators(), equipment.operatorProfession(), 1, 1, equipment.parallelLines(), equipment.installation());
        var factory = new IndustrialFacility(old.id(), old.planetId(), old.applicationId(), old.ownerEntityId(), old.ownershipType(),
                old.tier(), old.allocatedWorkers(), old.workerProfessionId(), false, 0, automated);
        var hub = state.commercialHubs().getFirst(); var orders = new TreeMap<>(hub.activeOrders());
        orders.put("consumer_goods", new MarketOrder("consumer_goods", 29500, 1000, 100, 0));
        IndustryRecipeCatalog.find(factory.applicationId()).inputsKg().keySet().forEach(id ->
                orders.put(id, new MarketOrder(id, 1e9, 0, orders.get(id).pricePerKg(), 0)));
        state = state.toBuilder().industrialFacilities(List.of(factory))
                .commercialHubs(List.of(hub.withInventory(0, 30500, orders))).build();
        int workers = factory.allocatedWorkers();
        var processor = new IndustryMarketProcessor();
        var restock = processor.replenishInputs(state, Map.of(factory.id(), workers), null);
        state = state.toBuilder().corporations(restock.corporations()).commercialHubs(restock.hubs())
                .marketAccounts(restock.marketAccounts()).industryAccounts(restock.industryAccounts()).build();
        var result = processor.process(state, Map.of(factory.id(), workers),
                Map.of(factory.id(), 0.0), Map.of(factory.id(), workers),
                Map.of(factory.id(), new ProductionWork.EnergyBudget(1e9, 0.0)));
        var account = result.industryAccounts().getFirst();
        assertTrue(account.producedKg().getOrDefault("consumer_goods", 0.0) > 0);
        var filled = state.toBuilder().empires(result.empires()).corporations(result.corporations())
                .commercialHubs(result.hubs()).marketAccounts(result.marketAccounts())
                .industryAccounts(result.industryAccounts()).build();
        var nextRestock = processor.replenishInputs(filled, Map.of(factory.id(), workers), null);
        filled = filled.toBuilder().corporations(nextRestock.corporations()).commercialHubs(nextRestock.hubs())
                .marketAccounts(nextRestock.marketAccounts()).industryAccounts(nextRestock.industryAccounts()).build();
        var nextDay = processor.process(filled, Map.of(factory.id(), workers),
                Map.of(factory.id(), 0.0), Map.of(factory.id(), workers),
                Map.of(factory.id(), new ProductionWork.EnergyBudget(1e9, 0.0)));
        assertTrue(nextDay.industryAccounts().getFirst().producedKg().getOrDefault("consumer_goods", 0.0) > 0);
    }

    private GameState world() throws Exception {
        var known = new ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(t -> { known.add(t.id()); t.applications().forEach(a -> known.add(a.id())); });
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var template = ProductionWork.initialEquipment("consumer_goods_mfg");
        var equipment = new ProductionEquipment(template.id(), template.processType(), template.workUnitsPerDay(), template.referenceOperators(),
                template.operatorProfession(), template.autonomousFraction(), template.operatorSkill(), 20, null, 5);
        var factory = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", "consumer_goods_mfg", "corp",
                IndustrialFacility.PRIVATE_CORPORATE, 1, 1000, "industrial_worker", false, 0, equipment));
        var orders = new TreeMap<String, MarketOrder>();
        IndustryRecipeCatalog.find(factory.applicationId()).inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        orders.put("consumer_goods", new MarketOrder("consumer_goods", 0, 1000, 1e4, 0));
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner)).industrialFacilities(List.of(factory))
                .corporations(List.of(new Corporation("corp", "Corp", "owner", "earth", "CONSUMER", 1e9, List.of(factory.id()), List.of(), List.of())))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e9, 1000, 10, orders)
                        .withTransactionProfitMarginRate(0)))
                .facilityMarketHubIds(Map.of(factory.id(), "hub"))
                .powerGrids(List.of(new PowerGridState("earth", 0, 0, 0, 1e9, 1e9, false)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e9))).build();
    }
}
