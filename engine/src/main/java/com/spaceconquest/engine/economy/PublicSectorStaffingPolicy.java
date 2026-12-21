package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;

/** Full-service public staffing targets and administrative efficiency policy. */
public record PublicSectorStaffingPolicy(double bureaucratsPerResident,
                                         double administrativeEfficiencyFloor,
                                         double policePerResident,
                                         double engineersPerResident,
                                         double techniciansPerResident,
                                         double soldiersPerResident,
                                         double recruitableSoldiersPerResident) {
    public PublicSectorStaffingPolicy {
        if (!valid(bureaucratsPerResident) || !fraction(administrativeEfficiencyFloor)
                || !valid(policePerResident) || !valid(engineersPerResident) || !valid(techniciansPerResident)
                || !valid(soldiersPerResident) || !valid(recruitableSoldiersPerResident))
            throw new IllegalArgumentException("Invalid public staffing target");
    }

    public static PublicSectorStaffingPolicy load() {
        try (var input = PublicSectorStaffingPolicy.class.getResourceAsStream("/public_sector_staffing_policy.json")) {
            if (input == null) throw new IOException("Missing public sector staffing policy");
            return new ObjectMapper().readValue(input, PublicSectorStaffingPolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static boolean valid(double value) { return Double.isFinite(value) && value >= 0; }
    private static boolean fraction(double value) { return valid(value) && value <= 1.0; }
}
