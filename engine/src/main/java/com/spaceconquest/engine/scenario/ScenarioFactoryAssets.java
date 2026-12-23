package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Material;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import com.spaceconquest.engine.technology.DevelopmentDefinition;
import java.io.*;
import java.util.*;

/** Explicit opening-asset endowment only; construction commands must purchase their actual bills. */
public final class ScenarioFactoryAssets {
    private ScenarioFactoryAssets() {}
    public static IndustrialFacility commission(IndustrialFacility facility) {
        return commission(facility, Map.of(), Map.of());
    }

    /** Commissions an orbital plant from the construction stock actually installed in its module. */
    public static IndustrialFacility commission(IndustrialFacility facility,
            Map<String, Double> moduleSourcesKg, Map<String, Double> moduleShellMaterialsKg) {
        return commission(facility, moduleSourcesKg, moduleShellMaterialsKg, 1, Math.max(1, facility.tier()));
    }

    public static IndustrialFacility commission(IndustrialFacility facility,
            Map<String, Double> moduleSourcesKg, Map<String, Double> moduleShellMaterialsKg,
            int sophistication, int size) {
        var definition = DevelopmentKnowledge.definition(facility.applicationId());
        if (definition == null || DevelopedFactory.installation(facility) != null) return facility;
        var generation = definition.generation(sophistication);
        if (generation == null || !generation.facility() || generation.size(size) == null)
            throw new IllegalArgumentException("Orbital factory needs a supported researched generation and size");
        var equipment = generation.equipmentTemplate(facility.applicationId());
        var machines = new ArrayList<FactoryInstallation.Machine>();
        var actualSources = moduleSourcesKg == null ? Map.<String, Double>of() : moduleSourcesKg;
        boolean useActualSources = !actualSources.isEmpty();
        var remainingSources = new HashMap<>(actualSources);
        if (useActualSources && moduleShellMaterialsKg != null && !moduleShellMaterialsKg.isEmpty()) {
            var shellReceipts = FactoryConstructionMaterialReceipt.allocate(moduleShellMaterialsKg,
                    remainingSources, Map.of(), Map.of());
            consumeReceipts(remainingSources, shellReceipts);
        }
        var installedSources = new HashMap<String, Double>();
        var requested = facility.productionEquipment() == null ? equipment : facility.productionEquipment();
        double equipmentPools = requested.effectiveLines() / equipment.effectiveLines();
        try {
            var catalog = DataModelLoader.loadMaterials();
            for (var need : generation.size(size).equipment()) {
                double neededKg = need.quantityKg() * equipmentPools;
                if (useActualSources) {
                    installActualEquipment(need, neededKg, catalog, remainingSources, installedSources, machines);
                } else {
                    var material = catalog.stream().filter(m -> m.equipment() != null && m.equipment().type().equals(need.type())
                            && m.equipment().level() >= need.minimumLevel())
                            .min(Comparator.comparingInt((Material m) -> m.equipment().level()).thenComparing(Material::id)).orElseThrow();
                    machines.add(new FactoryInstallation.Machine(material.id(), need.type(), material.equipment().level(), neededKg,
                            EquipmentRecoveryCatalog.outputsKgPerInputKg(material.id())));
                    installedSources.merge(material.id(), neededKg, Double::sum);
                }
            }
        } catch (IOException failure) { throw new UncheckedIOException(failure); }
        var embodied = new HashMap<String, Double>();
        generation.size(size).materialsKg().forEach((material, kg) -> embodied.put(material, kg * equipmentPools));
        var constructionRecoveryProfiles = EquipmentRecoveryCatalog.constructionRecoveryProfiles(
                generation, MaterialGradePolicy.catalog());
        List<FactoryConstructionMaterialReceipt> materialReceipts;
        if (useActualSources) {
            materialReceipts = FactoryConstructionMaterialReceipt.allocate(embodied, remainingSources,
                    constructionRecoveryProfiles.entrySet().stream().collect(java.util.stream.Collectors.toMap(
                            Map.Entry::getKey, entry -> entry.getValue().outputsKgPerInputKg())),
                    constructionRecoveryProfiles.entrySet().stream().collect(java.util.stream.Collectors.toMap(
                            Map.Entry::getKey, entry -> entry.getValue().residualKgPerInputKg())));
            materialReceipts.forEach(receipt -> installedSources.merge(receipt.sourceMaterialId(), receipt.quantityKg(), Double::sum));
        } else {
            embodied.forEach((id, kg) -> installedSources.merge(id, kg, Double::sum));
            materialReceipts = FactoryConstructionMaterialReceipt.allocate(embodied, embodied,
                    constructionRecoveryProfiles.entrySet().stream().collect(java.util.stream.Collectors.toMap(
                            Map.Entry::getKey, entry -> entry.getValue().outputsKgPerInputKg())),
                    constructionRecoveryProfiles.entrySet().stream().collect(java.util.stream.Collectors.toMap(
                            Map.Entry::getKey, entry -> entry.getValue().residualKgPerInputKg())));
        }
        var recovery = new HashMap<String, Map<String, Double>>();
        var residualRecovery = new HashMap<String, Double>();
        constructionRecoveryProfiles.forEach((id, profile) -> {
            recovery.put(id, profile.outputsKgPerInputKg());
            residualRecovery.put(id, profile.residualKgPerInputKg());
        });
        var installed = new ProductionEquipment(requested.id(), requested.processType(), requested.workUnitsPerDay(),
                requested.referenceOperators(), requested.operatorProfession(), requested.autonomousFraction(), requested.operatorSkill(), requested.parallelLines(),
                new FactoryInstallation(sophistication, size, machines, List.of(), embodied, recovery, residualRecovery,
                        MaterialGradeReceipt.byFamilyAndGrade(installedSources), installedSources,
                        materialReceipts), requested.lineSize(), requested.referenceWorkersByProfession());
        int workers = facility.allocatedWorkers();
        return new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(), facility.ownerEntityId(),
                facility.ownershipType(), facility.tier(), workers, installed.operatorProfession(), false, 0, installed);
    }

    private static void installActualEquipment(DevelopmentDefinition.EquipmentNeed need, double neededKg,
            List<Material> catalog, Map<String, Double> remainingSources, Map<String, Double> installedSources,
            List<FactoryInstallation.Machine> machines) {
        var candidates = catalog.stream().filter(material -> material.equipment() != null
                && need.type().equals(material.equipment().type()) && material.equipment().level() >= need.minimumLevel())
                .sorted(Comparator.comparingInt((Material material) -> material.equipment().level())
                        .thenComparing(Material::id)).toList();
        for (Material material : candidates) {
            double amount = Math.min(neededKg, remainingSources.getOrDefault(material.id(), 0.0));
            if (amount <= 1e-7) continue;
            machines.add(new FactoryInstallation.Machine(material.id(), need.type(), material.equipment().level(), amount,
                    EquipmentRecoveryCatalog.outputsKgPerInputKg(material.id())));
            installedSources.merge(material.id(), amount, Double::sum);
            remainingSources.merge(material.id(), -amount, Double::sum);
            neededKg -= amount;
            if (neededKg <= 1e-7) return;
        }
        throw new IllegalArgumentException("Orbital factory module lacks installed equipment for " + need.type()
                + " by " + neededKg + " kg");
    }

    private static void consumeReceipts(Map<String, Double> sources,
            List<FactoryConstructionMaterialReceipt> receipts) {
        receipts.forEach(receipt -> sources.computeIfPresent(receipt.sourceMaterialId(),
                (id, amount) -> amount - receipt.quantityKg()));
        sources.entrySet().removeIf(entry -> entry.getValue() <= 1e-7);
    }
}
