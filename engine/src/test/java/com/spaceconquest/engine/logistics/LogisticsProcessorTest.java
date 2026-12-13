package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.economy.CorporateValuation;
import com.spaceconquest.engine.galaxy.CommandLinkCoverage;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.FleetProcessor;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class LogisticsProcessorTest {

    @Test void assayedOreRouteMovesPhysicalCompositionAndPaysForTheIncomingGrade() throws Exception {
        var assay = new com.spaceconquest.engine.industry.OreAssay(Map.of("Cu", 25.0, "Fe", 25.0, "O", 50.0));
        var inventory = new com.spaceconquest.engine.industry.OreInventory(List.of(
                new com.spaceconquest.engine.industry.OreLot("copper_ore", "vein", 1000, assay)));
        var sourceStation = station("source_station"); var destinationStation = station("destination_station");
        var source = new CommercialHub("source", sourceStation.id(), 0, 100000, 1000, 10,
                Map.of("copper_ore", new MarketOrder("copper_ore", 1000, 0, 50, 0, inventory)));
        var destination = new CommercialHub("target", destinationStation.id(), 0.10, 100000, 0, 10,
                Map.of("copper_ore", new MarketOrder("copper_ore", 0, 1000, 4, 0)))
                .withTransactionProfitMarginRate(0.10);
        var owner = new Empire("emp", "Empire", "human", "Individualist", 100000, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var design = new ShipDesign("design", "Freighter", "carrier", ShipRole.CARGO_TRANSPORT, "steel", List.of(),
                "steel", 0, 1000, 100, 0, 1, 0, 0, true, false);
        var ship = new ShipInstance("ship", design.id(), "carrier", 100, 0, 100, Map.of());
        var fleet = new Fleet("fleet", "Fleet", "carrier", "sol", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.docked(sourceStation.id())));
        var route = new TradeRoute("route", "Ore route", "carrier", "source", "target", "copper_ore", 100, 0, 1000, List.of("ship"), 0, true);
        var carrier = new Corporation("carrier", "Carrier", "emp", "earth", "TRANSPORT", 100000,
                List.of(), List.of("ship"), List.of());
        var state = GameState.builder().orbitalStations(List.of(sourceStation, destinationStation)).commercialHubs(List.of(source, destination))
                .empires(List.of(owner)).corporations(List.of(carrier)).fleets(List.of(fleet)).shipDesigns(List.of(design)).tradeRoutes(List.of(route))
                .marketAccounts(List.of(new MarketAccount("source", 0), new MarketAccount("target", 100000))).build();
        var processor = new LogisticsProcessor(); var loaded = processor.processTradeRoutes(state).state();
        double carrierCreditsBeforeDelivery = loaded.corporations().getFirst().liquidCapitalReserves();
        var carrying = loaded.fleets().getFirst().ships().getFirst();
        assertEquals(100, carrying.storedCargoKg().get("copper_ore"), 1e-8);
        assertEquals(25, carrying.oreInventory().elementsKg("copper_ore", 100).get("Cu"), 1e-8);
        var arrived = loaded.withFleets(List.of(loaded.fleets().getFirst().withLocation(FleetLocation.at(FleetLocation.Site.docked(destinationStation.id())))));
        var delivered = processor.processTradeRoutes(arrived).state();
        var stock = delivered.commercialHubs().stream().filter(h -> h.id().equals("target")).findFirst().orElseThrow().activeOrders().get("copper_ore");
        assertEquals(100, stock.supplyKg(), 1e-8);
        assertEquals(25, stock.oreInventory().elementsKg("copper_ore", 100).get("Cu"), 1e-8);
        assertEquals(92000, cash(delivered, "target"), 1e-8);
        // Both hubs are in the carrier's home system; an import tariff does not apply.
        assertEquals(100000, delivered.empires().getFirst().treasuryCredits(), 1e-8);
        assertEquals(carrierCreditsBeforeDelivery + 8000,
                delivered.corporations().getFirst().liquidCapitalReserves(), 1e-8);
    }

    @Test
    void routeBuysLocalPropellantAndRecordsItsOperatingCost() {
        OrbitalStation sourceStation = station("station_a");
        OrbitalStation destinationStation = station("station_b");
        CommercialHub source = new CommercialHub("source", sourceStation.id(), 0,
                5_000, 2_100, 10, Map.of(
                "steel", new MarketOrder("steel", 100, 0, 2, 0),
                "rp1_kerosene", new MarketOrder("rp1_kerosene", 1_000, 0, 2, 0),
                "liquid_oxygen", new MarketOrder("liquid_oxygen", 1_000, 0, 2, 0)));
        CommercialHub destination = new CommercialHub("destination", destinationStation.id(),
                0, 5_000, 0, 10, Map.of("steel", new MarketOrder("steel", 0, 100, 5, 1)));
        Corporation corporation = new Corporation("corp", "Carrier", "emp", "earth",
                "TRANSPORT", 1_000, List.of(), List.of("ship"), List.of());
        Empire empire = new Empire("emp", "Empire", "human", "Individualist",
                0, 0.2, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        ShipDesign design = new ShipDesign("design", "Rocket freighter", "corp",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_chemical_rocket"),
                "steel", 0, 1_000, 100, 100, 0, 1, 0, 500_000, true, true);
        Fleet fleet = new Fleet("fleet", "Freighter", "corp", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(new ShipInstance("ship", design.id(),
                "corp", 100, 0, 0, Map.of())),
                FleetLocation.at(FleetLocation.Site.docked(sourceStation.id())));
        TradeRoute route = new TradeRoute("route", "Route", "corp", source.id(),
                destination.id(), "steel", 20, 0, 100, List.of("ship"), 0, true);
        GameState state = GameState.builder().orbitalStations(List.of(sourceStation,
                        destinationStation)).commercialHubs(List.of(source, destination))
                .marketAccounts(List.of(new MarketAccount(source.id(), 0),
                        new MarketAccount(destination.id(), 100)))
                .corporations(List.of(corporation)).empires(List.of(empire))
                .shipDesigns(List.of(design)).fleets(List.of(fleet))
                .tradeRoutes(List.of(route)).build();
        var preview = TradeLegReadiness.prepare(state, fleet, destination);
        var readiness = TradeLegReadiness.inspect(preview, preview.fleets().getFirst(), destination);
        assertTrue(readiness.ready(), readiness.explanation());
        GameState moved = new LogisticsProcessor().processTradeRoutes(state).state();
        assertTrue(moved.fleets().getFirst().location().inTransit(), moved.tradeRoutes().getFirst().status());
        assertTrue(moved.fleets().getFirst().ships().getFirst().currentFuelKg() > 0.0);
        assertTrue(moved.commercialHubs().getFirst().activeOrders()
                .get("rp1_kerosene").supplyKg() < 1_000.0);
        assertTrue(moved.commercialHubs().getFirst().activeOrders()
                .get("liquid_oxygen").supplyKg() < 1_000.0);
        assertTrue(moved.tradeRoutes().getFirst().dailyOperatingResultCredits() < 0.0);
        assertEquals(moved.tradeRoutes().getFirst().dailyOperatingResultCredits(),
                moved.tradeRoutes().getFirst().cumulativeOperatingResultCredits(), 0.001);
        assertTrue(moved.corporations().getFirst().liquidCapitalReserves() < 960.0);
        CommercialHub drySource = new CommercialHub(source.id(), source.entityId(),
                source.transactionTariffRate(), source.storageCapacityKg(), 1_100, 10,
                Map.of("steel", new MarketOrder("steel", 100, 0, 2, 0),
                        "rp1_kerosene", new MarketOrder("rp1_kerosene", 1_000, 0, 2, 0)));
        GameState blocked = new LogisticsProcessor().processTradeRoutes(state.withCommercialHubs(
                List.of(drySource, destination))).state();
        assertTrue(blocked.fleets().getFirst().location().isAt(
                FleetLocation.Site.docked(sourceStation.id())));
        assertEquals(0, blocked.tradeRoutes().getFirst().onboardKg(), 0.001);
        assertEquals(state.corporations(), blocked.corporations());
        assertEquals(drySource, blocked.commercialHubs().getFirst());
    }

    @Test
    void deliveryKeepsPassengerProvisionsWhenTheyShareFreightMaterial() throws Exception {
        var sourceStation = station("source_station");
        var destinationStation = station("destination_station");
        var human = com.spaceconquest.engine.DataModelLoader.loadRaces().stream()
                .filter(race -> race.id().equals("human")).findFirst().orElseThrow();
        String water = com.spaceconquest.engine.economy.HouseholdWaterPolicy.load().potableMaterialId();
        var source = new CommercialHub("source", sourceStation.id(), 0, 10_000, 0, 10,
                Map.of(water, new MarketOrder(water, 0, 0, 1, 0)));
        var destination = new CommercialHub("destination", destinationStation.id(), 0,
                10_000, 0, 10, Map.of(water, new MarketOrder(water, 0, 100, 2, 0)));
        var empire = new Empire("emp", "Empire", "human", "Individualist",
                100_000, 0, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var design = new ShipDesign("crew_freighter", "Crewed freighter", "emp",
                ShipRole.CARGO_TRANSPORT, "steel", List.of(), "steel", 0,
                1_000, 100, 0, 0, 1, 0, 0, true, false);
        var ship = new ShipInstance("crew_ship", design.id(), "emp", 100, 0, 0,
                Map.of(water, 100.0), 2, human.id(), ShipInstance.MODE_CONSCIOUS, null, null);
        var fleet = new Fleet("crew_fleet", "Crewed freighter", "emp", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.docked(destinationStation.id())));
        var manifest = Map.of(water, new TradeCargo(10, 20));
        var route = new TradeRoute("route", "Water freight", "emp", source.id(), destination.id(),
                water, 10, 0, 1_000, List.of(ship.id()), 0, true, TradeRoute.DELIVERING,
                10, 20, 0, 0, false, "", manifest);
        var state = GameState.builder().orbitalStations(List.of(sourceStation, destinationStation))
                .commercialHubs(List.of(source, destination)).empires(List.of(empire))
                .shipDesigns(List.of(design)).fleets(List.of(fleet))
                .passengerManifests(List.of(new com.spaceconquest.engine.habitation.PassengerManifest(
                        ship.id(), "earth", "mars", human.id(), Map.of(25, 2L))))
                .tradeRoutes(List.of(route)).marketAccounts(List.of(new MarketAccount(source.id(), 0),
                        new MarketAccount(destination.id(), 100_000))).build();

        var delivered = new LogisticsProcessor().processTradeRoutes(state).state();

        assertEquals(90, delivered.fleets().getFirst().ships().getFirst()
                .storedCargoKg().get(water), 1e-8);
        assertEquals(10, delivered.commercialHubs().stream().filter(hub -> hub.id().equals(destination.id()))
                .findFirst().orElseThrow().activeOrders().get(water).supplyKg(), 1e-8);
    }

    @Test
    void orbitalPickupRequiresFuelBeforeFreightIsLoaded() {
        Planet earth = new Planet("earth", "Earth", "", 1, 9.81, 1, 0,
                12_742, "terrestrial", "breathable", true, 1, List.of(), List.of(), List.of());
        Planet mars = new Planet("mars", "Mars", "", 1, 3.71, 1, 0,
                6_779, "terrestrial", "none", false, 1, List.of(), List.of(), List.of());
        SolarSystem sol = new SolarSystem("sol", "Sol", "", 0, 0, 0,
                1, 1, "Yellow", List.of(earth, mars), List.of());
        CommercialHub origin = new CommercialHub("earth_market", "earth", 0,
                3_000_000, 2_000_100, 10, Map.of(
                "steel", new MarketOrder("steel", 100, 0, 1, 0),
                "rp1_kerosene", new MarketOrder("rp1_kerosene", 1_000_000, 0, 1, 0),
                "liquid_oxygen", new MarketOrder("liquid_oxygen", 1_000_000, 0, 1, 0)));
        CommercialHub destination = new CommercialHub("mars_market", "mars", 0,
                1_000, 0, 10, Map.of("steel", new MarketOrder("steel", 0, 100, 1, 0)));
        Empire empire = new Empire("emp", "Empire", "human", "Individualist",
                1_000_000_000, 0.1, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        ShipDesign design = new ShipDesign("rocket_freighter", "Rocket freighter", "emp",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_chemical_rocket"), "steel",
                0, 1_000, 100, 100, 0, 1, 0, 500_000, true, true);
        ShipInstance ship = new ShipInstance("ship", design.id(), "emp", 100, 0, 0, Map.of());
        Fleet fleet = new Fleet("fleet", "Freighter", "emp", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.orbit("earth")));
        TradeRoute route = new TradeRoute("route", "Earth to Mars", "emp", origin.id(),
                destination.id(), "steel", 20, 0, 1_000, List.of(ship.id()), 0, true);
        GameState state = GameState.builder().solarSystems(List.of(sol))
                .commercialHubs(List.of(origin, destination)).empires(List.of(empire))
                .industrialFacilities(List.of(new IndustrialFacility("terminal", "earth",
                        "cargo_terminal", "emp", IndustrialFacility.PUBLIC_STATE,
                        1, 50, "technician", false, 0.0)))
                .industryAccounts(List.of(com.spaceconquest.engine.industry.IndustryAccount.empty("terminal")
                        .withPaidWorkers(50)))
                .marketAccounts(List.of(new MarketAccount(origin.id(), 0),
                        new MarketAccount(destination.id(), 1_000)))
                .shipDesigns(List.of(design)).fleets(List.of(fleet)).tradeRoutes(List.of(route)).build();

        GameState waiting = new LogisticsProcessor().processTradeRoutes(state).state();

        assertEquals(0, waiting.tradeRoutes().getFirst().onboardKg(), 1e-6);
        assertEquals(TradeRoute.LOADING, waiting.tradeRoutes().getFirst().phase());
        assertTrue(waiting.tradeRoutes().getFirst().status().startsWith("Waiting:"));
        assertEquals(state.commercialHubs(), waiting.commercialHubs());
        assertEquals(state.marketAccounts(), waiting.marketAccounts());
        assertEquals(0, waiting.fleets().getFirst().ships().getFirst().currentFuelKg(), 1e-6);

        Fleet onPad = fleet.withLocation(FleetLocation.at(FleetLocation.Site.surface("earth")));
        GameState prepared = TradeLegReadiness.prepare(state.withFleets(List.of(onPad)), onPad, destination);
        Fleet fueled = prepared.fleets().getFirst();
        assertTrue(TradeLegReadiness.inspect(prepared, fueled, destination).ready());
        GameState inOrbit = prepared.withFleets(List.of(fueled.withLocation(
                FleetLocation.at(FleetLocation.Site.orbit("earth")))));
        LogisticsProcessor processor = new LogisticsProcessor();
        var basket = processor.previewBasket(inOrbit, route, Map.of("steel", 20.0));
        assertNotNull(basket);
        assertEquals(20, basket.route().onboardKg(), 0.001);
        GameState loaded = processor.processTradeRoutes(inOrbit).state();
        assertEquals(20, loaded.tradeRoutes().getFirst().onboardKg(), 0.001);
        assertTrue(loaded.fleets().getFirst().location().inTransit());
        assertTrue(loaded.fleets().getFirst().ships().getFirst().currentFuelKg()
                <= fueled.ships().getFirst().currentFuelKg() + 1e-6);
    }

    @Test
    void tradeReadinessRejectsPassengerTripWithoutOwnerSupplies() throws Exception {
        var human = com.spaceconquest.engine.DataModelLoader.loadRaces().stream()
                .filter(race -> race.id().equals("human")).findFirst().orElseThrow();
        ShipDesign design = new ShipDesign("crew_design", "Crewed freighter", "owner",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_crewed_command_capsule"),
                "steel", 0, 1_000, 100, 0, 0, 1, 0, 0, true, false);
        ShipInstance ship = new ShipInstance("crew_ship", design.id(), "owner", 100, 0, 0,
                Map.of(), 2, human.id(), ShipInstance.MODE_CONSCIOUS, null, null);
        Fleet fleet = new Fleet("crew_fleet", "Crewed freighter", "owner", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(ship));
        GameState state = GameState.builder().shipDesigns(List.of(design)).fleets(List.of(fleet))
                .passengerManifests(List.of(new com.spaceconquest.engine.habitation.PassengerManifest(
                        ship.id(), "earth", "mars", human.id(), Map.of(25, 2L)))).build();

        var readiness = TradeArrivalReadiness.inspect(state, fleet, fleet, null, 5);

        assertFalse(readiness.ready());
        assertTrue(readiness.explanation().contains("passenger"));
    }

    @Test
    void loadingFreighterIsPulledTowardTheBestPricedMarket() {
        OrbitalStation sourceStation = station("station_a");
        OrbitalStation lowPriceStation = station("station_b");
        OrbitalStation premiumStation = station("station_c");
        CommercialHub source = new CommercialHub("source", sourceStation.id(), 0,
                5_000, 500, 10, Map.of("steel", new MarketOrder("steel", 100, 0, 2, 0),
                "gold", new MarketOrder("gold", 100, 0, 3, 0)));
        CommercialHub lowPrice = new CommercialHub("low", lowPriceStation.id(), 0,
                5_000, 0, 10, Map.of("steel", new MarketOrder("steel", 0, 20, 3, 0)));
        CommercialHub premium = new CommercialHub("premium", premiumStation.id(), 0,
                5_000, 0, 10, Map.of("steel", new MarketOrder("steel", 0, 100, 10, 1),
                "gold", new MarketOrder("gold", 0, 100, 20, 1)));
        Corporation corporation = new Corporation("corp", "Carrier", "emp", "earth",
                "TRANSPORT", 1_000, List.of(), List.of("ship"), List.of());
        Empire empire = new Empire("emp", "Empire", "human", "Individualist",
                0, 0.2, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        ShipDesign design = new ShipDesign("design", "Freighter", "corp",
                ShipRole.CARGO_TRANSPORT, "steel", List.of(), "steel", 0,
                1_000, 100, 0, 1, 0, 0, true, true);
        Fleet fleet = new Fleet("fleet", "Freighter", "corp", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(new ShipInstance("ship", "design",
                "corp", 100, 0, 100, Map.of())),
                FleetLocation.at(FleetLocation.Site.docked(sourceStation.id())));
        TradeRoute route = new TradeRoute("route", "Steel route", "corp", source.id(),
                lowPrice.id(), "steel", 20, 0, 100, List.of("ship"), 0, true);
        GameState state = GameState.builder().orbitalStations(List.of(sourceStation,
                        lowPriceStation, premiumStation)).commercialHubs(List.of(source, lowPrice, premium))
                .marketAccounts(List.of(new MarketAccount(source.id(), 0),
                        new MarketAccount(lowPrice.id(), 1_000), new MarketAccount(premium.id(), 1_000)))
                .corporations(List.of(corporation)).empires(List.of(empire))
                .shipDesigns(List.of(design)).fleets(List.of(fleet)).tradeRoutes(List.of(route)).build();

        GameState loaded = new LogisticsProcessor().processTradeRoutes(state).state();
        assertEquals("premium", loaded.tradeRoutes().getFirst().destinationEntityId());
        assertEquals("gold", loaded.tradeRoutes().getFirst().materialId());
        assertEquals(20.0, loaded.fleets().getFirst().ships().getFirst()
                .storedCargoKg().get("gold"), 0.001);
        assertTrue(loaded.fleets().getFirst().location().inTransit());
    }

    @Test
    void corporateCarrierBuysStockAndWaitsForDestinationCash() {
        OrbitalStation sourceStation = station("station_a");
        OrbitalStation destinationStation = station("station_b");
        CommercialHub source = new CommercialHub("source", sourceStation.id(), 0,
                1_000, 100, 10, Map.of("steel", new MarketOrder("steel", 100, 0, 2, 0)));
        CommercialHub destination = new CommercialHub("destination", destinationStation.id(), 0.02,
                1_000, 0, 10, Map.of("steel", new MarketOrder("steel", 0, 20, 5, 1)));
        Corporation corporation = new Corporation("corp", "Carrier", "emp", "earth",
                "TRANSPORT", 1_000, List.of(), List.of("ship"), List.of());
        Empire empire = new Empire("emp", "Empire", "human", "Individualist",
                0, 0.2, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        ShipDesign design = new ShipDesign("design", "Freighter", "corp",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_uncrewed_control_module"), "steel", 0,
                1_000, 100, 0, 1, 0, 0, true, true);
        Fleet fleet = new Fleet("fleet", "Freighter", "corp", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(new ShipInstance("ship", "design",
                "corp", 1_000, 0, 100, Map.of())),
                FleetLocation.at(FleetLocation.Site.docked(sourceStation.id())));
        TradeRoute route = new TradeRoute("route", "Paid route", "corp", source.id(),
                destination.id(), "steel", 20, 0, 100, List.of("ship"), 0, true);
        GameState state = GameState.builder().orbitalStations(List.of(sourceStation,
                        destinationStation)).commercialHubs(List.of(source, destination))
                .marketAccounts(List.of(new MarketAccount(source.id(), 0),
                        new MarketAccount(destination.id(), 80)))
                .corporations(List.of(corporation)).empires(List.of(empire))
                .shipDesigns(List.of(design)).fleets(List.of(fleet))
                .tradeRoutes(List.of(route)).build();
        assertFalse(CommandLinkCoverage.canReceiveOrders(state, fleet),
                "This active autonomous freighter has no command relay");
        double openingNetWorth = CorporateValuation.value(state, corporation).netWorthCredits();
        double openingCredits = trackedCredits(state);
        double openingSteel = trackedMaterial(state, "steel");
        LogisticsProcessor processor = new LogisticsProcessor();
        GameState loaded = processor.processTradeRoutes(state).state();
        assertEquals(958, loaded.corporations().getFirst().liquidCapitalReserves(), 0.001);
        assertEquals(42, cash(loaded, source.id()), 0.001);
        assertEquals(42, loaded.tradeRoutes().getFirst().onboardCostCredits(), 0.001);
        assertEquals(openingNetWorth, CorporateValuation.value(loaded,
                loaded.corporations().getFirst()).netWorthCredits(), 0.001);
        assertEquals(openingCredits, trackedCredits(loaded), 0.001);
        assertEquals(openingSteel, trackedMaterial(loaded, "steel"), 0.001);
        GameState arrived = loaded.withFleets(new FleetProcessor().processFleetMovements(
                loaded.fleets(), List.of(), List.of()));
        // A competing purchase spends buyer cash after departure, paying the source hub.
        arrived = arrived.withMarketAccounts(List.of(new MarketAccount(source.id(), cash(arrived, source.id()) + 40),
                new MarketAccount(destination.id(), 40)));
        GameState partlySold = processor.processTradeRoutes(arrived).state();
        assertEquals(10, partlySold.tradeRoutes().getFirst().onboardKg(), 0.001);
        assertEquals(21, partlySold.tradeRoutes().getFirst().onboardCostCredits(), 0.001);
        assertEquals(19.0, partlySold.tradeRoutes().getFirst().dailyOperatingResultCredits(), 0.001);
        assertEquals(998.0, partlySold.corporations().getFirst().liquidCapitalReserves(), 0.001);
        assertEquals(0, cash(partlySold, destination.id()), 0.001);
        assertEquals(openingNetWorth + 19.0, CorporateValuation.value(partlySold,
                partlySold.corporations().getFirst()).netWorthCredits(), 0.001);
        assertEquals(openingCredits, trackedCredits(partlySold), 0.001);
        assertEquals(openingSteel, trackedMaterial(partlySold, "steel"), 0.001);
        GameState stalled = processor.processTradeRoutes(partlySold).state();
        assertEquals(10, stalled.tradeRoutes().getFirst().onboardKg(), 0.001);
        assertEquals(0, stalled.tradeRoutes().getFirst().dailyOperatingResultCredits(), 0.001);
        GameState funded = stalled.withMarketAccounts(List.of(
                new MarketAccount(source.id(), cash(stalled, source.id())),
                new MarketAccount(destination.id(), 40)));
        GameState completed = processor.processTradeRoutes(funded).state();
        assertEquals(20, completed.tradeRoutes().getFirst().totalVolumeMovedKg(), 0.001);
        assertEquals(38.0, completed.tradeRoutes().getFirst().cumulativeOperatingResultCredits(), 0.001);
        assertEquals(0, completed.tradeRoutes().getFirst().onboardKg(), 0.001);
        assertEquals(0, completed.fleets().getFirst().ships().getFirst().storedCargoKg()
                .get("steel"), 0.001);
        assertEquals(openingCredits + 40, trackedCredits(completed), 0.001);
        assertEquals(openingSteel, trackedMaterial(completed, "steel"), 0.001);
        Corporation shortOfCash = new Corporation("corp", "Carrier", "emp", "earth",
                "TRANSPORT", 30, List.of(), List.of("ship"), List.of());
        GameState limited = processor.processTradeRoutes(state.withCorporations(
                List.of(shortOfCash))).state();
        assertEquals(30 / 2.1, limited.tradeRoutes().getFirst().onboardKg(), 0.001);
        assertEquals(0, limited.corporations().getFirst().liquidCapitalReserves(), 0.001);
    }

    private OrbitalStation station(String id) {
        return new OrbitalStation(id, id, "sol", "earth", "emp",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 10, List.of(), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 1, true);
    }

    private double cash(GameState state, String hubId) {
        return state.marketAccounts().stream().filter(account -> hubId.equals(account.hubId()))
                .mapToDouble(MarketAccount::unsettledSalesCredits).findFirst().orElse(0.0);
    }

    private double trackedCredits(GameState state) {
        return state.empires().stream().mapToDouble(Empire::treasuryCredits).sum()
                + state.corporations().stream().mapToDouble(Corporation::liquidCapitalReserves).sum()
                + state.marketAccounts().stream().mapToDouble(MarketAccount::unsettledSalesCredits).sum();
    }

    private double trackedMaterial(GameState state, String materialId) {
        return state.commercialHubs().stream().mapToDouble(hub -> hub.activeOrders()
                .getOrDefault(materialId, new MarketOrder(materialId, 0, 0, 0, 0))
                .supplyKg()).sum() + state.fleets().stream().flatMap(fleet -> fleet.ships().stream())
                .mapToDouble(ship -> ship.storedCargoKg().getOrDefault(materialId, 0.0)).sum();
    }

    @Test
    void physicalRouteMovesRealCargoOnlyAfterArrivalAndChargesLift() {
        Planet earth = new Planet("earth", "Earth", "", 1, 9.81, 1, 0,
                12_742, "terrestrial", "breathable", true, 1,
                List.of(), List.of(), List.of());
        Planet mars = new Planet("mars", "Mars", "", 1, 3.71, 1, 0,
                6_779, "terrestrial", "none", false, 1,
                List.of(), List.of(), List.of());
        SolarSystem sol = new SolarSystem("sol", "Sol", "", 0, 0, 0,
                1, 1, "Yellow", List.of(earth, mars), List.of());
        CommercialHub origin = new CommercialHub("hub_earth", "earth", 0,
                3_000_000, 2_000_100, 10, Map.of("steel", new MarketOrder("steel", 100, 0, 1, 0),
                "rp1_kerosene", new MarketOrder("rp1_kerosene", 1_000_000, 0, 1, 0),
                "liquid_oxygen", new MarketOrder("liquid_oxygen", 1_000_000, 0, 1, 0)));
        CommercialHub destination = new CommercialHub("hub_mars", "mars", 0.02,
                1_000, 0, 10, Map.of("steel", new MarketOrder("steel", 0, 100, 1, 0)));
        Empire empire = new Empire("emp", "Empire", "human", "Individualist",
                1_000_000_000, 0.1, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        ShipDesign design = new ShipDesign("cargo_design", "Cargo", "emp",
                ShipRole.CARGO_TRANSPORT, "steel", List.of(), "steel", 0,
                1_000, 100, 0, 1, 0, 0, true, false);
        ShipInstance ship = new ShipInstance("ship", design.id(), "emp",
                100, 0, 100, Map.of());
        Fleet fleet = new Fleet("fleet", "Freighter", "emp", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.surface("earth")));
        TradeRoute route = new TradeRoute("route", "Earth to Mars", "emp", origin.id(),
                destination.id(), "steel", 20, 0, 1_000, List.of(ship.id()), 0, true);
        GameState state = GameState.builder().solarSystems(List.of(sol))
                .commercialHubs(List.of(origin, destination)).empires(List.of(empire))
                .industrialFacilities(List.of(new IndustrialFacility("terminal", "earth",
                        "cargo_terminal", "emp", IndustrialFacility.PUBLIC_STATE,
                        1, 50, "technician", false, 0.0)))
                .industryAccounts(List.of(com.spaceconquest.engine.industry.IndustryAccount.empty("terminal").withPaidWorkers(50)))
                .marketAccounts(List.of(new MarketAccount(origin.id(), 0),
                        new MarketAccount(destination.id(), 1_000)))
                .shipDesigns(List.of(design)).fleets(List.of(fleet))
                .tradeRoutes(List.of(route)).build();
        LogisticsProcessor processor = new LogisticsProcessor();
        GameState dispatched = processor.processTradeRoutes(state).state();
        Empire poor = new Empire(empire.id(), empire.name(), empire.raceId(), empire.societyStructure(), 10,
                empire.corporateTaxRate(), empire.controlledSystemIds(), empire.ministries(),
                empire.systemGovernorAssignments(), empire.unlockedTechIds(), empire.activeShipDesignIds());
        GameState unfunded = state.toBuilder().empires(List.of(poor)).build();
        GameState waiting = processor.processTradeRoutes(unfunded).state();
        assertEquals(unfunded.fleets(), waiting.fleets());
        assertEquals(unfunded.commercialHubs(), waiting.commercialHubs());
        assertEquals(10, waiting.empires().getFirst().treasuryCredits());
        assertEquals(trackedCredits(state), trackedCredits(dispatched), 0.001);
        assertEquals(trackedMaterial(state, "steel"), trackedMaterial(dispatched, "steel"), 0.001);
        assertEquals(80, dispatched.commercialHubs().getFirst().activeOrders()
                .get("steel").supplyKg(), 0.001);
        assertEquals(0, dispatched.commercialHubs().get(1).activeOrders()
                .get("steel").supplyKg(), 0.001);
        assertEquals(20, dispatched.fleets().getFirst().ships().getFirst()
                .storedCargoKg().get("steel"), 0.001);
        assertEquals(empire.treasuryCredits() - dispatched.empires().getFirst()
                .treasuryCredits(), dispatched.marketAccounts().stream().filter(account ->
                origin.id().equals(account.hubId())).findFirst().orElseThrow()
                .unsettledSalesCredits(), 0.001);
        assertTrue(dispatched.tradeRoutes().getFirst().onboardCostCredits() > 20);
        assertTrue(dispatched.fleets().getFirst().location().inTransit());
        assertTrue(dispatched.empires().getFirst().treasuryCredits() < empire.treasuryCredits());

        FleetProcessor movement = new FleetProcessor();
        GameState ascending = dispatched.withFleets(movement.processFleetMovements(
                dispatched.fleets(), List.of(), List.of()));
        assertTrue(ascending.fleets().getFirst().location()
                .isAt(FleetLocation.Site.orbit("earth")));
        GameState enroute = processor.processTradeRoutes(ascending).state();
        GameState halfway = enroute.withFleets(movement.processFleetMovements(
                enroute.fleets(), List.of(), List.of()));
        assertEquals(0.5, halfway.fleets().getFirst().location().progress(), 0.001);
        assertEquals(0, processor.processTradeRoutes(halfway).deliveredKg(), 0.001);
        GameState arrived = halfway.withFleets(movement.processFleetMovements(
                halfway.fleets(), List.of(), List.of()));
        LogisticsProcessor.FreightResult delivery = processor.processTradeRoutes(arrived);
        assertEquals(trackedCredits(state), trackedCredits(delivery.state()), 0.001);
        assertEquals(trackedMaterial(state, "steel"), trackedMaterial(delivery.state(), "steel"), 0.001);
        assertEquals(20, delivery.deliveredKg(), 0.001);
        assertEquals(20, delivery.state().commercialHubs().get(1).activeOrders()
                .get("steel").supplyKg(), 0.001);
        assertEquals(0, delivery.state().fleets().getFirst().ships().getFirst()
                .storedCargoKg().get("steel"), 0.001);
        assertEquals(984, delivery.state().marketAccounts().stream().filter(account ->
                destination.id().equals(account.hubId())).findFirst().orElseThrow()
                .unsettledSalesCredits(), 0.001);
        assertEquals(16 - dispatched.tradeRoutes().getFirst().onboardCostCredits(),
                delivery.state().tradeRoutes().getFirst().dailyOperatingResultCredits(), 0.001);

        GameState noFreighter = state.withFleets(List.of());
        assertEquals(0, processor.processTradeRoutes(noFreighter).deliveredKg(), 0.001);
        assertEquals(100, processor.processTradeRoutes(noFreighter).state()
                .commercialHubs().getFirst().activeOrders().get("steel").supplyKg(), 0.001);
    }

    @Test
    void loadingRespectsMinimumSourceThresholdAndDestinationCapacity() {
        LogisticsProcessor processor = new LogisticsProcessor();
        OrbitalStation sourceStation = station("source_station");
        OrbitalStation destinationStation = station("destination_station");
        CommercialHub source = new CommercialHub("hub_earth", sourceStation.id(), 0,
                5_000, 1_200, 10, Map.of("refined_iron",
                new MarketOrder("refined_iron", 1_200, 0, 1, 0)));
        CommercialHub destination = new CommercialHub("hub_mars", destinationStation.id(), 0,
                10_000, 9_500, 10, Map.of("refined_iron",
                new MarketOrder("refined_iron", 9_500, 10_000, 10, 0.5)));
        Empire empire = new Empire("emp", "Empire", "human", "Individualist",
                10_000, 0.1, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        ShipDesign design = new ShipDesign("design", "Freighter", "emp",
                ShipRole.CARGO_TRANSPORT, "steel", List.of(), "steel", 0,
                1_000, 100, 0, 1, 0, 0, true, false);
        Fleet fleet = new Fleet("fleet", "Freighter", "emp", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(new ShipInstance("ship", design.id(),
                "emp", 100, 0, 100, Map.of())),
                FleetLocation.at(FleetLocation.Site.docked(sourceStation.id())));
        TradeRoute route = new TradeRoute("route", "Restricted iron transfer", "emp",
                source.id(), destination.id(), "refined_iron", 1_000, 1_000,
                9_600, List.of("ship"), 0, true);
        GameState state = GameState.builder().orbitalStations(List.of(sourceStation,
                        destinationStation)).commercialHubs(List.of(source, destination))
                .marketAccounts(List.of(new MarketAccount(source.id(), 0),
                        new MarketAccount(destination.id(), 10_000)))
                .empires(List.of(empire)).shipDesigns(List.of(design)).fleets(List.of(fleet))
                .tradeRoutes(List.of(route)).build();

        GameState loaded = processor.processTradeRoutes(state).state();

        assertEquals(TradeRoute.DELIVERING, loaded.tradeRoutes().getFirst().phase());
        assertEquals(100, loaded.tradeRoutes().getFirst().onboardKg(), 0.001);
        assertEquals(1_100, loaded.commercialHubs().stream()
                .filter(hub -> source.id().equals(hub.id())).findFirst().orElseThrow()
                .activeOrders().get("refined_iron").supplyKg(), 0.001);
        assertEquals(9_500, loaded.commercialHubs().stream()
                .filter(hub -> destination.id().equals(hub.id())).findFirst().orElseThrow()
                .activeOrders().get("refined_iron").supplyKg(), 0.001);
    }
}
