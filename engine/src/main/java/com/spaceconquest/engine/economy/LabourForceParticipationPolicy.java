package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;

/** Scenario-tunable labor-force, unpaid-care and part-time artisan participation estimates. */
public record LabourForceParticipationPolicy(double workingAgeParticipationRate,
                                             double unpaidDomesticWorkShare,
                                             double targetUnemploymentRate,
                                             double outsideLaborForceArtisanShare,
                                             double artisanHelperWorkdayFraction) {
    public LabourForceParticipationPolicy {
        if (!fraction(workingAgeParticipationRate) || !fraction(unpaidDomesticWorkShare)
                || !fraction(targetUnemploymentRate) || !fraction(outsideLaborForceArtisanShare)
                || !fraction(artisanHelperWorkdayFraction)
                || targetUnemploymentRate >= 1.0
                || unpaidDomesticWorkShare > 1 - workingAgeParticipationRate)
            throw new IllegalArgumentException("Invalid labor-force participation policy");
    }

    public LabourForceParticipationPolicy(double workingAgeParticipationRate,
            double unpaidDomesticWorkShare, double targetUnemploymentRate,
            double outsideLaborForceArtisanShare) {
        this(workingAgeParticipationRate, unpaidDomesticWorkShare, targetUnemploymentRate,
                outsideLaborForceArtisanShare, 0.10);
    }

    public static LabourForceParticipationPolicy load() {
        try (var input = LabourForceParticipationPolicy.class
                .getResourceAsStream("/labour_force_participation_policy.json")) {
            if (input == null) throw new IOException("Missing labor-force participation policy");
            return new ObjectMapper().readValue(input, LabourForceParticipationPolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    public long activeLaborForce(long workingAge, long employed) {
        long population = Math.max(0, workingAge);
        long working = Math.max(0, employed);
        long participationFloor = Math.round(population * workingAgeParticipationRate);
        long laborForceForReferenceUnemployment = Math.round(working / (1.0 - targetUnemploymentRate));
        return Math.min(population, Math.max(participationFloor, laborForceForReferenceUnemployment));
    }

    public long availableArtisanWorkers(long workingAge, long alreadyEmployed) {
        long employed = Math.max(0, alreadyEmployed);
        long active = activeLaborForce(workingAge, employed);
        long targetEmployed = Math.max(employed,
                active - Math.round(active * targetUnemploymentRate));
        return Math.max(0, targetEmployed - employed);
    }

    /** Adds household help as marginal artisan workdays without classifying helpers as employed. */
    public long artisanHelperWorkerDays(long workingAge, long retired, long alreadyEmployed) {
        long active = activeLaborForce(workingAge, alreadyEmployed);
        long outsideLaborForce = Math.max(0, Math.max(0, workingAge) - active);
        long helperPopulation = outsideLaborForce + Math.max(0, retired);
        return Math.round(helperPopulation * outsideLaborForceArtisanShare * artisanHelperWorkdayFraction);
    }

    public long unpaidDomesticWorkers(long workingAge, long outsideLaborForce) {
        return Math.min(Math.max(0, outsideLaborForce),
                Math.round(Math.max(0, workingAge) * unpaidDomesticWorkShare));
    }

    private static boolean fraction(double value) {
        return Double.isFinite(value) && value >= 0 && value <= 1;
    }
}
