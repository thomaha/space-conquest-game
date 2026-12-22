package com.spaceconquest.engine.market;

import com.spaceconquest.engine.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MarketStoragePolicyTest {
    @Test
    void nativeWaterWorldDoesNotConstrainMarketStorageAndUsesWaterAsFlow() throws Exception {
        GameState state = world("nitrogen_oxygen", true);
        CommercialHub hub = hub("earth");

        assertFalse(MarketStoragePolicy.capacityLimited(state, "earth"));
        assertEquals(Double.MAX_VALUE, MarketStoragePolicy.availableKg(state, hub));
        assertTrue(MarketStoragePolicy.surfaceWaterOnDemand(state, "earth"));

        var refreshed = new MarketDemandProcessor().refresh(state, DataModelLoader.loadRaces()).getFirst();
        assertEquals(17_200, refreshed.activeOrders().get("purified_water").demandKg(),
                "Native surface-water demand should be the configured daily household use, not a stockpile refill");
    }

    @Test
    void artificialAtmosphereColoniesAndBeltHubsRemainStorageLimited() throws Exception {
        GameState housed = world("none", true);
        CommercialHub hub = hub("earth");
        assertTrue(MarketStoragePolicy.capacityLimited(housed, "earth"));
        assertEquals(850.0, MarketStoragePolicy.availableKg(housed, hub));

        AsteroidBelt belt = new AsteroidBelt("belt", "Belt", "", List.of(), List.of());
        SolarSystem old = housed.solarSystems().getFirst();
        GameState beltState = housed.toBuilder().solarSystems(List.of(new SolarSystem(old.id(), old.name(),
                old.description(), old.x(), old.y(), old.z(), old.sunMass(), old.sunDiameter(), old.sunColor(),
                old.planets(), List.of(belt)))).build();
        assertTrue(MarketStoragePolicy.capacityLimited(beltState, "belt"));
        assertFalse(MarketStoragePolicy.surfaceWaterOnDemand(beltState, "belt"));

        var beltHub = new CommercialHub("hub_belt", "belt", 0, 1_000, 0, 5, Map.of());
        var withBeltHub = beltState.withCommercialHubs(List.of(hub, beltHub));
        var beltDemand = new MarketDemandProcessor().refresh(withBeltHub, DataModelLoader.loadRaces()).stream()
                .filter(item -> item.id().equals("hub_belt")).findFirst().orElseThrow();
        assertTrue(beltDemand.activeOrders().get("purified_water").demandKg() > 0,
                "Off-world water retains its configured reserve demand");
    }

    private static CommercialHub hub(String body) {
        return new CommercialHub("hub_" + body, body, 0, 1_000, 150, 5, Map.of());
    }

    private static GameState world(String atmosphere, boolean liquidWater) {
        Planet planet = new Planet("earth", "Earth", "", 1, 1, 1, 0, 1, "terrestrial", atmosphere,
                liquidWater, .5, List.of(), List.of(), List.of(new Population("human", Map.of(25, 100L))));
        SolarSystem system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "yellow", List.of(planet), List.of());
        return GameState.builder().solarSystems(List.of(system)).commercialHubs(List.of(hub("earth"))).build();
    }
}
