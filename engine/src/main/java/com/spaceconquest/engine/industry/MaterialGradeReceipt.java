package com.spaceconquest.engine.industry;

import java.util.HashMap;
import java.util.Map;

/** Resolves the graded stock actually delivered for a construction bill. */
public final class MaterialGradeReceipt {
    private MaterialGradeReceipt() {}

    public static Map<String, Map<Integer, Double>> byFamilyAndGrade(Map<String, Double> materialKg) {
        var catalog = MaterialGradePolicy.catalog();
        var result = new HashMap<String, Map<Integer, Double>>();
        if (materialKg == null || materialKg.isEmpty()) return Map.of();
        for (var entry : materialKg.entrySet()) {
            var material = catalog.stream().filter(candidate -> candidate.id().equals(entry.getKey()))
                    .findFirst().orElse(null);
            if (material == null || material.gradeFamily() == null || entry.getValue() == null
                    || !Double.isFinite(entry.getValue()) || entry.getValue() <= 0) continue;
            result.computeIfAbsent(material.gradeFamily(), ignored -> new HashMap<>())
                    .merge(material.grade(), entry.getValue(), Double::sum);
        }
        var immutable = new HashMap<String, Map<Integer, Double>>();
        result.forEach((family, grades) -> immutable.put(family, Map.copyOf(grades)));
        return Map.copyOf(immutable);
    }
}
