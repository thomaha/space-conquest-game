package com.spaceconquest.engine.ship;

import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class ShipyardTravelIntentTest {
    @Test void ledgerCopiesRetainSavedRemoteYardDestination() {
        var intent = new ShipyardTravelIntent("owner", "fleet", "remote-system",
                FleetLocation.Kind.DOCKED, "remote-yard");
        var ledger = ShipyardLedger.empty().travelIntent("fleet", intent);

        var updated = ledger.append(new ShipyardReceipt(1, "order", "owner", "yard-owner",
                "sol", "local-yard", 1, 2, 1, false, "Working"));

        assertEquals(Map.of("fleet", intent), updated.travelIntents());
        assertTrue(new ShipyardTravelIntent("owner", "fleet", "remote-system",
                FleetLocation.Kind.DOCKED, "remote-yard").equals(intent));
        assertTrue(intent.arrivedAt(new Fleet("fleet", "Fleet", "owner", "remote-system", "", 0, 0, 0,
                false, "PASSIVE", java.util.List.of(), FleetLocation.at(FleetLocation.Site.deepSpace()))));
    }
    @Test void explicitArrivalAttemptIsRetainedAsSavedIntentState() {
        var intent = new ShipyardTravelIntent("owner", "fleet", "remote-system", FleetLocation.Kind.DOCKED,
                "remote-yard", "ship", "design", false, ShipyardTravelIntent.RefitPolicy.BEST_AVAILABLE)
                .attemptedAtArrival();
        var saved = ShipyardLedger.empty().travelIntent("fleet", intent);

        assertTrue(intent.arrivalAttempted());
        assertTrue(saved.travelIntents().get("fleet").arrivalAttempted());
        assertSame(intent, intent.attemptedAtArrival());
    }
}
