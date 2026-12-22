package com.spaceconquest.engine.market;

import com.spaceconquest.engine.Material;
import com.spaceconquest.engine.industry.MaterialGradePolicy;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Routes minimum-grade demand to eligible grades that local factories can actually supply. */
public final class MarketGradeDemandPolicy {
    private MarketGradeDemandPolicy() {}

    public static Map<String, Double> routeToLocalProductionGrades(Map<String, Double> demandKgPerDay,
                                                                    Set<String> locallyProducedMaterialIds,
                                                                    Collection<Material> materials) {
        if (demandKgPerDay == null || demandKgPerDay.isEmpty() || locallyProducedMaterialIds == null
                || locallyProducedMaterialIds.isEmpty()) return demandKgPerDay == null ? Map.of() : Map.copyOf(demandKgPerDay);
        Map<String, Material> byId = new HashMap<>();
        materials.forEach(material -> byId.put(material.id(), material));
        var routed = new HashMap<String, Double>();
        demandKgPerDay.forEach((requiredId, amount) -> {
            Material required = byId.get(requiredId);
            if (required == null || required.gradeFamily() == null || amount == null || amount <= 0) {
                if (amount != null) routed.merge(requiredId, amount, Double::sum);
                return;
            }
            routed.merge(localProductionMaterialId(required, byId, locallyProducedMaterialIds), amount, Double::sum);
        });
        return Map.copyOf(routed);
    }

    /** Routes stock targets to local grades while preserving one target per substitute grade family. */
    public static Map<String, Double> routeStockpileTargetsToLocalProductionGrades(
            Map<String, Double> targetKgByMaterial, Set<String> locallyProducedMaterialIds,
            Collection<Material> materials) {
        Map<String, Material> byId = new HashMap<>();
        materials.forEach(material -> byId.put(material.id(), material));
        var routed = new HashMap<String, Double>();
        targetKgByMaterial.forEach((requiredId, target) -> {
            Material required = byId.get(requiredId);
            String localGrade = required == null || required.gradeFamily() == null
                    ? requiredId : localProductionMaterialId(required, byId, locallyProducedMaterialIds);
            routed.merge(localGrade, target, Math::max);
        });
        return Map.copyOf(routed);
    }

    private static String localProductionMaterialId(Material required, Map<String, Material> byId,
                                                    Set<String> locallyProducedMaterialIds) {
        return locallyProducedMaterialIds.stream().map(byId::get)
                .filter(candidate -> candidate != null && required.gradeFamily().equals(candidate.gradeFamily())
                        && candidate.grade() >= required.grade())
                .min(Comparator.comparingInt(Material::grade).thenComparing(Material::id))
                .map(Material::id).orElse(required.id());
    }
}
