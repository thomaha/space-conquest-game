package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.technology.*;

/** Resolves an independent corporation's completed application prototype. */
public record ResolveCorporateApplicationResearchCommand(String corporationId, String applicationId,
                                                         boolean accept, String pathChoice,
                                                         ResearchDecision decision) implements GameCommand {
    public static final String PATH_A = "PATH_A";
    public static final String PATH_B = "PATH_B";

    @Override
    public boolean validate(GameState state) {
        if (state == null || corporationId == null || applicationId == null
                || state.corporations().stream().noneMatch(corporation -> corporationId.equals(corporation.id())
                && corporation.isIndependentNation())
                || state.developmentKnowledge().level(state, corporationId, applicationId) <= 0) return false;
        var development = ApplicationRefinement.find(state.applicationOptimizations(), corporationId,
                applicationId, ResearchOwnerType.CORPORATION);
        if (development == null || development.pendingOutcome() == null) return false;
        if (!ResearchVarianceResult.OPTIMIZED_SUCCESS.equals(development.pendingOutcome().outcomeType())) return true;
        return !accept || PATH_A.equalsIgnoreCase(pathChoice) || PATH_B.equalsIgnoreCase(pathChoice);
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var development = ApplicationRefinement.find(state.applicationOptimizations(), corporationId,
                applicationId, ResearchOwnerType.CORPORATION);
        var outcome = development.pendingOutcome();
        ApplicationOptimization resolved;
        ResearchEvent.Kind kind;
        if (!accept) {
            resolved = new ApplicationOptimization(development.empireId(), development.applicationId(),
                    development.pathChoice(), development.result(), null, development.completedRefinements() + 1,
                    development.generationLevel(), ResearchOwnerType.CORPORATION);
            kind = ResearchEvent.Kind.DISCARDED;
        } else if (ResearchVarianceResult.OPTIMIZED_SUCCESS.equals(outcome.outcomeType())) {
            String canonical = PATH_A.equalsIgnoreCase(pathChoice) ? PATH_A : PATH_B;
            var improvement = new ResearchProcessor().evaluateOptimizationPath(canonical, 1.0);
            resolved = ApplicationRefinement.resolve(development, improvement, canonical);
            kind = ResearchEvent.Kind.OPTIMIZED;
        } else {
            resolved = ApplicationRefinement.resolve(development, outcome, "RESEARCH");
            kind = ResearchEvent.Kind.ACCEPTED;
        }
        var updated = state.withApplicationOptimizations(ApplicationRefinement.replace(state.applicationOptimizations(), resolved));
        var receipt = decision == null ? new ResearchDecision(ResearchDecision.Actor.PLAYER,
                accept ? "Accepted corporate application research." : "Discarded the corporate prototype.", applicationId) : decision;
        return ResearchHistory.record(updated, new ResearchEvent(state.turn(), corporationId, null, applicationId,
                kind, receipt, outcome, ResearchOwnerType.CORPORATION));
    }
}
