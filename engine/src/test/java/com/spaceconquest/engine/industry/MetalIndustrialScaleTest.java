package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.refinement.RefinementProcessor;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MetalIndustrialScaleTest {
    @Test void industrialPlantsScaleStaffMachineryPowerOutputAndExpansionAcrossAllSizes() throws Exception {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0,
                List.of("sol"), List.of(), Map.of(), List.of("industrial_production", "pyro_iron_smelting", "alloy_steel"), List.of());
        var constructionStock = Map.of(
                "machinery", new MarketOrder("machinery", 1e12, 0, 1, 0),
                "metalworking_tools_l0", new MarketOrder("metalworking_tools_l0", 1e12, 0, 1, 0));
        var hub = new CommercialHub("earth", "earth", 0, 2e12, 2e12, 10, constructionStock);
        var state = GameState.builder().empires(List.of(owner)).solarSystems(DataModelLoader.loadSolarSystems())
                .commercialHubs(List.of(hub)).facilityMarketHubIds(Map.of("plant", "earth")).build();
        for (String app : List.of("pyro_iron_smelting", "alloy_steel")) {
            boolean iron = app.equals("pyro_iron_smelting");
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            double machinery = iron ? 20000000 : 15000000;
            double dailyOutput = iron ? 959000 / .96 : 1000000;
            double dailyEnergy = iron ? 2400000 : 600000;
            for (int size = 1; size <= 10; size++) {
                double scale = Math.pow(1.9, size - 1);
                var quote = DevelopedFactory.quote(state, "owner", "earth", app, 1, size, null);
                assertTrue(quote.valid(), quote.blocker());
                assertEquals((long) Math.ceil(1000 * scale), quote.equipment().referenceCrew());
                double declaredEquipmentKg = generation.size(size).equipment().stream()
                        .mapToDouble(com.spaceconquest.engine.technology.DevelopmentDefinition.EquipmentNeed::quantityKg).sum();
                assertEquals(Math.round(declaredEquipmentKg), Math.round(equipmentPurchaseKg(quote)));
                generation.size(size).materialsKg().forEach((id, kg) ->
                        assertEquals(Math.round(kg), Math.round(quote.materialsKg().get(id))));
                assertEquals(generation.size(size).constructionWork(), quote.work(), 1e-4);
                var facility = new IndustrialFacility("plant", "earth", app, "owner", IndustrialFacility.PUBLIC_STATE,
                        1, (int) quote.equipment().referenceCrew(), "industrial_worker", false, 0, quote.equipment());
                double serviceMultiplier = ProductionWork.serviceEfficiencyMultiplier(state, facility, app);
                var production = ProductionWork.quote(state, facility, facility.allocatedWorkers());
                assertEquals(serviceMultiplier * scale, production.batchesPerDay(), 1e-8, production.blocker());
                assertEquals(dailyOutput * serviceMultiplier * scale, production.batchesPerDay()
                        * generation.recipe().outputsKg().get(iron ? "pig_iron" : "crude_steel"), 1e-4);
                assertEquals(dailyEnergy * serviceMultiplier * scale, production.energyKwh(), 1e-4);
                assertEquals(0, ProductionWork.quote(state, facility, 0).batchesPerDay());
                if (size == 10) continue;
                var expansionState = state.toBuilder().industrialFacilities(List.of(facility))
                        .facilityMarketHubIds(Map.of("plant", "earth")).build();
                var expansion = DevelopedFactory.quote(expansionState, "owner", "earth", app, 1, size + 1, facility);
                assertTrue(expansion.valid(), expansion.blocker());
                double additional = FactorySizing.multiplier(size + 1) - scale;
                double additionalDeclaredEquipmentKg = generation.size(size + 1).equipment().stream()
                        .mapToDouble(com.spaceconquest.engine.technology.DevelopmentDefinition.EquipmentNeed::quantityKg).sum() - declaredEquipmentKg;
                assertEquals(Math.round(additionalDeclaredEquipmentKg), Math.round(equipmentPurchaseKg(expansion)));
                for (var material : generation.size(size).materialsKg().entrySet()) {
                    String id = material.getKey();
                    double kg = material.getValue();
                    double targetKg = generation.size(size + 1).materialsKg().getOrDefault(id, 0.0);
                    assertEquals(Math.round(targetKg - kg), Math.round(expansion.materialsKg().getOrDefault(id, 0.0)));
                }
                assertEquals(generation.size(size + 1).expansionWork() - generation.size(size).expansionWork(), expansion.work(), 1e-4);
            }
        }
    }

    private static double equipmentPurchaseKg(DevelopedFactory.Quote quote) {
        return quote.materialsKg().entrySet().stream()
                .filter(entry -> entry.getKey().equals("machinery") || entry.getKey().startsWith("machinery_l")
                        || entry.getKey().startsWith("metalworking_tools_l"))
                .mapToDouble(Map.Entry::getValue).sum();
    }

    @Test void oneSmelterSuppliesOneSteelBatchWithConservedChemistryAndFiniteInputsAndPower() throws Exception {
        var processor = new RefinementProcessor();
        var iron = IndustryRecipeCatalog.find("pyro_iron_smelting");
        var steel = IndustryRecipeCatalog.find("alloy_steel");
        var ironResult = processor.processRecipeExecution(iron.factory().refinement("Iron", iron), iron.inputsKg(), iron.powerDrawKw(), 9.81, 1);
        assertTrue(ironResult.isSuccessful(), ironResult.failureReason());
        assertEquals(959000 / .96, ironResult.producedOutputsKg().get("pig_iron"));
        assertTrue(ironResult.producedByproductsKg().containsKey("ironmaking_slag"));
        var steelInputs = new HashMap<>(steel.inputsKg());
        steelInputs.put("pig_iron", ironResult.producedOutputsKg().get("pig_iron"));
        var steelResult = processor.processRecipeExecution(steel.factory().refinement("Steel", steel), steelInputs, steel.powerDrawKw(), 9.81, 1);
        assertTrue(steelResult.isSuccessful(), steelResult.failureReason());
        assertEquals(Map.of("crude_steel", 1000000.0), steelResult.producedOutputsKg());
        for (var recipe : List.of(iron, steel)) {
            var projected = recipe.factory().refinement("Plant", recipe);
            assertFalse(processor.processRecipeExecution(projected, Map.of(), recipe.powerDrawKw(), 9.81, 1).isSuccessful());
            var partialPower = processor.processRecipeExecution(projected, recipe.inputsKg(), projected.powerDrawKw() / 2, 9.81, 1);
            assertTrue(partialPower.isSuccessful());
            var fullPower = processor.processRecipeExecution(projected, recipe.inputsKg(), projected.powerDrawKw(), 9.81, 1);
            assertTrue(fullPower.isSuccessful());
            String output = partialPower.producedOutputsKg().keySet().iterator().next();
            assertEquals(0.5, partialPower.producedOutputsKg().get(output)
                    / fullPower.producedOutputsKg().get(output), 1e-9);
            var balance = new HashMap<String, Double>();
            for (var material : DataModelLoader.loadMaterials()) {
                double mass = recipe.inputSources().stream().filter(input -> input.materialId().equals(material.id()))
                        .mapToDouble(ProcessInput::kgPerBatch).sum() - recipe.outputsKg().getOrDefault(material.id(), 0.0);
                material.composition().forEach((element, percent) -> balance.merge(element, mass * percent / 100, Double::sum));
            }
            balance.forEach((element, kg) -> assertEquals(0, kg, 1e-5, element));
        }
    }
}
