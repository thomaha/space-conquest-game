package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;
import java.util.SplittableRandom;

/** Data-defined speed and welfare response for movement into or out of artisan livelihoods. */
public record ArtisanLabourPolicy(double dailyDeindustrializationFraction,
                                  double dailyIndustrializationFraction,
                                  double dailyActivityEntryFraction,
                                  double dailyActivityExitFraction,
                                  double fullWelfareSupportParticipationReduction) {
    public ArtisanLabourPolicy {
        if (!fraction(dailyDeindustrializationFraction) || !fraction(dailyIndustrializationFraction)
                || !fraction(dailyActivityEntryFraction) || !fraction(dailyActivityExitFraction)
                || !fraction(fullWelfareSupportParticipationReduction))
            throw new IllegalArgumentException("Invalid artisan labour policy");
    }

    public static ArtisanLabourPolicy load() {
        try (var input = ArtisanLabourPolicy.class.getResourceAsStream("/artisan_labour_policy.json")) {
            if (input == null) throw new IOException("Missing artisan labour policy");
            return new ObjectMapper().readValue(input, ArtisanLabourPolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    /** Moves last period's participants toward viable opportunities without an instant labor swing. */
    public long workersForNextDay(long priorArtisanWorkers, long viableCapacity,
                                  long availableWorkers, double welfareSupportFraction) {
        return workersForNextDay(priorArtisanWorkers, viableCapacity, availableWorkers,
                welfareSupportFraction, "default", 0);
    }

    public long workersForNextDay(long priorArtisanWorkers, long viableCapacity,
                                  long availableWorkers, double welfareSupportFraction,
                                  String scopeId, long turn) {
        if (priorArtisanWorkers < 0 || viableCapacity < 0 || availableWorkers < 0
                || !fraction(welfareSupportFraction) || scopeId == null || scopeId.isBlank())
            throw new IllegalArgumentException("Invalid artisan labor-flow inputs");
        long capacity = Math.min(viableCapacity, availableWorkers);
        double willingness = 1.0 - welfareSupportFraction * fullWelfareSupportParticipationReduction;
        long target = Math.min(capacity, (long) Math.floor(capacity * willingness));
        long current = Math.min(priorArtisanWorkers, capacity);
        if (target == current) return current;
        if (turn == 1 && priorArtisanWorkers == 0) return target;
        double rate = target > current ? dailyActivityEntryFraction : dailyActivityExitFraction;
        if (rate <= 0.0) return current;
        double expectedChange = Math.abs(target - current) * rate;
        long change = (long) Math.floor(expectedChange);
        double fractional = expectedChange - change;
        if (fractional > 0 && new SplittableRandom(Objects.hash(scopeId, turn,
                priorArtisanWorkers, target, rate)).nextDouble() < fractional) change++;
        return target > current ? Math.min(target, current + change) : Math.max(target, current - change);
    }

    private static boolean fraction(double value) {
        return Double.isFinite(value) && value >= 0.0 && value <= 1.0;
    }
}
