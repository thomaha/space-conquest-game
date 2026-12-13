package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.technology.ApplicationProduction;
import java.util.*;

/** Optional application-owned fuel compatibility captured when a blueprint is created or refitted. */
public record ShipFuelCapability(String powerFuelId, ShipPowerProfile.Fuel electricalFuel,
        List<String> compatibleModules, Map<String, PropulsionCatalog.ReactorFuel> driveFeeds) {
    public ShipFuelCapability {
        compatibleModules = List.copyOf(compatibleModules); driveFeeds = Map.copyOf(driveFeeds);
        if (powerFuelId == null || powerFuelId.isBlank() || electricalFuel == null || compatibleModules.isEmpty()
                || !compatibleModules.containsAll(driveFeeds.keySet()) || driveFeeds.values().stream().anyMatch(f ->
                !f.materialId().equals(electricalFuel.materialId()) || !Double.isFinite(f.exhaustMultiplier()) || f.exhaustMultiplier() <= 0
                || !Double.isFinite(f.kgPerPropellantKg()) || f.kgPerPropellantKg() < 0))
            throw new IllegalArgumentException("Invalid researched ship fuel capability");
    }
    public static List<ShipFuelCapability> all() { return Loaded.APPLICATIONS.values().stream().map(TechnicalApplication::shipFuelCapability).toList(); }
    public static List<ShipFuelCapability> capture(List<ShipModule> modules, Empire owner) {
        if (owner == null) return List.of();
        return Loaded.APPLICATIONS.values().stream().filter(a -> ApplicationProduction.canOptimize(owner, a.id(), Loaded.CATALOG))
                .map(TechnicalApplication::shipFuelCapability)
                .filter(c -> modules.stream().anyMatch(m -> c.compatibleModules().contains(m.id()))).toList();
    }
    public static List<ShipFuelCapability> capture(GameState state, String ownerId, List<ShipModule> modules) {
        var ownerType = ApplicationProduction.researchOwnerType(state, ownerId);
        return Loaded.APPLICATIONS.values().stream().filter(application -> ApplicationProduction.canResearch(
                        state, ownerId, ownerType, application.id(), true, Loaded.CATALOG))
                .map(TechnicalApplication::shipFuelCapability)
                .filter(capability -> modules.stream().anyMatch(module -> capability.compatibleModules().contains(module.id())))
                .toList();
    }
    private static final class Loaded {
        static final List<Technology> CATALOG = read();
        static final Map<String, TechnicalApplication> APPLICATIONS = applications();
        private static List<Technology> read() {
            try { return DataModelLoader.loadTechnologies(); }
            catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
        }
        private static Map<String, TechnicalApplication> applications() {
            var result = new TreeMap<String, TechnicalApplication>(); var fuelIds = new HashSet<String>();
            CATALOG.forEach(t -> t.applications().stream().filter(a -> a.shipFuelCapability() != null).forEach(a -> {
                if (!fuelIds.add(a.shipFuelCapability().powerFuelId())) throw new IllegalArgumentException("Duplicate researched fuel ID");
                result.put(a.id(), a);
            }));
            return Map.copyOf(result);
        }
    }
}
