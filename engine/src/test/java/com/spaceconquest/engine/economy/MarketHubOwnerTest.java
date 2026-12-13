package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MarketHubOwnerTest {
    @Test
    void stationMarketFundsResolveToTheStationOwner() {
        var station = new OrbitalStation("station", "Mining station", "system", "belt", "corp",
                OrbitalStation.OWNERSHIP_PRIVATE_CORPORATE, 10, List.of(), Map.of(),
                0, 0, 100, 100, 100, 100, "steel", 0, true);
        var corporation = new Corporation("corp", "Extractor", "emp", "home", "EXTRACTION", 10_000,
                List.of(), List.of(), List.of());
        var market = new CommercialHub("station-market", "station", 0, 1_000, 0, 10, Map.of());
        var state = GameState.builder().orbitalStations(List.of(station)).corporations(List.of(corporation)).build();

        var owner = MarketHubOwner.resolve(state, market).orElseThrow();

        assertEquals("corp", owner.entityId());
        assertEquals("emp", owner.empireId());
        assertEquals(true, owner.corporation());
    }
}
