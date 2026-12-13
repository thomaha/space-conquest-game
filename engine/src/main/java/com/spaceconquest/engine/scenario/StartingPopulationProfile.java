package com.spaceconquest.engine.scenario;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.Population;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Data-defined annual age distribution and age-banded disability prevalence for an opening population. */
public record StartingPopulationProfile(
        List<Double> populationByAgeMillions,
        List<DisabilityAgeBand> disabilityAgeBands,
        double reportedGlobalPopulationMillions,
        String source
) {
    public StartingPopulationProfile {
        populationByAgeMillions = populationByAgeMillions == null ? List.of() : List.copyOf(populationByAgeMillions);
        disabilityAgeBands = disabilityAgeBands == null ? List.of() : List.copyOf(disabilityAgeBands);
        source = source == null ? "" : source;
        double total = populationByAgeMillions.stream().mapToDouble(Double::doubleValue).sum();
        if (populationByAgeMillions.size() != 101 || total <= 0 || !Double.isFinite(total)
                || populationByAgeMillions.stream().anyMatch(value -> !Double.isFinite(value) || value <= 0)
                || !Double.isFinite(reportedGlobalPopulationMillions) || reportedGlobalPopulationMillions <= 0
                || disabilityAgeBands.isEmpty() || source.isBlank())
            throw new IllegalArgumentException("Invalid starting population profile");
        if (disabilityAgeBands.getFirst().minimumAge() != 0
                || disabilityAgeBands.getLast().maximumAge() != 100)
            throw new IllegalArgumentException("Disability bands must cover ages 0 through 100+");
        for (int i = 1; i < disabilityAgeBands.size(); i++) {
            if (disabilityAgeBands.get(i).minimumAge() != disabilityAgeBands.get(i - 1).maximumAge() + 1)
                throw new IllegalArgumentException("Disability age bands must be contiguous and non-overlapping");
        }
        double groupShares = disabilityAgeBands.stream().mapToDouble(DisabilityAgeBand::populationShare).sum();
        if (Math.abs(groupShares - 1.0) > 0.001)
            throw new IllegalArgumentException("Starting population age-band shares must sum to 100 percent");
    }

    public static StartingPopulationProfile load() {
        try (var input = StartingPopulationProfile.class.getResourceAsStream("/starting_population_profile.json")) {
            if (input == null) throw new IOException("Missing starting population profile");
            return new ObjectMapper().readValue(input, StartingPopulationProfile.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    public Population createPopulation(String raceId, long totalPopulation) {
        if (totalPopulation < 0) throw new IllegalArgumentException("Population cannot be negative");
        var ages = new LinkedHashMap<Integer, Long>();
        var disabled = new LinkedHashMap<Integer, Long>();
        List<Double> ageShares = normalizedAgeShares();
        double cumulativeWeight = 0;
        long assigned = 0;
        for (int age = 0; age < populationByAgeMillions.size(); age++) {
            cumulativeWeight += ageShares.get(age);
            long boundary = age == 100 ? totalPopulation
                    : Math.round(totalPopulation * cumulativeWeight);
            long count = boundary - assigned;
            assigned = boundary;
            if (count == 0) continue;
            ages.put(age, count);
            long disabledCount = Math.round(count * disabilityPrevalence(age));
            if (disabledCount > 0) disabled.put(age, disabledCount);
        }
        return new Population(raceId, ages, disabled);
    }

    public double disabilityIncidenceWeight(int age) {
        return disabilityIncidenceWeights().getOrDefault(Math.clamp(age, 0, 100), 1.0);
    }

    public Map<Integer, Double> disabilityIncidenceWeights() {
        List<Double> ageShares = normalizedAgeShares();
        double weightedPrevalence = 0;
        for (int currentAge = 0; currentAge < populationByAgeMillions.size(); currentAge++) {
            weightedPrevalence += ageShares.get(currentAge) * disabilityPrevalence(currentAge);
        }
        double averagePrevalence = weightedPrevalence;
        if (averagePrevalence == 0) return Map.of();
        var result = new LinkedHashMap<Integer, Double>();
        for (int age = 0; age < populationByAgeMillions.size(); age++)
            result.put(age, disabilityPrevalence(age) / averagePrevalence);
        return Map.copyOf(result);
    }

    private List<Double> normalizedAgeShares() {
        double[] shares = new double[populationByAgeMillions.size()];
        for (DisabilityAgeBand band : disabilityAgeBands) {
            double bandWeight = 0;
            for (int age = band.minimumAge(); age <= band.maximumAge(); age++)
                bandWeight += populationByAgeMillions.get(age);
            if (bandWeight <= 0) throw new IllegalArgumentException("Age band has no population weight");
            for (int age = band.minimumAge(); age <= band.maximumAge(); age++)
                shares[age] = band.populationShare() * populationByAgeMillions.get(age) / bandWeight;
        }
        return java.util.Arrays.stream(shares).boxed().toList();
    }

    private double disabilityPrevalence(int age) {
        int boundedAge = Math.clamp(age, 0, 100);
        return disabilityAgeBands.stream().filter(band -> boundedAge >= band.minimumAge()
                        && boundedAge <= band.maximumAge())
                .mapToDouble(DisabilityAgeBand::prevalence).findFirst()
                .orElse(disabilityAgeBands.getLast().prevalence());
    }

    public record DisabilityAgeBand(int minimumAge, int maximumAge, double populationShare, double prevalence) {
        public DisabilityAgeBand {
            if (minimumAge < 0 || maximumAge < minimumAge || maximumAge > 100
                    || !fraction(populationShare) || !fraction(prevalence))
                throw new IllegalArgumentException("Invalid disability age band");
        }

        private static boolean fraction(double value) {
            return Double.isFinite(value) && value >= 0 && value <= 1;
        }
    }
}
