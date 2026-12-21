package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.refinement.RefinementProcessor;
import com.spaceconquest.engine.technology.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class IntegratedSteelRouteTest {
    @Test void applicationDefinedIntegratedRouteConservesElementsAndRequiresActualSuppliers() throws Exception {
        var catalog = DataModelLoader.loadTechnologies();
        var materials = DataModelLoader.loadMaterials();
        DevelopmentCatalogValidation.validate(catalog, materials);
        var apps = List.of("metallurgical_coal_mining", "limestone_quarrying", "coke_production",
                "pyro_iron_smelting", "alloy_steel", "pig_iron_refining", "coal_direct_reduced_iron",
                "electric_arc_steelmaking", "graphite_electrode_manufacturing", "steel_casting_rolling");
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0, List.of("sol"),
                List.of(), Map.of(), java.util.stream.Stream.concat(java.util.stream.Stream.of("industrial_production", "electricity"), apps.stream()).toList(), List.of());
        var constructionStock = Map.of(
                "machinery", new MarketOrder("machinery", 1e12, 0, 1, 0),
                "metalworking_tools_l0", new MarketOrder("metalworking_tools_l0", 1e12, 0, 1, 0));
        var hub = new CommercialHub("hub", "earth", 0, 2e12, 2e12, 10, constructionStock);
        var state = GameState.builder().empires(List.of(owner)).solarSystems(DataModelLoader.loadSolarSystems())
                .commercialHubs(List.of(hub)).build();
        for (String app : apps) {
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            var recipe = generation.recipe();
            assertEquals(recipe, IndustryRecipeCatalog.find(app));
            var balance = new HashMap<String, Double>();
            for (var material : materials) {
                double mass = recipe.inputSources().stream().filter(input -> input.materialId().equals(material.id()))
                        .mapToDouble(ProcessInput::kgPerBatch).sum() - recipe.outputsKg().getOrDefault(material.id(), 0.0);
                material.composition().forEach((element, percent) -> balance.merge(element, mass * percent / 100, Double::sum));
            }
            balance.forEach((element, kg) -> assertEquals(0, kg, 1e-5, app + " " + element));
            for (int size = 1; size <= 10; size++) {
                var quote = DevelopedFactory.quote(state, "owner", "earth", app, 1, size, null);
                assertTrue(quote.valid(), quote.blocker());
                assertEquals((long) Math.ceil(generation.equipmentTemplate(app).referenceCrew()
                        * FactorySizing.multiplier(size)), quote.equipment().referenceCrew(), app);
                assertEquals(Math.round(generation.size(1).equipment().getFirst().quantityKg()
                                * FactorySizing.multiplier(size)),
                        quote.equipment().installation().machinery().getFirst().kg(), 1e-4);
            }
            for (var input : recipe.inputSources()) if (input.source() == ProcessInput.Source.DEPOSIT) {
                var deposits = new HashMap<String, GeologicalDeposit>();
                deposits.put("vein", new GeologicalDeposit("vein", "earth", input.materialId(), input.kgPerBatch(), input.kgPerBatch(), 1, true, "owner"));
                assertEquals(1, ProcessInput.maximumBatches(state, "earth", recipe.inputSources(), deposits.values()));
                ProcessInput.consumeDeposits(deposits, "earth", recipe.inputSources(), 1);
                assertEquals(0, ProcessInput.maximumBatches(state, "earth", recipe.inputSources(), deposits.values()));
            }
        }
        var oxygenFurnace = IndustryRecipeCatalog.find("alloy_steel").inputsKg();
        var electricFurnace = IndustryRecipeCatalog.find("electric_arc_steelmaking").inputsKg();
        var finishing = IndustryRecipeCatalog.find("steel_casting_rolling").inputsKg();
        assertTrue(oxygenFurnace.getOrDefault("pig_iron", 0.0) > oxygenFurnace.getOrDefault("steel_scrap", 0.0));
        assertTrue(electricFurnace.getOrDefault("direct_reduced_iron", 0.0) > 0);
        assertTrue(electricFurnace.getOrDefault("steel_scrap", 0.0) > 0);
        double freshIronCharge = oxygenFurnace.getOrDefault("pig_iron", 0.0)
                + electricFurnace.getOrDefault("direct_reduced_iron", 0.0);
        double recoveredScrapCharge = oxygenFurnace.getOrDefault("steel_scrap", 0.0)
                + electricFurnace.getOrDefault("steel_scrap", 0.0);
        assertTrue(freshIronCharge > recoveredScrapCharge, "Fresh iron remains the larger steelmaking feed");
        assertTrue(finishing.containsKey("crude_steel"));
        assertFalse(finishing.containsKey("steel_scrap"), "Finishing requires crude steel from both fresh and recycled feed routes");
        var stock = new HashMap<String, Double>();
        stock.put("metallurgical_coal", IndustryRecipeCatalog.find("metallurgical_coal_mining").outputsKg().get("metallurgical_coal"));
        stock.put("limestone", IndustryRecipeCatalog.find("limestone_quarrying").outputsKg().get("limestone"));
        stock.put("iron_ore", 1370000.0); stock.put("steel_scrap", 125000.0); stock.put("crude_steel", 40000.0);
        stock.put("oxygen_gas", IndustryRecipeCatalog.find("alloy_steel").inputsKg().get("oxygen_gas"));
        var processor = new RefinementProcessor();
        for (String app : List.of("coke_production", "pyro_iron_smelting", "alloy_steel", "steel_casting_rolling")) {
            var recipe = IndustryRecipeCatalog.find(app);
            assertFalse(recipe.inputsKg().containsKey("carbon"), "Graphite must not replace coal or coke");
            var projected = recipe.factory().refinement(app, recipe);
            assertFalse(processor.processRecipeExecution(projected, Map.of("carbon", 1e9), recipe.powerDrawKw(), 9.81, 1).isSuccessful());
            var result = processor.processRecipeExecution(projected, stock, recipe.powerDrawKw(), 9.81, 1);
            assertTrue(result.isSuccessful(), result.failureReason());
            result.consumedInputsKg().forEach((id, kg) -> stock.merge(id, -kg, Double::sum));
            result.producedOutputsKg().forEach((id, kg) -> stock.merge(id, kg, Double::sum));
            result.producedByproductsKg().forEach((id, kg) -> stock.merge(id, kg, Double::sum));
        }
        assertEquals(1000000, stock.get("steel"), 1e-8);
        assertEquals(35000, stock.get("steel_scrap"), 1e-8);
        assertEquals(0, stock.get("metallurgical_coke"), 1e-8);
        assertEquals(0, stock.get("pig_iron"), 1e-8);
        assertEquals(0, stock.get("limestone"), 1e-8);
        assertTrue(stock.get("ironmaking_slag") > 0 && stock.get("steelmaking_slag") > 0);
        var blast = IndustryRecipeCatalog.find("pyro_iron_smelting");
        assertFalse(ProcessInput.environmentAvailable(GameState.builder().build(), "vacuum", blast.inputSources()));
        var pureIron = IndustryRecipeCatalog.find("pig_iron_refining");
        var refined = processor.processRecipeExecution(pureIron.factory().refinement("Iron", pureIron), pureIron.inputsKg(), pureIron.powerDrawKw(), 9.81, 1);
        assertTrue(refined.isSuccessful(), refined.failureReason());
        assertEquals(980000, refined.producedOutputsKg().get("refined_iron"));
    }
}
