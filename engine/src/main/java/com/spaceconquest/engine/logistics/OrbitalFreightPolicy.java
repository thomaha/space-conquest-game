package com.spaceconquest.engine.logistics;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;

/** Data-defined default resupply window for orbital station freight orders. */
public record OrbitalFreightPolicy(double triggerDays, double targetStockDays, double arrivalSafetyDays) {
    public OrbitalFreightPolicy {
        if (!Double.isFinite(triggerDays) || triggerDays <= 0
                || !Double.isFinite(targetStockDays) || targetStockDays <= triggerDays
                || !Double.isFinite(arrivalSafetyDays) || arrivalSafetyDays < 0)
            throw new IllegalArgumentException("Invalid orbital freight policy");
    }

    public static OrbitalFreightPolicy load() { return Loaded.VALUE; }

    public double effectiveTriggerDays(double orderTriggerDays, double travelDays) {
        if (!Double.isFinite(orderTriggerDays) || orderTriggerDays <= 0
                || !Double.isFinite(travelDays) || travelDays < 0)
            return Double.POSITIVE_INFINITY;
        return Math.max(orderTriggerDays, travelDays + arrivalSafetyDays);
    }

    public boolean shouldLaunch(double reserveDays, double orderTriggerDays, double travelDays) {
        return Double.isFinite(reserveDays) && reserveDays <= effectiveTriggerDays(orderTriggerDays, travelDays);
    }

    private static final class Loaded {
        private static final OrbitalFreightPolicy VALUE = read();
        private static OrbitalFreightPolicy read() {
            try (var input = OrbitalFreightPolicy.class.getResourceAsStream("/orbital_freight_policy.json")) {
                if (input == null) throw new IOException("Missing orbital freight policy");
                return new ObjectMapper().readValue(input, OrbitalFreightPolicy.class);
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }
}
