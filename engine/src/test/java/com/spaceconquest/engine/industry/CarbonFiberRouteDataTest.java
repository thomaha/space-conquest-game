package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Material;
import com.spaceconquest.engine.TechnicalApplication;
import com.spaceconquest.engine.Technology;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class CarbonFiberRouteDataTest {
    private static final double BALANCE_TOLERANCE_KG = 0.01;
    private static final String[] APPLICATION_IDS = {
            "acrylonitrile_ammoxidation",
            "pan_precursor_fiber_spinning",
            "pan_oxidative_stabilization",
            "pan_carbon_fiber_conversion",
            "cumene_phenol_acetone_synthesis",
            "bisphenol_a_synthesis",
            "epichlorohydrin_synthesis",
            "epoxy_resin_synthesis",
            "carbon_fiber_epoxy_prepreg",
            "carbon_fiber_composite_forming",
            "carbon_nanotube_yarn_drawing",
            "carbon_fiber_cnt_hybrid_braiding",
            "carbon_fiber_cnt_hybrid_prepreg",
            "carbon_fiber_cnt_composite_forming",
            "carbon_fiber_composite_pyrolysis_recycling",
            "carbon_fiber_cnt_composite_pyrolysis_recycling",
            "recycled_carbon_fiber_concrete_mixing"
    };

    @Test
    void applicationsHaveReachableDevelopmentAndElementBalancedRecipes() throws IOException {
        var technologies = DataModelLoader.loadTechnologies();
        var materials = DataModelLoader.loadMaterials();
        DevelopmentCatalogValidation.validate(technologies, materials);
        var materialById = materials.stream().collect(java.util.stream.Collectors.toMap(Material::id, item -> item));
        assertEquals(materialById.get("formed_carbon_fiber_structure").strength(),
                materialById.get("formed_carbon_fiber_cnt_structure").strength());
        assertEquals(materialById.get("formed_carbon_fiber_structure").weightPerUnit(),
                materialById.get("formed_carbon_fiber_cnt_structure").weightPerUnit());

        for (String applicationId : APPLICATION_IDS) {
            var application = findApplication(technologies, applicationId);
            var recipe = application.productionRecipe();
            assertNotNull(recipe);
            assertEquals(recipe, application.development().generation(1).recipe());
            assertBalanced(recipe.inputsKg(), recipe.outputsKg(), materialById, applicationId);
        }
    }

    @Test
    void outputStreamsCaptureCoproductsMonomerRecoveryAndCarbonizationResidue() throws IOException {
        var technologies = DataModelLoader.loadTechnologies();
        var ammoxidation = findApplication(technologies, "acrylonitrile_ammoxidation").productionRecipe();
        var spinning = findApplication(technologies, "pan_precursor_fiber_spinning").productionRecipe();
        var stabilization = findApplication(technologies, "pan_oxidative_stabilization").productionRecipe();
        var carbonization = findApplication(technologies, "pan_carbon_fiber_conversion").productionRecipe();
        var cumene = findApplication(technologies, "cumene_phenol_acetone_synthesis").productionRecipe();
        var bisphenol = findApplication(technologies, "bisphenol_a_synthesis").productionRecipe();
        var epichlorohydrin = findApplication(technologies, "epichlorohydrin_synthesis").productionRecipe();
        var resin = findApplication(technologies, "epoxy_resin_synthesis").productionRecipe();
        var prepreg = findApplication(technologies, "carbon_fiber_epoxy_prepreg").productionRecipe();
        var forming = findApplication(technologies, "carbon_fiber_composite_forming").productionRecipe();
        var yarn = findApplication(technologies, "carbon_nanotube_yarn_drawing").productionRecipe();
        var braid = findApplication(technologies, "carbon_fiber_cnt_hybrid_braiding").productionRecipe();
        var hybridPrepreg = findApplication(technologies, "carbon_fiber_cnt_hybrid_prepreg").productionRecipe();
        var hybridForming = findApplication(technologies, "carbon_fiber_cnt_composite_forming").productionRecipe();
        var standardRecycling = findApplication(technologies,
                "carbon_fiber_composite_pyrolysis_recycling").productionRecipe();
        var hybridRecycling = findApplication(technologies,
                "carbon_fiber_cnt_composite_pyrolysis_recycling").productionRecipe();
        var fiberConcrete = findApplication(technologies,
                "recycled_carbon_fiber_concrete_mixing").productionRecipe();

        assertEquals(730, ammoxidation.outputsKg().get("acrylonitrile"));
        assertEquals(120, ammoxidation.outputsKg().get("acetonitrile"));
        assertEquals(120, ammoxidation.outputsKg().get("hydrogen_cyanide"));
        assertEquals(201.18759275218926, ammoxidation.inputsKg().get("sulfuric_acid"));
        assertEquals(270.9674426930645, ammoxidation.outputsKg().get("ammonium_sulfate_process_salt"));
        assertEquals(250, spinning.outputsKg().get("acrylonitrile"));
        assertEquals(50, stabilization.inputsKg().get("oxygen_gas"));
        assertEquals(1050, stabilization.outputsKg().get("pan_oxidatively_stabilized_fiber"));
        assertEquals(500, carbonization.outputsKg().get("carbon_fiber"));
        assertEquals(550, carbonization.outputsKg().get("pan_carbonization_residue"));
        assertEquals(1205.128205128205, cumene.outputsKg().get("phenol"));
        assertEquals(743.5897435897436, cumene.outputsKg().get("acetone"));
        assertEquals(1212.7659574468084, bisphenol.outputsKg().get("bisphenol_a"));
        assertEquals(2202.3809523809523, epichlorohydrin.outputsKg().get("epichlorohydrin"));
        assertEquals(1392.8571428571427, epichlorohydrin.outputsKg().get("downs_sodium_chloride"));
        assertEquals(1738.095238095238, epichlorohydrin.outputsKg().get("hydrochloric_acid"));
        assertEquals(340, resin.outputsKg().get("epoxy_resin_dgeba"));
        assertEquals(117, resin.outputsKg().get("sodium_chloride_process_grade"));
        assertEquals(36, resin.outputsKg().get("chemical_process_water"));
        assertEquals(620, prepreg.inputsKg().get("carbon_fiber"));
        assertEquals(380, prepreg.inputsKg().get("epoxy_resin_dgeba"));
        assertEquals(1000, prepreg.outputsKg().get("carbon_fiber_epoxy_prepreg"));
        assertEquals(950, forming.outputsKg().get("formed_carbon_fiber_structure"));
        assertEquals(50, forming.outputsKg().get("carbon_fiber_composite_trim_scrap"));
        assertEquals(900, yarn.outputsKg().get("carbon_nanotube_yarn"));
        assertEquals(100, yarn.outputsKg().get("carbon_nanotube_process_residue"));
        assertEquals(900, braid.inputsKg().get("carbon_fiber"));
        assertEquals(100, braid.inputsKg().get("carbon_nanotube_yarn"));
        assertEquals(1000, braid.outputsKg().get("carbon_fiber_cnt_hybrid_reinforcement"));
        assertEquals(1000, hybridPrepreg.outputsKg().get("carbon_fiber_cnt_epoxy_prepreg"));
        assertEquals(950, hybridForming.outputsKg().get("formed_carbon_fiber_cnt_structure"));
        assertEquals(50, hybridForming.outputsKg().get("carbon_fiber_cnt_composite_trim_scrap"));
        assertEquals(558, standardRecycling.outputsKg().get("recycled_discontinuous_carbon_fiber"));
        assertEquals(442, standardRecycling.outputsKg().get("composite_recycling_residue"));
        assertEquals(558, hybridRecycling.outputsKg().get("recycled_discontinuous_carbon_fiber"));
        assertEquals(442, hybridRecycling.outputsKg().get("composite_recycling_residue"));
        assertEquals(7.5, fiberConcrete.inputsKg().get("recycled_discontinuous_carbon_fiber"));
        assertEquals(997.5, fiberConcrete.outputsKg().get("recycled_carbon_fiber_precast_concrete"));
    }

    private static TechnicalApplication findApplication(java.util.List<Technology> technologies, String applicationId) {
        return technologies.stream().flatMap(technology -> technology.applications().stream())
                .filter(application -> application.id().equals(applicationId)).findFirst().orElseThrow();
    }

    private static void assertBalanced(Map<String, Double> inputs, Map<String, Double> outputs,
                                       Map<String, Material> materials, String applicationId) {
        var inputAssay = assay(inputs, materials);
        var outputAssay = assay(outputs, materials);
        var elements = new java.util.HashSet<>(inputAssay.keySet());
        elements.addAll(outputAssay.keySet());
        for (String element : elements) {
            assertEquals(inputAssay.getOrDefault(element, 0.0), outputAssay.getOrDefault(element, 0.0),
                    BALANCE_TOLERANCE_KG, "Element balance for " + applicationId + ": " + element);
        }
    }

    private static Map<String, Double> assay(Map<String, Double> quantities, Map<String, Material> materials) {
        var result = new HashMap<String, Double>();
        quantities.forEach((materialId, kilograms) -> materials.get(materialId).composition()
                .forEach((element, fraction) -> result.merge(element, kilograms * fraction / 100, Double::sum)));
        return result;
    }
}
