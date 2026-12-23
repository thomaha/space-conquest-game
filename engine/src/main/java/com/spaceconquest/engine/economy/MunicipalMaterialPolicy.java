package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterialMaintenance;
import com.spaceconquest.engine.industry.DevelopedFactory;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.io.*;
import java.util.*;

/** Public service procurement and recovery assumptions, independent of factory recipe execution. */
public record MunicipalMaterialPolicy(Map<String, Sector> sectors, Map<String, Recovery> recovery,
                                      Set<String> equipmentMaterialIds) {
    public record Supplement(List<String> requiredTechnologies, List<String> installedMaterialsAnyOf,
                             Map<String, Double> basketKg) {
        public Supplement {
            requiredTechnologies = List.copyOf(requiredTechnologies);
            installedMaterialsAnyOf = List.copyOf(installedMaterialsAnyOf);
            basketKg = Map.copyOf(basketKg);
            if (requiredTechnologies.isEmpty() || installedMaterialsAnyOf.isEmpty() || basketKg.isEmpty()
                    || basketKg.values().stream().anyMatch(v -> !Double.isFinite(v) || v <= 0))
                throw new IllegalArgumentException("Invalid conditional municipal basket");
        }
    }
    public record Sector(double materialShare, Map<String, Double> basketKg,
                         List<Supplement> supplements, double serviceMaterialDependence) {
        public Sector(double materialShare, Map<String, Double> basketKg) {
            this(materialShare, basketKg, List.of(), materialShare);
        }
        public Sector(double materialShare, Map<String, Double> basketKg, List<Supplement> supplements) {
            this(materialShare, basketKg, supplements, materialShare);
        }
        public Sector {
            basketKg = Map.copyOf(basketKg);
            supplements = supplements == null ? List.of() : List.copyOf(supplements);
            if (!Double.isFinite(materialShare) || materialShare < 0 || materialShare > 1
                    || !Double.isFinite(serviceMaterialDependence) || serviceMaterialDependence < 0 || serviceMaterialDependence > 1
                    || basketKg.isEmpty() || basketKg.values().stream().anyMatch(v -> !Double.isFinite(v) || v <= 0))
                throw new IllegalArgumentException("Invalid municipal sector material policy");
        }

        public Map<String, Double> basket(GameState state, String empireId, String bodyId) {
            var owner = state.empires().stream().filter(e -> e.id().equals(empireId)).findFirst().orElseThrow();
            var installed = installedMaterials(state, empireId, bodyId);
            return basket(owner.unlockedTechIds(), installed);
        }

        Map<String, Double> basket(Collection<String> unlockedTechnologies, Set<String> installed) {
            var result = new TreeMap<>(basketKg);
            supplements.stream().filter(s -> unlockedTechnologies.containsAll(s.requiredTechnologies())
                    && s.installedMaterialsAnyOf().stream().anyMatch(installed::contains))
                    .forEach(s -> s.basketKg().forEach((id, kg) -> result.merge(id, kg, Double::sum)));
            return Map.copyOf(result);
        }
    }

    /** Reads physical generation bills and captured machinery, never a named factory behavior table. */
    static Set<String> installedMaterials(GameState state, String empireId, String bodyId) {
        var owners = new HashSet<String>(); owners.add(empireId);
        state.corporations().stream().filter(c -> empireId.equals(c.empireId())).forEach(c -> owners.add(c.id()));
        var materials = new HashSet<String>();
        for (var facility : state.industrialFacilities()) {
            if (!bodyId.equals(facility.planetId()) || !owners.contains(facility.ownerEntityId()) || facility.tier() <= 0) continue;
            var installed = DevelopedFactory.installation(facility);
            if (installed == null) continue;
            installed.machinery().forEach(m -> materials.add(m.materialId()));
            var definition = DevelopmentKnowledge.definition(facility.applicationId());
            var generation = definition == null ? null : definition.generation(installed.sophistication());
            var size = generation == null ? null : generation.size(installed.size());
            if (size != null) materials.addAll(size.materialsKg().keySet());
        }
        return Set.copyOf(materials);
    }
    public record Recovery(String materialId, double fraction) {
        public Recovery {
            if (materialId == null || materialId.isBlank() || !Double.isFinite(fraction) || fraction < 0 || fraction > 1)
                throw new IllegalArgumentException("Invalid municipal recovery policy");
        }
    }
    public MunicipalMaterialPolicy {
        sectors = Map.copyOf(sectors); recovery = Map.copyOf(recovery);
        equipmentMaterialIds = Set.copyOf(equipmentMaterialIds);
        if (!Set.of("education", "law", "health", "infrastructure", "militia").containsAll(sectors.keySet()))
            throw new IllegalArgumentException("Unknown public budget sector");
    }
    public double dailyReplacementFraction(String materialId) {
        double annual = equipmentMaterialIds.contains(materialId)
                ? ConstructionMaterialMaintenance.equipmentAnnualReplacementFraction()
                : ConstructionMaterialMaintenance.structuralAnnualReplacementFraction();
        return annual / ConstructionMaterialMaintenance.daysPerYear();
    }
    public static MunicipalMaterialPolicy load() { return Loaded.VALUE; }
    private static final class Loaded {
        static final MunicipalMaterialPolicy VALUE = read();
        private static MunicipalMaterialPolicy read() {
            try (var input = MunicipalMaterialPolicy.class.getResourceAsStream("/municipal_material_policy.json")) {
                if (input == null) throw new IOException("Missing municipal material policy");
                var policy = new ObjectMapper().readValue(input, MunicipalMaterialPolicy.class);
                var materials = new HashSet<String>(); DataModelLoader.loadMaterials().forEach(m -> materials.add(m.id()));
                if (policy.sectors.values().stream().anyMatch(s -> !materials.containsAll(s.basketKg.keySet()))
                        || !materials.containsAll(policy.equipmentMaterialIds)
                        || !materials.containsAll(policy.recovery.keySet())
                        || policy.recovery.values().stream().anyMatch(r -> !materials.contains(r.materialId)))
                    throw new IllegalArgumentException("Unknown municipal material");
                var technologies = new HashSet<String>();
                DataModelLoader.loadTechnologies().forEach(t -> {
                    technologies.add(t.id()); t.applications().forEach(a -> technologies.add(a.id()));
                });
                if (policy.sectors.values().stream().flatMap(s -> s.supplements.stream()).anyMatch(s ->
                        !materials.containsAll(s.basketKg.keySet()) || !materials.containsAll(s.installedMaterialsAnyOf)
                        || !technologies.containsAll(s.requiredTechnologies)))
                    throw new IllegalArgumentException("Unknown conditional municipal requirement");
                return policy;
            } catch (IOException failure) { throw new UncheckedIOException(failure); }
        }
    }
}
