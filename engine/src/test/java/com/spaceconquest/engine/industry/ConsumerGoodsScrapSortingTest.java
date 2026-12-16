package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ConsumerGoodsScrapSortingTest {
    @Test void contemporaryScrapSortingUsesDiscardedGoodsAndConservesReferenceAssay() throws Exception {
        var recipe = IndustryRecipeCatalog.find("consumer_goods_scrap_sorting");
        assertNotNull(recipe);
        assertTrue(recipe.inputsKg().containsKey("discarded_consumer_goods"));
        assertEquals(0.01, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("discarded_consumer_goods"), 1e-9);
        assertTrue(com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("steel_scrap")
                <= com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("steel"));
        assertTrue(com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("aluminum_scrap")
                <= com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("refined_aluminum"));
        assertTrue(com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("copper_scrap")
                <= com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("refined_copper"));
        assertEquals(Set.of("steel_scrap", "aluminum_scrap", "copper_scrap", "glass_cullet",
                        "consumer_goods_dismantling_residue"),
                recipe.outputsKg().keySet());

        var outputs = recipe.assayProcess().outputs(recipe, OreAssay.standard("discarded_consumer_goods"));
        assertEquals(245, outputs.get("steel_scrap").get("Fe"), 1e-7);
        assertEquals(5, outputs.get("steel_scrap").get("C"), 1e-7);
        assertEquals(80, outputs.get("aluminum_scrap").get("Al"), 1e-7);
        assertEquals(49.007, outputs.get("copper_scrap").get("Cu"), 1e-7);
        assertEquals(102, mass(outputs.get("glass_cullet")), 1e-7);
        OreAssay.standard("glass_cullet").elementsKg(102).forEach((element, amount) ->
                assertEquals(amount, outputs.get("glass_cullet").get(element), 1e-7));
        assertEquals(518.993, mass(outputs.get("consumer_goods_dismantling_residue")), 1e-5);
        assertEquals(1_000, outputs.values().stream().mapToDouble(ConsumerGoodsScrapSortingTest::mass).sum(), 1e-5);

        var app = DevelopmentKnowledge.definition("consumer_goods_scrap_sorting");
        assertNotNull(app);
        assertNotNull(app.generation(1));
        var recoveryTechnology = DataModelLoader.loadTechnologies().stream()
                .filter(technology -> technology.id().equals("nonferrous_scrap_recovery")).findFirst().orElseThrow();
        assertTrue(recoveryTechnology.baselineApplications().contains("consumer_goods_scrap_sorting"));
    }

    @Test void luxuryGoodsSortingRecoversGoldSilverAndStructuralMetalScrap() throws Exception {
        var recipe = IndustryRecipeCatalog.find("luxury_goods_scrap_sorting");
        assertNotNull(recipe);
        var outputs = recipe.assayProcess().outputs(recipe, OreAssay.standard("discarded_luxury_goods"));
        assertEquals(153.316645807259, outputs.get("steel_scrap").get("Fe"), 1e-7);
        assertEquals(3.128911138924, outputs.get("steel_scrap").get("C"), 1e-7);
        assertEquals(50.06257822278, outputs.get("aluminum_scrap").get("Al"), 1e-7);
        assertEquals(154.46495619524, outputs.get("copper_scrap").get("Cu"), 1e-7);
        assertEquals(0.37546933667, outputs.get("gold_silver_scrap").get("Au"), 1e-7);
        assertEquals(3.50438047559, outputs.get("gold_silver_scrap").get("Ag"), 1e-7);
        assertEquals(0.46933667084, outputs.get("luxury_goods_dismantling_residue").get("La"), 1e-7);
        assertEquals(0.46933667084, outputs.get("luxury_goods_dismantling_residue").get("Ce"), 1e-7);
        assertFalse(outputs.get("luxury_goods_dismantling_residue").containsKey("Nd"));
        assertEquals(635.147058823536, mass(outputs.get("luxury_goods_dismantling_residue")), 1e-7);
        assertEquals(1_000, outputs.values().stream().mapToDouble(ConsumerGoodsScrapSortingTest::mass).sum(), 1e-7);
    }

    @Test void householdNdFeBPreparationRetainsAssayAndRoutesPreparedFractionToExistingRecycler() throws Exception {
        var recipe = IndustryRecipeCatalog.find("household_ndfeb_magnet_preparation");
        assertNotNull(recipe);
        var outputs = recipe.assayProcess().outputs(recipe, OreAssay.standard("discarded_ndfeb_magnet_assemblies"));
        assertEquals(980, mass(outputs.get("sorted_ndfeb_scrap")), 1e-7);
        assertEquals(20, mass(outputs.get("household_ndfeb_preparation_residue")), 1e-7);
        assertEquals(1_000, outputs.values().stream().mapToDouble(ConsumerGoodsScrapSortingTest::mass).sum(), 1e-7);
        assertEquals(245, outputs.get("sorted_ndfeb_scrap").get("Nd"), 1e-7);
        assertEquals(5, outputs.get("household_ndfeb_preparation_residue").get("Nd"), 1e-7);
        var recycling = IndustryRecipeCatalog.find("ndfeb_hydrogen_recycling");
        assertTrue(recycling.inputsKg().containsKey("sorted_ndfeb_scrap"));
    }

    @Test void goldSilverScrapRefiningPreservesTheUnrecoveredAssayInResidue() throws Exception {
        var recipe = IndustryRecipeCatalog.find("gold_silver_scrap_refining");
        assertNotNull(recipe);
        var outputs = recipe.assayProcess().outputs(recipe, OreAssay.standard("gold_silver_scrap"));
        assertEquals(91.93548387096775, outputs.get("gold").get("Au"), 1e-7);
        assertEquals(858.0645161290323, outputs.get("silver").get("Ag"), 1e-7);
        assertEquals(4.838709677419355, outputs.get("gold_silver_refining_residue").get("Au"), 1e-7);
        assertEquals(45.16129032258065, outputs.get("gold_silver_refining_residue").get("Ag"), 1e-7);
        assertEquals(1_000, outputs.values().stream().mapToDouble(ConsumerGoodsScrapSortingTest::mass).sum(), 1e-7);

        var technology = DataModelLoader.loadTechnologies().stream()
                .filter(value -> value.id().equals("nonferrous_scrap_recovery")).findFirst().orElseThrow();
        assertTrue(technology.baselineApplications().contains("gold_silver_scrap_refining"));
    }

    private static double mass(Map<String, Double> elements) {
        return elements.values().stream().mapToDouble(Double::doubleValue).sum();
    }
}
