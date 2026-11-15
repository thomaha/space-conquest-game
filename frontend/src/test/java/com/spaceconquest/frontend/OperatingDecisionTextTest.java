package com.spaceconquest.frontend;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class OperatingDecisionTextTest {
    @Test void resolvesPolicyDecisionFieldsAndLocalizesOperatingReasons() {
        assertEquals("Operating at assigned capacity", OperatingDecisionText.reason(
                "ui.industry.operating.decision.assigned_capacity"));
        assertEquals("Fulfilling a funded contract; current margin is below target",
                OperatingDecisionText.reason("Fulfilling funded contract; current margin below target"));
        assertEquals("Operating decision details are unavailable", OperatingDecisionText.reason("legacy diagnostic"));
    }

    @Test void everyPolicyCatalogLabelHasLocalizedText() {
        for (var policy : com.spaceconquest.engine.governance.EmpirePolicyCatalog.all()) {
            assertLocalized(policy.nameFieldId());
            assertLocalized(policy.descriptionFieldId());
            for (var option : policy.options()) {
                assertLocalized(option.nameFieldId());
                assertLocalized(option.descriptionFieldId());
            }
        }
    }

    private static void assertLocalized(String fieldId) {
        assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"), fieldId);
    }
}
