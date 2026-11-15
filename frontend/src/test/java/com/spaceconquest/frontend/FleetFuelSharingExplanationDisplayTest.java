package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class FleetFuelSharingExplanationDisplayTest {
    @Test
    void translatesExplanationsAndRemovesUnknownShipIds() {
        var state = GameState.builder().build();
        assertEquals("No fuel can be shared while respecting the selected supplier reserves.",
                FleetFuelSharingExplanationDisplay.text(state,
                        "No fuel can be shared while respecting the selected supplier reserves."));
        String explanation = FleetFuelSharingExplanationDisplay.text(state,
                "secret-ship-id: propulsion stock is already below the selected reserve; sharing will not reduce it further.");
        assertEquals("Unknown ship: propulsion stock is already below the selected reserve; sharing will not reduce it further.", explanation);
        assertFalse(explanation.contains("secret-ship-id"));
        assertEquals("Fuel sharing preview is unavailable. Refresh the selection and try again.",
                FleetFuelSharingExplanationDisplay.text(state, "unexpected internal message"));
    }
}
