package com.spaceconquest.engine;

import com.spaceconquest.engine.demographics.CohortFragmentationProcessor;
import com.spaceconquest.engine.demographics.ColonyDemographics;
import com.spaceconquest.engine.demographics.ColonyFocus;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record Population(
    String raceId,
    Map<Integer, Long> ageGroups,
    Map<Integer, Long> disabledAgeGroups
) {
    public Population(String raceId, Map<Integer, Long> ageGroups) {
        this(raceId, ageGroups, Map.of());
    }

    public Population {
        ageGroups = ageGroups == null ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(ageGroups));
        disabledAgeGroups = disabledAgeGroups == null ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(disabledAgeGroups));
        for (var entry : ageGroups.entrySet())
            if (entry.getKey() < 0 || entry.getValue() < 0)
                throw new IllegalArgumentException("Invalid population by age");
        for (var entry : disabledAgeGroups.entrySet())
            if (entry.getKey() < 0 || entry.getValue() < 0
                    || entry.getValue() > ageGroups.getOrDefault(entry.getKey(), 0L))
                throw new IllegalArgumentException("Invalid disabled population by age");
    }

    public long totalCount() {
        if (ageGroups == null) return 0L;
        return ageGroups.values().stream().mapToLong(Long::longValue).sum();
    }

    public long disabledCount() {
        return disabledAgeGroups.values().stream().mapToLong(Long::longValue).sum();
    }

    /** Applies a proportional cohort change while carrying existing disability counts forward. */
    public Population withAgeGroups(Map<Integer, Long> updatedAgeGroups) {
        var updatedDisability = new LinkedHashMap<Integer, Long>();
        disabledAgeGroups.forEach((age, disabled) -> {
            long before = ageGroups.getOrDefault(age, 0L);
            long after = updatedAgeGroups.getOrDefault(age, 0L);
            if (before > 0 && after > 0) {
                long survivors = Math.min(disabled, (long) Math.floor(disabled * Math.min(1.0, (double) after / before)));
                if (survivors > 0) updatedDisability.put(age, survivors);
            }
        });
        return new Population(raceId, updatedAgeGroups, updatedDisability);
    }

    /**
     * Converts this population to single-education citizen cohort fragments according to colony focus.
     */
    public ColonyDemographics toDemographics(String colonyId, String systemId, ColonyFocus focus) {
        return new CohortFragmentationProcessor().convertPopulationToCohorts(this, colonyId, systemId, focus);
    }
}
