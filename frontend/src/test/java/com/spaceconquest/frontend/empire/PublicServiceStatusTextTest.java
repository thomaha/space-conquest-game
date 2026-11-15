package com.spaceconquest.frontend.empire;

import com.spaceconquest.frontend.LocalizationCatalog;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PublicServiceStatusTextTest {
    @Test void serviceNamesResolveToLocalizedLabelsWithoutExposingUnknownIds() {
        assertEquals("Education", PublicServiceStatusText.serviceName("education"));
        assertEquals(LocalizationCatalog.text("ui.economy.public_services.unknown_service"),
                PublicServiceStatusText.serviceName("future_internal_service_id"));
        assertEquals(LocalizationCatalog.text("ui.economy.public_services.unknown_service"),
                PublicServiceStatusText.serviceName(null));
    }
}
