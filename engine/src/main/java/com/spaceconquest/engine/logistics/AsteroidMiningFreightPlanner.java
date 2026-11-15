package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.ship.*;
import java.util.ArrayList;
import java.util.List;

/** Assigns extraction-corporation cargo ships to local demand for stock held at their belt bases. */
public final class AsteroidMiningFreightPlanner {
    private AsteroidMiningFreightPlanner() {}
    private record Carrier(Fleet fleet, ShipInstance ship) {}
    record BuyerQuote(CommercialHub hub, double profit) {}
    public record BuyerEconomics(String buyerId, double saleCredits, double freightCostCredits,
                                 double netCredits) {}

    /** Tests whether a projected miner delivery can reach a funded buyer with positive total freight profit. */
    public static BuyerEconomics bestBuyerEconomics(GameState state, AsteroidMiningBase base,
            com.spaceconquest.engine.industry.OreInventory incoming) {
        if (state == null || base == null || incoming == null || incoming.lots().isEmpty()
                ) return null;
        var origin = hubAt(state, base.beltId());
        if (origin == null) return null;
        var projectedBase = base.add(incoming);
        var bases = state.asteroidMiningBases().stream().map(item -> item.id().equals(base.id())
                ? projectedBase : item).toList();
        GameState projected = AsteroidBaseFreight.refreshMarketStock(
                state.toBuilder().asteroidMiningBases(bases).build(), projectedBase,
                incoming.lots().getFirst().materialId());
        var carrier = freighter(projected, base.ownerEntityId(), base.systemId());
        if (carrier == null) return null;
        BuyerEconomics best = null;
        for (String material : incoming.lots().stream().map(
                com.spaceconquest.engine.industry.OreLot::materialId).distinct().toList()) {
            double available = projectedBase.materialKg(material);
            for (var hub : projected.commercialHubs()) {
                if (!eligibleBuyer(projected, projectedBase, material, carrier, hub)) continue;
                var quote = TradeShipmentSizing.quote(projected,
                        previewRoute(projectedBase, material, origin, hub, carrier.ship()), available);
                if (quote == null) continue;
                double sale = projectedSaleCredits(quote.shipment(), hub);
                double freight = Math.max(0, sale - quote.profit());
                var candidate = new BuyerEconomics(hub.id(), sale, freight, quote.profit());
                if (best == null || candidate.netCredits() > best.netCredits()) best = candidate;
            }
        }
        return best;
    }

    private static double projectedSaleCredits(LogisticsProcessor.ShipmentPreview shipment, CommercialHub buyer) {
        var ship = shipment.preparedFleet() == null ? null : shipment.preparedFleet().ships().getFirst();
        return shipment.route().cargoManifest().entrySet().stream().mapToDouble(entry -> {
            if (ship == null || !buyer.activeOrders().containsKey(entry.getKey())) return 0;
            double amount = entry.getValue().massKg();
            var assay = ship.oreInventory().assay(entry.getKey(), ship.storedCargoKg()
                    .getOrDefault(entry.getKey(), amount));
            double bid = com.spaceconquest.engine.market.OrePricing.bidPrice(buyer, entry.getKey(), assay);
            return Math.max(0, bid * com.spaceconquest.engine.industry.IndustryMarketProcessor.WHOLESALE_SHARE * amount);
        }).sum();
    }

    static GameState assign(GameState state) {
        GameState current = state;
        for (var corporation : state.corporations().stream().filter(item ->
                "EXTRACTION".equalsIgnoreCase(item.marketOrientation()))
                .sorted(java.util.Comparator.comparing(Corporation::id)).toList()) {
            for (var base : current.asteroidMiningBases().stream().filter(item ->
                    corporation.id().equals(item.ownerEntityId()) && item.storedKg() > 0)
                    .sorted(java.util.Comparator.comparing(AsteroidMiningBase::id)).toList()) {
                var origin = hubAt(current, base.beltId());
                if (origin == null) continue;
                for (String material : materials(base)) {
                    var activeRoute = activeRoute(current, corporation.id(), origin.id(), material);
                    if (activeRoute != null) {
                        current = reconsiderBeforePickup(current, base, material, origin, activeRoute);
                        continue;
                    }
                    var carrier = freighter(current, corporation.id(), base.systemId());
                    var buyer = carrier == null ? null : buyer(current, base, material, carrier);
                    if (buyer == null || carrier == null) continue;
                    current = addRoute(current, base, material, corporation.id(), origin, buyer, carrier.ship());
                }
            }
        }
        return current;
    }

    private static List<String> materials(AsteroidMiningBase base) {
        var materials = new java.util.TreeSet<>(base.storedMaterialsKg().keySet());
        base.oreInventory().lots().stream().map(com.spaceconquest.engine.industry.OreLot::materialId)
                .forEach(materials::add);
        return List.copyOf(materials);
    }

    private static CommercialHub hubAt(GameState state, String beltId) {
        return state.commercialHubs().stream().filter(hub -> beltId.equals(hub.entityId()))
                .findFirst().orElse(null);
    }

    private static TradeRoute activeRoute(GameState state, String ownerId, String originId, String material) {
        return state.tradeRoutes().stream().filter(route -> route.isActive()
                && ownerId.equals(route.ownerEntityId()) && originId.equals(route.originEntityId())
                && material.equals(route.materialId())).findFirst().orElse(null);
    }

    private static GameState reconsiderBeforePickup(GameState state, AsteroidMiningBase base, String material,
                                                     CommercialHub origin, TradeRoute route) {
        if (!TradeRoute.LOADING.equals(route.phase()) || route.onboardKg() > 1e-6) return state;
        var carrier = assignedCarrier(state, route);
        if (carrier == null || !FleetPositioning.atHub(state, carrier.fleet(), origin)) return state;
        var preferredBuyer = buyer(state, base, material, carrier);
        if (preferredBuyer == null || preferredBuyer.id().equals(route.destinationEntityId())) return state;
        return state.withTradeRoutes(state.tradeRoutes().stream().map(item -> item.id().equals(route.id())
                ? item.withDestination(preferredBuyer.id()) : item).toList());
    }

    private static Carrier assignedCarrier(GameState state, TradeRoute route) {
        for (var fleet : state.fleets()) {
            if (!route.ownerEntityId().equals(fleet.ownerEntityId())
                    || route.assignedFreighterIds().stream().noneMatch(id -> fleet.ships().stream()
                    .anyMatch(ship -> id.equals(ship.id())))) continue;
            var ship = fleet.ships().stream().filter(item -> route.assignedFreighterIds().contains(item.id()))
                    .findFirst().orElse(null);
            if (ship != null) return new Carrier(fleet, ship);
        }
        return null;
    }

    private static CommercialHub buyer(GameState state, AsteroidMiningBase base, String material, Carrier carrier) {
        var origin = hubAt(state, base.beltId());
        if (origin == null) return null;
        double availableKg = base.materialKg(material);
        BuyerQuote best = null;
        CommercialHub highestPostedPrice = null;
        boolean hasCompleteQuote = false;
        for (var hub : state.commercialHubs().stream().sorted(java.util.Comparator.comparing(CommercialHub::id)).toList()) {
            if (!eligibleBuyer(state, base, material, carrier, hub)) continue;
            var selection = TradeShipmentSizing.quote(state, previewRoute(base, material, origin, hub, carrier.ship()), availableKg);
            hasCompleteQuote |= selection != null;
            if (selection != null) best = preferByProjectedProfit(best, new BuyerQuote(hub, selection.profit()));
            else if (higherPostedPrice(hub, highestPostedPrice, material)) highestPostedPrice = hub;
        }
        // Some legacy/local routes cannot yet produce a movement preview. Preserve auto-dispatch for those
        // markets only when none of the candidates can be costed; a costed loss-making route is rejected.
        return best != null ? best.hub() : hasCompleteQuote ? null : highestPostedPrice;
    }

    static BuyerQuote preferByProjectedProfit(BuyerQuote current, BuyerQuote candidate) {
        if (candidate == null || candidate.profit() <= 0) return current;
        return current == null || candidate.profit() > current.profit() ? candidate : current;
    }

    private static boolean higherPostedPrice(CommercialHub candidate, CommercialHub current, String material) {
        return current == null || candidate.activeOrders().get(material).pricePerKg()
                > current.activeOrders().get(material).pricePerKg();
    }

    private static boolean eligibleBuyer(GameState state, AsteroidMiningBase base, String material, Carrier carrier,
                                          CommercialHub hub) {
        MarketOrder order = hub.activeOrders().get(material);
        boolean funded = state.marketAccounts().stream().anyMatch(account ->
                hub.id().equals(account.hubId()) && account.unsettledSalesCredits() > 0);
        return FleetPositioning.systemForHub(state, hub) != null && !hub.entityId().equals(base.beltId())
                && order != null && order.demandKg() > order.supplyKg() && funded
                && TradeLegReadiness.inspect(state, carrier.fleet(), hub).ready();
    }

    private static TradeRoute previewRoute(AsteroidMiningBase base, String material, CommercialHub origin,
                                           CommercialHub target, ShipInstance ship) {
        return new TradeRoute("asteroid-preview-" + base.id() + "-" + material + "-" + target.id(),
                "Belt freight preview: " + material, base.ownerEntityId(), origin.id(), target.id(), material,
                1_000_000_000.0, 0, 1_000_000_000.0, List.of(ship.id()), 0, true);
    }

    private static Carrier freighter(GameState state, String ownerId, String systemId) {
        for (Fleet fleet : state.fleets().stream().filter(item -> ownerId.equals(item.ownerEntityId())
                && systemId.equals(item.currentSystemId()) && !item.hasInterstellarOrder() && !item.location().inTransit())
                .sorted(java.util.Comparator.comparing(Fleet::id)).toList()) {
            for (ShipInstance ship : fleet.ships()) {
                ShipDesign design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId()))
                        .findFirst().orElse(null);
                if (ShipCapabilities.cargo(design)
                        && ownerId.equals(ship.ownerEntityId()) && state.tradeRoutes().stream()
                        .noneMatch(route -> route.carrierCommitted() && route.assignedFreighterIds().contains(ship.id())))
                    return new Carrier(fleet, ship);
            }
        }
        return null;
    }

    private static GameState addRoute(GameState state, AsteroidMiningBase base, String material, String ownerId,
                                      CommercialHub origin, CommercialHub buyer, ShipInstance ship) {
        String id = "asteroid-freight-" + base.id() + "-" + material + "-" + ship.id();
        var route = new TradeRoute(id, "Belt freight: " + material, ownerId, origin.id(), buyer.id(), material,
                1_000_000_000.0, 0, 1_000_000_000.0, List.of(ship.id()), 0, true);
        var routes = new ArrayList<>(state.tradeRoutes());
        routes.add(route);
        return state.withTradeRoutes(List.copyOf(routes));
    }
}
