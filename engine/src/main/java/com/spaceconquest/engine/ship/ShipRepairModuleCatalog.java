package com.spaceconquest.engine.ship;

import java.util.List;

/** Research unlocks installed workshop hardware rather than free repair capability. */
public final class ShipRepairModuleCatalog {
    public static final String WORKSHOP = "mod_ship_repair_workshop";
    private ShipRepairModuleCatalog() {}
    public static ShipModule module(String id) {
        return WORKSHOP.equals(id) ? ShipApplicationProduction.technologyModule(id) : null;
    }
    public static boolean researched(List<String> modules, List<String> technologies) {
        return !modules.contains(WORKSHOP)
                || technologies.containsAll(ShipApplicationProduction.moduleRequiredTechnologies(WORKSHOP));
    }
}
