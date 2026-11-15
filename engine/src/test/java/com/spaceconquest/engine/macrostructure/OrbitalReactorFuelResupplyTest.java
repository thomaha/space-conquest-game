package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.market.MarketDemandProcessor;
import com.spaceconquest.engine.ship.ShipyardTechnology;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OrbitalReactorFuelResupplyTest {
    @Test
    void deliveredMarketFuelMovesIntoReactorTanksWithoutManualTransfer() {
        OrbitalStation station = station();
        CommercialHub hub = new CommercialHub("hub_station", station.id(), 0.05,
                10_000, 500, 10, Map.of("refined_uranium",
                new MarketOrder("refined_uranium", 500, 20, 1, 0)));
        GameState state = GameState.builder().orbitalStations(List.of(station))
                .commercialHubs(List.of(hub)).build();

        GameState refueled = OrbitalReactorFuelResupply.transferDeliveredFuel(state, 1);
        OrbitalStation updatedStation = refueled.orbitalStations().getFirst();
        CommercialHub updatedHub = refueled.commercialHubs().getFirst();

        assertEquals(300, updatedStation.storedFuelKg().get("refined_uranium"), 1e-9);
        assertEquals(200, updatedHub.activeOrders().get("refined_uranium").supplyKg(), 1e-9);
        assertEquals(200, updatedHub.currentStoredWeightKg(), 1e-9);
    }

    @Test
    void stationMarketDemandIncludesReactorUseAndAutomaticTankRefill() throws Exception {
        OrbitalStation station = station();
        CommercialHub hub = new CommercialHub("hub_station", station.id(), 0.05,
                10_000, 0, 10, Map.of());
        GameState state = GameState.builder().orbitalStations(List.of(station))
                .commercialHubs(List.of(hub)).build();

        CommercialHub demand = new MarketDemandProcessor().refresh(state, DataModelLoader.loadRaces())
                .stream().filter(item -> item.id().equals(hub.id())).findFirst().orElseThrow();

        assertEquals(20, demand.activeOrders().get("refined_uranium").demandKg(), 1e-9);
    }

    private OrbitalStation station() {
        StationModule reactor = ShipyardTechnology.stationModuleTemplate("orbital_fission_reactor")
                .module().withPayroll(8, 0);
        return new OrbitalStation("station", "Station", "sol", "orbit", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, List.of(reactor), Map.of(),
                10_000, 0, 0, 0, 100, 100, "steel", 1, true);
    }
}
