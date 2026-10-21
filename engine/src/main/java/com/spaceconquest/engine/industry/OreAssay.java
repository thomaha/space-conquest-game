package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.TreeMap;

/** Immutable elemental mass percentages, independent of extraction difficulty or location. */
public record OreAssay(Map<String, Double> massPercent) {
    public OreAssay {
        if (massPercent == null || massPercent.isEmpty() || massPercent.entrySet().stream().anyMatch(e ->
                e.getKey() == null || e.getKey().isBlank() || e.getValue() == null
                        || !Double.isFinite(e.getValue()) || e.getValue() <= 0 || e.getValue() > 100))
            throw new IllegalArgumentException("Invalid ore assay");
        double total = massPercent.values().stream().mapToDouble(Double::doubleValue).sum();
        if (!Double.isFinite(total) || Math.abs(total - 100) > 1e-7)
            throw new IllegalArgumentException("Ore assay must account for 100% of its mass");
        massPercent = Map.copyOf(massPercent);
    }

    public static OreAssay standard(String materialId) {
        try {
            var material = DataModelLoader.loadMaterials().stream().filter(m -> m.id().equals(materialId))
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown ore material: " + materialId));
            return new OreAssay(material.composition());
        } catch (IOException failure) { throw new UncheckedIOException(failure); }
    }

    public double fraction(String element) { return massPercent.getOrDefault(element, 0.0) / 100; }

    public Map<String, Double> elementsKg(double massKg) {
        requireMass(massKg);
        var result = new TreeMap<String, Double>();
        massPercent.forEach((element, percent) -> result.put(element, massKg * (percent / 100)));
        return Map.copyOf(result);
    }

    /** Mixing changes grade by actual mass, never by averaging deposit percentages. */
    public OreAssay blend(double ownKg, OreAssay other, double otherKg) {
        requireMass(ownKg); requireMass(otherKg);
        double total = ownKg + otherKg;
        if (other == null || !Double.isFinite(total) || total <= 0)
            throw new IllegalArgumentException("Cannot assay an empty or invalid blend");
        var percentages = new TreeMap<String, Double>();
        massPercent.forEach((element, percent) -> { if (ownKg > 0) percentages.put(element, percent * (ownKg / total)); });
        other.massPercent.forEach((element, percent) -> {
            if (otherKg > 0) percentages.merge(element, percent * (otherKg / total), Double::sum);
        });
        // A convex blend cannot exceed 100%; roundoff can put a pure element just above that bound.
        percentages.replaceAll((element, percent) -> Math.min(100, percent));
        return new OreAssay(percentages);
    }

    public boolean sameComposition(OreAssay other) {
        return other != null && massPercent.keySet().equals(other.massPercent.keySet())
                && massPercent.entrySet().stream().allMatch(e -> Math.abs(e.getValue() - other.massPercent.get(e.getKey())) < 1e-7);
    }

    private static void requireMass(double kg) {
        if (!Double.isFinite(kg) || kg < 0) throw new IllegalArgumentException("Invalid ore mass");
    }
}
