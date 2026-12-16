package com.spaceconquest.engine.economy;

import java.util.ArrayList;
import java.util.List;

/** Persisted 30-day income sample and the stratum selected at monthly boundaries. */
public record HouseholdIncomeStatus(String stratumId, List<Double> recentDailyIncomePerResidentCredits,
                                    List<Double> recentDailyTaxableArtisanIncomePerResidentCredits,
                                    long lastRecordedTurn, double dividendIncomeCredits) {
    public HouseholdIncomeStatus(String stratumId, List<Double> recentDailyIncomePerResidentCredits,
                                 List<Double> recentDailyTaxableArtisanIncomePerResidentCredits,
                                 long lastRecordedTurn) {
        this(stratumId, recentDailyIncomePerResidentCredits,
                recentDailyTaxableArtisanIncomePerResidentCredits, lastRecordedTurn, 0.0);
    }

    public HouseholdIncomeStatus {
        stratumId = stratumId == null || stratumId.isBlank() ? "basic" : stratumId;
        recentDailyIncomePerResidentCredits = recentDailyIncomePerResidentCredits == null
                ? List.of() : List.copyOf(recentDailyIncomePerResidentCredits);
        recentDailyTaxableArtisanIncomePerResidentCredits = recentDailyTaxableArtisanIncomePerResidentCredits == null
                ? List.of() : List.copyOf(recentDailyTaxableArtisanIncomePerResidentCredits);
        if (lastRecordedTurn < -1 || !Double.isFinite(dividendIncomeCredits) || dividendIncomeCredits < 0
                || recentDailyIncomePerResidentCredits.stream()
                .anyMatch(value -> value == null || !Double.isFinite(value) || value < 0)
                || recentDailyTaxableArtisanIncomePerResidentCredits.stream()
                .anyMatch(value -> value == null || !Double.isFinite(value) || value < 0))
            throw new IllegalArgumentException("Invalid household income history");
        int window = HouseholdIncomeStratumPolicy.load().incomeWindowDays();
        if (recentDailyIncomePerResidentCredits.size() > window
                || recentDailyTaxableArtisanIncomePerResidentCredits.size() > window)
            throw new IllegalArgumentException("Household income history exceeds its configured window");
    }

    public HouseholdIncomeStatus(String stratumId, List<Double> recentDailyIncomePerResidentCredits,
                                 long lastRecordedTurn) {
        this(stratumId, recentDailyIncomePerResidentCredits, List.of(), lastRecordedTurn, 0.0);
    }

    public static HouseholdIncomeStatus starting(String professionId) {
        return new HouseholdIncomeStatus(HouseholdDemandPolicy.load().stratum(professionId), List.of(), List.of(), -1, 0);
    }

    public int observedDays() { return recentDailyIncomePerResidentCredits.size(); }

    public double observedThirtyDayIncomeRunRateCredits() {
        return recentDailyIncomePerResidentCredits.stream().mapToDouble(Double::doubleValue)
                .average().orElse(0) * 30.0;
    }

    public double estimatedDailyTaxableArtisanIncomePerResidentCredits() {
        return recentDailyTaxableArtisanIncomePerResidentCredits.stream().mapToDouble(Double::doubleValue).sum()
                / HouseholdIncomeStratumPolicy.load().incomeWindowDays();
    }

    public double projectedMonthlyTaxableIncomeCredits(long turn, double currentDailyWagePerResidentCredits,
                                                        double currentDailyArtisanTaxablePerResidentCredits) {
        if (!Double.isFinite(currentDailyWagePerResidentCredits) || currentDailyWagePerResidentCredits < 0
                || !Double.isFinite(currentDailyArtisanTaxablePerResidentCredits)
                || currentDailyArtisanTaxablePerResidentCredits < 0)
            throw new IllegalArgumentException("Invalid household taxable income");
        var policy = HouseholdIncomeStratumPolicy.load();
        var observations = new ArrayList<>(recentDailyTaxableArtisanIncomePerResidentCredits);
        if (turn > lastRecordedTurn) {
            long missingTurns = lastRecordedTurn < 0 ? 0
                    : Math.min(policy.incomeWindowDays(), Math.max(0, turn - lastRecordedTurn - 1));
            for (long index = 0; index < missingTurns; index++) append(observations, 0, policy.incomeWindowDays());
            append(observations, currentDailyArtisanTaxablePerResidentCredits, policy.incomeWindowDays());
        }
        double monthlyArtisanIncome = observations.stream().mapToDouble(Double::doubleValue).sum()
                * 30.0 / policy.incomeWindowDays();
        return currentDailyWagePerResidentCredits * 30.0 + monthlyArtisanIncome;
    }

    public HouseholdIncomeStatus record(long turn, double disposableIncomePerResidentCredits) {
        return record(turn, disposableIncomePerResidentCredits, 0);
    }

    public HouseholdIncomeStatus record(long turn, double disposableIncomePerResidentCredits,
                                        double taxableArtisanIncomePerResidentCredits) {
        return record(turn, disposableIncomePerResidentCredits, taxableArtisanIncomePerResidentCredits, 0.0);
    }

    public HouseholdIncomeStatus record(long turn, double disposableIncomePerResidentCredits,
            double taxableArtisanIncomePerResidentCredits, double dailyDividendIncomeCredits) {
        if (turn <= lastRecordedTurn) return this;
        if (!Double.isFinite(disposableIncomePerResidentCredits) || disposableIncomePerResidentCredits < 0
                || !Double.isFinite(taxableArtisanIncomePerResidentCredits)
                || taxableArtisanIncomePerResidentCredits < 0
                || !Double.isFinite(dailyDividendIncomeCredits) || dailyDividendIncomeCredits < 0)
            throw new IllegalArgumentException("Invalid household disposable income");
        var policy = HouseholdIncomeStratumPolicy.load();
        var observations = new ArrayList<>(recentDailyIncomePerResidentCredits);
        var taxableObservations = new ArrayList<>(recentDailyTaxableArtisanIncomePerResidentCredits);
        long missingTurns = lastRecordedTurn < 0 ? 0
                : Math.min(policy.incomeWindowDays(), Math.max(0, turn - lastRecordedTurn - 1));
        for (long index = 0; index < missingTurns; index++) {
            append(observations, 0, policy.incomeWindowDays());
            append(taxableObservations, 0, policy.incomeWindowDays());
        }
        append(observations, disposableIncomePerResidentCredits, policy.incomeWindowDays());
        append(taxableObservations, taxableArtisanIncomePerResidentCredits, policy.incomeWindowDays());
        String updatedStratum = stratumId;
        if (turn % policy.incomeWindowDays() == 0 && observations.size() >= policy.incomeWindowDays()) {
            double observedIncome = observations.stream().mapToDouble(Double::doubleValue).sum();
            double thirtyDayEquivalent = observedIncome * 30.0 / policy.incomeWindowDays();
            updatedStratum = classify(thirtyDayEquivalent, policy);
        }
        return new HouseholdIncomeStatus(updatedStratum, observations, taxableObservations, turn,
                dailyDividendIncomeCredits);
    }

    private static void append(List<Double> observations, double value, int windowDays) {
        observations.add(value);
        if (observations.size() > windowDays) observations.removeFirst();
    }

    private static String classify(double thirtyDayIncomeCredits, HouseholdIncomeStratumPolicy policy) {
        if (thirtyDayIncomeCredits < policy.basicMaximumIncomeCreditsPerResidentMonth()) return "basic";
        if (thirtyDayIncomeCredits < policy.comfortableMaximumIncomeCreditsPerResidentMonth()) return "comfortable";
        return "affluent";
    }
}
