package com.spaceconquest.frontend;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ShipYardBlockerDisplayTest {
    @Test
    void translatesKnownQuoteBlockers() {
        assertEquals("Disembark passengers before refit work.",
                ShipYardBlockerDisplay.display("Disembark passengers before refit work."));
        assertEquals("The target loadout is not buildable with current capabilities.",
                ShipYardBlockerDisplay.display("The target loadout is not buildable: missing capability laser_tech_4"));
    }

    @Test
    void replacesDynamicMaterialIdsWithLocalizedNames() {
        String text = ShipYardBlockerDisplay.display("No valid recovery price for steel.");
        assertEquals("No valid recovery price for Steel.", text);
        assertFalse(text.contains("steel"));
    }

    @Test
    void localizesCargoQuantityAndHidesUnknownRawReasons() {
        assertEquals("Unload 125.50 kg of cargo to fit the target design.",
                ShipYardBlockerDisplay.display("Unload 125.50 kg of cargo to fit the target model."));
        assertEquals("Additional shipyard preparation is required.",
                ShipYardBlockerDisplay.display("Unknown blocker with internal-id"));
    }
}
