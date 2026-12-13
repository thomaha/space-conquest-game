package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.PhysicalUnitRounding;

import java.util.*;

/** Captures the recovery route that applied to each installed construction-material batch. */
public record FactoryConstructionMaterialReceipt(String sourceMaterialId, double quantityKg,
        Map<String, Double> recoveryOutputsKgPerInputKg, double residualKgPerInputKg) {
    public FactoryConstructionMaterialReceipt {
        quantityKg = PhysicalUnitRounding.kilograms(quantityKg);
        if (sourceMaterialId == null || sourceMaterialId.isBlank() || !Double.isFinite(quantityKg) || quantityKg <= 0
                || !Double.isFinite(residualKgPerInputKg) || residualKgPerInputKg < 0 || residualKgPerInputKg > 1)
            throw new IllegalArgumentException("Invalid construction-material receipt");
        recoveryOutputsKgPerInputKg = recoveryOutputsKgPerInputKg == null ? Map.of() : Map.copyOf(recoveryOutputsKgPerInputKg);
        if (recoveryOutputsKgPerInputKg.entrySet().stream().anyMatch(entry -> entry.getKey().isBlank()
                || !Double.isFinite(entry.getValue()) || entry.getValue() <= 0))
            throw new IllegalArgumentException("Invalid construction recovery route");
    }

    public static List<FactoryConstructionMaterialReceipt> allocate(Map<String, Double> requirementsKg,
            Map<String, Double> sourceStockKg, Map<String, Map<String, Double>> recoveryOutputs,
            Map<String, Double> recoveryResiduals) {
        var remaining = new HashMap<String, Double>(sourceStockKg == null ? Map.of() : sourceStockKg);
        var catalog = MaterialGradePolicy.catalog();
        var requirements = (requirementsKg == null ? Map.<String, Double>of() : requirementsKg).entrySet().stream()
                .sorted(Comparator.<Map.Entry<String, Double>>comparingInt(entry ->
                        MaterialGradePolicy.minimumGrade(entry.getKey(), catalog)).reversed()
                        .thenComparing(Map.Entry::getKey)).toList();
        var receipts = new ArrayList<FactoryConstructionMaterialReceipt>();
        for (var requirement : requirements) {
            double needed = requirement.getValue();
            for (String sourceId : MaterialGradePolicy.qualifyingMaterialIds(requirement.getKey(), catalog)) {
                double amount = Math.min(needed, remaining.getOrDefault(sourceId, 0.0));
                if (amount <= 1e-7) continue;
                receipts.add(receipt(sourceId, amount, requirement.getKey(), recoveryOutputs, recoveryResiduals));
                remaining.merge(sourceId, -amount, Double::sum);
                needed -= amount;
                if (needed <= 1e-7) break;
            }
            if (needed > 1e-7) throw new IllegalArgumentException(
                    "Construction source receipt is short for " + requirement.getKey() + " by " + needed + " kg");
        }
        return List.copyOf(receipts);
    }

    private static FactoryConstructionMaterialReceipt receipt(String sourceId, double amount, String requirementId,
            Map<String, Map<String, Double>> recoveryOutputs, Map<String, Double> recoveryResiduals) {
        String routeId = recoveryRouteId(sourceId, requirementId, recoveryOutputs, recoveryResiduals);
        return new FactoryConstructionMaterialReceipt(sourceId, amount,
                routeId == null ? Map.of() : recoveryOutputs.get(routeId),
                routeId == null || recoveryResiduals == null ? 0 : recoveryResiduals.getOrDefault(routeId, 0.0));
    }

    private static String recoveryRouteId(String sourceId, String requirementId,
            Map<String, Map<String, Double>> recoveryOutputs, Map<String, Double> recoveryResiduals) {
        if (recoveryOutputs == null || recoveryResiduals == null) return null;
        if (recoveryOutputs.containsKey(sourceId) && recoveryResiduals.containsKey(sourceId)) return sourceId;
        if (!recoveryOutputs.containsKey(requirementId) || !recoveryResiduals.containsKey(requirementId)) return null;
        return sameAssay(sourceId, requirementId) ? requirementId : null;
    }

    private static boolean sameAssay(String firstId, String secondId) {
        var catalog = MaterialGradePolicy.catalog();
        var first = catalog.stream().filter(material -> material.id().equals(firstId)).findFirst().orElse(null);
        var second = catalog.stream().filter(material -> material.id().equals(secondId)).findFirst().orElse(null);
        if (first == null || second == null) return false;
        var elements = new HashSet<>(first.composition().keySet());
        elements.addAll(second.composition().keySet());
        return elements.stream().allMatch(element -> Math.abs(first.composition().getOrDefault(element, 0.0)
                - second.composition().getOrDefault(element, 0.0)) <= 1e-8);
    }
}
