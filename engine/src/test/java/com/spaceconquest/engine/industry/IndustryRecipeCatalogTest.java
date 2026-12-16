package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Material;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;

class IndustryRecipeCatalogTest {
    @Test
    void everyFactoryBatchUsesWholeKilogramInputs() {
        for (IndustryRecipeCatalog.Recipe recipe : IndustryRecipeCatalog.all()) {
            recipe.inputsKg().forEach((material, kg) -> assertTrue(kg >= 1,
                    recipe.applicationId() + " input " + material + " is below one kg per batch: " + kg));
            recipe.inputOptions().forEach(option -> option.materialsKg().forEach((material, kg) ->
                    assertTrue(kg >= 1, recipe.applicationId() + "/" + option.id() + " input "
                            + material + " is below one kg per batch: " + kg)));
        }
    }

    @Test
    void managedForestryConsumesSharedRenewableForestBiomass() {
        var forestry = IndustryRecipeCatalog.find("managed_forestry");

        assertEquals(90000, forestry.inputSources().stream()
                .filter(input -> input.source() == ProcessInput.Source.WILD_RESOURCE_STOCK
                        && input.materialId().equals("wild_forest_biomass"))
                .mapToDouble(ProcessInput::kgPerBatch).sum());
        assertEquals(60000, forestry.outputsKg().get("industrial_roundwood"));
        assertEquals(30000, forestry.outputsKg().get("wood_chips"));
        assertFalse(forestry.outputsKg().containsKey("oxygen_gas"));
    }

    @Test
    void liveRecipeGoodsAndPlantFuelsExistInMaterialCatalog() throws IOException {
        Set<String> materials = new HashSet<>(DataModelLoader.loadMaterials().stream()
                .map(Material::id).toList());
        Set<String> used = new HashSet<>();
        for (IndustryRecipeCatalog.Recipe recipe : IndustryRecipeCatalog.all()) {
            used.addAll(recipe.inputsKg().keySet());
            used.addAll(recipe.outputsKg().keySet());
            recipe.inputSources().forEach(input -> used.add(input.materialId()));
            if (recipe.factory() != null) used.addAll(recipe.factory().constructionMaterialsKg().keySet());
        }
        for (PowerPlantCatalog.Plant plant : PowerPlantCatalog.all().values()) {
            if (plant.fuelMaterialId() != null) used.add(plant.fuelMaterialId());
        }
        used.removeAll(materials);
        assertTrue(used.isEmpty(), "Missing live recipe materials: " + used);
    }

    @Test
    void consumerGoodsAndRareEarthBlendingUseTheirDeclaredBills() {
        IndustryRecipeCatalog.Recipe consumer = IndustryRecipeCatalog.find("consumer_goods_mfg");
        IndustryRecipeCatalog.Recipe refinery = IndustryRecipeCatalog.find("rare_earth_refining");
        IndustryRecipeCatalog.Recipe mine = IndustryRecipeCatalog.find("rare_earth_fluorides_mining");
        assertFalse(consumer.inputsKg().containsKey("refined_rare_earths"));
        assertTrue(consumer.inputsKg().containsKey("bio_polymers"));
        var paperRoute = consumer.inputOptions().stream()
                .filter(option -> option.id().equals("paper_fiber_goods")).findFirst().orElseThrow();
        assertEquals(Map.of("cellulose_pulp", 900.0, "bio_polymers", 100.0), paperRoute.materialsKg());
        assertEquals(46.0, paperRoute.outputAssays().get("consumer_goods").get("C"), 1e-9);
        assertEquals(80000.0, refinery.outputsKg().get("refined_rare_earths"));
        assertEquals(Map.of("refined_lanthanum", 30000.0, "refined_cerium", 30000.0,
                "refined_neodymium", 20000.0), refinery.inputsKg());
        assertEquals(25.0, mine.outputsKg().get("rare_earth_fluorides"));
        assertTrue(mine.extractsDeposit());
    }

    @Test
    void bulkGoodsDefaultToFerriteAndLuxuryGoodsKeepRareEarthMagnetOptions() {
        var machinery = IndustryRecipeCatalog.find("machinery_manufacturing");
        var consumer = IndustryRecipeCatalog.find("consumer_goods_mfg");
        var luxury = IndustryRecipeCatalog.find("luxury_goods_mfg");

        assertEquals(6.0, machinery.inputsKg().get("ferrite_magnets"));
        assertEquals(9.0, machinery.inputsKg().get("polypropylene"));
        assertEquals(1.0, consumer.inputsKg().get("ferrite_magnets"));
        assertEquals(399.0, consumer.inputsKg().get("bio_polymers"));
        assertEquals(1.0, luxury.inputsKg().get("refined_rare_earths"));
        assertTrue(machinery.inputOptions().stream().anyMatch(option -> option.id().equals("magnet_free")));
        assertTrue(luxury.inputOptions().stream().anyMatch(option -> option.id().equals("ferrite_magnet_component")));
        assertTrue(luxury.inputOptions().stream().anyMatch(option -> option.id().equals("ndfeb_magnet_component")));

        assertTrue(IndustryRecipeCatalog.find("scanners").inputsKg().containsKey("la_rare_earth_oxide"));
        assertTrue(IndustryRecipeCatalog.find("laser_weapons").inputsKg().containsKey("nd_rare_earth_oxide"));
        assertTrue(IndustryRecipeCatalog.find("radiation_hardened_semiconductor_fabrication")
                .inputsKg().containsKey("ce_rare_earth_oxide"));
    }

    @Test
    void reactorFuelsAndFusionIsotopesHaveMaterialRecipes() {
        assertTrue(IndustryRecipeCatalog.find("uranium_refining")
                .outputsKg().get("uranium_yellowcake") > 0);
        assertTrue(IndustryRecipeCatalog.find("thorium_refining")
                .outputsKg().get("thorium_dioxide") > 0);
        assertTrue(IndustryRecipeCatalog.find("thorium_ore_mining").extractsDeposit());
        assertEquals(0.15, IndustryRecipeCatalog.find("water_isotope_separation")
                .outputsKg().get("deuterium_gas"));
        assertTrue(IndustryRecipeCatalog.find("fuel_fusion_pellets")
                .inputsKg().containsKey("deuterium_gas"));
    }

    @Test
    void orbitalTitaniumBeneficiationUsesContainedMicrogravityProcessAndSharedDownstreamFeed() {
        var planetary = IndustryRecipeCatalog.find("titanium_ore_beneficiation");
        var orbital = IndustryRecipeCatalog.find("orbital_titanium_ore_beneficiation");
        var chlorination = IndustryRecipeCatalog.find("titanium_chlorination");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals(IndustryRecipeCatalog.find("titanium_ore_beneficiation").assayProcess(),
                orbital.assayProcess());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(180000.0, chlorination.inputsKg().get("rutile_concentrate"));
        assertEquals(75000.0, orbital.work().energyKwhPerBatch());
    }

    @Test
    void orbitalChromiteBeneficiationUsesContainedSeparationAndSharedDownstreamFeed() {
        var planetary = IndustryRecipeCatalog.find("chromite_beneficiation");
        var orbital = IndustryRecipeCatalog.find("orbital_chromite_beneficiation");
        var orbitalDownstream = IndustryRecipeCatalog.find("orbital_chromate_roasting_leaching");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals(IndustryRecipeCatalog.find("chromite_beneficiation").assayProcess(), orbital.assayProcess());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(230000.0, IndustryRecipeCatalog.find("chromate_roasting_leaching")
                .inputsKg().get("chromium_ore"));
        var planetaryRoastInputs = IndustryRecipeCatalog.find("chromate_roasting_leaching").inputsKg();
        planetaryRoastInputs.forEach((material, kg) ->
                assertEquals(kg, orbitalDownstream.inputsKg().get(material)));
        assertEquals(90000.0, orbitalDownstream.inputsKg().get("oxygen_gas"));
        var planetaryRoast = IndustryRecipeCatalog.find("chromate_roasting_leaching");
        assertEquals(planetaryRoast.outputsKg().get("sodium_chromate"),
                orbitalDownstream.outputsKg().get("sodium_chromate"));
        assertEquals(planetaryRoast.outputsKg().get("carbon_dioxide_gas"),
                orbitalDownstream.outputsKg().get("carbon_dioxide_gas"));
        assertEquals("MICROGRAVITY_NATIVE", orbitalDownstream.factory().environment());
        assertTrue(orbitalDownstream.factory().permitsGravity(0));
        assertFalse(orbitalDownstream.factory().permitsGravity(0.1));
        assertEquals(375000.0, orbitalDownstream.work().energyKwhPerBatch());
        assertEquals(160000.0, IndustryRecipeCatalog.find("ferrochromium_smelting")
                .inputsKg().get("chromium_ore"));
        assertEquals(60000.0, orbital.work().energyKwhPerBatch());
    }

    @Test
    void orbitalElectrolyteManufacturingUsesSealedInputsAndCapturesWater() {
        var planetary = IndustryRecipeCatalog.find("battery_electrolyte_manufacturing");
        var orbital = IndustryRecipeCatalog.find("orbital_battery_electrolyte_manufacturing");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertEquals(15000.0, orbital.work().energyKwhPerBatch());
        assertTrue(orbital.inputsKg().containsKey("carbon_dioxide_gas"));
        assertEquals(87.0, orbital.outputsKg().get("purified_water"));
    }

    @Test
    void orbitalWaterElectrolysisCapturesBothGasProducts() {
        var planetary = IndustryRecipeCatalog.find("water_electrolysis");
        var orbital = IndustryRecipeCatalog.find("orbital_water_electrolysis");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertTrue(orbital.factory().byproductMaterialIds().isEmpty());
        assertEquals(7625.0, orbital.work().energyKwhPerBatch());
        assertEquals(110.0, orbital.outputsKg().get("hydrogen_gas"));
        assertEquals(890.0, orbital.outputsKg().get("oxygen_gas"));
    }

    @Test
    void orbitalSabatierRouteConvertsStationCarbonDioxideAndHydrogenToMethaneAndWater() {
        var recipe = IndustryRecipeCatalog.find("orbital_sabatier_water_recovery");

        assertEquals(605.0, recipe.inputsKg().get("carbon_dioxide_gas"));
        assertEquals(110.0, recipe.inputsKg().get("hydrogen_gas"));
        assertEquals(220.0, recipe.outputsKg().get("methane_gas"));
        assertEquals(494.38202247191, recipe.outputsKg().get("purified_water"));
        assertEquals(0.61797752809, recipe.outputsKg().get("hydrogen_gas"));
        assertEquals(715.0, recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertEquals(715.0, recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertEquals("MICROGRAVITY_NATIVE", recipe.factory().environment());
        assertTrue(recipe.factory().permitsGravity(0));
        assertEquals(List.of("hydrogen_gas"), recipe.factory().byproductMaterialIds());
    }

    @Test
    void orbitalMethaneLiquefactionConvertsCapturedGasIntoRocketPropellant() {
        var recipe = IndustryRecipeCatalog.find("orbital_methane_gas_liquefaction");

        assertEquals(1000.0, recipe.inputsKg().get("methane_gas"));
        assertEquals(1000.0, recipe.outputsKg().get("liquid_methane"));
        assertEquals("MICROGRAVITY_NATIVE", recipe.factory().environment());
        assertTrue(recipe.factory().permitsGravity(0));
        assertEquals(1000.0, recipe.work().energyKwhPerBatch());
    }

    @Test
    void orbitalChromateRoastingCapturesStoichiometricOxygenExcess() {
        var recipe = IndustryRecipeCatalog.find("orbital_chromate_roasting_leaching");
        var plan = AssayProcess.plan(recipe, null);

        assertEquals(0.37176027827955604,
                recipe.assayProcess().balanced().capturedInputFractions().get("oxygen_gas"), 1e-12);
        assertEquals(33_458.425045160046, plan.recipe().outputsKg().get("oxygen_gas"), 1e-3);
        assertEquals(33_458.425045160046, plan.outputsPerBatch().massKg("oxygen_gas"), 1e-3);
        assertEquals(184_618.49803176298,
                plan.outputsPerBatch().massKg("chromate_roasting_leaching_residue"), 1e-3);
    }

    @Test
    void orbitalFactoryRecipesDoNotUseAmbientAtmosphereOrSurfaceWater() {
        var orbitalRecipes = IndustryRecipeCatalog.all().stream()
                .filter(recipe -> recipe.factory() != null
                        && "MICROGRAVITY_NATIVE".equals(recipe.factory().environment()))
                .toList();

        assertFalse(orbitalRecipes.isEmpty());
        for (var recipe : orbitalRecipes) {
            assertTrue(recipe.inputSources().stream().noneMatch(input ->
                            input.source() == ProcessInput.Source.AMBIENT_ATMOSPHERE
                                    || input.source() == ProcessInput.Source.SURFACE_LIQUID_WATER),
                    recipe.applicationId() + " must import or produce its gas and water inputs");
        }
    }

    @Test
    void orbitalFerrochromiumSmeltingUsesContainedMicrogravityProcessAndSharedFeed() {
        var planetary = IndustryRecipeCatalog.find("ferrochromium_smelting");
        var orbital = IndustryRecipeCatalog.find("orbital_ferrochromium_smelting");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(675000.0, orbital.work().energyKwhPerBatch());
    }

    @Test
    void orbitalTitaniumChlorinationUsesContainedMicrogravityProcessAndSharedFeed() {
        var planetary = IndustryRecipeCatalog.find("titanium_chlorination");
        var orbital = IndustryRecipeCatalog.find("orbital_titanium_chlorination");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals(planetary.assayProcess(), orbital.assayProcess());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(600000.0, orbital.work().energyKwhPerBatch());
    }

    @Test
    void orbitalTitaniumDistillationUsesContainedMicrogravityProcessAndSharedFeed() {
        var planetary = IndustryRecipeCatalog.find("titanium_chloride_distillation");
        var orbital = IndustryRecipeCatalog.find("orbital_titanium_chloride_distillation");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals(planetary.assayProcess(), orbital.assayProcess());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(150000.0, orbital.work().energyKwhPerBatch());
    }

    @Test
    void orbitalZirconChlorinationUsesContainedMicrogravityProcessAndSharedFeed() {
        var planetary = IndustryRecipeCatalog.find("zircon_chlorination");
        var orbital = IndustryRecipeCatalog.find("orbital_zircon_chlorination");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(915000.0, orbital.work().energyKwhPerBatch());
    }

    @Test
    void orbitalZirconiumHafniumReductionUsesContainedMicrogravityProcessAndSharedFeed() {
        var planetary = IndustryRecipeCatalog.find("zirconium_hafnium_reduction");
        var orbital = IndustryRecipeCatalog.find("orbital_zirconium_hafnium_reduction");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(450000.0, orbital.work().energyKwhPerBatch());
    }

    @Test
    void orbitalMagnesiumChlorideElectrolysisUsesContainedMicrogravityProcessAndSharedFeed() {
        var planetary = IndustryRecipeCatalog.find("magnesium_chloride_electrolysis");
        var orbital = IndustryRecipeCatalog.find("orbital_magnesium_chloride_electrolysis");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals(planetary.assayProcess(), orbital.assayProcess());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(1800000.0, orbital.work().energyKwhPerBatch());
        assertEquals(75000.0, orbital.powerDrawKw());
    }

    @Test
    void orbitalTitaniumReductionUsesContainedMicrogravityProcessAndSharedFeed() {
        var planetary = IndustryRecipeCatalog.find("titanium_refining");
        var orbital = IndustryRecipeCatalog.find("orbital_titanium_refining");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals(planetary.assayProcess(), orbital.assayProcess());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(450000.0, orbital.work().energyKwhPerBatch());
        assertEquals(18750.0, orbital.powerDrawKw());
    }

    @Test
    void orbitalTitaniumSpongeMeltingUsesContainedMicrogravityProcessAndSharedFeed() {
        var planetary = IndustryRecipeCatalog.find("titanium_sponge_melting");
        var orbital = IndustryRecipeCatalog.find("orbital_titanium_sponge_melting");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals(planetary.assayProcess(), orbital.assayProcess());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(375000.0, orbital.work().energyKwhPerBatch());
        assertEquals(15625.0, orbital.powerDrawKw());
    }

    @Test
    void orbitalTitaniumAluminideManufactureUsesContainedMicrogravityProcessAndSharedFeed() {
        var planetary = IndustryRecipeCatalog.find("alloy_titanium_aluminide");
        var orbital = IndustryRecipeCatalog.find("orbital_alloy_titanium_aluminide");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals(planetary.assayProcess(), orbital.assayProcess());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(225000.0, orbital.work().energyKwhPerBatch());
        assertEquals(9375.0, orbital.powerDrawKw());
    }

    @Test
    void orbitalTitaniumAluminideRemeltingUsesContainedMicrogravityProcessAndSharedFeed() {
        var planetary = IndustryRecipeCatalog.find("titanium_aluminide_remelting");
        var orbital = IndustryRecipeCatalog.find("orbital_titanium_aluminide_remelting");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(675000.0, orbital.work().energyKwhPerBatch());
        assertEquals(28125.0, orbital.powerDrawKw());
    }

    @Test
    void orbitalTitaniumPartsMachiningUsesContainedMicrogravityProcessAndSharedFeed() {
        var planetary = IndustryRecipeCatalog.find("titanium_parts_machining");
        var orbital = IndustryRecipeCatalog.find("orbital_titanium_parts_machining");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals(planetary.assayProcess(), orbital.assayProcess());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(50000.0, orbital.work().energyKwhPerBatch());
        assertEquals(2083.3333333333335, orbital.powerDrawKw());
    }

    @Test
    void orbitalTitaniumScrapPreparationPreservesTheSortedFeedAndYield() {
        var planetary = IndustryRecipeCatalog.find("titanium_scrap_preparation");
        var orbital = IndustryRecipeCatalog.find("orbital_titanium_scrap_preparation");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals(planetary.assayProcess(), orbital.assayProcess());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(75000.0, orbital.work().energyKwhPerBatch());
        assertEquals(3125.0, orbital.powerDrawKw());
    }

    @Test
    void orbitalTitaniumScrapRemeltingPreservesFeedAndMaterialStreams() {
        var planetary = IndustryRecipeCatalog.find("titanium_scrap_remelting");
        var orbital = IndustryRecipeCatalog.find("orbital_titanium_scrap_remelting");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals(planetary.assayProcess(), orbital.assayProcess());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(600000.0, orbital.work().energyKwhPerBatch());
        assertEquals(25000.0, orbital.powerDrawKw());
    }

    @Test
    void orbitalDirectIronReductionPreservesOreAssayAndProductStreams() {
        var planetary = IndustryRecipeCatalog.find("coal_direct_reduced_iron");
        var orbital = IndustryRecipeCatalog.find("orbital_coal_direct_reduced_iron");

        var expectedInputs = new java.util.TreeMap<>(planetary.inputsKg());
        expectedInputs.put("oxygen_gas", 100638.96103896102);
        assertEquals(expectedInputs, orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals(planetary.assayProcess().outputFractions(), orbital.assayProcess().outputFractions());
        assertEquals(planetary.assayProcess().residue(), orbital.assayProcess().residue());
        assertEquals(List.of("purified_water"), orbital.assayProcess().balanced().standardProducts());
        assertEquals(ProcessInput.Source.MARKET, orbital.inputSources().stream()
                .filter(input -> input.materialId().equals("oxygen_gas")).findFirst().orElseThrow().source());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(150000.0, orbital.work().energyKwhPerBatch());
        assertEquals(6250.0, orbital.powerDrawKw());
    }

    @Test
    void orbitalElectricArcSteelmakingPreservesChargeAndByproducts() {
        var planetary = IndustryRecipeCatalog.find("electric_arc_steelmaking");
        var orbital = IndustryRecipeCatalog.find("orbital_electric_arc_steelmaking");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals(planetary.assayProcess().outputFractions(), orbital.assayProcess().outputFractions());
        assertEquals(planetary.assayProcess().residue(), orbital.assayProcess().residue());
        assertEquals(List.of(), orbital.assayProcess().balanced().standardProducts());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(808333.3333333333, orbital.work().energyKwhPerBatch(), 1e-6);
        assertEquals(33680.55555555555, orbital.powerDrawKw(), 1e-6);
    }

    @Test
    void orbitalSteelCastingAndRollingPreservesSteelAndScrapYield() {
        var planetary = IndustryRecipeCatalog.find("steel_casting_rolling");
        var orbital = IndustryRecipeCatalog.find("orbital_steel_casting_rolling");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals(planetary.assayProcess().outputFractions(), orbital.assayProcess().outputFractions());
        assertEquals(planetary.assayProcess().residue(), orbital.assayProcess().residue());
        assertEquals(List.of(), orbital.assayProcess().balanced().standardProducts());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(150000.0, orbital.work().energyKwhPerBatch());
        assertEquals(6250.0, orbital.powerDrawKw());
    }

    @Test
    void orbitalCopperFlotationPreservesConcentrateAndWaterStreams() {
        var planetary = IndustryRecipeCatalog.find("copper_flotation");
        var orbital = IndustryRecipeCatalog.find("orbital_copper_flotation");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg().get("copper_concentrate"),
                orbital.outputsKg().get("copper_concentrate"));
        assertEquals(3_500_000.0, orbital.outputsKg().get("copper_process_water"));
        assertEquals(10_178_497.0817629, orbital.outputsKg().get("copper_wet_tailings"), 1e-6);
        assertTrue(orbital.assayProcess().balanced().feedstocks().containsAll(orbital.inputsKg().keySet()));
        var planned = AssayProcess.plan(orbital, null);
        assertTrue(planned != null);
        assertEquals(3_500_000.0, planned.recipe().outputsKg().get("copper_process_water"), 1e-3);
        assertEquals(3_500_000.0, planned.outputsPerBatch().massKg("copper_process_water"), 1e-3);
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(375000.0, orbital.work().energyKwhPerBatch());
        assertEquals(15625.0, orbital.powerDrawKw());
    }

    @Test
    void balancedAssayCapturesUnreactedInputAsItsOriginalCommodity() {
        var inputs = Map.of("oxygen_gas", 100.0, "purified_water", 100.0);
        var outputs = Map.of("oxygen_gas", 10.0, "copper_wet_tailings", 190.0);
        var sources = List.of(new ProcessInput(ProcessInput.Source.MARKET, "oxygen_gas", 100.0),
                new ProcessInput(ProcessInput.Source.MARKET, "purified_water", 100.0));
        var balanced = new BalancedAssay(List.of("oxygen_gas", "purified_water"), Map.of(),
                List.of("oxygen_gas"), Map.of("oxygen_gas", 0.1));
        var process = new AssayProcess("oxygen_gas", Map.of(), "copper_wet_tailings", balanced);
        var recipe = new IndustryRecipeCatalog.Recipe("test_orbital_gas_recovery", List.of(), Map.of(), inputs,
                outputs, 1, 1, 0, false, null, null, null, sources, null, process);

        var plan = AssayProcess.plan(recipe, null);

        assertEquals(10.0, plan.recipe().outputsKg().get("oxygen_gas"), 1e-9);
        assertEquals(10.0, plan.outputsPerBatch().massKg("oxygen_gas"), 1e-9);
        assertEquals(190.0, plan.outputsPerBatch().massKg("copper_wet_tailings"), 1e-9);
    }

    @Test
    void orbitalCopperSmeltingReplacesAmbientOxygenWithStationSupply() {
        var planetary = IndustryRecipeCatalog.find("copper_smelting");
        var orbital = IndustryRecipeCatalog.find("orbital_copper_smelting");

        var expectedInputs = new java.util.TreeMap<>(planetary.inputsKg());
        expectedInputs.put("oxygen_gas", 134498.25648115657);
        assertEquals(expectedInputs, orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals(planetary.assayProcess(), orbital.assayProcess());
        assertTrue(orbital.inputSources().stream().filter(input -> input.materialId().equals("oxygen_gas"))
                .allMatch(input -> input.source() == ProcessInput.Source.MARKET));
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(300000.0, orbital.work().energyKwhPerBatch());
        assertEquals(12500.0, orbital.powerDrawKw());
    }

    @Test
    void orbitalCopperElectrorefiningPreservesCathodeAndAnodeStreams() {
        var planetary = IndustryRecipeCatalog.find("copper_refining");
        var orbital = IndustryRecipeCatalog.find("orbital_copper_refining");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals(planetary.assayProcess(), orbital.assayProcess());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(45000.0, orbital.work().energyKwhPerBatch());
        assertEquals(1875.0, orbital.powerDrawKw());
    }

    @Test
    void orbitalHeavySandsBeneficiationPreservesTheFourSharedProductStreams() {
        var planetary = IndustryRecipeCatalog.find("heavy_sands_beneficiation");
        var orbital = IndustryRecipeCatalog.find("orbital_heavy_sands_beneficiation");

        assertEquals(planetary.inputsKg(), orbital.inputsKg());
        assertEquals(planetary.outputsKg(), orbital.outputsKg());
        assertEquals(planetary.infrastructure().byproductMaterialIds(),
                orbital.infrastructure().byproductMaterialIds());
        assertEquals("MICROGRAVITY_NATIVE", orbital.factory().environment());
        assertTrue(orbital.factory().permitsGravity(0));
        assertFalse(orbital.factory().permitsGravity(0.1));
        assertEquals(250000.0, orbital.work().energyKwhPerBatch());
        assertTrue(IndustryRecipeCatalog.find("titanium_chlorination").inputsKg()
                .containsKey("rutile_concentrate"));
        assertTrue(IndustryRecipeCatalog.find("zircon_chlorination").inputsKg()
                .containsKey("zircon_concentrate"));
    }
}
