package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.Profession;

/** Shared daily payroll estimates using the application-defined crew mix. */
public final class FacilityPayroll {
    private FacilityPayroll() {}

    public static double dailyCostCredits(IndustrialFacility facility, int workers) {
        if (facility == null || workers <= 0) return 0;
        var equipment = facility.productionEquipment();
        if (equipment == null)
            return workers * Profession.getBaseWageForProfession(facility.workerProfessionId());
        return equipment.workersByProfession(workers).entrySet().stream()
                .mapToDouble(entry -> entry.getValue() * Profession.getBaseWageForProfession(entry.getKey()))
                .sum();
    }

    public static int affordableWorkers(IndustrialFacility facility, double availableCredits) {
        if (facility == null || !Double.isFinite(availableCredits) || availableCredits < 0) return 0;
        int low = 0;
        int high = Math.max(0, facility.allocatedWorkers());
        while (low < high) {
            int candidate = low + (high - low + 1) / 2;
            if (dailyCostCredits(facility, candidate) <= availableCredits + 1e-9) low = candidate;
            else high = candidate - 1;
        }
        return low;
    }
}
