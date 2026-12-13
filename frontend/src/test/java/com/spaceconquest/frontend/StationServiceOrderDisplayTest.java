package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.StationServiceOrder;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

class StationServiceOrderDisplayTest {
    @Test void restockStatusLocalizesProgressAndPhase() {
        var state = GameState.builder().build();
        var order = new StationServiceOrder("order", "owner", "station", "station", "ship",
                StationServiceOrder.ServiceType.SUPPLY_RESTOCK, null, 0, 0,
                Map.of("water", 10.0), Map.of("water", 4.0), 1, 2, 0,
                StationServiceOrder.Phase.TRANSFERRING, false, "", 0);

        String text = StationServiceOrderDisplay.text(state, order);

        assertTrue(text.contains(LocalizationCatalog.text("ui.ship_supply_storage.service_restock")));
        assertTrue(text.contains(LocalizationCatalog.text("ui.ship_supply_storage.service_phase.transferring")));
        assertTrue(text.contains(LocalizationCatalog.text("ui.ship_supply_storage.service_supplier")));
        assertTrue(text.contains(MaterialDisplayNames.quantitiesKg(Map.of("water", 4.0))));
        assertTrue(text.contains(MaterialDisplayNames.quantitiesKg(Map.of("water", 6.0))));
    }
}
