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
            Material supplied = locallyProducedMaterialIds.stream().map(byId::get)
                    .filter(candidate -> candidate != null && required.gradeFamily().equals(candidate.gradeFamily())
                            && candidate.grade() >= required.grade())
                    .min(Comparator.comparingInt(Material::grade).thenComparing(Material::id)).orElse(null);
            routed.merge(supplied == null ? requiredId : supplied.id(), amount, Double::sum);
        });
        return Map.copyOf(routed);
    }
}
