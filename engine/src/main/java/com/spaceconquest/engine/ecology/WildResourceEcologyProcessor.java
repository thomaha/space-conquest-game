package com.spaceconquest.engine.ecology;

import com.spaceconquest.engine.GameState;
import java.util.List;

/** Advances biomass recovery once to the current authoritative simulation turn. */
public final class WildResourceEcologyProcessor {
    private WildResourceEcologyProcessor() {}

    public static GameState advance(GameState state) {
        if (state.wildResourceStocks().isEmpty()) return state;
        return state.toBuilder().wildResourceStocks(advance(state.wildResourceStocks(), state.turn())).build();
    }

    public static List<WildResourceStock> advance(List<WildResourceStock> stocks, long turn) {
        if (stocks.isEmpty()) return stocks;
        return stocks.stream().map(stock -> stock.advanceToTurn(turn)).toList();
    }
}
