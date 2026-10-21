package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DevelopmentDefinitionTest {
    private static final String APP = "machine_tool_manufacturing";
    @Test void everyGenerationHasAConservedProductionBillAndDeclaredSupportingLevels() throws Exception {
        var materials = new HashMap<String, Material>(); DataModelLoader.loadMaterials().forEach(m -> materials.put(m.id(), m));
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), List.copyOf(materials.values()));
        for (var generation : DevelopmentKnowledge.definition(APP).generations()) {
            var balance = new HashMap<String, Double>(); var recipe = generation.recipe();
            recipe.inputsKg().forEach((id, kg) -> materials.get(id).composition().forEach((element, percent) -> balance.merge(element, kg * percent / 100, Double::sum)));
            recipe.outputsKg().forEach((id, kg) -> materials.get(id).composition().forEach((element, percent) -> balance.merge(element, -kg * percent / 100, Double::sum)));
            balance.forEach((element, kg) -> assertEquals(0, kg, 1e-8, element));
            assertEquals(generation.level(), materials.get("metalworking_tools_l" + generation.level()).equipment().level());
        }
    }

    @Test void unrelatedHighLevelEquipmentCannotSubstituteAndChangingApplicationDataChangesTheQuote() throws Exception {
        var state = world(); var definition = DevelopmentKnowledge.definition(APP); var original = definition.generation(1);
        var specialized = new DevelopmentDefinition(List.of(new DevelopmentDefinition.Generation(1, 500, Map.of(), Map.of(), Map.of(),
                List.of(new DevelopmentDefinition.EquipmentNeed("lithography", 0, 100)), original.recipe())));
        var materials = DataModelLoader.loadMaterials();
        assertTrue(DevelopedFactory.quote(state, "owner", "earth", APP, 1, 1, null).valid());
        var rejected = DevelopedFactory.quote(state, "owner", "earth", APP, 1, 1, null, specialized, materials);
        assertFalse(rejected.valid()); assertTrue(rejected.blocker().contains("lithography"));
        var tuned = materials.stream().map(m -> !m.id().equals("metalworking_tools_l2") ? m
                : new Material(m.id(), m.name(), m.description(), m.foundInNature(), m.composition(), m.weightPerUnit(), m.strength(),
                        m.complexity(), new EquipmentCapability("lithography", 2))).toList();
        var accepted = DevelopedFactory.quote(state, "owner", "earth", APP, 1, 1, null, specialized, tuned);
        assertTrue(accepted.valid(), accepted.blocker());
        assertEquals("lithography", accepted.equipment().installation().machinery().getFirst().type());
        assertEquals(2, accepted.equipment().installation().machinery().getFirst().level());
        assertEquals(100, accepted.materialsKg().get("metalworking_tools_l2"));
    }

    @Test void constructionAndProductRequirementsAreIndependentOfRefinementAndSize() throws Exception {
        var state = world(); var original = DevelopmentKnowledge.definition(APP).generation(1);
        var construction = new DevelopmentDefinition(List.of(new DevelopmentDefinition.Generation(1, 500, Map.of(),
                Map.of("electronic_computers", 1), Map.of(), original.equipment(), original.recipe())));
        assertFalse(DevelopedFactory.quote(state, "owner", "earth", APP, 1, 1, null, construction, DataModelLoader.loadMaterials()).valid());
        var product = new DevelopmentDefinition(List.of(new DevelopmentDefinition.Generation(1, 500, Map.of(),
                Map.of(), Map.of("electronic_computers", 1), original.equipment(), original.recipe())));
        assertTrue(DevelopedFactory.quote(state, "owner", "earth", APP, 1, 1, null, product, DataModelLoader.loadMaterials()).valid(),
                "Product requirements do not become construction requirements");
        var old = new ApplicationOptimization("owner", APP, "PATH_A", new ResearchVarianceResult("TEST", 1000, .01, -100), null, 10, 1);
        state = state.withApplicationOptimizations(List.of(old));
        assertFalse(DevelopedFactory.quote(state, "owner", "earth", APP, 2, 1, null).valid());
        assertEquals(1, state.developmentKnowledge().level(state, "owner", APP));
    }

    @Test void invalidGenerationsAndMutableSnapshotInputsAreRejectedOrDetached() throws Exception {
        var generation = DevelopmentKnowledge.definition(APP).generation(1);
        assertThrows(IllegalArgumentException.class, () -> new DevelopmentDefinition(List.of(generation, generation)));
        assertThrows(IllegalArgumentException.class, () -> new DevelopmentDefinition.Generation(2, 100, Map.of(), Map.of(), Map.of(),
                List.of(new DevelopmentDefinition.EquipmentNeed("metalworking", 0, 1)), generation.recipe()));
        var perOwner = new HashMap<String, Integer>(); perOwner.put(APP, 2);
        var map = new HashMap<String, Map<String, Integer>>(); map.put("owner", perOwner);
        var known = new DevelopmentKnowledge(map); perOwner.put(APP, 99); map.clear();
        assertEquals(2, known.levelsByEmpire().get("owner").get(APP));
        assertThrows(UnsupportedOperationException.class, () -> known.levelsByEmpire().get("owner").put(APP, 3));
        assertThrows(IllegalArgumentException.class, () -> new ResearchGeneration(0, false));
    }

    @Test void factoryUnlockingGenerationsOwnToolAndManufacturedComponentQuantitiesIndependentlyOfProducerBatches() throws Exception {
        var definition = DevelopmentKnowledge.definition(APP);
        var first = definition.generation(1); var second = definition.generation(2);
        var levelOne = new DevelopmentDefinition.Generation(1, 500, Map.of(), Map.of(), Map.of(),
                Map.of(1, sizeBill(0, 17, 250, 12, 100)),
                withConstructionBill(first.recipe(), Map.of("steel", 250.0, "radiation_hardened_semiconductors", 12.0)));
        var levelTwo = new DevelopmentDefinition.Generation(2, 1000, Map.of(), Map.of(), Map.of(),
                Map.of(1, sizeBill(1, 23, 500, 7, 100)),
                withConstructionBill(second.recipe(), Map.of("steel", 500.0, "radiation_hardened_semiconductors", 7.0)));
        var declared = new DevelopmentDefinition(List.of(levelOne, levelTwo));
        var state = world().toBuilder().developmentKnowledge(DevelopmentKnowledge.empty().learn("owner", APP, 2)).build();
        var materials = DataModelLoader.loadMaterials();
        var firstQuote = DevelopedFactory.quote(state, "owner", "earth", APP, 1, 3, null, declared, materials);
        var secondQuote = DevelopedFactory.quote(state, "owner", "earth", APP, 2, 2, null, declared, materials);
        assertTrue(firstQuote.valid(), firstQuote.blocker()); assertTrue(secondQuote.valid(), secondQuote.blocker());
        assertBill(Map.of("steel", 902.5, "radiation_hardened_semiconductors", 43.32, "metalworking_tools_l2", 61.37), firstQuote.materialsKg());
        assertBill(Map.of("steel", 950.0, "radiation_hardened_semiconductors", 13.3, "metalworking_tools_l2", 43.7), secondQuote.materialsKg());
        assertFalse(DevelopedFactory.quote(state, "owner", "earth", APP, 1, 11, null, declared, materials).valid());
        var initial = DevelopedFactory.quote(state, "owner", "earth", APP, 1, 1, null, declared, materials);
        var existing = new IndustrialFacility("factory", "earth", APP, "owner", IndustrialFacility.PUBLIC_STATE,
                1, 0, "industrial_worker", false, 0, initial.equipment());
        var expansion = DevelopedFactory.quote(state, "owner", "earth", APP, 1, 3, existing, declared, materials);
        assertTrue(expansion.valid(), expansion.blocker());
        assertBill(Map.of("steel", 652.5, "radiation_hardened_semiconductors", 31.32, "metalworking_tools_l2", 44.37), expansion.materialsKg());
        assertEquals(261, expansion.work(), 1e-8);
        assertEquals(61.37, expansion.equipment().installation().machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum(), 1e-8);
        assertEquals(20000.0, first.recipe().outputsKg().get("metalworking_tools_l1"), "Producer batch size remains independent of installed machinery");
    }

    private DevelopmentDefinition.SizeDefinition sizeBill(int minimumLevel, double tools, double steel, double components, double work) {
        return new DevelopmentDefinition.SizeDefinition(Map.of("steel", steel, "radiation_hardened_semiconductors", components),
                List.of(new DevelopmentDefinition.EquipmentNeed("metalworking", minimumLevel, tools)), work * 2, work);
    }

    @Test void allTenSizesScalePhysicalRequirementsProductionPowerAndCrewTogether() throws Exception {
        var state = world(); var generation = DevelopmentKnowledge.definition(APP).generation(1);
        for (int size = 1; size <= 10; size++) {
            double scale = Math.pow(1.9, size - 1);
            assertEquals(10000000 * scale, generation.size(size).materialsKg().get("steel"), 1e-5);
            assertEquals(5000000 * scale, generation.size(size).equipment().getFirst().quantityKg(), 1e-5);
            var industrial = DevelopedFactory.quote(state, "owner", "earth", APP, 1, size, null);
            assertTrue(industrial.valid(), industrial.blocker());
            int industrialCrew = (int) industrial.equipment().referenceCrew();
            assertEquals((int) Math.ceil(1000 * scale), industrialCrew);
            var plant = new IndustrialFacility("plant", "earth", APP, "owner", IndustrialFacility.PUBLIC_STATE,
                    1, industrialCrew, "industrial_worker", false, 0, industrial.equipment());
            var industrialProduction = ProductionWork.quote(state, plant, industrialCrew);
            assertEquals(20000 * scale, industrialProduction.batchesPerDay()
                    * generation.recipe().outputsKg().get("metalworking_tools_l1"), 1e-5, industrialProduction.blocker());
            assertEquals(240000 * scale, industrialProduction.energyKwh(), 1e-5);
            var quote = DevelopedFactory.quote(state, "owner", "earth", APP, 0, size, null);
            assertTrue(quote.valid(), quote.blocker());
            assertEquals(200 * scale, quote.work(), 1e-8);
            var equipment = quote.equipment(); int crew = Math.toIntExact(equipment.referenceCrew());
            var facility = new IndustrialFacility("workshop", "earth", APP, "owner", IndustrialFacility.PUBLIC_STATE,
                    1, crew, equipment.operatorProfession(), false, 0, equipment);
            var production = ProductionWork.quote(state, facility, crew);
            assertEquals(scale, production.batchesPerDay(), 1e-8, production.blocker());
            assertEquals(24 * scale, production.energyKwh(), 1e-8);
            assertEquals(100 * scale, equipment.ratedWorkPerDay(), 1e-8);
            assertEquals((long) Math.ceil(10 * scale), equipment.referenceCrew());
        }
        assertThrows(IllegalArgumentException.class, () -> FactorySizing.multiplier(0));
        assertThrows(IllegalArgumentException.class, () -> FactorySizing.multiplier(11));
    }

    @Test void controlledMachineToolFactoriesQuoteTheirOwnSizeScaledMachineryAndElectronics() throws Exception {
        var state = world().toBuilder().developmentKnowledge(DevelopmentKnowledge.empty()
                .learn("owner", APP, 2).learn("owner", "electronic_computers", 1))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e6, 100, 10,
                        Map.of("metalworking_tools_l1", new MarketOrder("metalworking_tools_l1", 1e12, 0, 1, 0)))))
                .build();
        var definition = DevelopmentKnowledge.definition(APP);
        var generation = definition.generation(2);
        var materials = DataModelLoader.loadMaterials();
        for (int size = 1; size <= 10; size++) {
            double scale = FactorySizing.multiplier(size);
            var quote = DevelopedFactory.quote(state, "owner", "earth", APP, 2, size, null, definition, materials);
            assertTrue(quote.valid(), quote.blocker());
            assertBill(Map.of("steel", 15000000 * scale, "refined_copper", 400000 * scale,
                    "radiation_hardened_semiconductors", 1000 * scale, "metalworking_tools_l1", 8000000 * scale),
                    quote.materialsKg());
            assertEquals(100 * scale, quote.equipment().ratedWorkPerDay(), 1e-8);
            assertEquals(2000000 * scale, quote.work(), 1e-5);
            assertEquals(8000000 * scale, quote.equipment().installation().machinery().getFirst().kg(), 1e-5);
            assertEquals(1, generation.size(size).equipment().getFirst().minimumLevel());
            assertEquals((long) Math.ceil(1000 * scale), quote.equipment().referenceCrew());
            var facility = new IndustrialFacility("plant", "earth", APP, "owner", IndustrialFacility.PUBLIC_STATE,
                    1, (int) quote.equipment().referenceCrew(), "industrial_worker", false, 0, quote.equipment());
            var production = ProductionWork.quote(state, facility, facility.allocatedWorkers());
            assertEquals(scale, production.batchesPerDay(), 1e-8, production.blocker());
            assertEquals(30000 * scale, production.batchesPerDay() * generation.recipe().outputsKg().get("metalworking_tools_l2"), 1e-5);
            assertEquals(360000 * scale, production.energyKwh(), 1e-5);
        }
        var initial = DevelopedFactory.quote(state, "owner", "earth", APP, 2, 2, null, definition, materials);
        var existing = new IndustrialFacility("factory", "earth", APP, "owner", IndustrialFacility.PUBLIC_STATE,
                1, 0, "industrial_worker", false, 0, initial.equipment());
        var expansion = DevelopedFactory.quote(state, "owner", "earth", APP, 2, 3, existing, definition, materials);
        assertTrue(expansion.valid(), expansion.blocker());
        assertBill(Map.of("steel", 25650000.0, "refined_copper", 684000.0,
                "radiation_hardened_semiconductors", 1710.0, "metalworking_tools_l1", 13680000.0), expansion.materialsKg());
        assertEquals(1710000, expansion.work(), 1e-5);
        assertEquals(322688, DevelopedFactory.quote(state, "owner", "earth", APP, 2, 10, null, definition, materials).equipment().referenceCrew());
        assertTrue(definition.generation(0).equipment().isEmpty(), "Bootstrap must remain possible without prior tools");
    }

    private void assertBill(Map<String, Double> expected, Map<String, Double> actual) {
        assertEquals(expected.keySet(), actual.keySet());
        expected.forEach((id, kg) -> assertEquals(kg, actual.get(id), 1e-5, id));
    }

    private IndustryRecipeCatalog.Recipe withConstructionBill(IndustryRecipeCatalog.Recipe recipe, Map<String, Double> bill) throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        com.fasterxml.jackson.databind.node.ObjectNode data = mapper.valueToTree(recipe);
        ((com.fasterxml.jackson.databind.node.ObjectNode) data.get("factory")).set("constructionMaterialsKg", mapper.valueToTree(bill));
        return mapper.treeToValue(data, IndustryRecipeCatalog.Recipe.class);
    }

    private GameState world() throws Exception {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e6, 0, List.of("sol"), List.of(), Map.of(), List.of("industrial_production", APP), List.of());
        var hub = new CommercialHub("hub", "earth", 0, 1e6, 100, 10,
                Map.of("metalworking_tools_l2", new MarketOrder("metalworking_tools_l2", 1e12, 0, 1, 0)));
        return GameState.builder().empires(List.of(owner)).solarSystems(DataModelLoader.loadSolarSystems()).commercialHubs(List.of(hub)).build();
    }
}
