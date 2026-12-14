package com.spaceconquest.engine.industry;

import java.util.HashMap;
import java.util.Map;

/** Saved crop installments and their individual harvest turns and yield conditions. */
public record FarmingState(String applicationId, long startedTurn, long lastWorkedTurn, double cultivatedBatches,
                           long establishmentStartTurn, Map<Long, Double> scheduledHarvestBatches,
                           Map<Long, Double> scheduledYieldMultipliers) {
    public FarmingState(String applicationId, long startedTurn, long lastWorkedTurn, double cultivatedBatches) {
        this(applicationId, startedTurn, lastWorkedTurn, cultivatedBatches, -1, Map.of(), Map.of());
    }
    public FarmingState(String applicationId, long startedTurn, long lastWorkedTurn, double cultivatedBatches,
                        long establishmentStartTurn) {
        this(applicationId, startedTurn, lastWorkedTurn, cultivatedBatches, establishmentStartTurn, Map.of(), Map.of());
    }
    public FarmingState(String applicationId, long startedTurn, long lastWorkedTurn, double cultivatedBatches,
                        long establishmentStartTurn, Map<Long, Double> scheduledHarvestBatches) {
        this(applicationId, startedTurn, lastWorkedTurn, cultivatedBatches, establishmentStartTurn,
                scheduledHarvestBatches, Map.of());
    }
    public FarmingState {
        scheduledHarvestBatches = scheduledHarvestBatches == null ? Map.of() : Map.copyOf(scheduledHarvestBatches);
        scheduledYieldMultipliers = scheduledYieldMultipliers == null ? Map.of() : Map.copyOf(scheduledYieldMultipliers);
        if (applicationId == null || !Double.isFinite(cultivatedBatches) || cultivatedBatches < 0 || lastWorkedTurn < -1
                || cultivatedBatches > 0 && (applicationId.isBlank() || startedTurn < 0 || lastWorkedTurn < startedTurn)
                || cultivatedBatches == 0 && startedTurn != -1 || establishmentStartTurn < -1
                || establishmentStartTurn >= 0 && applicationId.isBlank()
                || scheduledHarvestBatches.entrySet().stream().anyMatch(entry -> entry.getKey() < 0
                || entry.getValue() == null || !Double.isFinite(entry.getValue()) || entry.getValue() <= 0)
                || scheduledYieldMultipliers.entrySet().stream().anyMatch(entry -> entry.getKey() < 0
                || entry.getValue() == null || !Double.isFinite(entry.getValue()) || entry.getValue() < 0 || entry.getValue() > 1)
                || !scheduledYieldMultipliers.isEmpty() && !scheduledYieldMultipliers.keySet().equals(scheduledHarvestBatches.keySet())
                || !scheduledHarvestBatches.isEmpty() && Math.abs(cultivatedBatches
                - scheduledHarvestBatches.values().stream().mapToDouble(Double::doubleValue).sum())
                > Math.max(1e-6, cultivatedBatches * 1e-9))
            throw new IllegalArgumentException("Invalid cultivation state: application=" + applicationId
                    + ", started=" + startedTurn + ", lastWorked=" + lastWorkedTurn + ", batches=" + cultivatedBatches);
    }
    public static FarmingState empty() { return new FarmingState("", -1, -1, 0, -1); }

    public static FarmingState openingStandingCrop(String application, int growingDays, double batchesPerDay) {
        if (application == null || application.isBlank() || growingDays < 1
                || !Double.isFinite(batchesPerDay) || batchesPerDay <= 0)
            throw new IllegalArgumentException("Invalid opening crop cohort");
        var schedule = new HashMap<Long, Double>();
        var yields = new HashMap<Long, Double>();
        for (int day = 1; day <= growingDays; day++) { schedule.put((long) day, batchesPerDay); yields.put((long) day, 1.0); }
        return new FarmingState(application, 0, 0, batchesPerDay * growingDays, -1, schedule, yields);
    }

    public FarmingState beginEstablishment(String application, long turn) {
        if (application == null || application.isBlank() || turn < 0) throw new IllegalArgumentException("Invalid perennial establishment");
        if (establishmentStartTurn >= 0 && applicationId.equals(application)) return this;
        if (cultivatedBatches > 0) throw new IllegalStateException("Cannot replace an active crop");
        return new FarmingState(application, -1, lastWorkedTurn, 0, turn);
    }

    public boolean established(long turn, FarmingDefinition definition) {
        return definition.establishmentDays() == 0 || establishmentStartTurn >= 0
                && turn - establishmentStartTurn + 1 >= definition.establishmentDays();
    }

    public FarmingState cultivate(String application, long turn, double batches) {
        validateInstallment(application, turn, batches);
        long planting = establishmentStartTurn >= 0 && applicationId.equals(application) ? establishmentStartTurn : -1;
        return new FarmingState(application, cultivatedBatches == 0 ? turn : startedTurn, turn,
                cultivatedBatches + batches, planting, scheduledHarvestBatches, scheduledYieldMultipliers);
    }

    public FarmingState cultivate(String application, long turn, double batches, int growingDays) {
        return cultivate(application, turn, batches, growingDays, 1.0);
    }

    public FarmingState cultivate(String application, long turn, double batches, int growingDays, double yieldMultiplier) {
        validateInstallment(application, turn, batches);
        if (growingDays < 1 || !Double.isFinite(yieldMultiplier) || yieldMultiplier < 0 || yieldMultiplier > 1)
            throw new IllegalArgumentException("Invalid crop growing period or yield multiplier");
        long planting = establishmentStartTurn >= 0 && applicationId.equals(application) ? establishmentStartTurn : -1;
        long harvestTurn = turn + growingDays - 1L;
        var schedule = new HashMap<>(scheduledHarvestBatches);
        double previousBatches = schedule.getOrDefault(harvestTurn, 0.0);
        schedule.merge(harvestTurn, batches, Double::sum);
        var yields = new HashMap<>(scheduledYieldMultipliers);
        yields.put(harvestTurn, (previousBatches * yields.getOrDefault(harvestTurn, 1.0) + batches * yieldMultiplier)
                / (previousBatches + batches));
        return new FarmingState(application, cultivatedBatches == 0 ? turn : startedTurn, turn,
                cultivatedBatches + batches, planting, schedule, yields);
    }

    private void validateInstallment(String application, long turn, double batches) {
        if (application == null || application.isBlank() || turn <= lastWorkedTurn || batches <= 0
                || !Double.isFinite(batches) || cultivatedBatches > 0 && !applicationId.equals(application))
            throw new IllegalArgumentException("Invalid cultivation installment");
    }

    public boolean mature(long turn, FarmingDefinition definition) {
        if (!scheduledHarvestBatches.isEmpty()) return scheduledHarvestBatches.keySet().stream().anyMatch(date -> date <= turn);
        return cultivatedBatches > 0 && turn - startedTurn + 1 >= definition.growingDays();
    }

    public double harvestableBatches(long turn, FarmingDefinition definition) {
        if (scheduledHarvestBatches.isEmpty()) return mature(turn, definition) ? cultivatedBatches : 0;
        return scheduledHarvestBatches.entrySet().stream().filter(entry -> entry.getKey() <= turn)
                .mapToDouble(Map.Entry::getValue).sum();
    }

    public double harvestableOutputBatches(long turn) {
        if (scheduledHarvestBatches.isEmpty()) return cultivatedBatches;
        return scheduledHarvestBatches.entrySet().stream().filter(entry -> entry.getKey() <= turn)
                .mapToDouble(entry -> entry.getValue() * scheduledYieldMultipliers.getOrDefault(entry.getKey(), 1.0)).sum();
    }

    public double expectedOutputBatches() {
        if (scheduledHarvestBatches.isEmpty()) return cultivatedBatches;
        return scheduledHarvestBatches.entrySet().stream().mapToDouble(entry ->
                entry.getValue() * scheduledYieldMultipliers.getOrDefault(entry.getKey(), 1.0)).sum();
    }

    /** Estimates time to the next harvest, respecting staggered crop installments. */
    public double nextHarvestLeadDays(long turn, int growingDays) {
        if (turn < 0 || growingDays < 1) throw new IllegalArgumentException("Invalid harvest forecast date");
        if (!scheduledHarvestBatches.isEmpty()) {
            long nextHarvest = scheduledHarvestBatches.keySet().stream().mapToLong(Long::longValue).min().orElseThrow();
            return Math.max(1, nextHarvest - turn);
        }
        if (cultivatedBatches > 0) return Math.max(1, startedTurn + growingDays - 1L - turn);
        return growingDays;
    }

    public FarmingState harvested(long turn, FarmingDefinition definition) {
        if (scheduledHarvestBatches.isEmpty()) return harvested();
        var remaining = new HashMap<>(scheduledHarvestBatches);
        remaining.keySet().removeIf(date -> date <= turn);
        var remainingYields = new HashMap<>(scheduledYieldMultipliers);
        remainingYields.keySet().removeIf(date -> date <= turn);
        double batches = remaining.values().stream().mapToDouble(Double::doubleValue).sum();
        long start = remaining.isEmpty() ? -1 : remaining.keySet().stream()
                .mapToLong(date -> Math.max(0, Math.min(lastWorkedTurn, date - definition.growingDays() + 1L))).min().orElse(-1);
        return new FarmingState(applicationId, start, lastWorkedTurn, batches, establishmentStartTurn, remaining, remainingYields);
    }

    public FarmingState harvested() { return new FarmingState(applicationId, -1, lastWorkedTurn, 0, establishmentStartTurn); }
}
