package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.MarketOrder;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class HubPurchaseReservationsTest {
    @Test void aSmallShortageLeavesCashForRoutineDeliveries() {
        var hub = new CommercialHub("hub", "earth", 0, 100_000, 0, 10, Map.of(
                "steel", new MarketOrder("steel", 0, 100, 1, 1),
                "cement", new MarketOrder("cement", 0, 50, 2, 1)));
        var reservations = new HubPurchaseReservations(hub, Map.of("steel", 10.0, "cement", 500.0));
        double steel = 10 * IndustryMarketProcessor.WHOLESALE_SHARE;
        double cement = 50 * 2 * IndustryMarketProcessor.WHOLESALE_SHARE;
        assertEquals(1000 - steel - cement, reservations.available("machinery", 1000), 1e-9);
        assertEquals(1000 - cement, reservations.available("steel", 1000), 1e-9);
        reservations.record("steel", steel);
        assertEquals(1000 - steel - cement, reservations.available("machinery", 1000 - steel), 1e-9);
        assertEquals(1000 - steel, reservations.available("cement", 1000 - steel), 1e-9);
    }
}
