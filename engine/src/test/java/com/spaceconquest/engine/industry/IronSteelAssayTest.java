package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.market.OrePricing;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class IronSteelAssayTest {
    private static final List<String> APPS = List.of("pyro_iron_smelting", "coal_direct_reduced_iron", "alloy_steel",
            "electric_arc_steelmaking", "pig_iron_refining", "steel_casting_rolling");

    @Test void declaredIronAndSteelRoutesConserveElementsGradesConsumablesAndPaidPartialExecution() throws Exception {
        for (String app : APPS) {
            var reference = recipe(app); var plan = plan(reference, Map.of());
            assertEquals(reference.assayProcess(), DevelopmentKnowledge.definition(app).generation(1).recipe().assayProcess());
            reference.inputsKg().forEach((id, kg) -> assertEquals(kg, plan.recipe().inputsKg().get(id), 1e-6, app + "/input/" + id));
            reference.outputsKg().forEach((id, kg) -> assertEquals(kg, plan.recipe().outputsKg().get(id), 1e-5, app + "/output/" + id));
            assertConserved(plan, hub(reference, Map.of()));
        }
        for (var ore : List.of(new OreAssay(Map.of("Fe", 45.0, "O", 30.0, "Si", 24.0, "Cu", 1.0)),
                OreAssay.standard("iron_ore"), new OreAssay(Map.of("Fe", 85.0, "O", 10.0, "Si", 4.0, "Cu", 1.0)))) {
            for (String first : List.of("pyro_iron_smelting", "coal_direct_reduced_iron")) {
                var initial = recipe(first); var supplies = Map.of("iron_ore", ore); var smelted = plan(initial, supplies);
                assertConserved(smelted, hub(initial, supplies));
                String metal = first.equals("pyro_iron_smelting") ? "pig_iron" : "direct_reduced_iron";
                String fuel = first.equals("pyro_iron_smelting") ? "metallurgical_coke" : "metallurgical_coal";
                double factor = ore.fraction("Fe") / .7;
                assertEquals(initial.outputsKg().get(metal) * factor, smelted.recipe().outputsKg().get(metal), 1e-5);
                assertEquals(initial.inputsKg().get(fuel) * factor, smelted.recipe().inputsKg().get(fuel), 1e-6);
                assertFalse(outputAssay(smelted, metal).sameComposition(OreAssay.standard(metal)),
                        metal + " should reflect the actual iron-ore assay");
                String steelmaking = first.equals("pyro_iron_smelting") ? "alloy_steel" : "electric_arc_steelmaking";
                var nextRecipe = recipe(steelmaking); var nextAssays = Map.of(metal, outputAssay(smelted, metal),
                        "steel_scrap", new OreAssay(Map.of("Fe", 90.0, "C", 1.0, "Cu", 4.0, "Si", 5.0)));
                var steel = plan(nextRecipe, nextAssays); assertConserved(steel, hub(nextRecipe, nextAssays));
                assertFalse(outputAssay(steel, "crude_steel").sameComposition(OreAssay.standard("crude_steel")),
                        "crude steel should retain the actual pig-iron or direct-reduced-iron assay");
                assertTrue(steel.outputsPerBatch().elementsKg("iron_oxide_dust", steel.recipe().outputsKg().get("iron_oxide_dust")).get("Cu") > 0);
                var finishRecipe = recipe("steel_casting_rolling");
                var finished = plan(finishRecipe, Map.of("crude_steel", outputAssay(steel, "crude_steel")));
                assertConserved(finished, hub(finishRecipe, Map.of("crude_steel", outputAssay(steel, "crude_steel"))));
                assertFalse(outputAssay(finished, "steel").sameComposition(OreAssay.standard("steel")),
                        "finished steel should retain the actual crude-steel assay");
                assertFalse(outputAssay(finished, "steel_scrap").sameComposition(OreAssay.standard("steel_scrap")),
                        "steel scrap should retain the actual crude-steel assay");
            }
            assertEquals(ore.fraction("Fe") / .7, OrePricing.gradeFactor("iron_ore", ore, null), 1e-8);
        }
        var pig = new OreAssay(Map.of("Fe", 90.0, "C", 3.0, "Cu", 5.0, "Si", 2.0));
        var pure = plan(recipe("pig_iron_refining"), Map.of("pig_iron", pig));
        assertConserved(pure, hub(recipe("pig_iron_refining"), Map.of("pig_iron", pig)));
        assertFalse(outputAssay(pure, "refined_iron").sameComposition(OreAssay.standard("refined_iron")),
                "refined iron should reflect the actual pig-iron assay");
        assertEquals(recipe("pig_iron_refining").inputsKg().get("oxygen_gas") * .75, pure.recipe().inputsKg().get("oxygen_gas"), 1e-6);
        var dirty = new OreAssay(Map.of("Fe", 94.0, "C", 3.0, "Cu", 2.0, "Si", 1.0));
        var finishing = plan(recipe("steel_casting_rolling"), Map.of("crude_steel", dirty));
        assertConserved(finishing, hub(recipe("steel_casting_rolling"), Map.of("crude_steel", dirty)));
        assertFalse(outputAssay(finishing, "steel").sameComposition(OreAssay.standard("steel")),
                "finished steel should retain the actual crude-steel assay");
        assertFalse(outputAssay(finishing, "steel_scrap").sameComposition(OreAssay.standard("steel_scrap")),
                "steel scrap should retain the actual crude-steel assay");
        assertEquals(20800, Math.round(finishing.outputsPerBatch().elementsKg("iron_oxide_dust",
                finishing.recipe().outputsKg().get("iron_oxide_dust")).get("Cu")));
        paidPartialExecution(pig);
        var copper = recipe("copper_flotation");
        copper.outputsKg().forEach((id, kg) -> assertEquals(kg, plan(copper, Map.of()).recipe().outputsKg().get(id), 1e-5));
    }

    private void paidPartialExecution(OreAssay pig) throws Exception {
        var template = recipe("alloy_steel");
        var custom = Map.of("pig_iron", pig, "steel_scrap", new OreAssay(Map.of("Fe", 97.0, "C", 1.0, "Cu", 2.0)));
        var quoted = plan(template, custom); var market = hub(template, custom); var orders = new TreeMap<>(market.activeOrders());
        var oxygen = orders.get("oxygen_gas"); orders.put("oxygen_gas", oxygen.withSupply(quoted.recipe().inputsKg().get("oxygen_gas") * .25));
        // Factory output is replenishment-driven so this buyer needs demand for crude steel.
        for (String id : quoted.recipe().outputsKg().keySet()) orders.putIfAbsent(id,
                new MarketOrder(id, 0, id.equals("crude_steel") ? 1e8 : 0, 1, 0));
        var inputStock = new TreeMap<String, Double>(); var inputLots = new ArrayList<OreLot>();
        for (String id : quoted.recipe().inputsKg().keySet()) {
            var order = orders.get(id);
            if (order == null) continue;
            inputStock.put(id, order.supplyKg()); inputLots.addAll(order.oreInventory().lots());
            orders.put(id, order.withSupply(0));
        }
        market = new CommercialHub("hub", "earth", 0, 1e14, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders);
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", "alloy_steel", "owner", IndustrialFacility.PUBLIC_STATE,
                1, 1000, "industrial_worker", false, 0));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0, List.of("sol"), List.of(), Map.of(),
                List.of("industrial_production", "electricity", "pyro_iron_smelting", "alloy_steel"), List.of());
        var state = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner)).industrialFacilities(List.of(facility))
                .commercialHubs(List.of(market)).marketAccounts(List.of(new MarketAccount("hub", 0)))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e12)
                        .withInputRestock(inputStock, 0, new OreInventory(inputLots)))).build();
        var preview = IndustryRecipeCatalog.forFacility(state, facility);
        assertEquals(quoted.recipe().inputsKg(), preview.inputsKg());
        assertEquals("", ProductionWork.quote(state, facility, 1000).blocker());
        var result = new IndustryMarketProcessor().process(state, Map.of("factory", 1000), Map.of(), Map.of("factory", 1000),
                Map.of("factory", new ProductionWork.EnergyBudget(template.work().energyKwhPerBatch(), 0)));
        var account = result.industryAccounts().getFirst();
        double batches = (inputStock.get("oxygen_gas") - account.inputStockKg().getOrDefault("oxygen_gas", 0.0))
                / quoted.recipe().inputsKg().get("oxygen_gas");
        assertEquals(.25, batches, .0001);
        assertEquals(Math.round(quoted.recipe().outputsKg().get("crude_steel") * batches),
                Math.round(account.producedKg().get("crude_steel")));
        assertEquals(0, account.inputCostsCredits(), 1e-5,
                "production should consume the previously purchased input buffer without paying twice");
        var remainingOxygen = result.hubs().getFirst().activeOrders().get("oxygen_gas");
        assertEquals(0, remainingOxygen == null ? 0 : remainingOxygen.supplyKg(), 1e-8);
        var steelOrder = result.hubs().getFirst().activeOrders().get("crude_steel");
        assertFalse(steelOrder.oreInventory().assay("crude_steel", steelOrder.supplyKg())
                .sameComposition(OreAssay.standard("crude_steel")),
                "marketed crude steel should preserve its assayed output composition");
        assertEquals(Math.round(template.work().energyKwhPerBatch() * batches),
                Math.round(result.productionEnergyKwh().get("earth")));
    }

    private void assertConserved(AssayProcess.Plan plan, CommercialHub hub) {
        var input = new TreeMap<String, Double>(); var output = new TreeMap<String, Double>();
        for (var source : plan.recipe().inputSources()) {
            var order = hub.activeOrders().get(source.materialId());
            var assay = source.source() == ProcessInput.Source.MARKET && order != null
                    ? order.oreInventory().assay(source.materialId(), order.supplyKg()) : OreAssay.standard(source.materialId());
            assay.elementsKg(source.kgPerBatch()).forEach((e, kg) -> input.merge(e, kg, Double::sum));
        }
        for (var lot : plan.outputsPerBatch().lots()) lot.assay().elementsKg(lot.massKg()).forEach((e, kg) -> output.merge(e, kg, Double::sum));
        var elements = new HashSet<>(input.keySet()); elements.addAll(output.keySet());
        elements.forEach(e -> assertTrue(Math.abs(Math.round(input.getOrDefault(e, 0.0))
                - Math.round(output.getOrDefault(e, 0.0))) <= 1,
                plan.recipe().applicationId() + "/" + e));
    }
    private AssayProcess.Plan plan(IndustryRecipeCatalog.Recipe recipe, Map<String, OreAssay> assays) { return AssayProcess.plan(recipe, hub(recipe, assays)); }
    private IndustryRecipeCatalog.Recipe recipe(String id) { return IndustryRecipeCatalog.find(id); }
    private OreAssay outputAssay(AssayProcess.Plan plan, String id) { return plan.outputsPerBatch().assay(id, plan.recipe().outputsKg().get(id)); }
    private void assertGrade(AssayProcess.Plan plan, String id) { assertTrue(outputAssay(plan, id).sameComposition(OreAssay.standard(id)), id); }
    private CommercialHub hub(IndustryRecipeCatalog.Recipe recipe, Map<String, OreAssay> assays) {
        var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> {
            double stock = kg * 10;
            var inventory = assays.containsKey(id) ? new OreInventory(List.of(new OreLot(id, "feed", stock, assays.get(id)))) : OreInventory.empty();
            orders.put(id, new MarketOrder(id, stock, 0, 1, 0, inventory));
        });
        return new CommercialHub("hub", "earth", 0, 1e14, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders);
    }
}
