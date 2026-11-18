package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Reclaims station household wastewater into stored potable water without a commercial hub. */
public final class OrbitalHouseholdWaterRecoveryProcessor {
    private static final double EPSILON = 1e-8;

    public GameState process(GameState state) {
        var accounts = new ArrayList<>(state.householdAccounts());
        var stations = state.orbitalStations().stream().map(station -> recover(station, accounts)).toList();
        return state.toBuilder().orbitalStations(stations).householdAccounts(accounts).build();
    }

    private OrbitalStation recover(OrbitalStation station, List<HouseholdAccount> accounts) {
        if (!station.isOperational()) return station;
        var capabilities = station.modules().stream().filter(StationModule::isOnline)
                .filter(module -> StationModule.TYPE_LIFE_SUPPORT.equalsIgnoreCase(module.type()))
                .map(StationModule::resourceRecovery).filter(java.util.Objects::nonNull)
                .filter(capability -> !capability.wastewaterMaterialId().isBlank()).toList();
        if (capabilities.isEmpty()) return station;
        var cargo = new HashMap<>(station.storedCargoKg());
        OreInventory recovered = OreInventory.empty();
        OreInventory residue = OreInventory.empty();
        double capacity = capabilities.stream().mapToDouble(capability -> capability.wastewaterCapacityKgPerDay()
                * staffing(station, capability)).sum();
        capacity = Math.min(capacity, station.remainingCargoCapacityKg());
        for (int index = 0; index < accounts.size() && capacity > EPSILON; index++) {
            HouseholdAccount account = accounts.get(index);
            if (!station.id().equals(account.bodyId())) continue;
            var water = account.water();
            for (var capability : capabilities) {
                if (capacity <= EPSILON) break;
                String wastewaterId = capability.wastewaterMaterialId();
                double available = water.wastewater().massKg(wastewaterId);
                double feedKg = Math.min(available, capacity);
                if (feedKg <= EPSILON) continue;
                OreInventory feed = water.wastewater().take(wastewaterId, feedKg, available);
                water = water.withWastewater(water.wastewater().remove(wastewaterId, feedKg, available));
                recovered = recovered.plus(relabel(feed, capability.recoveredWaterMaterialId(),
                        capability.waterRecoveryFraction()));
                residue = residue.plus(relabel(feed, capability.wastewaterResidueMaterialId(),
                        1 - capability.waterRecoveryFraction()));
                capacity -= feedKg;
            }
            accounts.set(index, account.withWater(water));
        }
        mergeCargo(cargo, recovered);
        mergeCargo(cargo, residue);
        return recovered.lots().isEmpty() && residue.lots().isEmpty() ? station
                : station.withCargoAndOre(cargo, recovered.plus(residue));
    }

    /** Predicts steady daily potable-water recovery using installed capacity and current staffing. */
    public static double forecastPotableWaterRecoveryKgPerDay(OrbitalStation station,
                                                               String wastewaterMaterialId,
                                                               double wastewaterProducedKgPerDay,
                                                               double dailyProvisionCargoFreedKg) {
        if (station == null || !station.isOperational() || wastewaterProducedKgPerDay <= EPSILON) return 0;
        var capabilities = station.modules().stream().filter(StationModule::isOnline)
                .filter(module -> StationModule.TYPE_LIFE_SUPPORT.equalsIgnoreCase(module.type()))
                .map(StationModule::resourceRecovery).filter(java.util.Objects::nonNull)
                .filter(capability -> wastewaterMaterialId != null
                        && wastewaterMaterialId.equals(capability.wastewaterMaterialId())).toList();
        double feedRemaining = Math.min(wastewaterProducedKgPerDay, station.remainingCargoCapacityKg()
                + Math.max(0, dailyProvisionCargoFreedKg));
        double recovered = 0;
        String potableId = com.spaceconquest.engine.economy.HouseholdWaterPolicy.load().potableMaterialId();
        for (var capability : capabilities) {
            if (feedRemaining <= EPSILON) break;
            double moduleCapacity = capability.wastewaterCapacityKgPerDay() * staffing(station, capability);
            double feed = Math.min(feedRemaining, moduleCapacity);
            if (potableId.equals(capability.recoveredWaterMaterialId()))
                recovered += feed * capability.waterRecoveryFraction();
            feedRemaining -= feed;
        }
        return recovered;
    }

    private static double staffing(OrbitalStation station, OrbitalResourceRecovery capability) {
        int required = station.modules().stream().filter(module -> module.isOnline()
                        && module.resourceRecovery() == capability)
                .mapToInt(StationModule::requiredWorkers).sum();
        if (required <= 0) return 1;
        int paid = station.modules().stream().filter(module -> module.isOnline()
                        && module.resourceRecovery() == capability)
                .mapToInt(StationModule::paidWorkers).sum();
        return Math.clamp((double) paid / required, 0, 1);
    }

    private OreInventory relabel(OreInventory feed, String materialId, double fraction) {
        if (fraction <= EPSILON) return OreInventory.empty();
        return new OreInventory(feed.lots().stream().map(lot -> new OreLot(materialId,
                lot.originId(), lot.massKg() * fraction, lot.assay())).filter(lot -> lot.massKg() > EPSILON).toList());
    }

    private void mergeCargo(Map<String, Double> cargo, OreInventory material) {
        material.lots().forEach(lot -> cargo.merge(lot.materialId(), lot.massKg(), Double::sum));
    }
}
