package com.spaceconquest.engine.industry;

/** Paid cultivation accumulated until harvest; saved independently of daily transaction receipts. */
public record FarmingState(String applicationId, long startedTurn, long lastWorkedTurn, double cultivatedBatches,
                            long establishmentStartTurn) {
    public FarmingState(String applicationId, long startedTurn, long lastWorkedTurn, double cultivatedBatches) {
        this(applicationId, startedTurn, lastWorkedTurn, cultivatedBatches, -1);
    }
    public FarmingState {
        if (applicationId == null || !Double.isFinite(cultivatedBatches) || cultivatedBatches < 0 || lastWorkedTurn < -1
                || cultivatedBatches > 0 && (applicationId.isBlank() || startedTurn < 0 || lastWorkedTurn < startedTurn)
                || cultivatedBatches == 0 && startedTurn != -1 || establishmentStartTurn < -1
                || establishmentStartTurn >= 0 && applicationId.isBlank())
            throw new IllegalArgumentException("Invalid cultivation state");
    }
    public static FarmingState empty() { return new FarmingState("", -1, -1, 0, -1); }

    public FarmingState beginEstablishment(String application, long turn) {
        if (application == null || application.isBlank() || turn < 0)
            throw new IllegalArgumentException("Invalid perennial establishment");
        if (establishmentStartTurn >= 0 && applicationId.equals(application)) return this;
        if (cultivatedBatches > 0) throw new IllegalStateException("Cannot replace an active crop");
        return new FarmingState(application, -1, lastWorkedTurn, 0, turn);
    }

    public boolean established(long turn, FarmingDefinition definition) {
        return definition.establishmentDays() == 0 || establishmentStartTurn >= 0
                && turn - establishmentStartTurn + 1 >= definition.establishmentDays();
    }

    public FarmingState cultivate(String application, long turn, double batches) {
        if (turn <= lastWorkedTurn || batches <= 0 || !Double.isFinite(batches)
                || cultivatedBatches > 0 && !applicationId.equals(application))
            throw new IllegalArgumentException("Invalid cultivation installment");
        long planting = establishmentStartTurn >= 0 && applicationId.equals(application) ? establishmentStartTurn : -1;
        return new FarmingState(application, cultivatedBatches == 0 ? turn : startedTurn, turn,
                cultivatedBatches + batches, planting);
    }
    public boolean mature(long turn, FarmingDefinition definition) {
        return cultivatedBatches > 0 && turn - startedTurn + 1 >= definition.growingDays();
    }
    public FarmingState harvested() {
        return new FarmingState(applicationId, -1, lastWorkedTurn, 0, establishmentStartTurn);
    }
}
