package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustryMarketProcessor;
import com.spaceconquest.engine.ship.FleetPositioning;

/** Bounded paid previews; unsuccessful quantities never change the live snapshot. */
final class TradeShipmentSizing {
    record Selection(LogisticsProcessor.ShipmentPreview shipment, double profit, double days) {}
    private static final int REDUCTIONS = 12;
    private static final int REFINEMENTS = 8;
    private TradeShipmentSizing() {}

    static Selection choose(GameState state, TradeRoute route, double maximumKg) {
        return select(state, route, maximumKg, true);
    }

    static Selection quote(GameState state, TradeRoute route, double maximumKg) {
        return select(state, route, maximumKg, false);
    }

    private static Selection select(GameState state, TradeRoute route, double maximumKg, boolean requireProfit) {
        double high = quantityLimit(state, route, maximumKg);
        if (!Double.isFinite(high) || high <= 1e-6) return null;
        Selection best = evaluate(state, route, high);
        if (best != null && best.profit() > 1e-6) {
            if (TradeFuelPriority.consumesUrgentStock(state, best.shipment())) {
                for (int attempt = 1; attempt <= 3; attempt++) {
                    var candidate = evaluate(state, route, high / (1 << attempt));
                    if (TradeFuelPriority.better(state, candidate, best)) best = candidate;
                }
            }
            return best;
        }
        double low = high;
        for (int attempt = 0; attempt < REDUCTIONS; attempt++) {
            high = low;
            low /= 2;
            best = evaluate(state, route, low);
            if (best != null) break;
        }
        if (best == null) return null;
        for (int attempt = 0; attempt < REFINEMENTS; attempt++) {
            double middle = (low + high) / 2;
            var candidate = evaluate(state, route, middle);
            if (candidate == null) high = middle;
            else {
                low = middle;
                if (TradeFuelPriority.better(state, candidate, best)) best = candidate;
            }
        }
        return !requireProfit || best.profit() > 1e-6 ? best : null;
    }

    private static double quantityLimit(GameState state, TradeRoute route, double maximumKg) {
        var source = state.commercialHubs().stream().filter(hub -> hub.id().equals(route.originEntityId())).findFirst().orElse(null);
        var target = state.commercialHubs().stream().filter(hub -> hub.id().equals(route.destinationEntityId())).findFirst().orElse(null);
        var ship = state.fleets().stream().flatMap(fleet -> fleet.ships().stream())
                .filter(item -> route.assignedFreighterIds().contains(item.id())).findFirst().orElse(null);
        if (source == null || target == null || ship == null) return 0;
        var seller = source.activeOrders().get(route.materialId()); var buyer = target.activeOrders().get(route.materialId());
        var design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId())).findFirst().orElse(null);
        if (seller == null || buyer == null || design == null) return 0;
        double bid = buyer.pricePerKg() * IndustryMarketProcessor.WHOLESALE_SHARE;
        if (!Double.isFinite(bid) || bid <= 0 || !Double.isFinite(seller.pricePerKg()) || seller.pricePerKg() < 0) return 0;
        double buyerCash = state.marketAccounts().stream().filter(account -> account.hubId().equals(target.id()))
                .mapToDouble(account -> account.unsettledSalesCredits()).findFirst().orElse(0);
        double ownerCash = ownerCash(state, route.ownerEntityId());
        buyerCash = Math.min(buyerCash, HubReplenishment.buyerCashAvailable(state, target, route.id()));
        boolean basePickup = AsteroidBaseFreight.source(state, route.ownerEntityId(), source.entityId()) != null;
        double sourceBuyerPrice = com.spaceconquest.engine.market.MarketHubPricing
                .buyerPrice(source, seller.pricePerKg());
        double sourceCashLimit = basePickup || sourceBuyerPrice == 0
                ? Double.POSITIVE_INFINITY : ownerCash / sourceBuyerPrice;
        double marketLimit = Math.min(HubReplenishment.requestedKg(state, target, route.materialId(), route.id()), Math.min(buyerCash / bid,
                sourceCashLimit));
        double capacity = design.maxCargoMassKg() - ship.passengerCount() * 80
                - ship.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum();
        double room = Math.min(HubReplenishment.storageRoomKg(state, target, route.id()),
                Math.min(route.maxDestinationCapacityKg() - buyer.supplyKg(), HubReplenishment.targetStockKg(target, route.materialId()) - buyer.supplyKg()));
        return Math.min(marketLimit, Math.min(maximumKg, Math.min(route.transferAmountPerTurnKg(),
                Math.min(seller.supplyKg() - route.minSourceInventoryThresholdKg(), Math.min(capacity, room)))));
    }

    static double ownerCash(GameState state, String ownerId) {
        return state.corporations().stream().filter(owner -> owner.id().equals(ownerId))
                .mapToDouble(owner -> owner.liquidCapitalReserves()).findFirst().orElseGet(() -> state.empires().stream()
                        .filter(owner -> owner.id().equals(ownerId)).mapToDouble(owner -> owner.treasuryCredits()).findFirst().orElse(0));
    }

    private static Selection evaluate(GameState state, TradeRoute route, double maximumKg) {
        var source = state.commercialHubs().stream().filter(hub -> hub.id().equals(route.originEntityId())).findFirst().orElse(null);
        var target = state.commercialHubs().stream().filter(hub -> hub.id().equals(route.destinationEntityId())).findFirst().orElse(null);
        if (source == null || target == null) return null;
        var seller = source.activeOrders().get(route.materialId());
        var buyer = target.activeOrders().get(route.materialId());
        if (seller == null || buyer == null || HubReplenishment.requestedKg(state, target, route.materialId(), route.id()) <= 0) return null;
        double bid = buyer.pricePerKg() * IndustryMarketProcessor.WHOLESALE_SHARE;
        double cash = state.marketAccounts().stream().filter(account -> account.hubId().equals(target.id()))
                .mapToDouble(account -> account.unsettledSalesCredits()).findFirst().orElse(0);
        if (!Double.isFinite(bid) || bid <= 0) return null;
        cash = Math.min(cash, HubReplenishment.buyerCashAvailable(state, target, route.id()));
        double limit = Math.min(maximumKg, Math.min(HubReplenishment.requestedKg(state, target, route.materialId(), route.id()), cash / bid));
        if (!Double.isFinite(limit) || limit <= 1e-6) return null;
        var shipment = new LogisticsProcessor().previewShipment(state, route, limit, true);
        if (shipment == null || shipment.preparedFleet() == null) return null;
        var quote = RoamingTradeCost.quote(state, shipment.preparedFleet(), source, target);
        if (quote == null) return null;
        double profit = TradeOperatingProfit.estimate(shipment, source, target);
        return Double.isFinite(profit) ? new Selection(shipment, profit, quote.days()) : null;
    }
}
