package com.spaceconquest.frontend;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SolarSystem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SystemSovereigntyDisplayNamesTest {
    @Test
    void displaysIndependentCorporationUnclaimedDisputedAndUnknownSystemsFromState() {
        var corporation = new Corporation("free_co", "Free Company", null, "hq", "TRADE", 1_000,
                List.of(), List.of(), List.of(), List.of("corporate-system"));
        var first = empire("first", List.of("disputed-system"));
        var second = empire("second", List.of("disputed-system"));
        var state = GameState.builder()
                .solarSystems(systems("corporate-system", "empty-system", "disputed-system"))
                .empires(List.of(first, second)).corporations(List.of(corporation)).build();

        assertEquals("Territorial status: Free Company",
                SystemSovereigntyDisplayNames.summary(state, "corporate-system"));
        assertEquals("Territorial status: Unclaimed",
                SystemSovereigntyDisplayNames.summary(state, "empty-system"));
        assertEquals("Territorial status: Disputed",
                SystemSovereigntyDisplayNames.summary(state, "disputed-system"));
        assertEquals("Territorial status: Unknown",
                SystemSovereigntyDisplayNames.summary(state, "missing-system"));
    }

    private static Empire empire(String id, List<String> systems) {
        return new Empire(id, id, "human", "Individualist", 1_000, 0,
                systems, List.of(), Map.of(), List.of(), List.of());
    }

    private static List<SolarSystem> systems(String... ids) {
        return java.util.Arrays.stream(ids).map(id -> new SolarSystem(id, id, "", 0, 0, 0,
                1.989e30, 1_392_700, "yellow", List.of(), List.of())).toList();
    }
}
