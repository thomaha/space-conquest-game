package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.market.MarketStockpilePolicy;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OpeningMarketSeederCapitalizationTest {
    @Test
    void transfersConfiguredDefaultFromOwnerTreasury() {
        double seed = MarketStockpilePolicy.initialHubAccountCredits();
        GameState state = state(seed + 17);

        GameState opened = new OpeningMarketSeeder().align(state, List.of());

        assertEquals(seed, opened.marketAccounts().getFirst().unsettledSalesCredits(), 1e-9);
        assertEquals(17, opened.empires().getFirst().treasuryCredits(), 1e-9);
    }

    @Test
    void capsOpeningFundingAtAvailableOwnerTreasury() {
        GameState state = state(25);

        GameState opened = new OpeningMarketSeeder().align(state, List.of());

        assertEquals(25, opened.marketAccounts().getFirst().unsettledSalesCredits(), 1e-9);
        assertEquals(0, opened.empires().getFirst().treasuryCredits(), 1e-9);
    }

    private GameState state(double treasury) {
        var empire = new Empire("owner", "Owner", "human", "Individualist", treasury, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var station = new OrbitalStation("station", "Station", "sol", "", "owner", "PUBLIC_STATE", 1,
                List.of(), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 0, true);
        var hub = new CommercialHub("hub", "station", 0, 10_000, 0, 1, Map.of());
        return GameState.builder().empires(List.of(empire)).orbitalStations(List.of(station))
                .commercialHubs(List.of(hub)).build();
    }
}
