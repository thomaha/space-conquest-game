package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.AsteroidBelt;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Material;
import com.spaceconquest.engine.SolarSystem;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.*;

/** Deterministic discovery of small finite lots within effectively open-ended asteroid belts. */
public final class AsteroidBeltFrontier {
    private static final Set<String> PRECIOUS_ELEMENTS = Set.of("Au", "Ag", "Pt", "Pd", "Ir", "Os", "Rh", "Ru");
    private static final List<Material> MATERIALS = loadMaterials();

    private AsteroidBeltFrontier() {}

    public static AsteroidBelt belt(GameState state, String id) {
        return state.solarSystems().stream().flatMap(system -> system.asteroidBelts().stream())
                .filter(item -> id.equals(item.id())).findFirst().orElse(null);
    }

    public static GeologicalDeposit nextLot(GameState state, String beltId, String ownerId) {
        return nextLot(state, beltId, ownerId, null);
    }

    public static GeologicalDeposit nextLot(GameState state, String beltId, String ownerId, String preferredMaterialId) {
        var belt = belt(state, beltId);
        if (belt == null) return null;
        var choices = naturalResources(belt);
        if (choices.isEmpty()) return null;
        if (preferredMaterialId != null && !choices.contains(preferredMaterialId)) return null;
        int sequence = (int) state.geologicalDeposits().stream().filter(item -> item.id().startsWith(prefix(beltId))).count();
        long hash = Integer.toUnsignedLong((beltId + ":frontier:" + sequence).hashCode());
        var rare = rareNativeMetals();
        boolean preciousFind = !rare.isEmpty() && hash % 100 < 3;
        String material = preferredMaterialId != null ? preferredMaterialId : preciousFind ? rare.get((int) ((hash / 100) % rare.size())).id()
                : choices.get((int) (hash % choices.size()));
        boolean pure = preferredMaterialId == null && preciousFind;
        double size = pure ? 100 + (hash / 997 % 901) : 10_000 + (hash / 997 % 140_001);
        double concentration = pure ? 1 : .65 + (hash / 17 % 71) / 100.0;
        String id = prefix(beltId) + sequence;
        return new GeologicalDeposit(id, beltId, material, size, size, concentration, true, ownerId,
                pure ? OreAssay.standard(material) : null, AsteroidBeltPosition.forDeposit(belt, id));
    }

    public static boolean hasResources(GameState state, AsteroidBelt belt) {
        return !naturalResources(belt).isEmpty();
    }

    public static boolean hasResource(GameState state, AsteroidBelt belt, String materialId) {
        return materialId == null ? hasResources(state, belt) : naturalResources(belt).contains(materialId);
    }

    private static List<String> naturalResources(AsteroidBelt belt) {
        var natural = new HashSet<String>();
        materials().stream().filter(Material::foundInNature).forEach(item -> natural.add(item.id()));
        return belt.resources().stream().filter(natural::contains).distinct().sorted().toList();
    }

    private static List<Material> rareNativeMetals() {
        return materials().stream().filter(Material::foundInNature)
                .filter(item -> item.composition().size() == 1 && PRECIOUS_ELEMENTS.contains(item.composition().keySet().iterator().next()))
                .sorted(Comparator.comparing(Material::id)).toList();
    }

    private static List<Material> materials() {
        return MATERIALS;
    }

    private static List<Material> loadMaterials() {
        try { return List.copyOf(DataModelLoader.loadMaterials()); }
        catch (IOException failure) { throw new UncheckedIOException(failure); }
    }

    private static String prefix(String beltId) { return "belt-lot:" + beltId + ":"; }
}
