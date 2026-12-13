package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.market.OrePricing;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LeadIndustryTest {
    private static final List<String> APPS = List.of("lead_ore_extraction", "lead_ore_flotation",
            "lead_concentrate_roasting", "lead_bullion_smelting", "lead_refining", "lead_dioxide_manufacturing",
            "lead_acid_battery_manufacturing", "lead_battery_dismantling", "lead_battery_electrolyte_recovery",
            "secondary_lead_smelting", "lead_scrap_remelting");

    @Test void leadConcentrateRoastingUsesAmbientOxygenWithoutBuyingIt() throws Exception {
        var state = world("lead_concentrate_roasting");
        var recipe = IndustryRecipeCatalog.forFacility(state, state.industrialFacilities().getFirst());
        assertFalse(recipe.inputsKg().containsKey("oxygen_gas"));
        assertTrue(recipe.inputSources().stream().anyMatch(input -> input.source() == ProcessInput.Source.AMBIENT_ATMOSPHERE
                && input.materialId().equals("oxygen_gas")));
        var account = execute(state, "lead_concentrate_roasting").industryAccounts().getFirst();
        recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), 1e-3, id));
        assertConserved(state, recipe, account);
    }

    @Test void leadDioxideRouteUsesWaterAndCapturesHydrogen() throws Exception {
        var state = world("lead_dioxide_manufacturing");
        var recipe = IndustryRecipeCatalog.forFacility(state, state.industrialFacilities().getFirst());
        assertFalse(recipe.inputsKg().containsKey("oxygen_gas"));
        assertEquals(8858.49210226348, recipe.inputsKg().get("purified_water"), 1e-6);
        var account = execute(state, "lead_dioxide_manufacturing").industryAccounts().getFirst();
        recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), 1e-3, id));
        assertTrue(account.producedKg().containsKey("hydrogen_gas"));
        assertConserved(state, recipe, account);
    }

    @Test void leadRoutesConserveActualOreAndBatteryElementsWithFiniteRecovery() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var state = world(app); var declaredRecipe = recipe(app);
            var recipe = IndustryRecipeCatalog.forFacility(state, state.industrialFacilities().getFirst());
            var result = execute(state, app);
            var account = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), 1e-3, app + "/" + id));
            assertConserved(state, recipe, account);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-3, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1); assertEquals(declaredRecipe, generation.recipe(), app);
            assertEquals(1000, recipe.work().equipment().referenceCrew());
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10), generation.size(10).materialsKg().get(id), .01));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10), generation.size(10).equipment().getFirst().quantityKg(), .01);
            if (recipe.extractsDeposit()) assertEquals(0, result.deposits().getFirst().remainingVolumeKg(), 1e-6);
        }
        var dioxideRecipe = recipe("lead_dioxide_manufacturing");
        assertFalse(dioxideRecipe.inputsKg().containsKey("oxygen_gas"));
        assertEquals(8858.49210226348, dioxideRecipe.inputsKg().get("purified_water"), 1e-6);
        assertEquals(974.43413124898, dioxideRecipe.outputsKg().get("hydrogen_gas"), 1e-6);
        assertEquals(102000, OreAssay.standard("spent_lead_acid_batteries").elementsKg(170000).get("Pb"), 1e-6);
        assertEquals(100000, recipe("secondary_lead_smelting").outputsKg().get("refined_lead"));
        verifyAssaysAndShortages();
        var opening = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        for (String app : APPS.subList(0, 7)) {
            var facility = opening.industrialFacilities().stream().filter(f -> f.id().startsWith("opening:terran_confederation:") && f.applicationId().equals(app)).findFirst().orElseThrow();
            assertTrue(DevelopedFactory.canOperate(opening, facility), app);
            var hub = opening.commercialHubs().stream().filter(h -> h.entityId().equals(facility.planetId())).findFirst().orElseThrow();
            recipe(app).inputsKg().keySet().forEach(id -> assertTrue(hub.activeOrders().get(id).supplyKg() > 0, app + "/" + id));
        }
    }

    private void verifyAssaysAndShortages() throws Exception {
        double leanPrice = 0;
        for (double grade : List.of(2.0, 8.0)) {
            var state = world("lead_ore_flotation"); var orders = orders(state); var order = orders.get("lead_ore");
            var fractions = new TreeMap<>(OreAssay.standard("lead_ore").massPercent());
            fractions.put("Pb", grade); fractions.put("Ag", .00001); fractions.put("O", fractions.get("O") + 4 - grade + .005 - .00001);
            var assay = new OreAssay(fractions);
            orders.put("lead_ore", order.withInventory(new OreInventory(List.of(new OreLot("lead_ore", "assayed", order.supplyKg(), assay)))));
            state = withOrders(state, orders); var account = execute(state, "lead_ore_flotation").industryAccounts().getFirst();
            double concentrate = account.producedKg().get("lead_concentrate");
            assertTrue(AssayProductionTestAssertions.plannedElementKg(state,
                    IndustryRecipeCatalog.forFacility(state, state.industrialFacilities().getFirst()), account,
                    "lead_concentrate", "Pb") > 0);
            assertConserved(state, IndustryRecipeCatalog.forFacility(state, state.industrialFacilities().getFirst()), account);
            double value = OrePricing.gradeFactor("lead_ore", assay, null);
            if (grade == 2) { leanPrice = value; assertTrue(OrePricing.value("lead_ore", assay, null) > 0); }
            else assertTrue(value > leanPrice);
            var roast = world("lead_concentrate_roasting"); var roastOrders = orders(roast);
            var feed = roastOrders.get("lead_concentrate");
            roastOrders.put("lead_concentrate", feed.withInventory(new OreInventory(List.of(new OreLot("lead_concentrate", "assayed", feed.supplyKg(), account.oreInventory().assay("lead_concentrate", concentrate))))));
            roast = withOrders(roast, roastOrders); var roasted = execute(roast, "lead_concentrate_roasting").industryAccounts().getFirst();
            assertTrue(roasted.producedKg().get("lead_calcine") > 0);
            assertConserved(roast, IndustryRecipeCatalog.forFacility(roast, roast.industrialFacilities().getFirst()), roasted);
        }
        var state = world("secondary_lead_smelting"); var orders = orders(state); var soda = orders.get("soda_ash");
        orders.put("soda_ash", soda.withSupply(soda.supplyKg() * .25));
        var result = execute(withOrders(state, orders), "secondary_lead_smelting");
        assertEquals(25000, result.industryAccounts().getFirst().producedKg().get("refined_lead"), 1e-3);
        assertEquals(10000, result.productionEnergyKwh().get("earth"), 1e-3);
        for (String app : List.of("lead_battery_dismantling", "secondary_lead_smelting", "lead_scrap_remelting")) {
            state = world(app); orders = orders(state); orders.clear();
            assertTrue(execute(withOrders(state, orders), app).industryAccounts().getFirst().producedKg().isEmpty());
        }
        state = world("lead_refining"); orders = orders(state); orders.remove("lead_bullion");
        orders.put("lead_ore", new MarketOrder("lead_ore", 3000000, 0, 1, 0));
        assertTrue(execute(withOrders(state, orders), "lead_refining").industryAccounts().getFirst().producedKg().isEmpty());
    }
    private void assertConserved(GameState state, IndustryRecipeCatalog.Recipe recipe, IndustryAccount account) {
        if (recipe.assayProcess() != null) {
            AssayProductionTestAssertions.assertMatchesDeclaredPlan(state, recipe, account);
            return;
        }
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        for (var source : recipe.inputSources()) {
            var order = state.commercialHubs().getFirst().activeOrders().get(source.materialId());
            var assay = source.source() != ProcessInput.Source.MARKET ? OreAssay.standard(source.materialId())
                    : order.oreInventory().assay(source.materialId(), order.supplyKg());
            assay.elementsKg(source.kgPerBatch()).forEach((element, kg) -> inputs.merge(element, kg, Double::sum));
        }
        account.producedKg().forEach((id, kg) -> account.oreInventory().assay(id, kg).elementsKg(kg).forEach((element, amount) -> outputs.merge(element, amount, Double::sum)));
        if (account.refineryState().latestReceipt() != null) account.refineryState().latestReceipt().residue().elementsKg()
                .forEach((element, kg) -> outputs.merge(element, kg, Double::sum));
        var elements = new HashSet<>(inputs.keySet()); elements.addAll(outputs.keySet());
        elements.forEach(e -> assertEquals(inputs.getOrDefault(e, 0.0), outputs.getOrDefault(e, 0.0), 1e-4, recipe.applicationId() + "/" + e));
    }

    private GameState world(String app) throws Exception {
        var recipe = recipe(app); var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        var known = new ArrayList<>(APPS); known.addAll(List.of("electricity", "industrial_production",
                "ferrochromium_smelting", "ferromanganese_smelting", "surface_water_treatment"));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", app, "owner", IndustrialFacility.PUBLIC_STATE,
                1, 1000, recipe.work().equipment().operatorProfession(), false, 0));
        var deposits = recipe.inputSources().stream().filter(i -> i.source() == ProcessInput.Source.DEPOSIT)
                .map(i -> new GeologicalDeposit(i.materialId(), "earth", i.materialId(), i.kgPerBatch(), i.kgPerBatch(), 1, true, "owner")).toList();
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner)).industrialFacilities(List.of(facility))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e14, recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 10, orders)))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e12))).geologicalDeposits(deposits)
                .marketAccounts(List.of(new MarketAccount("hub", 0))).build();
    }

    private Map<String, MarketOrder> orders(GameState state) { return new TreeMap<>(state.commercialHubs().getFirst().activeOrders()); }
    private GameState withOrders(GameState state, Map<String, MarketOrder> orders) {
        var hub = state.commercialHubs().getFirst();
        return state.withCommercialHubs(List.of(hub.withInventory(state.turn(), orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
    }
    private IndustryMarketProcessor.TurnResult execute(GameState state, String app) {
        return new IndustryMarketProcessor().process(state, Map.of("factory", 1000), Map.of(), Map.of("factory", 1000),
                Map.of("factory", new ProductionWork.EnergyBudget(recipe(app).work().energyKwhPerBatch(), 0)));
    }
    private IndustryRecipeCatalog.Recipe recipe(String app) { return IndustryRecipeCatalog.find(app); }
}
