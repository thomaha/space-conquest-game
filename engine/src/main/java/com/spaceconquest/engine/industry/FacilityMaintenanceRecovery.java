package com.spaceconquest.engine.industry;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/** Material recovered when funded maintenance replaces worn installed equipment and construction materials. */
public final class FacilityMaintenanceRecovery {
    private FacilityMaintenanceRecovery() {}

    public static Map<String, Double> recoveredKg(FactoryInstallation installation,
                                                   Map<String, Double> dailyReplacementKg,
                                                   Map<String, Double> coverageByMaterial,
                                                   double fundedShare) {
        if (installation == null || dailyReplacementKg == null || dailyReplacementKg.isEmpty()) return Map.of();
        double safeFunding = Double.isFinite(fundedShare) ? Math.clamp(fundedShare, 0, 1) : 0;
        if (safeFunding == 0) return Map.of();
        Map<String, Double> materialMass = new HashMap<>();
        Map<String, Map<String, Double>> recoveredMass = new HashMap<>();
        installation.embodiedMaterialsKg().forEach((material, kg) -> addMaterialProfile(material, kg,
                installation.constructionRecoveryOutputsKgPerInputKg().get(material), materialMass, recoveredMass));
        installation.machinery().forEach(machine -> addMaterialProfile(machine.materialId(), machine.kg(),
                machine.recoveryOutputsKgPerInputKg(), materialMass, recoveredMass));
        if (installation.embodiedMaterialsKg().isEmpty() && installation.machinery().isEmpty())
            installation.installedMaterialSourcesKg().forEach((material, kg) -> addMaterialProfile(material, kg,
                    installation.constructionRecoveryOutputsKgPerInputKg().get(material), materialMass, recoveredMass));

        Map<String, Map<String, Double>> rates = new HashMap<>();
        recoveredMass.forEach((material, outputs) -> {
            double inputMass = materialMass.getOrDefault(material, 0.0);
            if (inputMass <= 0) return;
            outputs.forEach((output, kg) -> rates.computeIfAbsent(material, ignored -> new HashMap<>())
                    .put(output, kg / inputMass));
        });
        var recovered = new TreeMap<String, Double>();
        dailyReplacementKg.forEach((material, replacementKg) -> {
            if (replacementKg == null || !Double.isFinite(replacementKg) || replacementKg <= 0) return;
            double covered = coverageByMaterial == null ? 1.0
                    : coverageByMaterial.getOrDefault(material, 0.0);
            if (!Double.isFinite(covered) || covered <= 0) return;
            double retiredKg = replacementKg * Math.clamp(covered, 0, 1) * safeFunding;
            rates.getOrDefault(material, Map.of()).forEach((output, kgPerInputKg) ->
                    recovered.merge(output, retiredKg * kgPerInputKg, Double::sum));
        });
        return com.spaceconquest.engine.PhysicalUnitRounding.kilograms(recovered);
    }

    private static void addMaterialProfile(String material, double kg, Map<String, Double> outputsKgPerInputKg,
                                           Map<String, Double> materialMass,
                                           Map<String, Map<String, Double>> recoveredMass) {
        if (material == null || !Double.isFinite(kg) || kg <= 0) return;
        materialMass.merge(material, kg, Double::sum);
        if (outputsKgPerInputKg == null) return;
        outputsKgPerInputKg.forEach((output, rate) -> {
            if (output != null && rate != null && Double.isFinite(rate) && rate > 0)
                recoveredMass.computeIfAbsent(material, ignored -> new HashMap<>())
                        .merge(output, kg * rate, Double::sum);
        });
    }
}
