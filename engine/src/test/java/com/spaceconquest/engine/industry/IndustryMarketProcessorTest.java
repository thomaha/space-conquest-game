package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.economy.ServiceDeliveryRecord;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IndustryMarketProcessorTest {
    private final IndustryMarketProcessor processor = new IndustryMarketProcessor();

    @Test void purchaseSettlementComparesRoundedKilograms() {
        assertFalse(IndustryMarketProcessor.purchaseSettlementCoversRequest(300478.6, 300478.4));
        assertFalse(IndustryMarketProcessor.purchaseSettlementCoversRequest(1749.6, 1749.4));
        assertTrue(IndustryMarketProcessor.purchaseSettlementCoversRequest(42621106.5, 42621106.499999985));
        assertTrue(IndustryMarketProcessor.purchaseSettlementCoversRequest(5.96e-8, 2.98e-8));
        assertTrue(IndustryMarketProcessor.purchaseSettlementCoversRequest(1.4, 0.9));
        assertFalse(IndustryMarketProcessor.purchaseSettlementCoversRequest(1.6, 1.4));
        assertFalse(IndustryMarketProcessor.purchaseSettlementCoversRequest(1749.9, 1749.0));
    }

    @Test void productionRampsByAtMostFiftyPercentAndBuffersFourteenPlannedDaysByDefault() {
        assertEquals(150.0, IndustryMarketProcessor.rampLimitedBatches(2, 100.0, 500.0), 1e-9);
        assertEquals(140.0, IndustryMarketProcessor.rampLimitedBatches(2, 100.0, 140.0), 1e-9,
                "the ramp limit does not require a facility to exceed its requested capacity");
        assertEquals(500.0, IndustryMarketProcessor.rampLimitedBatches(1, 100.0, 500.0), 1e-9,
                "the contemporary opening plan is already operating on its first tick");
        assertEquals(500.0, IndustryMarketProcessor.rampLimitedBatches(2, 0.0, 500.0), 1e-9,
                "an idle installed facility may resume at the demand it can serve within installed capacity");
        assertEquals(500.0, IndustryMarketProcessor.rampLimitedBatches(3, 0.01, 500.0, 10_000.0), 1e-9,
                "an interruption far below installed capacity must not ratchet down the line's restart rate");
        assertEquals(150.0, IndustryMarketProcessor.rampLimitedBatches(3, 100.0, 500.0, 10_000.0), 1e-9,
                "normal production increases remain limited to 50 percent per day");
        assertEquals(2100.0, IndustryMarketProcessor.inputBufferBatches(150.0), 1e-9,
                "the general buffer covers fourteen days of the ramp-limited next-day plan");
    }

    @Test
    void inputRestockingCanConvertInputReserveIntoRequiredInventory() throws Exception {
        var initial = com.spaceconquest.engine.economy.BusinessTestWorld.create("industrial_soil_cultivation");
        var farm = initial.industrialFacilities().stream()
                .filter(value -> value.id().equals("producer")).findFirst().orElseThrow();
        var workers = Map.of(farm.id(), farm.allocatedWorkers());
        var ownerId = farm.ownerEntityId();
        var reserve = IndustryOperatingCashReserve.byPurchaseAccount(initial, workers)
                .get("corporation:" + ownerId);
        assertTrue(reserve > 0, "the active farm should retain its ten-day operating reserve");

        var wellFunded = withCorporateCash(initial, ownerId, 1_000_000_000_000.0);
        var fullRestock = processor.replenishInputs(wellFunded, workers, null);
        double fullPurchase = fullRestock.industryAccounts().stream()
                .filter(account -> account.facilityId().equals(farm.id())).findFirst().orElseThrow()
                .inputCostsCredits();
        assertTrue(fullPurchase > 0, "the farm fixture should request input purchases");

        var constrained = withCorporateCash(initial, ownerId, reserve);
        var partialRestock = processor.replenishInputs(constrained, workers, null);
        double remainingCash = partialRestock.corporations().stream()
                .filter(owner -> owner.id().equals(ownerId)).findFirst().orElseThrow().liquidCapitalReserves();
        var prepared = applyRestock(constrained, partialRestock);
        double partialPurchase = prepared.industryAccounts().stream()
                .filter(account -> account.facilityId().equals(farm.id())).findFirst().orElseThrow()
                .inputCostsCredits();
        double remainingReserve = IndustryOperatingCashReserve.byPurchaseAccount(prepared, workers)
                .getOrDefault("corporation:" + ownerId, 0.0);

        assertTrue(partialPurchase > 0,
                "required input stock should be restocked when cash equals the protected runway");
        assertTrue(partialPurchase < fullPurchase,
                "the ten-day runway funds only the matching portion of the fourteen-day input buffer");
        assertTrue(remainingCash + 1e-6 >= remainingReserve,
                "cash plus required input inventory must preserve the recalculated operating reserve");
    }

    @Test
    void publicFacilityCanRestockRequiredInputsFromItsOperatingReserve() throws Exception {
        var initial = com.spaceconquest.engine.economy.BusinessTestWorld.create("industrial_soil_cultivation");
        var original = initial.industrialFacilities().stream()
                .filter(value -> value.id().equals("producer")).findFirst().orElseThrow();
        var facility = new IndustrialFacility(original.id(), original.planetId(), original.applicationId(), "owner",
                IndustrialFacility.PUBLIC_STATE, original.tier(), original.allocatedWorkers(),
                original.workerProfessionId(), original.isUndergoingExpansion(), original.expansionProgress(),
                original.productionEquipment());
        var account = IndustryAccount.empty(facility.id());
        var state = initial.withIndustrialFacilities(initial.industrialFacilities().stream()
                        .map(value -> value.id().equals(facility.id()) ? facility : value).toList())
                .withIndustryAccounts(initial.industryAccounts().stream()
                        .map(value -> value.facilityId().equals(facility.id()) ? account : value).toList());
        var workers = Map.of(facility.id(), facility.allocatedWorkers());
        double reserve = IndustryOperatingCashReserve.byPurchaseAccount(state, workers)
                .getOrDefault("facility:" + facility.id(), 0.0);
        state = state.withIndustryAccounts(state.industryAccounts().stream()
                .map(value -> value.facilityId().equals(facility.id()) ? value.withOperatingCash(reserve) : value)
                .toList());

        var restock = processor.replenishInputs(state, workers, null);
        var updated = restock.industryAccounts().stream()
                .filter(value -> value.facilityId().equals(facility.id())).findFirst().orElseThrow();
        assertTrue(updated.inputStockKg().getOrDefault("field_crop_seed_stock", 0.0) > 0,
                "public facilities should convert reserve cash into required input inventory");
    }

    @Test
    void requiredRestockingCanUseInputReserveWhenCashIsBelowTarget() throws Exception {
        var initial = com.spaceconquest.engine.economy.BusinessTestWorld.create("industrial_soil_cultivation");
        var original = initial.industrialFacilities().stream()
                .filter(value -> value.id().equals("producer")).findFirst().orElseThrow();
        var facility = new IndustrialFacility(original.id(), original.planetId(), original.applicationId(), "owner",
                IndustrialFacility.PUBLIC_STATE, original.tier(), original.allocatedWorkers(),
                original.workerProfessionId(), original.isUndergoingExpansion(), original.expansionProgress(),
                original.productionEquipment());
        var account = IndustryAccount.empty(facility.id());
        var state = initial.withIndustrialFacilities(initial.industrialFacilities().stream()
                        .map(value -> value.id().equals(facility.id()) ? facility : value).toList())
                .withIndustryAccounts(initial.industryAccounts().stream()
                        .map(value -> value.facilityId().equals(facility.id()) ? account : value).toList());
        var workers = Map.of(facility.id(), facility.allocatedWorkers());
        String purchaseAccount = "facility:" + facility.id();
        double targetReserve = IndustryOperatingCashReserve.byPurchaseAccount(state, workers)
                .getOrDefault(purchaseAccount, 0.0);
        double minimumCash = IndustryOperatingCashReserve.minimumCashByPurchaseAccount(state, workers)
                .getOrDefault(purchaseAccount, 0.0);
        assertTrue(targetReserve > minimumCash && minimumCash > 0,
                "the reserve should distinguish input stock from other ten-day operating costs");
        double openingCash = minimumCash + (targetReserve - minimumCash) * 0.5;
        state = state.withIndustryAccounts(state.industryAccounts().stream()
                .map(value -> value.facilityId().equals(facility.id())
                        ? value.withOperatingCash(openingCash) : value).toList());

        var restock = processor.replenishInputs(state, workers, null);
        var updated = restock.industryAccounts().stream()
                .filter(value -> value.facilityId().equals(facility.id())).findFirst().orElseThrow();

        assertTrue(updated.inputStockKg().getOrDefault("field_crop_seed_stock", 0.0) > 0,
                "below-target cash should still buy required production inputs; target=" + targetReserve
                        + ", floor=" + minimumCash + ", opening=" + openingCash + ", closing="
                        + updated.operatingCashCredits() + ", stock=" + updated.inputStockKg());
        assertTrue(updated.operatingCashCredits() >= minimumCash,
                "required input purchases should preserve ten days of non-input operating costs");
        assertTrue(updated.operatingCashCredits() < openingCash,
                "the facility should use available input reserve instead of remaining idle");
    }

    private GameState withCorporateCash(GameState state, String corporationId, double cash) {
        var corporations = state.corporations().stream().map(owner -> owner.id().equals(corporationId)
                ? new Corporation(owner.id(), owner.name(), owner.empireId(), owner.headquartersEntityId(),
                owner.marketOrientation(), cash, owner.ownedFacilityIds(), owner.ownedShipIds(),
                owner.claimedVeinIds(), owner.controlledSystemIds()) : owner).toList();
        return state.withCorporations(corporations);
    }

    @Test void certifiedMarketShortageCanFlowThroughAFullHub() {
        var hub = new CommercialHub("hub", "earth", 0.0, 100.0, 100.0, 5.0, Map.of(), Map.of());
        var shortage = new MarketOrder("purified_water", 60.0, 75.0, 1.0, 0.0);
        var surplus = new MarketOrder("construction_aggregate", 80.0, 20.0, 1.0, 0.0);

        assertEquals(15.0, IndustryMarketProcessor.marketIntakeCapacityKg(hub, shortage));
        assertEquals(0.0, IndustryMarketProcessor.marketIntakeCapacityKg(hub, surplus));
    }

    @Test void sameDayPowerBudgetAllowsOrderBackedFactoryWithInputsProducedLaterThatTurn() {
        var plant = facility("electronic_computers");
        var hub = new CommercialHub("hub", "earth", 0, 10000, 1000, 10,
                Map.of("electronics", order("electronics", 1000, 1),
                        "steel", order("steel", 1000, 1), "industrial_glass", order("industrial_glass", 0, 1)));
        var initial = state(plant, hub, 1000, List.of(), List.of("electricity", "industrial_production"));
        initial = requestStock(initial, "electronic_computers", 1000);

        assertTrue(ProductionWork.requestedKw(initial, plant, plant.allocatedWorkers()) > 0,
                "power planning must account for order-backed work even when its supplier runs later this tick");
    }

    @Test void sameDayProductionRunsInputSuppliersBeforeConsumers() {
        var computerFactory = facility("electronic_computers");
        var glassFactory = facility("industrial_glass_manufacturing");
        var ordered = FacilityProductionOrder.producersFirst(List.of(computerFactory, glassFactory));

        assertEquals("industrial_glass_manufacturing", ordered.getFirst().applicationId());
        assertEquals("electronic_computers", ordered.get(1).applicationId());
    }

    @Test void kineticDefenseCartridgesUsePaidResearchedProductionAndCreateStockDemand() {
        var plant = facility("kinetic_pd_ammunition_mfg");
        var hub = new CommercialHub("hub", "earth", 0, 10000, 5, 10,
                Map.of("steel", order("steel", 4, 1), "refined_tungsten", order("refined_tungsten", 1, 1)));
        var tech = List.of("electricity", "industrial_production", "energy_fields", "electromagnetic_weapons", "mass_drivers", "pd_mass_drivers");
        var initial = state(plant, hub, 1000, List.of(), tech);
        initial = requestStock(initial, "kinetic_pd_round", 5);
        initial = initial.withCommercialHubs(new com.spaceconquest.engine.market.MarketDemandProcessor().refresh(initial, List.of()));
        assertTrue(initial.commercialHubs().getFirst().activeOrders().get("kinetic_pd_round").demandKg() > 0);
        var result = processWithPurchasedOpeningInputs(initial, Map.of("farm", 1), Map.of());
        double expectedOutput = expectedOutputKg(initial, plant, 1, "kinetic_pd_round");
        assertEquals(expectedOutput, result.industryAccounts().getFirst().producedKg().get("kinetic_pd_round"));
        assertEquals(0, result.industryAccounts().getFirst().inputCostsCredits(),
                "material purchases are settled in the preceding input-restock phase");
        assertEquals(expectedOutput, result.hubs().getFirst().activeOrders().get("kinetic_pd_round").supplyKg());
        var locked = state(plant, hub, 1000, List.of(), tech.stream().filter(id -> !id.equals("pd_mass_drivers")).toList());
        assertTrue(processor.process(locked, Map.of("farm", 1), Map.of()).industryAccounts().getFirst().producedKg().isEmpty());
        assertTrue(processor.process(initial, Map.of(), Map.of(), Map.of("farm", 1)).industryAccounts().getFirst().producedKg().isEmpty());
    }

    @Test
    void factoryProductionPreservesAssetConditionForNextDay() {
        var plant = facility("kinetic_pd_ammunition_mfg");
        var hub = new CommercialHub("hub", "earth", 0, 10000, 5, 10,
                Map.of("steel", order("steel", 4, 1), "refined_tungsten", order("refined_tungsten", 1, 1)));
        var initial = state(plant, hub, 1000, List.of(),
                List.of("electricity", "industrial_production", "energy_fields", "electromagnetic_weapons",
                        "mass_drivers", "pd_mass_drivers"));
        initial = requestStock(initial, "kinetic_pd_round", 5);
        initial = initial.toBuilder().industryAccounts(List.of(IndustryAccount.empty("farm")
                .withAssetConditionFraction(0.1))).build();

        var restocked = processor.replenishInputs(initial, Map.of("farm", 1), null);
        assertEquals(0.1, restocked.industryAccounts().getFirst().assetConditionFraction(), 1e-8);
        var result = processWithPurchasedOpeningInputs(initial, Map.of("farm", 1), Map.of());
        assertEquals(0.1, result.industryAccounts().getFirst().assetConditionFraction(), 1e-8);
    }

    @Test
    void maintenanceSettlementBuysAndMaintainsTheSuppliedShareOfTheMaterialBasket() {
        var plant = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                new IndustrialFacility("solar", "earth", "solar_power", "empire",
                        IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0));
        var needs = FacilityMaintenancePolicy.dailyMaterialRequirements(GameState.builder().build(), plant);
        var orders = new java.util.HashMap<String, MarketOrder>();
        needs.forEach((material, kg) -> orders.put(material, order(material, kg * 0.5, 1)));
        var hub = new CommercialHub("hub", "earth", 0, 100_000, 100_000, 10, orders);
        var empire = new Empire("empire", "Empire", "human", "Individualist", 0, 0.05,
                List.of("sol"), List.of(), Map.of(), List.of("electricity", "solar_power"), List.of());
        var initial = GameState.builder().empires(List.of(empire)).industrialFacilities(List.of(plant))
                .commercialHubs(List.of(hub)).marketAccounts(List.of(new MarketAccount("hub", 0)))
                .industryAccounts(List.of(IndustryAccount.empty("solar").withOperatingCash(1_000_000))).build();

        var result = processor.process(initial, Map.of(), Map.of());

        assertEquals(0.5, result.industryAccounts().getFirst().maintenanceCoverageFraction(), 0.001);
        assertTrue(result.industryAccounts().getFirst().maintenanceCostsCredits() > 0);
        assertTrue(result.hubs().getFirst().activeOrders().values().stream()
                .mapToDouble(MarketOrder::supplyKg).sum() < orders.values().stream()
                        .mapToDouble(MarketOrder::supplyKg).sum());
    }

    @Test
    void maintenanceCoverageDoesNotLetHeavyMaterialsSuppressOtherMaintainedParts() {
        assertEquals(2.0 / 3.0, IndustryMarketProcessor.maintenanceMaterialFraction(
                Map.of("precast_concrete", 0.0, "steel", 1.0, "refined_copper", 1.0)), 1e-9);
    }

    @Test void supportTankRecipeRunsThroughAutomaticFactoryAndDeliversFinishedModuleStock() {
        var recipe = IndustryRecipeCatalog.find("fleet_liquid_supply_storage");
        var plant = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "farm", "earth", recipe.applicationId(), "corp", IndustrialFacility.PRIVATE_CORPORATE,
                1, 200, recipe.work().equipment().operatorProfession(), false, 0));
        var hub = new CommercialHub("hub", "earth", 0, 10000, 2500, 10,
                Map.of("steel", order("steel", 2000, 1), "refined_aluminum", order("refined_aluminum", 500, 1),
                        "mod_bulk_liquid_supply_tank", order("mod_bulk_liquid_supply_tank", 0, 2)));
        var initial = state(plant, hub, 10000, List.of(),
                List.of("rocketry", "industrial_production", "fleet_supply_systems"));
        initial = initial.withCorporations(List.of(new Corporation("corp", "Corp", "empire", "earth", "AGRICULTURE",
                1_000_000, List.of("farm"), List.of(), List.of())));
        initial = requestStock(initial, "mod_bulk_liquid_supply_tank", 2500);

        var result = processWithPurchasedOpeningInputs(initial, Map.of("farm", 200), Map.of());
        var account = result.industryAccounts().getFirst();
        double fullOutput = account.producedKg().get("mod_bulk_liquid_supply_tank");
        assertTrue(fullOutput > 0);
        assertEquals(fullOutput, account.soldKg().get("mod_bulk_liquid_supply_tank"), 1e-6);
        assertEquals(fullOutput, result.hubs().getFirst().activeOrders()
                .get("mod_bulk_liquid_supply_tank").supplyKg(), 1e-6);

        assertEquals(0.25, ProductionWork.quote(initial, plant, 50).batchesPerDay(), 1e-6);
        var crewRestock = processor.replenishInputs(initial, Map.of("farm", 50), null);
        var partialCrewState = applyRestock(initial.withTurn(initial.turn() + 1), crewRestock);
        var partialCrew = processor.process(partialCrewState, Map.of("farm", 200), Map.of(), Map.of("farm", 50));
        assertEquals(expectedOutputKg(partialCrewState, plant, 50, "mod_bulk_liquid_supply_tank"),
                partialCrew.industryAccounts().getFirst().producedKg().get("mod_bulk_liquid_supply_tank"), 1e-6);
        double fullEnergy = ProductionWork.quote(initial, plant, 200).energyKwh();
        var powerRestock = processor.replenishInputs(initial, Map.of("farm", 200), null);
        var partialPowerState = applyRestock(initial.withTurn(initial.turn() + 1), powerRestock);
        var partialPower = processor.process(partialPowerState, Map.of("farm", 200), Map.of(), Map.of("farm", 200),
                Map.of("farm", new ProductionWork.EnergyBudget(fullEnergy / 2, fullEnergy / 2)));
        assertEquals(expectedOutputKg(partialPowerState, plant, 200, "mod_bulk_liquid_supply_tank", 0.5),
                partialPower.industryAccounts().getFirst().producedKg().get("mod_bulk_liquid_supply_tank"), 1e-6);
    }

    @Test
    void surplusLocalServicesImproveWorkBasedFactoryCapacityAndPowerQuote() {
        var recipe = IndustryRecipeCatalog.find("fleet_liquid_supply_storage");
        var plant = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "farm", "earth", recipe.applicationId(), "corp", IndustrialFacility.PRIVATE_CORPORATE,
                1, 200, recipe.work().equipment().operatorProfession(), false, 0));
        var hub = new CommercialHub("hub", "earth", 0, 10000, 2500, 10,
                Map.of("steel", order("steel", 2000, 1), "refined_aluminum", order("refined_aluminum", 500, 1),
                        "mod_bulk_liquid_supply_tank", order("mod_bulk_liquid_supply_tank", 0, 2)));
        var initial = state(plant, hub, 10000, List.of(),
                List.of("rocketry", "industrial_production", "fleet_supply_systems"));
        initial = initial.withCorporations(List.of(new Corporation("corp", "Corp", "empire", "earth", "AGRICULTURE",
                1_000_000, List.of("farm"), List.of(), List.of())));
        initial = requestStock(initial, "mod_bulk_liquid_supply_tank", 3500);
        var serviceAccount = ServiceDeliveryRecord.empty("earth")
                .settleAgainstRequirement(0, 0, 0, 0, 0, 100, 150, initial.turn() + 1);
        var serviced = initial.toBuilder().businessLedger(initial.businessLedger()
                .withServiceDeliveryRecord("earth", serviceAccount)).build();

        var baseline = ProductionWork.quote(initial, plant, 200);
        var boosted = ProductionWork.quote(serviced, plant, 200);

        assertEquals(baseline.batchesPerDay() * 1.15, boosted.batchesPerDay(), 1e-6);
        assertEquals(baseline.energyKwh() * 1.15, boosted.energyKwh(), 1e-6);
        assertTrue(ProductionWork.requestedKw(serviced, plant, 200)
                > ProductionWork.requestedKw(initial, plant, 200));
    }

    @Test void higherGradeInputInventoryCannotBeSharedBetweenFactories() throws Exception {
        String application = "methalox_rocket_engines";
        var first = generationFacility("first", application, 3);
        var second = generationFacility("second", application, 2);
        var firstRecipe = DevelopedFactory.recipe(first);
        var secondRecipe = DevelopedFactory.recipe(second);
        assertTrue(firstRecipe.inputsKg().containsKey("electronics_l3"));
        assertTrue(secondRecipe.inputsKg().containsKey("electronics_l2"));
        var orders = new java.util.HashMap<String, MarketOrder>();
        firstRecipe.inputsKg().forEach((id, kg) -> {
            if (!id.startsWith("electronics_l")) orders.put(id, order(id,
                    1.5 * (kg + secondRecipe.inputsKg().getOrDefault(id, 0.0)), 1));
        });
        secondRecipe.inputsKg().forEach((id, kg) -> {
            if (!id.startsWith("electronics_l")) orders.putIfAbsent(id, order(id, 1.5 * kg, 1));
        });
        double sharedGradeThreeStock = firstRecipe.inputsKg().get("electronics_l3")
                * IndustryMarketProcessor.inputBufferBatches(
                        ProductionWork.quote(GameState.builder().build(), first, first.allocatedWorkers()).batchesPerDay());
        orders.put("electronics_l3", order("electronics_l3", sharedGradeThreeStock, 2));
        firstRecipe.outputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, 0, kg * 2, 5, 0)));
        secondRecipe.outputsKg().forEach((id, kg) -> orders.putIfAbsent(id, new MarketOrder(id, 0, kg * 2, 5, 0)));
        var hub = new CommercialHub("hub", "earth", 0, 1e9,
                orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders);
        var known = new java.util.ArrayList<>(List.of("industrial_production", "rocketry", "electricity",
                "electronics", "electronic_computers", application));
        var initial = state(first, hub, 1e9, List.of(), known).toBuilder()
                .industrialFacilities(List.of(first, second))
                .industryAccounts(List.of(IndustryAccount.empty(first.id()), IndustryAccount.empty(second.id())))
                .corporations(List.of(new Corporation("corp", "Corp", "empire", "earth", "AGRICULTURE",
                        1e9, List.of(first.id(), second.id()), List.of(), List.of())))
                .marketAccounts(List.of(new MarketAccount("hub", 1e9)))
                .developmentKnowledge(com.spaceconquest.engine.technology.DevelopmentKnowledge.empty()
                        .learn("empire", application, 3).learn("empire", "electronics", 3)
                        .learn("empire", "electronic_computers", 1))
                .build();

        double firstBatches = ProductionWork.quote(initial, first, first.allocatedWorkers()).batchesPerDay();
        var firstInputStock = new java.util.HashMap<String, Double>();
        firstRecipe.inputsKg().forEach((id, kg) -> firstInputStock.put(id, kg * firstBatches));
        initial = initial.toBuilder().industryAccounts(List.of(
                IndustryAccount.empty(first.id()).withInputStockKg(firstInputStock),
                IndustryAccount.empty(second.id()))).build();
        var result = processor.process(initial, Map.of(first.id(), first.allocatedWorkers(),
                second.id(), second.allocatedWorkers()), Map.of());

        assertTrue(result.industryAccounts().stream().filter(account -> account.facilityId().equals(first.id()))
                .anyMatch(account -> account.producedKg().getOrDefault("mod_methalox_rocket_l3", 0.0) > 0),
                result.industryAccounts().toString());
        assertTrue(result.industryAccounts().stream().filter(account -> account.facilityId().equals(second.id()))
                .allMatch(account -> account.producedKg().getOrDefault("mod_methalox_rocket_l2", 0.0) == 0));
        assertEquals(sharedGradeThreeStock, result.hubs().getFirst().activeOrders().get("electronics_l3").supplyKg(), 1e-8);
    }

    @Test void facilityUsesOnlyItsAssignedHubForInputsAndOutputSales() {
        var plant = facility("kinetic_pd_ammunition_mfg");
        var recipe = DevelopedFactory.recipe(plant);
        var localOrders = new java.util.HashMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> localOrders.put(id, order(id, 0, 1)));
        recipe.outputsKg().forEach((id, kg) -> localOrders.put(id, new MarketOrder(id, 0, 1000, 2, 0)));
        var remoteOrders = new java.util.HashMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> remoteOrders.put(id, order(id, kg * 2, 1)));
        recipe.outputsKg().forEach((id, kg) -> remoteOrders.put(id, new MarketOrder(id, 0, 1000, 2, 0)));
        var first = new CommercialHub("market_a", "earth", 0, 1e6, 0, 10, localOrders);
        var second = new CommercialHub("market_b", "earth", 0, 1e6,
                remoteOrders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, remoteOrders);
        var known = List.of("electricity", "industrial_production", "energy_fields", "electromagnetic_weapons",
                "mass_drivers", "pd_mass_drivers", plant.applicationId());
        var initial = state(plant, first, 1000, List.of(), known).toBuilder()
                .commercialHubs(List.of(first, second))
                .marketAccounts(List.of(new MarketAccount(first.id(), 1000), new MarketAccount(second.id(), 1000)))
                .facilityMarketHubIds(Map.of(plant.id(), first.id())).build();

        var blocked = processor.process(initial, Map.of(plant.id(), 1), Map.of());
        assertTrue(blocked.industryAccounts().getFirst().producedKg().isEmpty());
        assertEquals(remoteOrders.get(recipe.inputsKg().keySet().iterator().next()).supplyKg(),
                blocked.hubs().get(1).activeOrders().get(recipe.inputsKg().keySet().iterator().next()).supplyKg());

        var connected = initial.toBuilder().facilityMarketHubIds(Map.of(plant.id(), second.id())).build();
        var result = processWithPurchasedOpeningInputs(connected, Map.of(plant.id(), 1), Map.of());
        assertTrue(!result.industryAccounts().getFirst().producedKg().isEmpty());
        assertTrue(result.industryAccounts().getFirst().soldKg().values().stream().mapToDouble(Double::doubleValue).sum() > 0);
        assertEquals(0, result.hubs().getFirst().activeOrders().get(recipe.outputsKg().keySet().iterator().next()).supplyKg());
        assertTrue(result.hubs().get(1).activeOrders().get(recipe.outputsKg().keySet().iterator().next()).supplyKg() > 0);
    }

    @Test void guidedAmmunitionUsesOwnedResearchPaidInputsWorkersAndPoweredIndustry() {
        var plant = facility("guided_missile_mfg");
        var hub = new CommercialHub("hub", "earth", 0, 10000, 100, 10,
                Map.of("steel", order("steel", 60, 1), "silicon", order("silicon", 10, 1),
                        "hydrocarbons", order("hydrocarbons", 20, 1), "nitrates", order("nitrates", 10, 1)));
        var initial = state(plant, hub, 1000, List.of(), List.of("electricity", "industrial_production", "rocketry"));
        initial = requestStock(initial, "guided_missile", 100);
        initial = initial.withCommercialHubs(new com.spaceconquest.engine.market.MarketDemandProcessor().refresh(initial, List.of()));
        assertTrue(initial.commercialHubs().getFirst().activeOrders().get("guided_missile").demandKg() > 0);
        var result = processWithPurchasedOpeningInputs(initial, Map.of("farm", 10), Map.of("farm", 0.0));
        var account = result.industryAccounts().getFirst();
        double expectedOutput = expectedOutputKg(initial, plant, 10, "guided_missile");
        assertEquals(expectedOutput, account.producedKg().get("guided_missile"), 1e-9);
        assertEquals(0, account.inputCostsCredits(), 1e-9);
        assertEquals(expectedOutput, result.hubs().getFirst().activeOrders().get("guided_missile").supplyKg(), 1e-9);
        assertEquals(0, result.hubs().getFirst().activeOrders().get("steel").supplyKg(), 1e-9);
        var locked = state(plant, hub, 1000, List.of(), List.of("electricity", "industrial_production"));
        assertTrue(processor.process(locked, Map.of("farm", 10), Map.of()).industryAccounts().getFirst().producedKg().isEmpty());
        assertTrue(processor.process(initial, Map.of(), Map.of(), Map.of("farm", 10)).industryAccounts().getFirst().producedKg().isEmpty());
        assertEquals(60, initial.commercialHubs().getFirst().activeOrders().get("steel").supplyKg());
    }

    @Test
    void productionRequirementsExistInResearchCatalogAndImprovementsUseTechnologies() throws IOException {
        var technologies = DataModelLoader.loadTechnologies();
        var technologyIds = technologies.stream().map(technology -> technology.id()).toList();
        var researchIds = new java.util.HashSet<>(technologyIds);
        technologies.forEach(technology -> technology.applications().forEach(application -> researchIds.add(application.id())));
        for (var recipe : IndustryRecipeCatalog.all()) {
            assertTrue(researchIds.containsAll(recipe.requiredTechnologies()), recipe.applicationId());
            assertTrue(technologyIds.containsAll(recipe.improvements().keySet()), recipe.applicationId());
        }
    }

    @Test
    void foodProcessorRestocksAfterProductionAndConsumesOpeningInputsNextDay() {
        var plant = facility("food_processing");
        var hub = new CommercialHub("hub", "earth", .05, 10000, 1000, 10,
                Map.of("harvested_crops", order("harvested_crops", 1000, .1),
                        "food_matrix", order("food_matrix", 0, 2), "agricultural_biomass", order("agricultural_biomass", 0, 2)));
        var initial = state(plant, hub, 3000, List.of(), List.of("industrial_production"));
        var dayOne = processor.process(initial, Map.of("farm", 100), Map.of("farm", 50.0));
        assertTrue(dayOne.industryAccounts().getFirst().producedKg().isEmpty(),
                "production cannot consume inputs bought in the same tick");

        var restocked = processor.replenishInputs(initial, Map.of("farm", 100), null);
        assertTrue(restocked.industryAccounts().getFirst().inputStockKg().getOrDefault("harvested_crops", 0.0) > 0,
                "the post-production purchasing phase stocks inputs for the next day");
        var nextDay = applyRestock(initial.withTurn(initial.turn() + 1), restocked);
        var result = processor.process(nextDay, Map.of("farm", 100), Map.of("farm", 50.0));
        var account = result.industryAccounts().getFirst();
        assertEquals(0, account.inputCostsCredits(), .001,
                "input payment was settled in the preceding day's restock phase");
        assertEquals(800, account.producedKg().get("food_matrix"), .001);
        assertEquals(200, account.producedKg().get("agricultural_biomass"), .001);
        assertEquals(800, account.soldKg().get("food_matrix"), .001);
        assertEquals(1600, account.salesCredits(), .001);
        assertEquals(0, account.tariffCredits(), .001);
        assertEquals(1550, account.realizedResultCredits(), .001);
        assertEquals(0, result.hubs().getFirst().activeOrders().get("harvested_crops").supplyKg(), .001);
    }

    @Test
    void independentCorporationFactoryUsesItsOwnResearchWithoutAnEmpireOwner() {
        var facility = facility("food_processing");
        var hub = new CommercialHub("hub", "earth", .05, 10000, 1000, 10,
                Map.of("harvested_crops", order("harvested_crops", 1000, .1),
                        "food_matrix", order("food_matrix", 0, 2),
                        "agricultural_biomass", order("agricultural_biomass", 0, 2)));
        var corporation = new Corporation("corp", "Independent", null, "earth", "AGRICULTURE",
                5000, List.of("farm"), List.of(), List.of(), List.of("sol"));
        var installation = DevelopedFactory.installation(facility);
        var generation = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(facility.applicationId())
                .generation(installation.sophistication());
        var knowledge = com.spaceconquest.engine.technology.DevelopmentKnowledge.empty()
                .learn("corp", facility.applicationId(), installation.sophistication());
        for (var requirement : generation.productRequirements().entrySet())
            knowledge = knowledge.learn("corp", requirement.getKey(), requirement.getValue());
        var initial = state(facility, hub, 1000, List.of(), List.of("industrial_production"))
                .toBuilder().empires(List.of()).corporations(List.of(corporation))
                .developmentKnowledge(knowledge).build();

        var market = new com.spaceconquest.engine.market.MarketDemandProcessor();
        initial = initial.withCommercialHubs(market.refresh(initial, List.of()));
        var result = processWithPurchasedOpeningInputs(initial, Map.of("farm", 100), Map.of("farm", 50.0));

        assertTrue(result.industryAccounts().getFirst().producedKg().getOrDefault("food_matrix", 0.0) > 0);
        assertTrue(result.corporations().getFirst().liquidCapitalReserves() != corporation.liquidCapitalReserves());
    }
    @Test
    void smelterSellsPrimaryOutputAndRetainsUndemandedByproducts() throws IOException {
        var recipe = IndustryRecipeCatalog.find("pyro_iron_smelting");
        IndustrialFacility smelter = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                new IndustrialFacility("farm", "earth", recipe.applicationId(), "corp",
                        IndustrialFacility.PRIVATE_CORPORATE, 1, 1_000, "industrial_worker", false, 0));
        var orders = new java.util.HashMap<String, MarketOrder>();
        double storedKg = 0;
        for (var input : recipe.inputsKg().entrySet()) {
            orders.put(input.getKey(), order(input.getKey(), input.getValue(), 0.00001));
            storedKg += input.getValue();
        }
        orders.put("pig_iron", new MarketOrder("pig_iron", 0, 100_000, 0.1, 0));
        CommercialHub hub = new CommercialHub("hub", "earth", 0.05, 10_000_000.0,
                storedKg, 10.0, orders);
        GameState state = state(smelter, hub, 3_000.0, List.of(), List.of("industrial_production"))
                .withSolarSystems(DataModelLoader.loadSolarSystems());

        var result = processWithPurchasedOpeningInputs(state, Map.of("farm", 100), Map.of());
        IndustryAccount account = result.industryAccounts().getFirst();
        double batches = account.producedKg().getOrDefault("pig_iron", 0.0)
                / recipe.outputsKg().get("pig_iron");

        assertTrue(batches > 0);
        assertEquals(account.producedKg().get("pig_iron"), account.soldKg().get("pig_iron"), 0.001);
        for (String byproduct : recipe.factory().byproductMaterialIds()) {
            assertEquals(recipe.outputsKg().get(byproduct) * batches,
                    account.unsoldStockKg().get(byproduct), 0.001, byproduct);
            assertFalse(result.hubs().getFirst().activeOrders().containsKey(byproduct), byproduct);
        }
    }

    @Test
    void waterElectrolysisProducesLifeSupportOxygenWithoutSmelting() {
        IndustrialFacility plant = facility("water_electrolysis");
        CommercialHub hub = new CommercialHub("hub", "earth", 0.0, 10_000.0, 1_000.0, 10.0,
                Map.of("purified_water", order("purified_water", 1_000.0, 0.1),
                        "oxygen_gas", new MarketOrder("oxygen_gas", 0, 1000, 1, 0),
                        "hydrogen_gas", new MarketOrder("hydrogen_gas", 0, 1000, 1, 0)));
        GameState state = state(plant, hub, 5_000.0, List.of(),
                List.of("industrial_production", "electricity"));

        var result = processWithPurchasedOpeningInputs(state, Map.of("farm", 10), Map.of());
        IndustryAccount account = result.industryAccounts().getFirst();
        assertEquals(890.0, account.producedKg().get("oxygen_gas"), 0.001);
        assertEquals(110.0, account.producedKg().get("hydrogen_gas"), 0.001);
        assertEquals(0.0, result.hubs().getFirst().activeOrders().get("purified_water").supplyKg(), 0.001);
    }

    @Test
    void surfaceWaterRequiresLiquidWaterAndSpaceWaterRequiresMinedIce() throws IOException {
        IndustrialFacility treatment = facility("surface_water_treatment");
        CommercialHub wetHub = new CommercialHub("hub", "earth", 0.0, 10_000.0, 0.0, 10.0,
                Map.of("purified_water", order("purified_water", 0.0, 1.5)));
        GameState wet = state(treatment, wetHub, 10_000.0, List.of(), List.of("industrial_production"))
                .withSolarSystems(DataModelLoader.loadSolarSystems());
        wet = withNeutralServices(wet, "earth");
        assertEquals(1.0, wet.businessLedger().serviceCoverageRatio("earth"), 1e-9);
        var wetResult = processor.process(wet, Map.of("farm", 10), Map.of());
        assertEquals(expectedOutputKg(wet, treatment, 10, "purified_water"),
                wetResult.industryAccounts().getFirst().producedKg().get("purified_water"), 0.001);

        var bufferedOrders = Map.of("purified_water",
                new MarketOrder("purified_water", 300.0, 10.0, 1.5, 0.0));
        var bufferedHub = new CommercialHub("hub", "earth", 0.0, 10_000.0, 300.0, 10.0, bufferedOrders);
        var bufferedWorld = withNeutralServices(state(treatment, bufferedHub, 10_000.0, List.of(),
                List.of("industrial_production")).withSolarSystems(DataModelLoader.loadSolarSystems()), "earth");
        var bufferedResult = processor.process(bufferedWorld, Map.of("farm", 10), Map.of());
        assertEquals(10.0, bufferedResult.industryAccounts().getFirst().soldKg()
                .getOrDefault("purified_water", 0.0), 0.001,
                "surface treatment must sell today's flow while the opening reserve remains stocked");

        IndustrialFacility dryTreatment = new IndustrialFacility("farm", "moon",
                "surface_water_treatment", "corp", IndustrialFacility.PRIVATE_CORPORATE,
                1, 10, "technician", false, 0.0);
        CommercialHub dryHub = new CommercialHub("hub", "moon", 0.0, 10_000.0, 0.0, 10.0,
                Map.of("purified_water", order("purified_water", 0.0, 1.5)));
        GameState dry = state(dryTreatment, dryHub, 10_000.0, List.of(),
                List.of("industrial_production")).withSolarSystems(DataModelLoader.loadSolarSystems());
        dry = withNeutralServices(dry, "moon");
        assertTrue(processor.process(dry, Map.of("farm", 10), Map.of())
                .industryAccounts().getFirst().producedKg().isEmpty());

        List<IndustrialFacility> iceFacilities = List.of(
                new IndustrialFacility("mine", "earth", "water_ice_mining", "corp",
                        IndustrialFacility.PRIVATE_CORPORATE, 1, 100, "miner", false, 0.0),
                new IndustrialFacility("treat", "earth", "ice_water_treatment", "corp",
                        IndustrialFacility.PRIVATE_CORPORATE, 1, 10, "technician", false, 0.0));
        GeologicalDeposit ice = new GeologicalDeposit("ice", "earth", "water_ice",
                2_000.0, 2_000.0, 1.0, true, "corp");
        var iceOrders = new java.util.HashMap<String, MarketOrder>();
        iceOrders.put("water_ice", order("water_ice", 0.0, 1.0));
        iceOrders.put("purified_water", order("purified_water", 0.0, 1.5));
        var commissionedIceFacilities = iceFacilities.stream()
                .map(com.spaceconquest.engine.scenario.ScenarioFactoryAssets::commission).toList();
        for (var facility : commissionedIceFacilities)
            FacilityMaintenancePolicy.dailyMaterialRequirements(GameState.builder().build(), facility)
                    .forEach((material, kg) -> iceOrders.merge(material,
                            order(material, Math.max(100.0, kg * 1000.0), 1.0),
                            (existing, additional) -> new MarketOrder(material,
                                    existing.supplyKg() + additional.supplyKg(), existing.demandKg(),
                                    existing.pricePerKg(), existing.shortcomingScore())));
        CommercialHub iceHub = new CommercialHub("hub", "earth", 0.0, 10_000_000.0,
                iceOrders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10.0, iceOrders);
        GameState iceState = dry.toBuilder().solarSystems(List.of(dryIceSystem()))
                .industrialFacilities(commissionedIceFacilities)
                .empires(List.of(new Empire("empire", "Empire", "human", "Individualist", 0, .05,
                        List.of("sol"), List.of(), Map.of(), List.of("industrial_production", "water_ice_mining", "ice_water_treatment"), List.of())))
                .geologicalDeposits(List.of(ice)).commercialHubs(List.of(iceHub))
                .marketAccounts(List.of(new MarketAccount("hub", 10_000.0))).build();
        iceState = withNeutralServices(iceState, "earth");
        var mined = processor.process(iceState, Map.of("mine", 100, "treat", 10), Map.of());
        assertEquals(1_000.0, mined.industryAccounts().getFirst().producedKg().get("water_ice"), 0.001);
        assertTrue(mined.industryAccounts().get(1).producedKg().isEmpty());
        var afterMining = applyRestock(iceState, mined);
        var accounts = afterMining.industryAccounts().stream().map(account -> account.facilityId().equals("treat")
                ? account.withInputStockKg(Map.of("water_ice", 1_000.0)) : account).toList();
        var treatmentState = afterMining.toBuilder().industryAccounts(accounts).build()
                .withTurn(afterMining.turn() + 1);
        var iceResult = processor.process(treatmentState, Map.of("treat", 10), Map.of());
        var treatedWater = iceResult.industryAccounts().stream()
                .filter(account -> account.facilityId().equals("treat")).findFirst().orElseThrow();
        assertEquals(950.0, treatedWater.producedKg().getOrDefault("purified_water", 0.0), 0.001,
                () -> "treatment should consume the mined ice stocked from the previous production phase: "
                        + treatedWater);
        assertEquals(1_000.0, iceResult.deposits().getFirst().remainingVolumeKg(), 0.001);
    }

    @Test
    void demandBackedCreditBuysScarceIndustrialOutputsWithoutHubCash() throws IOException {
        IndustrialFacility mine = new IndustrialFacility("mine", "earth", "water_ice_mining", "corp",
                IndustrialFacility.PRIVATE_CORPORATE, 1, 100, "miner", false, 0.0);
        IndustrialFacility treatment = facility("surface_water_treatment");
        var hub = new CommercialHub("hub", "earth", 0.0, 100_000.0, 0.0, 10.0,
                Map.of("water_ice", new MarketOrder("water_ice", 0, 1_000, 2, 0),
                        "purified_water", new MarketOrder("purified_water", 0, 10_000, 2, 2)));
        var ice = new GeologicalDeposit("ice", "earth", "water_ice", 10_000, 10_000,
                1.0, true, "corp");
        var initial = state(mine, hub, 0.0, List.of(ice),
                List.of("industrial_production", "water_ice_mining", "surface_water_treatment"))
                .withSolarSystems(List.of(dryIceSystem()));
        initial = initial.toBuilder().industrialFacilities(List.of(mine, treatment))
                .industryAccounts(List.of(
                        new IndustryAccount(mine.id(), Map.of("water_ice", 1_000.0), Map.of(), Map.of(),
                                0, 0, 0, 0, 0, 0, 0, false, 0, 0, 0,
                                RefineryState.empty(), FarmingState.empty()),
                        new IndustryAccount(treatment.id(), Map.of("purified_water", 1_000.0), Map.of(), Map.of(),
                                0, 0, 0, 0, 0, 0, 0, false, 0, 0, 0,
                                RefineryState.empty(), FarmingState.empty())))
                .corporations(List.of(new Corporation("corp", "Corp", "empire", "earth", "AGRICULTURE",
                        500.0, List.of(mine.id(), treatment.id()), List.of(), List.of())))
                .build();

        var result = processor.process(initial, Map.of(mine.id(), 100, treatment.id(), 100), Map.of());
        var waterAccount = result.industryAccounts().stream()
                .filter(account -> account.facilityId().equals(treatment.id())).findFirst().orElseThrow();
        var iceAccount = result.industryAccounts().stream()
                .filter(account -> account.facilityId().equals(mine.id())).findFirst().orElseThrow();

        double waterSold = waterAccount.soldKg().getOrDefault("purified_water", 0.0);
        double iceSold = iceAccount.soldKg().getOrDefault("water_ice", 0.0);
        assertTrue(waterSold > 0.0, "water output should sell against posted demand");
        assertTrue(iceSold > 0.0, "ice output should sell against posted demand");
        double remainingAndPaid = result.marketAccounts().getFirst().unsettledSalesCredits()
                + result.industryAccounts().stream().mapToDouble(IndustryAccount::salesCredits).sum();
        assertEquals(1_000, waterSold);
        assertEquals(1_000, iceSold);
        double wholesaleValue = (waterSold + iceSold) * 2 * IndustryMarketProcessor.WHOLESALE_SHARE;
        assertEquals(wholesaleValue, remainingAndPaid, 1e-6);
        assertEquals(wholesaleValue, result.marketAccounts().getFirst().demandBackedCreditDebtCredits(), 1e-6);
    }

    @Test
    void goldMineDoesNotExtractWhenTheHubHasNoPostedDemand() {
        IndustrialFacility mine = facility("gold_mining");
        CommercialHub hub = new CommercialHub("hub", "earth", 0.0, 10_000.0, 0.0, 10.0, Map.of());
        GeologicalDeposit gold = new GeologicalDeposit("gold", "earth", "gold",
                100.0, 100.0, 1.0, true, "corp");
        var result = processor.process(state(mine, hub, 10_000.0, List.of(gold),
                List.of("industrial_production")), Map.of("farm", 100), Map.of());
        assertTrue(result.industryAccounts().getFirst().producedKg().isEmpty());
        assertTrue(result.industryAccounts().getFirst().unsoldStockKg().isEmpty());
        assertEquals(100.0, result.deposits().getFirst().remainingVolumeKg(), 0.001);
        assertTrue(result.industryAccounts().getFirst().soldKg().isEmpty());
    }

    @Test
    void stateFoodProcessorReportsGrossReceiptsAndInputExpensesSeparately() {
        var plant = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("state_food", "earth", "food_processing", "empire", IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0));
        var hub = new CommercialHub("hub", "earth", .05, 10000, 1000, 10,
                Map.of("harvested_crops", order("harvested_crops", 1000, .1),
                        "food_matrix", order("food_matrix", 0, 2), "agricultural_biomass", order("agricultural_biomass", 0, 2)));
        var empire = new Empire("empire", "Empire", "human", "Individualist", 500, .05, List.of("sol"), List.of(), Map.of(),
                List.of("industrial_production", "food_processing"), List.of());
        var initial = GameState.builder().empires(List.of(empire)).industrialFacilities(List.of(plant)).commercialHubs(List.of(hub))
                .industryAccounts(List.of(IndustryAccount.empty("state_food").withOperatingCash(500)))
                .marketAccounts(List.of(new MarketAccount("hub", 3000))).build();
        var result = processor.process(initial, Map.of("state_food", 10), Map.of("state_food", 50.0));
        assertTrue(result.imperialExpenses().isEmpty()); assertTrue(result.imperialReceipts().isEmpty());
        assertEquals(500, result.empires().getFirst().treasuryCredits(), .001);
        assertEquals(80, result.industryAccounts().getFirst().maintenanceCostsCredits(), .001);
        var account = result.industryAccounts().getFirst();
        assertEquals(500 + account.salesCredits() - account.inputCostsCredits()
                - account.powerCostsCredits() - account.maintenanceCostsCredits(),
                account.operatingCashCredits(), .001);
    }
    @Test
    void hiveFoodProcessorUsesPhysicalInputsAndStoresOutputWithoutCreditsOrCorporation() {
        var plant = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("hive_food", "nest", "food_processing", "hive", IndustrialFacility.HIVE_GRID, 1, 10, "industrial_worker", false, 0));
        var hub = new CommercialHub("hub", "nest", .05, 10000, 1000, 10, Map.of("harvested_crops", order("harvested_crops", 1000, 1)));
        var hive = new Empire("hive", "Hive", "plasma_anomaly", "Hive mind", 0, 0, List.of("nest_system"), List.of(), Map.of(),
                List.of("industrial_production", "food_processing"), List.of());
        var initial = withNeutralServices(GameState.builder().empires(List.of(hive))
                .industrialFacilities(List.of(plant)).commercialHubs(List.of(hub)).build(), "nest");
        var result = processWithPurchasedOpeningInputs(initial, Map.of("hive_food", 10), Map.of());
        var account = result.industryAccounts().getFirst();
        assertEquals(800, account.producedKg().get("food_matrix"), .001);
        assertEquals(800, result.hubs().getFirst().activeOrders().get("food_matrix").supplyKg(), .001);
        assertEquals(0, result.hubs().getFirst().activeOrders().get("harvested_crops").supplyKg(), .001);
        assertEquals(0, account.inputCostsCredits()); assertEquals(0, account.salesCredits());
        assertTrue(result.marketAccounts().isEmpty()); assertTrue(result.corporations().isEmpty());
        assertEquals(0, result.empires().getFirst().treasuryCredits());
    }
    @Test
    void farmBiomassConsumerAndLuxuryFacilitiesFeedOneAnother() throws IOException {
        List<IndustrialFacility> facilities = List.of(
                new IndustrialFacility("farm", "earth", "industrial_soil_cultivation", "corp",
                        IndustrialFacility.PRIVATE_CORPORATE, 1, 250, "farmer", false, 0.0),
                new IndustrialFacility("biomass", "earth", "biomass_processing", "corp",
                        IndustrialFacility.PRIVATE_CORPORATE, 1, 10, "industrial_worker", false, 0.0),
                new IndustrialFacility("consumer", "earth", "consumer_goods_mfg", "corp",
                        IndustrialFacility.PRIVATE_CORPORATE, 1, 10, "industrial_worker", false, 0.0),
                new IndustrialFacility("luxury", "earth", "luxury_goods_mfg", "corp",
                        IndustrialFacility.PRIVATE_CORPORATE, 1, 10, "industrial_worker", false, 0.0));
        Map<String, MarketOrder> orders = Map.ofEntries(
                Map.entry("ammonium_nitrate_fertilizer", order("ammonium_nitrate_fertilizer", 2500, 1)),
                Map.entry("urea_fertilizer", order("urea_fertilizer", 2500, 1)),
                Map.entry("phosphates", order("phosphates", 1250, 1)),
                Map.entry("potash", order("potash", 1250, 1)),
                Map.entry("field_crop_seed_stock", order("field_crop_seed_stock", 600, 1)),
                Map.entry("purified_water", order("purified_water", 12600, 1)),
                Map.entry("refined_aluminum", order("refined_aluminum", 250, 1)),
                Map.entry("refined_copper", order("refined_copper", 250, 1)),
                Map.entry("steel", order("steel", 250, 1)),
                Map.entry("industrial_glass", order("industrial_glass", 135, 1)),
                Map.entry("polypropylene", order("polypropylene", 80, 1)),
                Map.entry("tin_copper_solder", order("tin_copper_solder", 3, 1)),
                Map.entry("precious_metal_contacts", order("precious_metal_contacts", 10, 1)),
                Map.entry("gold", order("gold", 0.2, 1)),
                Map.entry("silver", order("silver", 1.8, 1)),
                Map.entry("silicon", order("silicon", 100, 1)),
                Map.entry("refined_rare_earths", order("refined_rare_earths", 1, 1)),
                Map.entry("food_matrix", order("food_matrix", 0, 2)),
                Map.entry("agricultural_biomass", order("agricultural_biomass", 0, 2)),
                Map.entry("bio_polymers", order("bio_polymers", 0, 2)),
                Map.entry("consumer_goods", order("consumer_goods", 0, 2)),
                Map.entry("luxury_goods", order("luxury_goods", 0, 2)));
        CommercialHub hub = new CommercialHub("hub", "earth", 0.0, 1_000_000.0,
                19_281.0, 10.0, orders);
        Empire empire = new Empire("empire", "Empire", "human", "Individualist", 0.0, 0.05,
                List.of("sol"), List.of(), Map.of(), List.of("industrial_production", "industrial_soil_cultivation",
                        "biomass_processing", "consumer_goods_mfg", "luxury_goods_mfg"), List.of());
        Corporation corp = new Corporation("corp", "Corp", "empire", "earth", "CONSUMER",
                1_000_000.0, facilities.stream().map(IndustrialFacility::id).toList(), List.of(), List.of());
        var developmentKnowledge = com.spaceconquest.engine.technology.DevelopmentKnowledge.empty();
        var productRequirements = new java.util.HashMap<String, Integer>();
        for (var facility : facilities) {
            var definition = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(facility.applicationId());
            if (definition != null) {
                developmentKnowledge = developmentKnowledge.learn("empire", facility.applicationId(), 1);
                definition.generation(1).productRequirements().forEach((id, level) ->
                        productRequirements.merge(id, level, Math::max));
            }
        }
        for (var requirement : productRequirements.entrySet())
            developmentKnowledge = developmentKnowledge.learn("empire", requirement.getKey(), requirement.getValue());
        GameState state = GameState.builder().empires(List.of(empire)).corporations(List.of(corp))
                .developmentKnowledge(developmentKnowledge)
                .solarSystems(DataModelLoader.loadSolarSystems())
                .industrialFacilities(facilities.stream().map(com.spaceconquest.engine.scenario.ScenarioFactoryAssets::commission).toList()).commercialHubs(List.of(hub))
                .marketAccounts(List.of(new MarketAccount("hub", 1_000_000.0))).build();
        state = withNeutralServices(state, "earth");
        var openingCrop = com.spaceconquest.engine.industry.FarmingState
                .openingStandingCrop("industrial_soil_cultivation", 120, 1.0);
        state = state.toBuilder().industryAccounts(List.of(
                IndustryAccount.empty("farm").withFarmingState(openingCrop),
                IndustryAccount.empty("biomass"), IndustryAccount.empty("consumer"),
                IndustryAccount.empty("luxury"))).build();
        var consumer = state.industrialFacilities().get(2);
        assertTrue(FacilityManufacturingCapacity.canOperate(state, consumer),
                com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(consumer.applicationId())
                        .generation(1).productRequirements().toString());
        assertTrue(IndustryRecipeCatalog.isUnlocked(state, consumer, empire));
        assertTrue(ProductionWork.quote(state, consumer, 10).batchesPerDay() > 0,
                ProductionWork.quote(state, consumer, 10).toString());
        Map<String, Integer> workers = Map.of("farm", 250, "biomass", 10, "consumer", 10, "luxury", 10);
        var harvest = processor.process(state.withTurn(119), workers, Map.of());
        assertTrue(harvest.industryAccounts().stream()
                .filter(account -> account.facilityId().equals("farm")).findFirst().orElseThrow()
                .producedKg().getOrDefault("agricultural_biomass", 0.0) >= 120.0);

        GameState afterHarvest = applyRestock(state.withTurn(119), harvest);
        var harvestRestock = processor.replenishInputs(afterHarvest, workers, null);
        state = applyRestock(afterHarvest, harvestRestock).withTurn(120);
        var materialProcessing = processor.process(state, workers, Map.of());
        assertTrue(materialProcessing.industryAccounts().stream()
                .filter(account -> account.facilityId().equals("biomass")).findFirst().orElseThrow()
                .producedKg().getOrDefault("bio_polymers", 0.0) > 0.0);
        GameState afterMaterials = applyRestock(state, materialProcessing);
        var materialRestock = processor.replenishInputs(afterMaterials, workers, null);
        state = applyRestock(afterMaterials, materialRestock).withTurn(121);

        var finishedGoods = processor.process(state, workers, Map.of());
        var consumerGoods = finishedGoods.industryAccounts().stream()
                .filter(account -> account.facilityId().equals("consumer")).findFirst().orElseThrow();
        var luxuryGoods = finishedGoods.industryAccounts().stream()
                .filter(account -> account.facilityId().equals("luxury")).findFirst().orElseThrow();
        assertTrue(consumerGoods.producedKg().getOrDefault("consumer_goods", 0.0) > 0.0);
        assertTrue(consumerGoods.producedKg().getOrDefault("consumer_goods", 0.0) <= 1000.0);
        assertTrue(luxuryGoods.producedKg().getOrDefault("luxury_goods", 0.0) <= 800.0);
    }

    @Test
    void matureCropIsHarvestedWhenFarmHasNoPowerOrPaidWorkers() throws Exception {
        var initial = com.spaceconquest.engine.economy.BusinessTestWorld.create("industrial_soil_cultivation");
        var farm = initial.industrialFacilities().getFirst();
        var prior = IndustryAccount.empty(farm.id()).withFarmingState(
                new FarmingState(farm.applicationId(), 0, 0, 1));
        var state = initial.toBuilder().turn(119).industrialFacilities(List.of(farm))
                .industryAccounts(List.of(prior)).build();

        var result = processor.process(state, Map.of(), Map.of());
        var account = result.industryAccounts().getFirst();
        var recipe = IndustryRecipeCatalog.find(farm.applicationId());

        assertEquals(recipe.outputsKg().get("food_matrix"), account.producedKg().get("food_matrix"), 0.001);
        assertEquals(0, account.farmingState().cultivatedBatches(), 0.001);
    }

    @Test
    void farmContinuesAtReducedYieldWhenFertilizerIsUnavailable() throws Exception {
        var initial = com.spaceconquest.engine.economy.BusinessTestWorld.create("industrial_soil_cultivation");
        var farm = initial.industrialFacilities().stream().filter(value -> value.applicationId()
                .equals("industrial_soil_cultivation")).findFirst().orElseThrow();
        var hub = initial.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        for (String fertilizer : List.of("ammonium_nitrate_fertilizer", "phosphates", "potash", "urea_fertilizer")) {
            var order = orders.get(fertilizer);
            orders.put(fertilizer, new MarketOrder(fertilizer, 0, order.demandKg(), order.pricePerKg(), order.shortcomingScore()));
        }
        var foodDemand = orders.get("food_matrix");
        orders.put("food_matrix", new MarketOrder("food_matrix", 0, foodDemand.demandKg(),
                foodDemand.pricePerKg(), foodDemand.shortcomingScore()));
        initial = initial.withCommercialHubs(List.of(hub.withInventory(initial.turn(), hub.currentStoredWeightKg(), orders)));

        var restock = processor.replenishInputs(initial, Map.of(farm.id(), farm.allocatedWorkers()), null);
        var prepared = applyRestock(initial, restock);
        var stored = prepared.industryAccounts().stream().filter(value -> value.facilityId().equals(farm.id()))
                .findFirst().orElseThrow().inputStockKg();
        assertTrue(stored.getOrDefault("field_crop_seed_stock", 0.0) > 0);
        assertEquals(0, stored.getOrDefault("urea_fertilizer", 0.0), 1e-9);
        assertTrue(ProductionWork.quote(prepared, farm, farm.allocatedWorkers()).batchesPerDay() > 0,
                ProductionWork.quote(prepared, farm, farm.allocatedWorkers()).toString());

        var result = processor.process(prepared, Map.of(farm.id(), farm.allocatedWorkers()), Map.of());
        var crops = result.industryAccounts().stream().filter(value -> value.facilityId().equals(farm.id()))
                .findFirst().orElseThrow().farmingState();
        assertTrue(crops.cultivatedBatches() > 0);
        assertTrue(crops.expectedOutputBatches() > 0);
        assertTrue(crops.expectedOutputBatches() < crops.cultivatedBatches());
    }

    @Test
    void farmRestocksOptionalFertilizerWhenAvailableAndGetsFullYield() throws Exception {
        var initial = com.spaceconquest.engine.economy.BusinessTestWorld.create("industrial_soil_cultivation");
        var farm = initial.industrialFacilities().stream().filter(value -> value.applicationId()
                .equals("industrial_soil_cultivation")).findFirst().orElseThrow();

        var restock = processor.replenishInputs(initial, Map.of(farm.id(), farm.allocatedWorkers()), null);
        var prepared = applyRestock(initial, restock);
        var stored = prepared.industryAccounts().stream().filter(value -> value.facilityId().equals(farm.id()))
                .findFirst().orElseThrow().inputStockKg();
        var weightedInputs = IndustryRecipeCatalog.find(farm.applicationId()).farming().yieldInputWeights().keySet();
        assertTrue(weightedInputs.stream().allMatch(id -> stored.getOrDefault(id, 0.0) > 0),
                "available optional yield inputs should be included in the farm's restock basket");
    }

    @Test
    void missingOneFertilizerDoesNotBlockOtherOptionalYieldInputs() throws Exception {
        var initial = com.spaceconquest.engine.economy.BusinessTestWorld.create("industrial_soil_cultivation");
        var farm = initial.industrialFacilities().stream().filter(value -> value.applicationId()
                .equals("industrial_soil_cultivation")).findFirst().orElseThrow();
        var hub = initial.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        var missing = orders.get("urea_fertilizer");
        orders.put("urea_fertilizer", new MarketOrder("urea_fertilizer", 0, missing.demandKg(),
                missing.pricePerKg(), missing.shortcomingScore()));
        var depletedHub = hub.withInventory(initial.turn(), orders.values().stream()
                .mapToDouble(MarketOrder::supplyKg).sum(), orders);
        initial = initial.withCommercialHubs(List.of(depletedHub));

        var restock = processor.replenishInputs(initial, Map.of(farm.id(), farm.allocatedWorkers()), null);
        var prepared = applyRestock(initial, restock);
        var stored = prepared.industryAccounts().stream().filter(value -> value.facilityId().equals(farm.id()))
                .findFirst().orElseThrow().inputStockKg();
        var recipe = IndustryRecipeCatalog.find(farm.applicationId());
        var weightedInputs = recipe.farming().yieldInputWeights().keySet();

        assertEquals(0, stored.getOrDefault("urea_fertilizer", 0.0), 1e-9);
        assertTrue(weightedInputs.stream().filter(id -> !id.equals("urea_fertilizer"))
                .allMatch(id -> stored.getOrDefault(id, 0.0) > 0),
                "each available nutrient should be restocked independently of the unavailable one");
        var supplied = new java.util.HashMap<String, Double>();
        weightedInputs.stream().filter(id -> stored.getOrDefault(id, 0.0) > 0)
                .forEach(id -> supplied.put(id, recipe.inputsKg().get(id)));
        assertTrue(recipe.farming().yieldMultiplier(recipe.inputsKg(), supplied, 1)
                        > recipe.farming().minimumYieldWithoutInputs(),
                "partial nutrient coverage should improve yield above the no-fertilizer floor");
    }

    @Test
    void noTechnologyOrPaidWorkersMeansNoNewProduction() {
        IndustrialFacility farm = facility("industrial_soil_cultivation");
        CommercialHub hub = new CommercialHub("hub", "earth", 0.05, 1_000.0, 10.0, 10.0,
                Map.of("nitrates", order("nitrates", 10, 1)));
        var locked = processor.process(state(farm, hub, 1_000.0, List.of(), List.of()),
                Map.of("farm", 100), Map.of());
        var unpaid = processor.process(state(farm, hub, 1_000.0, List.of(),
                List.of("industrial_production")), Map.of(), Map.of());

        assertTrue(locked.industryAccounts().getFirst().producedKg().isEmpty());
        assertTrue(unpaid.industryAccounts().getFirst().producedKg().isEmpty());
        assertEquals(500.0, locked.corporations().getFirst().liquidCapitalReserves(), 0.001);
    }

    @Test
    void minedOreSellsAgainstCertifiedDemandAndRecordsHubDebt() {
        IndustrialFacility mine = facility("mining_outpost");
        CommercialHub hub = new CommercialHub("hub", "earth", 0.05, 1_000.0, 0.0, 10.0,
                Map.of("iron_ore", order("iron_ore", 0, 2)));
        GeologicalDeposit deposit = new GeologicalDeposit("iron", "earth", "iron_ore",
                500.0, 500.0, 1.0, true, "corp");
        GameState state = state(mine, hub, 0.0, List.of(deposit), List.of("industrial_production"));

        var first = processor.process(state, Map.of("farm", 100), Map.of());
        assertEquals(500.0, first.industryAccounts().getFirst().soldKg().get("iron_ore"), 0.001);
        assertTrue(first.industryAccounts().getFirst().unsoldStockKg().isEmpty());
        assertEquals(0.0, first.deposits().getFirst().remainingVolumeKg(), 0.001);
        assertTrue(first.industryAccounts().getFirst().salesCredits() > 0.0);
        assertTrue(first.marketAccounts().getFirst().demandBackedCreditDebtCredits() > 0.0);
    }

    @Test
    void researchedImprovementIncreasesOutputWithoutCreatingExtraOre() {
        IndustrialFacility mine = facility("mining_outpost");
        CommercialHub hub = new CommercialHub("hub", "earth", 0.05, 1_000.0, 0.0, 10.0,
                Map.of("iron_ore", order("iron_ore", 0, 2)));
        GeologicalDeposit deposit = new GeologicalDeposit("iron", "earth", "iron_ore",
                110.0, 110.0, 1.0, true, "corp");
        GameState state = state(mine, hub, 0.0, List.of(deposit),
                List.of("industrial_production", "geological_prospecting"));

        var result = processor.process(state, Map.of("farm", 100), Map.of());
        assertEquals(110.0, result.industryAccounts().getFirst().producedKg().get("iron_ore"), 0.001);
        assertEquals(0.0, result.deposits().getFirst().remainingVolumeKg(), 0.001);
    }

    @Test
    void massDriverSlugsRequireTheirRecipeResearchPaidInputsWorkersAndPower() throws Exception {
        var recipe = IndustryRecipeCatalog.find("mass_driver_ammunition_mfg");
        var application = com.spaceconquest.engine.DataModelLoader.loadTechnologies().stream()
                .flatMap(t -> t.applications().stream()).filter(a -> a.id().equals(recipe.applicationId())).findFirst().orElseThrow();
        assertEquals(application.productionRecipe(), recipe);
        var plant = facility(recipe.applicationId());
        var hub = new CommercialHub("hub", "earth", 0, 10000, 20, 10,
                Map.of("steel", order("steel", 5, 1), "refined_tungsten", order("refined_tungsten", 15, 1)));
        var initial = state(plant, hub, 10000, List.of(), recipe.requiredTechnologies());
        initial = requestStock(initial, "mass_driver_slug", 20);
        initial = initial.withCommercialHubs(new com.spaceconquest.engine.market.MarketDemandProcessor().refresh(initial, List.of()));
        assertTrue(initial.commercialHubs().getFirst().activeOrders().get("mass_driver_slug").demandKg() > 0);
        var result = processWithPurchasedOpeningInputs(initial, Map.of("farm", 2), Map.of());
        double expectedOutput = expectedOutputKg(initial, plant, 2, "mass_driver_slug");
        assertEquals(expectedOutput, result.industryAccounts().getFirst().producedKg().get("mass_driver_slug"));
        assertEquals(0, result.industryAccounts().getFirst().inputCostsCredits(), 1e-9);
        assertEquals(0, result.hubs().getFirst().activeOrders().get("steel").supplyKg());
        assertEquals(0, result.hubs().getFirst().activeOrders().get("refined_tungsten").supplyKg());
        assertEquals(expectedOutput, result.hubs().getFirst().activeOrders().get("mass_driver_slug").supplyKg());
        var locked = state(plant, hub, 10000, List.of(), recipe.requiredTechnologies().stream()
                .filter(id -> !id.equals(recipe.applicationId())).toList(), false);
        var missingInputs = initial.withCommercialHubs(List.of(new CommercialHub("hub", "earth", 0, 10000, 5, 10,
                Map.of("steel", order("steel", 5, 1)))));
        var insolvent = initial.toBuilder().corporations(List.of(new Corporation("corp", "Corp", "empire", "earth",
                "INDUSTRY", 0, List.of("farm"), List.of(), List.of()))).build();
        for (var unavailable : List.of(locked, missingInputs, insolvent))
            assertTrue(processor.process(unavailable, Map.of("farm", 2), Map.of())
                    .industryAccounts().getFirst().producedKg().isEmpty());
        assertTrue(processor.process(initial, Map.of(), Map.of()).industryAccounts().getFirst().producedKg().isEmpty());
        assertTrue(processor.process(initial, Map.of(), Map.of(), Map.of("farm", 2))
                .industryAccounts().getFirst().producedKg().isEmpty());
    }

    @Test
    void cannonRoundsUseApplicationRecipeResearchPaidMaterialsWorkersAndPower() throws Exception {
        var recipe = IndustryRecipeCatalog.find("cannon_ammunition_mfg");
        var app = DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream())
                .filter(a -> a.id().equals(recipe.applicationId())).findFirst().orElseThrow();
        assertEquals(app.productionRecipe(), recipe);
        var plant = facility(recipe.applicationId());
        var hub = new CommercialHub("hub", "earth", 0, 10000, 5, 10,
                Map.of("steel", order("steel", 4, 1), "hydrocarbons", order("hydrocarbons", 1, 1)));
        var initial = state(plant, hub, 10000, List.of(), recipe.requiredTechnologies());
        initial = requestStock(initial, "cannon_round", 5);
        initial = initial.withCommercialHubs(new com.spaceconquest.engine.market.MarketDemandProcessor().refresh(initial, List.of()));
        assertTrue(initial.commercialHubs().getFirst().activeOrders().get("cannon_round").demandKg() > 0);
        var result = processWithPurchasedOpeningInputs(initial, Map.of("farm", 1), Map.of());
        double expectedOutput = expectedOutputKg(initial, plant, 1, "cannon_round");
        assertEquals(expectedOutput, result.industryAccounts().getFirst().producedKg().get("cannon_round"));
        assertEquals(0, result.industryAccounts().getFirst().inputCostsCredits(), 1e-9);
        assertEquals(0, result.hubs().getFirst().activeOrders().get("steel").supplyKg());
        assertEquals(0, result.hubs().getFirst().activeOrders().get("hydrocarbons").supplyKg());
        assertEquals(expectedOutput, result.hubs().getFirst().activeOrders().get("cannon_round").supplyKg());
        var locked = state(plant, hub, 10000, List.of(), recipe.requiredTechnologies().stream()
                .filter(id -> !id.equals(recipe.applicationId())).toList(), false);
        var missingInputs = initial.withCommercialHubs(List.of(new CommercialHub("hub", "earth", 0, 10000, 4, 10,
                Map.of("steel", order("steel", 4, 1)))));
        var insolvent = initial.toBuilder().corporations(List.of(new Corporation("corp", "Corp", "empire", "earth",
                "INDUSTRY", 0, List.of("farm"), List.of(), List.of()))).build();
        for (var unavailable : List.of(locked, missingInputs, insolvent))
            assertTrue(processor.process(unavailable, Map.of("farm", 1), Map.of())
                    .industryAccounts().getFirst().producedKg().isEmpty());
        assertTrue(processor.process(initial, Map.of(), Map.of()).industryAccounts().getFirst().producedKg().isEmpty());
        assertTrue(processor.process(initial, Map.of(), Map.of(), Map.of("farm", 1))
                .industryAccounts().getFirst().producedKg().isEmpty());
    }

    private double expectedOutputKg(GameState state, IndustrialFacility facility, int paidWorkers,
                                    String materialId) {
        return expectedOutputKg(state, facility, paidWorkers, materialId, 1.0);
    }

    private double expectedOutputKg(GameState state, IndustrialFacility facility, int paidWorkers,
                                    String materialId, double capacityFraction) {
        var recipe = DevelopedFactory.recipe(facility);
        double batches = ProductionWork.quote(state, facility, paidWorkers).batchesPerDay() * capacityFraction;
        var hub = FacilityMarketAccess.hub(state, facility);
        double wanted = FactoryStaffing.replenishmentKg(state, facility, recipe, hub, materialId, null);
        return Math.min(recipe.outputsKg().getOrDefault(materialId, 0.0) * batches, wanted);
    }

    private double expectedInputCosts(GameState state, IndustrialFacility facility, int paidWorkers) {
        var recipe = IndustryRecipeCatalog.selectAvailableInputOption(
                DevelopedFactory.recipe(facility), FacilityMarketAccess.hub(state, facility));
        double batches = ProductionWork.quote(state, facility, paidWorkers).batchesPerDay();
        var hub = FacilityMarketAccess.hub(state, facility);
        return recipe.inputsKg().entrySet().stream().mapToDouble(input -> {
            var order = hub.activeOrders().get(input.getKey());
            var quote = com.spaceconquest.engine.market.MarketTariffPolicy.quote(state, hub,
                    facility.ownerEntityId(), order.pricePerKg());
            return input.getValue() * batches * quote.totalPricePerKg();
        }).sum();
    }

    private IndustrialFacility facility(String application) {
        var work = ProductionWork.definition(application);
        return com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("farm", "earth", application, "corp",
                IndustrialFacility.PRIVATE_CORPORATE, 1, 100,
                work == null ? "farmer" : work.equipment().operatorProfession(), false, 0.0));
    }

    private IndustrialFacility generationFacility(String id, String application, int generation) {
        var work = ProductionWork.definition(application);
        var facility = new IndustrialFacility(id, "earth", application, "corp", IndustrialFacility.PRIVATE_CORPORATE,
                1, 1000, work.equipment().operatorProfession(), false, 0);
        return com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                facility, Map.of(), Map.of(), generation, 1);
    }

    private GameState requestStock(GameState state, String material, double kg) {
        var hub = state.commercialHubs().getFirst();
        var targets = Map.of(material, new com.spaceconquest.engine.market.HubStockTarget(kg, kg, true));
        var orders = new java.util.HashMap<>(hub.activeOrders());
        orders.putIfAbsent(material, new MarketOrder(material, 0, 0, 2, 0));
        return state.withCommercialHubs(List.of(new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(),
                hub.storageCapacityKg(), hub.currentStoredWeightKg(), hub.logisticsRangeUnits(), orders,
                targets, hub.stockHistory(), hub.reservedTradeFuel())));
    }

    private MarketOrder order(String resource, double supply, double price) {
        return new MarketOrder(resource, supply, 1_000.0, price, 0.0);
    }

    private GameState state(IndustrialFacility facility, CommercialHub hub, double hubCash,
                            List<GeologicalDeposit> deposits, List<String> tech) {
        return state(facility, hub, hubCash, deposits, tech, true);
    }
    private GameState state(IndustrialFacility facility, CommercialHub hub, double hubCash,
                            List<GeologicalDeposit> deposits, List<String> tech, boolean ownsApplication) {
        // These production fixtures own the selected application; missing parent research still blocks it.
        var knowledge = new java.util.ArrayList<>(tech); if (ownsApplication) knowledge.add(facility.applicationId());
        var developmentKnowledge = com.spaceconquest.engine.technology.DevelopmentKnowledge.empty();
        var installation = com.spaceconquest.engine.industry.DevelopedFactory.installation(facility);
        var definition = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(facility.applicationId());
        if (installation != null && definition != null) {
            var generation = definition.generation(installation.sophistication());
            developmentKnowledge = developmentKnowledge.learn("empire", facility.applicationId(), installation.sophistication());
            for (var requirement : generation.productRequirements().entrySet())
                developmentKnowledge = developmentKnowledge.learn("empire", requirement.getKey(), requirement.getValue());
        }
        Empire empire = new Empire("empire", "Empire", "human", "Individualist", 0.0, 0.05,
                List.of("sol"), List.of(), Map.of(), knowledge, List.of());
        Corporation corporation = new Corporation("corp", "Corp", "empire", "earth", "AGRICULTURE",
                500.0, List.of("farm"), List.of(), List.of());
        GameState state = GameState.builder().empires(List.of(empire)).corporations(List.of(corporation))
                .developmentKnowledge(developmentKnowledge)
                .industrialFacilities(List.of(facility)).commercialHubs(List.of(hub))
                .marketAccounts(List.of(new MarketAccount("hub", hubCash)))
                .geologicalDeposits(deposits).build();
        return withNeutralServices(state, "earth");
    }

    private com.spaceconquest.engine.SolarSystem dryIceSystem() {
        var earth = new com.spaceconquest.engine.Planet("earth", "Dry Earth fixture", "", 1e24, 9.81,
                com.spaceconquest.engine.SolarRadiation.AU_KM,
                0, 12742, "terrestrial", "breathable", false, 0, List.of("water_ice"), List.of(), List.of());
        return new com.spaceconquest.engine.SolarSystem("sol", "Sol", "", 0, 0, 0,
                com.spaceconquest.engine.SolarRadiation.SOLAR_MASS_KG,
                1392700, "Yellow", List.of(earth), List.of());
    }

    private GameState withNeutralServices(GameState state, String bodyId) {
        var neutralServices = ServiceDeliveryRecord.empty(bodyId)
                .settleAgainstRequirement(0, 0, 0, 0, 0, 1, 1, state.turn());
        return state.toBuilder().businessLedger(state.businessLedger()
                .withServiceDeliveryRecord(bodyId, neutralServices)).build();
    }

    private GameState applyRestock(GameState state, IndustryMarketProcessor.TurnResult result) {
        return state.toBuilder().empires(result.empires()).corporations(result.corporations())
                .commercialHubs(result.hubs()).marketAccounts(result.marketAccounts())
                .industryAccounts(result.industryAccounts()).businessLedger(result.businessLedger())
                .geologicalDeposits(result.deposits()).wildResourceStocks(result.wildResourceStocks()).build();
    }

    private IndustryMarketProcessor.TurnResult processWithPurchasedOpeningInputs(
            GameState state, Map<String, Integer> workers, Map<String, Double> wages) {
        var restocked = processor.replenishInputs(state, workers, null);
        return processor.process(applyRestock(state.withTurn(state.turn() + 1), restocked), workers, wages);
    }
}
