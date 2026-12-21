package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MiningIndustrialScaleTest {
    @Test void minesScaleToTheMetalChainAndConsumeOnlyFiniteDiscoveredLocalDeposits() throws Exception {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0,
                List.of("sol"), List.of(), Map.of(), List.of("industrial_production", "mining_outpost", "carbon_mining"), List.of());
        var constructionStock = new HashMap<String, MarketOrder>();
        constructionStock.put("machinery", new MarketOrder("machinery", 1e12, 0, 1, 0));
        constructionStock.put("metalworking_tools_l0", new MarketOrder("metalworking_tools_l0", 1e12, 0, 1, 0));
        for (String app : List.of("mining_outpost", "carbon_mining"))
            DevelopmentKnowledge.definition(app).generation(1).size(1).materialsKg().forEach((material, kg) ->
                    constructionStock.put(material, new MarketOrder(material, Math.max(1e12, kg * 20), 0, 1, 0)));
        double constructionStockKg = constructionStock.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        var hub = new CommercialHub("hub", "earth", 0, constructionStockKg * 2,
                constructionStockKg, 10, constructionStock);
        var state = GameState.builder().empires(List.of(owner)).solarSystems(DataModelLoader.loadSolarSystems())
                .commercialHubs(List.of(hub)).build();
        for (String app : List.of("mining_outpost", "carbon_mining")) {
            boolean iron = app.equals("mining_outpost");
            String material = iron ? "iron_ore" : "carbon";
            double dailyOutput = iron ? 1370000 : 177500;
            double machinery = iron ? 10000000 : 5000000;
            double energy = iron ? 140000 : 17750;
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            var recipe = generation.recipe();
            if (iron) assertEquals(IndustryRecipeCatalog.find("pyro_iron_smelting").inputsKg().get(material), dailyOutput);
            else {
                assertFalse(IndustryRecipeCatalog.find("pyro_iron_smelting").inputsKg().containsKey("carbon"));
                assertFalse(IndustryRecipeCatalog.find("alloy_steel").inputsKg().containsKey("carbon"));
            }
            assertEquals(recipe, IndustryRecipeCatalog.find(app));
            assertEquals(List.of(new ProcessInput(ProcessInput.Source.DEPOSIT, material, dailyOutput)), recipe.inputSources());
            assertTrue(recipe.inputsKg().isEmpty(), "Deposit extraction must not become a market purchase");
            double sizeOneOutput = 0;
            double sizeOneEnergy = 0;
            for (int size = 1; size <= 10; size++) {
                double scale = Math.pow(1.9, size - 1);
                var quote = DevelopedFactory.quote(state, "owner", "earth", app, 1, size, null);
                assertTrue(quote.valid(), quote.blocker());
                assertEquals((long) Math.ceil(generation.recipe().work().equipment().referenceOperators() * scale),
                        quote.equipment().referenceCrew());
                double declaredEquipmentKg = generation.size(size).equipment().stream()
                        .mapToDouble(com.spaceconquest.engine.technology.DevelopmentDefinition.EquipmentNeed::quantityKg).sum();
                assertEquals(Math.round(declaredEquipmentKg), Math.round(equipmentPurchaseKg(quote)));
                generation.size(size).materialsKg().forEach((id, kg) ->
                        assertEquals(Math.round(kg), Math.round(quote.materialsKg().get(id))));
                assertEquals(generation.size(size).constructionWork(), quote.work(), 1e-4);
                var facility = new IndustrialFacility("mine", "earth", app, "owner", IndustrialFacility.PUBLIC_STATE,
                        1, (int) quote.equipment().referenceCrew(), "miner", false, 0, quote.equipment());
                state = state.withIndustrialFacilities(List.of(facility));
                var production = ProductionWork.quote(state, facility, facility.allocatedWorkers());
                double actualOutput = recipe.outputsKg().get(material) * production.batchesPerDay();
                if (size == 1) {
                    sizeOneOutput = actualOutput;
                    sizeOneEnergy = production.energyKwh();
                }
                assertEquals(sizeOneOutput * scale, actualOutput, 1e-4, production.blocker());
                assertEquals(sizeOneEnergy * scale, production.energyKwh(), 1e-4);
                assertEquals(0, ProductionWork.quote(state, facility, 0).batchesPerDay());
                if (size < 10) {
                    var expansion = DevelopedFactory.quote(state, "owner", "earth", app, 1, size + 1, facility);
                    assertTrue(expansion.valid(), expansion.blocker());
                    double extra = FactorySizing.multiplier(size + 1) - scale;
                    double additionalDeclaredEquipmentKg = generation.size(size + 1).equipment().stream()
                            .mapToDouble(com.spaceconquest.engine.technology.DevelopmentDefinition.EquipmentNeed::quantityKg).sum()
                            - declaredEquipmentKg;
                    assertEquals(Math.round(additionalDeclaredEquipmentKg), Math.round(equipmentPurchaseKg(expansion)));
                    for (var materialEntry : generation.size(size).materialsKg().entrySet()) {
                        String id = materialEntry.getKey();
                        double kg = materialEntry.getValue();
                        double targetKg = generation.size(size + 1).materialsKg().getOrDefault(id, 0.0);
                        assertEquals(Math.round(targetKg - kg), Math.round(expansion.materialsKg().getOrDefault(id, 0.0)));
                    }
                    assertEquals(generation.size(size + 1).expansionWork() - generation.size(size).expansionWork(),
                            expansion.work(), 1e-4);
                }
            }
            var deposits = new HashMap<String, GeologicalDeposit>();
            deposits.put("local", new GeologicalDeposit("local", "earth", material, dailyOutput * 1.25, dailyOutput * 1.25, 1, true, "owner"));
            deposits.put("hidden", new GeologicalDeposit("hidden", "earth", material, dailyOutput, dailyOutput, 1, false, "owner"));
            deposits.put("offworld", new GeologicalDeposit("offworld", "mars", material, dailyOutput, dailyOutput, 1, true, "owner"));
            deposits.put("unrelated", new GeologicalDeposit("unrelated", "earth", "silicates", dailyOutput, dailyOutput, 1, true, "owner"));
            assertEquals(1.25, ProcessInput.maximumBatches(state, "earth", recipe.inputSources(), deposits.values()));
            ProcessInput.consumeDeposits(deposits, "earth", recipe.inputSources(), 1);
            assertEquals(dailyOutput * .25, deposits.get("local").remainingVolumeKg(), 1e-8);
            ProcessInput.consumeDeposits(deposits, "earth", recipe.inputSources(), .25);
            assertEquals(0, ProcessInput.maximumBatches(state, "earth", recipe.inputSources(), deposits.values()));
            assertThrows(IllegalStateException.class, () -> ProcessInput.consumeDeposits(deposits, "earth", recipe.inputSources(), 1));
            for (String id : List.of("hidden", "offworld", "unrelated"))
                assertEquals(dailyOutput, deposits.get(id).remainingVolumeKg());
        }
    }

    private static double equipmentPurchaseKg(DevelopedFactory.Quote quote) {
        return quote.materialsKg().entrySet().stream()
                .filter(entry -> entry.getKey().equals("machinery") || entry.getKey().startsWith("machinery_l")
                        || entry.getKey().startsWith("metalworking_tools_l"))
                .mapToDouble(Map.Entry::getValue).sum();
    }
}
