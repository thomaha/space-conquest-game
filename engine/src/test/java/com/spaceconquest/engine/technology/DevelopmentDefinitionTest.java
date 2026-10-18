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
        assertEquals(Map.of("steel", 562.5, "radiation_hardened_semiconductors", 27.0, "metalworking_tools_l2", 38.25), firstQuote.materialsKg());
        assertEquals(Map.of("steel", 750.0, "radiation_hardened_semiconductors", 10.5, "metalworking_tools_l2", 34.5), secondQuote.materialsKg());
        assertFalse(DevelopedFactory.quote(state, "owner", "earth", APP, 1, 11, null, declared, materials).valid());
        var initial = DevelopedFactory.quote(state, "owner", "earth", APP, 1, 1, null, declared, materials);
        var existing = new IndustrialFacility("factory", "earth", APP, "owner", IndustrialFacility.PUBLIC_STATE,
                1, 0, "industrial_worker", false, 0, initial.equipment());
        var expansion = DevelopedFactory.quote(state, "owner", "earth", APP, 1, 3, existing, declared, materials);
        assertTrue(expansion.valid(), expansion.blocker());
        assertEquals(Map.of("steel", 312.5, "radiation_hardened_semiconductors", 15.0, "metalworking_tools_l2", 21.25), expansion.materialsKg());
        assertEquals(125, expansion.work());
        assertEquals(38.25, expansion.equipment().installation().machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum());
        assertEquals(100.0, first.recipe().outputsKg().get("metalworking_tools_l1"), "The producing recipe still has its own independent batch size");
    }

    private DevelopmentDefinition.SizeDefinition sizeBill(int minimumLevel, double tools, double steel, double components, double work) {
        return new DevelopmentDefinition.SizeDefinition(Map.of("steel", steel, "radiation_hardened_semiconductors", components),
                List.of(new DevelopmentDefinition.EquipmentNeed("metalworking", minimumLevel, tools)), work * 2, work);
    }

    @Test void allTenSizesScalePhysicalRequirementsProductionPowerAndCrewTogether() throws Exception {
        var state = world(); var generation = DevelopmentKnowledge.definition(APP).generation(1);
        for (int size = 1; size <= 10; size++) {
            double scale = Math.pow(1.5, size - 1);
            assertEquals(100 * scale, generation.size(size).materialsKg().get("steel"), 1e-8);
            assertEquals(100 * scale, generation.size(size).equipment().getFirst().quantityKg(), 1e-8);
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

    private IndustryRecipeCatalog.Recipe withConstructionBill(IndustryRecipeCatalog.Recipe recipe, Map<String, Double> bill) throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        com.fasterxml.jackson.databind.node.ObjectNode data = mapper.valueToTree(recipe);
        ((com.fasterxml.jackson.databind.node.ObjectNode) data.get("factory")).set("constructionMaterialsKg", mapper.valueToTree(bill));
        return mapper.treeToValue(data, IndustryRecipeCatalog.Recipe.class);
    }

    private GameState world() throws Exception {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e6, 0, List.of("sol"), List.of(), Map.of(), List.of("industrial_production", APP), List.of());
        var hub = new CommercialHub("hub", "earth", 0, 1e6, 100, 10,
                Map.of("metalworking_tools_l2", new MarketOrder("metalworking_tools_l2", 100, 0, 1, 0)));
        return GameState.builder().empires(List.of(owner)).solarSystems(DataModelLoader.loadSolarSystems()).commercialHubs(List.of(hub)).build();
    }
}
