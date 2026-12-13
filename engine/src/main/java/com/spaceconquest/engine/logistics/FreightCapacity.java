package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipPayloadCapacity;

/** Shared payload accounting for passenger occupancy and all cargo aboard a freighter. */
final class FreightCapacity {
    private FreightCapacity() {}

    static double remainingKg(ShipDesign design, ShipInstance ship) {
        return ShipPayloadCapacity.remainingKg(design, ship);
    }

    static boolean canAdd(ShipDesign design, ShipInstance ship, double additionalKg) {
        return Double.isFinite(additionalKg) && additionalKg >= 0.0
                && remainingKg(design, ship) + 1e-6 >= additionalKg;
    }

}
