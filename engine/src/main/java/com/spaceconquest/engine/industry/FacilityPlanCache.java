package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.GameState;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.IdentityHashMap;
import java.util.HashMap;
import java.util.Map;

/** Reuses pure facility plans while callers inspect the same immutable game snapshot. */
final class FacilityPlanCache {
    private static final ReferenceQueue<GameState> EXPIRED = new ReferenceQueue<>();
    private static final Map<StateReference, IdentityHashMap<IndustrialFacility,
            IndustryRecipeCatalog.FacilityPlan>> PLANS = new HashMap<>();

    private FacilityPlanCache() {}

    static IndustryRecipeCatalog.FacilityPlan get(GameState state, IndustrialFacility facility) {
        synchronized (PLANS) {
            discardExpired();
            var plans = PLANS.get(new StateReference(state, null));
            return plans == null ? null : plans.get(facility);
        }
    }

    static IndustryRecipeCatalog.FacilityPlan putIfAbsent(GameState state, IndustrialFacility facility,
            IndustryRecipeCatalog.FacilityPlan plan) {
        synchronized (PLANS) {
            discardExpired();
            var plans = PLANS.computeIfAbsent(new StateReference(state, EXPIRED), ignored -> new IdentityHashMap<>());
            return plans.computeIfAbsent(facility, ignored -> plan);
        }
    }

    private static void discardExpired() {
        StateReference expired;
        while ((expired = (StateReference) EXPIRED.poll()) != null) PLANS.remove(expired);
    }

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
}
