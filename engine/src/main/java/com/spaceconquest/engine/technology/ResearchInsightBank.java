package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.GameState;

import java.util.ArrayList;
import java.util.List;

/** Stores recovered research insight until an application project can use it. */
public final class ResearchInsightBank {
    private static final double COMPLETION_EPSILON = 1e-6;

    private ResearchInsightBank() {}

    public static GameState deposit(GameState state, String empireId, String applicationId, double points) {
        if (state == null || empireId == null || applicationId == null
                || !Double.isFinite(points) || points <= 0) return state;
        var insights = new ArrayList<>(state.researchInsights());
        for (int index = 0; index < insights.size(); index++) {
            ResearchInsight existing = insights.get(index);
            if (!existing.empireId().equals(empireId) || !existing.applicationId().equals(applicationId)) continue;
            insights.set(index, new ResearchInsight(empireId, applicationId, existing.progressPoints() + points));
            return state.withResearchInsights(insights);
        }
        insights.add(new ResearchInsight(empireId, applicationId, points));
        return state.withResearchInsights(insights);
    }

    /** Moves a banked insight balance into a matching project without completing or unlocking it. */
    public static GameState applyToProject(GameState state, String empireId, String applicationId) {
        if (state == null || empireId == null || applicationId == null) return state;
        ResearchInsight banked = state.researchInsights().stream()
                .filter(item -> item.empireId().equals(empireId) && item.applicationId().equals(applicationId))
                .findFirst().orElse(null);
        if (banked == null) return state;
        List<ResearchProject> projects = new ArrayList<>(state.researchProjects());
        int index = matchingProjectIndex(projects, empireId, applicationId);
        if (index < 0) return state;
        ResearchProject project = projects.get(index);
        double room = Math.max(0, project.requiredPoints() - project.accumulatedPoints() - COMPLETION_EPSILON);
        double applied = Math.min(room, banked.progressPoints());
        if (applied <= 0) return state;
        projects.set(index, withProgress(project, project.accumulatedPoints() + applied));
        var remaining = new ArrayList<>(state.researchInsights().stream()
                .filter(item -> !item.empireId().equals(empireId) || !item.applicationId().equals(applicationId)).toList());
        double unapplied = banked.progressPoints() - applied;
        if (unapplied > 1e-9) remaining.add(new ResearchInsight(empireId, applicationId, unapplied));
        return state.toBuilder().researchProjects(projects).researchInsights(remaining).build();
    }

    private static int matchingProjectIndex(List<ResearchProject> projects, String empireId, String applicationId) {
        for (int index = 0; index < projects.size(); index++) {
            ResearchProject project = projects.get(index);
            if (project.ownerType() == ResearchOwnerType.EMPIRE && empireId.equals(project.empireId())
                    && applicationId.equals(project.targetTechOrAppId())
                    && project.isApplication()) return index;
        }
        return -1;
    }

    private static ResearchProject withProgress(ResearchProject project, double points) {
        return new ResearchProject(project.id(), project.empireId(), project.targetTechOrAppId(),
                project.isApplication(), points, project.requiredPoints(), project.assignedScientists(),
                project.speedModifier(), project.decision(), project.generation(), project.effortPercent(),
                project.ownerType());
    }
}

