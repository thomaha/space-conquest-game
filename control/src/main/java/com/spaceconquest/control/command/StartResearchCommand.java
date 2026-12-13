package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.technology.ApplicationProduction;
import com.spaceconquest.engine.technology.ApplicationRefinement;
import com.spaceconquest.engine.technology.ResearchProject;
import com.spaceconquest.engine.technology.ResearchWorkforce;
import com.spaceconquest.engine.technology.ResearchPolicy;
import com.spaceconquest.engine.technology.ResearchExchange;
import com.spaceconquest.engine.technology.ResearchInsightBank;

import java.io.IOException;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Command to start or update a scientific research project for an empire.
 */
public record StartResearchCommand(
        String empireId,
        String targetTechOrAppId,
        boolean isApplication,
        int assignedScientists,
        com.spaceconquest.engine.technology.ResearchDecision decision,
        com.spaceconquest.engine.technology.ResearchGeneration generation
) implements GameCommand {
    public StartResearchCommand(String empireId, String targetTechOrAppId, boolean isApplication, int assignedScientists,
            com.spaceconquest.engine.technology.ResearchDecision decision) {
        this(empireId, targetTechOrAppId, isApplication, assignedScientists, decision, null);
    }
    public StartResearchCommand(String empireId, String targetTechOrAppId, boolean isApplication, int assignedScientists) {
        this(empireId, targetTechOrAppId, isApplication, assignedScientists, null);
    }

    @Override
    public boolean validate(GameState state) {
        if (state == null || empireId == null || targetTechOrAppId == null) {
            return false;
        }
        if (assignedScientists < 0) {
            return false;
        }
        var empire = state.empires().stream().filter(value -> empireId.equals(value.id())).findFirst().orElse(null);
        if (empire == null) return false;
        var existing = state.researchProjects().stream().filter(project -> project.ownerType() == com.spaceconquest.engine.technology.ResearchOwnerType.EMPIRE
                && empireId.equals(project.empireId())
                && targetTechOrAppId.equals(project.targetTechOrAppId()) && project.isApplication() == isApplication).findFirst().orElse(null);
        if (assignedScientists == 0) return existing != null;
        try {
            if (!ApplicationProduction.canResearch(empire, targetTechOrAppId, isApplication,
                    DataModelLoader.loadTechnologies())) return false;
            var target = effectiveGeneration(state);
            if (!com.spaceconquest.engine.technology.DevelopmentResearch.eligible(state, empire,
                    new ResearchProject("quote", empireId, targetTechOrAppId, isApplication, 0, 1, assignedScientists, 1, null, target),
                    DataModelLoader.loadTechnologies())) return false;
            if (existing != null && !java.util.Objects.equals(existing.generation(), target)) return false;
        } catch (IOException e) {
            return false;
        }
        if (empire.unlockedTechIds().contains(targetTechOrAppId)) {
            if (!isApplication && effectiveGeneration(state) == null) return false;
            var target = effectiveGeneration(state);
            var development = ApplicationRefinement.find(state.applicationOptimizations(), empireId, targetTechOrAppId,
                    target == null ? 1 : target.level());
            if (development != null && development.pendingOutcome() != null) return false;
            if (state.applicationOptimizations().stream().anyMatch(o -> o.empireId().equals(empireId)
                    && o.applicationId().equals(targetTechOrAppId) && o.pendingOutcome() != null)) return false;
        }

        // A funding shortage must not prevent reducing an existing requested assignment.
        if (existing != null && assignedScientists <= existing.assignedScientists()) return true;

        // Validate that total assigned scientists does not exceed available headcount
        long availableScientists = ResearchWorkforce.capacity(state, empire);

        long currentlyAssigned = state.researchProjects().stream()
                .filter(p -> p.ownerType() == com.spaceconquest.engine.technology.ResearchOwnerType.EMPIRE
                        && p.empireId().equals(empireId) && !p.targetTechOrAppId().equals(targetTechOrAppId))
                .mapToLong(p -> Math.max(0, p.assignedScientists()))
                .sum();

        if (currentlyAssigned + assignedScientists > availableScientists) {
            return false;
        }

        return state.empires().stream().anyMatch(e -> e.id().equals(empireId));
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) {
            return state;
        }

        List<ResearchProject> updatedProjects = new ArrayList<>();
        boolean replaced = false;
        var receipt = decision == null ? new com.spaceconquest.engine.technology.ResearchDecision(
                com.spaceconquest.engine.technology.ResearchDecision.Actor.PLAYER, "Requested " + assignedScientists + " scientists."
                + (effectiveGeneration(state) == null ? "" : " Generation " + effectiveGeneration(state).level()
                + (effectiveGeneration(state).refinement() ? " refinement." : " development.")), isApplication ? targetTechOrAppId : null) : decision;

        for (ResearchProject project : state.researchProjects()) {
            if (project.ownerType() == com.spaceconquest.engine.technology.ResearchOwnerType.EMPIRE
                    && project.empireId().equals(empireId) && project.targetTechOrAppId().equals(targetTechOrAppId)) {
                updatedProjects.add(new ResearchProject(
                        project.id(),
                        empireId,
                        targetTechOrAppId,
                        isApplication,
                        project.accumulatedPoints(),
                        project.requiredPoints(),
                        assignedScientists,
                        project.speedModifier(), project.decision() == null ? receipt : project.decision(), project.generation()
                ));
                replaced = true;
            } else {
                updatedProjects.add(project);
            }
        }

        if (!replaced) {
            var empire = state.empires().stream().filter(value -> empireId.equals(value.id())).findFirst().orElseThrow();
            double requiredPoints;
            double initialPoints;
            try {
                var catalog = DataModelLoader.loadTechnologies();
                requiredPoints = ResearchPolicy.current().cost(empire, targetTechOrAppId, isApplication, catalog);
                var target = effectiveGeneration(state);
                if (target != null && !target.refinement()) requiredPoints = com.spaceconquest.engine.technology.DevelopmentKnowledge
                        .definition(targetTechOrAppId).generation(target.level()).researchPoints();
                initialPoints = target == null ? ResearchExchange.openingPoints(state, empire, targetTechOrAppId, requiredPoints, catalog) : 0;
            } catch (IOException failure) { return state; }
            updatedProjects.add(new ResearchProject(
                    "res_" + UUID.randomUUID().toString().substring(0, 8),
                    empireId,
                    targetTechOrAppId,
                    isApplication,
                    initialPoints,
                    requiredPoints,
                    assignedScientists,
                    1.0, receipt, effectiveGeneration(state)
            ));
        }

        var previous = state.researchProjects().stream().filter(project -> project.ownerType() == com.spaceconquest.engine.technology.ResearchOwnerType.EMPIRE
                && empireId.equals(project.empireId()) && targetTechOrAppId.equals(project.targetTechOrAppId())).findFirst().orElse(null);
        if (previous != null && previous.assignedScientists() == assignedScientists) return state;
        var kind = previous == null ? com.spaceconquest.engine.technology.ResearchEvent.Kind.STARTED
                : assignedScientists == 0 ? com.spaceconquest.engine.technology.ResearchEvent.Kind.PAUSED
                : previous.assignedScientists() == 0 ? com.spaceconquest.engine.technology.ResearchEvent.Kind.RESUMED
                : com.spaceconquest.engine.technology.ResearchEvent.Kind.REASSIGNED;
        GameState updated = state.withResearchProjects(updatedProjects);
        if (previous == null && isApplication) {
            updated = ResearchInsightBank.applyToProject(updated, empireId, targetTechOrAppId);
        }
        var project = updated.researchProjects().stream().filter(value -> value.ownerType() == com.spaceconquest.engine.technology.ResearchOwnerType.EMPIRE
                && empireId.equals(value.empireId()) && targetTechOrAppId.equals(value.targetTechOrAppId())).findFirst().orElseThrow();
        return com.spaceconquest.engine.technology.ResearchHistory.record(updated,
                new com.spaceconquest.engine.technology.ResearchEvent(state.turn(), empireId, project.id(), targetTechOrAppId, kind, receipt, null));
    }

    private com.spaceconquest.engine.technology.ResearchGeneration effectiveGeneration(GameState state) {
        if (generation != null) return generation;
        var existing = state.researchProjects().stream().filter(p -> p.ownerType() == com.spaceconquest.engine.technology.ResearchOwnerType.EMPIRE
                && p.empireId().equals(empireId)
                && p.targetTechOrAppId().equals(targetTechOrAppId)).findFirst().orElse(null);
        if (existing != null) return existing.generation();
        if (com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(targetTechOrAppId) == null) return null;
        int known = state.developmentKnowledge().level(state, empireId, targetTechOrAppId);
        return new com.spaceconquest.engine.technology.ResearchGeneration(Math.max(1, known), known > 0);
    }
}
