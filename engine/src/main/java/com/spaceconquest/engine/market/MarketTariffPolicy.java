package com.spaceconquest.engine.market;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;

/** Quotes and credits import tariffs for buyers using a hub in another government's system. */
public final class MarketTariffPolicy {
    private static final ReferenceQueue<GameState> INDEX_QUEUE = new ReferenceQueue<>();
    private static final Map<StateReference, OwnershipIndex> INDEXES = new HashMap<>();

    private static final class StateReference extends WeakReference<GameState> {
        private final int identityHash;

        private StateReference(GameState state, ReferenceQueue<GameState> queue) {
            super(state, queue);
            identityHash = System.identityHashCode(state);
        }

        @Override public int hashCode() { return identityHash; }

        @Override public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof StateReference reference)) return false;
            GameState state = get();
            return state != null && state == reference.get();
        }
    }

    private record OwnershipIndex(Map<String, String> systemByBody,
                                  Map<String, String> governmentBySystem,
                                  Map<String, String> governmentByCorporation) {
        private static OwnershipIndex create(GameState state) {
            var bodies = new HashMap<String, String>();
            for (var system : state.solarSystems()) {
                system.planets().forEach(planet -> {
                    bodies.putIfAbsent(planet.id(), system.id());
                    planet.moons().forEach(moon -> bodies.putIfAbsent(moon.id(), system.id()));
                });
                system.asteroidBelts().forEach(belt -> bodies.putIfAbsent(belt.id(), system.id()));
            }
            state.orbitalStations().forEach(station -> bodies.put(station.id(), station.systemId()));
            var governments = new HashMap<String, String>();
            state.empires().forEach(empire -> empire.controlledSystemIds().forEach(system ->
                    governments.putIfAbsent(system, empire.id())));
            var corporations = new HashMap<String, String>();
            state.corporations().forEach(corporation -> corporations.putIfAbsent(corporation.id(),
                    corporation.empireId() == null ? corporation.id() : corporation.empireId()));
            return new OwnershipIndex(bodies, governments, corporations);
        }
    }

    public record Quote(String governmentId, double hubPricePerKg, double tariffPerKg) {
        public double totalPricePerKg() { return hubPricePerKg + tariffPerKg; }
    }

    private MarketTariffPolicy() {}

    public static Quote quote(GameState state, CommercialHub hub, String buyerOwnerId,
                              double listedPricePerKg) {
        return quote(state, hub, buyerOwnerId, listedPricePerKg, false);
    }

    public static Quote quote(GameState state, CommercialHub hub, String buyerOwnerId,
                              double listedPricePerKg, boolean tariffExempt) {
        double hubPrice = MarketHubPricing.buyerPrice(hub, listedPricePerKg);
        if (tariffExempt || state == null || hub == null || buyerOwnerId == null
                || hub.transactionTariffRate() <= 0.0)
            return new Quote(null, hubPrice, 0.0);
        OwnershipIndex index = indexFor(state);
        double rate = tariffRate(index, hub, buyerOwnerId);
        String governmentId = rate > 0.0 ? governmentForHub(index, hub) : null;
        return new Quote(governmentId, hubPrice, hubPrice * rate);
    }

    public static double tariffRate(GameState state, CommercialHub hub, String buyerOwnerId) {
        if (state == null || hub == null || buyerOwnerId == null || hub.transactionTariffRate() <= 0.0) return 0.0;
        return tariffRate(indexFor(state), hub, buyerOwnerId);
    }

    private static double tariffRate(OwnershipIndex index, CommercialHub hub, String buyerOwnerId) {
        String governmentId = governmentForHub(index, hub);
        String buyerGovernmentId = index.governmentByCorporation().getOrDefault(buyerOwnerId, buyerOwnerId);
        return governmentId == null || governmentId.equals(buyerGovernmentId) || hub == null
                ? 0.0 : Math.clamp(hub.transactionTariffRate(), 0.0, 1.0);
    }

    private static String governmentForHub(OwnershipIndex index, CommercialHub hub) {
        String systemId = index.systemByBody().get(hub.entityId());
        return systemId == null ? null : index.governmentBySystem().get(systemId);
    }

    private static OwnershipIndex indexFor(GameState state) {
        synchronized (INDEXES) {
            StateReference expired;
            while ((expired = (StateReference) INDEX_QUEUE.poll()) != null) INDEXES.remove(expired);
            var lookup = new StateReference(state, null);
            OwnershipIndex cached = INDEXES.get(lookup);
            if (cached != null) return cached;
            OwnershipIndex created = OwnershipIndex.create(state);
            INDEXES.put(new StateReference(state, INDEX_QUEUE), created);
            return created;
        }
    }

    public static GameState creditGovernment(GameState state, String governmentId, double credits) {
        if (state == null || governmentId == null || !Double.isFinite(credits) || credits <= 0.0)
            return state;
        var empires = state.empires().stream().map(empire -> governmentId.equals(empire.id())
                ? new Empire(empire.id(), empire.name(), empire.raceId(), empire.societyStructure(),
                empire.treasuryCredits() + credits, empire.corporateTaxRate(), empire.controlledSystemIds(),
                empire.ministries(), empire.systemGovernorAssignments(), empire.unlockedTechIds(),
                empire.activeShipDesignIds(), empire.corporateInterestExpenseDeductibility()) : empire).toList();
        return state.withEmpires(empires);
    }
}
