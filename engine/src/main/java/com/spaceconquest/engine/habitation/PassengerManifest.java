package com.spaceconquest.engine.habitation;

import java.util.Map;

/** People explicitly booked for an offworld destination while aboard one ship. */
public record PassengerManifest(String shipId, String sourceBodyId,
                                String destinationBodyId, String raceId,
                                Map<Integer, Long> ageGroups, boolean combatDeployment,
                                boolean permanentCrew, Map<Integer, Long> disabledAgeGroups) {
    public PassengerManifest(String shipId, String sourceBodyId, String destinationBodyId,
                             String raceId, Map<Integer, Long> ageGroups, boolean combatDeployment,
                             boolean permanentCrew) {
        this(shipId, sourceBodyId, destinationBodyId, raceId, ageGroups, combatDeployment,
                permanentCrew, Map.of());
    }
    public PassengerManifest(String shipId, String sourceBodyId, String destinationBodyId,
                             String raceId, Map<Integer, Long> ageGroups, boolean combatDeployment) {
        this(shipId, sourceBodyId, destinationBodyId, raceId, ageGroups, combatDeployment, false);
    }
    public PassengerManifest(String shipId, String sourceBodyId, String destinationBodyId,
                             String raceId, Map<Integer, Long> ageGroups) {
        this(shipId, sourceBodyId, destinationBodyId, raceId, ageGroups, false, false);
    }

    public PassengerManifest {
        ageGroups = ageGroups == null ? Map.of() : Map.copyOf(ageGroups);
        disabledAgeGroups = disabledAgeGroups == null ? Map.of() : Map.copyOf(disabledAgeGroups);
        for (var entry : disabledAgeGroups.entrySet())
            if (entry.getValue() < 0 || entry.getValue() > ageGroups.getOrDefault(entry.getKey(), 0L))
                throw new IllegalArgumentException("Invalid disabled passengers by age");
    }

    public long headcount() {
        return ageGroups.values().stream().mapToLong(Long::longValue).sum();
    }
}
