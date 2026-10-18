package com.spaceconquest.control.command;

import com.spaceconquest.engine.*;

/** Explicit procurement may request a known catalog good before its first market listing. */
final class HubStockTargetMaterial {
    private HubStockTargetMaterial() {}
    static boolean known(GameState state, String material) {
        if (state.commercialHubs().stream().anyMatch(h -> h.activeOrders().containsKey(material))) return true;
        try { return DataModelLoader.loadMaterials().stream().anyMatch(m -> m.id().equals(material)); }
        catch (java.io.IOException failure) { return false; }
    }
}
