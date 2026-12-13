package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.market.MarketDemandProcessor;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import com.spaceconquest.engine.logistics.TradeRoute;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrbitalStationFreightTest {
    @Test
    void stationMarketStockTracksItsExternalCargoStorage() {
        String recoveredMaterial = "mod_orbital_construction_module";
        var commerce = new StationModule("commerce", "Commerce", StationModule.TYPE_COMMERCE,
                1, 100, 0, 0, Map.of(), "technician", 0, true);
        var storage = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("external_ware_storage").module();
        var station = new OrbitalStation("station", "Station", "system", "orbit", "emp",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, List.of(commerce, storage),
                Map.of(recoveredMaterial, 120.0), 0, 0, 0, 0,
                100, 100, "steel", 0, true);
        var hub = new CommercialHub("hub", station.id(), 0, 2_000, 0, 10, Map.of());
        var system = new SolarSystem("system", "System", "", 0, 0, 0,
                1, 1, "yellow", List.of(), List.of());
        var state = GameState.builder().solarSystems(List.of(system)).orbitalStations(List.of(station))
                .commercialHubs(List.of(hub)).build();

        var market = market(state, hub.id());
        assertEquals(120.0, market.activeOrders().get(recoveredMaterial).supplyKg(), 1e-9);
        assertEquals(120.0, market.currentStoredWeightKg(), 1e-9);

        var removed = OrbitalStationFreight.remove(station, recoveredMaterial, 40.0);
        var refreshed = new java.util.HashMap<String, com.spaceconquest.engine.MarketOrder>();
        OrbitalStationFreight.applyMarketStock(refreshed, recoveredMaterial, removed);
        assertEquals(80.0, refreshed.get(recoveredMaterial).supplyKg(), 1e-9);

        var replenished = OrbitalStationFreight.add(removed, recoveredMaterial, 20.0, OreInventory.empty());
        assertEquals(100.0, replenished.storedCargoKg().get(recoveredMaterial), 1e-9);
    }

    @Test
    void freightTransfersRecoveredStockBetweenStationStorageModules() {
        var sourceStation = stationWithStorage("source-station", Map.of("steel", 100.0));
        var destinationStation = stationWithStorage("destination-station", Map.of());
        var source = new CommercialHub("source", sourceStation.id(), 0, 5_000, 100, 10,
                Map.of("steel", new MarketOrder("steel", 100, 0, 1, 0)));
        var destination = new CommercialHub("destination", destinationStation.id(), 0, 5_000, 0, 10,
                Map.of("steel", new MarketOrder("steel", 0, 1_000, 10, 0)));
        var design = new ShipDesign("freighter-design", "Freighter", "carrier", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(), "steel", 0, 1_000, 100, 0, 1, 0, 0, true, false);
        var ship = new ShipInstance("freighter", design.id(), "carrier", 100, 0, 100, Map.of());
        var fleet = new Fleet("fleet", "Freighter", "carrier", "system", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.docked(sourceStation.id())));
        var route = new TradeRoute("route", "Recovered stock", "carrier", source.id(), destination.id(),
                "steel", 100, 0, 1_000, List.of(ship.id()), 0, true);
        var empire = new Empire("emp", "Empire", "human", "Individualist", 100_000, 0,
                List.of("system"), List.of(), Map.of(), List.of(), List.of());
        var corporation = new Corporation("carrier", "Carrier", "emp", "earth", "TRANSPORT", 100_000,
                List.of(), List.of(ship.id()), List.of());
        var state = GameState.builder().solarSystems(List.of(new SolarSystem("system", "System", "",
                        0, 0, 0, 1, 1, "yellow", List.of(), List.of())))
                .orbitalStations(List.of(sourceStation, destinationStation)).commercialHubs(List.of(source, destination))
                .empires(List.of(empire)).corporations(List.of(corporation)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).tradeRoutes(List.of(route)).marketAccounts(List.of(
                        new MarketAccount(source.id(), 0), new MarketAccount(destination.id(), 100_000))).build();

        var processor = new LogisticsProcessor();
        var loaded = processor.processTradeRoutes(state).state();
        assertEquals(0.0, loaded.orbitalStations().getFirst().storedCargoKg().getOrDefault("steel", 0.0), 1e-9);
        assertEquals(100.0, loaded.fleets().getFirst().ships().getFirst().storedCargoKg().get("steel"), 1e-9);
        assertTrue(loaded.marketAccounts().stream().filter(account -> source.id().equals(account.hubId()))
                .findFirst().orElseThrow().unsettledSalesCredits() > 0);

        var arrived = loaded.withFleets(List.of(loaded.fleets().getFirst()
                .withLocation(FleetLocation.at(FleetLocation.Site.docked(destinationStation.id())))));
        var delivered = processor.processTradeRoutes(arrived).state();
        assertEquals(100.0, delivered.orbitalStations().get(1).storedCargoKg().get("steel"), 1e-9);
        assertEquals(100.0, delivered.commercialHubs().get(1).activeOrders().get("steel").supplyKg(), 1e-9);
    }

    @Test
    void automaticStationResupplyIncludesConstructionMaterialReplacement() {
        var empty = stationWithStorage("maintenance-station", Map.of())
                .withConstructionMaterialSources(Map.of("steel", 1_000.0));
        var dailyNeeds = com.spaceconquest.engine.macrostructure.OrbitalStationMaintenance
                .dailyMaterialRequirements(empty);
        double dailySteel = dailyNeeds.get("steel");
        var fiveDayReserve = dailyNeeds.entrySet().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                Map.Entry::getKey, entry -> entry.getValue() * 5));
        var station = empty.withCargo(fiveDayReserve);
        var design = new ShipDesign("freighter-design", "Freighter", "carrier", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(), "steel", 0, 1_000, 100, 0, 1, 0, 0, true, false);
        var ship = new ShipInstance("freighter", design.id(), "carrier", 100, 0, 100, Map.of());
        var fleet = new Fleet("fleet", "Freighter", "carrier", "system", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.docked(station.id())));
        var empire = new Empire("emp", "Empire", "human", "Individualist", 100_000, 0,
                List.of("system"), List.of(), Map.of(), List.of(), List.of());
        var order = OrbitalFreightOrder.resupply(empire.id(), ship.id(), station.id(), "source-hub",
                false, 10, 30, OrbitalFreightOrder.Phase.MONITORING);
        var state = GameState.builder().solarSystems(List.of(new SolarSystem("system", "System", "",
                        0, 0, 0, 1, 1, "yellow", List.of(), List.of())))
                .empires(List.of(empire)).orbitalStations(List.of(station)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).orbitalFreightOrders(List.of(order)).build();

        var materialNeeds = OrbitalFreightOrderProcessor.stationNeeds(state, station, 30);
        assertEquals(dailySteel * 25, materialNeeds.get("steel"), 1e-9);
        assertEquals(5, OrbitalFreightOrderProcessor.minimumSupplyDays(state, station), 1e-9);

        var advanced = OrbitalFreightOrderProcessor.beforeFleetMovement(state, null);

        assertEquals(OrbitalFreightOrder.Phase.LOADING,
                advanced.orbitalFreightOrders().getFirst().phase());
        assertTrue(advanced.orbitalFreightOrders().getFirst().status().contains("resupply trigger"));
    }

    @Test
    void stationFreightWaitsWhenDestinationLosesDockingService() {
        var station = stationWithStorage("unavailable-station", Map.of());
        var modulesWithoutDocking = station.modules().stream()
                .filter(module -> !StationModule.TYPE_DOCKING_PORT.equalsIgnoreCase(module.type())).toList();
        var inaccessible = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), modulesWithoutDocking);
        var design = new ShipDesign("freighter-design", "Freighter", "carrier", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(), "steel", 0, 1_000, 100, 0, 1, 0, 0, true, false);
        var ship = new ShipInstance("freighter", design.id(), "carrier", 100, 0, 100, Map.of("steel", 50.0));
        var fleet = new Fleet("freight-fleet", "Freighter", "carrier", "system", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.docked(station.id())));
        var order = OrbitalFreightOrder.resupply("carrier", ship.id(), station.id(), "source-hub",
                false, 10, 30, OrbitalFreightOrder.Phase.TO_DESTINATION)
                .loaded(Map.of("steel", 50.0));
        var state = GameState.builder().solarSystems(List.of(new SolarSystem("system", "System", "",
                        0, 0, 0, 1, 1, "yellow", List.of(), List.of())))
                .orbitalStations(List.of(inaccessible)).shipDesigns(List.of(design)).fleets(List.of(fleet))
                .orbitalFreightOrders(List.of(order)).build();

        var advanced = OrbitalFreightOrderProcessor.beforeFleetMovement(state, null);

        assertEquals(50.0, advanced.fleets().getFirst().ships().getFirst().storedCargoKg().get("steel"), 1e-9);
        assertTrue(advanced.orbitalStations().getFirst().storedCargoKg().isEmpty());
        assertEquals(OrbitalFreightOrder.Phase.TO_DESTINATION,
                advanced.orbitalFreightOrders().getFirst().phase());
        assertTrue(advanced.orbitalFreightOrders().getFirst().status().contains("docking service"));
    }

    private OrbitalStation stationWithStorage(String id, Map<String, Double> cargo) {
        var commerce = new StationModule("commerce-" + id, "Commerce", StationModule.TYPE_COMMERCE,
                1, 100, 0, 0, Map.of(), "technician", 0, true);
        var docking = new StationModule("docking-" + id, "Docking port", StationModule.TYPE_DOCKING_PORT,
                1, 100, 0, 0, Map.of(), "technician", 0, true);
        var storage = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("external_ware_storage").module();
        return new OrbitalStation(id, id, "system", "orbit", "emp",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, List.of(commerce, storage, docking), cargo,
                0, 0, 0, 0, 100, 100, "steel", 0, true);
    }

    private CommercialHub market(GameState state, String hubId) {
        return new MarketDemandProcessor().refresh(state, List.of()).stream()
                .filter(hub -> hub.id().equals(hubId)).findFirst().orElseThrow();
    }
}
