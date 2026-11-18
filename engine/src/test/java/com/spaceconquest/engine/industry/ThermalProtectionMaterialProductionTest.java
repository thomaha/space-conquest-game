package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.List;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThermalProtectionMaterialProductionTest {
    @Test void naphthaReformateRecoverySuppliesBalancedMixedXyleneFeed() throws Exception {
        var materials = DataModelLoader.loadMaterials().stream()
                .collect(java.util.stream.Collectors.toMap(material -> material.id(), material -> material));
        var applications = DataModelLoader.loadTechnologies().stream().flatMap(technology ->
                technology.applications().stream()).collect(java.util.stream.Collectors.toMap(
                application -> application.id(), application -> application));

        var reforming = applications.get("catalytic_naphtha_reforming").productionRecipe();
        assertEquals(Map.of("petrochemical_naphtha", 100000.0), reforming.inputsKg());
        assertEquals(Map.of("catalytic_reformate", 88000.0, "hydrogen_gas", 4000.0,
                "light_hydrocarbon_gases", 8000.0), reforming.outputsKg());
        assertElementMassBalance(reforming, materials, 1e-5);
        var reformingAssay = reforming.assayProcess();
        assertEquals("petrochemical_naphtha", reformingAssay.feedstock());
        var referenceFeed = reformingAssay.outputs(reforming, OreAssay.standard("petrochemical_naphtha"));
        assertEquals(100000.0, referenceFeed.values().stream().flatMap(elements -> elements.values().stream())
                .mapToDouble(Double::doubleValue).sum(), 1e-5);
        assertEquals(88000.0, mass(referenceFeed.get("catalytic_reformate")), 1e-5);
        var paraffinicFeed = new OreAssay(Map.of("C", 85.0, "H", 15.0),
                Map.of("n_paraffins", 60.0, "iso_paraffins", 20.0, "olefins", 0.0, "naphthenes", 10.0, "aromatics", 10.0));
        var richFeed = new OreAssay(Map.of("C", 85.0, "H", 15.0),
                Map.of("n_paraffins", 20.0, "iso_paraffins", 10.0, "olefins", 0.0, "naphthenes", 50.0, "aromatics", 20.0));
        var paraffinicOutputs = reformingAssay.outputs(reforming, paraffinicFeed);
        var richOutputs = reformingAssay.outputs(reforming, richFeed);
        assertTrue(mass(paraffinicOutputs.get("catalytic_reformate")) < 88000.0);
        assertTrue(mass(richOutputs.get("catalytic_reformate")) > 88000.0);
        assertElementTotals(paraffinicOutputs, 85000.0, 15000.0);
        assertElementTotals(richOutputs, 85000.0, 15000.0);
        var leanFeed = reformingAssay.outputs(reforming, new OreAssay(Map.of("C", 80.0, "H", 20.0)));
        assertEquals(100000.0, leanFeed.values().stream().flatMap(elements -> elements.values().stream())
                .mapToDouble(Double::doubleValue).sum(), 1e-5);
        double leanReformateKg = leanFeed.get("catalytic_reformate").values().stream()
                .mapToDouble(Double::doubleValue).sum();
        assertTrue(Math.abs(leanReformateKg - 88000.0) > 100.0);

        var recovery = applications.get("reformate_aromatics_recovery").productionRecipe();
        assertEquals(Map.of("catalytic_reformate", 100000.0), recovery.inputsKg());
        assertEquals(Map.of("benzene", 10375.0, "toluene", 27500.0, "mixed_xylenes", 27500.0,
                "c9_plus_aromatics", 5000.0, "reformate_raffinate", 29625.0), recovery.outputsKg());
        assertElementMassBalance(recovery, materials, 1e-5);
        assertEquals(100000.0, recovery.assayProcess().outputs(recovery,
                        OreAssay.standard("catalytic_reformate")).values().stream()
                .flatMap(elements -> elements.values().stream()).mapToDouble(Double::doubleValue).sum(), 1e-5);
        var offSpecReformate = recovery.assayProcess().outputs(recovery,
                new OreAssay(Map.of("C", 88.0, "H", 12.0)));
        assertEquals(100000.0, offSpecReformate.values().stream().flatMap(elements -> elements.values().stream())
                .mapToDouble(Double::doubleValue).sum(), 1e-5);
        assertTrue(Math.abs(offSpecReformate.get("mixed_xylenes").values().stream()
                .mapToDouble(Double::doubleValue).sum() - 27500.0) > 100.0);

        var transalkylation = applications.get("toluene_c9_transalkylation").productionRecipe();
        assertEquals(Map.of("toluene", 43700.0, "c9_plus_aromatics", 56300.0), transalkylation.inputsKg());
        assertEquals(Map.of("mixed_xylenes", 100000.0), transalkylation.outputsKg());
        assertElementMassBalance(transalkylation, materials, 1e-5);
        assertTrue(transalkylation.assayProcess().balanced().feedstocks()
                .containsAll(transalkylation.inputsKg().keySet()));
        var offSpecToluene = transalkylation.assayProcess().outputs(transalkylation,
                new OreAssay(Map.of("C", 90.0, "H", 10.0)));
        assertEquals(100000.0, offSpecToluene.values().stream().flatMap(elements -> elements.values().stream())
                .mapToDouble(Double::doubleValue).sum(), 1e-5);
        assertTrue(offSpecToluene.get("mixed_xylenes").values().stream()
                .mapToDouble(Double::doubleValue).sum() < 100000.0);
    }

    @Test void frciTileStockGenerationsPreserveTheOxideCompositionAndBatchMass() throws Exception {
        var materials = DataModelLoader.loadMaterials().stream()
                .collect(java.util.stream.Collectors.toMap(material -> material.id(), material -> material));
        var application = DevelopmentKnowledge.definition("reusable_silica_tps_tile_forming");
        assertEquals(10, application.generations().size());

        for (int level = 1; level <= 10; level++) {
            var generation = application.generation(level);
            var recipe = generation.recipe();
            String product = level == 1 ? "frci_silica_tps_tile_stock" : "frci_silica_tps_tile_stock_l" + level;
            assertEquals(Map.of("glass_sand", 832.8, "alumina", 136.4, "boron_trioxide", 30.8), recipe.inputsKg());
            assertEquals(Map.of(product, 1000.0), recipe.outputsKg());
            assertEquals(level - 1, generation.size(1).equipment().getFirst().minimumLevel());
            assertEquals(Map.of("metalworking_tools_l" + (level - 1), 150.0),
                    generation.construction().equipmentMaterialsKg());
            assertEquals("frci_silica_tps_tile_stock", materials.get(product).gradeFamily());
            assertEquals(level, materials.get(product).grade());
            assertElementMassBalance(recipe, materials, 1e-5);
            assertTrue(recipe.work().energyKwhPerBatch() > 0);
        }
    }

    @Test void tileAttachmentMaterialsHaveSeparateAreaStockAndChemicalProductionRoutes() throws Exception {
        var materials = DataModelLoader.loadMaterials().stream()
                .collect(java.util.stream.Collectors.toMap(material -> material.id(), material -> material));
        var applications = DataModelLoader.loadTechnologies().stream().flatMap(technology ->
                technology.applications().stream()).collect(java.util.stream.Collectors.toMap(
                application -> application.id(), application -> application));
        var sip = applications.get("nomex_sip_felt_fabrication").productionRecipe();
        assertEquals(454.0, sip.inputsKg().get("meta_phenylenediamine"), 0.5);
        assertEquals(852.1, sip.inputsKg().get("isophthaloyl_chloride"), 1.0);
        assertEquals(1000.0, sip.outputsKg().get("nomex_sip_felt"), 1e-6);
        assertEquals(306.1, sip.outputsKg().get("hydrogen_chloride_gas"), 1.0);
        assertElementMassBalance(sip, materials, 0.1);

        for (String id : List.of("benzene_nitration_to_nitrobenzene", "nitrobenzene_dinitration",
                "meta_dinitrobenzene_hydrogenation", "meta_xylene_oxidation_to_isophthalic_acid",
                "isophthaloyl_chloride_synthesis", "meta_xylene_isomer_separation",
                "sulfur_monochloride_synthesis", "sulfur_trioxide_oxidation", "thionyl_chloride_synthesis",
                "methyl_chloride_synthesis",
                "dimethyldichlorosilane_synthesis", "rtv_silicone_adhesive_fabrication")) {
            var recipe = applications.get(id).productionRecipe();
            assertElementMassBalance(recipe, materials, 2.0);
            assertTrue(recipe.work().energyKwhPerBatch() > 0);
        }
        var isomerProducts = applications.get("nitrobenzene_dinitration").productionRecipe().outputsKg();
        assertEquals(862.0, isomerProducts.get("meta_dinitrobenzene"), 1e-9);
        assertEquals(103.0, isomerProducts.get("ortho_dinitrobenzene"), 1e-9);
        assertEquals(35.0, isomerProducts.get("para_dinitrobenzene"), 1e-9);
        assertTrue(applications.get("isophthaloyl_chloride_synthesis").productionRecipe().factory()
                .byproductMaterialIds().containsAll(List.of("hydrogen_chloride_gas", "sulfur_dioxide_gas")));
        assertEquals(Map.of("mixed_xylenes", 1000.0),
                applications.get("meta_xylene_isomer_separation").productionRecipe().inputsKg());
        assertEquals(Map.of("meta_xylene", 400.0, "other_c8_aromatics", 600.0),
                applications.get("meta_xylene_isomer_separation").productionRecipe().outputsKg());
        assertTrue(applications.get("thionyl_chloride_synthesis").productionRecipe().factory()
                .byproductMaterialIds().contains("sulfur_dioxide_gas"));
        var hullAssembly = DataModelLoader.loadTechnologies().stream().flatMap(technology ->
                technology.applications().stream()).filter(application -> application.hullTechnology() != null
                && application.hullTechnology().baseline()).findFirst().orElseThrow()
                .hullTechnology().assemblyTechnology();
        assertEquals(0.3516, hullAssembly.returnProtectionAttachmentMaterialsKgPerSquareMeter()
                .get("nomex_sip_felt"), 1e-9);
        assertEquals(0.568, hullAssembly.returnProtectionAttachmentMaterialsKgPerSquareMeter()
                .get("rtv_silicone_adhesive"), 1e-9);
    }

    private void assertElementMassBalance(IndustryRecipeCatalog.Recipe recipe,
                                         Map<String, com.spaceconquest.engine.Material> materials, double toleranceKg) {
        double recipeMassKg = recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
        double tolerance = Math.max(toleranceKg, recipeMassKg * 1e-4);
        var elements = new TreeSet<String>();
        recipe.inputsKg().keySet().forEach(id -> elements.addAll(materials.get(id).composition().keySet()));
        recipe.outputsKg().keySet().forEach(id -> elements.addAll(materials.get(id).composition().keySet()));
        for (String element : elements) {
            double input = recipe.inputsKg().entrySet().stream().mapToDouble(entry ->
                    entry.getValue() * materials.get(entry.getKey()).composition().getOrDefault(element, 0.0) / 100).sum();
            double output = recipe.outputsKg().entrySet().stream().mapToDouble(entry ->
                    entry.getValue() * materials.get(entry.getKey()).composition().getOrDefault(element, 0.0) / 100).sum();
            assertEquals(input, output, tolerance, element);
        }
    }

    private double mass(Map<String, Double> elements) {
        return elements.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    private void assertElementTotals(Map<String, Map<String, Double>> products, double carbonKg, double hydrogenKg) {
        assertEquals(carbonKg, products.values().stream().mapToDouble(elements -> elements.getOrDefault("C", 0.0)).sum(), 1e-5);
        assertEquals(hydrogenKg, products.values().stream().mapToDouble(elements -> elements.getOrDefault("H", 0.0)).sum(), 1e-5);
    }
}
