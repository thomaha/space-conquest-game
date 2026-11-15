package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceCombatHistoryRowsTest {
    private FleetEngagementRecord event(long turn, String body, String owner, SurfaceCombatSummary summary) {
        return new FleetEngagementRecord(turn, "sol", "SURFACE_BATTERY", body, "fleet", "enemy", "surface-defenses", owner, "DRAW", List.of(), 2, summary);
    }
    @Test void receiptsExplainCostsDamageAndWithdrawalEvenAfterTheBatteryIsDismantled() {
        var battery = new SurfaceCombatSummary.Battery("old-battery", "mass_drivers", 2, Map.of("mass_driver_slug", 40.0), 26, 0, 100, 1000, 0);
        var summary = new SurfaceCombatSummary(List.of(battery), 77, 100, 0, true);
        var state = GameState.builder().fleetEngagements(List.of(event(1, "earth", "own", summary))).build();
        var rows = AuxiliarySupplyCard.inspectSurface(state, "earth", "own");
        assertTrue(rows.stream().anyMatch(r -> r.text().contains("withdrew on a funded course")));
        assertTrue(rows.stream().anyMatch(r -> r.text().contains("Surface battery 1") && r.text().contains("2 paid shots")
                && r.text().contains("40.00 kg Mass-driver slug") && r.text().contains("26.00 kWh")), rows.toString());
        assertTrue(rows.stream().noneMatch(r -> r.text().contains("old-battery")));
        assertTrue(rows.stream().anyMatch(r -> r.text().contains("component damage added 100.00")));
        assertTrue(rows.stream().filter(r -> r.id().startsWith("surface-history")).allMatch(r -> r.command() == null));
        assertTrue(state.auxiliaryForces().batteries().isEmpty());
    }
    @Test void historyIsBoundedNewestFirstAndIsolatesBodyAndParticipants() {
        var events = new ArrayList<FleetEngagementRecord>();
        for (int i = 0; i < 8; i++) events.add(event(i, "earth", "own", null));
        events.add(event(9, "moon", "own", null)); events.add(event(10, "earth", "foreign", null));
        var state = GameState.builder().fleetEngagements(events).build(); var rows = SurfaceCombatHistoryRows.inspect(state, "earth", "own");
        assertEquals(5, rows.stream().filter(r -> r.text().startsWith("Turn ")).count());
        assertTrue(rows.get(1).text().startsWith("Turn 7"));
        assertTrue(rows.get(1).text().contains("Unknown fleet") && rows.get(1).text().contains("Draw"));
        assertFalse(rows.get(1).text().contains("enemy-fleet"));
        assertTrue(rows.stream().noneMatch(r -> r.text().startsWith("Turn 9") || r.text().startsWith("Turn 10")));
        assertTrue(rows.stream().anyMatch(r -> r.text().contains("Older history")));
        assertThrows(UnsupportedOperationException.class, () -> rows.clear());
    }
    @Test void sharedMapCombatHistoryShowsEventsWithoutCallingItLegacyHistory() {
        var combat = new FleetEngagementRecord(12, "sol", "SURFACE_BATTERY", "earth", "enemy-fleet", "enemy",
                "surface-defense-own::earth", "own", "DRAW", List.of(), 1, null, List.of(),
                List.of("A funded coordinated withdrawal ends this engagement; survivors retain return intent."), List.of(), List.of());
        var rows = AuxiliarySupplyCard.inspectSurface(GameState.builder().fleetEngagements(List.of(combat)).build(), "earth", "own");
        assertTrue(rows.stream().anyMatch(row -> row.text().equals("Shared map combat events:")));
        assertTrue(rows.stream().anyMatch(row -> row.text().contains("funded coordinated withdrawal")));
        assertTrue(rows.stream().noneMatch(row -> row.text().contains("Older history")));
    }
}
