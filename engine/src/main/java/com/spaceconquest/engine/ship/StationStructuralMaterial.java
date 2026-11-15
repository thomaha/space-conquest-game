package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Material;
import com.spaceconquest.engine.macrostructure.OrbitalStationBlueprint;
import java.io.IOException;
import java.util.List;

/** Material-property eligibility for orbital station frames. */
public final class StationStructuralMaterial {
    private static final List<Material> MATERIALS = loadMaterials();
    private static final java.util.Map<String, List<ProductionRoute>> PRODUCTION_ROUTES = loadProductionRoutes();
    private record ProductionRoute(String applicationId, int generation) { }
    private StationStructuralMaterial() { }

    public static Material material(String id) {
        return id == null ? null : MATERIALS.stream().filter(item -> id.equals(item.id()))
                .filter(StationStructuralMaterial::structuralCandidate).findFirst().orElse(null);
    }

    public static List<Material> eligibleFor(OrbitalStationBlueprint blueprint, int technologyLevel,
                                              int requestedSlots) {
        if (blueprint == null || requestedSlots < blueprint.occupiedSlots()) return List.of();
        return MATERIALS.stream().filter(StationStructuralMaterial::structuralCandidate)
                .filter(material -> requestedSlots <= blueprint.maximumFrameSlots(technologyLevel)
                        && requestedSlots <= blueprint.maximumFrameSlotsForStructuralIntegrity(material.structuralIntegrity()))
                .sorted(java.util.Comparator.comparing(Material::name)).toList();
    }

    /** Deterministic default for an automated producer: choose the least-strength stock that qualifies. */
    public static Material chooseForProduction(OrbitalStationBlueprint blueprint, int technologyLevel,
                                               int requestedSlots) {
        return eligibleFor(blueprint, technologyLevel, requestedSlots).stream()
                .min(java.util.Comparator.comparingDouble(Material::structuralIntegrity).thenComparing(Material::id))
                .orElse(null);
    }

    public static boolean anyKnownProductionRoute(com.spaceconquest.engine.GameState state, String ownerId,
                                                   double minimumIntegrity) {
        return productionRouteRequirements(minimumIntegrity).stream().flatMap(option -> option.entrySet().stream())
                .anyMatch(route -> state.developmentKnowledge().level(state, ownerId, route.getKey()) >= route.getValue());
    }

    /** Alternative researched application generations that can produce a qualifying structural stock. */
    public static List<java.util.Map<String, Integer>> productionRouteRequirements(double minimumIntegrity) {
        var earliestGenerationByApplication = new java.util.HashMap<String, Integer>();
        MATERIALS.stream().filter(StationStructuralMaterial::structuralCandidate)
                .filter(material -> material.structuralIntegrity() >= minimumIntegrity)
                .flatMap(material -> PRODUCTION_ROUTES.getOrDefault(material.id(), List.of()).stream())
                .forEach(route -> earliestGenerationByApplication.merge(route.applicationId(), route.generation(), Math::min));
        return earliestGenerationByApplication.entrySet().stream().sorted(java.util.Map.Entry.comparingByKey())
                .map(entry -> java.util.Map.of(entry.getKey(), entry.getValue())).toList();
    }

    private static boolean structuralCandidate(Material material) {
        return material.structuralIntegrity() > 0 && ("SOLID".equals(material.physicalState())
                || "UNSPECIFIED".equals(material.physicalState()));
    }

    private static List<Material> loadMaterials() {
        try { return DataModelLoader.loadMaterials(); }
        catch (IOException exception) { throw new java.io.UncheckedIOException(exception); }
    }

    private static java.util.Map<String, List<ProductionRoute>> loadProductionRoutes() {
        var routes = new java.util.HashMap<String, java.util.Set<ProductionRoute>>();
        try {
            for (var technology : DataModelLoader.loadTechnologies()) for (var application : technology.applications()) {
                if (application.productionRecipe() != null)
                    addRoutes(routes, application.id(), 1, application.productionRecipe().outputsKg().keySet());
                if (application.development() != null) for (var generation : application.development().generations())
                    if (generation.recipe() != null)
                        addRoutes(routes, application.id(), generation.level(), generation.recipe().outputsKg().keySet());
            }
        } catch (IOException exception) { throw new java.io.UncheckedIOException(exception); }
        var result = new java.util.HashMap<String, List<ProductionRoute>>();
        routes.forEach((material, options) -> result.put(material, List.copyOf(options)));
        return java.util.Map.copyOf(result);
    }

    private static void addRoutes(java.util.Map<String, java.util.Set<ProductionRoute>> routes,
                                  String applicationId, int generation, java.util.Set<String> outputs) {
        for (String output : outputs) routes.computeIfAbsent(output, ignored -> new java.util.HashSet<>())
                .add(new ProductionRoute(applicationId, generation));
    }
}
