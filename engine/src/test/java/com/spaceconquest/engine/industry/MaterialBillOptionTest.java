package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.MarketOrder;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MaterialBillOptionTest {
    @Test void automaticRecipeSelectsAnAvailableAlternativeAndMakesOnlyThatBillMandatory() {
        var recipe = recipe();
        var hub = new CommercialHub("local", "earth", 0, 100, 10, 10,
                Map.of("sawn_timber", new MarketOrder("sawn_timber", 10, 0, 1, 0),
                        "steel", new MarketOrder("steel", 10, 0, 2, 0)));

        var selected = IndustryRecipeCatalog.selectAvailableInputOption(recipe, hub);

        assertEquals(Map.of("sawn_timber", 10.0), selected.inputsKg());
        assertTrue(selected.inputOptions().isEmpty());
        assertTrue(recipe.inputOptions().stream().anyMatch(option -> option.id().equals("steel_route")));
    }

    @Test void defaultOptionMustMatchTheApplicationBaselineRecipe() {
        assertThrows(IllegalArgumentException.class, () -> new IndustryRecipeCatalog.Recipe("example",
                List.of(), Map.of(), Map.of("steel", 10.0), Map.of("consumer_goods", 10.0),
                1, 1, 0, false, null, null, null, null, null, null, null,
                "wood_route", List.of(new MaterialBillOption("wood_route", Map.of("sawn_timber", 10.0)))));
    }

    @Test void consumerGoodsCanSelectATimberBillWithItsOwnBalancedOutputAssay() throws Exception {
        var recipe = IndustryRecipeCatalog.find("consumer_goods_mfg");
        var option = recipe.inputOptions().stream().filter(candidate -> candidate.id().equals("timber_furnishings"))
                .findFirst().orElseThrow();
        var orders = new java.util.HashMap<String, MarketOrder>();
        option.materialsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        var hub = new CommercialHub("local", "earth", 0, 2_000, 1_000, 10, orders);

        var selected = IndustryRecipeCatalog.selectAvailableInputOption(recipe, hub);

        assertEquals(option.materialsKg(), selected.inputsKg());
        assertEquals(option.outputAssays().get("consumer_goods"), selected.outputAssays().get("consumer_goods").massPercent());
    }

    @Test void recipeSelectionPrefersAFeedOptionAlreadyCoveredByFacilityBuffer() {
        var recipe = IndustryRecipeCatalog.find("livestock_food_production");
        var standard = recipe.inputOptions().stream()
                .filter(option -> option.id().equals("standard_ration")).findFirst().orElseThrow();
        var substituted = recipe.inputOptions().stream()
                .filter(option -> option.id().equals("distillers_grains_substitution"))
                .findFirst().orElseThrow();
        var hub = new CommercialHub("local", "earth", 0, 100, 10, 10,
                Map.of("distillers_grains", new MarketOrder("distillers_grains", 1_000, 0, 1, 0)));

        var selected = IndustryRecipeCatalog.selectAvailableInputOption(recipe, hub, standard.materialsKg());

        assertEquals(standard.materialsKg(), selected.inputsKg());
        assertFalse(selected.inputsKg().containsKey("distillers_grains"),
                "A market option without buffered distillers grain must not displace usable standard feed stock");
        assertTrue(substituted.materialsKg().containsKey("distillers_grains"));
    }

    @Test void consumerGoodsCanUseSingleMaterialRoutesWithoutElectronicsOrSolderInputs() {
        var recipe = IndustryRecipeCatalog.find("consumer_goods_mfg");
        var option = recipe.inputOptions().stream()
                .filter(candidate -> candidate.id().equals("basic_timber_housewares"))
                .findFirst().orElseThrow();
        var hub = new CommercialHub("local", "earth", 0, 2_000, 1_000, 10,
                Map.of("sawn_timber", new MarketOrder("sawn_timber", 1_000, 0, 1, 0)));

        var selected = IndustryRecipeCatalog.selectAvailableInputOption(recipe, hub);

        assertEquals(Map.of("sawn_timber", 1_000.0), selected.inputsKg());
        assertEquals(Map.of("C", 45.0, "H", 6.0, "O", 45.0, "N", 4.0),
                selected.outputAssays().get("consumer_goods").massPercent());
    }

    private static IndustryRecipeCatalog.Recipe recipe() {
        var options = List.of(new MaterialBillOption("steel_route", Map.of("steel", 10.0)),
                new MaterialBillOption("wood_route", Map.of("sawn_timber", 10.0)));
        return new IndustryRecipeCatalog.Recipe("example", List.of(), Map.of(), Map.of("steel", 10.0),
                Map.of("consumer_goods", 10.0), 1, 1, 0, false, null, null, null, null, null, null,
                null, "steel_route", options);
    }
}
