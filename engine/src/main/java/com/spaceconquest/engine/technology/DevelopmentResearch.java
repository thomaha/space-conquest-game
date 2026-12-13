package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.*;
import java.util.LinkedHashSet;
import java.util.List;

/** Shared generation eligibility for commands, funded research allocation and completion. */
public final class DevelopmentResearch {
    private DevelopmentResearch() {}
    public static Technology baselineResearchFor(String applicationId, List<Technology> catalog) {
        return catalog.stream().filter(technology -> technology.baselineApplications().contains(applicationId))
                .findFirst().orElse(null);
    }

    public static boolean eligible(GameState state, Empire empire, ResearchProject project, List<Technology> catalog) {
        if (!ApplicationProduction.canResearch(empire, project.targetTechOrAppId(), project.isApplication(), catalog)) return false;
        if (project.isApplication() && !empire.unlockedTechIds().contains(project.targetTechOrAppId())
                && baselineResearchFor(project.targetTechOrAppId(), catalog) != null) return false;
        if (!project.isApplication() && !baselineRequirementsMet(state, empire, project.targetTechOrAppId(), catalog)) return false;
        var definition = DevelopmentKnowledge.definition(project.targetTechOrAppId());
        var target = project.generation();
        if (definition == null) return target == null;
        if (target == null) {
            var initial = definition.generation(1);
            return initial == null || state.developmentKnowledge().level(state, empire.id(), project.targetTechOrAppId()) == 0
                    && requirementsMet(state, empire.id(), initial);
        }
        var generation = definition.generation(target.level());
        int known = state.developmentKnowledge().level(state, empire.id(), project.targetTechOrAppId());
        return generation != null && requirementsMet(state, empire.id(), generation)
                && (target.refinement() ? project.isApplication() && known == target.level() : known == target.level() - 1);
    }

    /** Independent-corporation research eligibility uses only its own stored foundational and application knowledge. */
    public static boolean eligible(GameState state, String ownerId, ResearchOwnerType ownerType,
                                   ResearchProject project, List<Technology> catalog) {
        if (state == null || ownerId == null || ownerType == null || project == null) return false;
        if (ownerType == ResearchOwnerType.EMPIRE) {
            var empire = state.empires().stream().filter(value -> ownerId.equals(value.id())).findFirst().orElse(null);
            return eligible(state, empire, project, catalog);
        }
        if (state == null || ownerId == null || ownerType != ResearchOwnerType.CORPORATION || project == null
                || project.ownerType() != ownerType || !ownerId.equals(project.empireId())
                || !ApplicationProduction.canResearch(state, ownerId, ownerType, project.targetTechOrAppId(),
                project.isApplication(), catalog)) return false;
        if (project.isApplication() && baselineResearchFor(project.targetTechOrAppId(), catalog) != null
                && state.developmentKnowledge().level(state, ownerId, project.targetTechOrAppId()) == 0) return false;
        if (!project.isApplication() && !baselineRequirementsMet(state, ownerId, project.targetTechOrAppId(), catalog)) return false;
        var definition = DevelopmentKnowledge.definition(project.targetTechOrAppId());
        var target = project.generation();
        if (definition == null) return target == null;
        int known = state.developmentKnowledge().level(state, ownerId, project.targetTechOrAppId());
        if (target == null) {
            var initial = definition.generation(1);
            return initial == null || known == 0 && requirementsMet(state, ownerId, initial);
        }
        var generation = definition.generation(target.level());
        return generation != null && requirementsMet(state, ownerId, generation)
                && (target.refinement() ? project.isApplication() && known == target.level()
                : known == target.level() - 1);
    }

    public static boolean baselineRequirementsMet(GameState state, Empire empire, String target, List<Technology> catalog) {
        var applications = catalog.stream().filter(technology -> technology.id().equals(target))
                .findFirst().map(Technology::baselineApplications).orElse(List.of());
        if (applications.isEmpty()) return true;
        var pending = new LinkedHashSet<>(applications);
        var known = new LinkedHashSet<>(empire.unlockedTechIds());
        // Baseline applications are checked as part of completing their parent technology.
        known.add(target);
        pending.removeAll(known);
        Empire candidate = empire.withUnlockedTechIds(List.copyOf(known));
        Empire baselineOwner = candidate;
        GameState preview = state.withEmpires(state.empires().stream()
                .map(current -> empire.id().equals(current.id()) ? baselineOwner : current).toList());
        while (!pending.isEmpty()) {
            var snapshot = preview;
            var owner = candidate;
            var ready = pending.stream().filter(id -> canLearnBaseline(snapshot, owner, id, catalog)).toList();
            if (ready.isEmpty()) return false;
            pending.removeAll(ready);
            if (!pending.isEmpty()) {
                known.addAll(ready);
                candidate = empire.withUnlockedTechIds(List.copyOf(known));
                var replacement = candidate;
                preview = state.withEmpires(state.empires().stream()
                        .map(current -> empire.id().equals(current.id()) ? replacement : current).toList());
            }
        }
        return true;
    }

    private static boolean baselineRequirementsMet(GameState state, String ownerId, String target,
                                                  List<Technology> catalog) {
        var pending = new LinkedHashSet<>(catalog.stream().filter(technology -> technology.id().equals(target))
                .findFirst().map(Technology::baselineApplications).orElse(List.of()));
        if (pending.isEmpty()) return true;
        GameState preview = state.toBuilder().developmentKnowledge(
                state.developmentKnowledge().learn(ownerId, target, 1)).build();
        while (!pending.isEmpty()) {
            GameState snapshot = preview;
            var ready = pending.stream().filter(application -> {
                if (!ApplicationProduction.canResearch(snapshot, ownerId, ResearchOwnerType.CORPORATION,
                        application, true, catalog)) return false;
                var definition = DevelopmentKnowledge.definition(application);
                var initial = definition == null ? null : definition.generation(1);
                return initial == null || requirementsMet(snapshot, ownerId, initial);
            }).toList();
            if (ready.isEmpty()) return false;
            for (String application : ready) preview = preview.toBuilder().developmentKnowledge(
                    preview.developmentKnowledge().learn(ownerId, application, 1)).build();
            pending.removeAll(ready);
        }
        return true;
    }

    private static boolean canLearnBaseline(GameState state, Empire empire, String application, List<Technology> catalog) {
        if (!ApplicationProduction.canResearch(empire, application, true, catalog)) return false;
        var definition = DevelopmentKnowledge.definition(application);
        var initial = definition == null ? null : definition.generation(1);
        return initial == null || requirementsMet(state, empire.id(), initial);
    }

    public static boolean requirementsMet(GameState state, String ownerId,
                                          DevelopmentDefinition.Generation generation) {
        return state.developmentKnowledge().meets(state, ownerId, generation.researchRequirements())
                && (generation.alternativeResearchRequirements().isEmpty()
                || generation.alternativeResearchRequirements().stream()
                .anyMatch(requirement -> state.developmentKnowledge().meets(state, ownerId, requirement)))
                && (generation.minimumStructuralMaterialIntegrity() == null
                || com.spaceconquest.engine.ship.StationStructuralMaterial.anyKnownProductionRoute(state, ownerId,
                generation.minimumStructuralMaterialIntegrity()));
    }

    /**
     * Returns alternative sets of research targets that would satisfy the generation's
     * currently unmet research requirements. Each map is target ID to required generation.
     * Empty means either that no requirement is missing or that no available research path exists.
     */
    public static List<java.util.Map<String, Integer>> missingResearchRequirementOptions(
            GameState state, String ownerId, DevelopmentDefinition.Generation generation) {
        if (state == null || ownerId == null || generation == null) return List.of();
        var dimensions = new java.util.ArrayList<List<java.util.Map<String, Integer>>>();
        var mandatory = missing(generation.researchRequirements(), state, ownerId);
        if (!mandatory.isEmpty()) dimensions.add(List.of(mandatory));
        dimensions.addAll(missingAlternativeDimensions(state, ownerId, generation));
        if (generation.minimumStructuralMaterialIntegrity() != null
                && !com.spaceconquest.engine.ship.StationStructuralMaterial.anyKnownProductionRoute(state, ownerId,
                generation.minimumStructuralMaterialIntegrity()))
            dimensions.add(com.spaceconquest.engine.ship.StationStructuralMaterial.productionRouteRequirements(
                    generation.minimumStructuralMaterialIntegrity()));
        return dimensions.isEmpty() ? List.of() : combineOptions(dimensions);
    }

    private static java.util.Map<String, Integer> missing(java.util.Map<String, Integer> requirements,
                                                           GameState state, String ownerId) {
        var result = new java.util.HashMap<String, Integer>();
        requirements.forEach((id, level) -> {
            if (state.developmentKnowledge().level(state, ownerId, id) < level) result.put(id, level);
        });
        return java.util.Map.copyOf(result);
    }

    private static List<List<java.util.Map<String, Integer>>> missingAlternativeDimensions(
            GameState state, String ownerId, DevelopmentDefinition.Generation generation) {
        var alternatives = generation.alternativeResearchRequirements();
        if (alternatives.isEmpty() || alternatives.stream().anyMatch(requirement ->
                state.developmentKnowledge().meets(state, ownerId, requirement))) return List.of();
        return List.of(alternatives.stream().map(requirement -> missing(requirement, state, ownerId)).toList());
    }

    private static List<java.util.Map<String, Integer>> combineOptions(
            List<List<java.util.Map<String, Integer>>> requirementDimensions) {
        var combined = new java.util.ArrayList<java.util.Map<String, Integer>>();
        combined.add(java.util.Map.of());
        for (var choices : requirementDimensions) {
            var next = new java.util.ArrayList<java.util.Map<String, Integer>>();
            for (var existing : combined) for (var choice : choices) {
                var merged = new java.util.HashMap<>(existing);
                choice.forEach((id, level) -> merged.merge(id, level, Math::max));
                next.add(java.util.Map.copyOf(merged));
            }
            combined = next;
        }
        return combined.stream().filter(option -> !option.isEmpty()).distinct().toList();
    }
}
