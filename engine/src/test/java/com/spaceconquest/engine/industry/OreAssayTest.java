package com.spaceconquest.engine.industry;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.GameState;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OreAssayTest {
    @Test void tinyReferenceBalancesRemainAssayableInsteadOfLosingTheirUntrackedMass() {
        var empty = OreInventory.empty();
        assertEquals(OreAssay.standard("refined_copper"), empty.assay("refined_copper", 1e-10));
        assertEquals(1e-10, empty.take("refined_copper", 1e-10, 1e-10).massKg("refined_copper"), 1e-20);
        var partial = new OreInventory(List.of(new OreLot("refined_copper", "actual", 1e-8, OreAssay.standard("refined_copper"))));
        assertEquals(OreAssay.standard("refined_copper"), partial.assay("refined_copper", 1.01e-8));
    }
    @Test void inventoryRoundoffCannotQuoteAPureElementAboveOneHundredPercent() {
        var pure = new OreAssay(Map.of("Cu", 100.0));
        var inventory = new OreInventory(List.of(new OreLot("refined_copper", "first", .1, pure),
                new OreLot("refined_copper", "second", .2, pure)));
        assertTrue(inventory.massKg("refined_copper") > .3, "Exercise a rounded lot sum above recorded bulk");
        assertEquals(pure, inventory.assay("refined_copper", .3));
        assertEquals(.3, inventory.elementsKg("refined_copper", .3).get("Cu"), 1e-15);
        assertThrows(IllegalArgumentException.class, () -> inventory.assay("refined_copper", .2));
        assertThrows(IllegalArgumentException.class, () -> new OreAssay(Map.of("Cu", 100.001)));
    }

    @Test void gradesAndBlendsAccountForActualElementMass() {
        var mutable = new HashMap<>(Map.of("Cu", 1.0, "Si", 49.0, "O", 50.0));
        var lean = new OreAssay(mutable);
        mutable.put("Cu", 90.0);
        var rich = new OreAssay(Map.of("Cu", 25.0, "Fe", 25.0, "O", 50.0));
        assertEquals(10, lean.elementsKg(1000).get("Cu"));
        assertEquals(250, rich.elementsKg(1000).get("Cu"));
        var blended = lean.blend(3000, rich, 1000);
        assertEquals(.07, blended.fraction("Cu"), 1e-12);
        var actual = blended.elementsKg(4000);
        var expected = new HashMap<>(lean.elementsKg(3000));
        rich.elementsKg(1000).forEach((element, kg) -> expected.merge(element, kg, Double::sum));
        expected.forEach((element, kg) -> assertEquals(kg, actual.get(element), 1e-9));
        assertEquals(4000, actual.values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertThrows(UnsupportedOperationException.class, () -> lean.massPercent().put("Cu", 20.0));
        assertThrows(IllegalArgumentException.class, () -> new OreAssay(Map.of("Cu", 1.0)));
        assertThrows(IllegalArgumentException.class, () -> new OreAssay(Map.of("Cu", Double.NaN)));
        assertThrows(IllegalArgumentException.class, () -> rich.elementsKg(-1));
        assertThrows(IllegalArgumentException.class, () -> lean.blend(0, rich, 0));
        assertThrows(IllegalArgumentException.class, () -> lean.blend(Double.MAX_VALUE, rich, Double.MAX_VALUE));
        assertEquals(rich, lean.blend(0, rich, 100));
    }

    @Test void discoveryDepletionAndCurrentFormatPersistenceRetainTheDepositAssay() throws Exception {
        var rich = new OreAssay(Map.of("Cu", 25.0, "Si", 25.0, "O", 50.0));
        var deposit = new GeologicalDeposit("vein", "moon", "copper_ore", 1000, 1000, .3, false, "", rich);
        var prospecting = new ProspectingProcessor(new Random() {
            @Override public double nextDouble() { return 0; }
        });
        var discovered = prospecting.executeProspectingSurvey("moon", "owner", 1, 1, List.of(deposit)).getFirst();
        assertEquals(rich, discovered.assay());
        assertEquals("owner", discovered.ownerEntityId());
        assertTrue(discovered.isDiscovered());
        var depleted = discovered.withRemainingVolumeKg(600);
        assertEquals(rich, depleted.assay());
        assertEquals(.3, depleted.concentrationModifier());
        assertEquals(150, depleted.effectiveAssay().elementsKg(depleted.remainingVolumeKg()).get("Cu"));
        assertThrows(IllegalArgumentException.class, () -> depleted.withRemainingVolumeKg(700));
        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var state = GameState.builder().geologicalDeposits(List.of(depleted)).build();
        var restored = mapper.readValue(mapper.writeValueAsBytes(state), GameState.class);
        assertEquals(depleted, restored.geologicalDeposits().getFirst());
    }

    @Test void extractionRetainsBothDepositAssaysInsteadOfRelabelingOffworldOre() {
        var standard = new GeologicalDeposit("standard", "moon", "copper_ore", 1000, 1000, 1, true, "owner",
                OreAssay.standard("copper_ore"));
        var rich = new GeologicalDeposit("rich", "moon", "copper_ore", 1000, 1000, 1, true, "owner",
                new OreAssay(Map.of("Cu", 25.0, "Si", 25.0, "O", 50.0)));
        var deposits = new HashMap<>(Map.of(standard.id(), standard, rich.id(), rich));
        var inputs = List.of(new ProcessInput(ProcessInput.Source.DEPOSIT, "copper_ore", 100));
        assertEquals(20, ProcessInput.maximumBatches(GameState.builder().build(), "moon", inputs, deposits.values()));
        var extracted = ProcessInput.extractDeposits(deposits, "moon", inputs, 20);
        assertEquals(0, deposits.get("standard").remainingVolumeKg());
        assertEquals(standard.assay(), deposits.get("standard").assay());
        assertEquals(0, deposits.get("rich").remainingVolumeKg());
        assertEquals(rich.assay(), deposits.get("rich").assay());
        assertEquals(260, extracted.elementsKg("copper_ore", 2000).get("Cu"), 1e-9);
        assertEquals(2, extracted.lots().size());
        assertEquals(0, ProcessInput.maximumBatches(GameState.builder().build(), "moon", inputs, deposits.values()));
        assertThrows(IllegalStateException.class, () -> ProcessInput.consumeDeposits(deposits, "moon", inputs, 1));
        assertEquals(0, deposits.get("rich").remainingVolumeKg());
    }
}
