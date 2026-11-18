package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HouseholdGoodsRecipeTest {
    @Test void householdBillsConserveEveryElementAndChargeActualPurchasedInputs() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : List.of("consumer_goods_mfg", "luxury_goods_mfg", "consumer_goods_refurbishment", "luxury_goods_refurbishment",
                "household_wastewater_treatment", "household_water_polishing", "household_sewage_containment")) {
            var recipe = IndustryRecipeCatalog.find(app);
            assertEquals(recipe, DevelopmentKnowledge.definition(app).generation(1).recipe());
            var initial = world(app);
            var result = execute(initial, app);
            var account = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), 1e-6));
            var in = new TreeMap<String, Double>(); var out = new TreeMap<String, Double>();
            recipe.inputsKg().forEach((id, kg) -> OreAssay.standard(id).elementsKg(kg)
                    .forEach((e, amount) -> in.merge(e, amount, Double::sum)));
            account.producedKg().forEach((id, kg) -> OreAssay.standard(id).elementsKg(kg)
                    .forEach((e, amount) -> out.merge(e, amount, Double::sum)));
            var elements = new HashSet<>(in.keySet()); elements.addAll(out.keySet());
            elements.forEach(e -> assertEquals(in.getOrDefault(e, 0.0), out.getOrDefault(e, 0.0), 1e-7, app + "/" + e));
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-6);
            assertTrue(account.operatingCashCredits() < initial.industryAccounts().getFirst().operatingCashCredits());
            recipe.inputsKg().forEach((id, kg) -> assertEquals(0, result.hubs().getFirst()
                    .activeOrders().get(id).supplyKg(), 1e-6, id));
        }
    }

    @Test void basicContainmentRequiresPaidFiniteInputsAndStopsAtItsRetainedStorageLimit() throws Exception {
        String app = "household_sewage_containment"; String output = "contained_domestic_effluent";
        var recipe = IndustryRecipeCatalog.find(app); var state = world(app);
        double capacity = recipe.factory().retainedOutputCapacityKg();
        var old = new IndustryAccount("factory", Map.of(output, capacity - 500_000), Map.of(), Map.of(),
                0, 0, 0, 0, 0, 0).withOperatingCash(1e9);
        state = state.withIndustryAccounts(List.of(old));
        var result = execute(state, app); var account = result.industryAccounts().getFirst();
        assertEquals(500_000, account.producedKg().get(output), 1e-6);
        assertEquals(capacity, account.unsoldStockKg().get(output), 1e-6);
        assertEquals(250, result.productionEnergyKwh().get("earth"), 1e-6);
        assertEquals(500_000, result.hubs().getFirst().activeOrders().get("household_wastewater").supplyKg(), 1e-6);
        assertTrue(account.inputCostsCredits() > 0);
        var full = state.withIndustryAccounts(result.industryAccounts()).withCommercialHubs(result.hubs());
        assertEquals(0, FactoryOutputStorage.maximumBatches(full, full.industrialFacilities().getFirst(), recipe));
        assertTrue(execute(full, app).industryAccounts().getFirst().producedKg().isEmpty());
        var forecast = new com.spaceconquest.engine.market.MarketDemandProcessor().refresh(full, List.of()).getFirst();
        assertEquals(0, forecast.activeOrders().get("household_wastewater").demandKg());
        assertEquals(0, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("household_wastewater"));
    }

    @Test void domesticReuseRequiresBothStagesFiniteReagentsAndCompatibleFeed() throws Exception {
        var treatment = IndustryRecipeCatalog.find("household_wastewater_treatment");
        assertFalse(treatment.outputsKg().containsKey("purified_water"));
        assertEquals(950, treatment.outputsKg().get("reclaimed_household_water"));
        assertEquals(990, IndustryRecipeCatalog.find("household_water_polishing").outputsKg().get("purified_water"));
        var apps = DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream()).toList();
        assertTrue(apps.stream().filter(a -> a.id().equals("household_water_polishing")).findFirst().orElseThrow()
                .requiredTechnologies().contains("household_wastewater_treatment"));
        for (String app : List.of("household_wastewater_treatment", "household_water_polishing")) {
            var recipe = IndustryRecipeCatalog.find(app);
            for (String missing : recipe.inputsKg().keySet()) {
                var initial = world(app); var hub = initial.commercialHubs().getFirst();
                var orders = new TreeMap<>(hub.activeOrders()); orders.remove(missing);
                initial = initial.withCommercialHubs(List.of(hub.withInventory(0,
                        orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
                assertTrue(execute(initial, app).industryAccounts().getFirst().producedKg().isEmpty(), app + "/" + missing);
            }
            var initial = world(app); var hub = initial.commercialHubs().getFirst();
            String feed = app.equals("household_water_polishing") ? "reclaimed_household_water" : "household_wastewater";
            var orders = new TreeMap<>(hub.activeOrders());
            orders.put(feed, orders.get(feed).withInventory(new OreInventory(List.of(
                    new OreLot(feed, "incompatible", 1000, new OreAssay(Map.of("Cu", 100.0)))))));
            initial = initial.withCommercialHubs(List.of(hub.withInventory(0, hub.currentStoredWeightKg(), orders)));
            assertTrue(execute(initial, app).industryAccounts().getFirst().producedKg().isEmpty());
        }
    }

    @Test void actualTreatedLotsSupplyAPaidPolishingRunWithFiniteRecovery() throws Exception {
        var first = execute(world("household_wastewater_treatment"), "household_wastewater_treatment");
        var producer = first.industryAccounts().getFirst();
        var treated = producer.oreInventory().take("reclaimed_household_water", 950,
                producer.unsoldStockKg().getOrDefault("reclaimed_household_water", 0.0));
        assertEquals(950, treated.massKg("reclaimed_household_water"), 1e-9);
        var second = world("household_water_polishing"); var hub = second.commercialHubs().getFirst();
        var orders = new TreeMap<>(hub.activeOrders());
        orders.put("reclaimed_household_water", new MarketOrder("reclaimed_household_water", 950, 0, 1, 0,
                treated.take("reclaimed_household_water", 950, 950)));
        second = second.withCommercialHubs(List.of(hub.withInventory(0, 951, orders)));
        var result = execute(second, "household_water_polishing");
        assertEquals(940.5, result.industryAccounts().getFirst().producedKg().get("purified_water"), 1e-7);
        assertEquals(380, result.productionEnergyKwh().get("earth"), 1e-7);
        assertEquals(.05, result.hubs().getFirst().activeOrders().get("activated_carbon").supplyKg(), 1e-7);
        assertTrue(result.industryAccounts().getFirst().inputCostsCredits() > 0);
    }

    @Test void ordinaryGoodsNeedNoRareEarthsAndLuxuryStopsWithoutItsPreciousComponents() throws Exception {
        var ordinary = IndustryRecipeCatalog.find("consumer_goods_mfg");
        assertFalse(ordinary.inputsKg().containsKey("refined_rare_earths"));
        assertFalse(ordinary.inputsKg().containsKey("gold"));
        assertTrue(execute(world(ordinary.applicationId()), ordinary.applicationId()).industryAccounts().getFirst()
                .producedKg().getOrDefault("consumer_goods", 0.0) > 0);
        var luxury = IndustryRecipeCatalog.find("luxury_goods_mfg");
        for (String missing : List.of("precious_metal_contacts", "refined_rare_earths", "gold", "silver")) {
            assertTrue(luxury.inputsKg().get(missing) > 0);
            var initial = world(luxury.applicationId()); var hub = initial.commercialHubs().getFirst();
            var orders = new HashMap<>(hub.activeOrders()); orders.remove(missing);
            initial = initial.withCommercialHubs(List.of(hub.withInventory(0,
                    orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
            assertEquals(0, execute(initial, luxury.applicationId()).industryAccounts().getFirst()
                    .producedKg().getOrDefault("luxury_goods", 0.0), 1e-6, missing);
        }
        assertTrue(OreAssay.standard("luxury_goods").massPercent().containsKey("Au"));
        assertTrue(OreAssay.standard("luxury_goods").massPercent().containsKey("Ag"));
        assertTrue(OreAssay.standard("luxury_goods").massPercent().containsKey("Nd"));
        for (String app : List.of("consumer_goods_refurbishment", "luxury_goods_refurbishment")) {
            var initial = world(app); var hub = initial.commercialHubs().getFirst();
            initial = initial.withCommercialHubs(List.of(hub.withInventory(0, 0, Map.of())));
            assertTrue(execute(initial, app).industryAccounts().getFirst().producedKg().isEmpty(),
                    "No refurbishment output without finite discarded goods");
            var altered = world(app); var original = altered.commercialHubs().getFirst();
            var orders = new TreeMap<>(original.activeOrders());
            String feed = orders.keySet().iterator().next();
            orders.put(feed, orders.get(feed).withInventory(new OreInventory(List.of(
                    new OreLot(feed, "incompatible:all-copper", 1_000, new OreAssay(Map.of("Cu", 100.0)))))));
            altered = altered.withCommercialHubs(List.of(original.withInventory(0, 1_000, orders)));
            assertTrue(execute(altered, app).industryAccounts().getFirst().producedKg().isEmpty(),
                    "Incompatible feed must not create missing precious metals or polymers");
        }
    }

    @Test void timberGoodsProductionAndRefurbishmentPreserveTheChosenRouteAssay() throws Exception {
        var baseRecipe = IndustryRecipeCatalog.find("consumer_goods_mfg");
        var timberRoute = baseRecipe.inputOptions().stream()
                .filter(option -> option.id().equals("timber_furnishings")).findFirst().orElseThrow();
        var producing = world(baseRecipe.applicationId());
        var producerHub = producing.commercialHubs().getFirst();
        var timberOrders = new TreeMap<String, MarketOrder>();
        timberOrders.put("consumer_goods", new MarketOrder("consumer_goods", 0, 1_000, 1, 0));
        timberRoute.materialsKg().forEach((id, kg) -> timberOrders.put(id,
                new MarketOrder(id, kg, 0, 1, 0)));
        producing = producing.withCommercialHubs(List.of(producerHub.withInventory(0,
                timberRoute.materialsKg().values().stream().mapToDouble(Double::doubleValue).sum(), timberOrders)));
        var generationRecipe = DevelopmentKnowledge.definition(baseRecipe.applicationId()).generation(1).recipe();
        assertEquals(timberRoute.materialsKg(), IndustryRecipeCatalog
                .selectAvailableInputOption(generationRecipe, producing.commercialHubs().getFirst()).inputsKg());

        var producedResult = execute(producing, baseRecipe.applicationId());
        var made = producedResult.industryAccounts().getFirst();
        assertTrue(made.producedKg().getOrDefault("consumer_goods", 0.0) > 0);
        var consumedGoodsOrder = producedResult.hubs().getFirst().activeOrders().get("consumer_goods");
        var totalGoodsInventory = made.oreInventory().plus(consumedGoodsOrder.oreInventory());
        var madeAssay = totalGoodsInventory.assay("consumer_goods", made.producedKg().get("consumer_goods"));
        assertAssayEquals(new OreAssay(timberRoute.outputAssays().get("consumer_goods")), madeAssay);

        var refurbishment = world("consumer_goods_refurbishment");
        var refurbHub = refurbishment.commercialHubs().getFirst();
        var refurbishmentOrders = new TreeMap<>(refurbHub.activeOrders());
        refurbishmentOrders.put("consumer_goods", new MarketOrder("consumer_goods", 0, 900, 1, 0));
        refurbishmentOrders.put("discarded_consumer_goods", new MarketOrder("discarded_consumer_goods", 0, 0, 1, 0));
        var discarded = new MarketOrder("discarded_consumer_goods", 1_000, 0, 1, 0,
                new OreInventory(List.of(new OreLot("discarded_consumer_goods", "timber-goods", 1_000, madeAssay))));
        refurbishmentOrders.put("discarded_consumer_goods", discarded);
        refurbishment = refurbishment.withCommercialHubs(List.of(refurbHub.withInventory(0, 1_000,
                refurbishmentOrders)));

        var refurbishedResult = execute(refurbishment, "consumer_goods_refurbishment");
        var refurbished = refurbishedResult.industryAccounts().getFirst();
        assertEquals(900, refurbished.producedKg().get("consumer_goods"), 1e-6);
        var refurbishedHubOrder = refurbishedResult.hubs().getFirst().activeOrders().get("consumer_goods");
        var refurbishedInventory = refurbished.oreInventory().plus(refurbishedHubOrder.oreInventory());
        var refurbishedAssay = refurbishedInventory.assay("consumer_goods", 900);
        assertAssayEquals(madeAssay, refurbishedAssay);
    }

    private void assertAssayEquals(OreAssay expected, OreAssay actual) {
        expected.massPercent().forEach((element, percent) ->
                assertEquals(percent, actual.massPercent().get(element), 1e-8, element));
    }

    private GameState world(String app) throws Exception {
        var recipe = IndustryRecipeCatalog.find(app);
        var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        var known = new ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(t -> { known.add(t.id()); t.applications().forEach(a -> known.add(a.id())); });
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0,
                List.of("sol"), List.of(), Map.of(), known, List.of());
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", app, "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0));
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .industrialFacilities(List.of(facility)).commercialHubs(List.of(new CommercialHub("hub", "earth", 0,
                        1e9, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders)))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e9)))
                .marketAccounts(List.of(new MarketAccount("hub", 0))).build();
    }

    private IndustryMarketProcessor.TurnResult execute(GameState state, String app) {
        return new IndustryMarketProcessor().process(state, Map.of("factory", 10), Map.of(), Map.of("factory", 10),
                Map.of("factory", new ProductionWork.EnergyBudget(IndustryRecipeCatalog.find(app).work().energyKwhPerBatch(), 0)));
    }
}
