package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.industry.refinement.RefinementProcessor;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SteelRouteBenchmarkTest {
    @Test void routeTotalsMatchTheCrudeSteelBenchmarksWithoutChargingOreTwice() {
        var bf = recipe("pyro_iron_smelting"); var bof = recipe("alloy_steel");
        var coke = recipe("coke_production");
        assertEquals(1370000, bf.inputsKg().get("iron_ore"));
        assertEquals(780000, coke.inputsKg().get("metallurgical_coal"));
        assertEquals(65, coke.workersPerBatch());
        assertEquals(13000, coke.work().energyKwhPerBatch());
        assertEquals(Map.of("industrial_worker", 32, "technician", 16,
                "engineer", 7, "service_worker", 10), coke.work().equipment().referenceWorkersByProfession());
        assertEquals(385, bf.workersPerBatch());
        assertEquals(Map.of("industrial_worker", 202, "technician", 110,
                "engineer", 33, "service_worker", 40), bf.work().equipment().referenceWorkersByProfession());
        var integratedCrew = new HashMap<String, Integer>(bf.work().equipment().referenceWorkersByProfession());
        coke.work().equipment().referenceWorkersByProfession().forEach((profession, workers) ->
                integratedCrew.merge(profession, workers, Integer::sum));
        assertEquals(Map.of("industrial_worker", 234, "technician", 126,
                "engineer", 40, "service_worker", 50), integratedCrew);
        assertEquals(450, bf.workersPerBatch() + coke.workersPerBatch());
        assertEquals(270000, bf.inputsKg().get("limestone") + bof.inputsKg().get("limestone"));
        assertEquals(125000, bof.inputsKg().get("steel_scrap"));
        assertEquals(585000, bf.inputsKg().get("metallurgical_coke"));
        assertEquals(26000, bof.work().energyKwhPerBatch());
        assertEquals(1083, bof.powerDrawKw());
        assertEquals(bf.outputsKg().get("pig_iron"), bof.inputsKg().get("pig_iron"));
        assertEquals(Map.of("industrial_worker", 500, "technician", 250,
                "engineer", 100, "service_worker", 150),
                bof.work().equipment().referenceWorkersByProfession());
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

    @Test void fullRateBofQuoteShowsWhetherCurrentCrudeSteelReferencePriceCoversTheLine() throws Exception {
        var state = com.spaceconquest.engine.economy.BusinessTestWorld.create("alloy_steel");
        var facility = state.industrialFacilities().stream()
                .filter(value -> "alloy_steel".equals(value.applicationId())).findFirst().orElseThrow();
        var hub = state.commercialHubs().getFirst();
        var orders = new HashMap<>(hub.activeOrders());
        orders.put("pig_iron", new com.spaceconquest.engine.MarketOrder("pig_iron", 1e9, 0, .50, 0));
        orders.put("steel_scrap", new com.spaceconquest.engine.MarketOrder("steel_scrap", 1e9, 0, .395, 0));
        orders.put("oxygen_gas", new com.spaceconquest.engine.MarketOrder("oxygen_gas", 1e9, 0, .065, 0));
        orders.put("limestone", new com.spaceconquest.engine.MarketOrder("limestone", 1e9, 0, .03, 0));
        orders.put("crude_steel", new com.spaceconquest.engine.MarketOrder("crude_steel", 0, 1_000_000, .68, 0));
        var stocked = hub.withInventory(state.turn(), orders.values().stream()
                .mapToDouble(com.spaceconquest.engine.MarketOrder::supplyKg).sum(), orders);
        state = state.toBuilder().empires(state.empires().stream()
                .map(empire -> empire.withCorporateTaxRate(.20)).toList())
                .commercialHubs(List.of(stocked)).build();

        var offer = com.spaceconquest.engine.market.FacilitySupplyPricing.offers(state, stocked, .095,
                        Map.of(facility.id(), 600_000.0), facility.id()).stream()
                .filter(value -> "crude_steel".equals(value.materialId())).findFirst().orElseThrow();
        assertTrue(offer.retailPricePerKg() <= .68,
                "cost-cover crude-steel quote is " + offer.retailPricePerKg() + " credits/kg at 20% tax, "
                        + offer.operatingCosts() + " daily operating cost and " + offer.capitalReserve()
                        + " daily capital reserve across " + offer.quantityKg() + " kg/day");
    }

    @Test void fullRatePigIronQuoteSeparatesOperatingAndCapitalCost() throws Exception {
        var state = com.spaceconquest.engine.economy.BusinessTestWorld.create("pyro_iron_smelting");
        var hub = state.commercialHubs().getFirst();
        var orders = new HashMap<>(hub.activeOrders());
        orders.put("pig_iron", new com.spaceconquest.engine.MarketOrder("pig_iron", 0, 1_000_000, .50, 0));
        var stocked = hub.withInventory(state.turn(), orders.values().stream()
                .mapToDouble(com.spaceconquest.engine.MarketOrder::supplyKg).sum(), orders);
        state = state.toBuilder().empires(state.empires().stream()
                .map(empire -> empire.withCorporateTaxRate(.20)).toList())
                .commercialHubs(List.of(stocked)).build();

        var offer = com.spaceconquest.engine.market.FacilitySupplyPricing.offers(state, stocked, .095,
                        Map.of("producer", 140_000.0), "producer").stream()
                .filter(value -> "pig_iron".equals(value.materialId())).findFirst().orElseThrow();
        assertTrue(offer.retailPricePerKg() <= .54,
                "pig-iron cost-cover quote is " + offer.retailPricePerKg() + " credits/kg at 20% tax, "
                        + offer.operatingCosts() + " daily operating cost and " + offer.capitalReserve()
                        + " daily capital reserve across " + offer.quantityKg() + " kg/day");
    }

    @Test void fullRateRollingQuoteShowsWhetherCurrentFinishedSteelReferencePriceCoversTheLine() throws Exception {
        var state = com.spaceconquest.engine.economy.BusinessTestWorld.create("steel_casting_rolling");
        var facility = state.industrialFacilities().stream()
                .filter(value -> "steel_casting_rolling".equals(value.applicationId())).findFirst().orElseThrow();
        var hub = state.commercialHubs().getFirst();
        var orders = new HashMap<>(hub.activeOrders());
        orders.put("crude_steel", new com.spaceconquest.engine.MarketOrder("crude_steel", 1e9, 0, .68, 0));
        orders.put("steel", new com.spaceconquest.engine.MarketOrder("steel", 0, 1_000_000, .90, 0));
        var stocked = hub.withInventory(state.turn(), orders.values().stream()
                .mapToDouble(com.spaceconquest.engine.MarketOrder::supplyKg).sum(), orders);
        state = state.toBuilder().empires(state.empires().stream()
                .map(empire -> empire.withCorporateTaxRate(.20)).toList())
                .commercialHubs(List.of(stocked)).build();

        var offer = com.spaceconquest.engine.market.FacilitySupplyPricing.offers(state, stocked, .06,
                        Map.of(facility.id(), 65_000.0), facility.id()).stream()
                .filter(value -> "steel".equals(value.materialId())).findFirst().orElseThrow();
        assertTrue(offer.retailPricePerKg() <= .90,
                "cost-cover finished-steel quote is " + offer.retailPricePerKg() + " credits/kg at 20% tax");
    }

    @Test void eafConsumesFiniteScrapElectrodesOxygenAndDriBeforeCastingCreatesRealProcessScrap() {
        var inventory = new HashMap<>(Map.of("iron_ore", 586000.0, "metallurgical_coal", 150000.0,
                "steel_scrap", 710000.0, "limestone", 88000.0, "graphite_electrodes", 2000.0,
                "oxygen_gas", recipe("electric_arc_steelmaking").inputsKg().get("oxygen_gas"),
                "crude_steel", 40000.0));
        execute("coal_direct_reduced_iron", inventory);
        execute("electric_arc_steelmaking", inventory);
        assertEquals(1040000, inventory.get("crude_steel"), 1);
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
        double dustBeforeRolling = inventory.get("iron_oxide_dust");
        execute("steel_casting_rolling", inventory);
        assertEquals(0, inventory.get("crude_steel"), 1e-6);
        assertEquals(1000000, inventory.get("steel"), 1);
        assertEquals(35000, inventory.get("steel_scrap"), 1);
        assertEquals(5000, inventory.get("iron_oxide_dust") - dustBeforeRolling, 1);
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
