package com.spaceconquest.engine.espionage;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.logistics.TradeRoute;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CorporatePiracyProcessorTest {
    private final CorporatePiracyProcessor processor = new CorporatePiracyProcessor();

    @Test
    void dailyLimitRunsOneRouteRaidAndExistingReserveCapStillApplies() {
        var pirate = corporation("pirate", "", 10000);
        var targetA = corporation("target-a", "nation-a", 1000);
        var targetB = corporation("target-b", "nation-b", 1000);
        var base = PirateBase.forIndependentCorporation("base", pirate.id(), "system", "belt",
                0, 2, true, List.of("nation-a", "nation-b"), 250);
        GameState state = GameState.builder().turn(1)
                .empires(List.of(empire("nation-a"), empire("nation-b")))
                .corporations(List.of(pirate, targetA, targetB)).pirateBases(List.of(base))
                .tradeRoutes(List.of(route("route-a", targetA.id()), route("route-b", targetB.id())))
                .build();

        GameState firstRaid = processor.process(state);

        assertEquals(1000, reserves(firstRaid, targetA.id()), 0.001);
        assertEquals(800, reserves(firstRaid, targetB.id()), 0.001);
        assertEquals(200, firstRaid.pirateBases().getFirst().illicitCapitalStored(), 0.001);

        GameState secondRaid = processor.process(firstRaid.withTurn(2));
        assertEquals(800, reserves(secondRaid, targetA.id()), 0.001);
        assertEquals(800, reserves(secondRaid, targetB.id()), 0.001);
        assertEquals(400, secondRaid.pirateBases().getFirst().illicitCapitalStored(), 0.001);
    }

    private Corporation corporation(String id, String empireId, double reserves) {
        return new Corporation(id, id, empireId, "port", "TRANSPORT", reserves,
                List.of(), List.of(), List.of());
    }

    private Empire empire(String id) {
        return new Empire(id, id, "human", "Individualist", 0, 0,
                List.of(), List.of(), Map.of(), List.of(), List.of());
    }

    private TradeRoute route(String id, String corporationId) {
        return new TradeRoute(id, id, corporationId, "origin", "destination", "steel",
                1, 0, 10, List.of(id + "_freighter"), 0, true);
    }

    private double reserves(GameState state, String corporationId) {
        return state.corporations().stream().filter(corporation -> corporation.id().equals(corporationId))
                .findFirst().orElseThrow().liquidCapitalReserves();
    }
}
