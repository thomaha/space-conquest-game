package com.spaceconquest.control.command;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.IndustrialFacility;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SetFacilityMarketHubCommandTest {
    @Test void assignsOnlyCoLocatedMarketsAndPersistsTheSelection() throws Exception {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e6, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var facility = new IndustrialFacility("factory", "earth", "steel_factory", owner.id(),
                IndustrialFacility.PUBLIC_STATE, 1, 0, "worker", false, 0);
        var first = new CommercialHub("market_a", "earth", 0, 10_000, 0, 10, Map.of());
        var second = new CommercialHub("market_b", "earth", 0, 10_000, 0, 10, Map.of());
        var remote = new CommercialHub("market_remote", "mars", 0, 10_000, 0, 10, Map.of());
        var state = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems())
                .empires(List.of(owner)).industrialFacilities(List.of(facility))
                .commercialHubs(List.of(first, second, remote)).build();

        assertEquals(first.id(), state.facilityMarketHubIds().get(facility.id()));
        var assign = new SetFacilityMarketHubCommand(owner.id(), facility.id(), second.id());
        assertTrue(assign.validate(state));
        state = assign.apply(state);
        assertEquals(second.id(), state.facilityMarketHubIds().get(facility.id()));
        assertFalse(new SetFacilityMarketHubCommand(owner.id(), facility.id(), remote.id()).validate(state));

        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var save = SaveGame.fromGameState(state, "now", 1, "now");
        var restored = mapper.readValue(mapper.writeValueAsBytes(save), SaveGame.class).toGameState(1, "RUNNING");
        assertEquals(second.id(), restored.facilityMarketHubIds().get(facility.id()));
    }

    @Test void explicitDisconnectDoesNotFallBackToAnotherLocalMarket() throws Exception {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e6, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var facility = new IndustrialFacility("factory", "earth", "steel_factory", owner.id(),
                IndustrialFacility.PUBLIC_STATE, 1, 0, "worker", false, 0);
        var market = new CommercialHub("market", "earth", 0, 10_000, 0, 10, Map.of());
        var state = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems())
                .empires(List.of(owner)).industrialFacilities(List.of(facility)).commercialHubs(List.of(market)).build();
        state = new SetFacilityMarketHubCommand(owner.id(), facility.id(), "").apply(state);
        assertEquals("", state.facilityMarketHubIds().get(facility.id()));
        assertNull(com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility));
    }
}
