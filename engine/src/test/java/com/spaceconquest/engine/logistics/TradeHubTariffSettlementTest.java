package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.IndustryMarketProcessor;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.market.MarketHubPricing;
import com.spaceconquest.engine.ship.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TradeHubTariffSettlementTest {
    @Test
    void sourceTariffCanMakeAPreviouslyProfitableRoamingRouteUnprofitable() {
        var untaxed = foreignCarrierState(0.0);
        var taxed = foreignCarrierState(.99);
        var route = untaxed.tradeRoutes().getFirst();

        var untaxedQuote = TradeShipmentSizing.quote(untaxed, route, 20);
        var taxedQuote = TradeShipmentSizing.quote(taxed, taxed.tradeRoutes().getFirst(), 20);

        assertNotNull(untaxedQuote);
        assertTrue(untaxedQuote.profit() > 0);
        assertNotNull(taxedQuote);
        assertTrue(taxedQuote.profit() < 0);
        assertNull(TradeShipmentSizing.choose(taxed, taxed.tradeRoutes().getFirst(), 20));
    }

    @Test
    void freighterPaysSourceGovernmentTariffOnImportedCargo() {
        var seller = empire("seller", 1_000, List.of("other"));
        var government = empire("government", 5_000, List.of("sol"));
        var sourceStation = station("source_station");
        var destinationStation = station("destination_station");
        var source = new CommercialHub("source", sourceStation.id(), .10, 1_000,
                100, 10, Map.of("steel", new MarketOrder("steel", 100, 0, 2, 0)));
        var destination = new CommercialHub("destination", destinationStation.id(), 0,
                1_000, 0, 10, Map.of("steel", new MarketOrder("steel", 0, 20, 4, 0)));
        var carrier = new Corporation("carrier", "Carrier", "seller", "other", "TRANSPORT",
                1_000, List.of(), List.of("ship"), List.of());
        var design = new ShipDesign("cargo-design", "Cargo ship", "carrier", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(), "steel", 0, 1_000, 100, 0, 0, 0, 0, 0, true, false);
        var ship = new ShipInstance("ship", design.id(), "carrier", 100, 0, 0, Map.of());
        var fleet = new Fleet("fleet", "Freighter", "carrier", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.docked(sourceStation.id())));
        var route = new TradeRoute("route", "Import steel", "carrier", source.id(), destination.id(),
                "steel", 20, 0, 1_000, List.of(ship.id()), 0, true);
        var state = GameState.builder().orbitalStations(List.of(sourceStation, destinationStation))
                .commercialHubs(List.of(source, destination)).empires(List.of(seller, government))
                .corporations(List.of(carrier)).shipDesigns(List.of(design)).fleets(List.of(fleet))
                .tradeRoutes(List.of(route)).marketAccounts(List.of(new MarketAccount(source.id(), 0),
                        new MarketAccount(destination.id(), 1_000))).build();

        var loaded = new LogisticsProcessor().processTradeRoutes(state).state();

        assertEquals(20, loaded.tradeRoutes().getFirst().onboardKg(), 1e-6);
        assertEquals(46.2, loaded.tradeRoutes().getFirst().onboardCostCredits(), 1e-6);
        assertEquals(953.8, loaded.corporations().stream().filter(item -> item.id().equals("carrier"))
                .mapToDouble(Corporation::liquidCapitalReserves).findFirst().orElseThrow(), 1e-6);
        assertEquals(5_004.2, balance(loaded, "government"), 1e-6);
        assertEquals(42, loaded.marketAccounts().stream().filter(account -> account.hubId().equals(source.id()))
                .findFirst().orElseThrow().unsettledSalesCredits(), 1e-6);
    }

    @Test
    void destinationMarginIsIncludedInTariffAndTariffGoesToGoverningEmpire() {
        var seller = empire("seller", 1_000, List.of());
        var government = empire("government", 5_000, List.of("sol"));
        var planet = new Planet("earth", "Earth", "", 1, 9.81, 0, 0, 1,
                "TERRESTRIAL", "BREATHABLE", true, .5, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1,
                "Yellow", List.of(planet), List.of());
        var order = new MarketOrder("purified_water", 0, 100, 8, 1);
        var hub = new CommercialHub("destination", "earth", .05, 1_000, 0, 10,
                Map.of("purified_water", order)).withTransactionProfitMarginRate(.10);
        var design = new ShipDesign("cargo-design", "Cargo ship", "seller", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(), "steel", 0, 1_000, 1_000, 0, 0, 0, 0, 0, true, false);
        var ship = new ShipInstance("ship", design.id(), "seller", 100, 0, 0,
                Map.of("purified_water", 100.0), 0, "", ShipInstance.MODE_CONSCIOUS, ShipPowerState.empty());
        var fleet = new Fleet("fleet", "Freighter", "seller", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.surface("earth")));
        var route = new TradeRoute("route", "Delivery", "seller", "origin", "destination",
                "purified_water", 100, 0, 1_000, List.of("ship"), 0, true, TradeRoute.DELIVERING,
                100, 0, 0, 0, false, "", Map.of("purified_water", new TradeCargo(100, 0)));
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(seller, government))
                .shipDesigns(List.of(design)).fleets(List.of(fleet)).commercialHubs(List.of(hub))
                .marketAccounts(List.of(new MarketAccount("destination", 10_000))).tradeRoutes(List.of(route)).build();

        double postedBid = com.spaceconquest.engine.market.OrePricing.bidPrice(hub, "purified_water",
                com.spaceconquest.engine.industry.OreAssay.standard("purified_water"));
        double sale = postedBid * IndustryMarketProcessor.WHOLESALE_SHARE * 100;
        double tariff = MarketHubPricing.buyerPrice(hub, postedBid) * 100 * hub.transactionTariffRate();
        var delivered = new LogisticsProcessor().processTradeRoutes(state).state();

        assertEquals(1_000 + sale - tariff, balance(delivered, "seller"), 1e-6);
        assertEquals(5_000 + tariff, balance(delivered, "government"), 1e-6);
        assertEquals(10_000 - sale, delivered.marketAccounts().getFirst().unsettledSalesCredits(), 1e-6);
    }

    private Empire empire(String id, double credits, List<String> systems) {
        return new Empire(id, id, "human", "Individualist", credits, 0,
                systems, List.of(), Map.of(), List.of(), List.of());
    }

    private GameState foreignCarrierState(double sourceTariff) {
        var state = new RoamingTradePlannerTest().state(false, true);
        var source = state.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(source.activeOrders());
        orders.put("steel", new MarketOrder("steel", 100, 0, 10, 0));
        source = new CommercialHub(source.id(), source.entityId(), sourceTariff,
                source.storageCapacityKg(), source.currentStoredWeightKg(), source.logisticsRangeUnits(), orders)
                .withTransactionProfitMarginRate(source.transactionProfitMarginRate());
        var originalDesign = state.shipDesigns().getFirst();
        var design = new ShipDesign(originalDesign.id(), originalDesign.name(), "carrier", originalDesign.role(),
                originalDesign.hullMaterialId(), originalDesign.equippedModuleIds(), originalDesign.armorMaterialId(),
                originalDesign.armorThicknessCm(), originalDesign.totalDryMassKg(), originalDesign.maxCargoMassKg(),
                originalDesign.fuelCapacityKg(), originalDesign.powerBalanceKw(), originalDesign.calculatedStructuralIntegrity(),
                originalDesign.minLaunchThrustRequiredN(), originalDesign.totalThrustN(), originalDesign.isValidForLaunch(),
                originalDesign.isProprietaryCorporateDesign(), originalDesign.manufacturingProfile(),
                originalDesign.powerProfile(), originalDesign.sensorProfile());
        var originalShip = state.fleets().getFirst().ships().getFirst();
        var ship = new ShipInstance(originalShip.id(), design.id(), "carrier", originalShip.currentHullHealth(),
                originalShip.currentShieldHealth(), originalShip.currentFuelKg(), originalShip.storedCargoKg(),
                originalShip.passengerCount(), originalShip.passengerRaceId(), originalShip.transitMode(),
                originalShip.powerState(), originalShip.supplyState(), originalShip.moduleDamage());
        var originalFleet = state.fleets().getFirst();
        var fleet = new Fleet(originalFleet.id(), originalFleet.name(), "carrier", originalFleet.currentSystemId(),
                "", 0, 0, 0, false, originalFleet.fleetStance(), List.of(ship), originalFleet.location());
        var carrier = new Corporation("carrier", "Foreign carrier", "seller", "home", "TRANSPORT",
                10_000, List.of(), List.of(ship.id()), List.of());
        var originalRoute = state.tradeRoutes().getFirst();
        var route = new TradeRoute(originalRoute.id(), originalRoute.name(), "carrier", source.id(),
                originalRoute.destinationEntityId(), "steel", 20, 0, 100, List.of(ship.id()), 0, true)
                .withRoaming(true);
        return state.withCommercialHubs(List.of(source, state.commercialHubs().get(1), state.commercialHubs().getLast()))
                .withShipDesigns(List.of(design)).withFleets(List.of(fleet)).withCorporations(List.of(carrier))
                .withTradeRoutes(List.of(route));
    }

    private OrbitalStation station(String id) {
        return new OrbitalStation(id, id, "sol", "earth", "government",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 10, List.of(), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 1, true);
    }

    private double balance(GameState state, String id) {
        return state.empires().stream().filter(empire -> empire.id().equals(id))
                .mapToDouble(Empire::treasuryCredits).findFirst().orElseThrow();
    }
}
