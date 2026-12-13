package com.spaceconquest.engine.combat;

import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.LocalSiteGeometry;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.PhysicalUnitRounding;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Persistent wreck cloud left by a destroyed ship or orbital station. */
public record SpaceDebrisField(String id, String ownerEntityId, String sourceDesignId, String systemId,
                               String siteKind, String siteEntityId, double debrisMassKg,
                               Map<String, Double> recoverableMaterialsKg, List<String> foreignApplicationIds,
                               double destructionSeverity, double hazardMassKg, LocalSiteGeometry.Point origin,
                               OreInventory recoverableOreInventory) {
    public SpaceDebrisField(String id, String ownerEntityId, String sourceDesignId, String systemId,
                            String siteKind, String siteEntityId, double debrisMassKg,
                            Map<String, Double> recoverableMaterialsKg, List<String> foreignApplicationIds,
                            double destructionSeverity, double hazardMassKg) {
        this(id, ownerEntityId, sourceDesignId, systemId, siteKind, siteEntityId, debrisMassKg,
                recoverableMaterialsKg, foreignApplicationIds, destructionSeverity, hazardMassKg, null, null);
    }

    public SpaceDebrisField(String id, String ownerEntityId, String sourceDesignId, String systemId,
                            String siteKind, String siteEntityId, double debrisMassKg,
                            Map<String, Double> recoverableMaterialsKg, List<String> foreignApplicationIds,
                            double destructionSeverity, double hazardMassKg, LocalSiteGeometry.Point origin) {
        this(id, ownerEntityId, sourceDesignId, systemId, siteKind, siteEntityId, debrisMassKg,
                recoverableMaterialsKg, foreignApplicationIds, destructionSeverity, hazardMassKg, origin, null);
    }

    public SpaceDebrisField {
        debrisMassKg = PhysicalUnitRounding.kilograms(debrisMassKg);
        hazardMassKg = PhysicalUnitRounding.kilograms(hazardMassKg);
        if (id == null || id.isBlank() || systemId == null || systemId.isBlank()
                || !Double.isFinite(debrisMassKg) || debrisMassKg < 0
                || !Double.isFinite(destructionSeverity) || destructionSeverity < 0 || destructionSeverity > 1
                || !Double.isFinite(hazardMassKg) || hazardMassKg < 0) {
            throw new IllegalArgumentException("Invalid space debris field");
        }
        ownerEntityId = ownerEntityId == null ? "" : ownerEntityId;
        sourceDesignId = sourceDesignId == null ? "" : sourceDesignId;
        siteKind = siteKind == null ? "" : siteKind;
        siteEntityId = siteEntityId == null ? "" : siteEntityId;
        recoverableMaterialsKg = PhysicalUnitRounding.kilograms(recoverableMaterialsKg);
        foreignApplicationIds = foreignApplicationIds == null ? List.of() : foreignApplicationIds.stream().distinct().toList();
        recoverableOreInventory = recoverableOreInventory == null ? OreInventory.empty() : recoverableOreInventory;
        if (recoverableMaterialsKg.entrySet().stream().anyMatch(e -> e.getKey() == null || e.getKey().isBlank()
                || e.getValue() == null || !Double.isFinite(e.getValue()) || e.getValue() < 0))
            throw new IllegalArgumentException("Invalid recoverable debris material");
        for (var lot : recoverableOreInventory.lots())
            if (lot.massKg() > recoverableMaterialsKg.getOrDefault(lot.materialId(), 0.0) + 1e-6)
                throw new IllegalArgumentException("Assayed debris exceeds its recoverable bulk material");
    }

    public static SpaceDebrisField fromDestroyedShip(ShipInstance ship, ShipDesign design,
                                                       String systemId, String siteKind, String siteEntityId) {
        if (ship == null || design == null) return null;
        double severity = destructionSeverity(ship, design);
        return fromDestroyedShip(ship, design, systemId, siteKind, siteEntityId, severity);
    }

    public static SpaceDebrisField fromDestroyedShip(ShipInstance ship, ShipDesign design, String systemId,
            String siteKind, String siteEntityId, double severity) {
        return fromDestroyedShip(ship, design, systemId, siteKind, siteEntityId, severity, null);
    }

    public static SpaceDebrisField fromDestroyedShip(ShipInstance ship, ShipDesign design, String systemId,
            String siteKind, String siteEntityId, double severity, LocalSiteGeometry.Point origin) {
        return fromDestroyedShip(ship, design, systemId, siteKind, siteEntityId, severity, origin, Map.of());
    }

    public static SpaceDebrisField fromDestroyedShip(ShipInstance ship, ShipDesign design, String systemId,
            String siteKind, String siteEntityId, double severity, LocalSiteGeometry.Point origin,
            Map<String, Double> actualMaterialsKg) {
        return fromDestroyedShip(ship, design, systemId, siteKind, siteEntityId, severity, origin,
                actualMaterialsKg, null);
    }

    public static SpaceDebrisField fromDestroyedShip(ShipInstance ship, ShipDesign design, String systemId,
            String siteKind, String siteEntityId, double severity, LocalSiteGeometry.Point origin,
            Map<String, Double> actualMaterialsKg,
            com.spaceconquest.engine.ship.ShipyardMaterialReceipt materialReceipt) {
        if (ship == null || design == null) return null;
        Map<String, Double> materials = actualMaterialsKg != null && !actualMaterialsKg.isEmpty()
                ? actualMaterialsKg : design.assembly() == null
                ? fallbackMaterials(design) : design.assembly().total().materialsKg();
        materials = new HashMap<>(materials);
        merge(materials, ship.storedCargoKg());
        merge(materials, ship.supplyState().materialsKg());
        merge(materials, com.spaceconquest.engine.ship.ShipPowerProcessor.reserves(ship).generatorMaterialsKg());
        var drive = com.spaceconquest.engine.ship.PropulsionCatalog.mainDrive(design.equippedModuleIds());
        if (drive != null) merge(materials, drive.propellantMaterials(ship.currentFuelKg()));
        var applications = new java.util.ArrayList<String>();
        if (design.assembly() == null) applications.addAll(design.equippedModuleIds().stream()
                .map(com.spaceconquest.engine.ship.ShipApplicationProduction::applicationId)
                .filter(id -> id != null && !id.isBlank()).toList());
        else applications.addAll(design.assembly().installations().stream().map(item -> item.applicationId())
                .filter(id -> id != null && !id.isBlank()).toList());
        if (design.hullFrame() != null && design.hullFrame().applicationId() != null
                && !design.hullFrame().applicationId().isBlank()) applications.add(design.hullFrame().applicationId());
        var hullAndArmorMaterials = new java.util.ArrayList<String>();
        if (materialReceipt == null) {
            addMaterialId(hullAndArmorMaterials, design.hullMaterialId());
            addMaterialId(hullAndArmorMaterials, design.armorMaterialId());
            addMaterialId(hullAndArmorMaterials, design.returnProtectionMaterialId());
        } else {
            addMaterialSources(hullAndArmorMaterials, materialReceipt.frameMaterialsKg(), design.hullMaterialId());
            addMaterialSources(hullAndArmorMaterials, materialReceipt.armorMaterialsKg(), design.armorMaterialId());
            addMaterialSources(hullAndArmorMaterials, materialReceipt.returnProtectionMaterialsKg(), design.returnProtectionMaterialId());
        }
        applications.addAll(com.spaceconquest.engine.ship.ShipApplicationProduction
                .applicationsProducingMaterials(hullAndArmorMaterials));
        applications = new java.util.ArrayList<>(applications.stream().distinct().toList());
        double storedMass = ship.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum()
                + ship.supplyState().massKg() + ship.cabinAtmosphereMassKg()
                + ship.generatorFuelMassKg() + ship.currentFuelKg();
        double mass = design.totalDryMassKg() + storedMass;
        double billMass = materials.values().stream().mapToDouble(Double::doubleValue).sum();
        return new SpaceDebrisField("wreck:" + ship.id(), ship.ownerEntityId(), design.id(), systemId,
                siteKind, siteEntityId, mass, scale(materials, 1.0 - Math.clamp(severity, 0, 1)), List.copyOf(applications),
                severity, Math.max(mass, billMass), origin,
                scale(ship.oreInventory(), 1.0 - Math.clamp(severity, 0, 1)));
    }

    public static SpaceDebrisField fromDestroyedStation(OrbitalStation station, String systemId,
                                                         String siteKind, String siteEntityId) {
        return fromDestroyedStation(station, systemId, siteKind, siteEntityId, 0.0);
    }

    public static SpaceDebrisField fromDestroyedStation(OrbitalStation station, String systemId,
            String siteKind, String siteEntityId, double destructionSeverity) {
        return fromDestroyedStation(station, systemId, siteKind, siteEntityId, destructionSeverity, null);
    }

    public static SpaceDebrisField fromDestroyedStation(OrbitalStation station, String systemId,
            String siteKind, String siteEntityId, double destructionSeverity, LocalSiteGeometry.Point origin) {
        if (station == null) return null;
        var materials = new HashMap<String, Double>();
        var applications = new java.util.ArrayList<String>();
        station.storedCargoKg().forEach((id, kg) -> materials.merge(id, kg, Double::sum));
        station.storedFuelKg().forEach((id, kg) -> materials.merge(id, kg, Double::sum));
        station.constructionMaterialSourcesKg().forEach((id, kg) -> materials.merge(id, kg, Double::sum));
        for (var module : station.modules()) {
            Map<String, Double> recoveredStock = module.installedMaterialSourcesKg().isEmpty()
                    ? module.materialInputs() : module.installedMaterialSourcesKg();
            recoveredStock.forEach((id, kg) -> materials.merge(id, kg, Double::sum));
            applications.addAll(module.constructionApplicationIds());
            if (module.productionApplicationId() != null && !module.productionApplicationId().isBlank())
                applications.add(module.productionApplicationId());
            if (module.combatModule() != null) {
                String application = com.spaceconquest.engine.ship.ShipApplicationProduction.applicationId(module.combatModule().id());
                if (application != null) applications.add(application);
            }
        }
        double storedMass = station.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum()
                + station.storedFuelKg().values().stream().mapToDouble(Double::doubleValue).sum();
        double mass = station.modules().stream().mapToDouble(com.spaceconquest.engine.macrostructure.StationModule::dryMassKg).sum()
                + storedMass + station.constructionMaterialSourcesKg().values().stream()
                .mapToDouble(Double::doubleValue).sum();
        String bodyId = station.planetOrbitId() == null ? "" : station.planetOrbitId();
        String wreckKind = bodyId.isBlank() ? "DEEP_SPACE" : "ORBIT";
        String wreckSite = bodyId.isBlank() ? "system_space" : bodyId;
        return new SpaceDebrisField("wreck:station:" + station.id(), station.ownerEntityId(), "station:" + station.id(),
                systemId, wreckKind, wreckSite, mass, scale(materials, 1.0 - Math.clamp(destructionSeverity, 0, 1)),
                applications, Math.clamp(destructionSeverity, 0, 1), mass, origin,
                scale(station.storedOreInventory(), 1.0 - Math.clamp(destructionSeverity, 0, 1)));
    }

    private static double destructionSeverity(ShipInstance ship, ShipDesign design) {
        int modules = Math.max(1, design.equippedModuleIds().size());
        long damagedModules = ship.moduleDamage().damageByMount().keySet().stream()
                .filter(mount -> mount >= 0 && mount < modules).count();
        return Math.clamp((double) damagedModules / modules, 0.0, 1.0);
    }

    private static Map<String, Double> fallbackMaterials(ShipDesign design) {
        var materials = new HashMap<String, Double>();
        design.equippedModuleIds().stream().map(com.spaceconquest.engine.ship.ShipComponentCatalog::module)
                .filter(java.util.Objects::nonNull).forEach(module ->
                        module.materialCostsKg().forEach((id, kg) -> materials.merge(id, kg, Double::sum)));
        double componentMass = design.equippedModuleIds().stream()
                .map(com.spaceconquest.engine.ship.ShipComponentCatalog::module).filter(java.util.Objects::nonNull)
                .mapToDouble(com.spaceconquest.engine.ship.ShipModule::dryMassKg).sum();
        double frameMass = Math.max(0.0, design.totalDryMassKg() - componentMass);
        if (frameMass > 0 && design.hullMaterialId() != null && !design.hullMaterialId().isBlank())
            materials.merge(design.hullMaterialId(), frameMass, Double::sum);
        return Map.copyOf(materials);
    }

    private static void merge(Map<String, Double> target, Map<String, Double> stock) {
        stock.forEach((id, kg) -> target.merge(id, kg, Double::sum));
    }

    private static void addMaterialId(List<String> target, String materialId) {
        if (materialId != null && !materialId.isBlank()) target.add(materialId);
    }

    private static void addMaterialSources(List<String> target, Map<String, Double> sources, String fallback) {
        if (sources.isEmpty()) addMaterialId(target, fallback);
        else target.addAll(sources.keySet());
    }

    private static Map<String, Double> scale(Map<String, Double> source, double fraction) {
        var result = new HashMap<String, Double>();
        source.forEach((id, kg) -> result.put(id, kg * fraction));
        return Map.copyOf(result);
    }

    private static OreInventory scale(OreInventory source, double fraction) {
        return new OreInventory(source.lots().stream().filter(lot -> lot.massKg() * fraction > 1e-9)
                .map(lot -> lot.scale(fraction)).toList());
    }
}
