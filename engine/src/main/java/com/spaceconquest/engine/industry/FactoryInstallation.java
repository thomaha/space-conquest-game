package com.spaceconquest.engine.industry;

import java.util.*;

/** Captured sophistication, independent capacity and physical machinery retained at the facility. */
public record FactoryInstallation(int sophistication, int size, List<Machine> machinery, List<Machine> retiredMachinery,
                                  Map<String, Double> embodiedMaterialsKg,
                                  Map<String, Map<String, Double>> constructionRecoveryOutputsKgPerInputKg,
                                  Map<String, Double> constructionRecoveryResidualKgPerInputKg,
                                  Map<String, Map<Integer, Double>> installedMaterialGradeMassKg,
                                  Map<String, Double> installedMaterialSourcesKg,
                                  List<FactoryConstructionMaterialReceipt> constructionMaterialReceipts) {
    public record Machine(String materialId, String type, int level, double kg, java.util.Map<String, Double> recoveryOutputsKgPerInputKg) {
        public Machine(String materialId, String type, int level, double kg) {
            this(materialId, type, level, kg, java.util.Map.of());
        }
        public Machine {
            recoveryOutputsKgPerInputKg = recoveryOutputsKgPerInputKg == null ? java.util.Map.of() : java.util.Map.copyOf(recoveryOutputsKgPerInputKg);
            if (materialId == null || materialId.isBlank() || type == null || type.isBlank() || level < 0 || !Double.isFinite(kg) || kg <= 0)
                throw new IllegalArgumentException("Invalid installed machine receipt");
            if (recoveryOutputsKgPerInputKg.entrySet().stream().anyMatch(e -> e.getKey().isBlank()
                    || !Double.isFinite(e.getValue()) || e.getValue() <= 0))
                throw new IllegalArgumentException("Invalid installed machine recovery receipt");
        }
    }
    public FactoryInstallation(int sophistication, int size, List<Machine> machinery, List<Machine> retiredMachinery) {
        this(sophistication, size, machinery, retiredMachinery, Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), List.of());
    }
    public FactoryInstallation(int sophistication, int size, List<Machine> machinery, List<Machine> retiredMachinery,
                               Map<String, Double> embodiedMaterialsKg,
                               Map<String, Map<String, Double>> constructionRecoveryOutputsKgPerInputKg) {
        this(sophistication, size, machinery, retiredMachinery, embodiedMaterialsKg,
                constructionRecoveryOutputsKgPerInputKg, Map.of(), Map.of(), Map.of(), List.of());
    }
    public FactoryInstallation(int sophistication, int size, List<Machine> machinery, List<Machine> retiredMachinery,
                               Map<String, Double> embodiedMaterialsKg,
                               Map<String, Map<String, Double>> constructionRecoveryOutputsKgPerInputKg,
                               Map<String, Double> constructionRecoveryResidualKgPerInputKg) {
        this(sophistication, size, machinery, retiredMachinery, embodiedMaterialsKg,
                constructionRecoveryOutputsKgPerInputKg, constructionRecoveryResidualKgPerInputKg, Map.of(), Map.of(), List.of());
    }
    public FactoryInstallation(int sophistication, int size, List<Machine> machinery, List<Machine> retiredMachinery,
                               Map<String, Double> embodiedMaterialsKg,
                               Map<String, Map<String, Double>> constructionRecoveryOutputsKgPerInputKg,
                               Map<String, Double> constructionRecoveryResidualKgPerInputKg,
                               Map<String, Map<Integer, Double>> installedMaterialGradeMassKg) {
        this(sophistication, size, machinery, retiredMachinery, embodiedMaterialsKg,
                constructionRecoveryOutputsKgPerInputKg, constructionRecoveryResidualKgPerInputKg,
                installedMaterialGradeMassKg, Map.of(), List.of());
    }
    public FactoryInstallation(int sophistication, int size, List<Machine> machinery, List<Machine> retiredMachinery,
                               Map<String, Double> embodiedMaterialsKg,
                               Map<String, Map<String, Double>> constructionRecoveryOutputsKgPerInputKg,
                               Map<String, Double> constructionRecoveryResidualKgPerInputKg,
                               Map<String, Map<Integer, Double>> installedMaterialGradeMassKg,
                               Map<String, Double> installedMaterialSourcesKg) {
        this(sophistication, size, machinery, retiredMachinery, embodiedMaterialsKg,
                constructionRecoveryOutputsKgPerInputKg, constructionRecoveryResidualKgPerInputKg,
                installedMaterialGradeMassKg, installedMaterialSourcesKg, List.of());
    }
    public FactoryInstallation {
        machinery = List.copyOf(machinery); retiredMachinery = List.copyOf(retiredMachinery);
        embodiedMaterialsKg = embodiedMaterialsKg == null ? Map.of() : Map.copyOf(embodiedMaterialsKg);
        var recovery = new java.util.HashMap<String, Map<String, Double>>();
        if (constructionRecoveryOutputsKgPerInputKg != null) constructionRecoveryOutputsKgPerInputKg.forEach(
                (source, outputs) -> recovery.put(source, Map.copyOf(outputs)));
        constructionRecoveryOutputsKgPerInputKg = Map.copyOf(recovery);
        constructionRecoveryResidualKgPerInputKg = constructionRecoveryResidualKgPerInputKg == null
                ? Map.of() : Map.copyOf(constructionRecoveryResidualKgPerInputKg);
        var grades = new HashMap<String, Map<Integer, Double>>();
        if (installedMaterialGradeMassKg != null) installedMaterialGradeMassKg.forEach((family, amounts) ->
                grades.put(family, Map.copyOf(amounts)));
        installedMaterialGradeMassKg = Map.copyOf(grades);
        installedMaterialSourcesKg = installedMaterialSourcesKg == null ? Map.of() : Map.copyOf(installedMaterialSourcesKg);
        constructionMaterialReceipts = constructionMaterialReceipts == null ? List.of() : List.copyOf(constructionMaterialReceipts);
        if (embodiedMaterialsKg.entrySet().stream().anyMatch(e -> e.getKey().isBlank() || !Double.isFinite(e.getValue()) || e.getValue() <= 0))
            throw new IllegalArgumentException("Invalid embodied factory construction receipt");
        if (constructionRecoveryResidualKgPerInputKg.entrySet().stream().anyMatch(e -> e.getKey().isBlank()
                || !Double.isFinite(e.getValue()) || e.getValue() < 0 || e.getValue() > 1))
            throw new IllegalArgumentException("Invalid construction residue receipt");
        if (installedMaterialGradeMassKg.entrySet().stream().anyMatch(entry -> entry.getKey().isBlank()
                || entry.getValue().entrySet().stream().anyMatch(grade -> grade.getKey() < 0
                || !Double.isFinite(grade.getValue()) || grade.getValue() <= 0)))
            throw new IllegalArgumentException("Invalid installed material grade receipt");
        if (installedMaterialSourcesKg.entrySet().stream().anyMatch(entry -> entry.getKey().isBlank()
                || !Double.isFinite(entry.getValue()) || entry.getValue() <= 0))
            throw new IllegalArgumentException("Invalid installed material source receipt");
        if (sophistication < 0 || size < 1 || size > FactorySizing.MAX_SIZE) throw new IllegalArgumentException("Invalid factory installation");
    }

    public FactoryInstallation withInstalledMaterialSources(Map<String, Double> sourcesKg) {
        var updated = new HashMap<String, Map<Integer, Double>>(installedMaterialGradeMassKg);
        MaterialGradeReceipt.byFamilyAndGrade(sourcesKg).forEach((family, amounts) -> {
            var familyAmounts = new HashMap<Integer, Double>(updated.getOrDefault(family, Map.of()));
            amounts.forEach((grade, kg) -> familyAmounts.merge(grade, kg, Double::sum));
            updated.put(family, Map.copyOf(familyAmounts));
        });
        var sources = new HashMap<String, Double>(installedMaterialSourcesKg);
        if (sourcesKg != null) sourcesKg.forEach((id, kg) -> sources.merge(id, kg, Double::sum));
        return new FactoryInstallation(sophistication, size, machinery, retiredMachinery, embodiedMaterialsKg,
                constructionRecoveryOutputsKgPerInputKg, constructionRecoveryResidualKgPerInputKg, updated, sources,
                constructionMaterialReceipts);
    }

    public FactoryInstallation withoutInstalledMaterialSources(Map<String, Double> sourcesKg) {
        var sources = new HashMap<>(installedMaterialSourcesKg);
        if (sourcesKg != null) sourcesKg.forEach((id, kg) -> sources.computeIfPresent(id, (key, amount) -> {
            double remaining = amount - kg;
            return remaining <= 1e-6 ? null : remaining;
        }));
        var grades = new HashMap<String, Map<Integer, Double>>();
        installedMaterialGradeMassKg.forEach((family, amounts) -> grades.put(family, new HashMap<>(amounts)));
        MaterialGradeReceipt.byFamilyAndGrade(sourcesKg).forEach((family, amounts) -> {
            var familyGrades = grades.get(family);
            if (familyGrades == null) return;
            amounts.forEach((grade, kg) -> familyGrades.computeIfPresent(grade, (key, amount) -> {
                double remaining = amount - kg;
                return remaining <= 1e-6 ? null : remaining;
            }));
            if (familyGrades.isEmpty()) grades.remove(family);
        });
        return new FactoryInstallation(sophistication, size, machinery, retiredMachinery, embodiedMaterialsKg,
                constructionRecoveryOutputsKgPerInputKg, constructionRecoveryResidualKgPerInputKg,
                grades, sources, constructionMaterialReceipts);
    }

    public FactoryInstallation withConstructionMaterialReceipts(List<FactoryConstructionMaterialReceipt> receipts) {
        var combined = new ArrayList<>(constructionMaterialReceipts);
        if (receipts != null) combined.addAll(receipts);
        return new FactoryInstallation(sophistication, size, machinery, retiredMachinery, embodiedMaterialsKg,
                constructionRecoveryOutputsKgPerInputKg, constructionRecoveryResidualKgPerInputKg,
                installedMaterialGradeMassKg, installedMaterialSourcesKg, combined);
    }
}
