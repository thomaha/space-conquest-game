package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.DataModelLoader;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.LogManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Advances research and retains outcomes during the coordinated simulation tick. */
public final class ResearchTickProcessor {
    private static final Logger logger = LogManager.getLogger(ResearchTickProcessor.class);

    public record Result(List<Empire> empires, List<Corporation> corporations, List<ResearchProject> projects,
                         List<ApplicationOptimization> optimizations, List<ResearchEvent> history,
                         DevelopmentKnowledge knowledge,
                         com.spaceconquest.engine.economy.FinancialDebtLedger financialDebtLedger) {
        public Result {
            empires = List.copyOf(empires);
            corporations = List.copyOf(corporations);
            projects = List.copyOf(projects);
            optimizations = List.copyOf(optimizations);
            history = List.copyOf(history);
        }
    }

    public Result process(GameState state, List<Race> races, ResearchProcessor processor) {
        List<ResearchProject> projects = new ArrayList<>();
        List<ApplicationOptimization> optimizations = state.applicationOptimizations();
        List<ResearchEvent> history = state.researchHistory();
        var knowledge = state.developmentKnowledge();
        Map<String, List<String>> unlocks = new HashMap<>();
        List<com.spaceconquest.engine.Technology> catalog;
        try { catalog = DataModelLoader.loadTechnologies(); } catch (IOException failure) { throw new UncheckedIOException(failure); }
        var funding = new HashMap<String, ResearchFunding>();
        for (var empire : state.empires()) funding.put(empire.id(), ResearchFunding.quote(state, empire, races, catalog, processor));
        var corporateFunding = new HashMap<String, CorporateResearchFunding>();
        var corporations = new ArrayList<>(state.corporations());
        for (var corporation : state.corporations()) if (corporation.isIndependentNation())
            corporateFunding.put(corporation.id(), CorporateResearchFunding.quote(state, corporation, races, catalog, processor));
        for (ResearchProject project : state.researchProjects()) {
            if (project.ownerType() == ResearchOwnerType.CORPORATION) {
                var corporation = corporations.stream().filter(value -> value.id().equals(project.empireId())
                        && value.isIndependentNation()).findFirst().orElse(null);
                if (corporation == null) { projects.add(project); continue; }
                var quote = corporateFunding.get(corporation.id());
                if (!DevelopmentResearch.eligible(state, corporation.id(), ResearchOwnerType.CORPORATION, project, catalog)) {
                    projects.add(project);
                    continue;
                }
                ResearchProject advanced = processor.advanceFundedProject(project, quote.points(project), List.of());
                if (!advanced.isComplete()) { projects.add(advanced); continue; }
                var outcome = processor.rollBreakthrough();
                history = ResearchHistory.append(history, new ResearchEvent(state.turn(), corporation.id(), project.id(),
                        project.targetTechOrAppId(), ResearchEvent.Kind.COMPLETED,
                        new ResearchDecision(ResearchDecision.Actor.SIMULATION, "Research completed.",
                                project.decision() == null ? null : project.decision().goalApplicationId()), outcome,
                        ResearchOwnerType.CORPORATION));
                if (project.isApplication()) optimizations = ApplicationRefinement.completed(optimizations, project, outcome);
                int level = project.generation() == null ? 1 : project.generation().level();
                if (project.generation() == null || !project.generation().refinement()) {
                    knowledge = knowledge.learn(corporation.id(), project.targetTechOrAppId(), level);
                    if (!project.isApplication()) {
                        var technology = catalog.stream().filter(tech -> tech.id().equals(project.targetTechOrAppId()))
                                .findFirst().orElse(null);
                        if (technology != null) for (String application : technology.baselineApplications())
                            knowledge = knowledge.learn(corporation.id(), application, 1);
                    }
                }
                continue;
            }
            Empire empire = state.empires().stream().filter(value -> value.id().equals(project.empireId()))
                    .findFirst().orElse(null);
            if (empire == null) continue;
            if (!DevelopmentResearch.eligible(state, empire, project, catalog)) {
                boolean known = catalog.stream().anyMatch(technology -> project.targetTechOrAppId().equals(technology.id()))
                        || catalog.stream().flatMap(technology -> technology.applications().stream())
                        .anyMatch(application -> project.targetTechOrAppId().equals(application.id()));
                if (known) projects.add(project);
                else logger.warn("Discarding unknown research target {}", project.targetTechOrAppId());
                continue;
            }
            var quote = funding.get(empire.id());
            ResearchProject advanced = processor.advanceFundedProject(project, quote.basePoints(project), quote.routes());
            if (!advanced.isComplete()) {
                projects.add(advanced);
                continue;
            }
            ResearchVarianceResult outcome = processor.rollBreakthrough();
            history = ResearchHistory.append(history, new ResearchEvent(state.turn(), empire.id(), project.id(), project.targetTechOrAppId(),
                    ResearchEvent.Kind.COMPLETED, new ResearchDecision(ResearchDecision.Actor.SIMULATION,
                    "Research completed." + (project.decision() == null ? "" : " Original choice: " + project.decision().reason()),
                    project.decision() == null ? null : project.decision().goalApplicationId()), outcome,
                    project.ownerType()));
            if (project.isApplication()) optimizations = ApplicationRefinement.completed(optimizations, project, outcome);
            if (project.generation() != null && !project.generation().refinement())
                knowledge = knowledge.learn(empire.id(), project.targetTechOrAppId(), project.generation().level());
            var discovered = unlocks.computeIfAbsent(empire.id(), ignored -> new ArrayList<>());
            discovered.add(project.targetTechOrAppId());
            if (!project.isApplication()) catalog.stream().filter(tech -> tech.id().equals(project.targetTechOrAppId()))
                    .findFirst().ifPresent(tech -> discovered.addAll(tech.baselineApplications()));
            logger.info("Research complete for empire {} on {}: outcome {}", empire.id(),
                    project.targetTechOrAppId(), outcome.outcomeType());
        }
        List<Empire> empires = state.empires().stream().map(empire -> unlock(empire, unlocks.get(empire.id()))).toList();
        Map<String, Double> researchPayments = new HashMap<>();
        for (var entry : corporateFunding.entrySet()) {
            double spent = entry.getValue().creditsSpent();
            if (spent <= 0) continue;
            researchPayments.put(entry.getKey(), spent);
            corporations.replaceAll(corporation -> !entry.getKey().equals(corporation.id()) ? corporation
                    : new Corporation(corporation.id(), corporation.name(), corporation.empireId(), corporation.headquartersEntityId(),
                    corporation.marketOrientation(), Math.max(0, corporation.liquidCapitalReserves() - spent),
                    corporation.ownedFacilityIds(), corporation.ownedShipIds(), corporation.claimedVeinIds(), corporation.controlledSystemIds()));
        }
        var ledger = state.financialDebtLedger().recordCorporateResearchPayments(researchPayments, state.turn());
        return new Result(empires, corporations, projects, optimizations, history, knowledge, ledger);
    }

    private Empire unlock(Empire empire, List<String> targets) {
        if (targets == null || targets.isEmpty()) return empire;
        List<String> combined = new ArrayList<>(empire.unlockedTechIds());
        for (String target : targets) if (!combined.contains(target)) combined.add(target);
        return empire.withUnlockedTechIds(combined);
    }
}
