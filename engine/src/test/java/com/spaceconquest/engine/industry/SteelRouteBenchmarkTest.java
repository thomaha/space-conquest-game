package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.industry.refinement.RefinementProcessor;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SteelRouteBenchmarkTest {
    @Test void routeTotalsMatchTheCrudeSteelBenchmarksWithoutChargingOreTwice() {
        var bf = recipe("pyro_iron_smelting"); var bof = recipe("alloy_steel");
        assertEquals(1370000, bf.inputsKg().get("iron_ore"));
        assertEquals(780000, recipe("coke_production").inputsKg().get("metallurgical_coal"));
        assertEquals(270000, bf.inputsKg().get("limestone") + bof.inputsKg().get("limestone"));
        assertEquals(125000, bof.inputsKg().get("steel_scrap"));
        assertEquals(585000, bf.inputsKg().get("metallurgical_coke"));
        assertEquals(bf.outputsKg().get("pig_iron"), bof.inputsKg().get("pig_iron"));
        var dri = recipe("coal_direct_reduced_iron"); var eaf = recipe("electric_arc_steelmaking");
        assertEquals(586000, dri.inputsKg().get("iron_ore"));
        assertEquals(150000, dri.inputsKg().get("metallurgical_coal"));
        assertEquals(88000, eaf.inputsKg().get("limestone"));
        assertEquals(710000, eaf.inputsKg().get("steel_scrap"));
        assertFalse(eaf.inputsKg().containsKey("iron_ore"));
        assertEquals(dri.outputsKg().get("direct_reduced_iron"), eaf.inputsKg().get("direct_reduced_iron"));
        assertEquals(2300 / .0036, dri.work().energyKwhPerBatch() + eaf.work().energyKwhPerBatch(), 1e-6);
        for (var recipe : List.of(bof, eaf)) assertEquals(1000000, recipe.outputsKg().get("crude_steel"));
    }

    @Test void eafConsumesFiniteScrapElectrodesOxygenAndDriBeforeCastingCreatesRealProcessScrap() {
        var inventory = new HashMap<>(Map.of("iron_ore", 586000.0, "metallurgical_coal", 150000.0,
                "steel_scrap", 710000.0, "limestone", 88000.0, "graphite_electrodes", 2000.0,
                "oxygen_gas", recipe("electric_arc_steelmaking").inputsKg().get("oxygen_gas")));
        execute("coal_direct_reduced_iron", inventory);
        execute("electric_arc_steelmaking", inventory);
        assertEquals(1000000, inventory.get("crude_steel"), 1e-6);
        assertFalse(inventory.containsKey("steel"));
        for (String id : List.of("iron_ore", "metallurgical_coal", "limestone", "steel_scrap", "direct_reduced_iron", "graphite_electrodes"))
            assertEquals(0, inventory.get(id), 1e-6, id);
        for (String app : List.of("alloy_steel", "electric_arc_steelmaking")) {
            var r = recipe(app); var projected = r.factory().refinement(app, r);
            var noScrap = new HashMap<>(r.inputsKg()); noScrap.remove("steel_scrap");
            assertFalse(new RefinementProcessor().processRecipeExecution(projected, noScrap, r.powerDrawKw(), 9.81, 1).isSuccessful());
            var partialPower = new RefinementProcessor().processRecipeExecution(projected, projected.inputMaterialsKg(), projected.powerDrawKw() / 2, 9.81, 1);
            assertTrue(partialPower.isSuccessful());
            var fullPower = new RefinementProcessor().processRecipeExecution(projected, projected.inputMaterialsKg(), projected.powerDrawKw(), 9.81, 1);
            String output = partialPower.producedOutputsKg().keySet().iterator().next();
            assertEquals(0.5, partialPower.producedOutputsKg().get(output)
                    / fullPower.producedOutputsKg().get(output), 1e-9);
        }
        assertTrue(inventory.get("iron_oxide_dust") > 0);
        execute("steel_casting_rolling", inventory);
        assertEquals(0, inventory.get("crude_steel"), 1e-6);
        assertEquals(980000, inventory.get("steel"), 1e-6);
        assertEquals(20000, inventory.get("steel_scrap"), 1e-6);
        var finish = recipe("steel_casting_rolling");
        assertFalse(new RefinementProcessor().processRecipeExecution(finish.factory().refinement("Finish", finish),
                Map.of(), finish.powerDrawKw(), 9.81, 1).isSuccessful());
    }

    private static IndustryRecipeCatalog.Recipe recipe(String app) { return IndustryRecipeCatalog.find(app); }

    private void execute(String app, Map<String, Double> inventory) {
        var recipe = recipe(app);
        var result = new RefinementProcessor().processRecipeExecution(recipe.factory().refinement(app, recipe), inventory, recipe.powerDrawKw(), 9.81, 1);
        assertTrue(result.isSuccessful(), app + ": " + result.failureReason());
        result.consumedInputsKg().forEach((id, kg) -> inventory.merge(id, -kg, Double::sum));
        result.producedOutputsKg().forEach((id, kg) -> inventory.merge(id, kg, Double::sum));
        result.producedByproductsKg().forEach((id, kg) -> inventory.merge(id, kg, Double::sum));
        inventory.forEach((id, kg) -> assertTrue(kg >= -1e-6, id));
    }
}
