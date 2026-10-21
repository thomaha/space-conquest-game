package com.spaceconquest.engine.market;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.GridSupplyPricing;
import com.spaceconquest.engine.logistics.*;
import com.spaceconquest.engine.ship.FleetPositioning;
import java.util.*;

/** Finite supply offers influence scarcity prices without manufacturing goods or buyer cash. */
public final class SupplyMarketPricing {
    private SupplyMarketPricing() {}
    public static List<CommercialHub> refresh(GameState state) {
        var result = new ArrayList<CommercialHub>(); var base = new MarketProcessor();
        var forecast = GridSupplyPricing.forecast(state); var tariffs = forecast.tariffs();
        for (var hub : state.commercialHubs()) {
            var leadTimes = SupplyLeadTimes.local(state, hub);
            double energy = tariffs.getOrDefault(hub.entityId(), com.spaceconquest.engine.industry.PowerBillingProcessor.PRICE_PER_KWH);
            var offers = new ArrayList<>(FacilitySupplyPricing.offers(state, hub, energy, forecast.productionEnergyKwh()));
            var orders = new HashMap<String, MarketOrder>();
            int candidates = 0;
            for (var order : hub.activeOrders().values().stream().sorted(Comparator.comparingDouble(MarketOrder::shortcomingScore)
                    .reversed().thenComparing(MarketOrder::resourceId)).toList()) {
                double leadDays = offers.stream().filter(o -> o.materialId().equals(order.resourceId()))
                        .mapToDouble(SupplyOffer::deliveryDays).max().orElse(0);
                double buffer = order.demandKg() * (30 + Math.max(leadDays, leadTimes.getOrDefault(order.resourceId(), 0.0)));
                double wanted = Math.max(0, buffer - order.supplyKg());
                if (order.supplyKg() < order.demandKg()) for (var fleet : state.fleets()) {
                    if (candidates >= SupplyPricingPolicy.current().maximumImportCandidates()) break;
                    var source = state.commercialHubs().stream().filter(h -> FleetPositioning.atHub(state, fleet, h)).findFirst().orElse(null);
                    if (source == null || source.id().equals(hub.id()) || !source.activeOrders().containsKey(order.resourceId())
                            || source.activeOrders().get(order.resourceId()).supplyKg() <= 0
                            || !FleetPositioning.systemForHub(state, source).equals(FleetPositioning.systemForHub(state, hub))) continue;
                    candidates++;
                    var offer = TradeSupplyPricing.quote(state, fleet, source, hub, order.resourceId());
                    if (offer != null) offers.add(offer);
                }
                double price = base.calculateSpotPrice(MarketProcessor.basePricePerKg(order.resourceId()), order.supplyKg(), order.demandKg());
                // Floating-point dust below a filled buffer is not a new replenishment order.
                if (wanted > buffer * 1e-9) {
                    var local = offers.stream().filter(o -> o.materialId().equals(order.resourceId())).toList();
                    price = Math.max(price, replacementFloor(local, Math.min(order.demandKg(), wanted)));
                }
                price *= OrePricing.stockFactor(order, hub);
                orders.put(order.resourceId(), new MarketOrder(order.resourceId(), order.supplyKg(), order.demandKg(), price,
                        base.calculateShortcomingScore(order.supplyKg(), order.demandKg(), MarketProcessor.basePricePerKg(order.resourceId()) == 0 ? 0
                                : price / MarketProcessor.basePricePerKg(order.resourceId())), order == null ? null : order.withSupply(order.supplyKg()).oreInventory()));
            }
            result.add(new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(), hub.storageCapacityKg(),
                    hub.currentStoredWeightKg(), hub.logisticsRangeUnits(), orders, hub.stockTargets(), hub.stockHistory(), hub.reservedTradeFuel()));
        }
        return List.copyOf(result);
    }

    /** A complete quoted basket uses its marginal ask. An incomplete basket prices only its attainable mix. */
    static double replacementFloor(List<SupplyOffer> offers, double requestedKg) {
        if (!Double.isFinite(requestedKg) || requestedKg <= 0) return 0;
        double remaining = requestedKg, acquired = 0, cost = 0, marginal = 0;
        for (var offer : offers.stream().sorted(Comparator.comparingDouble(SupplyOffer::retailPricePerKg)
                .thenComparing(SupplyOffer::supplierId)).toList()) {
            double kg = Math.min(remaining, offer.quantityKg());
            acquired += kg; cost += kg * offer.retailPricePerKg(); remaining -= kg;
            marginal = offer.retailPricePerKg();
            if (remaining <= requestedKg * 1e-9) return marginal;
        }
        return acquired <= 0 ? 0 : cost / acquired;
    }
}
