package com.spaceconquest.control.ai;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.technology.*;
import java.util.*;

/** Candidates include eligible discoveries, prerequisites of usable applications and urgent paid refinements. */
final class ResearchOpportunities {
    record Candidate(String target, boolean application, int priority, boolean refinement, double cost,
                    String goalApplicationId, String reason, ResearchGeneration generation) {}
    private ResearchOpportunities() {}
    static Optional<Candidate> choose(GameState state, Empire empire, List<Technology> catalog, Set<String> active, EmpireResearchNeeds needs) {
        var candidates = new ArrayList<Candidate>(); var foundationRanks = new HashMap<String, Integer>();
        var goals = new HashMap<String, String>();
        for (var technology : catalog) for (var app : technology.applications()) {
            if (ApplicationIntegration.describe(app).status() == ApplicationIntegration.Status.PLANNED) continue;
            int rank = needs.priority(app); boolean owned = empire.unlockedTechIds().contains(app.id());
            int level = Math.max(1, state.developmentKnowledge().level(state, empire.id(), app.id()));
            var generation = app.development() == null ? null : app.development().generation(level);
            var development = ApplicationRefinement.find(state.applicationOptimizations(), empire.id(), app.id());
            if (generation != null) for (var option : DevelopmentResearch.missingResearchRequirementOptions(
                    state, empire.id(), generation)) for (var requirement : option.entrySet()) {
                collect(requirement.getKey(), rank, app.id(), empire, catalog, foundationRanks, goals, new HashSet<>());
                addRequiredGenerationCandidate(state, empire, catalog, active, candidates, app.id(), rank,
                        requirement.getKey(), requirement.getValue());
            }
            if (owned && app.development() != null) {
                int nextLevel = level + 1;
                var nextGeneration = app.development().generation(nextLevel);
                if (nextGeneration != null) {
                    collectRequirementOptions(state, empire, catalog, app.id(), rank, nextGeneration,
                            foundationRanks, goals, candidates, active, needs);
                    var target = new ResearchGeneration(nextLevel, false);
                    var project = new ResearchProject("generation-preview", empire.id(), app.id(), true,
                            0, 1, 1, 1, null, target);
                    if (!active.contains(app.id()) && DevelopmentResearch.eligible(state, empire, project, catalog)
                            && (development == null || development.pendingOutcome() == null))
                        candidates.add(new Candidate(app.id(), true, rank, false, nextGeneration.researchPoints(),
                                app.id(), "Development: " + needs.reason(app), target));
                }
            }
            if (!owned) {
                var baseline = DevelopmentResearch.baselineResearchFor(app.id(), catalog);
                if (baseline != null) {
                    collect(baseline.id(), rank, app.id(), empire, catalog, foundationRanks, goals, new HashSet<>());
                    continue;
                }
                collect(technology.id(), rank, app.id(), empire, catalog, foundationRanks, goals, new HashSet<>());
                for (String prerequisite : app.requiredTechnologies()) collect(prerequisite, rank, app.id(), empire, catalog, foundationRanks, goals, new HashSet<>());
            }
            int researchPriority = rank;
            String goal = app.id();
            if (!active.contains(app.id()) && (development == null || development.pendingOutcome() == null)
                    && DevelopmentResearch.eligible(state, empire, new ResearchProject("quote", empire.id(), app.id(), true,
                    0, 1, 1, 1, null, generation == null ? null : new ResearchGeneration(level, owned)), catalog))
                candidates.add(new Candidate(app.id(), true, owned && researchPriority > 4 ? 9 : researchPriority, owned,
                        ResearchPolicy.current().cost(empire, app.id(), true, catalog), goal,
                        (owned ? "Refinement: " : "Discovery: ") + (goal.equals(app.id())
                                ? needs.reason(app) : "Prerequisite toward " + ResearchFeedback.name(goal, catalog) + "."),
                        generation == null ? null : new ResearchGeneration(level, owned)));
        }
        for (var technology : catalog) if (!active.contains(technology.id()) && foundationRanks.containsKey(technology.id())
                && ApplicationProduction.canResearch(empire, technology.id(), false, catalog)
                && DevelopmentResearch.baselineRequirementsMet(state, empire, technology.id(), catalog))
            candidates.add(new Candidate(technology.id(), false, foundationRanks.get(technology.id()), false,
                    ResearchPolicy.current().cost(empire, technology.id(), false, catalog), goals.get(technology.id()),
                    "Prerequisite toward " + ResearchFeedback.name(goals.get(technology.id()), catalog) + ".", null));
        return candidates.stream().map(candidate -> prioritize(candidate, foundationRanks, goals, catalog))
                .min(Comparator.comparingInt(Candidate::priority)
                .thenComparing(Candidate::refinement).thenComparing(candidate -> !candidate.application())
                .thenComparingDouble(Candidate::cost).thenComparing(Candidate::target)
                .thenComparing(Candidate::goalApplicationId));
    }

    private static Candidate prioritize(Candidate candidate, Map<String, Integer> ranks,
                                        Map<String, String> goals, List<Technology> catalog) {
        Integer rank = ranks.get(candidate.target());
        if (rank == null) return candidate;
        int priority = candidate.refinement() && rank > 4 ? 9 : rank;
        String goal = goals.get(candidate.target());
        if (priority > candidate.priority() || priority == candidate.priority()
                && goal.compareTo(candidate.goalApplicationId()) >= 0) return candidate;
        return new Candidate(candidate.target(), candidate.application(), priority, candidate.refinement(),
                candidate.cost(), goal, "Prerequisite toward " + ResearchFeedback.name(goal, catalog) + ".",
                candidate.generation());
    }

    private static void collectRequirementOptions(GameState state, Empire empire, List<Technology> catalog,
            String goal, int rank, DevelopmentDefinition.Generation generation, Map<String, Integer> foundationRanks,
            Map<String, String> goals, List<Candidate> candidates, Set<String> active, EmpireResearchNeeds needs) {
        for (var option : DevelopmentResearch.missingResearchRequirementOptions(state, empire.id(), generation))
            for (var requirement : option.entrySet()) {
                collect(requirement.getKey(), rank, goal, empire, catalog, foundationRanks, goals, new HashSet<>());
                addRequiredGenerationCandidate(state, empire, catalog, active, candidates, goal, rank,
                        requirement.getKey(), requirement.getValue());
            }
    }
    private static void collect(String id, int rank, String goal, Empire empire, List<Technology> catalog, Map<String, Integer> ranks, Map<String, String> goals, Set<String> seen) {
        if (empire.unlockedTechIds().contains(id) || !seen.add(id)) return;
        for (var technology : catalog) {
            if (technology.id().equals(id)) {
                if (rank < ranks.getOrDefault(id, Integer.MAX_VALUE) || rank == ranks.getOrDefault(id, Integer.MAX_VALUE) && goal.compareTo(goals.get(id)) < 0) goals.put(id, goal);
                ranks.merge(id, rank, Math::min);
                technology.requiredTechnologies().forEach(prerequisite -> collect(prerequisite, rank, goal, empire, catalog, ranks, goals, seen));
                return;
            }
            for (var app : technology.applications()) if (app.id().equals(id)) {
                var baseline = DevelopmentResearch.baselineResearchFor(id, catalog);
                if (baseline != null) {
                    collect(baseline.id(), rank, goal, empire, catalog, ranks, goals, seen);
                    return;
                }
                if (rank < ranks.getOrDefault(id, Integer.MAX_VALUE)
                        || rank == ranks.getOrDefault(id, Integer.MAX_VALUE) && goal.compareTo(goals.get(id)) < 0)
                    goals.put(id, goal);
                ranks.merge(id, rank, Math::min);
                collect(technology.id(), rank, goal, empire, catalog, ranks, goals, seen);
                app.requiredTechnologies().forEach(prerequisite -> collect(prerequisite, rank, goal, empire, catalog, ranks, goals, seen));
                return;
            }
        }
    }

    private static void addRequiredGenerationCandidate(GameState state, Empire empire, List<Technology> catalog,
            Set<String> active, List<Candidate> candidates, String goal, int priority,
            String requirementId, int requiredLevel) {
        int known = state.developmentKnowledge().level(state, empire.id(), requirementId);
        if (known >= requiredLevel || !empire.unlockedTechIds().contains(requirementId)
                || active.contains(requirementId)) return;
        var definition = DevelopmentKnowledge.definition(requirementId);
        int nextLevel = known + 1;
        if (definition == null || definition.generation(nextLevel) == null) return;
        boolean application = catalog.stream().flatMap(technology -> technology.applications().stream())
                .anyMatch(candidate -> candidate.id().equals(requirementId));
        var targetGeneration = new ResearchGeneration(nextLevel, false);
        var project = new ResearchProject("requirement-preview", empire.id(), requirementId, application,
                0, 1, 1, 1, null, targetGeneration);
        if (!DevelopmentResearch.eligible(state, empire, project, catalog)) return;
        var pendingRefinement = application
                ? ApplicationRefinement.find(state.applicationOptimizations(), empire.id(), requirementId) : null;
        if (pendingRefinement != null && pendingRefinement.pendingOutcome() != null) return;
        candidates.add(new Candidate(requirementId, application, priority, false,
                definition.generation(nextLevel).researchPoints(), goal,
                "Required generation " + nextLevel + " for " + ResearchFeedback.name(goal, catalog) + ".",
                targetGeneration));
    }
}
