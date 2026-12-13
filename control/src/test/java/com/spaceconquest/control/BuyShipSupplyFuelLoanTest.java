package com.spaceconquest.control;

import com.spaceconquest.control.command.BuyShipSupplyFuelCommand;
import com.spaceconquest.control.command.BuyShipSupplyFuelQuote;
import com.spaceconquest.control.command.InvestmentLoanOffers;
import com.spaceconquest.control.command.InvestmentOrderPurchaseQuote;
import com.spaceconquest.control.command.LoadSurfaceCargoCommand;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.ship.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BuyShipSupplyFuelLoanTest {
    @Test
    void immediateSurfaceMarketPurchaseCanBeFinancedFromAnExistingLender() {
        var owner = empire("owner", 10.0);
        var lender = empire("lender", 1000.0);
        var modules = List.of("mod_chemical_rocket", ShipSupplyCatalog.LIQUID_TANK,
                ShipSupplyCatalog.CRYOGENIC_TANK, ShipSupplyCatalog.TRANSFER_PUMP);
        var profile = ShipPowerProfile.capture(modules.stream().map(ShipComponentCatalog::module).toList());
        var design = new ShipDesign("tanker", "Tanker", "owner", ShipRole.CARGO_TRANSPORT, "steel", modules,
                "steel", 0, 50000, 0, 15000, 400, 1, 0, 600000, false, false,
                ShipManufacturingProfile.baseline(), profile);
        var ship = new ShipInstance("ship", design.id(), owner.id(), 100, 0, 15000, Map.of())
                .withSupplyState(new ShipSupplyState(Map.of("rp1_kerosene", 560.0), null, ""));
        var fleet = new Fleet("fleet", "Fleet", owner.id(), "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship)).withLocation(FleetLocation.at(FleetLocation.Site.surface("earth")));
        var earth = new Planet("earth", "Earth", "", 1, 9.81, 1, 0, 12742,
                "terrestrial", "breathable", true, 1, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.989e30, 1392700,
                "yellow", List.of(earth), List.of());
        var hub = new CommercialHub("earth-market", earth.id(), 0, 100000, 10000, 1,
                Map.of("rp1_kerosene", new MarketOrder("rp1_kerosene", 10000, 0, 2, 0)));
        var state = GameState.builder().empires(List.of(owner, lender)).solarSystems(List.of(system))
                .shipDesigns(List.of(design)).fleets(List.of(fleet)).commercialHubs(List.of(hub)).build();
        var purchase = new BuyShipSupplyFuelCommand(ship.id(), hub.id(), "rp1_kerosene", 100);

        assertFalse(purchase.validate(state));
        double totalCost = BuyShipSupplyFuelQuote.totalCost(state, purchase).orElseThrow();
        assertEquals(210.0, totalCost, 0.01);
        var offers = InvestmentLoanOffers.forPurchase(state, "EMPIRE", owner.id(),
                "ship_supply_purchase", totalCost - owner.treasuryCredits(), purchase);

        assertEquals(1, offers.size());
        var funded = offers.getFirst().command().apply(state);
        assertEquals(0.0, funded.empires().stream().filter(empire -> owner.id().equals(empire.id()))
                .mapToDouble(Empire::treasuryCredits).findFirst().orElseThrow(), 0.01);
        assertEquals(800.0, funded.empires().stream().filter(empire -> lender.id().equals(empire.id()))
                .mapToDouble(Empire::treasuryCredits).findFirst().orElseThrow(), 0.01);
        assertEquals(660.0, funded.fleets().getFirst().ships().getFirst().supplyState()
                .materialsKg().get("rp1_kerosene"), 0.01);
    }

    @Test
    void surfaceCargoPurchaseQuoteIncludesTariffAndFitsLoanToActualPurchase() {
        var owner = empire("owner", 10.0);
        var lender = empire("lender", 1000.0);
        var modules = List.of("mod_chemical_rocket", ShipSupplyCatalog.LIQUID_TANK,
                ShipSupplyCatalog.CRYOGENIC_TANK, ShipSupplyCatalog.TRANSFER_PUMP);
        var profile = ShipPowerProfile.capture(modules.stream().map(ShipComponentCatalog::module).toList());
        var design = new ShipDesign("cargo-ship", "Cargo ship", owner.id(), ShipRole.CARGO_TRANSPORT, "steel", modules,
                "steel", 0, 50000, 5000, 15000, 400, 1, 0, 600000, false, false,
                ShipManufacturingProfile.baseline(), profile);
        var ship = new ShipInstance("cargo-ship-1", design.id(), owner.id(), 100, 0, 15000, Map.of());
        var fleet = new Fleet("cargo-fleet", "Cargo fleet", owner.id(), "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship)).withLocation(FleetLocation.at(FleetLocation.Site.surface("earth")));
        var earth = new Planet("earth", "Earth", "", 1, 9.81, 1, 0, 12742,
                "terrestrial", "breathable", true, 1, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.989e30, 1392700,
                "yellow", List.of(earth), List.of());
        var hub = new CommercialHub("earth-market", earth.id(), 0, 100000, 10000, 1,
                Map.of("refined_iron", new MarketOrder("refined_iron", 10000, 0, 3, 0)));
        var state = GameState.builder().empires(List.of(owner, lender)).solarSystems(List.of(system))
                .shipDesigns(List.of(design)).fleets(List.of(fleet)).commercialHubs(List.of(hub)).build();
        var purchase = new LoadSurfaceCargoCommand(ship.id(), hub.id(), "refined_iron", 100);

        assertFalse(purchase.validate(state));
        double totalCost = InvestmentOrderPurchaseQuote.totalCost(state, "EMPIRE", owner.id(), purchase).orElseThrow();
        assertEquals(315.0, totalCost, 0.01);
        var offers = InvestmentLoanOffers.forPurchase(state, "EMPIRE", owner.id(), "ship_cargo_purchase",
                totalCost - owner.treasuryCredits(), purchase);

        assertEquals(1, offers.size());
        var funded = offers.getFirst().command().apply(state);
        assertEquals(100.0, funded.fleets().getFirst().ships().getFirst().storedCargoKg().get("refined_iron"));
        assertEquals(695.0, funded.empires().stream().filter(empire -> lender.id().equals(empire.id()))
                .mapToDouble(Empire::treasuryCredits).findFirst().orElseThrow(), 0.01);
    }

    private Empire empire(String id, double credits) {
        return new Empire(id, id, "human", "Individualist", credits, 0, List.of("sol"),
                List.of(), Map.of(), List.of("rocketry", "electricity", "nuclear_fission", "industrial_production"),
                List.of());
    }
}
