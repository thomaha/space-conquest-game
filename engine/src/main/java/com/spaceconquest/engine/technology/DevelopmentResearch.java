package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.*;
import java.util.List;

/** Shared generation eligibility for commands, funded research allocation and completion. */
public final class DevelopmentResearch {
    private DevelopmentResearch() {}
    public static boolean eligible(GameState state, Empire empire, ResearchProject project, List<Technology> catalog) {
        if (!ApplicationProduction.canResearch(empire, project.targetTechOrAppId(), project.isApplication(), catalog)) return false;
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
