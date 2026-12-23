package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.Material;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialGradePolicyTest {
    @Test
    void higherGradesSatisfyMinimumGradeInAscendingOrder() {
        var catalog = List.of(material("electronics_l2", "electronics", 2),
                material("electronics_l3", "electronics", 3),
                material("electronics_l6", "electronics", 6),
                material("computers_l6", "computers", 6));

        assertEquals(List.of("electronics_l3", "electronics_l6"),
                MaterialGradePolicy.qualifyingMaterialIds("electronics_l3", catalog));
    }

    @Test
    void catalogMarksTheExistingElectronicsPilotAsGradeSix() throws IOException {
        var catalog = DataModelLoader.loadMaterials();

        var electronics = catalog.stream().filter(material -> material.id().equals("electronics")).findFirst().orElseThrow();
        var advanced = catalog.stream().filter(material -> material.id().equals("electronics_l6")).findFirst().orElseThrow();

        assertEquals("electronics", electronics.gradeFamily());
        assertEquals(1, electronics.grade());
        assertEquals("electronics", advanced.gradeFamily());
        assertEquals(6, advanced.grade());
    }

    @Test
    void higherAluminumCopperGradesSatisfyTheirGradeOneHullBills() throws IOException {
        var catalog = DataModelLoader.loadMaterials();

        var qualifying = MaterialGradePolicy.qualifyingMaterialIds("formed_ship_structure", catalog);
        assertEquals(gradedIds("formed_ship_structure"), qualifying);
        assertFalse(qualifying.contains("formed_aluminum_lithium_2195_structure_l10"));
        assertFalse(qualifying.contains("formed_carbon_fiber_structure_l10"));
    }

    @Test
    void higherAluminumLithiumGradesSatisfyGradeOneHullStockNeeds() throws IOException {
        var catalog = DataModelLoader.loadMaterials();
        var qualifying = MaterialGradePolicy.qualifyingMaterialIds(
                "formed_aluminum_lithium_2195_structure", catalog);

        assertEquals(gradedIds("formed_aluminum_lithium_2195_structure"), qualifying);
        var stock = Map.of("formed_aluminum_lithium_2195_structure_l10",
                new MaterialGradePolicy.MarketStock(1000, 3));
        var plan = MaterialGradePolicy.planMarketInputs(
                Map.of("formed_aluminum_lithium_2195_structure", 1000.0), 1, stock, catalog);

        assertEquals(1, plan.batches(), 1e-7);
        assertEquals(Map.of("formed_aluminum_lithium_2195_structure_l10", 1000.0), plan.purchaseKg());
    }

    @Test
    void marketPlanCanUseHigherShipStructureStockForGradeOneConstruction() throws IOException {
        var catalog = DataModelLoader.loadMaterials();
        var stock = Map.of("formed_ship_structure_l4", new MaterialGradePolicy.MarketStock(5000, 2));

        var plan = MaterialGradePolicy.planMarketInputs(Map.of("formed_ship_structure", 5000.0), 1, stock, catalog);

        assertEquals(1, plan.batches(), 1e-7);
        assertEquals(Map.of("formed_ship_structure_l4", 5000.0), plan.purchaseKg());
        assertEquals(10000, plan.costCredits(), 1e-7);
    }

    @Test
    void constructionRecoveryUsesDeclaredYieldForHigherGradesAndPreservesTheirAssay() throws IOException {
        var catalog = DataModelLoader.loadMaterials();
        var generation = DevelopmentKnowledge.definition("orbital_methane_gas_liquefaction").generation(1);

        var profiles = EquipmentRecoveryCatalog.constructionRecoveryProfiles(generation, catalog);
        var gradeTwo = profiles.get("formed_ship_structure_l2");
        var receipt = FactoryConstructionMaterialReceipt.allocate(Map.of("formed_ship_structure", 1000.0),
                Map.of("formed_ship_structure_l2", 1000.0),
                profiles.entrySet().stream().collect(java.util.stream.Collectors.toMap(
                        Map.Entry::getKey, entry -> entry.getValue().outputsKgPerInputKg())),
                profiles.entrySet().stream().collect(java.util.stream.Collectors.toMap(
                        Map.Entry::getKey, entry -> entry.getValue().residualKgPerInputKg())));

        assertEquals(Map.of("formed_ship_structure_l2", 0.7), gradeTwo.outputsKgPerInputKg());
        assertEquals(0.3, gradeTwo.residualKgPerInputKg(), 1e-9);
        assertEquals("formed_ship_structure_l2", receipt.getFirst().sourceMaterialId());
        assertEquals(gradeTwo.outputsKgPerInputKg(), receipt.getFirst().recoveryOutputsKgPerInputKg());
    }

    @Test
    void higherArmorPlateGradesSatisfyLowerArmorPlateRequirements() throws IOException {
        var catalog = DataModelLoader.loadMaterials();

        assertEquals(List.of("steel_armor_plate", "steel_armor_plate_l2", "steel_armor_plate_l3",
                        "steel_armor_plate_l4", "steel_armor_plate_l5", "steel_armor_plate_l6",
                        "steel_armor_plate_l7", "steel_armor_plate_l8", "steel_armor_plate_l9",
                        "steel_armor_plate_l10"),
                MaterialGradePolicy.qualifyingMaterialIds("steel_armor_plate", catalog));
    }

    @Test
    void ungradedMaterialsRemainExactMatchOnly() {
        var catalog = List.of(material("steel", null, 0), material("electronics_l6", "electronics", 6));

        assertEquals(List.of("steel"), MaterialGradePolicy.qualifyingMaterialIds("steel", catalog));
    }

    @Test
    void marketPlanUsesLowestQualifyingGradeAndHigherGradesForShortfall() {
        var catalog = List.of(material("electronics_l3", "electronics", 3),
                material("electronics_l6", "electronics", 6));
        var stock = Map.of("electronics_l3", new MaterialGradePolicy.MarketStock(4, 1),
                "electronics_l6", new MaterialGradePolicy.MarketStock(8, 3));

        var plan = MaterialGradePolicy.planMarketInputs(Map.of("electronics_l3", 10.0), 2, stock, catalog);

        assertEquals(1.2, plan.batches(), 1e-7);
        assertEquals(4, plan.purchaseKg().get("electronics_l3"), 1e-7);
        assertEquals(8, plan.purchaseKg().get("electronics_l6"), 1e-7);
        assertEquals(28, plan.costCredits(), 1e-7);
    }

    @Test
    void gradeAwareShortfallsUseHigherStockAndReserveItForStricterRequirements() {
        var catalog = List.of(material("electronics_l3", "electronics", 3),
                material("electronics_l6", "electronics", 6));
        var stock = Map.of("electronics_l3", new MaterialGradePolicy.MarketStock(5, 1),
                "electronics_l6", new MaterialGradePolicy.MarketStock(8, 3));

        var shortfalls = MaterialGradePolicy.marketShortfallsKg(
                Map.of("electronics_l3", 10.0, "electronics_l6", 5.0), 1, stock, catalog);

        assertEquals(Map.of("electronics_l3", 2.0), shortfalls);
    }

    @Test
    void emptyStockDoesNotSatisfyARequirementSmallerThanTheOldAbsoluteTolerance() {
        var catalog = List.of(material("tiny_input", null, 0));
        var plan = MaterialGradePolicy.planMarketInputs(Map.of("tiny_input", 1e-12), 1,
                Map.of("tiny_input", new MaterialGradePolicy.MarketStock(0, 1)), catalog);

        assertEquals(0, plan.batches());
        assertEquals(Map.of("tiny_input", 1e-12), MaterialGradePolicy.marketShortfallsKg(
                Map.of("tiny_input", 1e-12), 1,
                Map.of("tiny_input", new MaterialGradePolicy.MarketStock(0, 1)), catalog));
    }

    @Test
    void stricterGradeNeedReservesHigherGradeStockBeforeLowerGradeNeed() {
        var catalog = List.of(material("electronics_l3", "electronics", 3),
                material("electronics_l6", "electronics", 6));
        var stock = Map.of("electronics_l3", new MaterialGradePolicy.MarketStock(10, 1),
                "electronics_l6", new MaterialGradePolicy.MarketStock(10, 3));

        var plan = MaterialGradePolicy.planMarketInputs(
                Map.of("electronics_l3", 10.0, "electronics_l6", 10.0), 1, stock, catalog);

        assertEquals(1, plan.batches(), 1e-7);
        assertEquals(Map.of("electronics_l3", 10.0, "electronics_l6", 10.0), plan.purchaseKg());
    }

    @Test
    void partialPlanAccountsForHigherGradeStockSharedByStrictAndFlexibleInputs() {
        var catalog = List.of(material("electronics_l1", "electronics", 1),
                material("electronics_l3", "electronics", 3),
                material("electronics_l6", "electronics", 6));
        var stock = Map.of("electronics_l3", new MaterialGradePolicy.MarketStock(10, 2));

        var plan = MaterialGradePolicy.planMarketInputs(
                Map.of("electronics_l1", 10.0, "electronics_l3", 10.0), 2, stock, catalog);

        assertEquals(0.5, plan.batches(), 1e-12);
        assertEquals(Map.of("electronics_l3", 10.0), plan.purchaseKg());
    }

    @Test
    void sourceReceiptAllocationPreservesGradesAcrossStationBills() {
        var catalog = List.of(material("electronics_l3", "electronics", 3),
                material("electronics_l6", "electronics", 6));

        var receipt = MaterialGradePolicy.allocateSources(
                Map.of("electronics_l3", 5.0, "electronics_l6", 5.0),
                Map.of("electronics_l6", 10.0), catalog);

        assertEquals(Map.of("electronics_l6", 10.0), receipt);
        assertTrue(MaterialGradePolicy.allocateSources(
                Map.of("electronics_l3", 10.0, "electronics_l6", 10.0),
                Map.of("electronics_l6", 10.0), catalog).isEmpty());
    }

    private static Material material(String id, String family, int grade) {
        return new Material(id, id, "test material", false, Map.of("Fe", 100.0), 1, 1, 1,
                null, null, family, grade);
    }

    private static List<String> gradedIds(String baseId) {
        return java.util.stream.IntStream.rangeClosed(1, 10)
                .mapToObj(grade -> grade == 1 ? baseId : baseId + "_l" + grade).toList();
    }
}
