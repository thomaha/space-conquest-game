package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;

/** Full-service staffing targets for public roles without a separate profession policy. */
public record PublicSectorWorkforcePolicy(double policePerResident, double engineersPerResident,
                                          double techniciansPerResident, double soldiersPerResident,
                                          double militiaTrainingCreditsPerDay) {
    public PublicSectorWorkforcePolicy {
        if (!positive(policePerResident) || !positive(engineersPerResident)
                || !positive(techniciansPerResident) || !positive(soldiersPerResident)
                || !Double.isFinite(militiaTrainingCreditsPerDay) || militiaTrainingCreditsPerDay < 0)
            throw new IllegalArgumentException("Invalid public-sector workforce policy");
    }

    public static PublicSectorWorkforcePolicy load() {
        try (var input = PublicSectorWorkforcePolicy.class.getResourceAsStream("/public_sector_workforce_policy.json")) {
            if (input == null) throw new IOException("Missing public-sector workforce policy");
            return new ObjectMapper().readValue(input, PublicSectorWorkforcePolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static boolean positive(double value) { return Double.isFinite(value) && value > 0; }
}
