package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.OperatingReservePolicy;
import com.spaceconquest.engine.industry.PowerPlantCatalog;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Per-profession payroll slots captured from each facility's application crew mix. */
final class IndustryJobSlots {
    private IndustryJobSlots() {}

    static void add(Map<String, Integer> jobs, IndustrialFacility facility, int requested) {
        int workers = Math.max(0, requested);
        var equipment = facility.productionEquipment();
        Map<String, Integer> allocation = equipment == null
                ? workers == 0 ? Map.of() : Map.of(facility.workerProfessionId(), workers)
                : equipment.workersByProfession(workers);
        allocation.forEach((profession, count) -> jobs.merge(key(facility.id(), profession), count, Integer::sum));
    }

    /** Gives grid and policy-designated infrastructure first access to scarce operating crews. */
    static List<IndustrialFacility> prioritizeCriticalInfrastructure(List<IndustrialFacility> facilities) {
        var generators = new ArrayList<IndustrialFacility>();
        var infrastructure = new ArrayList<IndustrialFacility>();
        var otherFacilities = new ArrayList<IndustrialFacility>();
        for (IndustrialFacility facility : facilities) {
            if (PowerPlantCatalog.forFacility(facility) != null) generators.add(facility);
            else if (OperatingReservePolicy.forFacilityApplication(facility.applicationId())
                    .infrastructureFundingShare() > 0) infrastructure.add(facility);
            else otherFacilities.add(facility);
        }
        generators.addAll(infrastructure);
        generators.addAll(otherFacilities);
        return List.copyOf(generators);
    }

    static Map<String, Integer> allocation(IndustrialFacility facility, int workers) {
        var equipment = facility.productionEquipment();
        if (equipment != null) return equipment.workersByProfession(workers);
        return workers <= 0 ? Map.of() : Map.of(facility.workerProfessionId(), workers);
    }

    static Map<String, Integer> activeAllocation(IndustrialFacility facility, Map<String, Integer> jobs) {
        boolean professionKeyed = professions(facility).stream()
                .anyMatch(profession -> jobs.containsKey(key(facility.id(), profession)));
        if (!professionKeyed) return allocation(facility, jobs.getOrDefault(facility.id(), 0));
        var allocation = new java.util.HashMap<String, Integer>();
        for (String profession : professions(facility)) {
            int positions = jobs.getOrDefault(key(facility.id(), profession), 0);
            if (positions > 0) allocation.put(profession, positions);
        }
        return Map.copyOf(allocation);
    }

    static boolean supports(IndustrialFacility facility, String professionId) {
        var equipment = facility.productionEquipment();
        return equipment == null ? professionId.equals(facility.workerProfessionId())
                : equipment.supportsProfession(professionId);
    }

    static Set<String> professions(IndustrialFacility facility) {
        var equipment = facility.productionEquipment();
        return equipment == null ? Set.of(facility.workerProfessionId())
                : equipment.referenceWorkersByProfession().keySet();
    }

    static String key(String facilityId, String professionId) {
        return facilityId + "/" + professionId;
    }
}
