package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.habitation.PassengerManifest;
import com.spaceconquest.engine.habitation.PassengerTransitProcessor;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class PassengerPortResupplyTest {
    @Test
    void returningFreighterRestocksPermanentCrewAtDestinationPort() throws Exception {
        Race human = DataModelLoader.loadRaces().stream().filter(race -> race.id().equals("human"))
                .findFirst().orElseThrow();
        OrbitalStation sourceStation = station("source_station");
        OrbitalStation destinationStation = station("destination_station");
        ShipDesign design = new ShipDesign("crew_freighter", "Crewed freighter", "emp",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_crewed_command_capsule"), "steel", 0,
                3_000, 10_000, 0, 0, 1, 0, 0, true, false);
        ShipInstance ship = new ShipInstance("crew_ship", design.id(), "emp", 100, 0, 0,
                Map.of(), 2, human.id(), ShipInstance.MODE_CONSCIOUS, null, null);
        Fleet fleet = new Fleet("crew_fleet", "Crewed freighter", "emp", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.docked(destinationStation.id())));
        PassengerManifest crew = new PassengerManifest(ship.id(), "earth", "earth", human.id(),
                Map.of(25, 2L), false, true);
        CommercialHub source = new CommercialHub("source", sourceStation.id(), 0,
                100_000, 0, 10, Map.of());
        CommercialHub destination = new CommercialHub("destination", destinationStation.id(), 0,
                100_000, 0, 10, Map.of());
        TradeRoute route = new TradeRoute("route", "Crewed return", "emp", source.id(),
                destination.id(), "steel", 10, 0, 1_000, List.of(ship.id()), 0, true,
                TradeRoute.RETURNING, 0);
        Empire owner = new Empire("emp", "Empire", "human", "Individualist",
                1_000_000, 0.1, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        GameState state = GameState.builder().orbitalStations(List.of(sourceStation, destinationStation))
                .commercialHubs(List.of(source, destination)).marketAccounts(List.of(
                        new MarketAccount(destination.id(), 0))).empires(List.of(owner))
                .shipDesigns(List.of(design)).fleets(List.of(fleet)).passengerManifests(List.of(crew))
                .tradeRoutes(List.of(route)).build();
        var leg = TradeLegReadiness.inspect(state, fleet, source);
        assertTrue(Double.isFinite(leg.journeyDays()), leg.explanation());
        Map<String, Double> needed = PassengerTransitProcessor.requiredJourneySupplies(
                state, ship, List.of(human), leg.journeyDays());
        GameState waiting = new LogisticsProcessor().processTradeRoutes(state).state();
        assertTrue(waiting.tradeRoutes().getFirst().status().startsWith("Waiting:"));
        assertTrue(waiting.fleets().getFirst().location().isAt(
                FleetLocation.Site.docked(destinationStation.id())));
        assertTrue(waiting.fleets().getFirst().ships().getFirst().storedCargoKg().isEmpty());

        Map<String, MarketOrder> stock = new HashMap<>();
        needed.forEach((material, kg) -> stock.put(material,
                new MarketOrder(material, kg * 2 + 100, 0, 1, 0)));
        destination = destination.withInventory(0, 100_000, stock);
        state = state.withCommercialHubs(List.of(source, destination));

        GameState returned = new LogisticsProcessor().processTradeRoutes(state).state();
        Fleet updated = returned.fleets().getFirst();
        ShipInstance supplied = updated.ships().getFirst();

        assertTrue(PassengerTransitProcessor.canSustainJourney(returned, updated,
                List.of(human), leg.journeyDays()));
        assertFalse(returned.tradeRoutes().getFirst().status().startsWith("Waiting:"));
        assertTrue(supplied.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum() > 0);
    }

    @Test
    void purchasesOnlyMissingPassengerSuppliesBeforeFreight() throws Exception {
        Race human = DataModelLoader.loadRaces().stream().filter(race -> race.id().equals("human"))
                .findFirst().orElseThrow();
        ShipDesign design = new ShipDesign("crew_freighter", "Crewed freighter", "emp",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_crewed_command_capsule"), "steel", 0,
                3_000, 10_000, 0, 0, 1, 0, 0, true, false);
        ShipInstance ship = new ShipInstance("crew_ship", design.id(), "emp", 100, 0, 0,
                Map.of(), 2, human.id(), ShipInstance.MODE_CONSCIOUS, null, null);
        Fleet fleet = new Fleet("crew_fleet", "Crewed freighter", "emp", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.surface("earth")));
        PassengerManifest manifest = new PassengerManifest(ship.id(), "earth", "mars",
                human.id(), Map.of(25, 2L));
        Planet earth = new Planet("earth", "Earth", "", 1, 9.81, 1, 0,
                12_742, "terrestrial", "breathable", true, 1, List.of(), List.of(), List.of());
        SolarSystem sol = new SolarSystem("sol", "Sol", "", 0, 0, 0,
                1, 1, "Yellow", List.of(earth), List.of());
        GameState base = GameState.builder().solarSystems(List.of(sol))
                .shipDesigns(List.of(design)).fleets(List.of(fleet))
                .passengerManifests(List.of(manifest)).build();
        Map<String, Double> bill = PassengerTransitProcessor.requiredJourneySupplies(
                base, ship, List.of(human), 5);
        String preloadedMaterial = bill.keySet().stream().findFirst().orElseThrow();
        double preloadedKg = bill.get(preloadedMaterial) * 0.25;
        ShipInstance partlySuppliedShip = new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(),
                ship.currentHullHealth(), ship.currentShieldHealth(), ship.currentFuelKg(),
                Map.of(preloadedMaterial, preloadedKg), ship.passengerCount(), ship.passengerRaceId(),
                ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage());
        fleet = fleet.withShips(List.of(partlySuppliedShip));
        base = base.toBuilder().fleets(List.of(fleet)).build();
        Map<String, MarketOrder> orders = new HashMap<>();
        bill.forEach((material, kg) -> orders.put(material,
                new MarketOrder(material, kg * 2 + 1, 0, 1, 0)));
        CommercialHub port = new CommercialHub("earth_port", "earth", 0,
                100_000, 0, 10, orders);
        Empire owner = new Empire("emp", "Empire", "human", "Individualist",
                1_000_000, 0.1, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        GameState state = base.toBuilder().commercialHubs(List.of(port)).empires(List.of(owner))
                .marketAccounts(List.of(new MarketAccount(port.id(), 0))).build();

        var result = PassengerPortResupply.prepare(state, fleet, port, 5);

        assertTrue(result.ready(), result.explanation());
        assertEquals(bill.values().stream().mapToDouble(Double::doubleValue).sum() - preloadedKg,
                result.acquiredKg(), 1e-6);
        assertTrue(PassengerTransitProcessor.canSustainJourney(result.state(),
                result.state().fleets().getFirst(), List.of(human), 5));
        assertTrue(result.state().fleets().getFirst().ships().getFirst().storedCargoKg().values()
                .stream().mapToDouble(Double::doubleValue).sum() < design.maxCargoMassKg());
    }

    private static OrbitalStation station(String id) {
        return new OrbitalStation(id, id, "sol", "earth", "emp",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 10, List.of(), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 1, true);
    }
}
