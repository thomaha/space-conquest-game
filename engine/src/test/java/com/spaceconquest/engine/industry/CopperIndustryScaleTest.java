package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.refinement.RefinementProcessor;
import com.spaceconquest.engine.scenario.*;
import com.spaceconquest.engine.technology.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CopperIndustryScaleTest {
    private static final List<String> APPS = List.of("copper_ore_mining", "copper_flotation", "copper_smelting",
            "copper_refining", "copper_water_recovery", "copper_scrap_refining");

    @Test void orbitalCopperFlotationGenerationTwoCapturesMoreCopperAndBalancesReagentMass() throws Exception {
        var generation = DevelopmentKnowledge.definition("orbital_copper_flotation").generation(2);
        assertNotNull(generation);
        var recipe = generation.recipe();
        assertTrue(recipe.inputsKg().containsKey("fatty_acid_collector"));
        assertTrue(recipe.inputsKg().containsKey("flotation_frother"));
        assertEquals(0.975, recipe.assayProcess().outputFractions().get("copper_concentrate").get("Cu"));
        var outputElements = recipe.assayProcess().outputs(recipe, OreAssay.standard("copper_ore"));
        double inputMass = recipe.inputSources().stream().mapToDouble(ProcessInput::kgPerBatch).sum();
        double outputMass = outputElements.values().stream().flatMap(elements -> elements.values().stream())
                .mapToDouble(Double::doubleValue).sum();
        assertEquals(inputMass, outputMass, 1e-5);
        assertEquals(recipe.inputsKg().keySet(), recipe.inputSources().stream().map(ProcessInput::materialId).collect(java.util.stream.Collectors.toSet()));
    }

    @Test void orbitalCopperSmeltingAndRefiningGenerationTwoPreserveTheirAssayMass() throws Exception {
        for (String appId : List.of("orbital_copper_smelting", "orbital_copper_refining")) {
            var recipe = DevelopmentKnowledge.definition(appId).generation(2).recipe();
            var outputs = recipe.assayProcess().outputs(recipe, OreAssay.standard(recipe.assayProcess().feedstock()));
            double inputMass = recipe.inputSources().stream().mapToDouble(ProcessInput::kgPerBatch).sum();
            double outputMass = outputs.values().stream().flatMap(elements -> elements.values().stream())
                    .mapToDouble(Double::doubleValue).sum();
            assertEquals(inputMass, outputMass, 1e-5, appId);
        }
        var refining = DevelopmentKnowledge.definition("orbital_copper_refining").generation(2).recipe();
        assertEquals(1.2, Math.min(refining.work().equipment().workUnitsPerDay() / refining.work().workPerBatch(),
                1 / refining.work().minimumProcessingDays()), 1e-9);
    }

    @Test void orbitalCopperGenerationsThreeThroughTenPreserveAssayMassAndDeclaredCapacity() throws Exception {
        for (int level = 3; level <= 10; level++) {
            for (String appId : List.of("orbital_copper_flotation", "orbital_copper_smelting", "orbital_copper_refining")) {
                var recipe = DevelopmentKnowledge.definition(appId).generation(level).recipe();
                var outputs = recipe.assayProcess().outputs(recipe, OreAssay.standard(recipe.assayProcess().feedstock()));
                double inputMass = recipe.inputSources().stream().mapToDouble(ProcessInput::kgPerBatch).sum();
                double outputMass = outputs.values().stream().flatMap(elements -> elements.values().stream())
                        .mapToDouble(Double::doubleValue).sum();
                double workCapacity = recipe.work().equipment().workUnitsPerDay() / recipe.work().workPerBatch();
                double timeCapacity = 1 / recipe.work().minimumProcessingDays();
                double batchesPerDay = Math.min(workCapacity, timeCapacity);
                assertEquals(inputMass, outputMass, 1e-5, appId + " level " + level);
                assertTrue(batchesPerDay > 1, appId + " level " + level);
                assertEquals(recipe.work().energyKwhPerBatch() * batchesPerDay / 24, recipe.powerDrawKw(), 1e-4,
                        appId + " level " + level);
            }
        }
    }

    @Test void orbitalCopperFlotationStillDerivesRecoveryFromTheDeliveredOreAssay() throws Exception {
        var recipe = DevelopmentKnowledge.definition("orbital_copper_flotation").generation(10).recipe();
        var standard = recipe.assayProcess().outputs(recipe, OreAssay.standard("copper_ore"));
        var rich = recipe.assayProcess().outputs(recipe, new OreAssay(Map.of("Cu", 2.0, "Fe", 1.0,
                "S", 2.0, "Si", 47.0, "O", 48.0)));
        assertTrue(rich.get("copper_concentrate").get("Cu") > standard.get("copper_concentrate").get("Cu"),
                "standard=" + standard.get("copper_concentrate") + "; rich=" + rich.get("copper_concentrate"));
    }

    @Test void primaryAndSecondaryRoutesConserveTheirInputsAndScaleAllTenIndustrialSizes() throws Exception {
        var materials = DataModelLoader.loadMaterials();
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), materials);
        var copperOre = materials.stream().filter(m -> m.id().equals("copper_ore")).findFirst().orElseThrow();
        assertEquals(1, copperOre.composition().get("Cu"));
        var known = new ArrayList<>(APPS); known.addAll(List.of("industrial_production", "electricity"));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var hub = new CommercialHub("hub", "earth", 0, 1e14, 1e14, 10,
                Map.of("metalworking_tools_l0", new MarketOrder("metalworking_tools_l0", 1e14, 0, 1, 0)));
        var state = GameState.builder().empires(List.of(owner)).solarSystems(DataModelLoader.loadSolarSystems()).commercialHubs(List.of(hub)).build();
        for (String app : APPS) {
            var recipe = recipe(app); assertConserved(recipe, materials);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(generation.recipe(), recipe);
            for (int size = 1; size <= 10; size++) {
                double scale = Math.pow(1.9, size - 1);
                var quote = DevelopedFactory.quote(state, "owner", "earth", app, 1, size, null);
                assertTrue(quote.valid(), quote.blocker());
                assertEquals((long) Math.ceil(1000 * scale), quote.equipment().referenceCrew());
                assertEquals(generation.size(1).equipment().getFirst().quantityKg() * scale,
                        quote.equipment().installation().machinery().getFirst().kg(), 1e-4);
                generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * scale, quote.materialsKg().get(id), 1e-4));
                var facility = new IndustrialFacility("factory", "earth", app, "owner", IndustrialFacility.PUBLIC_STATE,
                        1, (int) quote.equipment().referenceCrew(), quote.equipment().operatorProfession(), false, 0, quote.equipment());
                var work = ProductionWork.quote(state, facility, facility.allocatedWorkers());
                assertEquals(scale, work.batchesPerDay(), 1e-8, work.blocker());
                assertEquals(recipe.work().energyKwhPerBatch() * scale, work.energyKwh(), 1e-4);
            }
        }
        double ore = recipe("copper_ore_mining").outputsKg().get("copper_ore");
        assertEquals(100000 / (.97 * .99 * .99 * .01), ore, 1e-6);
        var inventory = new HashMap<>(Map.of("copper_ore", ore, "purified_water", 3500000.0,
                "limestone", 20000.0, "silicates", 15000.0, "oxygen_gas", 27500.0));
        for (String app : List.of("copper_flotation", "copper_smelting", "copper_refining", "copper_water_recovery")) execute(app, inventory);
        assertEquals(100000, inventory.get("refined_copper"), 1e-6);
        assertEquals(3150000, inventory.get("purified_water"), 1e-6);
        assertEquals(0, inventory.get("copper_ore"), 1e-6);
        assertTrue(inventory.get("copper_wet_tailings") > 1e7 && inventory.get("copper_smelter_slag") > 0);
        assertTrue(inventory.get("copper_anode_residue") > 0 && inventory.get("sulfur_dioxide_gas") > 0);
        var recycled = new HashMap<>(Map.of("copper_scrap", 103000.0)); execute("copper_scrap_refining", recycled);
        assertEquals(Map.of("copper_scrap", 0.0, "refined_copper", 100000.0, "copper_recycling_residue", 3000.0), recycled);
        var recycling = recipe("copper_scrap_refining");
        assertFalse(new RefinementProcessor().processRecipeExecution(recycling.factory().refinement("Recycle", recycling),
                Map.of("refined_copper", 103000.0), recycling.powerDrawKw(), 9.81, 1).isSuccessful());
        var deposits = new HashMap<String, GeologicalDeposit>();
        deposits.put("ore", new GeologicalDeposit("ore", "earth", "copper_ore", ore, ore, 1, true, "owner"));
        ProcessInput.consumeDeposits(deposits, "earth", recipe("copper_ore_mining").inputSources(), 1);
        assertEquals(0, deposits.get("ore").remainingVolumeKg());
        assertFalse(ProcessInput.environmentAvailable(GameState.builder().build(), "vacuum", recipe("copper_smelting").inputSources()));
        var rules = DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream())
                .filter(a -> a.hullTechnology() != null && a.hullTechnology().baseline()).findFirst().orElseThrow().hullTechnology().retirementTechnology();
        assertEquals(Map.of("copper_scrap", 103000.0), rules.recoveredHardware(Map.of("refined_copper", 103000.0)));
    }

    @Test void contemporaryOpeningDataProvisionsTheNewPrimaryStagesInsteadOfTheOldOreShortcut() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        String prefix = "opening:terran_confederation:";
        var local = state.industrialFacilities().stream().filter(f -> f.id().startsWith(prefix)).toList();
        for (String app : List.of("copper_ore_mining", "copper_flotation", "copper_smelting", "copper_refining", "copper_water_recovery")) {
            var facility = local.stream().filter(f -> f.applicationId().equals(app)).findFirst().orElseThrow();
            assertTrue(DevelopedFactory.canOperate(state, facility), app);
            var work = ProductionWork.quote(state, facility, facility.allocatedWorkers());
            assertTrue(work.batchesPerDay() > 0, app + ": " + work.blocker());
            var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(facility.planetId())).findFirst().orElseThrow();
            for (var input : recipe(app).inputsKg().entrySet()) assertTrue(hub.activeOrders().get(input.getKey()).supplyKg() > 0, input.getKey());
        }
        assertFalse(state.industrialFacilities().stream().anyMatch(f -> f.applicationId().equals("copper_refining") && !f.id().startsWith(prefix)));
        assertFalse(state.commercialHubs().stream().anyMatch(h -> h.activeOrders().containsKey("copper_scrap") && h.activeOrders().get("copper_scrap").supplyKg() > 0));
    }

    private static IndustryRecipeCatalog.Recipe recipe(String app) { return IndustryRecipeCatalog.find(app); }
    private void execute(String app, Map<String, Double> inventory) {
        var r = recipe(app); var result = new RefinementProcessor().processRecipeExecution(r.factory().refinement(app, r), inventory, r.powerDrawKw(), 9.81, 1);
        assertTrue(result.isSuccessful(), app + ": " + result.failureReason());
        result.consumedInputsKg().forEach((id, kg) -> inventory.merge(id, -kg, Double::sum));
        result.producedOutputsKg().forEach((id, kg) -> inventory.merge(id, kg, Double::sum));
        result.producedByproductsKg().forEach((id, kg) -> inventory.merge(id, kg, Double::sum));
    }
    private void assertConserved(IndustryRecipeCatalog.Recipe recipe, List<Material> materials) {
        var balance = new HashMap<String, Double>();
        for (var material : materials) {
            double mass = recipe.inputSources().stream().filter(i -> i.materialId().equals(material.id())).mapToDouble(ProcessInput::kgPerBatch).sum()
                    - recipe.outputsKg().getOrDefault(material.id(), 0.0);
            material.composition().forEach((element, percent) -> balance.merge(element, mass * percent / 100, Double::sum));
        }
        balance.forEach((element, kg) -> assertEquals(0, kg, 1e-4, recipe.applicationId() + " " + element));
    }
}
