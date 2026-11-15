package com.spaceconquest.engine.industry;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FactoryConstructionMaterialReceiptTest {
    @Test void allocatesHigherGradeStockToHigherRequirementAndRetainsItsExactRecoveryRoute() {
        var requirements = Map.of("electronics", 100.0, "electronics_l5", 50.0);
        var sources = Map.of("electronics", 100.0, "electronics_l5", 50.0);
        var recovery = Map.of(
                "electronics", Map.of("recovered_electronics", 0.7),
                "electronics_l5", Map.of("recovered_electronics_l5", 0.85));
        var residuals = Map.of("electronics", 0.3, "electronics_l5", 0.15);

        var receipts = FactoryConstructionMaterialReceipt.allocate(requirements, sources, recovery, residuals);

        assertEquals(2, receipts.size());
        assertEquals("electronics_l5", receipts.get(0).sourceMaterialId());
        assertEquals(50.0, receipts.get(0).quantityKg(), 1e-8);
        assertEquals(Map.of("recovered_electronics_l5", 0.85), receipts.get(0).recoveryOutputsKgPerInputKg());
        assertEquals("electronics", receipts.get(1).sourceMaterialId());
        assertEquals(100.0, receipts.get(1).quantityKg(), 1e-8);
        assertEquals(Map.of("recovered_electronics", 0.7), receipts.get(1).recoveryOutputsKgPerInputKg());
    }

    @Test void rejectsConstructionReceiptsThatDoNotCoverTheEmbodiedBill() {
        assertThrows(IllegalArgumentException.class, () -> FactoryConstructionMaterialReceipt.allocate(
                Map.of("electronics", 100.0), Map.of("electronics_l10", 50.0),
                Map.of("electronics", Map.of("recovered_electronics", 0.7)),
                Map.of("electronics", 0.3)));
    }

    @Test void prefersRecoveryRouteForTheActualHigherGradeConstructionStock() {
        var receipts = FactoryConstructionMaterialReceipt.allocate(Map.of("electronics", 100.0),
                Map.of("electronics_l2", 100.0), Map.of(
                        "electronics", Map.of("recovered_electronics", 0.7),
                        "electronics_l2", Map.of("recovered_electronics_l2", 0.9)),
                Map.of("electronics", 0.3, "electronics_l2", 0.1));

        assertEquals("electronics_l2", receipts.getFirst().sourceMaterialId());
        assertEquals(Map.of("recovered_electronics_l2", 0.9), receipts.getFirst().recoveryOutputsKgPerInputKg());
        assertEquals(0.1, receipts.getFirst().residualKgPerInputKg(), 1e-8);
    }

    @Test void reusesLowerGradeRecoveryRouteOnlyForTheSameMaterialAssay() {
        var receipts = FactoryConstructionMaterialReceipt.allocate(Map.of("electronics", 100.0),
                Map.of("electronics_l2", 100.0),
                Map.of("electronics", Map.of("recovered_electronics", 0.7)), Map.of("electronics", 0.3));

        assertEquals(Map.of("recovered_electronics", 0.7), receipts.getFirst().recoveryOutputsKgPerInputKg());
        assertEquals(0.3, receipts.getFirst().residualKgPerInputKg(), 1e-8);
    }
}
