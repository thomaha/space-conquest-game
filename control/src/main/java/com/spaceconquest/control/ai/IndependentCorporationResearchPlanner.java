package com.spaceconquest.control.ai;

import com.spaceconquest.control.command.GameCommand;
import com.spaceconquest.control.command.ResolveCorporateApplicationResearchCommand;
import com.spaceconquest.control.command.StartCorporateResearchCommand;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Profession;
import com.spaceconquest.engine.TechnicalApplication;
import com.spaceconquest.engine.Technology;
import com.spaceconquest.engine.technology.*;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Plans research with an independent corporation's own knowledge, resident scientists and cash. */
public final class IndependentCorporationResearchPlanner {
    private record Candidate(String target, boolean application, ResearchGeneration generation,
                             int priority, boolean refinement, double cost, String reason) {}

    private IndependentCorporationResearchPlanner() {}

    public static List<GameCommand> plan(GameState state, Corporation corporation) {
        if (state == null || corporation == null || !corporation.isIndependentNation()) return List.of();
        List<Technology> catalog;
        try { catalog = DataModelLoader.loadTechnologies(); }
        catch (IOException failure) { throw new UncheckedIOException(failure); }
        var commands = new ArrayList<GameCommand>();
        resolveOutcomes(state, corporation, commands);
        long capacity = ResearchWorkforce.capacity(state, corporation);
        long assigned = state.researchProjects().stream().filter(project -> project.ownerType() == ResearchOwnerType.CORPORATION
                        && corporation.id().equals(project.empireId()) && !project.isComplete())
                .mapToLong(project -> Math.max(0, project.assignedScientists())).sum();
        int count = (int) Math.min(5, Math.max(0, Math.min(capacity - assigned,
                (long) Math.floor(corporation.liquidCapitalReserves() / scientistWage()))));
        if (count <= 0) return List.copyOf(commands);
        if (resume(state, corporation, catalog, count, commands)) return List.copyOf(commands);
        var active = state.researchProjects().stream().filter(project -> project.ownerType() == ResearchOwnerType.CORPORATION
                        && corporation.id().equals(project.empireId()))
                .map(ResearchProject::targetTechOrAppId).collect(Collectors.toUnmodifiableSet());
        choose(state, corporation, catalog, active).ifPresent(candidate -> commands.add(new StartCorporateResearchCommand(
                corporation.id(), candidate.target(), candidate.application(), count,
                new ResearchDecision(ResearchDecision.Actor.AI, candidate.reason(), candidate.application() ? candidate.target() : null),
                candidate.generation())));
        return List.copyOf(commands);
    }

    private static void resolveOutcomes(GameState state, Corporation corporation, List<GameCommand> commands) {
        state.applicationOptimizations().stream().filter(value -> value.ownerType() == ResearchOwnerType.CORPORATION
                        && corporation.id().equals(value.empireId()) && value.pendingOutcome() != null)
                .forEach(value -> {
                    boolean accept = !ResearchVarianceResult.FLAWED_SETBACK.equals(value.pendingOutcome().outcomeType());
                    String path = accept && ResearchVarianceResult.OPTIMIZED_SUCCESS.equals(value.pendingOutcome().outcomeType())
                            ? ResolveCorporateApplicationResearchCommand.PATH_B : null;
                    String reason = !accept ? "Discarded a flawed corporate prototype."
                            : path != null ? "Selected miniaturization to reduce corporate production cost."
                            : "Accepted the completed corporate application improvement.";
                    commands.add(new ResolveCorporateApplicationResearchCommand(corporation.id(), value.applicationId(), accept,
                            path, new ResearchDecision(ResearchDecision.Actor.AI, reason, value.applicationId())));
                });
    }

    private static long scientistWage() {
        return Math.max(1, Math.round(Profession.getBaseWageForProfession("scientist")));
    }

    private static boolean resume(GameState state, Corporation corporation, List<Technology> catalog, int count,
                                  List<GameCommand> commands) {
        var paused = state.researchProjects().stream().filter(project -> project.ownerType() == ResearchOwnerType.CORPORATION
                        && corporation.id().equals(project.empireId()) && project.assignedScientists() == 0
                        && !project.isComplete() && DevelopmentResearch.eligible(state, corporation.id(),
                        ResearchOwnerType.CORPORATION, project, catalog)).findFirst();
        if (paused.isEmpty()) return false;
        var project = paused.get();
        commands.add(new StartCorporateResearchCommand(corporation.id(), project.targetTechOrAppId(),
                project.isApplication(), count, new ResearchDecision(ResearchDecision.Actor.AI,
                "Resumed research using resident scientists and corporate reserves.", project.decision() == null
                ? null : project.decision().goalApplicationId()), project.generation()));
        return true;
    }

    private static java.util.Optional<Candidate> choose(GameState state, Corporation corporation,
                                                         List<Technology> catalog, Set<String> active) {
        var candidates = new ArrayList<Candidate>();
        for (Technology technology : catalog) {
            addTechnology(state, corporation, catalog, active, candidates, technology);
            for (TechnicalApplication application : technology.applications())
                addApplications(state, corporation, catalog, active, candidates, application);
        }
        return candidates.stream().min(Comparator.comparingInt(Candidate::priority)
                .thenComparing(Candidate::refinement).thenComparingDouble(Candidate::cost).thenComparing(Candidate::target));
    }

    private static void addTechnology(GameState state, Corporation corporation, List<Technology> catalog,
                                      Set<String> active, List<Candidate> candidates, Technology technology) {
        if (active.contains(technology.id()) || !ApplicationProduction.canResearch(state, corporation.id(),
                ResearchOwnerType.CORPORATION, technology.id(), false, catalog)) return;
        int known = state.developmentKnowledge().level(state, corporation.id(), technology.id());
        var definition = DevelopmentKnowledge.definition(technology.id());
        ResearchGeneration generation = definition == null ? null : new ResearchGeneration(Math.max(1, known + 1), false);
        if (definition != null && definition.generation(generation.level()) == null) return;
        var project = project(corporation, technology.id(), false, generation);
        if (!DevelopmentResearch.eligible(state, corporation.id(), ResearchOwnerType.CORPORATION, project, catalog)) return;
        double cost = generation == null ? ResearchPolicy.current().cost(null, technology.id(), false, catalog)
                : definition.generation(generation.level()).researchPoints();
        candidates.add(new Candidate(technology.id(), false, generation, 3, known > 0, cost,
                "Researched an available foundational technology using corporate scientists."));
    }

    private static void addApplications(GameState state, Corporation corporation, List<Technology> catalog,
                                        Set<String> active, List<Candidate> candidates, TechnicalApplication app) {
        int known = state.developmentKnowledge().level(state, corporation.id(), app.id());
        if (active.contains(app.id()) || !ApplicationProduction.canResearch(state, corporation.id(),
                ResearchOwnerType.CORPORATION, app.id(), true, catalog)) return;
        var pending = ApplicationRefinement.find(state.applicationOptimizations(), corporation.id(), app.id(),
                ResearchOwnerType.CORPORATION);
        if (pending != null && pending.pendingOutcome() != null) return;
        var definition = DevelopmentKnowledge.definition(app.id());
        ResearchGeneration generation = nextGeneration(definition, known);
        boolean refinement = known > 0 && (generation == null || generation.level() <= known);
        if (known > 0 && generation == null && definition != null) {
            addRefinementCandidate(state, corporation, catalog, active, candidates, app, known);
            return;
        }
        if (refinement) generation = new ResearchGeneration(Math.max(1, known), true);
        var project = project(corporation, app.id(), true, generation);
        if (!DevelopmentResearch.eligible(state, corporation.id(), ResearchOwnerType.CORPORATION, project, catalog)) return;
        double cost = generation != null && !refinement && definition != null
                ? definition.generation(generation.level()).researchPoints()
                : quoteApplicationCost(app, known > 0);
        candidates.add(new Candidate(app.id(), true, generation, applicationPriority(app, corporation),
                refinement, cost, (refinement ? "Refined " : "Researched ") + app.name() + " for the corporation."));
        if (known > 0 && definition != null) addRefinementCandidate(state, corporation, catalog, active, candidates, app, known);
    }

    private static ResearchGeneration nextGeneration(DevelopmentDefinition definition, int known) {
        if (definition == null) return null;
        int level = Math.max(1, known + 1);
        return definition.generation(level) == null ? null : new ResearchGeneration(level, false);
    }

    private static void addRefinementCandidate(GameState state, Corporation corporation, List<Technology> catalog,
            Set<String> active, List<Candidate> candidates, TechnicalApplication app, int known) {
        var generation = new ResearchGeneration(known, true);
        if (app.development().generation(known) == null) return;
        var project = project(corporation, app.id(), true, generation);
        if (!DevelopmentResearch.eligible(state, corporation.id(), ResearchOwnerType.CORPORATION, project, catalog)) return;
        candidates.add(new Candidate(app.id(), true, generation, applicationPriority(app, corporation), true,
                app.refinementResearchPoints() == null ? ResearchPolicy.current().refinementPoints() : app.refinementResearchPoints(),
                "Refined " + app.name() + " for the corporation."));
    }

    private static int applicationPriority(TechnicalApplication app, Corporation corporation) {
        if (app.productionRecipe() == null || app.productionRecipe().factory() == null) return 2;
        return app.productionRecipe().factory().marketOrientations().stream()
                .anyMatch(value -> value.equalsIgnoreCase(corporation.marketOrientation())) ? 0 : 1;
    }

    private static double quoteApplicationCost(TechnicalApplication app, boolean refinement) {
        Double cost = refinement ? app.refinementResearchPoints() : app.researchPoints();
        return cost == null ? ResearchPolicy.current().applicationPoints() : cost;
    }

    private static ResearchProject project(Corporation corporation, String target, boolean application,
                                           ResearchGeneration generation) {
        return new ResearchProject("corporate-research-preview", corporation.id(), target, application,
                0, 1, 1, 1, null, generation, null, ResearchOwnerType.CORPORATION);
    }
}
