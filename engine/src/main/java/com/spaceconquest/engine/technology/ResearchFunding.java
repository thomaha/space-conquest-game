package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.*;
import java.util.Map;
import java.util.List;

/** Immutable current-payroll quote shared by progression and snapshot-based previews. */
public record ResearchFunding(long capacity, double requested, double pointsPerScientist,
                              List<TechnologyExchangeRoute> routes, Map<String, Double> effortByProject) {
    public ResearchFunding(long capacity, double requested, double pointsPerScientist,
                           List<TechnologyExchangeRoute> routes) {
        this(capacity, requested, pointsPerScientist, routes, Map.of());
    }
    public ResearchFunding {
        routes = List.copyOf(routes);
        effortByProject = Map.copyOf(effortByProject);
    }
    public static ResearchFunding quote(GameState state, Empire empire, List<Race> races,
                                        List<Technology> catalog, ResearchProcessor processor) {
        var workforce = ResearchWorkforce.available(state, empire);
        long capacity = workforce.stream().mapToLong(ResearchWorkforce.Scientists::count).sum();
        var effortByProject = state.researchProjects().stream()
                .filter(project -> project.ownerType() == ResearchOwnerType.EMPIRE
                        && empire.id().equals(project.empireId()) && !project.isComplete()
                        && DevelopmentResearch.eligible(state, empire, project, catalog))
                .collect(java.util.stream.Collectors.toUnmodifiableMap(ResearchProject::id,
                        project -> project.requestedScientistEffort(capacity)));
        double requested = effortByProject.values().stream().mapToDouble(Double::doubleValue).sum();
        double output = workforce.stream().mapToDouble(group -> {
            Race race = races.stream().filter(value -> group.raceId().equalsIgnoreCase(value.id())).findFirst().orElse(null);
            return group.count() * group.proficiencyMultiplier()
                    * processor.calculateTurnResearchPoints(1, group.training(), race, empire, 1);
        }).sum();
        return new ResearchFunding(capacity, requested, capacity == 0 ? 0 : output / capacity,
                ResearchExchange.active(state, catalog), effortByProject);
    }
    public double scientists(ResearchProject project) {
        double effort = effortByProject.isEmpty() ? project.requestedScientistEffort(capacity)
                : effortByProject.getOrDefault(project.id(), 0.0);
        return requested <= 0 ? 0 : Math.min(requested, capacity) * effort / requested;
    }
    public double basePoints(ResearchProject project) { return scientists(project) * pointsPerScientist; }
    public double points(ResearchProject project) { return earned(project, basePoints(project), routes); }
    public static double exchangeBonus(ResearchProject project, List<TechnologyExchangeRoute> routes) {
        if (project.generation() != null) return 0;
        return routes.stream().filter(route -> project.ownerType() == ResearchOwnerType.EMPIRE
                && route.receiverEmpireId().equals(project.empireId())
                && route.technologyId().equals(project.targetTechOrAppId()))
                .mapToDouble(TechnologyExchangeRoute::trainingSpeedBonus).max().orElse(0);
    }
    public static double earned(ResearchProject project, double base, List<TechnologyExchangeRoute> routes) {
        return Math.max(0, base) * Math.max(0, project.speedModifier()) * (1 + exchangeBonus(project, routes));
    }
}

