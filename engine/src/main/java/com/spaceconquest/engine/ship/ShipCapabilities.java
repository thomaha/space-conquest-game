package com.spaceconquest.engine.ship;

import java.util.List;

/** Mission capabilities derived from the modules installed in a ship design. */
public final class ShipCapabilities {
    private ShipCapabilities() { }

    public static double amount(ShipDesign design, String capabilityId) {
        if (design == null || capabilityId == null || capabilityId.isBlank()) return 0;
        return modules(design).stream().mapToDouble(module -> module.operationalStats()
                .getOrDefault(capabilityId, 0.0)).sum();
    }

    public static boolean cargo(ShipDesign design) {
        return design != null && design.maxCargoMassKg() > 0;
    }

    /** Construction capability is declared by the installed module's operational statistics. */
    public static boolean construction(ShipDesign design) {
        return amount(design, "constructionWorkPerDay") > 0;
    }

    public static boolean combat(ShipDesign design) {
        return amount(design, "weaponDamage") > 0 || amount(design, "pointDefenseCapacity") > 0;
    }

    public static boolean combat(ShipModule module) {
        return module != null && (module.operationalStats().getOrDefault("weaponDamage", 0.0) > 0
                || module.operationalStats().getOrDefault("pointDefenseCapacity", 0.0) > 0);
    }

    public static boolean troopTransport(ShipDesign design) {
        return amount(design, "troopCapacity") > 0;
    }

    public static boolean mining(ShipDesign design) {
        return amount(design, "miningRateKgPerTurn") > 0;
    }

    public static boolean survey(ShipDesign design) {
        return design != null && design.sensorProfile() != null
                && (design.sensorProfile().rangeKm() > 0 || design.sensorProfile().scanStrength() > 0);
    }

    public static boolean hangar(ShipDesign design) {
        return amount(design, "hangarCraftCapacity") > 0;
    }

    public static boolean colonization(ShipDesign design) {
        return amount(design, "colonizationCapacity") > 0;
    }

    public static List<String> missionCapabilities(ShipDesign design) {
        if (design == null) return List.of();
        var result = new java.util.ArrayList<String>();
        if (cargo(design)) result.add("cargo");
        if (combat(design)) result.add("combat");
        if (troopTransport(design)) result.add("troop_transport");
        if (mining(design)) result.add("mining");
        if (survey(design)) result.add("survey");
        if (hangar(design)) result.add("hangar");
        if (colonization(design)) result.add("colonization");
        if (design.fuelCapacityKg() > 0) result.add("fuel_storage");
        return List.copyOf(result);
    }

    private static List<ShipModule> modules(ShipDesign design) {
        if (design.assembly() != null)
            return design.assembly().installations().stream().map(ShipComponentInstallation::hardware).toList();
        return design.equippedModuleIds().stream().map(ShipComponentCatalog::module)
                .filter(java.util.Objects::nonNull).toList();
    }
}
