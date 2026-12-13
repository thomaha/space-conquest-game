package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HouseholdArtisanInventoryTest {
    @Test
    void inventorySurvivesUnrelatedHouseholdUpdates() {
        var inventory = new HouseholdArtisanInventory(Map.of("gold_ore", 12.5), 2.75);
        var account = new HouseholdAccount("world", "system", "empire", "human", "miner", 25,
                500, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none(), HouseholdDurables.empty())
                .withArtisanInventory(inventory);

        assertEquals(inventory, account.withSavingsCredits(450).artisanInventory());
        assertEquals(inventory, account.withFoodPantry(HouseholdFoodPantry.empty()).artisanInventory());
        assertEquals(2.75, inventory.produceConsumerGoods(ArtisanConsumerGoodsPolicy.load(), 0)
                .remainingInventory().farmlandHectares(), 1e-9);
    }

    @Test
    void rejectsInvalidInputStock() {
        assertThrows(IllegalArgumentException.class,
                () -> new HouseholdArtisanInventory(Map.of("gold_ore", -1.0)));
    }

    @Test
    void populationGroupUsesInputsGatheredAcrossItsArtisanActivities() {
        var groupInventory = new HouseholdArtisanInventory(Map.of("gold_ore", 4.0, "sawn_timber", 6.0));
        var production = groupInventory.produceConsumerGoods(ArtisanConsumerGoodsPolicy.load(), 1);

        assertEquals(0.01, production.plan().outputKg(), 1e-9);
        assertEquals(Map.of("gold_ore", 3.99, "sawn_timber", 6.0),
                production.remainingInventory().stockKg());
    }

    @Test
    void limitedInputsSupportOnlyTheCraftingThatStockCanCover() {
        var inventory = new HouseholdArtisanInventory(Map.of("gold_ore", 0.001));

        var production = inventory.produceConsumerGoods(ArtisanConsumerGoodsPolicy.load(), 1);

        assertEquals(0.001, production.plan().outputKg(), 1e-9);
        assertEquals(Map.of(), production.remainingInventory().stockKg());
    }

    @Test
    void separatePopulationGroupsKeepSeparateArtisanInventories() {
        var miner = household("miner").withArtisanInventory(
                new HouseholdArtisanInventory(Map.of("gold_ore", 0.006)));
        var crafter = household("industrial_worker").withArtisanInventory(
                new HouseholdArtisanInventory(Map.of("gold_ore", 0.004)));

        var production = miner.artisanInventory().produceConsumerGoods(ArtisanConsumerGoodsPolicy.load(), 0.5);

        assertEquals(0.005, production.plan().outputKg(), 1e-9);
        assertEquals(0.001, production.remainingInventory().stockKg().get("gold_ore"), 1e-9);
        assertEquals(0.004, crafter.artisanInventory().stockKg().get("gold_ore"), 1e-9);
    }

    @Test
    void cropsAndMinedMaterialsAreAlternativeConsumerGoodsInputs() {
        var policy = ArtisanConsumerGoodsPolicy.load();
        var plan = policy.plan(1, Map.of("harvested_crops", 0.01));

        assertEquals(0.01, plan.outputKg(), 1e-9);
        assertEquals(Map.of("harvested_crops", 0.01), plan.inputKgByMaterial());
        assertEquals(285, policy.householdInputReserveDays("harvested_crops"), 1e-9);
        assertEquals(30, policy.householdInputReserveDays("gold_ore"), 1e-9);
        assertEquals(2.85, policy.householdInputReserveKg("harvested_crops", 10), 1e-9);
        assertEquals(0.3, policy.householdInputReserveKg("gold_ore", 10), 1e-9);
        assertEquals(0, policy.householdInputReserveKg("unrelated_material", 10), 1e-9);
    }

    private HouseholdAccount household(String profession) {
        return new HouseholdAccount("world", "system", "empire", "human", profession, 25,
                500, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none(), HouseholdDurables.empty());
    }
}
