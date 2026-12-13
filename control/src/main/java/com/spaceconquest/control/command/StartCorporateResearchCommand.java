package com.spaceconquest.control.command;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Profession;
import com.spaceconquest.engine.technology.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Starts, pauses or changes a research project funded by an independent corporation. */
public record StartCorporateResearchCommand(String corporationId, String targetId, boolean application,
                                            int assignedScientists, ResearchDecision decision,
                                            ResearchGeneration generation) implements GameCommand {
    public StartCorporateResearchCommand(String corporationId, String targetId, boolean application, int scientists) {
        this(corporationId, targetId, application, scientists, null, null);
    }

    @Override
    public boolean validate(GameState state) {
        if (state == null || corporationId == null || targetId == null || assignedScientists < 0) return false;
        var corporation = independent(state);
        if (corporation == null) return false;
        var existing = project(state);
        if (assignedScientists == 0) return existing != null;
        try {
            var catalog = DataModelLoader.loadTechnologies();
            var targetGeneration = effectiveGeneration(state);
            var candidate = new ResearchProject("quote", corporationId, targetId, application, 0, 1,
                    assignedScientists, 1, null, targetGeneration, null, ResearchOwnerType.CORPORATION);
            if (!ApplicationProduction.canResearch(state, corporationId, ResearchOwnerType.CORPORATION,
                    targetId, application, catalog)
                    || !DevelopmentResearch.eligible(state, corporationId, ResearchOwnerType.CORPORATION, candidate, catalog)) return false;
            if (existing != null && !java.util.Objects.equals(existing.generation(), targetGeneration)) return false;
        } catch (IOException failure) { return false; }
        long capacity = ResearchWorkforce.capacity(state, corporation);
        double assigned = state.researchProjects().stream()
                .filter(project -> project.ownerType() == ResearchOwnerType.CORPORATION
                        && corporationId.equals(project.empireId()) && project != existing)
                .mapToDouble(project -> project.requestedScientistEffort(capacity)).sum();
        double reserved = assignedScientists * Profession.getBaseWageForProfession("scientist");
        return assigned + assignedScientists <= capacity && reserved <= corporation.liquidCapitalReserves();
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var previous = project(state);
        var effectiveGeneration = effectiveGeneration(state);
        var receipt = decision == null ? new ResearchDecision(ResearchDecision.Actor.PLAYER,
                assignedScientists == 0 ? "Paused corporate research." : "Assigned resident scientists to research.",
                application ? targetId : null) : decision;
        var updated = new ArrayList<ResearchProject>();
        for (var project : state.researchProjects()) {
            if (project == previous) updated.add(new ResearchProject(project.id(), corporationId, targetId,
                    application, project.accumulatedPoints(), project.requiredPoints(), assignedScientists,
                    project.speedModifier(), project.decision() == null ? receipt : project.decision(),
                    project.generation(), project.effortPercent(), ResearchOwnerType.CORPORATION));
            else updated.add(project);
        }
        if (previous == null) updated.add(new ResearchProject("corp_res_" + UUID.randomUUID().toString().substring(0, 8),
                corporationId, targetId, application, 0, quotedCost(state, effectiveGeneration), assignedScientists,
                1, receipt, effectiveGeneration, null, ResearchOwnerType.CORPORATION));
        if (previous != null && previous.assignedScientists() == assignedScientists) return state;
        var kind = previous == null ? ResearchEvent.Kind.STARTED : assignedScientists == 0
                ? ResearchEvent.Kind.PAUSED : previous.assignedScientists() == 0
                ? ResearchEvent.Kind.RESUMED : ResearchEvent.Kind.REASSIGNED;
        var project = updated.stream().filter(value -> value.ownerType() == ResearchOwnerType.CORPORATION
                && corporationId.equals(value.empireId()) && targetId.equals(value.targetTechOrAppId())
                && value.isApplication() == application).findFirst().orElseThrow();
        var next = state.withResearchProjects(updated);
        return ResearchHistory.record(next, new ResearchEvent(state.turn(), corporationId, project.id(), targetId,
                kind, receipt, null, ResearchOwnerType.CORPORATION));
    }

    private Corporation independent(GameState state) {
        return state.corporations().stream().filter(value -> corporationId.equals(value.id())
                && value.isIndependentNation()).findFirst().orElse(null);
    }

    private ResearchProject project(GameState state) {
        return state.researchProjects().stream().filter(value -> value.ownerType() == ResearchOwnerType.CORPORATION
                && corporationId.equals(value.empireId()) && targetId.equals(value.targetTechOrAppId())
                && value.isApplication() == application).findFirst().orElse(null);
    }

    private ResearchGeneration effectiveGeneration(GameState state) {
        if (generation != null) return generation;
        var existing = project(state);
        if (existing != null) return existing.generation();
        var definition = DevelopmentKnowledge.definition(targetId);
        if (definition == null) return null;
        int known = state.developmentKnowledge().level(state, corporationId, targetId);
        return new ResearchGeneration(Math.max(1, known), known > 0);
    }

    private double quotedCost(GameState state, ResearchGeneration targetGeneration) {
        if (targetGeneration != null) {
            var definition = DevelopmentKnowledge.definition(targetId);
            var level = definition == null ? null : definition.generation(targetGeneration.level());
            if (level != null) return level.researchPoints();
        }
        try {
            var catalog = DataModelLoader.loadTechnologies();
            if (!application) return ResearchPolicy.current().cost(null, targetId, false, catalog);
            var definition = catalog.stream().flatMap(technology -> technology.applications().stream())
                    .filter(value -> targetId.equals(value.id())).findFirst().orElseThrow();
            boolean known = state.developmentKnowledge().level(state, corporationId, targetId) > 0;
            Double cost = known ? definition.refinementResearchPoints() : definition.researchPoints();
            return cost == null ? ResearchPolicy.current().cost(null, targetId, true, catalog) : cost;
        } catch (IOException failure) { throw new java.io.UncheckedIOException(failure); }
    }
}
