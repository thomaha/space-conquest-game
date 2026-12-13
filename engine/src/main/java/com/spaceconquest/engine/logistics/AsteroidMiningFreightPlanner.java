package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Assigns extraction-corporation cargo ships to local demand for assayed mining stock. */
public final class AsteroidMiningFreightPlanner {
    private AsteroidMiningFreightPlanner() {}
    private record Carrier(Fleet fleet, ShipInstance ship) {}
    private record MiningStockSource(String id, String ownerId,
                                     String marketEntityId, String routeKind,
                                     com.spaceconquest.engine.industry.OreInventory oreInventory,
                                     java.util.Map<String, Double> cargoKg) {
        double materialKg(String material) {
            return cargoKg.getOrDefault(material, 0.0);
        }
    }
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
        return bestBuyerEconomics(projected, source(projectedBase), origin, base.ownerEntityId(),
                base.systemId(), incoming);
    }

    /** Prices a projected delivery to a generic station's market and its outbound freighter route. */
    public static BuyerEconomics bestBuyerEconomics(GameState state, OrbitalStation station,
            com.spaceconquest.engine.industry.OreInventory incoming) {
        if (state == null || station == null || incoming == null || incoming.lots().isEmpty()) return null;
        var origin = hubAt(state, station.id());
        if (origin == null) return null;
        var projectedStation = station.addOre(incoming);
        if (projectedStation.storedCargoMassKg() > projectedStation.cargoCapacityKg() + 1e-6) return null;
        var stations = state.orbitalStations().stream().map(item -> item.id().equals(station.id())
                ? projectedStation : item).toList();
        var orders = new java.util.HashMap<>(origin.activeOrders());
        incoming.lots().stream().map(com.spaceconquest.engine.industry.OreLot::materialId).distinct()
                .forEach(material -> OrbitalStationFreight.applyMarketStock(orders, material, projectedStation));
        var projectedHub = new CommercialHub(origin.id(), origin.entityId(), origin.transactionTariffRate(),
                origin.storageCapacityKg(), origin.currentStoredWeightKg(), origin.logisticsRangeUnits(), orders,
                origin.stockTargets(), origin.stockHistory(), origin.reservedTradeFuel(), origin.transactionProfitMarginRate());
        var hubs = state.commercialHubs().stream().map(item -> item.id().equals(origin.id())
                ? projectedHub : item).toList();
        GameState projected = state.toBuilder().orbitalStations(stations).commercialHubs(hubs).build();
        var source = stationSource(projectedStation);
        if (source == null) return null;
        return bestBuyerEconomics(projected, source, projectedHub, station.ownerEntityId(),
                station.systemId(), incoming);
    }

    private static BuyerEconomics bestBuyerEconomics(GameState state, MiningStockSource source,
            CommercialHub origin, String ownerId, String systemId,
            com.spaceconquest.engine.industry.OreInventory incoming) {
        var carrier = freighter(state, ownerId, systemId);
        if (carrier == null) return null;
        BuyerEconomics best = null;
        for (String material : incoming.lots().stream().map(
                com.spaceconquest.engine.industry.OreLot::materialId).distinct().toList()) {
            double available = source.materialKg(material);
            for (var hub : state.commercialHubs()) {
                if (!eligibleBuyer(state, source, material, carrier, hub)) continue;
                var quote = TradeShipmentSizing.quote(state,
                        previewRoute(source, material, origin, hub, carrier.ship()), available);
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
                var source = source(base);
                var origin = hubAt(current, base.beltId());
                if (origin == null) continue;
                for (String material : materials(source)) {
                    var activeRoute = activeRoute(current, corporation.id(), origin.id(), material);
                    if (activeRoute != null) {
                        current = reconsiderBeforePickup(current, source, material, origin, activeRoute);
                        continue;
                    }
                    var carrier = freighter(current, corporation.id(), base.systemId());
                    var buyer = carrier == null ? null : buyer(current, source, material, carrier);
                    if (buyer == null || carrier == null) continue;
                    current = addRoute(current, source, material, corporation.id(), origin, buyer, carrier.ship());
                }
            }
            for (var station : current.orbitalStations().stream().filter(item ->
                    corporation.id().equals(item.ownerEntityId()) && item.isOperational())
                    .sorted(java.util.Comparator.comparing(OrbitalStation::id)).toList()) {
                var source = stationSource(station);
                var origin = source == null ? null : hubAt(current, station.id());
                if (origin == null) continue;
                for (String material : materials(source)) {
                    var activeRoute = activeRoute(current, corporation.id(), origin.id(), material);
                    if (activeRoute != null) {
                        current = reconsiderBeforePickup(current, source, material, origin, activeRoute);
                        continue;
                    }
                    var carrier = freighter(current, corporation.id(), station.systemId());
                    var buyer = carrier == null ? null : buyer(current, source, material, carrier);
                    if (buyer == null || carrier == null) continue;
                    current = addRoute(current, source, material, corporation.id(), origin, buyer, carrier.ship());
                }
            }
        }
        return current;
    }

    private static MiningStockSource stationSource(OrbitalStation station) {
        if (!com.spaceconquest.engine.ship.StationDockingCapacity.hasDockingService(station)
                || !hasOnlineModule(station, StationModule.TYPE_LOGISTICS)
                || !hasOnlineModule(station, StationModule.TYPE_STORAGE)
                || !hasOnlineModule(station, StationModule.TYPE_CIVILIAN_HANGAR)
                || !hasOnlineModule(station, StationModule.TYPE_COMMERCE)
                || station.marketStorageCapacityKg() <= 0) return null;
        var ore = station.storedOreInventory();
        if (station.storedCargoKg().isEmpty()) return null;
        return new MiningStockSource(station.id(), station.ownerEntityId(), station.id(),
                "Orbital station freight", ore, station.storedCargoKg());
    }

    private static boolean hasOnlineModule(OrbitalStation station, String type) {
        return station.modules().stream().anyMatch(module -> module.isOnline()
                && type.equalsIgnoreCase(module.type()));
    }

    private static MiningStockSource source(AsteroidMiningBase base) {
        var cargo = new java.util.HashMap<>(base.storedMaterialsKg());
        base.oreInventory().lots().forEach(lot -> cargo.merge(lot.materialId(), lot.massKg(), Double::sum));
        return new MiningStockSource(base.id(), base.ownerEntityId(), base.beltId(), "Belt freight",
                base.oreInventory(), Map.copyOf(cargo));
    }

    private static GameState addRoute(GameState state, MiningStockSource source, String material,
            String ownerId, CommercialHub origin, CommercialHub buyer, ShipInstance ship) {
        String id = source.routeKind().startsWith("Belt") ? "asteroid-freight-" : "station-freight-";
        id += source.id() + "-" + material + "-" + ship.id();
        var route = new TradeRoute(id, source.routeKind() + ": " + material, ownerId,
                origin.id(), buyer.id(), material, 1_000_000_000.0, 0,
                1_000_000_000.0, List.of(ship.id()), 0, true);
        var routes = new ArrayList<>(state.tradeRoutes());
        routes.add(route);
        return state.withTradeRoutes(List.copyOf(routes));
    }

    private static List<String> materials(MiningStockSource source) {
        return source.cargoKg().keySet().stream().sorted().toList();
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

    private static GameState reconsiderBeforePickup(GameState state, MiningStockSource source, String material,
                                                     CommercialHub origin, TradeRoute route) {
        if (!TradeRoute.LOADING.equals(route.phase()) || route.onboardKg() > 1e-6) return state;
        var carrier = assignedCarrier(state, route);
        if (carrier == null || !FleetPositioning.atHub(state, carrier.fleet(), origin)) return state;
        var preferredBuyer = buyer(state, source, material, carrier);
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

    private static CommercialHub buyer(GameState state, MiningStockSource source, String material, Carrier carrier) {
        var origin = hubAt(state, source.marketEntityId());
        if (origin == null) return null;
        double availableKg = source.materialKg(material);
        BuyerQuote best = null;
        CommercialHub highestPostedPrice = null;
        boolean hasCompleteQuote = false;
        for (var hub : state.commercialHubs().stream().sorted(java.util.Comparator.comparing(CommercialHub::id)).toList()) {
            if (!eligibleBuyer(state, source, material, carrier, hub)) continue;
            var selection = TradeShipmentSizing.quote(state, previewRoute(source, material, origin, hub, carrier.ship()), availableKg);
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

    private static boolean eligibleBuyer(GameState state, MiningStockSource source, String material, Carrier carrier,
                                          CommercialHub hub) {
        MarketOrder order = hub.activeOrders().get(material);
        boolean funded = state.marketAccounts().stream().anyMatch(account ->
                hub.id().equals(account.hubId()) && account.unsettledSalesCredits() > 0);
        return FleetPositioning.systemForHub(state, hub) != null && !hub.entityId().equals(source.marketEntityId())
                && order != null && order.demandKg() > order.supplyKg() && funded
                && TradeLegReadiness.inspect(state, carrier.fleet(), hub).ready();
    }

    private static TradeRoute previewRoute(MiningStockSource source, String material, CommercialHub origin,
                                           CommercialHub target, ShipInstance ship) {
        return new TradeRoute("mining-preview-" + source.id() + "-" + material + "-" + target.id(),
                source.routeKind() + " preview: " + material, source.ownerId(), origin.id(), target.id(), material,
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

}
