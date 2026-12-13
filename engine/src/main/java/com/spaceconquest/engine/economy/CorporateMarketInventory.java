package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.PhysicalUnitRounding;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Allocates each buyer's current demand across a corporation's physical inventory once. */
public final class CorporateMarketInventory {
    public record Holding(String holderId, String hubEntityId, String materialId, double massKg) {
        public Holding {
            massKg = PhysicalUnitRounding.kilograms(massKg);
            if (holderId == null || holderId.isBlank() || materialId == null || materialId.isBlank()
                    || !Double.isFinite(massKg) || massKg < 0.0)
                throw new IllegalArgumentException("Invalid corporate inventory holding");
            hubEntityId = hubEntityId == null ? "" : hubEntityId;
        }
    }

    public record Key(String holderId, String hubEntityId, String materialId) {
        public Key(String holderId, String materialId) { this(holderId, "", materialId); }
    }
    public record Slice(double marketableKg, double unmarketableKg, double valueCredits) {}
    public record Allocation(Map<Key, Slice> slices, double totalValueCredits) {
        public Allocation { slices = Map.copyOf(slices); }
    }

    private CorporateMarketInventory() {}

    public static Allocation allocate(List<Holding> holdings, Map<String, CommercialHub> hubs) {
        Map<Group, List<Holding>> groups = new TreeMap<>(Comparator.comparing(Group::hubEntityId)
                .thenComparing(Group::materialId));
        if (holdings != null) for (Holding holding : holdings) {
            if (holding.massKg() <= 1e-9) continue;
            groups.computeIfAbsent(new Group(holding.hubEntityId(), holding.materialId()),
                    ignored -> new ArrayList<>()).add(holding);
        }
        Map<Key, Slice> slices = new LinkedHashMap<>();
        double totalValue = 0.0;
        for (var entry : groups.entrySet()) {
            CommercialHub hub = hubs == null ? null : hubs.get(entry.getKey().hubEntityId());
            var order = hub == null ? null : hub.activeOrders().get(entry.getKey().materialId());
            double demand = order == null || order.pricePerKg() <= 0.0
                    ? 0.0 : Math.max(0.0, order.demandKg() - order.supplyKg());
            double price = order == null ? 0.0 : Math.max(0.0, order.pricePerKg());
            double remainingDemand = demand;
            Map<String, Double> massByHolder = new TreeMap<>();
            for (Holding holding : entry.getValue()) massByHolder.merge(holding.holderId(), holding.massKg(), Double::sum);
            for (var holding : massByHolder.entrySet()) {
                double marketable = Math.min(holding.getValue(), remainingDemand);
                double unmarketable = holding.getValue() - marketable;
                double value = marketable * price;
                slices.put(new Key(holding.getKey(), entry.getKey().hubEntityId(), entry.getKey().materialId()),
                        new Slice(marketable, unmarketable, value));
                remainingDemand -= marketable;
                totalValue += value;
            }
        }
        return new Allocation(slices, totalValue);
    }

    private record Group(String hubEntityId, String materialId) {}
}
