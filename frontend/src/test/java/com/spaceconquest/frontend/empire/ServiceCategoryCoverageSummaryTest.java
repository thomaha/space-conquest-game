package com.spaceconquest.frontend.empire;

import com.spaceconquest.engine.economy.ServiceSectorAccount;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceCategoryCoverageSummaryTest {
    @Test
    void aggregatesRequiredAndDeliveredUnitsSeparatelyByCategory() {
        var first = account("earth", 60, 30, 40, 15);
        var second = account("mars", 20, 10, 10, 0);

        var summary = ServiceCategoryCoverageSummary.from(List.of(first, second));

        assertTrue(summary.available());
        assertEquals(40, summary.operational().deliveredUnits(), 1e-9);
        assertEquals(80, summary.operational().requiredUnits(), 1e-9);
        assertEquals(0.5, summary.operational().coverageRatio(), 1e-9);
        assertEquals(15, summary.professional().deliveredUnits(), 1e-9);
        assertEquals(50, summary.professional().requiredUnits(), 1e-9);
        assertEquals(0.3, summary.professional().coverageRatio(), 1e-9);
    }

    @Test
    void reportsUnavailableWhenSnapshotsHaveNoCategoryResults() {
        var summary = ServiceCategoryCoverageSummary.from(List.of(ServiceSectorAccount.empty("earth")));
        assertFalse(summary.available());
    }

    @Test
    void displaysHouseholdAndFactorySurplusCoverageAboveBaseline() {
        var account = ServiceSectorAccount.empty("earth").settleAgainstCategories(
                0, 0, 0, 0, 0, 0, 20, 10, 20, 1,
                Map.of("operational", 20.0), Map.of("operational", 10.0),
                Map.of("operational", 20.0));

        var summary = ServiceCategoryCoverageSummary.from(List.of(account));

        assertEquals(2.0, summary.operational().deliveryRatio(), 1e-9);
        assertEquals("200.0%", SystemEconomyWorkbenchCard.categoryCoverageLabel(summary.operational()));
    }

    @Test
    void zeroDemandCategoryIsNeutralRatherThanAReportedFullDelivery() {
        var summary = ServiceCategoryCoverageSummary.from(List.of(account("earth", 10, 10, 0, 0)));

        assertTrue(summary.available());
        assertEquals(0, summary.professional().requiredUnits(), 1e-9);
        assertEquals(1.0, summary.professional().coverageRatio(), 1e-9);
        assertEquals("no requirement", SystemEconomyWorkbenchCard.categoryCoverageLabel(
                summary.professional()));
    }

    private ServiceSectorAccount account(String bodyId, double operationalRequired,
            double operationalDelivered, double professionalRequired, double professionalDelivered) {
        double required = operationalRequired + professionalRequired;
        double delivered = operationalDelivered + professionalDelivered;
        return ServiceSectorAccount.empty(bodyId).settleAgainstCategories(0, 0, 0, 0, 0, 0,
                required, required, delivered, 1,
                Map.of("operational", operationalRequired, "professional", professionalRequired),
                Map.of("operational", operationalDelivered, "professional", professionalDelivered));
    }
}
