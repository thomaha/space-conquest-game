package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.ship.ShipRetirementSalvage;
import java.util.*;

/** Settles captured, application-defined scrap from replaced factory equipment. */
public final class FactoryEquipmentRecovery {
    private FactoryEquipmentRecovery() {}

    public static GameState settleRetiredMachinery(GameState state) {
        GameState current = state;
        for (var listed : state.industrialFacilities()) {
            var facility = current.industrialFacilities().stream().filter(item -> item.id().equals(listed.id())).findFirst().orElse(null);
            if (facility == null || facility.productionEquipment() == null || facility.productionEquipment().installation() == null) continue;
            var installation = facility.productionEquipment().installation();
            var recoverable = installation.retiredMachinery().stream()
                    .filter(machine -> !machine.recoveryOutputsKgPerInputKg().isEmpty()).toList();
            if (recoverable.isEmpty()) continue;
            var outputs = outputMaterials(recoverable);
            var sale = ShipRetirementSalvage.quote(current, facility.ownerEntityId(),
                    facility.planetId(), outputs, OreInventory.empty());
            if (!sale.ready()) continue;
            current = ShipRetirementSalvage.settle(current, facility.ownerEntityId(), sale);
            var retained = new ArrayList<>(installation.retiredMachinery());
            retained.removeAll(recoverable);
            var recoveredSources = new HashMap<String, Double>();
            recoverable.forEach(machine -> recoveredSources.merge(machine.materialId(), machine.kg(), Double::sum));
            var remainingInstallation = installation.withoutInstalledMaterialSources(recoveredSources);
            var updatedInstallation = new FactoryInstallation(installation.sophistication(), installation.size(),
                    installation.machinery(), retained, installation.embodiedMaterialsKg(),
                    installation.constructionRecoveryOutputsKgPerInputKg(),
                    installation.constructionRecoveryResidualKgPerInputKg(),
                    remainingInstallation.installedMaterialGradeMassKg(), remainingInstallation.installedMaterialSourcesKg(),
                    installation.constructionMaterialReceipts());
            var equipment = facility.productionEquipment().withInstallation(updatedInstallation);
            var updatedFacility = new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(),
                    facility.ownerEntityId(), facility.ownershipType(), facility.tier(), facility.allocatedWorkers(),
                    facility.workerProfessionId(), facility.isUndergoingExpansion(), facility.expansionProgress(), equipment);
            current = current.withIndustrialFacilities(current.industrialFacilities().stream()
                    .map(item -> item.id().equals(updatedFacility.id()) ? updatedFacility : item).toList());
        }
        return current;
    }

    private static Map<String, Double> outputMaterials(List<FactoryInstallation.Machine> machines) {
        var outputs = new HashMap<String, Double>();
        for (var machine : machines) machine.recoveryOutputsKgPerInputKg().forEach((id, ratio) ->
                outputs.merge(id, machine.kg() * ratio, Double::sum));
        return Map.copyOf(outputs);
    }
}
