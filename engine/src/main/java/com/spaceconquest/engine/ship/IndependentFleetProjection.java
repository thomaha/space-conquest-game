package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;

import java.util.ArrayList;
import java.util.List;

/** Projects independent ships into fleet-only processors and restores their snapshots afterward. */
public final class IndependentFleetProjection {
    private IndependentFleetProjection() {}

    public static GameState addProxies(GameState state) {
        if (state.independentShips().isEmpty()) return state;
        List<Fleet> projected = new ArrayList<>(state.fleets());
        state.independentShips().stream().map(IndependentShip::asFleetProxy).forEach(projected::add);
        return state.withFleets(projected);
    }

    public static GameState restore(GameState state) {
        if (state.independentShips().isEmpty()) return state;
        String proxyPrefix = IndependentShip.FLEET_PROXY_PREFIX;
        List<IndependentShip> updated = new ArrayList<>();
        for (IndependentShip independent : state.independentShips()) {
            Fleet proxy = state.fleets().stream().filter(fleet ->
                    (proxyPrefix + independent.id()).equals(fleet.id())).findFirst().orElse(null);
            if (proxy != null && proxy.ships().size() == 1) updated.add(independent.withFleetProxyState(proxy));
            else updated.add(independent);
        }
        List<Fleet> actualFleets = state.fleets().stream()
                .filter(fleet -> !fleet.id().startsWith(proxyPrefix)).toList();
        return state.toBuilder().fleets(actualFleets).independentShips(updated).build();
    }
}
