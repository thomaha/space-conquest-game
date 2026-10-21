package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Material;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.io.*;
import java.util.*;

/** Explicit opening-asset endowment only; construction commands must purchase their actual bills. */
public final class ScenarioFactoryAssets {
    private ScenarioFactoryAssets() {}
    public static IndustrialFacility commission(IndustrialFacility facility) {
        var definition = DevelopmentKnowledge.definition(facility.applicationId());
        if (definition == null || DevelopedFactory.installation(facility) != null) return facility;
        var generation = definition.generation(1);
        if (generation == null || !generation.facility()) throw new IllegalArgumentException("Opening factory needs generation one");
        var equipment = facility.productionEquipment() == null ? generation.equipmentTemplate(facility.applicationId()) : facility.productionEquipment();
        int size = Math.max(1, facility.tier());
        double pools = (double) equipment.parallelLines() / generation.equipmentTemplate(facility.applicationId()).parallelLines();
        var machines = new ArrayList<FactoryInstallation.Machine>();
        try {
            var catalog = DataModelLoader.loadMaterials();
            for (var need : generation.size(size).equipment()) {
                var material = catalog.stream().filter(m -> m.equipment() != null && m.equipment().type().equals(need.type())
                        && m.equipment().level() >= need.minimumLevel())
                        .min(Comparator.comparingInt((Material m) -> m.equipment().level()).thenComparing(Material::id)).orElseThrow();
                machines.add(new FactoryInstallation.Machine(material.id(), need.type(), material.equipment().level(), need.quantityKg() * pools,
                        EquipmentRecoveryCatalog.outputsKgPerInputKg(material.id())));
            }
        } catch (IOException failure) { throw new UncheckedIOException(failure); }
        var installed = new ProductionEquipment(equipment.id(), equipment.processType(), equipment.workUnitsPerDay(),
                equipment.referenceOperators(), equipment.operatorProfession(), equipment.autonomousFraction(), equipment.operatorSkill(), equipment.parallelLines(),
                new FactoryInstallation(1, size, machines, List.of()));
        int workers = Math.max(facility.allocatedWorkers(), Math.toIntExact(installed.referenceCrew()));
        return new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(), facility.ownerEntityId(),
                facility.ownershipType(), 1, workers, installed.operatorProfession(), false, 0, installed);
    }
}
