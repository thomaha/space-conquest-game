package com.spaceconquest.frontend.empire;

import com.spaceconquest.engine.economy.ServiceDeliveryRecord;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceCategoryCoverageSummaryTest {
    @Test
    void aggregatesRequiredAndDeliveredUnitsSeparatelyByCategory() {
        var first = account("earth", 30, 15, 20, 10, 10, 5);
        var second = account("mars", 10, 5, 10, 5, 0, 0);

        var summary = ServiceCategoryCoverageSummary.from(List.of(first, second));

        assertTrue(summary.available());
        assertEquals(20, summary.basic().deliveredUnits(), 1e-9);
        assertEquals(40, summary.basic().requiredUnits(), 1e-9);
        assertEquals(0.5, summary.basic().coverageRatio(), 1e-9);
        assertEquals(15, summary.skilled().deliveredUnits(), 1e-9);
        assertEquals(30, summary.skilled().requiredUnits(), 1e-9);
        assertEquals(0.5, summary.skilled().coverageRatio(), 1e-9);
        assertEquals(5, summary.professional().deliveredUnits(), 1e-9);
        assertEquals(10, summary.professional().requiredUnits(), 1e-9);
        assertEquals(0.5, summary.professional().coverageRatio(), 1e-9);
    }

    @Test
    void reportsUnavailableWhenSnapshotsHaveNoCategoryResults() {
        var summary = ServiceCategoryCoverageSummary.from(List.of(ServiceDeliveryRecord.empty("earth")));
        assertFalse(summary.available());
    }

    @Test
    void displaysHouseholdAndFactorySurplusCoverageAboveBaseline() {
        var account = ServiceDeliveryRecord.empty("earth").settleAgainstCategories(
                0, 0, 0, 0, 0, 0, 20, 10, 20, 1,
                Map.of("basic", 20.0), Map.of("basic", 10.0),
                Map.of("basic", 20.0));

        var summary = ServiceCategoryCoverageSummary.from(List.of(account));

        assertEquals(2.0, summary.basic().deliveryRatio(), 1e-9);
        assertEquals("200.0%", SystemEconomyWorkbenchCard.categoryCoverageLabel(summary.basic()));
    }

    @Test
    void zeroDemandCategoryIsNeutralRatherThanAReportedFullDelivery() {
        var summary = ServiceCategoryCoverageSummary.from(List.of(account("earth", 10, 10, 0, 0, 0, 0)));

        assertTrue(summary.available());
        assertEquals(0, summary.skilled().requiredUnits(), 1e-9);
        assertEquals(1.0, summary.skilled().coverageRatio(), 1e-9);
        assertEquals("no requirement", SystemEconomyWorkbenchCard.categoryCoverageLabel(
                summary.skilled()));
    }

    private ServiceDeliveryRecord account(String bodyId, double basicRequired, double basicDelivered,
            double skilledRequired, double skilledDelivered, double professionalRequired,
            double professionalDelivered) {
        double required = basicRequired + skilledRequired + professionalRequired;
        double delivered = basicDelivered + skilledDelivered + professionalDelivered;
        return ServiceDeliveryRecord.empty(bodyId).settleAgainstCategories(0, 0, 0, 0, 0, 0,
                required, required, delivered, 1,
                Map.of("basic", basicRequired, "skilled", skilledRequired, "professional", professionalRequired),
                Map.of("basic", basicDelivered, "skilled", skilledDelivered,
                        "professional", professionalDelivered));
    }
}
