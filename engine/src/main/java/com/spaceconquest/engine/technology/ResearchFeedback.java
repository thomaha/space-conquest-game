package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.*;
import java.util.*;

/** Player-facing reasons and estimates calculated from a supplied immutable snapshot. */
public final class ResearchFeedback {
    public record Estimate(double fundedScientists, double pointsPerDay, Long daysRemaining, double exchangeBonus, String reason) {}
    public enum DevelopmentStatusCode { SELECT_GENERATION, NO_EMPIRE, NO_GENERATION_RESEARCH, UNDEFINED_GENERATION,
        ALREADY_RESEARCHED, PREVIOUS_GENERATION_REQUIRED, RESEARCH_PREREQUISITES, NO_RESEARCH_PATH,
        EQUIPMENT_REQUIREMENTS, BASELINE_BUNDLE, PENDING_OUTCOME, PROJECT_EXISTS, NO_FUNDED_SCIENTISTS, SCIENTISTS_RESERVED, AVAILABLE }
    public record DevelopmentStatus(DevelopmentStatusCode code, int level, int relatedLevel,
                                   List<String> prerequisiteIds, List<Map<String, Integer>> requirementOptions) {
        public DevelopmentStatus {
            prerequisiteIds = List.copyOf(prerequisiteIds);
            requirementOptions = requirementOptions.stream().map(Map::copyOf).toList();
        }
    }
    private ResearchFeedback() {}
    public static String name(String id, List<Technology> catalog) {
        for (var technology : catalog) {
            if (technology.id().equals(id)) return technology.name();
            for (var app : technology.applications()) if (app.id().equals(id)) return app.name();
        }
        return id;
    }
    public static String prerequisites(Empire empire, String target, boolean application, List<Technology> catalog) {
        if (empire == null) return "No empire selected.";
        var required = new LinkedHashSet<String>(); boolean found = false;
        for (var technology : catalog) {
            if (!application && technology.id().equals(target)) { required.addAll(technology.requiredTechnologies()); found = true; }
            if (application) for (var app : technology.applications()) if (app.id().equals(target)) {
                required.add(technology.id()); required.addAll(app.requiredTechnologies()); found = true;
            }
        }
        if (!found) return "Unknown research target or incorrect target type.";
        required.removeAll(empire.unlockedTechIds());
        return required.isEmpty() ? "" : "Requires research: " + String.join(", ", required.stream().map(id -> name(id, catalog)).toList()) + ".";
    }
    public static String availability(GameState state, Empire empire, String target, boolean application, List<Technology> catalog) {
        String blocked = prerequisites(empire, target, application, catalog);
        if (!blocked.isEmpty()) return blocked;
        if (!application && !DevelopmentResearch.baselineRequirementsMet(state, empire, target, catalog))
            return "Requires the baseline application prerequisites.";
        if (!application && empire.unlockedTechIds().contains(target)) return "Already researched.";
        if (!empire.unlockedTechIds().contains(target)) {
            if (application) {
                var baseline = DevelopmentResearch.baselineResearchFor(target, catalog);
                if (baseline != null) return "Baseline discovery is included in " + baseline.name() + ".";
            } else if (catalog.stream().anyMatch(tech -> target.equals(tech.id()) && !tech.baselineApplications().isEmpty()
                    && empire.unlockedTechIds().containsAll(tech.baselineApplications()))) {
                return "All baseline applications are already known.";
            }
            var initial = initialGeneration(target, application, catalog);
            if (initial != null && !DevelopmentResearch.requirementsMet(state, empire.id(), initial)) {
                var options = DevelopmentResearch.missingResearchRequirementOptions(state, empire.id(), initial);
                return options.isEmpty() ? "No available research path satisfies this generation's requirements."
                        : requirementOptionsText(options, catalog);
            }
        }
        if (application) {
            var development = ApplicationRefinement.find(state.applicationOptimizations(), empire.id(), target);
            if (development != null && development.pendingOutcome() != null) return "Resolve the completed outcome before further research.";
        }
        if (state.researchProjects().stream().anyMatch(project -> project.ownerType() == ResearchOwnerType.EMPIRE
                && empire.id().equals(project.empireId()) && target.equals(project.targetTechOrAppId())))
            return "Project exists. Update its assignment or resume it above.";
        if (ResearchWorkforce.capacity(state, empire) == 0) return "No funded scientists. Check controlled population, education funding and scientist staffing.";
        double reserved = state.researchProjects().stream().filter(project -> project.ownerType() == ResearchOwnerType.EMPIRE
                        && empire.id().equals(project.empireId()))
                .mapToDouble(project -> project.requestedScientistEffort(ResearchWorkforce.capacity(state, empire))).sum();
        if (reserved >= ResearchWorkforce.capacity(state, empire) - 1e-9)
            return "All funded scientists are reserved. Reduce or pause another project above.";
        return "";
    }
    private static DevelopmentDefinition.Generation initialGeneration(String target, boolean application, List<Technology> catalog) {
        for (var technology : catalog) {
            if (!application && technology.id().equals(target) && technology.development() != null)
                return technology.development().generation(1);
            if (application) for (var app : technology.applications()) if (app.id().equals(target) && app.development() != null)
                return app.development().generation(1);
        }
        return null;
    }
    public static String developmentAvailability(GameState state, String ownerId, String target, int level,
                                                 List<Technology> catalog) {
        DevelopmentDefinition definition = null;
        for (var technology : catalog) {
            if (technology.id().equals(target)) definition = technology.development();
            else for (var application : technology.applications()) if (application.id().equals(target)) definition = application.development();
            if (definition != null) break;
        }
        var application = catalog.stream().flatMap(technology -> technology.applications().stream())
                .filter(candidate -> candidate.id().equals(target)).findFirst().orElse(null);
        return legacyDevelopmentMessage(developmentStatus(state, ownerId, application, definition, level, catalog), catalog);
    }
    public static String developmentAvailability(GameState state, String ownerId, TechnicalApplication application,
                                                 int level, List<Technology> catalog) {
        return legacyDevelopmentMessage(developmentStatus(state, ownerId, application,
                application == null ? null : application.development(), level, catalog), catalog);
    }
    public static DevelopmentStatus developmentStatus(GameState state, String ownerId, TechnicalApplication application,
                                                       int level, List<Technology> catalog) {
        return developmentStatus(state, ownerId, application, application == null ? null : application.development(), level, catalog);
    }
    private static DevelopmentStatus developmentStatus(GameState state, String ownerId, TechnicalApplication application,
                                                        DevelopmentDefinition definition, int level, List<Technology> catalog) {
        if (state == null || ownerId == null || level < 1) return status(DevelopmentStatusCode.SELECT_GENERATION, level);
        String empireId = state.corporations().stream().filter(c -> c.id().equals(ownerId))
                .map(com.spaceconquest.engine.Corporation::empireId).findFirst().orElse(ownerId);
        var empire = state.empires().stream().filter(e -> e.id().equals(empireId)).findFirst().orElse(null);
        if (empire == null) return status(DevelopmentStatusCode.NO_EMPIRE, level);
        if (application == null || definition == null) return status(DevelopmentStatusCode.NO_GENERATION_RESEARCH, level);
        String target = application.id();
        var generation = definition.generation(level);
        if (generation == null) return status(DevelopmentStatusCode.UNDEFINED_GENERATION, level);
        int known = state.developmentKnowledge().level(state, ownerId, target);
        if (known >= level) return status(DevelopmentStatusCode.ALREADY_RESEARCHED, level);
        if (level != known + 1) return status(DevelopmentStatusCode.PREVIOUS_GENERATION_REQUIRED, level, known + 1);
        var baseline = baselineBundleAtFirstLevel(level, target, catalog);
        if (baseline != null) return status(DevelopmentStatusCode.BASELINE_BUNDLE, level, 0, List.of(baseline.id()));
        if (!catalog.isEmpty()) {
            var prerequisiteIds = applicationPrerequisites(empire, target, catalog);
            if (!prerequisiteIds.isEmpty()) return status(DevelopmentStatusCode.RESEARCH_PREREQUISITES, level, 0, prerequisiteIds);
        }
        if (!DevelopmentResearch.requirementsMet(state, ownerId, generation)) {
            var options = DevelopmentResearch.missingResearchRequirementOptions(state, ownerId, generation);
            return options.isEmpty() ? status(DevelopmentStatusCode.NO_RESEARCH_PATH, level)
                    : new DevelopmentStatus(DevelopmentStatusCode.EQUIPMENT_REQUIREMENTS, level, 0, List.of(), options);
        }
        if (catalog.isEmpty()) return status(DevelopmentStatusCode.AVAILABLE, level);
        var outcome = ApplicationRefinement.find(state.applicationOptimizations(), empire.id(), target);
        if (outcome != null && outcome.pendingOutcome() != null)
            return status(DevelopmentStatusCode.PENDING_OUTCOME, level);
        if (state.researchProjects().stream().anyMatch(project -> project.ownerType() == ResearchOwnerType.EMPIRE
                && empire.id().equals(project.empireId())
                && target.equals(project.targetTechOrAppId()))) return status(DevelopmentStatusCode.PROJECT_EXISTS, level);
        long capacity = ResearchWorkforce.capacity(state, empire);
        if (capacity == 0) return status(DevelopmentStatusCode.NO_FUNDED_SCIENTISTS, level);
        double reserved = state.researchProjects().stream().filter(project -> project.ownerType() == ResearchOwnerType.EMPIRE
                        && empire.id().equals(project.empireId()))
                .mapToDouble(project -> project.requestedScientistEffort(capacity)).sum();
        if (reserved >= capacity - 1e-9) return status(DevelopmentStatusCode.SCIENTISTS_RESERVED, level);
        return status(DevelopmentStatusCode.AVAILABLE, level);
    }

    private static Technology baselineBundleAtFirstLevel(int level, String target, List<Technology> catalog) {
        return level == 1 ? DevelopmentResearch.baselineResearchFor(target, catalog) : null;
    }

    private static List<String> applicationPrerequisites(Empire empire, String target, List<Technology> catalog) {
        var required = new LinkedHashSet<String>();
        for (var technology : catalog) for (var application : technology.applications()) if (application.id().equals(target)) {
            required.add(technology.id()); required.addAll(application.requiredTechnologies());
        }
        required.removeAll(empire.unlockedTechIds());
        return List.copyOf(required);
    }

    private static DevelopmentStatus status(DevelopmentStatusCode code, int level) {
        return status(code, level, 0, List.of());
    }
    private static DevelopmentStatus status(DevelopmentStatusCode code, int level, int relatedLevel) {
        return status(code, level, relatedLevel, List.of());
    }
    private static DevelopmentStatus status(DevelopmentStatusCode code, int level, int relatedLevel, List<String> prerequisites) {
        return new DevelopmentStatus(code, level, relatedLevel, prerequisites, List.of());
    }

    private static String legacyDevelopmentMessage(DevelopmentStatus status, List<Technology> catalog) {
        return switch (status.code()) {
            case SELECT_GENERATION -> "Select a researchable generation.";
            case NO_EMPIRE, AVAILABLE -> "";
            case NO_GENERATION_RESEARCH -> "This application has no generation research.";
            case UNDEFINED_GENERATION -> "This generation is not defined.";
            case ALREADY_RESEARCHED -> "This generation is already researched.";
            case PREVIOUS_GENERATION_REQUIRED -> "Research generation " + status.relatedLevel() + " first.";
            case RESEARCH_PREREQUISITES -> "Requires research: " + String.join(", ", status.prerequisiteIds().stream()
                    .map(id -> name(id, catalog)).toList()) + ".";
            case NO_RESEARCH_PATH -> "No available research path satisfies this generation's requirements.";
            case BASELINE_BUNDLE -> "Baseline discovery is included in " + name(status.prerequisiteIds().getFirst(), catalog) + ".";
            case EQUIPMENT_REQUIREMENTS -> requirementOptionsText(status.requirementOptions(), catalog);
            case PENDING_OUTCOME -> "Resolve the completed outcome before further research.";
            case PROJECT_EXISTS -> "Project exists. Update its assignment or resume it above.";
            case NO_FUNDED_SCIENTISTS -> "No funded scientists. Check controlled population, education funding and scientist staffing.";
            case SCIENTISTS_RESERVED -> "All funded scientists are reserved. Reduce or pause another project above.";
        };
    }

    private static String requirementOptionsText(List<Map<String, Integer>> options, List<Technology> catalog) {
        var descriptions = options.stream().map(option -> option.entrySet().stream()
                .sorted(Comparator.comparing(requirement -> name(requirement.getKey(), catalog)))
                .map(requirement -> name(requirement.getKey(), catalog) + " level " + requirement.getValue())
                .collect(java.util.stream.Collectors.joining(" and ")))
                .distinct().toList();
        if (descriptions.size() == 1) return "Requires: " + descriptions.getFirst() + ".";
        return "Requires one of: " + String.join(" or ", descriptions) + ".";
    }
    public static Estimate estimate(Empire empire, ResearchProject project, List<Technology> catalog, ResearchFunding funding) {
        String reason = prerequisites(empire, project.targetTechOrAppId(), project.isApplication(), catalog);
        if (!reason.isEmpty()) return new Estimate(0, 0, null, 0, reason);
        if (project.isComplete()) return new Estimate(0, 0, 0L, 0, "Complete; unlock and outcome processing occurs on the next tick.");
        if (project.paused()) return new Estimate(0, 0, null, 0, "Paused: assign scientists to resume. Earned progress is retained.");
        double points = funding.points(project), scientists = funding.scientists(project);
        double bonus = ResearchFunding.exchangeBonus(project, funding.routes());
        if (points <= 0) return new Estimate(scientists, 0, null, bonus,
                "No funded progress. Check controlled population, education funding, scientist staffing and project speed.");
        long days = (long) Math.ceil(Math.max(0, project.requiredPoints() - project.accumulatedPoints()) / points);
        return new Estimate(scientists, points, days, bonus, scientists + 1e-9 < project.requestedScientistEffort(funding.capacity())
                ? "Staffing shortage: available scientists are shared across active projects." : "");
    }
}


