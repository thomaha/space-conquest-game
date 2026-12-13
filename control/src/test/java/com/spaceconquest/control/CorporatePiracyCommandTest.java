package com.spaceconquest.control;

import com.spaceconquest.control.command.ExtortSupplyLineCommand;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.espionage.PirateBase;
import com.spaceconquest.engine.logistics.TradeRoute;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CorporatePiracyCommandTest {
    @Test
    void corporatePirateCanOnlyExtortSelectedNationCompaniesWithActiveFreightRoutes() {
        var pirate = new Corporation("pirate_corp", "Free Company", "", "deep_space",
                "TRANSPORT", 10_000, List.of(), List.of(), List.of());
        var target = new Corporation("target_corp", "Target Freight", "target_nation", "earth",
                "TRANSPORT", 1_000, List.of(), List.of("target_ship"), List.of(), List.of("corporate-holding"));
        var other = new Corporation("other_corp", "Other Freight", "other_nation", "vulcan",
                "TRANSPORT", 1_000, List.of(), List.of("other_ship"), List.of());
        var targetEmpire = new Empire("target_nation", "Target Nation", "human", "Individualist",
                0, 0, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var otherEmpire = new Empire("other_nation", "Other Nation", "human", "Individualist",
                0, 0, List.of("vulcan_sys"), List.of(), Map.of(), List.of(), List.of());
        var base = PirateBase.forIndependentCorporation("pirate_base", pirate.id(), "sol", "asteroid_belt",
                0, 1, true, List.of("target_nation"));
        var targetRoute = route("target_route", target.id());
        var otherRoute = route("other_route", other.id());
        GameState state = GameState.builder().corporations(List.of(pirate, target, other))
                .empires(List.of(targetEmpire, otherEmpire)).pirateBases(List.of(base))
                .tradeRoutes(List.of(targetRoute, otherRoute)).build();

        var allowed = new ExtortSupplyLineCommand(base.id(), target.id(), 500);
        var disallowed = new ExtortSupplyLineCommand(base.id(), other.id(), 500);
        var invalidDemand = new ExtortSupplyLineCommand(base.id(), target.id(), Double.NaN);

        assertTrue(allowed.validate(state));
        assertFalse(disallowed.validate(state));
        assertFalse(invalidDemand.validate(state));
        GameState extorted = allowed.apply(state);
        assertEquals(800, extorted.corporations().stream().filter(c -> c.id().equals(target.id()))
                .findFirst().orElseThrow().liquidCapitalReserves(), 0.001);
        assertEquals(List.of("corporate-holding"), extorted.corporations().stream()
                .filter(c -> c.id().equals(target.id())).findFirst().orElseThrow().controlledSystemIds());
        assertEquals(200, extorted.pirateBases().getFirst().illicitCapitalStored(), 0.001);
    }

    private static TradeRoute route(String id, String ownerId) {
        return new TradeRoute(id, id, ownerId, "source", "destination", "steel",
                1, 0, 10, List.of(id + "_freighter"), 0, true);
    }
}
