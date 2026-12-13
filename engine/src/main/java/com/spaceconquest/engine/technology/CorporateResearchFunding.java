package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Profession;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.Technology;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Daily research payroll quote constrained by resident scientists and corporate reserves. */
public record CorporateResearchFunding(long capacity, double requestedScientists, double fundedScientists,
                                       double pointsPerScientist, double wagePerScientist,
                                       Map<String, Double> effortByProject) {
    public CorporateResearchFunding {
        effortByProject = Map.copyOf(effortByProject);
    }

    public static CorporateResearchFunding quote(GameState state, Corporation corporation, List<Race> races,
                                                 List<Technology> catalog, ResearchProcessor processor) {
        var workforce = ResearchWorkforce.available(state, corporation);
        long capacity = workforce.stream().mapToLong(ResearchWorkforce.Scientists::count).sum();
        var effort = state.researchProjects().stream()
                .filter(project -> project.ownerType() == ResearchOwnerType.CORPORATION
                        && corporation.id().equals(project.empireId()) && !project.isComplete()
                        && DevelopmentResearch.eligible(state, corporation.id(), ResearchOwnerType.CORPORATION,
                        project, catalog))
                .collect(Collectors.toUnmodifiableMap(ResearchProject::id,
                        project -> project.requestedScientistEffort(capacity)));
        double requested = effort.values().stream().mapToDouble(Double::doubleValue).sum();
        double output = workforce.stream().mapToDouble(group -> {
            Race race = races.stream().filter(value -> group.raceId().equalsIgnoreCase(value.id())).findFirst().orElse(null);
            return group.count() * group.proficiencyMultiplier()
                    * processor.calculateTurnResearchPoints(1, group.training(), race, null, 1);
        }).sum();
        double wage = Profession.getBaseWageForProfession("scientist");
        double affordable = wage <= 0 ? capacity : corporation.liquidCapitalReserves() / wage;
        return new CorporateResearchFunding(capacity, requested, Math.min(requested, Math.min(capacity, affordable)),
                capacity == 0 ? 0 : output / capacity, wage, effort);
    }

    public double scientists(ResearchProject project) {
        double effort = effortByProject.getOrDefault(project.id(), 0.0);
        return requestedScientists <= 0 ? 0 : fundedScientists * effort / requestedScientists;
    }

    public double points(ResearchProject project) {
        return ResearchFunding.earned(project, scientists(project) * pointsPerScientist, List.of());
    }

    public double creditsSpent() {
        return fundedScientists * wagePerScientist;
    }
}
