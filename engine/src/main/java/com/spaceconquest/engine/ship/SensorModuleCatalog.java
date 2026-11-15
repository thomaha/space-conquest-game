package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.macrostructure.StationModule;
import java.util.List;
import java.util.Map;

/** Sensor hardware grades. Technology unlocks construction, never retroactive upgrades. */
public final class SensorModuleCatalog {
    public static final String BASIC = "mod_basic_sensors";
    public static final String ADVANCED = "mod_advanced_sensors";
    public static final String CIVILIAN = BASIC;
    public static final String MILITARY = ADVANCED;
    public static final List<String> IDS = java.util.stream.Stream.of("civilian_sensor_arrays", "scanners")
            .flatMap(applicationId -> ShipApplicationProduction.moduleIdsForApplication(applicationId).stream())
            .distinct().sorted().toList();
    private SensorModuleCatalog() {}

    public static ShipModule module(String id) {
        var module = ShipApplicationProduction.technologyModule(id);
        return module != null && module.operationalStats().getOrDefault("sensorRangeKm", 0.0) > 0
                ? module : null;
    }

    public static boolean researched(List<String> modules, List<String> technologies) {
        return modules.stream().allMatch(id -> module(id) == null
                || technologies.containsAll(ShipApplicationProduction.moduleRequiredTechnologies(id)));
    }

    public static ShipSensorProfile profile(ShipDesign design) {
        if (design.sensorProfile() != null) return design.sensorProfile();
        return ShipSensorProfile.capture(design.equippedModuleIds().stream().map(SensorModuleCatalog::module)
                .filter(java.util.Objects::nonNull).toList());
    }

    /** Applies live mount condition without changing the capability captured by the blueprint. */
    public static ShipSensorProfile profile(ShipDesign design, ShipInstance ship) {
        if (design == null || ship == null || ship.currentHullHealth() <= 0
                || !ShipServicePower.funded(ship, ShipServicePower.SENSORS)
                || ship.powerState() != null && ship.powerState().lastUnmetEssentialKwh() > 1e-6)
            return new ShipSensorProfile(0, 0);
        double range = 0, strength = 0, workingRange = 0, workingStrength = 0;
        for (int mount = 0; mount < design.equippedModuleIds().size(); mount++) {
            var module = module(design.equippedModuleIds().get(mount));
            if (module == null) continue;
            double r = module.operationalStats().getOrDefault("sensorRangeKm", 0.0);
            double s = module.operationalStats().getOrDefault("scanStrength", 0.0);
            double condition = ship.moduleDamage().condition(mount);
            range = Math.max(range, r); strength = Math.max(strength, s);
            workingRange = Math.max(workingRange, r * condition);
            workingStrength = Math.max(workingStrength, s * condition);
        }
        var captured = profile(design);
        return new ShipSensorProfile(range > 0 ? captured.rangeKm() * workingRange / range : 0,
                strength > 0 ? captured.scanStrength() * workingStrength / strength : 0);
    }

    public static StationModule stationModule(String id) {
        var module = module(id);
        return module == null ? null : new StationModule(id, module.name(), id, module.slotCost(), module.dryMassKg(),
                module.powerDrawKw(), 0, Map.of(), "technician", 1, true);
    }
}
