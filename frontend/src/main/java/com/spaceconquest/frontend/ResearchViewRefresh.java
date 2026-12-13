package com.spaceconquest.frontend;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.technology.ResearchFunding;
import com.spaceconquest.engine.technology.ResearchProject;
import com.spaceconquest.engine.technology.TechnologyExchangeRoute;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;

import java.util.List;
import java.util.function.Function;

/** Updates progress-only research UI values without rebuilding the research choice tree. */
final class ResearchViewRefresh {
    private ResearchViewRefresh() {}

    static String structure(Empire empire, String empireId, long capacity, List<ResearchProject> projects,
                            GameState state, List<TechnologyExchangeRoute> routes) {
        if (empire == null) return "no-empire";
        String projectState = projects.stream().filter(project -> project.ownerType()
                        == com.spaceconquest.engine.technology.ResearchOwnerType.EMPIRE
                        && empireId.equals(project.empireId()))
                .map(project -> project.id() + ":" + project.targetTechOrAppId() + ":"
                        + project.requestedScientistEffort(capacity) + ":" + project.effortPercent()
                        + ":" + project.decision() + ":" + project.generation())
                .sorted().collect(java.util.stream.Collectors.joining("|"));
        String pendingOutcomes = state.applicationOptimizations().stream()
                .filter(value -> empireId.equals(value.empireId()) && value.pendingOutcome() != null)
                .map(value -> value.applicationId() + ":" + value.pendingOutcome()).sorted()
                .collect(java.util.stream.Collectors.joining("|"));
        return empireId + ";" + empire.unlockedTechIds() + ";" + capacity + ";" + projectState + ";"
                + state.researchInsights().stream().filter(value -> empireId.equals(value.empireId())).toList()
                + ";" + routes + ";" + pendingOutcomes;
    }

    static void update(VBox content, String empireId, long capacity, double committed,
                       ResearchFunding funding, List<ResearchProject> projects,
                       Function<ResearchProject, String> estimate) {
        if (content.lookup("#research-scientists") instanceof Text headcount) {
            double assigned = funding == null ? 0 : Math.min(funding.capacity(), funding.requested());
            headcount.setText(LocalizationCatalog.format("ui.technology.scientist_counts",
                    capacity, assigned, Math.max(0, capacity - assigned)));
        }
        if (content.lookup("#research-effort-summary") instanceof Label effort)
            effort.setText(LocalizationCatalog.format("ui.technology.effort_summary", committed, Math.max(0, 100 - committed)));
        if (content.lookup("#research-workforce-productivity") instanceof Label productivity && funding != null)
            productivity.setText(LocalizationCatalog.format("ui.technology.workforce_productivity", funding.pointsPerScientist()));
        for (ResearchProject project : projects) {
            if (project.ownerType() != com.spaceconquest.engine.technology.ResearchOwnerType.EMPIRE
                    || !empireId.equals(project.empireId())) continue;
            if (content.lookup("#research-progress-" + project.id()) instanceof ProgressBar bar)
                bar.setProgress(Math.clamp(project.accumulatedPoints() / Math.max(1.0, project.requiredPoints()), 0, 1));
            if (content.lookup("#research-progress-text-" + project.id()) instanceof Text progress)
                progress.setText(LocalizationCatalog.format("ui.technology.project_progress", project.accumulatedPoints(),
                        project.requiredPoints(), project.getProgressPercentage()));
            if (content.lookup("#research-estimate-" + project.id()) instanceof Text text)
                text.setText(estimate.apply(project));
        }
    }
}
