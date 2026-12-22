package com.spaceconquest.engine.industry;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OreAssayTest {
    @Test void roundedAssayTotalsAreNormalizedButMaterialErrorsAreRejected() {
        var rounded = new OreAssay(Map.of("Cu", 31.25, "Fe", 68.750008));
        assertEquals(100, rounded.massPercent().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-12);
        assertThrows(IllegalArgumentException.class, () -> new OreAssay(Map.of("Cu", 31.25, "Fe", 68.751)));

        var roundedFamilies = OreAssay.validateHydrocarbonFamilies(Map.of("paraffins", 60.0,
                "naphthenes", 40.000008));
        assertEquals(100, roundedFamilies.values().stream().mapToDouble(Double::doubleValue).sum(), 1e-12);
        assertThrows(IllegalArgumentException.class, () -> OreAssay.validateHydrocarbonFamilies(
                Map.of("paraffins", 60.0, "naphthenes", 40.001)));
    }

    @Test void elementalComparisonAllowsOnlyFloatingPointBlendNoise() {
        var carbonDioxide = OreAssay.standard("carbon_dioxide_gas");
        var blended = new OreAssay(Map.of("C", 27.272727110197653, "O", 72.72727288980236));
        var contaminated = new OreAssay(Map.of("C", 27.272725, "O", 72.727275));

        assertTrue(blended.sameElementalComposition(carbonDioxide));
        assertFalse(contaminated.sameElementalComposition(carbonDioxide));
    }

    @Test void largeInventoryWithdrawalsAllowRelativeFloatingPointRoundingButRejectRealOverdraw() {
        double bulk = 26_688_383_831.931442;
        double tracked = 26_688_383_831.931446;
        var inventory = new OreInventory(List.of(new OreLot("limestone", "quarry", tracked,
                OreAssay.standard("limestone"))));

        var withdrawn = inventory.take("limestone", bulk, bulk);
        assertEquals(tracked, withdrawn.massKg("limestone"), 1e-5);
        assertEquals(0, inventory.remove("limestone", bulk, bulk).massKg("limestone"), 1e-5);
        assertThrows(IllegalArgumentException.class, () -> inventory.take("limestone", bulk + 1, bulk));
    }

    @Test void distillationCurvesBlendAndNaphthaCutUsesDataDefinedBoilingPoints() throws Exception {
        var reference = OreAssay.standard("hydrocarbons");
        assertEquals(400000, 500000 * reference.fractionInBoilingRangeC(32, 193) * .75 / .85, 1e-4,
                reference.toString());
        assertEquals(340000, reference.elementsKgInBoilingRangeC(32, 193, 500000).get("C"), 1e-8);
        assertEquals(60000, reference.elementsKgInBoilingRangeC(32, 193, 500000).get("H"), 1e-8);
        assertEquals(reference.fractionInBoilingRangeC(32, 193) * 100,
                reference.familyVolumesInBoilingRangeC(32, 193).values().stream().mapToDouble(Double::doubleValue).sum(), 1e-8);
        assertEquals(3, DataModelLoader.loadMaterials().stream().filter(m -> m.id().equals("hydrocarbons"))
                .findFirst().orElseThrow().depositAssays().stream()
                .filter(assay -> !assay.distillationElementMassPercentByBoilingPointC().isEmpty()).count());
        var light = new OreAssay(Map.of("C", 85.0, "H", 15.0), Map.of(),
                Map.of(20.0, 0.0, 32.0, 3.0, 88.0, 45.0, 193.0, 92.0, 271.0, 96.0, 321.0, 98.0, 425.0, 100.0));
        var heavy = new OreAssay(Map.of("C", 85.0, "H", 15.0), Map.of(),
                Map.of(20.0, 0.0, 32.0, 8.0, 88.0, 26.0, 193.0, 70.0, 271.0, 86.0, 321.0, 94.0, 425.0, 100.0));
        var blend = light.blend(250, heavy, 750);
        assertEquals(.62, heavy.fractionInBoilingRangeC(32, 193), 1e-12);
        assertEquals(.6875, blend.fractionInBoilingRangeC(32, 193), 1e-12);
        assertEquals(0, blend.distillationCurveForCutC(32, 193).get(32.0), 1e-12);
        assertEquals(100, blend.distillationCurveForCutC(32, 193).get(193.0), 1e-12);
        var densityBlend = new OreAssay(Map.of("C", 85.0, "H", 15.0), Map.of(), Map.of(), .75)
                .blend(500, new OreAssay(Map.of("C", 85.0, "H", 15.0), Map.of(), Map.of(), 1.0), 500);
        assertEquals(2.0 / (1 / .75 + 1), densityBlend.densityKgPerL(), 1e-12);
        assertEquals(3, DataModelLoader.loadMaterials().stream().filter(m -> m.id().equals("hydrocarbons"))
                .findFirst().orElseThrow().depositAssays().size());
        assertEquals(reference.distillationFamilyVolumePercentByBoilingPointC(),
                reference.blend(0, reference, 500).distillationFamilyVolumePercentByBoilingPointC());
        assertThrows(IllegalArgumentException.class, () -> new OreAssay(Map.of("C", 85.0, "H", 15.0), Map.of(),
                Map.of(20.0, 10.0, 193.0, 100.0)));
    }

    @Test void hydrocarbonFamilyVolumeAssaysAreDataDefinedAndBlendWithTheirPhysicalLots() {
        var reference = OreAssay.standard("petrochemical_naphtha");
        assertEquals(Map.of("n_paraffins", 40.0, "iso_paraffins", 15.0, "olefins", 0.0, "naphthenes", 33.0, "aromatics", 12.0),
                reference.hydrocarbonFamilyVolumePercent());
        var paraffinic = new OreAssay(Map.of("C", 85.0, "H", 15.0),
                Map.of("n_paraffins", 50.0, "iso_paraffins", 20.0, "olefins", 0.0, "naphthenes", 20.0, "aromatics", 10.0));
        var naphthenic = new OreAssay(Map.of("C", 85.0, "H", 15.0),
                Map.of("n_paraffins", 26.0, "iso_paraffins", 14.0, "olefins", 0.0, "naphthenes", 45.0, "aromatics", 15.0));
        assertTrue(paraffinic.sameElementalComposition(naphthenic));
        assertFalse(paraffinic.sameComposition(naphthenic));
        var stock = new OreInventory(List.of(new OreLot("petrochemical_naphtha", "source:a", 250, paraffinic),
                new OreLot("petrochemical_naphtha", "source:b", 750, naphthenic)));
        var blended = stock.assay("petrochemical_naphtha", 1000);
        assertEquals(47.5, blended.hydrocarbonFamilyVolumePercent().get("n_paraffins")
                + blended.hydrocarbonFamilyVolumePercent().get("iso_paraffins"), 1e-12);
        assertEquals(38.75, blended.hydrocarbonFamilyVolumePercent().get("naphthenes"), 1e-12);
        assertEquals(13.75, blended.hydrocarbonFamilyVolumePercent().get("aromatics"), 1e-12);
        assertEquals(blended.hydrocarbonFamilyVolumePercent(), stock.take("petrochemical_naphtha", 500, 1000)
                .assay("petrochemical_naphtha", 500).hydrocarbonFamilyVolumePercent());
        assertTrue(paraffinic.blend(10, OreAssay.standard("refined_copper"), 10)
                .hydrocarbonFamilyVolumePercent().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> new OreAssay(Map.of("C", 85.0, "H", 15.0),
                Map.of("paraffins", 55.0, "naphthenes", 30.0)));
    }

    @Test void blendingDifferentHydrocarbonFamilyCutsUsesBlendedTerminalComposition() {
        var elemental = Map.of("C", 85.0, "H", 15.0);
        var light = new OreAssay(elemental, Map.of("paraffins", 60.0, "naphthenes", 40.0),
                Map.of(20.0, 0.0, 100.0, 50.0, 200.0, 100.0), null, Map.of(),
                Map.of(20.0, Map.of("paraffins", 0.0, "naphthenes", 0.0),
                        100.0, Map.of("paraffins", 30.0, "naphthenes", 20.0),
                        200.0, Map.of("paraffins", 60.0, "naphthenes", 40.0)));
        var heavy = new OreAssay(elemental, Map.of("paraffins", 20.0, "naphthenes", 80.0),
                Map.of(20.0, 0.0, 100.0, 50.0, 200.0, 100.0), null, Map.of(),
                Map.of(20.0, Map.of("paraffins", 0.0, "naphthenes", 0.0),
                        100.0, Map.of("paraffins", 10.0, "naphthenes", 40.0),
                        200.0, Map.of("paraffins", 20.0, "naphthenes", 80.0)));

        var blended = light.blend(500, heavy, 500);

        assertEquals(Map.of("paraffins", 40.0, "naphthenes", 60.0),
                blended.hydrocarbonFamilyVolumePercent());
        assertEquals(blended.hydrocarbonFamilyVolumePercent(),
                blended.distillationFamilyVolumePercentByBoilingPointC().get(200.0));
        assertEquals(Map.of("paraffins", 20.0, "naphthenes", 30.0),
                blended.distillationFamilyVolumePercentByBoilingPointC().get(100.0));
    }

    @Test void cutElementAssaysBlendByFeedMassAndSurviveZeroMassBlend() {
        var reference = OreAssay.standard("hydrocarbons");
        var heavy = new OreAssay(Map.of("C", 85.0, "H", 15.0), Map.of(),
                Map.of(20.0, 0.0, 32.0, 8.0, 88.0, 26.0, 193.0, 70.0, 271.0, 86.0, 321.0, 94.0, 425.0, 100.0), .92,
                Map.of(20.0, Map.of("C", 0.0, "H", 0.0), 32.0, Map.of("C", 5.0, "H", 1.0),
                        88.0, Map.of("C", 17.48, "H", 3.2), 193.0, Map.of("C", 47.96195652, "H", 8.58152174),
                        271.0, Map.of("C", 68.0, "H", 12.0), 321.0, Map.of("C", 81.0, "H", 14.0),
                        425.0, Map.of("C", 85.0, "H", 15.0)));
        assertEquals(heavy.distillationElementMassPercentByBoilingPointC(),
                reference.blend(0, heavy, 100).distillationElementMassPercentByBoilingPointC());
        var blend = reference.blend(250, heavy, 750);
        assertEquals((71.0 * 250 + 47.96195652 * 750) / 1000,
                blend.distillationElementMassPercentByBoilingPointC().get(193.0).get("C"), 1e-10);
        assertEquals(500000 * (blend.distillationElementMassPercentByBoilingPointC().get(193.0).get("C")
                - blend.distillationElementMassPercentByBoilingPointC().get(32.0).get("C")) / 100,
                blend.elementsKgInBoilingRangeC(32, 193, 500000).get("C"), 1e-8);
    }

    @Test void tinyReferenceBalancesRemainAssayableInsteadOfLosingTheirUntrackedMass() {
        var empty = OreInventory.empty();
        assertEquals(OreAssay.standard("refined_copper"), empty.assay("refined_copper", 1e-10));
        assertEquals(1e-10, empty.take("refined_copper", 1e-10, 1e-10).massKg("refined_copper"), 1e-20);
        var partial = new OreInventory(List.of(new OreLot("refined_copper", "actual", 1e-8, OreAssay.standard("refined_copper"))));
        assertEquals(OreAssay.standard("refined_copper"), partial.assay("refined_copper", 1.01e-8));
    }
    @Test void tinyProvenanceLotDoesNotInvalidateAProportionalMarketWithdrawal() {
        var inventory = new OreInventory(List.of(
                new OreLot("copper_ore", "trace", 1e-200, OreAssay.standard("copper_ore")),
                new OreLot("copper_ore", "bulk", 1e100, OreAssay.standard("copper_ore"))));

        var transferred = inventory.take("copper_ore", 1e-200, 1e100);

        assertEquals(1e-200, transferred.massKg("copper_ore"), 1e-214);
        assertTrue(transferred.lots().stream().noneMatch(lot -> lot.originId().equals("trace")));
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
        var hydrocarbonAssay = new OreAssay(Map.of("C", 85.0, "H", 15.0),
                Map.of("n_paraffins", 40.0, "iso_paraffins", 15.0, "olefins", 0.0, "naphthenes", 33.0, "aromatics", 12.0),
                Map.of(20.0, 0.0, 32.0, 5.0, 88.0, 35.0, 193.0, 95.6666666667, 271.0, 97.0, 321.0, 99.0, 425.0, 100.0), .85,
                Map.of(20.0, Map.of("C", 0.0, "H", 0.0), 32.0, Map.of("C", 3.0, "H", 1.0),
                        88.0, Map.of("C", 25.5, "H", 4.5), 193.0, Map.of("C", 71.0, "H", 13.0),
                        271.0, Map.of("C", 76.5, "H", 13.5), 321.0, Map.of("C", 81.0, "H", 15.0),
                        425.0, Map.of("C", 85.0, "H", 15.0)),
                OreAssay.standard("hydrocarbons").distillationFamilyVolumePercentByBoilingPointC());
        var hydrocarbonDeposit = new GeologicalDeposit("naphtha", "moon", "petrochemical_naphtha", 1000, 1000,
                1, true, "owner", hydrocarbonAssay);
        var hydrocarbonState = GameState.builder().geologicalDeposits(List.of(hydrocarbonDeposit)).build();
        var restoredHydrocarbon = mapper.readValue(mapper.writeValueAsBytes(hydrocarbonState), GameState.class);
        assertEquals(hydrocarbonAssay, restoredHydrocarbon.geologicalDeposits().getFirst().assay());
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
