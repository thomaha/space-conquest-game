package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ShipSupplyOutcomeDisplayTest {
    @Test
    void translatesStoredOutcomesAndHidesInternalIdentifiers() {
        assertEquals("Coasting supply delivery is scheduled; stock is reserved for all pending orders.",
                ShipSupplyOutcomeDisplay.text(GameState.builder().build(),
                        "Scheduled coasting delivery; reserved stock covers all pending orders."));
        String delivered = ShipSupplyOutcomeDisplay.text(GameState.builder().build(),
                "Delivered 12 kg PROPELLANT to internal-ship-42 during coasting. Replanned the remaining coast and powered braking.");
        assertEquals("Delivered 12 kg of propellant to Unknown ship during coasting. The remaining coast and powered braking were replanned.", delivered);
        assertFalse(delivered.contains("internal-ship-42"));
        assertEquals("The supply order status changed.", ShipSupplyOutcomeDisplay.text(GameState.builder().build(), "unrecognized status id"));
    }
}
