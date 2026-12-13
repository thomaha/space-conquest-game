package com.spaceconquest.engine.industry;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.spaceconquest.engine.DataModelLoader;

/** Application-defined operating reserve targets and public maintenance. */
public record OperatingReservePolicy(double targetDays, double refillBelowDays, double maximumCashCredits,
                                     double treasuryReserveCredits, double maintenanceCreditsPerTier,
                                     @JsonProperty("infrastructureFundingShare") double infrastructureFundingShare,
                                     boolean automaticFunding) {
    private static final OperatingReservePolicy STANDARD_PLANT_RESERVE =
            new OperatingReservePolicy(10, 10, 1_000_000_000_000_000.0, 0, 0, 0, true);
    private static final class PolicyCatalog {
        private static final java.util.Map<String, OperatingReservePolicy> BY_APPLICATION = loadPolicies();
    }
    public OperatingReservePolicy(double targetDays, double refillBelowDays, double maximumCashCredits,
                                  double treasuryReserveCredits, double maintenanceCreditsPerTier) {
        this(targetDays, refillBelowDays, maximumCashCredits, treasuryReserveCredits, maintenanceCreditsPerTier, 0, false);
    }
    public OperatingReservePolicy(double targetDays, double refillBelowDays, double maximumCashCredits,
                                  double treasuryReserveCredits, double maintenanceCreditsPerTier, double infrastructureFundingShare) {
        this(targetDays, refillBelowDays, maximumCashCredits, treasuryReserveCredits, maintenanceCreditsPerTier, infrastructureFundingShare, false);
    }
    public OperatingReservePolicy {
        for (double value : new double[]{targetDays, refillBelowDays, maximumCashCredits, treasuryReserveCredits, maintenanceCreditsPerTier})
            if (!Double.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid operating reserve policy");
        if (targetDays < 1 || refillBelowDays <= 0 || refillBelowDays > targetDays || maximumCashCredits <= 0)
            throw new IllegalArgumentException("Invalid operating reserve target");
        if (!Double.isFinite(infrastructureFundingShare) || infrastructureFundingShare < 0 || infrastructureFundingShare > 1)
            throw new IllegalArgumentException("Invalid public infrastructure funding share");
    }
    public static OperatingReservePolicy forApplication(String id) {
        String applicationId = com.spaceconquest.engine.technology.ApplicationProduction.capabilityApplication(id);
        return PolicyCatalog.BY_APPLICATION.get(applicationId);
    }
    public static OperatingReservePolicy forFacilityApplication(String id) {
        OperatingReservePolicy policy = forApplication(id);
        return policy == null ? STANDARD_PLANT_RESERVE : policy;
    }
    private static java.util.Map<String, OperatingReservePolicy> loadPolicies() {
        try {
            var policies = new java.util.HashMap<String, OperatingReservePolicy>();
            DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                    .filter(app -> app.operatingReserve() != null)
                    .forEach(app -> policies.put(app.id(), app.operatingReserve()));
            return java.util.Map.copyOf(policies);
        } catch (java.io.IOException exception) { throw new java.io.UncheckedIOException(exception); }
    }
    public static double capacityUnits(IndustrialFacility facility) {
        if (PowerPlantCatalog.forFacility(facility) != null) return GenerationCapacity.capacityUnits(facility);
        var work = ProductionWork.definition(facility.applicationId());
        return work == null || facility.productionEquipment() == null ? 1
                : facility.productionEquipment().effectiveLines() / work.equipment().parallelLines();
    }
    public static double maintenance(IndustrialFacility facility) {
        if (!IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) return 0;
        var policy = forApplication(facility.applicationId());
        return (policy == null ? 80 : policy.maintenanceCreditsPerTier()) * Math.max(0, facility.tier())
                * (PowerPlantCatalog.find(facility.applicationId()) == null ? 1 : GenerationCapacity.capacityUnits(facility));
    }
}
