package com.spaceconquest.engine.ship;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CabinAtmosphereStateTest {
    @Test
    void leakageAndReplenishmentKeepCabinGasSeparateFromCargo() {
        CabinAtmosphereState initial = new CabinAtmosphereState(Map.of("nitrogen_gas", 8.0, "oxygen_gas", 2.0));

        var leaked = initial.leak(Map.of("nitrogen_gas", 1.0, "oxygen_gas", 0.25));
        assertEquals(7.0, leaked.remainingAtmosphere().gasKg().get("nitrogen_gas"), 1e-9);
        assertEquals(0.25, leaked.lostKg().get("oxygen_gas"), 1e-9);
        assertEquals(8.0, initial.gasKg().get("nitrogen_gas"));

        var replenished = leaked.remainingAtmosphere().replenish(
                Map.of("nitrogen_gas", 8.0, "oxygen_gas", 2.0),
                Map.of("nitrogen_gas", 0.5, "oxygen_gas", 1.0));
        assertEquals(7.5, replenished.atmosphere().gasKg().get("nitrogen_gas"), 1e-9);
        assertEquals(2.0, replenished.atmosphere().gasKg().get("oxygen_gas"), 1e-9);
        assertEquals(0.75, replenished.remainingCargoKg().get("oxygen_gas"), 1e-9);
        assertEquals(0.5, replenished.transferredKg().get("nitrogen_gas"), 1e-9);
        assertEquals(0.25, replenished.transferredKg().get("oxygen_gas"), 1e-9);
    }

    @Test
    void shipSupplyUpdatesPreserveCabinAtmosphere() {
        var cabin = new CabinAtmosphereState(Map.of("nitrogen_gas", 8.0));
        var supplies = ShipSupplyState.empty().withCabinAtmosphere(cabin)
                .withMaterials(Map.of("oxygen_gas", 2.0)).withPreservation(CargoPreservationState.empty());

        assertEquals(cabin, supplies.cabinAtmosphere());
        assertEquals(cabin, supplies.withTimeline(null).cabinAtmosphere());
    }

    @Test
    void replenishmentRejectsInvalidCargoMass() {
        var cabin = CabinAtmosphereState.empty();
        assertThrows(IllegalArgumentException.class, () -> cabin.replenish(
                Map.of("oxygen_gas", 1.0), Map.of("oxygen_gas", Double.NaN)));
        assertThrows(IllegalArgumentException.class, () -> cabin.replenish(
                Map.of("oxygen_gas", 1.0), Map.of("oxygen_gas", -1.0)));
    }
}
