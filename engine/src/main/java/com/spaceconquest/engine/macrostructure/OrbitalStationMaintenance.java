package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.industry.ConstructionMaterialCatalog;
import com.spaceconquest.engine.ship.ShipyardTechnology;

import java.util.HashMap;
import java.util.Map;

/** Supplies the station's annual construction-material replacement flow from its local cargo. */
public final class OrbitalStationMaintenance {
    private OrbitalStationMaintenance() {}

    public static Map<String, Double> dailyMaterialRequirements(OrbitalStation station) {
        if (station == null) return Map.of();
        var installed = new HashMap<>(station.constructionMaterialSourcesKg());
        if (installed.isEmpty()) installed.putAll(ConstructionMaterialCatalog.orbitalStation(
                station.armorMaterialId(), station.totalSlots()));
        for (var module : station.modules()) {
            Map<String, Double> materials = module.installedMaterialSourcesKg();
            if (materials.isEmpty()) materials = moduleConstructionMaterials(module);
            materials.forEach((material, kg) -> installed.merge(material, kg, Double::sum));
        }
        return com.spaceconquest.engine.industry.ConstructionMaterialMaintenance
                .dailyReplacementRequirements(installed);
    }

    private static Map<String, Double> moduleConstructionMaterials(StationModule module) {
        var templates = ShipyardTechnology.allStationModuleTemplates().values();
        var template = templates.stream().filter(candidate -> candidate.module().id().equals(module.id()))
                .findFirst().orElseGet(() -> templates.stream()
                        .filter(candidate -> candidate.module().type().equals(module.type())
                                && candidate.module().slotSize() == module.slotSize())
                        .findFirst().orElse(null));
        if (template == null) return ConstructionMaterialCatalog.stationModule(module.dryMassKg());
        double scale = module.dryMassKg() / template.module().dryMassKg();
        return template.constructionMaterialsKg().entrySet().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                Map.Entry::getKey, entry -> entry.getValue() * scale));
    }

    public static OrbitalStation consumeAvailableMaterials(OrbitalStation station) {
        if (station == null) return null;
        var remaining = com.spaceconquest.engine.industry.ConstructionMaterialMaintenance.consumeAvailable(
                station.storedCargoKg(), dailyMaterialRequirements(station));
        return remaining.equals(station.storedCargoKg()) ? station : station.withCargo(remaining);
    }
}
