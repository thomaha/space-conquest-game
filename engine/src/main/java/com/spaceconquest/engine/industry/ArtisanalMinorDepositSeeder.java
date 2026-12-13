package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Material;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Seeds small finite surface occurrences that local artisans can discover without industrial surveys. */
public final class ArtisanalMinorDepositSeeder {
    private ArtisanalMinorDepositSeeder() {}

    public static GameState seed(GameState state) {
        var policy = ArtisanalMinorDepositPolicy.load();
        var materials = naturalMaterials();
        validateMaterials(policy, materials);
        var deposits = new ArrayList<>(state.geologicalDeposits());
        Set<String> existing = new HashSet<>();
        deposits.forEach(deposit -> existing.add(deposit.id()));
        for (var system : state.solarSystems()) for (var planet : system.planets()) {
            add(planet.id(), planet.resources(), policy, materials, existing, deposits);
            for (var moon : planet.moons()) add(moon.id(), moon.resources(), policy, materials, existing, deposits);
        }
        return state.toBuilder().geologicalDeposits(deposits).build();
    }

    private static Map<String, Material> naturalMaterials() {
        try {
            Map<String, Material> result = new HashMap<>();
            DataModelLoader.loadMaterials().stream().filter(Material::foundInNature)
                    .forEach(material -> result.put(material.id(), material));
            return result;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    static void validateMaterials(ArtisanalMinorDepositPolicy policy, Map<String, Material> materials) {
        for (String materialId : policy.reserveKgByMaterial().keySet()) {
            if (!materials.containsKey(materialId))
                throw new IllegalStateException("Artisanal minor-deposit policy requires a natural material: "
                        + materialId);
        }
    }

    private static void add(String bodyId, List<String> resources, ArtisanalMinorDepositPolicy policy,
                            Map<String, Material> materials, Set<String> existing,
                            List<GeologicalDeposit> deposits) {
        for (var entry : policy.reserveKgByMaterial().entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            String materialId = entry.getKey();
            Material material = materials.get(materialId);
            if (material == null || !resources.contains(materialId)) continue;
            for (int occurrence = 0; occurrence < policy.occurrencesPerBody(); occurrence++) {
                String id = "artisan-minor:" + bodyId + ":" + materialId + ":" + occurrence;
                if (!existing.add(id)) continue;
                double reserve = entry.getValue() * reserveVariation(bodyId, materialId, occurrence);
                deposits.add(new GeologicalDeposit(id, bodyId, materialId, reserve, reserve, 1,
                        false, "", assay(material, bodyId, materialId), null, true));
            }
        }
    }

    private static double reserveVariation(String bodyId, String materialId, int occurrence) {
        int roll = Math.floorMod((bodyId + ":" + materialId + ":" + occurrence).hashCode(), 501);
        return 0.75 + roll / 1000.0;
    }

    private static OreAssay assay(Material material, String bodyId, String materialId) {
        if (material.depositAssays().isEmpty()) return OreAssay.standard(materialId);
        int index = Math.floorMod((bodyId + ":assay:" + materialId).hashCode(), material.depositAssays().size());
        return material.depositAssays().get(index);
    }
}
