package com.spaceconquest.engine.technology;

/** A selected optimization path and its modifiers for one sovereign owner's application. */
public record ApplicationOptimization(
        String empireId,
        String applicationId,
        String pathChoice,
        ResearchVarianceResult result,
        ResearchVarianceResult pendingOutcome,
        int completedRefinements,
        int generationLevel,
        ResearchOwnerType ownerType
) {
    public ApplicationOptimization(String empireId, String applicationId, String pathChoice, ResearchVarianceResult result,
                                   ResearchVarianceResult pendingOutcome, int completedRefinements) {
        this(empireId, applicationId, pathChoice, result, pendingOutcome, completedRefinements, 1, ResearchOwnerType.EMPIRE);
    }
    public ApplicationOptimization(String ownerId, String applicationId, String pathChoice, ResearchVarianceResult result,
                                   ResearchVarianceResult pendingOutcome, int completedRefinements, int generationLevel) {
        this(ownerId, applicationId, pathChoice, result, pendingOutcome, completedRefinements, generationLevel,
                ResearchOwnerType.EMPIRE);
    }
    public ApplicationOptimization {
        ownerType = ownerType == null ? ResearchOwnerType.EMPIRE : ownerType;
        if (result == null) result = new ResearchVarianceResult("BASELINE", 1.0, 1.0, 0);
        if (pathChoice == null) pathChoice = "NONE";
        if (completedRefinements < 0) throw new IllegalArgumentException("Negative refinement count");
        if (generationLevel < 1) generationLevel = 1;
    }

    public ApplicationOptimization(String empireId, String applicationId, String pathChoice,
                                   ResearchVarianceResult result) {
        this(empireId, applicationId, pathChoice, result, null, 0);
    }

    public boolean canChoosePath() {
        return pendingOutcome != null
                ? ResearchVarianceResult.OPTIMIZED_SUCCESS.equals(pendingOutcome.outcomeType())
                : completedRefinements == 0;
    }

    public ApplicationOptimization resolve(ResearchVarianceResult improvement, String path) {
        if (pendingOutcome == null) return new ApplicationOptimization(empireId, applicationId, path, improvement, null, 0, generationLevel, ownerType);
        ResearchVarianceResult combined = new ResearchVarianceResult(improvement.outcomeType(),
                result.effectMultiplier() * improvement.effectMultiplier(),
                result.costMultiplier() * improvement.costMultiplier(),
                result.complexityShift() + improvement.complexityShift());
        return new ApplicationOptimization(empireId, applicationId, path, combined, null, completedRefinements + 1, generationLevel, ownerType);
    }
}
