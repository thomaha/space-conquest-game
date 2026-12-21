package com.spaceconquest.engine.economy;

import java.util.ArrayList;
import java.util.List;

/** Persisted 30-day income sample and the stratum selected at monthly boundaries. */
public record HouseholdIncomeStatus(String stratumId, List<Double> recentDailyIncomePerResidentCredits,
                                    List<Double> recentDailyTaxableArtisanIncomePerResidentCredits,
                                    List<Double> recentDailyPreWelfareIncomePerResidentCredits,
                                    long lastRecordedTurn, double dividendIncomeCredits) {
    public HouseholdIncomeStatus(String stratumId, List<Double> recentDailyIncomePerResidentCredits,
                                 List<Double> recentDailyTaxableArtisanIncomePerResidentCredits,
                                 long lastRecordedTurn) {
        this(stratumId, recentDailyIncomePerResidentCredits,
                recentDailyTaxableArtisanIncomePerResidentCredits, List.of(), lastRecordedTurn, 0.0);
    }

    public HouseholdIncomeStatus(String stratumId, List<Double> recentDailyIncomePerResidentCredits,
                                 List<Double> recentDailyTaxableArtisanIncomePerResidentCredits,
                                 long lastRecordedTurn, double dividendIncomeCredits) {
        this(stratumId, recentDailyIncomePerResidentCredits, recentDailyTaxableArtisanIncomePerResidentCredits,
                List.of(), lastRecordedTurn, dividendIncomeCredits);
    }

    public HouseholdIncomeStatus {
        stratumId = stratumId == null || stratumId.isBlank() ? "basic" : stratumId;
        recentDailyIncomePerResidentCredits = recentDailyIncomePerResidentCredits == null
                ? List.of() : List.copyOf(recentDailyIncomePerResidentCredits);
        recentDailyTaxableArtisanIncomePerResidentCredits = recentDailyTaxableArtisanIncomePerResidentCredits == null
                ? List.of() : List.copyOf(recentDailyTaxableArtisanIncomePerResidentCredits);
        recentDailyPreWelfareIncomePerResidentCredits = recentDailyPreWelfareIncomePerResidentCredits == null
                ? List.of() : List.copyOf(recentDailyPreWelfareIncomePerResidentCredits);
        if (lastRecordedTurn < -1 || !Double.isFinite(dividendIncomeCredits) || dividendIncomeCredits < 0
                || recentDailyIncomePerResidentCredits.stream()
                .anyMatch(value -> value == null || !Double.isFinite(value) || value < 0)
                || recentDailyTaxableArtisanIncomePerResidentCredits.stream()
                .anyMatch(value -> value == null || !Double.isFinite(value) || value < 0))
            throw new IllegalArgumentException("Invalid household income history");
        int window = HouseholdIncomeStratumPolicy.load().incomeWindowDays();
        if (recentDailyIncomePerResidentCredits.size() > window
                || recentDailyTaxableArtisanIncomePerResidentCredits.size() > window
                || recentDailyPreWelfareIncomePerResidentCredits.size() > window
                || recentDailyPreWelfareIncomePerResidentCredits.stream()
                .anyMatch(value -> value == null || !Double.isFinite(value) || value < 0))
            throw new IllegalArgumentException("Household income history exceeds its configured window");
    }

    public HouseholdIncomeStatus(String stratumId, List<Double> recentDailyIncomePerResidentCredits,
                                 long lastRecordedTurn) {
        this(stratumId, recentDailyIncomePerResidentCredits, List.of(), lastRecordedTurn, 0.0);
    }

    public static HouseholdIncomeStatus starting(String professionId) {
        return new HouseholdIncomeStatus(HouseholdDemandPolicy.load().stratum(professionId), List.of(), List.of(), -1, 0);
    }

    public static HouseholdIncomeStatus starting(String professionId, String stratumId) {
        return new HouseholdIncomeStatus("artisan".equals(professionId) ? "artisan" : stratumId,
                List.of(), List.of(), -1, 0);
    }

    public HouseholdIncomeStatus withStratum(String value) {
        return new HouseholdIncomeStatus(value, recentDailyIncomePerResidentCredits,
                recentDailyTaxableArtisanIncomePerResidentCredits, recentDailyPreWelfareIncomePerResidentCredits,
                lastRecordedTurn, dividendIncomeCredits);
    }

    public int observedDays() { return recentDailyIncomePerResidentCredits.size(); }

    public double observedThirtyDayIncomeRunRateCredits() {
        return recentDailyIncomePerResidentCredits.stream().mapToDouble(Double::doubleValue)
                .average().orElse(0) * 30.0;
    }

    public double projectedMonthlyPreWelfareIncomeCredits(long turn, double currentDailyIncomePerResidentCredits) {
        if (!Double.isFinite(currentDailyIncomePerResidentCredits) || currentDailyIncomePerResidentCredits < 0)
            throw new IllegalArgumentException("Invalid pre-welfare household income");
        if (recentDailyPreWelfareIncomePerResidentCredits.isEmpty())
            return currentDailyIncomePerResidentCredits * 30.0;
        var observations = new ArrayList<>(recentDailyPreWelfareIncomePerResidentCredits);
        if (turn > lastRecordedTurn) {
            long missingTurns = Math.min(HouseholdIncomeStratumPolicy.load().incomeWindowDays(),
                    Math.max(0, turn - lastRecordedTurn - 1));
            for (long index = 0; index < missingTurns; index++) append(observations, 0,
                    HouseholdIncomeStratumPolicy.load().incomeWindowDays());
            append(observations, currentDailyIncomePerResidentCredits,
                    HouseholdIncomeStratumPolicy.load().incomeWindowDays());
        }
        return observations.stream().mapToDouble(Double::doubleValue).average().orElse(0) * 30.0;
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
        return record(turn, disposableIncomePerResidentCredits, taxableArtisanIncomePerResidentCredits,
                dailyDividendIncomeCredits, disposableIncomePerResidentCredits);
    }

    public HouseholdIncomeStatus record(long turn, double disposableIncomePerResidentCredits,
            double taxableArtisanIncomePerResidentCredits, double dailyDividendIncomeCredits,
            double dailyPreWelfareIncomePerResidentCredits) {
        return record(turn, disposableIncomePerResidentCredits, taxableArtisanIncomePerResidentCredits,
                dailyDividendIncomeCredits, dailyPreWelfareIncomePerResidentCredits, 0.0);
    }

    public HouseholdIncomeStatus record(long turn, double disposableIncomePerResidentCredits,
            double taxableArtisanIncomePerResidentCredits, double dailyDividendIncomeCredits,
            double dailyPreWelfareIncomePerResidentCredits, double savingsPerResidentCredits) {
        if (turn <= lastRecordedTurn) return this;
        if (!Double.isFinite(disposableIncomePerResidentCredits) || disposableIncomePerResidentCredits < 0
                || !Double.isFinite(taxableArtisanIncomePerResidentCredits)
                || taxableArtisanIncomePerResidentCredits < 0
                || !Double.isFinite(dailyDividendIncomeCredits) || dailyDividendIncomeCredits < 0
                || !Double.isFinite(dailyPreWelfareIncomePerResidentCredits)
                || dailyPreWelfareIncomePerResidentCredits < 0
                || !Double.isFinite(savingsPerResidentCredits) || savingsPerResidentCredits < 0)
            throw new IllegalArgumentException("Invalid household disposable income");
        var policy = HouseholdIncomeStratumPolicy.load();
        var observations = new ArrayList<>(recentDailyIncomePerResidentCredits);
        var taxableObservations = new ArrayList<>(recentDailyTaxableArtisanIncomePerResidentCredits);
        var preWelfareObservations = new ArrayList<>(recentDailyPreWelfareIncomePerResidentCredits);
        long missingTurns = lastRecordedTurn < 0 ? 0
                : Math.min(policy.incomeWindowDays(), Math.max(0, turn - lastRecordedTurn - 1));
        for (long index = 0; index < missingTurns; index++) {
            append(observations, 0, policy.incomeWindowDays());
            append(taxableObservations, 0, policy.incomeWindowDays());
            append(preWelfareObservations, 0, policy.incomeWindowDays());
        }
        append(observations, disposableIncomePerResidentCredits, policy.incomeWindowDays());
        append(taxableObservations, taxableArtisanIncomePerResidentCredits, policy.incomeWindowDays());
        append(preWelfareObservations, dailyPreWelfareIncomePerResidentCredits, policy.incomeWindowDays());
        String updatedStratum = stratumId;
        if (!"artisan".equals(stratumId) && turn % policy.incomeWindowDays() == 0
                && observations.size() >= policy.incomeWindowDays()) {
            double observedIncome = observations.stream().mapToDouble(Double::doubleValue).sum();
            double thirtyDayEquivalent = observedIncome * 30.0 / policy.incomeWindowDays();
            updatedStratum = classify(thirtyDayEquivalent, savingsPerResidentCredits, stratumId, policy);
        }
        return new HouseholdIncomeStatus(updatedStratum, observations, taxableObservations,
                preWelfareObservations, turn, dailyDividendIncomeCredits);
    }

    private static void append(List<Double> observations, double value, int windowDays) {
        observations.add(value);
        if (observations.size() > windowDays) observations.removeFirst();
    }

    private static String classify(double monthlyIncomeCredits, double savingsPerResidentCredits,
                                   String priorStratum, HouseholdIncomeStratumPolicy policy) {
        int incomeRank = incomeRank(monthlyIncomeCredits, policy);
        int wealthRank = incomeRank(savingsPerResidentCredits / policy.wealthQualificationMonths(), policy);
        int retainedRank = switch (priorStratum) {
            case "affluent" -> savingsPerResidentCredits
                    >= policy.comfortableMaximumIncomeCreditsPerResidentMonth() * policy.wealthRetentionMonths()
                    ? 2 : 0;
            case "comfortable" -> savingsPerResidentCredits
                    >= policy.basicMaximumIncomeCreditsPerResidentMonth() * policy.wealthRetentionMonths()
                    ? 1 : 0;
            default -> 0;
        };
        return stratum(Math.max(Math.max(incomeRank, wealthRank), retainedRank));
    }

    private static String stratum(int rank) {
        return switch (rank) {
            case 2 -> "affluent";
            case 1 -> "comfortable";
            default -> "basic";
        };
    }

    private static int incomeRank(double monthlyIncomeCredits, HouseholdIncomeStratumPolicy policy) {
        if (monthlyIncomeCredits < policy.basicMaximumIncomeCreditsPerResidentMonth()) return 0;
        if (monthlyIncomeCredits < policy.comfortableMaximumIncomeCreditsPerResidentMonth()) return 1;
        return 2;
    }
}
