package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.IndustryMarketProcessor;
import com.spaceconquest.engine.ship.*;
import com.spaceconquest.engine.market.*;
import java.util.*;

/** Surplus after actual route costs, tax, capital/operating reserves and the target net margin. */
public final class TradeOperatingProfit {
    private TradeOperatingProfit() {}
    public static double estimate(LogisticsProcessor.ShipmentPreview preview, CommercialHub source, CommercialHub target) {
        var state = preview.state(); var ready = preview.preparedFleet(); if (ready == null) return Double.NEGATIVE_INFINITY;
        var outgoing = RoamingTradeCost.quote(state, ready, source, target); var arrival = TradeReturnFuel.arrival(state, ready, target);
        if (outgoing == null || arrival == null) return Double.NEGATIVE_INFINITY;
        var projected = state.withFleets(state.fleets().stream().map(fleet -> fleet.id().equals(arrival.id()) ? arrival : fleet).toList())
                .withTurn(state.turn() + (long) Math.ceil(outgoing.days()));
        projected = new LogisticsProcessor().fundedDelivery(projected, preview.route().withRoaming(false));
        if (projected == null) return Double.NEGATIVE_INFINITY;
        var returning = projected.fleets().stream().filter(fleet -> fleet.id().equals(arrival.id())).findFirst().orElseThrow();
        var back = RoamingTradeCost.quote(projected, returning, target, source); if (back == null) return Double.NEGATIVE_INFINITY;
        double replacement = preview.route().onboardCostCredits() + outgoing.fuelCredits() + outgoing.launchCredits() + back.fuelCredits() + back.launchCredits();
        double revenue = 0;
        double taxableValue = 0;
        var arrivingShip = ready.ships().getFirst();
        for (var entry : preview.route().cargoManifest().entrySet()) {
            if (!target.activeOrders().containsKey(entry.getKey())) continue;
            double carried = arrivingShip.storedCargoKg().getOrDefault(entry.getKey(), 0.0);
            double bid = OrePricing.bidPrice(target, entry.getKey(),
                    arrivingShip.oreInventory().assay(entry.getKey(), carried));
            revenue += bid * IndustryMarketProcessor.WHOLESALE_SHARE * entry.getValue().massKg();
            taxableValue += MarketHubPricing.buyerPrice(target, bid) * entry.getValue().massKg();
        }
        var design = FleetSupplySimulation.design(state, ready.ships().getFirst());
        if (design == null) return Double.NEGATIVE_INFINITY;
        double capital = ShipConstructionRequirements.estimate(design).materialsKg().entrySet().stream()
                .mapToDouble(e -> e.getValue() * MarketHubPricing.buyerPrice(source,
                        source.activeOrders().containsKey(e.getKey())
                                ? source.activeOrders().get(e.getKey()).pricePerKg()
                                : MarketProcessor.basePricePerKg(e.getKey()))).sum();
        var policy = SupplyPricingPolicy.current();
        replacement += (outgoing.days() + back.days()) * (capital * policy.transportMaintenanceDailyFraction() + policy.transportOperatingCreditsPerDay());
        double reserve = (outgoing.days() + back.days()) * capital / policy.capitalRecoveryDays();
        double tariff = MarketTariffPolicy.tariffRate(state, target, ready.ownerEntityId());
        return revenue - taxableValue * tariff
                - policy.requiredReceipts(replacement, reserve, SupplyPricingPolicy.taxRate(state, ready.ownerEntityId()));
    }
}
