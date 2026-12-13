package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;

/** Defines which paid health and care professions contribute to delivered coverage. */
public record HealthWorkforcePolicy(String professionId, double requiredWorkersPerResident) {
    public HealthWorkforcePolicy {
        if (professionId == null || professionId.isBlank()
                || !Double.isFinite(requiredWorkersPerResident) || requiredWorkersPerResident <= 0)
            throw new IllegalArgumentException("Invalid health workforce policy");
    }

    public static HealthWorkforcePolicy load() {
        try (var input = HealthWorkforcePolicy.class.getResourceAsStream("/health_workforce_policy.json")) {
            if (input == null) throw new IOException("Missing health workforce policy");
            return new ObjectMapper().readValue(input, HealthWorkforcePolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    public double coverage(long paidMedicalWorkers, long population) {
        double targetCapacity = Math.max(0, population) * requiredWorkersPerResident;
        if (targetCapacity <= 0) return 0;
        return Math.clamp(Math.max(0, paidMedicalWorkers) / targetCapacity, 0, 1);
    }
}
