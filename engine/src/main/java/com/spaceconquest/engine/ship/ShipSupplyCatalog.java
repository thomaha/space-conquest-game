package com.spaceconquest.engine.ship;

import java.util.List;
import java.util.Map;

/** Provisional dedicated supply storage and pump equipment; capacities exclude working fuel tanks. */
public final class ShipSupplyCatalog {
    public static final String LIQUID_TANK = "mod_bulk_liquid_supply_tank";
    public static final String CRYOGENIC_TANK = "mod_bulk_cryogenic_supply_tank";
    public static final String REACTOR_MAGAZINE = "mod_supply_reactor_magazine";
    public static final String TRANSFER_PUMP = "mod_fleet_supply_pump";
    public static final String SERVICE_HOLD = "mod_supply_service_hold";
    public static final List<String> STORAGE_IDS = List.of(LIQUID_TANK, CRYOGENIC_TANK, REACTOR_MAGAZINE);
    private ShipSupplyCatalog() {}

    public static ShipModule module(String id) {
        return ShipApplicationProduction.technologyModule(id);
    }
    public static double capacity(ShipDesign design, String materialId) {
        if (design == null || materialId == null) return 0;
        return design.equippedModuleIds().stream().map(ShipApplicationProduction::technologyModule)
                .filter(java.util.Objects::nonNull).filter(module -> accepts(module, materialId))
                .mapToDouble(ShipSupplyCatalog::storageCapacity).sum();
    }
    public static double totalCapacity(ShipDesign design) {
        if (design == null) return 0;
        return design.equippedModuleIds().stream().map(ShipApplicationProduction::technologyModule)
                .filter(java.util.Objects::nonNull).mapToDouble(ShipSupplyCatalog::storageCapacity).sum();
    }
    public static List<String> materials(ShipDesign design) {
        if (design == null) return List.of();
        return design.equippedModuleIds().stream().map(ShipApplicationProduction::technologyModule)
                .filter(java.util.Objects::nonNull).flatMap(module -> acceptedMaterials(module).stream())
                .distinct().sorted().toList();
    }
    public static boolean fits(ShipDesign design, Map<String, Double> stock) {
        if (design == null || stock == null || stock.entrySet().stream().anyMatch(entry -> entry.getKey() == null
                || entry.getValue() == null || !Double.isFinite(entry.getValue()) || entry.getValue() < 0
                || entry.getValue() > 0 && capacity(design, entry.getKey()) == 0)) return false;
        var modules = storageModules(design);
        return modules.stream().allMatch(module -> stock.entrySet().stream()
                .filter(entry -> accepts(module, entry.getKey())).mapToDouble(Map.Entry::getValue).sum()
                <= design.equippedModuleIds().stream().filter(module.id()::equals).count() * storageCapacity(module));
    }
    public static double transferKgPerHour(ShipDesign design) {
        return design == null ? 0 : design.equippedModuleIds().stream().map(ShipApplicationProduction::technologyModule)
                .filter(java.util.Objects::nonNull).mapToDouble(module -> module.operationalStats()
                        .getOrDefault("supplyTransferKgPerHour", 0.0)).sum();
    }
    public static List<String> tankerModules(String driveId, String powerId) {
        var modules = new java.util.ArrayList<>(ShipComponentCatalog.workbenchModules(driveId, false, powerId));
        modules.remove("mod_cargo_vault");
        modules.add(CRYOGENIC_TANK);
        if ("mod_chemical_rocket".equals(driveId)) modules.add(LIQUID_TANK);
        if (!PropulsionCatalog.reactorFuels(driveId).isEmpty()) {
            modules.add(SERVICE_HOLD);
            modules.add(REACTOR_MAGAZINE);
        }
        modules.add(TRANSFER_PUMP);
        return List.copyOf(modules);
    }

    private static List<ShipModule> storageModules(ShipDesign design) {
        return design.equippedModuleIds().stream().map(ShipApplicationProduction::technologyModule)
                .filter(java.util.Objects::nonNull).filter(module -> storageCapacity(module) > 0).distinct().toList();
    }

    private static double storageCapacity(ShipModule module) {
        return module.operationalStats().getOrDefault("supplyCapacityKg", 0.0);
    }

    private static boolean accepts(ShipModule module, String materialId) {
        return module.operationalStats().getOrDefault("supplyAccepts.any", 0.0) > 0
                || module.operationalStats().getOrDefault("supplyAccepts." + materialId, 0.0) > 0;
    }

    private static List<String> acceptedMaterials(ShipModule module) {
        return module.operationalStats().keySet().stream().filter(key -> key.startsWith("supplyAccepts."))
                .filter(key -> !key.equals("supplyAccepts.any"))
                .map(key -> key.substring("supplyAccepts.".length())).toList();
    }
}
