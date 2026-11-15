package com.spaceconquest.engine;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ArmorRatingTest {
    @Test void unresearchedPlateGradesAreUnavailableOutsideTheCatalogBaseline() {
        var empire = new com.spaceconquest.engine.Empire("owner", "Owner", "human", "Individualist", 0, 0,
                List.of(), List.of(), Map.of(), List.of(), List.of());
        var state = com.spaceconquest.engine.GameState.builder().empires(List.of(empire)).build();

        assertEquals(List.of(ArmorRating.defaultMaterialId()), ArmorRating.availableMaterialIds(state, "owner"));
        assertFalse(ArmorRating.productionResearched(state, "owner", "titanium_6al4v_armor_plate_l2"));
        assertFalse(ArmorRating.productionResearched(state, "owner", "steel_armor_plate_l2"));
    }

    @Test void higherTi64PlateGradesSatisfyLowerGradeMaterialDemand() {
        var plan = com.spaceconquest.engine.industry.MaterialGradePolicy.planMarketInputs(
                Map.of("titanium_6al4v_armor_plate", 1000.0), 1,
                Map.of("titanium_6al4v_armor_plate_l10",
                        new com.spaceconquest.engine.industry.MaterialGradePolicy.MarketStock(1000, 5)),
                com.spaceconquest.engine.industry.MaterialGradePolicy.catalog());

        assertEquals(1.0, plan.batches(), 1e-9);
        assertEquals(Map.of("titanium_6al4v_armor_plate_l10", 1000.0), plan.purchaseKg());
    }

    @Test void everyArmorChoiceHasADataDefinedProductionRoute() throws IOException {
        var producible = new java.util.HashSet<String>();
        for (var technology : DataModelLoader.loadTechnologies()) {
            for (var application : technology.applications()) {
                if (application.productionRecipe() != null)
                    producible.addAll(application.productionRecipe().outputsKg().keySet());
                if (application.development() != null)
                    application.development().generations().stream()
                            .map(com.spaceconquest.engine.technology.DevelopmentDefinition.Generation::recipe)
                            .filter(java.util.Objects::nonNull)
                            .forEach(recipe -> producible.addAll(recipe.outputsKg().keySet()));
            }
        }
        var missing = ArmorRating.knownMaterialIds().stream().filter(id -> !producible.contains(id)).toList();
        assertTrue(missing.isEmpty(), "Armor plate products need application-defined production routes: " + missing);
    }

    @Test void armorChoicesRequireDataDeclaredArmorSuitabilityAndRemainStrengthSorted() throws IOException {
        var materialCatalog = DataModelLoader.loadMaterials();
        var choices = ArmorRating.knownMaterialIds();
        assertFalse(choices.contains("steel"));
        assertTrue(choices.contains("steel_armor_plate"));
        assertTrue(choices.contains("steel_armor_plate_l10"));
        assertTrue(choices.contains("titanium_aluminide_armor_plate"));
        assertTrue(choices.contains("titanium_6al4v_armor_plate"));
        assertTrue(choices.contains("titanium_6al4v_armor_plate_l10"));
        assertTrue(choices.contains("inconel_armor_plate"));
        assertTrue(choices.contains("aluminum_copper_armor_plate"));
        assertTrue(choices.contains("aluminum_lithium_2195_armor_plate"));
        assertEquals(24, choices.size());
        assertEquals("steel_armor_plate", ArmorRating.defaultMaterialId());
        assertFalse(choices.contains("metalworking_tools_l10"));
        assertFalse(choices.contains("monomolecular_wire"));
        assertFalse(choices.contains("hyperdense_neutronium"));
        assertEquals("steel", materialCatalog.stream()
                .filter(material -> "steel_armor_plate".equals(material.id()))
                .findFirst().orElseThrow().armorBaseMaterialId());
        var defaults = materialCatalog.stream().filter(Material::defaultArmorPlating).toList();
        assertEquals(1, defaults.size());
        assertEquals("steel_armor_plate", defaults.getFirst().id());
        var platingFamilies = materialCatalog.stream().filter(Material::armorEligible)
                .collect(java.util.stream.Collectors.groupingBy(Material::gradeFamily));
        platingFamilies.forEach((family, products) -> {
            var gradeOne = products.stream().filter(material -> material.grade() == 1).findFirst().orElseThrow();
            var base = materialCatalog.stream()
                    .filter(material -> gradeOne.armorBaseMaterialId().equals(material.id())).findFirst().orElseThrow();
            assertEquals(base.strength(), gradeOne.strength(), 1e-6, family);
            assertEquals(1, products.stream().filter(material -> material.grade() == 1).count(), family);
        });
        assertEquals(1, ArmorRating.calculate("steel_armor_plate", 1), 1e-6);
        assertEquals(1.45, ArmorRating.calculate("steel_armor_plate_l10", 1), 1e-6);
        assertEquals(400.0 / 150.0, ArmorRating.calculate("titanium_aluminide_armor_plate", 1), 1e-6);
        assertEquals(100.0 / 150.0, ArmorRating.calculate("titanium_6al4v_armor_plate", 1), 1e-6);
        assertEquals(145.0 / 150.0, ArmorRating.calculate("titanium_6al4v_armor_plate_l10", 1), 1e-6);
        assertEquals(600.0 / 150.0, ArmorRating.calculate("inconel_armor_plate", 1), 1e-6);
        assertEquals(250.0 / 150.0, ArmorRating.calculate("aluminum_copper_armor_plate", 1), 1e-6);
        assertEquals(250.0 / 150.0, ArmorRating.calculate("aluminum_lithium_2195_armor_plate", 1), 1e-6);
        for (int index = 1; index < choices.size(); index++)
            assertTrue(ArmorRating.calculate(choices.get(index - 1), 1)
                    >= ArmorRating.calculate(choices.get(index), 1));
    }

    @Test void aluminumLithium2195GradeOnePlateUsesFormedStockAndReturnsAlloyScrap() throws IOException {
        var materials = DataModelLoader.loadMaterials();
        var base = materials.stream().filter(material -> "formed_aluminum_lithium_2195_structure".equals(material.id()))
                .findFirst().orElseThrow();
        var plate = materials.stream().filter(material -> "aluminum_lithium_2195_armor_plate".equals(material.id()))
                .findFirst().orElseThrow();
        assertEquals(base.strength(), plate.strength());
        assertEquals(base.weightPerUnit(), plate.weightPerUnit());
        var application = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(candidate -> "aluminum_lithium_2195_armor_plate_forming".equals(candidate.id()))
                .findFirst().orElseThrow();
        var recipe = application.productionRecipe();
        assertEquals(Map.of("formed_aluminum_lithium_2195_structure", 1050.0), recipe.inputsKg());
        assertEquals(Map.of("aluminum_lithium_2195_armor_plate", 1000.0, "aluminum_lithium_2195_scrap", 50.0),
                recipe.outputsKg());
        var routed = recipe.assayProcess().outputs(recipe,
                com.spaceconquest.engine.industry.OreAssay.standard("formed_aluminum_lithium_2195_structure"));
        base.composition().forEach((element, percent) -> {
            assertEquals(10 * percent, routed.get("aluminum_lithium_2195_armor_plate").get(element), 1e-6);
            assertEquals(0.5 * percent, routed.get("aluminum_lithium_2195_scrap").get(element), 1e-6);
        });
        assertEquals(List.of("aluminum_lithium_2195_near_net_forming"), application.requiredTechnologies());
    }

    @Test void aluminumCopperGradeOnePlateUsesItsBaseAndBalancedOffcutRoute() throws IOException {
        var materials = DataModelLoader.loadMaterials();
        var base = materials.stream().filter(material -> "aluminum_copper_ship_alloy".equals(material.id()))
                .findFirst().orElseThrow();
        var plate = materials.stream().filter(material -> "aluminum_copper_armor_plate".equals(material.id()))
                .findFirst().orElseThrow();
        assertEquals(base.strength(), plate.strength());
        assertEquals(base.weightPerUnit(), plate.weightPerUnit());
        var application = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(candidate -> "aluminum_copper_armor_plate_forming".equals(candidate.id()))
                .findFirst().orElseThrow();
        var recipe = application.productionRecipe();
        assertEquals(Map.of("aluminum_copper_ship_alloy", 1050.0), recipe.inputsKg());
        assertEquals(Map.of("aluminum_copper_armor_plate", 1000.0, "aluminum_structural_scrap", 50.0),
                recipe.outputsKg());
        var routed = recipe.assayProcess().outputs(recipe,
                com.spaceconquest.engine.industry.OreAssay.standard("aluminum_copper_ship_alloy"));
        base.composition().forEach((element, percent) -> {
            assertEquals(10 * percent, routed.get("aluminum_copper_armor_plate").get(element), 1e-6);
            assertEquals(0.5 * percent, routed.get("aluminum_structural_scrap").get(element), 1e-6);
        });
        assertEquals(List.of("aluminum_copper_ship_alloying"), application.requiredTechnologies());
    }

    @Test void inconelGradeOnePlateUsesItsBaseAndReturnsSortedScrap() throws IOException {
        var materials = DataModelLoader.loadMaterials();
        var base = materials.stream().filter(material -> "inconel_alloy".equals(material.id()))
                .findFirst().orElseThrow();
        var plate = materials.stream().filter(material -> "inconel_armor_plate".equals(material.id()))
                .findFirst().orElseThrow();
        assertEquals(base.strength(), plate.strength());
        assertEquals(base.weightPerUnit(), plate.weightPerUnit());
        var application = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(candidate -> "inconel_armor_plate_forming".equals(candidate.id()))
                .findFirst().orElseThrow();
        var recipe = application.productionRecipe();
        assertEquals(Map.of("inconel_alloy", 1050.0), recipe.inputsKg());
        assertEquals(Map.of("inconel_armor_plate", 1000.0, "inconel_scrap", 50.0), recipe.outputsKg());
        var routed = recipe.assayProcess().outputs(recipe, com.spaceconquest.engine.industry.OreAssay.standard("inconel_alloy"));
        assertEquals(600.0, routed.get("inconel_armor_plate").get("Ni"), 1e-6);
        assertEquals(200.0, routed.get("inconel_armor_plate").get("Cr"), 1e-6);
        assertEquals(150.0, routed.get("inconel_armor_plate").get("Fe"), 1e-6);
        assertEquals(50.0, routed.get("inconel_armor_plate").get("Mo"), 1e-6);
        assertEquals(1, application.development().generations().size());
    }

    @Test void titaniumAluminideGradeOnePlateUsesItsBaseAndBalancedScrapRoute() throws IOException {
        var materials = DataModelLoader.loadMaterials();
        var base = materials.stream().filter(material -> "titanium_aluminide".equals(material.id()))
                .findFirst().orElseThrow();
        var plate = materials.stream().filter(material -> "titanium_aluminide_armor_plate".equals(material.id()))
                .findFirst().orElseThrow();
        assertEquals(base.strength(), plate.strength());
        assertEquals(base.weightPerUnit(), plate.weightPerUnit());
        var application = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(candidate -> "titanium_aluminide_armor_plate_forming".equals(candidate.id()))
                .findFirst().orElseThrow();
        var recipe = application.productionRecipe();
        assertEquals(Map.of("titanium_aluminide", 1050.0), recipe.inputsKg());
        assertEquals(Map.of("titanium_aluminide_armor_plate", 1000.0, "titanium_aluminide_scrap", 50.0),
                recipe.outputsKg());
        var routed = recipe.assayProcess().outputs(recipe, com.spaceconquest.engine.industry.OreAssay.standard("titanium_aluminide"));
        assertEquals(650.0, routed.get("titanium_aluminide_armor_plate").get("Ti"), 1e-6);
        assertEquals(350.0, routed.get("titanium_aluminide_armor_plate").get("Al"), 1e-6);
        assertEquals(32.5, routed.get("titanium_aluminide_scrap").get("Ti"), 1e-6);
        assertEquals(17.5, routed.get("titanium_aluminide_scrap").get("Al"), 1e-6);
        assertEquals(1, application.development().generations().size());
        assertEquals(Map.of("alloy_titanium_aluminide", 1), application.requiredTechnologies().stream()
                .collect(java.util.stream.Collectors.toMap(id -> id, id -> 1)));
    }

    @Test void steelPlatingGradesBuildStrengthAndManufacturingCostFromLevelOne() throws IOException {
        var materials = DataModelLoader.loadMaterials();
        var steelStrength = materials.stream().filter(material -> "steel".equals(material.id()))
                .mapToDouble(Material::strength).findFirst().orElseThrow();
        var application = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(candidate -> "steel_armor_plate_forming".equals(candidate.id()))
                .findFirst().orElseThrow();
        for (var generation : application.development().generations()) {
            var plating = materials.stream().filter(Material::armorEligible)
                    .filter(material -> "steel_armor_plate".equals(material.gradeFamily()))
                    .filter(material -> material.grade() == generation.level()).findFirst().orElseThrow();
            double multiplier = 1 + 0.05 * (generation.level() - 1);
            assertEquals(steelStrength * multiplier, plating.strength(), 1e-6);
            assertEquals(100 * multiplier, generation.recipe().work().workPerBatch(), 1e-6);
            assertEquals(2400 * multiplier, generation.recipe().work().energyKwhPerBatch(), 1e-6);
        }
    }
}
