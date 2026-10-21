package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.GameState;

/** Application-defined finite retained output space; work in progress reserves its future output mass. */
public final class FactoryOutputStorage {
    private FactoryOutputStorage() {}
    public static double maximumBatches(GameState state, IndustrialFacility facility, IndustryRecipeCatalog.Recipe recipe) {
        var definition = recipe == null ? null : recipe.infrastructure();
        if (definition == null || definition.retainedOutputCapacityKg() == null) return Double.MAX_VALUE;
        var account = state.industryAccounts().stream().filter(a -> a.facilityId().equals(facility.id())).findFirst().orElse(null);
        double held = account == null ? 0 : account.unsoldStockKg().values().stream().mapToDouble(Double::doubleValue).sum()
                + account.pendingProduction().stream().flatMap(p -> p.outputsKg().values().stream()).mapToDouble(Double::doubleValue).sum();
        double output = recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
        return output <= 0 ? 0 : Math.max(0, definition.retainedOutputCapacityKg() * facility.productionEquipment().effectiveLines() - held) / output;
    }
}
