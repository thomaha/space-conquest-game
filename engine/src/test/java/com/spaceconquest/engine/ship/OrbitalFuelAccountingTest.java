package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.logistics.TradeRoute;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class OrbitalFuelAccountingTest {
    private ShipDesign design() {
        return new ShipDesign("orbital-test", "Orbital test ship", "owner", ShipRole.EXPLORER,
                "steel", List.of(), "steel", 0, 1_000, 2_000, 100, 0, 1, 0, 0, true, false);
    }

    private ShipInstance ship() {
        return new ShipInstance("orbital-test-ship", "orbital-test", "owner", 100, 0, 100,
                Map.of("refined_uranium", 10.0));
    }

    private OrbitalFlight.Burn burn() {
        return new OrbitalFlight.Burn(10, 1_000, 20, 0, "refined_uranium", .1);
    }

    private TradeRoute committed(double kg) {
        return new TradeRoute("freight", "Committed cargo", "owner", "earth", "mars",
                "refined_uranium", kg, 0, 100, List.of("orbital-test-ship"), 0, true)
                .withLoadedCargo(kg, kg);
    }

    @Test void burnCannotConsumeReactorFeedCommittedToFreight() {
        var ship = ship();
        var state = GameState.builder().tradeRoutes(List.of(committed(10))).build();

        assertNull(OrbitalFuelAccounting.pay(state, ship, design(), burn(), ShipPowerState.empty()));
    }

    @Test void burnCanUseOwnerSurplusWhilePreservingCommittedFreight() {
        var ship = ship();
        var state = GameState.builder().tradeRoutes(List.of(committed(5))).build();
        double mass = design().totalDryMassKg() + ship.currentFuelKg() + 10;
        double feed = mass * -Math.expm1(-10.0 / 1_000) * .1;

        var paid = OrbitalFuelAccounting.pay(state, ship, design(), burn(), ShipPowerState.empty());

        assertNotNull(paid);
        assertEquals(10 - feed, paid.storedCargoKg().get("refined_uranium"), 1e-9);
        assertEquals(5 - feed, ShipCargoAvailability.ownerCargoKg(state, paid, "refined_uranium"), 1e-9);
    }
}
