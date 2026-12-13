package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import java.util.*;

/** New-game geology is finite and generated before any survey, never as a reward for an empty world. */
public final class GeologicalSurveySeeder {
    private GeologicalSurveySeeder() {}
    public static GameState seed(GameState state) {
        var natural = new HashMap<String, Material>();
        try { DataModelLoader.loadMaterials().stream().filter(Material::foundInNature).forEach(m -> natural.put(m.id(), m)); }
        catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
        var deposits = new ArrayList<>(state.geologicalDeposits());
        var existing = new HashSet<String>(); deposits.forEach(d -> existing.add(d.id()));
        for (var system : state.solarSystems()) for (var planet : system.planets()) {
            add(planet.id(), planet.type(), planet.diameter(), planet.resources(), natural, existing, deposits);
            for (var moon : planet.moons()) add(moon.id(), "moon", moon.diameter(), moon.resources(), natural, existing, deposits);
        }
        return ArtisanalMinorDepositSeeder.seed(state.toBuilder().geologicalDeposits(deposits).build());
    }
    private static void add(String body, String geologyType, double diameter, List<String> resources, Map<String, Material> natural,
                            Set<String> existing, List<GeologicalDeposit> deposits) {
        for (String material : resources.stream().distinct().sorted().toList()) {
            var resource = natural.get(material);
            if (resource == null) continue;
            var policy = PlanetaryGeologyPolicy.load();
            double richness = policy.geologyFactor(geologyType);
            int veinCount = veinCount(body, material, richness);
            for (int vein = 0; vein < veinCount; vein++) {
                String id = depositId(body, material, vein);
                if (!existing.add(id)) continue;
                addDeposit(body, diameter, material, richness, policy.reserveMultiplier(material), resource,
                        id, vein, deposits);
            }
        }
    }

    private static int veinCount(String body, String material, double richness) {
        long hash = Integer.toUnsignedLong((body + ":" + material).hashCode());
        int baseCount = hash % 100 < 10 ? 1 : 2 + (int) ((hash / 100) % 4);
        return Math.clamp((int) Math.round(baseCount * richness), 1, 5);
    }

    private static String depositId(String body, String material, int vein) {
        String base = "hidden:" + body + ":" + material;
        return vein == 0 ? base : base + ":vein:" + vein;
    }

    private static void addDeposit(String body, double diameter, String material, double richness,
                                  double reserveMultiplier, Material resource, String id, int vein,
                                  List<GeologicalDeposit> deposits) {
        long hash = Integer.toUnsignedLong((id + ":" + vein).hashCode());
        double variation = .5 + hash % 1000 / 1000.0;
        // Each finite vein scales with body size and geology while its stable ID sets local variation.
        double reserve = Math.max(100000, Math.pow(Math.clamp(diameter, 1, 100000), 2) * 10 * variation
                * richness * reserveMultiplier);
        var choices = resource.depositAssays();
        var assay = choices.isEmpty() ? OreAssay.standard(material) : choices.get((int) ((hash / 1000) % choices.size()));
        deposits.add(new GeologicalDeposit(id, body, material, reserve, reserve, variation, false, "", assay));
    }
}
