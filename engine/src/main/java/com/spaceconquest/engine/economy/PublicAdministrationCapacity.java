package com.spaceconquest.engine.economy;

import java.util.LinkedHashMap;
import java.util.Collections;
import java.util.Map;

/** Data-driven administrative staffing targets and the efficiency they support. */
public final class PublicAdministrationCapacity {
    private static final PublicSectorStaffingPolicy STAFFING = PublicSectorStaffingPolicy.load();
    private static final HealthWorkforcePolicy HEALTH = HealthWorkforcePolicy.load();

    private PublicAdministrationCapacity() {}

    public static long targetWorkers(long population, SystemEconomy economy) {
        double funding = economy == null ? 1.0 : Math.clamp(economy.publicServicesAllocation(), 0.0, 1.0);
        return targetWorkers(population, funding);
    }

    public static long targetWorkers(long population, double publicServicesAllocation) {
        if (population <= 0) return 0;
        double funding = Math.clamp(publicServicesAllocation, 0.0, 1.0);
        return (long) Math.floor(population * STAFFING.bureaucratsPerResident() * funding);
    }

    public static Map<String, Long> demandBySector(long population, SystemEconomy economy) {
        long totalTarget = targetWorkers(population, economy);
        if (totalTarget <= 0) return Map.of();

        Map<String, Double> weights = staffingWeights();
        double totalWeight = weights.values().stream().mapToDouble(Double::doubleValue).sum();
        if (totalWeight <= 0) return Map.of("education", totalTarget);

        Map<String, Long> demand = new LinkedHashMap<>();
        long assigned = 0;
        int index = 0;
        for (var entry : weights.entrySet()) {
            index++;
            long sectorTarget = index == weights.size()
                    ? totalTarget - assigned
                    : (long) Math.floor(totalTarget * entry.getValue() / totalWeight);
            demand.put(entry.getKey(), sectorTarget);
            assigned += sectorTarget;
        }
        return Collections.unmodifiableMap(demand);
    }

    public static double efficiencyMultiplier(long availableWorkers, long targetWorkers) {
        if (availableWorkers < 0) return 1.0;
        double coverage = targetWorkers <= 0 ? 0.0
                : Math.clamp((double) availableWorkers / targetWorkers, 0.0, 1.0);
        return efficiencyMultiplierForCoverage(coverage);
    }

    public static double efficiencyMultiplierForCoverage(double coverage) {
        double floor = STAFFING.administrativeEfficiencyFloor();
        return floor + (1.0 - floor) * Math.clamp(coverage, 0.0, 1.0);
    }

    private static Map<String, Double> staffingWeights() {
        Map<String, Double> weights = new LinkedHashMap<>();
        weights.put("education", WorkforceSkillPolicy.teacherTargetPerResident()
                + WorkforceSkillPolicy.scientistTargetPerResident());
        weights.put("law_and_order", STAFFING.policePerResident());
        weights.put("health_and_welfare", HEALTH.requiredWorkersPerResident());
        weights.put("infrastructure", STAFFING.engineersPerResident() + STAFFING.techniciansPerResident());
        weights.put("military", STAFFING.soldiersPerResident());
        return weights;
    }
}
