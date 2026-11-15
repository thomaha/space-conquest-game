package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.Race;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Allocates completed housing capacity by environmental compatibility for each resident species. */
public final class ResidentialHousingCoverage {
    public record Coverage(double basicGood, double requiredGood, boolean artificialAtmosphereRequired) {
        public Coverage {
            if (!fraction(basicGood) || !fraction(requiredGood))
                throw new IllegalArgumentException("Housing coverage must be between zero and one");
        }
        public static Coverage untracked() { return new Coverage(1, 1, false); }
    }

    private ResidentialHousingCoverage() {}

    public static Map<String, Coverage> evaluate(ResidentialHousing housing, String atmosphere,
                                                  List<Population> populations, Map<String, Race> races) {
        Map<String, Long> residentsByProfile = aggregateProfiles(populations, races);
        Map<String, Long> matchingResidents = new HashMap<>();
        Map<String, Long> mismatchedResidents = new HashMap<>();
        residentsByProfile.forEach((profile, people) -> {
            (matchesEnvironment(profile, atmosphere) ? matchingResidents : mismatchedResidents).put(profile, people);
        });
        Map<String, Long> artificialCapacity = artificialCapacityByProfile(housing);
        long ordinaryCapacity = capacity(housing);
        Map<String, Long> matchedArtificialUse = allocate(matchingResidents, artificialCapacity);
        Map<String, Long> requiredArtificialUse = allocate(mismatchedResidents, artificialCapacity);
        long matchedPeople = matchingResidents.values().stream().mapToLong(Long::longValue).sum();
        long unmetMatchingBeforeOrdinary = Math.max(0, matchedPeople
                - matchedArtificialUse.values().stream().mapToLong(Long::longValue).sum());
        long ordinaryUsed = Math.min(ordinaryCapacity, unmetMatchingBeforeOrdinary);
        double ordinaryCoverage = unmetMatchingBeforeOrdinary == 0 ? 1
                : (double) ordinaryUsed / unmetMatchingBeforeOrdinary;
        var result = new HashMap<String, Coverage>();
        residentsByProfile.forEach((profile, people) -> {
            if (matchingResidents.containsKey(profile)) {
                long art = matchedArtificialUse.getOrDefault(profile, 0L);
                long ordinaryShare = Math.round((people - art) * ordinaryCoverage);
                result.putAll(raceCoverage(profile, populations, races,
                        new Coverage(ratio(art + ordinaryShare, people), 1, false)));
            } else {
                long art = requiredArtificialUse.getOrDefault(profile, 0L);
                result.putAll(raceCoverage(profile, populations, races,
                        new Coverage(1, ratio(art, people), true)));
            }
        });
        return Map.copyOf(result);
    }

    /** Every orbital resident needs a sealed profile-matched habitat, including vacuum-compatible species. */
    public static Map<String, Coverage> evaluateEnclosed(Map<String, Long> capacityByProfile,
            List<Population> populations, Map<String, Race> races) {
        Map<String, Long> residentsByProfile = aggregateProfiles(populations, races);
        var result = new HashMap<String, Coverage>();
        residentsByProfile.forEach((profile, residents) -> {
            double coverage = ratio(Math.min(residents, capacityByProfile == null ? 0
                    : capacityByProfile.getOrDefault(profile, 0L)), residents);
            result.putAll(raceCoverage(profile, populations, races, new Coverage(1, coverage, true)));
        });
        return Map.copyOf(result);
    }

    private static Map<String, Long> aggregateProfiles(List<Population> populations, Map<String, Race> races) {
        var counts = new HashMap<String, Long>();
        if (populations == null) return counts;
        var policy = com.spaceconquest.engine.RespirationPolicy.load();
        populations.forEach(population -> {
            var race = races == null ? null : races.get(population.raceId());
            if (race == null) return;
            String profile = policy.profileIdForRace(race);
            counts.merge(profile, population.totalCount(), Long::sum);
        });
        return counts;
    }

    private static boolean matchesEnvironment(String profileId, String atmosphere) {
        var policy = com.spaceconquest.engine.RespirationPolicy.load();
        var profile = policy.profiles().get(profileId);
        return profile != null && profile.matchesAtmosphere(atmosphere);
    }

    private static Map<String, Coverage> raceCoverage(String profileId, List<Population> populations,
                                                       Map<String, Race> races, Coverage coverage) {
        var result = new HashMap<String, Coverage>();
        if (populations != null && races != null) populations.stream().map(Population::raceId).distinct()
                .map(races::get).filter(java.util.Objects::nonNull)
                .filter(race -> com.spaceconquest.engine.RespirationPolicy.load().profileIdForRace(race).equals(profileId))
                .forEach(race -> result.put(race.id(), coverage));
        return result;
    }

    private static Map<String, Long> artificialCapacityByProfile(ResidentialHousing housing) {
        var capacity = new HashMap<String, Long>();
        if (housing == null) return capacity;
        housing.capacityByApplicationId().forEach((application, residents) -> {
            var capability = ResidentialBuildingCatalog.find(application);
            if (capability != null && capability.providesArtificialAtmosphere())
                capacity.merge(capability.artificialAtmosphereProfileId(), residents, Long::sum);
        });
        return capacity;
    }

    private static long capacity(ResidentialHousing housing) {
        if (housing == null) return 0;
        return housing.capacityByApplicationId().entrySet().stream().filter(entry -> {
            var capability = ResidentialBuildingCatalog.find(entry.getKey());
            return capability != null && !capability.providesArtificialAtmosphere();
        }).mapToLong(Map.Entry::getValue).sum();
    }

    private static Map<String, Long> allocate(Map<String, Long> residents, Map<String, Long> capacity) {
        var used = new HashMap<String, Long>();
        residents.forEach((profile, people) -> used.put(profile, Math.min(people, capacity.getOrDefault(profile, 0L))));
        return used;
    }

    private static double ratio(long capacity, long residents) {
        return residents <= 0 ? 1 : Math.clamp((double) capacity / residents, 0, 1);
    }

    private static boolean fraction(double value) { return Double.isFinite(value) && value >= 0 && value <= 1; }
}
