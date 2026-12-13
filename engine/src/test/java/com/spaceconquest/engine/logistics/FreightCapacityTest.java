package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipPowerState;
import com.spaceconquest.engine.ship.ShipSupplyState;
import com.spaceconquest.engine.ship.ShipPayloadCapacity;
import com.spaceconquest.engine.ship.CabinAtmosphereState;
import com.spaceconquest.engine.ship.ShipRole;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FreightCapacityTest {
    @Test
    void internalCargoAndPassengersReduceSpaceAvailableForFreight() {
        var design = new ShipDesign("freighter", "Freighter", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(), "steel", 0, 1_000, 1_000, 0, 0, 1, 0, 0, true, false);
        var ship = new ShipInstance("ship", design.id(), "owner", 100, 0, 0,
                Map.of("food_matrix", 800.0, "water", 40.0), 2, "human",
                ShipInstance.MODE_CONSCIOUS, null, null);

        assertEquals(0.0, FreightCapacity.remainingKg(design, ship), 1e-9);
        assertFalse(FreightCapacity.canAdd(design, ship, 1));

        var partiallyLoaded = ship.withCargo(Map.of("food_matrix", 740.0, "water", 40.0));
        assertEquals(60.0, FreightCapacity.remainingKg(design, partiallyLoaded), 1e-9);
        assertTrue(FreightCapacity.canAdd(design, partiallyLoaded, 60));
        assertFalse(FreightCapacity.canAdd(design, partiallyLoaded, 60.1));
    }

    @Test
    void dedicatedFuelTanksAndLifeSupportInventoryUseTheirCorrectCapacityRules() {
        var design = new ShipDesign("freighter", "Freighter", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(), "steel", 0, 1_000, 1_000, 0, 0, 1, 0, 0, true, false);
        var power = new ShipPowerState(Map.of("uranium", 75.0), "rp1", "uranium", 0,
                true, 1, 1, 0, 0, 0, 0, 0, null, null);
        var supplies = new ShipSupplyState(Map.of("food_matrix", 100.0, "water", 50.0), null, "",
                com.spaceconquest.engine.ship.CargoPreservationState.empty(), List.of(), null,
                new CabinAtmosphereState(Map.of("oxygen", 25.0)));
        var ship = new ShipInstance("ship", design.id(), "owner", 100, 0, 200,
                Map.of("steel", 300.0), 1, "human", ShipInstance.MODE_CONSCIOUS,
                power, supplies);

        assertEquals(555.0, ShipPayloadCapacity.occupiedKg(ship), 1e-9);
        assertEquals(445.0, FreightCapacity.remainingKg(design, ship), 1e-9);
        assertTrue(FreightCapacity.canAdd(design, ship, 445));
        assertFalse(FreightCapacity.canAdd(design, ship, 445.1));
    }
}
