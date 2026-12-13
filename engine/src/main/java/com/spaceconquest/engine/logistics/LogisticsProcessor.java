package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.IndustryMarketProcessor;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.market.MarketPurchaseQueue;
import com.spaceconquest.engine.market.MarketHubPricing;
import com.spaceconquest.engine.market.MarketTariffPolicy;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.LocalTravel;
import com.spaceconquest.engine.ship.LocalSpacePowerForecast;
import com.spaceconquest.engine.ship.FleetPositioning;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipCapabilities;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import com.spaceconquest.engine.ship.ShipFueling;
import com.spaceconquest.engine.ship.PropulsionCatalog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

/**
 * Simulates automated cargo logistics routes between commercial hubs and planetary storehouses.
 */
public class LogisticsProcessor {

    public static final double BASE_FREIGHTER_CAPACITY_KG = 2000.0;
    public static final double TARIFF_RATE_PERCENT = 0.02; // 2% imperial transit tariff

    public record FreightResult(GameState state, double deliveredKg) {}

    private record Carrier(Fleet fleet, ShipInstance ship, ShipDesign design) {}
    private record PortReadiness(GameState state, Carrier carrier, boolean ready, String explanation) {}
    private record RouteStep(GameState state, TradeRoute route, double deliveredKg, Fleet preparedFleet) {
        private RouteStep(GameState state, TradeRoute route, double deliveredKg) { this(state, route, deliveredKg, null); }
    }
    public record ShipmentPreview(GameState state, TradeRoute route, Fleet preparedFleet) {}
    private record MarketChoice(String materialId, String destinationHubId, double score, boolean resupplyAvailable) {}
    private record Shipment(double massKg, LaunchService.Plan launch) {
    }
    private record CarrierDeparture(GameState state, double launchCostCredits) {}

    /** Advances one physical shipment per assigned cargo ship on the daily tick. */
    public FreightResult processTradeRoutes(GameState state) {
        if (state == null) return new FreightResult(null, 0.0);
        MarketPurchaseQueue purchases = MarketPurchaseQueue.openFor(state);
        FreightResult result = processTradeRoutes(state, purchases);
        purchases.finish();
        return result;
    }

    /** Advances routes while reserving hub purchases in the active daily market queue. */
    public FreightResult processTradeRoutes(GameState state, MarketPurchaseQueue marketPurchases) {
        if (state == null)
            return new FreightResult(state, 0.0);
        state = AsteroidMiningFreightPlanner.assign(state);
        if (state.tradeRoutes().isEmpty()) return new FreightResult(state, 0.0);
        GameState current = HubReplenishment.refreshRequests(state);
        List<TradeRoute> updated = new ArrayList<>();
        Set<String> usedShips = new HashSet<>();
        Set<String> usedFleets = new HashSet<>();
        Set<String> dispatched = new HashSet<>();
        double delivered = 0.0;
        for (TradeRoute previous : state.tradeRoutes()) {
            TradeRoute route = previous.resetDailyResult();
            if (TradeRoute.LOST.equals(route.phase()) || TradeRoute.RECOVERING.equals(route.phase())
                    || TradeRoute.RECOVERED.equals(route.phase())) {
                updated.add(previous);
                continue;
            }
            Carrier carrier = findCarrier(current, route);
            if (carrier == null) {
                updated.add(unavailableCarrier(route));
                continue;
            }
            if ((!route.isActive() && TradeRoute.LOADING.equals(route.phase()))
                    || !usedShips.add(carrier.ship().id())
                    || !usedFleets.add(carrier.fleet().id())) {
                updated.add(route);
                continue;
            }
            GameState routeStart = current;
            double beforeMaintenance = balance(current, route.ownerEntityId());
            if (!TradeRoute.SUPPLY_REPOSITIONING.equals(route.phase())) current = TradePortMaintenance.supply(current, carrier.fleet());
            route = route.withOperatingCost(Math.max(0, beforeMaintenance - balance(current, route.ownerEntityId())));
            carrier = findCarrier(current, route);
            if (TradeRoute.DELIVERING.equals(route.phase())) route = route.withAvailableCargo(carrier.ship().storedCargoKg());
            RouteStep step = switch (route.phase()) {
                case TradeRoute.LOADING -> route.roaming() ? roam(current, route, carrier) : load(current, route, carrier);
                case TradeRoute.DELIVERING -> deliver(current, route, carrier);
                case TradeRoute.RETURNING -> returnCarrier(current, route, carrier);
                case TradeRoute.REPOSITIONING -> reposition(current, route, carrier);
                case TradeRoute.SUPPLY_REPOSITIONING -> {
                    var staging = FacilitySupplyStaging.advance(current, route, carrier.fleet(), this);
                    yield new RouteStep(staging.state(), staging.route(), 0);
                }
                case TradeRoute.PAUSED_DELIVERY, TradeRoute.PAUSED_RETURN, TradeRoute.RETURNING_CARGO -> {
                    var resumed = TradeEscape.advance(current, route, carrier.fleet(), carrier.ship());
                    yield new RouteStep(resumed.state(), resumed.route(), 0);
                }
                default -> new RouteStep(current, route, 0.0);
            };
            if (marketPurchases != null && step.state() != null
                    && !registerCandidatePurchases(routeStart, step.state(), route, marketPurchases)) {
                step = new RouteStep(routeStart, route.withOperatingCost(0).withStatus(
                        "Waiting: another market request has taken the required stock or funding."), 0.0);
            }
            current = step.state();
            TradeRoute committedRoute = step.route();
            current = current.withTradeRoutes(current.tradeRoutes().stream()
                    .map(item -> item.id().equals(committedRoute.id()) ? committedRoute : item).toList());
            var after = findCarrier(current, route).fleet();
            if (!carrier.fleet().hasInterstellarOrder() && !carrier.fleet().location().inTransit()
                    && (after.hasInterstellarOrder() || after.location().inTransit())) dispatched.add(route.id());
            updated.add(step.route());
            delivered += step.deliveredKg();
        }
        updated.sort(java.util.Comparator.comparing(route -> dispatched.contains(route.id())));
        return new FreightResult(current.withTradeRoutes(updated), delivered);
    }

    private TradeRoute unavailableCarrier(TradeRoute route) {
        if (route.onboardKg() > 1e-9 || !route.cargoManifest().isEmpty()) return route.withLostCarrier();
        if (route.isActive()) return route.withActive(false).withStatus(
                "Carrier unavailable before loading; route paused without purchasing freight.");
        return route;
    }

    private boolean registerCandidatePurchases(GameState before, GameState candidate,
                                              TradeRoute route, MarketPurchaseQueue queue) {
        Map<String, Map<String, Double>> purchased = new java.util.TreeMap<>();
        Map<String, CommercialHub> candidateHubs = new HashMap<>();
        candidate.commercialHubs().forEach(hub -> candidateHubs.put(hub.id(), hub));
        for (CommercialHub oldHub : before.commercialHubs()) {
            CommercialHub newHub = candidateHubs.get(oldHub.id());
            if (newHub == null) continue;
            Map<String, Double> goods = new java.util.TreeMap<>();
            for (var oldOrder : oldHub.activeOrders().values()) {
                var newOrder = newHub.activeOrders().get(oldOrder.resourceId());
                if (newOrder == null) continue;
                double kg = Math.max(0.0, oldOrder.supplyKg() - newOrder.supplyKg());
                if (kg <= 1e-9) continue;
                goods.put(oldOrder.resourceId(), kg);
            }
            boolean asteroidBasePickup = oldHub.id().equals(route.originEntityId())
                    && AsteroidBaseFreight.source(before, route.ownerEntityId(), oldHub.entityId()) != null;
            if (asteroidBasePickup) {
                MarketOrder oldSource = oldHub.activeOrders().get(route.materialId());
                MarketOrder newSource = newHub.activeOrders().get(route.materialId());
                if (oldSource != null && newSource != null && newSource.supplyKg() < oldSource.supplyKg())
                    queue.reconcileStock(oldHub.id(), route.materialId(), newSource.supplyKg());
                goods.remove(route.materialId());
            }
            if (goods.isEmpty()) continue;
            purchased.put(oldHub.id(), goods);
        }
        if (purchased.isEmpty()) return true;
        String buyerId = MarketPurchaseQueue.entityBuyerId(before, route.ownerEntityId());
        queue.reconcileBuyerCredits(buyerId, Math.max(0.0, balance(before, route.ownerEntityId())));
        for (var hubRequest : purchased.entrySet()) {
            CommercialHub hub = before.commercialHubs().stream()
                    .filter(item -> item.id().equals(hubRequest.getKey())).findFirst().orElseThrow();
            for (var request : hubRequest.getValue().entrySet()) {
                MarketOrder order = hub.activeOrders().get(request.getKey());
                queue.reconcileStock(hub.id(), request.getKey(), order.supplyKg());
                var quote = MarketTariffPolicy.quote(before, hub, route.ownerEntityId(), order.pricePerKg());
                queue.submit(buyerId, hub.id(), request.getKey(), request.getValue(),
                        quote.totalPricePerKg(), quote.totalPricePerKg(), quote.hubPricePerKg(),
                        quote.governmentId());
            }
        }
        if (!queue.canFullySettlePending()) {
            queue.discardPending();
            return false;
        }
        var receipts = queue.settlePending();
        for (var receipt : receipts) {
            if (receipt.purchasedKg() + 1e-6 < purchased.get(receipt.hubId())
                    .getOrDefault(receipt.resourceId(), 0.0)) return false;
        }
        return true;
    }

    private Carrier findCarrier(GameState state, TradeRoute route) {
        if (route.assignedFreighterIds().isEmpty()) return null;
        if (state.corporations().stream().noneMatch(item ->
                route.ownerEntityId().equals(item.id()))
                && state.empires().stream().noneMatch(item ->
                route.ownerEntityId().equals(item.id()))) return null;
        String shipId = route.assignedFreighterIds().getFirst();
        for (Fleet fleet : state.fleets()) {
            if (!route.ownerEntityId().equals(fleet.ownerEntityId())) continue;
            for (ShipInstance ship : fleet.ships()) {
                if (!shipId.equals(ship.id()) || !route.ownerEntityId().equals(ship.ownerEntityId()))
                    continue;
                ShipDesign design = state.shipDesigns().stream()
                        .filter(item -> item.id().equals(ship.designId())).findFirst().orElse(null);
                if (ShipCapabilities.cargo(design))
                    return new Carrier(fleet, ship, design);
            }
        }
        return null;
    }

    public record LogisticsResult(
            List<TradeRoute> updatedTradeRoutes,
            List<CommercialHub> updatedCommercialHubs,
            List<Empire> updatedEmpires,
            List<Corporation> updatedCorporations,
            double totalVolumeMovedThisTurnKg
    ) {}

    /** Legacy list-only calculation retained for callers that lack fleet state. Not used by the game tick. */
    @Deprecated(forRemoval = true)
    public LogisticsResult processTradeRoutes(
            List<TradeRoute> routes,
            List<CommercialHub> hubs,
            List<Empire> empires,
            List<Corporation> corporations
    ) {
        if (routes == null || routes.isEmpty()) {
            return new LogisticsResult(
                    routes != null ? routes : List.of(),
                    hubs != null ? hubs : List.of(),
                    empires != null ? empires : List.of(),
                    corporations != null ? corporations : List.of(),
                    0.0
            );
        }

        Map<String, CommercialHub> hubMap = buildHubMap(hubs);
        Map<String, Empire> empireMap = buildEmpireMap(empires);
        Map<String, Corporation> corpMap = buildCorpMap(corporations);

        List<TradeRoute> updatedRoutes = new ArrayList<>();
        double totalVolumeMoved = 0.0;

        for (TradeRoute route : routes) {
            if (!route.isActive()) {
                updatedRoutes.add(route);
                continue;
            }

            CommercialHub originHub = hubMap.get(route.originEntityId());
            CommercialHub destHub = hubMap.get(route.destinationEntityId());

            if (originHub == null || destHub == null) {
                updatedRoutes.add(route);
                continue;
            }

            double actualTransfer = calculateActualTransfer(route, originHub, destHub);
            if (actualTransfer > 0.0) {
                transferStock(route, originHub, destHub, actualTransfer, hubMap);
                applyTransitTariffs(route, actualTransfer, empireMap);

                totalVolumeMoved += actualTransfer;
                updatedRoutes.add(route.withTrip(route.phase(), route.onboardKg(), actualTransfer));
            } else {
                updatedRoutes.add(route);
            }
        }

        return new LogisticsResult(
                updatedRoutes,
                new ArrayList<>(hubMap.values()),
                new ArrayList<>(empireMap.values()),
                new ArrayList<>(corpMap.values()),
                totalVolumeMoved
        );
    }

    private Map<String, CommercialHub> buildHubMap(List<CommercialHub> hubs) {
        Map<String, CommercialHub> map = new HashMap<>();
        if (hubs != null) {
            for (CommercialHub h : hubs) {
                if (h != null) map.put(h.id(), h);
            }
        }
        return map;
    }

    private Map<String, Empire> buildEmpireMap(List<Empire> empires) {
        Map<String, Empire> map = new HashMap<>();
        if (empires != null) {
            for (Empire emp : empires) {
                if (emp != null) map.put(emp.id(), emp);
            }
        }
        return map;
    }

    private Map<String, Corporation> buildCorpMap(List<Corporation> corporations) {
        Map<String, Corporation> map = new HashMap<>();
        if (corporations != null) {
            for (Corporation c : corporations) {
                if (c != null) map.put(c.id(), c);
            }
        }
        return map;
    }

    private double calculateActualTransfer(TradeRoute route, CommercialHub originHub, CommercialHub destHub) {
        MarketOrder originOrder = originHub.activeOrders().get(route.materialId());
        double sourceStock = originOrder != null ? originOrder.supplyKg() : 0.0;

        MarketOrder destOrder = destHub.activeOrders().get(route.materialId());
        double destStock = destOrder != null ? destOrder.supplyKg() : 0.0;

        double availableSurplus = Math.max(0.0, sourceStock - route.minSourceInventoryThresholdKg());
        if (availableSurplus <= 0.0) return 0.0;

        int freighterCount = route.assignedFreighterIds() != null && !route.assignedFreighterIds().isEmpty()
                ? route.assignedFreighterIds().size() : 1;
        double maxHaulCapacity = freighterCount * BASE_FREIGHTER_CAPACITY_KG;
        double desiredTransfer = Math.min(route.transferAmountPerTurnKg(), maxHaulCapacity);
        double roomAtDest = Math.max(0.0, route.maxDestinationCapacityKg() - destStock);

        return Math.min(availableSurplus, Math.min(desiredTransfer, roomAtDest));
    }

    private void transferStock(TradeRoute route, CommercialHub originHub, CommercialHub destHub,
                               double actualTransfer, Map<String, CommercialHub> hubMap) {
        MarketOrder originOrder = originHub.activeOrders().get(route.materialId());
        double sourceStock = originOrder != null ? originOrder.supplyKg() : 0.0;

        Map<String, MarketOrder> originOrders = new HashMap<>(originHub.activeOrders());
        if (originOrder != null) {
            originOrders.put(route.materialId(), new MarketOrder(
                    route.materialId(), Math.max(0.0, sourceStock - actualTransfer),
                    originOrder.demandKg(), originOrder.pricePerKg(), originOrder.shortcomingScore()
            , originOrder == null ? null : originOrder.withSupply(Math.max(0.0, sourceStock - actualTransfer)).oreInventory()));
        }
        CommercialHub updatedOrigin = new CommercialHub(
                originHub.id(), originHub.entityId(), originHub.transactionTariffRate(),
                originHub.storageCapacityKg(),
                Math.max(0.0, originHub.currentStoredWeightKg() - actualTransfer),
                originHub.logisticsRangeUnits(), originOrders, originHub.stockTargets(), originHub.stockHistory(),
                originHub.reservedTradeFuel(), originHub.transactionProfitMarginRate()
        );
        hubMap.put(updatedOrigin.id(), updatedOrigin);

        MarketOrder destOrder = destHub.activeOrders().get(route.materialId());
        double destStock = destOrder != null ? destOrder.supplyKg() : 0.0;
        Map<String, MarketOrder> destOrders = new HashMap<>(destHub.activeOrders());
        double newDestStock = destStock + actualTransfer;
        double destDemand = destOrder != null ? destOrder.demandKg() : 0.0;
        double destPrice = destOrder != null ? destOrder.pricePerKg() : 10.0;
        double destShortcoming = destOrder != null ? destOrder.shortcomingScore() : 0.0;

        var received = new MarketOrder(
                route.materialId(), newDestStock, destDemand, destPrice, destShortcoming
        , destOrder == null ? null : destOrder.oreInventory());
        if (originOrder != null) received = com.spaceconquest.engine.market.OrePricing.withIncoming(received,
                originOrder.oreInventory().take(route.materialId(), actualTransfer, sourceStock), destHub);
        destOrders.put(route.materialId(), received);
        CommercialHub updatedDest = new CommercialHub(
                destHub.id(), destHub.entityId(), destHub.transactionTariffRate(),
                destHub.storageCapacityKg(), destHub.currentStoredWeightKg() + actualTransfer,
                destHub.logisticsRangeUnits(), destOrders, destHub.stockTargets(), destHub.stockHistory(),
                destHub.reservedTradeFuel(), destHub.transactionProfitMarginRate()
        );
        hubMap.put(updatedDest.id(), updatedDest);
    }

    private void applyTransitTariffs(TradeRoute route, double actualTransfer, Map<String, Empire> empireMap) {
        double tariffAmount = actualTransfer * TARIFF_RATE_PERCENT;
        Empire controllingEmpire = empireMap.get(route.ownerEntityId());
        if (controllingEmpire == null && !empireMap.isEmpty()) {
            controllingEmpire = empireMap.values().iterator().next();
        }
        if (controllingEmpire != null) {
            Empire updatedEmpire = new Empire(
                    controllingEmpire.id(), controllingEmpire.name(), controllingEmpire.raceId(),
                    controllingEmpire.societyStructure(), controllingEmpire.treasuryCredits() + tariffAmount,
                    controllingEmpire.corporateTaxRate(), controllingEmpire.controlledSystemIds(),
                    controllingEmpire.ministries(), controllingEmpire.systemGovernorAssignments(),
                    controllingEmpire.unlockedTechIds(), controllingEmpire.activeShipDesignIds(), controllingEmpire.corporateInterestExpenseDeductibility());
            empireMap.put(updatedEmpire.id(), updatedEmpire);
        }
    }

    private RouteStep load(GameState state, TradeRoute route, Carrier carrier) {
        var source = hub(state, route.originEntityId());
        boolean miningBasePickup = source != null
                && AsteroidBaseFreight.source(state, route.ownerEntityId(), source.entityId()) != null;
        var full = load(state, route, carrier, !miningBasePickup);
        var candidate = route.withMarketChoice(full.route().materialId(), full.route().destinationEntityId());
        var destination = hub(state, full.route().destinationEntityId());
        var single = TradeShipmentSizing.choose(state, candidate, route.transferAmountPerTurnKg());
        var mixed = destination == null ? null : TradeBasketPlanner.choose(state, candidate, carrier.fleet(), destination);
        if (mixed != null) {
            double mixedRelief = TradeFuelPriority.relief(state, mixed.shipment());
            double singleRelief = single == null ? 0 : TradeFuelPriority.relief(state, single.shipment());
            if (single == null || mixedRelief > singleRelief + 1e-9
                    || Math.abs(mixedRelief - singleRelief) <= 1e-9
                    && mixed.profit() / mixed.days() > single.profit() / single.days())
                return new RouteStep(mixed.shipment().state(), mixed.shipment().route()
                        .withStatus(String.format("Selected mixed funded shipment: %,.2f kg across %d goods.",
                                mixed.shipment().route().onboardKg(), mixed.shipment().route().cargoManifest().size())), 0);
        }
        if (single != null && TradeFuelPriority.relief(state, single.shipment())
                > TradeFuelPriority.relief(state, full.state(), full.route()) + 1e-9)
            return new RouteStep(single.shipment().state(), single.shipment().route(), 0);
        var after = findCarrier(full.state(), full.route());
        if (full.route().onboardKg() > 0 || after == null || after.fleet().hasInterstellarOrder()
                || after.fleet().location().inTransit()) return full;
        var origin = hub(state, full.route().originEntityId());
        if (origin == null || !FleetPositioning.atHub(state, carrier.fleet(), origin)
                && !(FleetPositioning.hubSite(state, origin) != null && FleetPositioning.hubSite(state, origin).kind() == FleetLocation.Kind.SURFACE
                && carrier.fleet().location().isAt(FleetLocation.Site.orbit(origin.entityId())))) return full;
        var smaller = single;
        return smaller == null ? full : new RouteStep(smaller.shipment().state(), smaller.shipment().route()
                .withStatus(String.format("Selected smaller funded shipment: %,.2f kg.", smaller.shipment().route().onboardKg())), 0);
    }

    /** Pure candidate execution on an immutable snapshot; the tick commits only its selected candidate. */
    public ShipmentPreview previewShipment(GameState state, TradeRoute route) {
        return previewShipment(state, route, Double.POSITIVE_INFINITY);
    }

    public ShipmentPreview previewShipment(GameState state, TradeRoute route, double maximumKg) {
        return previewShipment(state, route, maximumKg, false);
    }

    public ShipmentPreview previewShipment(GameState state, TradeRoute route, double maximumKg, boolean secureReturn) {
        var carrier = findCarrier(state, route);
        if (carrier == null) return null;
        var step = load(state, route, carrier, false, maximumKg, secureReturn);
        var fleet = step.state().fleets().stream().filter(item -> item.id().equals(carrier.fleet().id())).findFirst().orElseThrow();
        return TradeRoute.DELIVERING.equals(step.route().phase()) && (fleet.hasInterstellarOrder() || fleet.location().inTransit())
                ? new ShipmentPreview(step.state(), step.route(), step.preparedFleet()) : null;
    }

    /** Buys the whole basket before testing its shared loaded departure; failure rolls back every good. */
    public ShipmentPreview previewBasket(GameState state, TradeRoute route, Map<String, Double> requested) {
        return previewBasket(state, route, requested, false);
    }

    public ShipmentPreview previewBasket(GameState state, TradeRoute route, Map<String, Double> requested, boolean secureReturn) {
        var carrier = findCarrier(state, route);
        var origin = hub(state, route.originEntityId()); var destination = hub(state, route.destinationEntityId());
        boolean orbitalPickup = carrier != null && origin != null && FleetPositioning.hubSite(state, origin) != null
                && FleetPositioning.hubSite(state, origin).kind() == FleetLocation.Kind.SURFACE
                && !carrier.fleet().location().inTransit() && carrier.fleet().location().current().kind() == FleetLocation.Kind.ORBIT
                && carrier.fleet().location().current().entityId().equals(origin.entityId());
        if (carrier == null || origin == null || destination == null || requested.isEmpty()
                || origin.id().equals(destination.id()) || !FleetPositioning.atHub(state, carrier.fleet(), origin) && !orbitalPickup
                || carrier.fleet().hasInterstellarOrder() || carrier.fleet().location().inTransit()) return null;
        double quantity = requested.values().stream().mapToDouble(Double::doubleValue).sum();
        PortReadiness readiness = prepareCarrierForLeg(state, route, carrier, origin, destination, orbitalPickup,
                requested);
        if (!readiness.ready()) return null;
        double preloadCost = Math.max(0.0, balance(state, route.ownerEntityId())
                - balance(readiness.state(), route.ownerEntityId()));
        state = readiness.state();
        carrier = readiness.carrier();
        origin = hub(state, route.originEntityId());
        destination = hub(state, route.destinationEntityId());
        if (!Double.isFinite(quantity) || quantity <= 1e-6 || quantity > route.transferAmountPerTurnKg() + 1e-6
                || !FreightCapacity.canAdd(carrier.design(), carrier.ship(), quantity)
                || quantity > HubReplenishment.storageRoomKg(state, destination, route.id()) + 1e-6) return null;
        double expectedSale = 0;
        Map<MarketPurchaseQueue.StockKey, Double> openingStock = new HashMap<>();
        for (var item : requested.entrySet()) {
            var seller = origin.activeOrders().get(item.getKey()); var buyer = destination.activeOrders().get(item.getKey());
            double mass = item.getValue();
            if (!Double.isFinite(mass) || mass <= 1e-6 || seller == null || buyer == null
                    || !Double.isFinite(seller.pricePerKg()) || seller.pricePerKg() < 0
                    || !Double.isFinite(buyer.pricePerKg()) || buyer.pricePerKg() <= 0
                    || mass > Math.max(0, seller.supplyKg() - route.minSourceInventoryThresholdKg()) + 1e-6
                    || mass > HubReplenishment.requestedKg(state, destination, item.getKey(), route.id()) + 1e-6
                    || mass > room(state, destination, route.withMarketChoice(item.getKey(), destination.id())) + 1e-6) return null;
            openingStock.put(new MarketPurchaseQueue.StockKey(origin.id(), item.getKey()), seller.supplyKg());
            expectedSale += mass * com.spaceconquest.engine.market.OrePricing.incomingBid(destination, seller) * IndustryMarketProcessor.WHOLESALE_SHARE;
        }
        if (expectedSale > HubReplenishment.buyerCashAvailable(state, destination, route.id()) + 1e-6) return null;
        var purchases = new MarketPurchaseQueue(openingStock,
                Map.of(route.ownerEntityId(), Math.max(0.0, balance(state, route.ownerEntityId()))));
        Map<String, MarketTariffPolicy.Quote> sourceQuotes = new HashMap<>();
        for (var item : requested.entrySet()) {
            var seller = origin.activeOrders().get(item.getKey());
            var quote = MarketTariffPolicy.quote(state, origin, route.ownerEntityId(), seller.pricePerKg());
            sourceQuotes.put(item.getKey(), quote);
            purchases.submit(route.ownerEntityId(), origin.id(), item.getKey(), item.getValue(),
                    quote.totalPricePerKg(), quote.totalPricePerKg(), quote.hubPricePerKg(), quote.governmentId());
        }
        var receipts = purchases.settlePending();
        if (receipts.stream().anyMatch(receipt -> receipt.purchasedKg()
                + 1e-6 < requested.get(receipt.resourceId()))) return null;
        double purchase = receipts.stream().mapToDouble(MarketPurchaseQueue.Receipt::paymentCredits).sum();
        if (!Double.isFinite(purchase)) return null;
        Map<String, Double> tariffs = new HashMap<>();
        for (var receipt : receipts) if (receipt.tariffRecipientId() != null)
            tariffs.merge(receipt.tariffRecipientId(), receipt.tariffCredits(), Double::sum);
        GameState current = settleMarketPurchase(state, route.ownerEntityId(), origin.id(), purchase, tariffs);
        var manifest = new HashMap<String, TradeCargo>();
        for (var item : requested.entrySet()) {
            double price = origin.activeOrders().get(item.getKey()).pricePerKg();
            double paidPrice = sourceQuotes.get(item.getKey()).totalPricePerKg();
            var incoming = com.spaceconquest.engine.industry.OreTransfers.fromHub(hub(current, origin.id()), Map.of(item.getKey(), item.getValue()));
            current = changeHubStock(current, origin.id(), item.getKey(), -item.getValue(), price);
            current = changeShipCargo(current, carrier.ship().id(), item.getKey(), item.getValue());
            current = com.spaceconquest.engine.industry.OreTransfers.addToShip(current, carrier.ship().id(), incoming);
            manifest.put(item.getKey(), new TradeCargo(item.getValue(), item.getValue() * paidPrice));
        }
        if (orbitalPickup) {
            var launch = LaunchService.choose(current, origin.entityId(), route.ownerEntityId(), quantity, false, false, 0);
            if (launch == null) return null;
            double lift = LaunchService.payerOperatingCost(current, launch, route.ownerEntityId());
            current = LaunchService.settle(current, route.ownerEntityId(), launch);
            manifest.replaceAll((material, lot) -> new TradeCargo(lot.massKg(), lot.costCredits() + lift * lot.massKg() / quantity));
        }
        double beforeMove = balance(current, route.ownerEntityId());
        Fleet loaded = findCarrier(current, route).fleet();
        Fleet prepared = loaded;
        if (!TradeLegReadiness.inspect(current, prepared, destination).ready()) return null;
        LocalTravel.Plan departurePlan = null;
        if (secureReturn) {
            var departure = TradeReturnFuel.departure(current, prepared, origin, destination, carrier.ship().id(), manifest, route.roaming());
            if (departure == null) return null;
            current = departure.state(); prepared = departure.planningFleet(); departurePlan = departure.localPlan();
        }
        current = moveToward(current, carrier.fleet().id(), destination, departurePlan);
        Fleet moved = findCarrier(current, route).fleet();
        if (!moved.hasInterstellarOrder() && !moved.location().inTransit()) return null;
        return new ShipmentPreview(current, route.withLoadedManifest(manifest)
                .withOperatingCost(preloadCost + Math.max(0, beforeMove - balance(current, route.ownerEntityId()))), prepared);
    }

    private RouteStep roam(GameState state, TradeRoute route, Carrier carrier) {
        var origin = hub(state, route.originEntityId());
        if (origin == null || !FleetPositioning.atHub(state, carrier.fleet(), origin))
            return load(state, route, carrier, false);
        var selected = RoamingTradePlanner.choose(state, route, carrier.fleet());
        if (selected.shipment() != null)
            return new RouteStep(selected.shipment().state(), selected.shipment().route().withStatus(selected.explanation()), 0);
        var staging = IntermediateTradePlanner.choose(state, route, carrier.fleet());
        return staging == null ? new RouteStep(state, route.withStatus(selected.explanation()), 0)
                : new RouteStep(staging.state(), staging.route(), 0);
    }

    private RouteStep reposition(GameState state, TradeRoute route, Carrier carrier) {
        var flight = carrier.fleet().location().orbitalFlight();
        if (flight != null && flight.failed())
            return new RouteStep(state, route.withStatus("Intermediate stop interrupted: " + flight.message()), 0);
        var depot = hub(state, route.destinationEntityId());
        if (depot == null || !FleetPositioning.atHub(state, carrier.fleet(), depot))
            return new RouteStep(state, route, 0);
        var arrived = route.atNewOrigin(depot.id());
        if (!route.isActive()) return new RouteStep(state, arrived.withStatus("Intermediate stop completed; route is inactive."), 0);
        var selected = RoamingTradePlanner.choose(state, arrived, carrier.fleet());
        return selected.shipment() == null ? new RouteStep(state, arrived.withStatus(selected.explanation()), 0)
                : new RouteStep(selected.shipment().state(), selected.shipment().route().withStatus(selected.explanation()), 0);
    }

    private RouteStep load(GameState state, TradeRoute route, Carrier carrier, boolean chooseMarket) {
        return load(state, route, carrier, chooseMarket, Double.POSITIVE_INFINITY);
    }

    private RouteStep load(GameState state, TradeRoute route, Carrier carrier, boolean chooseMarket, double maximumKg) {
        return load(state, route, carrier, chooseMarket, maximumKg, true);
    }

    private RouteStep load(GameState state, TradeRoute route, Carrier carrier, boolean chooseMarket, double maximumKg, boolean secureReturn) {
        CommercialHub origin = hub(state, route.originEntityId());
        CommercialHub destination = hub(state, route.destinationEntityId());
        boolean orbitalPickup = origin != null && FleetPositioning.hubSite(state, origin) != null
                && FleetPositioning.hubSite(state, origin).kind() == FleetLocation.Kind.SURFACE
                && carrier.fleet().location().isAt(FleetLocation.Site.orbit(origin.entityId()));
        if (origin == null || destination == null)
            return loadPrepared(state, route, carrier, chooseMarket, maximumKg, secureReturn);
        if (!FleetPositioning.atHub(state, carrier.fleet(), origin) && !orbitalPickup)
            return loadPrepared(state, route, carrier, chooseMarket, maximumKg, secureReturn);
        TradeRoute plannedRoute = route;
        if (chooseMarket) {
            MarketChoice choice = bestPricedMarketChoice(state, route, origin, carrier.fleet());
            if (choice != null) plannedRoute = route.withMarketChoice(choice.materialId(), choice.destinationHubId());
        }
        PortReadiness readiness = prepareCarrierForLeg(state, plannedRoute, carrier, origin,
                hub(state, plannedRoute.destinationEntityId()), orbitalPickup);
        if (!readiness.ready()) return new RouteStep(state, route.withStatus(readiness.explanation()), 0);
        double preloadCost = Math.max(0, balance(state, route.ownerEntityId())
                - balance(readiness.state(), route.ownerEntityId()));
        double freightLimit = Math.min(maximumKg, FreightCapacity.remainingKg(
                readiness.carrier().design(), readiness.carrier().ship()));
        RouteStep loaded = loadPrepared(readiness.state(), plannedRoute, readiness.carrier(),
                chooseMarket && plannedRoute == route, freightLimit, secureReturn);
        if (preloadCost <= 1e-9) return loaded;
        return new RouteStep(loaded.state(), loaded.route().withOperatingCost(preloadCost),
                loaded.deliveredKg(), loaded.preparedFleet());
    }

    private PortReadiness prepareCarrierForLeg(GameState state, TradeRoute route, Carrier carrier, CommercialHub origin,
                                               CommercialHub destination, boolean orbitalPickup) {
        return prepareCarrierForLeg(state, route, carrier, origin, destination, orbitalPickup, Map.of());
    }

    private PortReadiness prepareCarrierForLeg(GameState state, TradeRoute route, Carrier carrier, CommercialHub origin,
                                               CommercialHub destination, boolean orbitalPickup,
                                               Map<String, Double> reservedFreightKg) {
        GameState planningState = orbitalPickup ? state
                : withProjectedFreight(state, carrier.fleet().id(), carrier.ship().id(), reservedFreightKg);
        Fleet planningFleet = findCarrier(planningState, route).fleet();
        GameState prepared = orbitalPickup ? state
                : TradeLegReadiness.prepareForFreight(planningState, planningFleet, destination);
        Carrier current = findCarrier(prepared, route);
        if (current == null) return new PortReadiness(state, carrier, false,
                "Waiting: the freight carrier is unavailable at its loading port.");
        var report = TradeLegReadiness.inspect(prepared, current.fleet(), destination);
        if (!report.ready() && Double.isFinite(report.journeyDays())) {
            var supplies = PassengerPortResupply.prepare(prepared, current.fleet(), origin, report.journeyDays());
            if (!supplies.ready()) return new PortReadiness(state, carrier, false, "Waiting: " + supplies.explanation());
            prepared = supplies.state();
            current = findCarrier(prepared, route);
            report = TradeLegReadiness.inspect(prepared, current.fleet(), destination);
        }
        if (!report.ready()) return new PortReadiness(state, carrier, false, report.explanation());
        GameState unprojected = orbitalPickup ? prepared
                : withoutProjectedFreight(prepared, current.fleet().id(), carrier.ship().id(), reservedFreightKg);
        Carrier actualCarrier = findCarrier(unprojected, route);
        return actualCarrier == null ? new PortReadiness(state, carrier, false,
                "Waiting: the freight carrier is unavailable after loading preparation.")
                : new PortReadiness(unprojected, actualCarrier, true, report.explanation());
    }

    private GameState withProjectedFreight(GameState state, String fleetId, String shipId,
                                           Map<String, Double> reservedFreightKg) {
        if (reservedFreightKg == null || reservedFreightKg.isEmpty()) return state;
        return state.withFleets(state.fleets().stream().map(fleet -> !fleet.id().equals(fleetId) ? fleet
                : fleet.withShips(fleet.ships().stream().map(ship -> !ship.id().equals(shipId) ? ship
                : projectedCargo(ship, reservedFreightKg, 1)).toList())).toList());
    }

    private GameState withoutProjectedFreight(GameState state, String fleetId, String shipId,
                                              Map<String, Double> reservedFreightKg) {
        if (reservedFreightKg == null || reservedFreightKg.isEmpty()) return state;
        return state.withFleets(state.fleets().stream().map(fleet -> !fleet.id().equals(fleetId) ? fleet
                : fleet.withShips(fleet.ships().stream().map(ship -> !ship.id().equals(shipId) ? ship
                : projectedCargo(ship, reservedFreightKg, -1)).toList())).toList());
    }

    private ShipInstance projectedCargo(ShipInstance ship, Map<String, Double> projection, int direction) {
        var cargo = new HashMap<>(ship.storedCargoKg());
        projection.forEach((material, kg) -> {
            if (material == null || !Double.isFinite(kg) || kg < 0) return;
            double amount = cargo.getOrDefault(material, 0.0) + direction * kg;
            if (amount <= 1e-9) cargo.remove(material); else cargo.put(material, amount);
        });
        return new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), ship.currentHullHealth(),
                ship.currentShieldHealth(), ship.currentFuelKg(), cargo, ship.passengerCount(), ship.passengerRaceId(),
                ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage(), ship.oreInventory());
    }

    private RouteStep loadPrepared(GameState state, TradeRoute route, Carrier carrier, boolean chooseMarket,
                                   double maximumKg, boolean secureReturn) {
        CommercialHub origin = hub(state, route.originEntityId());
        if (origin == null || FleetPositioning.hubSite(state, origin) == null)
            return new RouteStep(state, route, 0.0);
        boolean surface = FleetPositioning.hubSite(state, origin).kind()
                == FleetLocation.Kind.SURFACE;
        boolean orbitalPickup = surface && carrier.fleet().location()
                .isAt(FleetLocation.Site.orbit(origin.entityId()));
        if (!FleetPositioning.atHub(state, carrier.fleet(), origin) && !orbitalPickup)
            return moveRoute(state, route, carrier.fleet().id(), origin);
        MarketChoice choice = chooseMarket ? bestPricedMarketChoice(state, route, origin, carrier.fleet()) : null;
        if (choice != null) route = route.withMarketChoice(choice.materialId(),
                choice.destinationHubId());
        CommercialHub destination = hub(state, route.destinationEntityId());
        if (destination == null || FleetPositioning.hubSite(state, destination) == null)
            return new RouteStep(state, route, 0.0);
        MarketOrder order = origin.activeOrders().get(route.materialId());
        var baseAtOrigin = AsteroidBaseFreight.atBelt(state, origin.entityId());
        if (baseAtOrigin != null && !route.ownerEntityId().equals(baseAtOrigin.ownerEntityId()))
            return new RouteStep(state, route, 0);
        var baseSource = AsteroidBaseFreight.source(state, route.ownerEntityId(), origin.entityId());
        boolean miningBasePickup = baseSource != null;
        var stationSource = OrbitalStationFreight.atHub(state, origin);
        boolean stationCargoPickup = stationSource != null
                && stationSource.storedCargoKg().containsKey(route.materialId());
        boolean physicalStoragePickup = miningBasePickup || stationCargoPickup;
        double postedSourcePrice = order == null ? MarketProcessor.basePricePerKg(route.materialId()) : order.pricePerKg();
        boolean stationOwnerTransfer = stationCargoPickup
                && route.ownerEntityId().equals(stationSource.ownerEntityId());
        MarketTariffPolicy.Quote sourceQuote = miningBasePickup || stationOwnerTransfer ? null
                : MarketTariffPolicy.quote(state, origin, route.ownerEntityId(), postedSourcePrice);
        double sourcePrice = miningBasePickup || stationOwnerTransfer ? 0.0
                : sourceQuote.totalPricePerKg();
        if ((!physicalStoragePickup && order == null) || !Double.isFinite(sourcePrice) || sourcePrice < 0.0)
            return new RouteStep(state, route, 0.0);
        double availableStock = miningBasePickup ? baseSource.materialKg(route.materialId())
                : stationCargoPickup ? stationSource.storedCargoKg().getOrDefault(route.materialId(), 0.0)
                : order == null ? 0.0 : order.supplyKg();
        double available = Math.max(0.0, availableStock - route.minSourceInventoryThresholdKg());
        double quantity = Math.min(Math.min(maximumKg, route.transferAmountPerTurnKg()),
                Math.min(available, Math.min(room(state, destination, route),
                        FreightCapacity.remainingKg(carrier.design(), carrier.ship()))));
        var sourceOre = miningBasePickup && availableStock > 0
                ? AsteroidBaseFreight.take(baseSource, route.materialId(), Math.min(available, Math.min(route.transferAmountPerTurnKg(), carrier.design().maxCargoMassKg())))
                : stationCargoPickup && availableStock > 0
                ? stationSource.storedOreInventory().take(route.materialId(),
                Math.min(available, Math.min(route.transferAmountPerTurnKg(), carrier.design().maxCargoMassKg())),
                availableStock)
                : order == null ? com.spaceconquest.engine.industry.OreInventory.empty()
                : order.oreInventory().take(route.materialId(), Math.min(availableStock, Math.max(0, order.supplyKg())), order.supplyKg());
        var sourceAssay = physicalStoragePickup ? sourceOre.assay(route.materialId(), sourceOre.massKg(route.materialId()))
                : order == null ? com.spaceconquest.engine.industry.OreAssay.standard(route.materialId())
                : order.oreInventory().assay(route.materialId(), order.supplyKg());
        double bid = com.spaceconquest.engine.market.OrePricing.bidPrice(destination, route.materialId(), sourceAssay)
                * IndustryMarketProcessor.WHOLESALE_SHARE;
        if (!Double.isFinite(bid) || bid <= 0) return new RouteStep(state, route, 0);
        quantity = Math.min(quantity, Math.min(HubReplenishment.storageRoomKg(state, destination, route.id()),
                Math.min(HubReplenishment.requestedKg(state, destination, route.materialId(), route.id()),
                        HubReplenishment.buyerCashAvailable(state, destination, route.id()) / bid)));
        if (!Double.isFinite(quantity) || quantity <= 0.000001)
            return new RouteStep(state, route, 0.0);
        Shipment affordable = affordableShipment(state, route, origin, carrier.design(),
                quantity, miningBasePickup ? 0 : sourcePrice, balance(state, route.ownerEntityId()),
                orbitalPickup, com.spaceconquest.engine.ship.ShipPayloadCapacity.occupiedKg(carrier.ship()),
                carrier.ship().passengerCount() > 0);
        if (affordable == null) return new RouteStep(state, route, 0);
        quantity = affordable.massKg();
        double lift = LaunchService.payerOperatingCost(state, affordable.launch(),
                route.ownerEntityId());
        if (surface && !orbitalPickup) lift = 0; // Settle the complete carrier launch after loading and refueling.
        double purchase = miningBasePickup || stationOwnerTransfer ? 0 : quantity * sourcePrice;
        double sourceTariff = 0.0;
        if (!Double.isFinite(lift) || !Double.isFinite(purchase)
                || quantity <= 0.000001)
            return new RouteStep(state, route, 0.0);
        if (!miningBasePickup && !stationOwnerTransfer) {
            var purchases = new MarketPurchaseQueue(Map.of(new MarketPurchaseQueue.StockKey(origin.id(),
                    route.materialId()), availableStock),
                    Map.of(route.ownerEntityId(), Math.max(0.0, balance(state, route.ownerEntityId()))));
            purchases.submit(route.ownerEntityId(), origin.id(), route.materialId(), quantity,
                    sourceQuote.totalPricePerKg(), sourceQuote.totalPricePerKg(),
                    sourceQuote.hubPricePerKg(), sourceQuote.governmentId());
            var receipt = purchases.settlePending().getFirst();
            if (receipt.purchasedKg() + 1e-6 < quantity)
                return new RouteStep(state, route, 0.0);
            purchase = receipt.paymentCredits();
            sourceTariff = receipt.tariffCredits();
        }
        GameState current = miningBasePickup ? AsteroidBaseFreight.remove(state, baseSource, route.materialId(), quantity)
                : settleMarketPurchase(state, route.ownerEntityId(), origin.id(), purchase,
                sourceTariff > 1e-9 ? Map.of(sourceQuote.governmentId(), sourceTariff) : Map.of());
        if (affordable.launch() != null && orbitalPickup)
            current = LaunchService.settle(current, route.ownerEntityId(), affordable.launch());
        if (!miningBasePickup) current = changeHubStock(current, origin.id(), route.materialId(), -quantity, postedSourcePrice);
        if (stationCargoPickup) current = OrbitalStationFreight.replace(current,
                OrbitalStationFreight.remove(stationSource, route.materialId(), quantity));
        current = changeShipCargo(current, carrier.ship().id(), route.materialId(), quantity);
        var loadedOre = physicalStoragePickup ? sourceOre.take(route.materialId(), quantity, sourceOre.massKg(route.materialId()))
                : com.spaceconquest.engine.industry.OreTransfers.fromHub(origin, Map.of(route.materialId(), quantity));
        current = com.spaceconquest.engine.industry.OreTransfers.addToShip(current, carrier.ship().id(), loadedOre);
        double beforeMove = balance(current, route.ownerEntityId());
        if (carrier.design().powerProfile() != null || com.spaceconquest.engine.ship.PropulsionCatalog.mainDrive(carrier.design().equippedModuleIds()) != null
                || !FleetPositioning.systemForHub(current, destination).equals(carrier.fleet().currentSystemId())) {
            Fleet loaded = current.fleets().stream().filter(item -> item.id().equals(carrier.fleet().id())).findFirst().orElseThrow();
            if (!orbitalPickup) current = TradeLegReadiness.prepare(current, loaded, destination);
            loaded = current.fleets().stream().filter(item -> item.id().equals(carrier.fleet().id())).findFirst().orElseThrow();
            var readiness = TradeLegReadiness.inspect(current, loaded, destination);
            if (!readiness.ready()) return new RouteStep(state, route.withStatus(readiness.explanation()), 0);
        }
        Fleet prepared = current.fleets().stream().filter(item -> item.id().equals(carrier.fleet().id())).findFirst().orElseThrow();
        LocalTravel.Plan departurePlan = null;
        if (secureReturn) {
            var departure = TradeReturnFuel.departure(current, prepared, origin, destination, carrier.ship().id(),
                    Map.of(route.materialId(), new TradeCargo(quantity, purchase + lift)), route.roaming());
            if (departure == null) current = null;
            else { current = departure.state(); prepared = departure.planningFleet(); departurePlan = departure.localPlan(); }
        }
        if (current == null) return new RouteStep(state, route.withStatus("Waiting: return fuel cannot be secured at the destination."), 0);
        if (surface && !orbitalPickup && !route.roaming()) {
            CarrierDeparture departure = departFromSurface(current, carrier.fleet().id(), origin.entityId());
            current = departure.state();
            lift = departure.launchCostCredits();
        } else current = moveToward(current, carrier.fleet().id(), destination, departurePlan);
        Fleet moved = findCarrier(current, route).fleet();
        if (!moved.hasInterstellarOrder() && !moved.location().inTransit()) return new RouteStep(state, route, 0);
        double fuelCost = Math.max(0.0, beforeMove - balance(current, route.ownerEntityId())
                - (surface && !orbitalPickup ? lift : 0));
        return new RouteStep(current, route.withLoadedCargo(quantity, purchase + lift)
                .withOperatingCost(fuelCost), 0.0, prepared);
    }

    private MarketChoice bestPricedMarketChoice(GameState state, TradeRoute route,
                                                CommercialHub origin, Fleet fleet) {
        MarketChoice best = null;
        String fromSystem = FleetPositioning.systemForHub(state, origin);
        FleetLocation.Site fromSite = FleetPositioning.hubSite(state, origin);
        for (MarketOrder source : origin.activeOrders().values()) {
            if (!Double.isFinite(source.supplyKg())
                    || source.supplyKg() <= route.minSourceInventoryThresholdKg()
                    || !Double.isFinite(source.pricePerKg()) || source.pricePerKg() < 0.0) continue;
            for (CommercialHub candidate : state.commercialHubs()) {
                if (candidate.id().equals(origin.id())
                        || FleetPositioning.hubSite(state, candidate) == null) continue;
                MarketOrder buyer = candidate.activeOrders().get(source.resourceId());
                if (buyer == null || HubReplenishment.requestedKg(state, candidate, source.resourceId(), route.id()) <= 0.0 || buyer.pricePerKg() < 0.0
                        || hubCash(state, candidate.id()) <= 0.0) continue;
                String toSystem = FleetPositioning.systemForHub(state, candidate);
                if (toSystem != null && !toSystem.equals(fleet.currentSystemId())) {
                    var supplied = TradeLegReadiness.prepare(state, fleet, candidate);
                    var ready = supplied.fleets().stream().filter(item -> item.id().equals(fleet.id())).findFirst().orElseThrow();
                    if (!TradeLegReadiness.inspect(supplied, ready, candidate).ready()) continue;
                }
                double transitDays = fromSystem != null && fromSystem.equals(toSystem)
                        ? FleetLocation.travelDays(fromSite, FleetPositioning.hubSite(state, candidate))
                        : 8.0;
                double wholesaleBid = com.spaceconquest.engine.market.OrePricing.incomingBid(candidate, source) * IndustryMarketProcessor.WHOLESALE_SHARE;
                double landedSourcePrice = MarketTariffPolicy.quote(state, origin,
                        route.ownerEntityId(), source.pricePerKg()).totalPricePerKg();
                double transportPenalty = Math.max(0.01, landedSourcePrice * 0.025) * transitDays;
                double margin = wholesaleBid - landedSourcePrice - transportPenalty;
                if (margin <= 0.0) continue;
                boolean resupply = com.spaceconquest.engine.ship.FleetPortReadiness.inspect(state, fleet, candidate).available();
                double pricePull = 1.0 + Math.clamp(buyer.demandKg()
                        / Math.max(1.0, buyer.supplyKg()), 0.0, 2.0);
                double score = margin * pricePull;
                if (best == null || resupply && !best.resupplyAvailable()
                        || resupply == best.resupplyAvailable() && score > best.score())
                    best = new MarketChoice(source.resourceId(), candidate.id(), score, resupply);
            }
        }
        return best;
    }

    private RouteStep deliver(GameState state, TradeRoute route, Carrier carrier) {
        return deliver(state, route, carrier, true);
    }
    private RouteStep deliver(GameState state, TradeRoute route, Carrier carrier, boolean beginReturn) {
        CommercialHub destination = hub(state, route.destinationEntityId());
        if (destination == null) return new RouteStep(state, route, 0.0);
        if (!FleetPositioning.atHub(state, carrier.fleet(), destination))
            return moveRoute(state, route, carrier.fleet().id(), destination);
        GameState current = state;
        TradeRoute delivered = route;
        double quantity = 0;
        for (String material : route.cargoManifest().keySet().stream().sorted().toList()) {
            var step = deliverMaterial(current, delivered.withMarketChoice(material, destination.id()), carrier);
            current = step.state(); delivered = step.route(); quantity += step.deliveredKg();
        }
        if (route.roaming() && delivered.onboardKg() <= 1e-6) {
            double beforeClaim = balance(current, route.ownerEntityId());
            current = TradeReturnFuel.claim(current, findCarrier(current, route).fleet());
            return new RouteStep(current, delivered.atNewOrigin(destination.id()).withOperatingCost(
                    Math.max(0, beforeClaim - balance(current, route.ownerEntityId()))), quantity);
        }
        CommercialHub origin = hub(current, route.originEntityId());
        double beforeMove = balance(current, route.ownerEntityId());
        if (beginReturn && TradeRoute.RETURNING.equals(delivered.phase()) && origin != null
                && carrier.ship().passengerCount() > 0) {
            return new RouteStep(current, delivered.withStatus(
                    "At port; securing crew provisions for the return leg."), quantity);
        }
        if (beginReturn && TradeRoute.RETURNING.equals(delivered.phase()) && origin != null)
            current = moveToward(current, carrier.fleet().id(), origin);
        return new RouteStep(current, delivered.withOperatingCost(Math.max(0, beforeMove - balance(current, route.ownerEntityId()))), quantity);
    }
    /** Discarded exact delivery and funded return, without processing unrelated routes or advancing a tick. */
    boolean deliveryFundsReturn(GameState state, TradeRoute route) {
        return fundedDelivery(state, route) != null;
    }
    /** Forecasts a real sale and paid working stores, leaving the carrier at its arrival port. */
    GameState fundedDelivery(GameState state, TradeRoute route) {
        var carrier = findCarrier(state, route); if (carrier == null) return null;
        var delivered = deliver(state, route, carrier, false);
        if (delivered.route().onboardKg() > 1e-6) return null;
        var current = TradeLegReadiness.prepare(delivered.state(), findCarrier(delivered.state(), route).fleet(), hub(state, route.originEntityId()));
        return TradeLegReadiness.inspect(current, findCarrier(current, route).fleet(), hub(current, route.originEntityId())).ready() ? current : null;
    }

    private RouteStep deliverMaterial(GameState state, TradeRoute route, Carrier carrier) {
        CommercialHub destination = hub(state, route.destinationEntityId());
        MarketOrder destinationOrder = destination.activeOrders().get(route.materialId());
        double postedPrice = destinationOrder == null
                ? MarketProcessor.basePricePerKg(route.materialId())
                : destinationOrder.pricePerKg();
        if (!Double.isFinite(postedPrice) || postedPrice < 0.0)
            return new RouteStep(state, route, 0.0);
        var liveShip = findCarrier(state, route).ship();
        double carried = liveShip.storedCargoKg().getOrDefault(route.materialId(), 0.0);
        double bid = com.spaceconquest.engine.market.OrePricing.bidPrice(destination, route.materialId(),
                liveShip.oreInventory().assay(route.materialId(), carried)) * IndustryMarketProcessor.WHOLESALE_SHARE;
        // Targets and route stock caps govern dispatch. The hub buys committed arrivals into inventory.
        double quantity = Math.min(route.cargoManifest().get(route.materialId()).massKg(), Math.min(
                HubReplenishment.storageRoomKg(state, destination, route.id()),
                Math.min(carrier.ship().storedCargoKg().getOrDefault(route.materialId(), 0.0),
                        bid <= 0 ? Double.MAX_VALUE : hubCash(state, destination.id()) / bid)));
        var stationDestination = OrbitalStationFreight.atHub(state, destination);
        if (stationDestination != null)
            quantity = Math.min(quantity, stationDestination.remainingCargoCapacityKg());
        if (quantity <= 0.000001) return new RouteStep(state, route, 0.0);
        double sale = quantity * bid;
        double tariffBase = com.spaceconquest.engine.market.MarketHubPricing.buyerPrice(destination,
                bid / IndustryMarketProcessor.WHOLESALE_SHARE) * quantity;
        double tariff = tariffBase * com.spaceconquest.engine.market.MarketTariffPolicy
                .tariffRate(state, destination, route.ownerEntityId());
        String controller = controllingEmpire(state, FleetPositioning.systemForHub(state, destination));
        GameState current = settleHub(state, route.ownerEntityId(), destination.id(), sale);
        current = charge(current, route.ownerEntityId(), controller, 0.0, tariff);
        String ownerType = current.corporations().stream().anyMatch(owner ->
                owner.id().equals(route.ownerEntityId())) ? "CORPORATION" : "EMPIRE";
        var financialLedger = current.financialDebtLedger().recordTradeRouteDelivery(ownerType,
                route.ownerEntityId(), destination.id(), controller, sale, tariff, current.turn(), route.id());
        current = current.toBuilder().financialDebtLedger(financialLedger).build();
        current = changeHubStock(current, destination.id(), route.materialId(),
                quantity, postedPrice);
        var incomingOre = liveShip.oreInventory().take(route.materialId(), quantity, carried);
        current = com.spaceconquest.engine.industry.OreTransfers.addToHub(current, destination.id(), incomingOre);
        if (stationDestination != null) current = OrbitalStationFreight.replace(current,
                OrbitalStationFreight.add(stationDestination, route.materialId(), quantity, incomingOre));
        current = changeShipCargo(current, carrier.ship().id(), route.materialId(), -quantity);
        TradeRoute delivered = route.withDeliveredCargo(quantity, sale, tariff);
        return new RouteStep(current, delivered, quantity);
    }

    private RouteStep returnCarrier(GameState state, TradeRoute route, Carrier carrier) {
        CommercialHub origin = hub(state, route.originEntityId());
        if (origin == null) return new RouteStep(state, route, 0.0);
        if (FleetPositioning.atHub(state, carrier.fleet(), origin))
            return new RouteStep(state, route.withTrip(TradeRoute.LOADING, 0.0, 0.0), 0.0);
        if (carrier.ship().passengerCount() > 0 && !carrier.fleet().location().inTransit()
                && !carrier.fleet().hasInterstellarOrder()) {
            CommercialHub currentPort = state.commercialHubs().stream()
                    .filter(port -> FleetPositioning.atHub(state, carrier.fleet(), port))
                    .findFirst().orElse(null);
            if (currentPort == null)
                return new RouteStep(state, route.withStatus(
                        "Waiting: crew provisions must be loaded at an accessible port before returning."), 0.0);
            double beforeSupply = balance(state, route.ownerEntityId());
            PortReadiness readiness = prepareCarrierForLeg(state, route, carrier, currentPort, origin, false);
            if (!readiness.ready()) return new RouteStep(state,
                    route.withStatus(readiness.explanation()), 0.0);
            double supplyCost = Math.max(0.0, beforeSupply - balance(readiness.state(), route.ownerEntityId()));
            RouteStep returning = moveRoute(readiness.state(), route, carrier.fleet().id(), origin);
            return new RouteStep(returning.state(), returning.route().withOperatingCost(supplyCost),
                    returning.deliveredKg(), returning.preparedFleet());
        }
        return moveRoute(state, route, carrier.fleet().id(), origin);
    }

    private RouteStep moveRoute(GameState state, TradeRoute route, String fleetId,
                               CommercialHub destination) {
        double before = balance(state, route.ownerEntityId());
        GameState moved = moveToward(state, fleetId, destination);
        double fuelCost = Math.max(0.0, before - balance(moved, route.ownerEntityId()));
        return new RouteStep(moved, route.withOperatingCost(fuelCost), 0.0);
    }

    private CommercialHub hub(GameState state, String hubId) {
        return state.commercialHubs().stream().filter(item -> hubId.equals(item.id()))
                .findFirst().orElse(null);
    }

    private double room(GameState state, CommercialHub hub, TradeRoute route) {
        MarketOrder order = hub.activeOrders().get(route.materialId());
        double materialStock = order == null ? 0.0 : order.supplyKg();
        double reserveRoom = Math.max(0.0,
                HubReplenishment.targetStockKg(hub, route.materialId()) - materialStock);
        return Math.max(0.0, Math.min(route.maxDestinationCapacityKg() - materialStock,
                Math.min(com.spaceconquest.engine.market.MarketStoragePolicy.availableKg(state, hub), reserveRoom)));
    }

    private GameState changeHubStock(GameState state, String hubId, String materialId,
                                     double delta, double defaultPrice) {
        List<CommercialHub> hubs = new ArrayList<>(state.commercialHubs());
        for (int index = 0; index < hubs.size(); index++) {
            CommercialHub hub = hubs.get(index);
            if (!hubId.equals(hub.id())) continue;
            Map<String, MarketOrder> orders = new HashMap<>(hub.activeOrders());
            MarketOrder old = orders.get(materialId);
            orders.put(materialId, new MarketOrder(materialId,
                    Math.max(0.0, (old == null ? 0.0 : old.supplyKg()) + delta),
                    old == null ? 0.0 : old.demandKg(),
                    old == null ? defaultPrice : old.pricePerKg(),
                    old == null ? 0.0 : old.shortcomingScore(), old == null ? null : old.withSupply(Math.max(0.0, (old == null ? 0.0 : old.supplyKg()) + delta)).oreInventory()));
            hubs.set(index, hub.withInventory(state.turn(), Math.max(0.0, hub.currentStoredWeightKg() + delta), orders));
            break;
        }
        return state.withCommercialHubs(hubs);
    }

    private GameState changeShipCargo(GameState state, String shipId, String materialId,
                                      double delta) {
        List<Fleet> fleets = new ArrayList<>(state.fleets());
        for (int fleetIndex = 0; fleetIndex < fleets.size(); fleetIndex++) {
            Fleet fleet = fleets.get(fleetIndex);
            List<ShipInstance> ships = new ArrayList<>(fleet.ships());
            for (int shipIndex = 0; shipIndex < ships.size(); shipIndex++) {
                ShipInstance ship = ships.get(shipIndex);
                if (!shipId.equals(ship.id())) continue;
                Map<String, Double> cargo = new HashMap<>(ship.storedCargoKg());
                cargo.put(materialId, Math.max(0.0,
                        cargo.getOrDefault(materialId, 0.0) + delta));
                ships.set(shipIndex, new ShipInstance(ship.id(), ship.designId(),
                        ship.ownerEntityId(), ship.currentHullHealth(),
                        ship.currentShieldHealth(), ship.currentFuelKg(), Map.copyOf(cargo),
                        ship.passengerCount(), ship.passengerRaceId(), ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage()).withOreInventory(ship.oreInventory().adjusted(ship.storedCargoKg(), Map.copyOf(cargo))));
                fleets.set(fleetIndex, fleet.withShips(ships));
                return state.withFleets(fleets);
            }
        }
        return state;
    }

    GameState moveToward(GameState state, String fleetId, CommercialHub destination) {
        return moveToward(state, fleetId, destination, null);
    }
    private GameState moveToward(GameState state, String fleetId, CommercialHub destination, LocalTravel.Plan departurePlan) {
        String systemId = FleetPositioning.systemForHub(state, destination);
        FleetLocation.Site site = FleetPositioning.hubSite(state, destination);
        if (systemId == null || site == null) return state;
        List<Fleet> fleets = new ArrayList<>(state.fleets());
        for (int index = 0; index < fleets.size(); index++) {
            Fleet fleet = fleets.get(index);
            if (!fleetId.equals(fleet.id()) || fleet.hasInterstellarOrder()
                    || fleet.location().inTransit()) continue;
            Fleet moved = fleet;
            if (!systemId.equals(fleet.currentSystemId())) {
                GameState beforeDeparture = state;
                GameState supplied = TradeLegReadiness.prepare(state, fleet, destination);
                Fleet readyFleet = supplied.fleets().stream().filter(item -> item.id().equals(fleetId)).findFirst().orElseThrow();
                if (!TradeLegReadiness.inspect(supplied, readyFleet, destination).ready()) continue;
                state = supplied;
                fleets = new ArrayList<>(state.fleets());
                fleet = fleets.get(index);
                Fleet launchFleet = fleet;
                LocalTravel.Plan launchPlan = null;
                if (!fleet.location().isAt(FleetLocation.Site.deepSpace())) {
                    GameState ready = prepareLocalDeparture(state, fleet,
                            FleetLocation.Site.deepSpace());
                    if (ready == null) continue;
                    state = ready;
                    fleets = new ArrayList<>(state.fleets());
                    fleet = fleets.get(index);
                    LocalTravel.Plan local = TradeLegReadiness.departureLocal(state, fleet);
                    if (local == null) continue;
                    launchFleet = fleet;
                    launchPlan = local;
                    fleet = LocalTravel.depart(fleet, FleetLocation.Site.deepSpace(), local);
                }
                com.spaceconquest.engine.ship.InterstellarTravel.Plan plan =
                        TradeLegReadiness.crossing(state, launchPlan == null ? fleet
                                : LocalTravel.projectedArrival(LocalSpacePowerForecast.consume(state, launchFleet,
                                        FleetLocation.Site.deepSpace(), launchPlan), FleetLocation.Site.deepSpace(), launchPlan), destination);
                if (plan == null || !com.spaceconquest.engine.ship.ShipPowerForecast.ready(
                        com.spaceconquest.engine.ship.ShipPowerForecast.departure(state, launchFleet,
                                FleetLocation.Site.deepSpace(), launchPlan, plan))) {
                    state = beforeDeparture;
                    fleets = new ArrayList<>(state.fleets());
                    continue;
                }
                Fleet fueled = com.spaceconquest.engine.ship.InterstellarTravel
                        .commitReactorFuel(fleet, plan);
                moved = new Fleet(fleet.id(), fleet.name(), fleet.ownerEntityId(),
                        fleet.currentSystemId(), systemId, fleet.coordinateX(),
                        fleet.coordinateY(), 0.0, false, fleet.fleetStance(),
                        fueled.ships(), fleet.location(), plan.mode(), plan.days(),
                        plan.distanceMeters(), plan.accelerationMps2(), 0.0,
                        plan.peakSpeedMps(), plan.fuelBudgetKg(), null, plan.propulsion()).withFuelPolicy(fleet.fuelPolicy()).withShieldPolicy(fleet.shieldPolicy()).withEscortOrder(fleet.escortOrder())
                        .withCombatTargetSubsystem(fleet.combatTargetSubsystem());
            } else if (!fleet.location().isAt(site)) {
                GameState ready = departurePlan == null ? prepareLocalDeparture(state, fleet, site) : state;
                if (ready == null) continue;
                state = ready;
                fleets = new ArrayList<>(state.fleets());
                fleet = fleets.get(index);
                LocalTravel.Plan local = departurePlan == null ? TradeLocalPlan.plan(state, fleet, site) : departurePlan;
                if (local == null || !com.spaceconquest.engine.ship.ShipPowerForecast.ready(com.spaceconquest.engine.ship.ShipPowerForecast.departure(state, fleet, site, local, null))) continue;
                moved = LocalTravel.depart(fleet, site, local);
            }
            fleets.set(index, moved);
            break;
        }
        return state.withFleets(fleets);
    }

    private GameState prepareLocalDeparture(GameState state, Fleet fleet,
                                            FleetLocation.Site destination) {
        CommercialHub target = state.commercialHubs().stream()
                .filter(hub -> fleet.currentSystemId().equals(FleetPositioning.systemForHub(state, hub))
                        && destination.equals(FleetPositioning.hubSite(state, hub))).findFirst().orElse(null);
        GameState ready;
        if (target != null) {
            ready = TradeLegReadiness.prepare(state, fleet, target);
        } else {
            ready = com.spaceconquest.engine.ship.ShipPowerResupply.prepareLocal(
                    refuelForLocalLeg(state, fleet, destination), fleet, destination);
            ready = refuelForLocalLeg(ready, fleet, destination);
        }
        Fleet updated = ready.fleets().stream().filter(item -> fleet.id().equals(item.id()))
                .findFirst().orElse(null);
        LocalTravel.Plan plan = updated == null ? null : TradeLocalPlan.plan(ready, updated, destination);
        if (plan == null || !com.spaceconquest.engine.ship.ShipPowerForecast.ready(
                com.spaceconquest.engine.ship.ShipPowerForecast.departure(ready, updated, destination, plan, null)))
            return null;
        if (updated.location().current().kind() != FleetLocation.Kind.SURFACE)
            return ready;
        LaunchService.Plan launch = LocalTravel.surfaceLaunchPlan(ready, updated);
        return launch == null ? null : LaunchService.settle(ready,
                updated.ownerEntityId(), launch);
    }

    private GameState refuelForLocalLeg(GameState state, Fleet fleet,
                                       FleetLocation.Site destination) {
        if (TradeLocalPlan.plan(state, fleet, destination) != null
                || fleet.location().current().kind() == FleetLocation.Kind.DEEP_SPACE)
            return state;
        String hubBody = fleet.location().current().entityId();
        GameState current = state;
        for (ShipInstance original : fleet.ships()) {
            ShipInstance ship = current.fleets().stream()
                    .flatMap(item -> item.ships().stream())
                    .filter(item -> original.id().equals(item.id())).findFirst().orElse(original);
            ShipDesign design = current.shipDesigns().stream()
                    .filter(item -> ship.designId().equals(item.id())).findFirst().orElse(null);
            if (design == null || PropulsionCatalog.mainDrive(design.equippedModuleIds()) == null)
                continue;
            double needed = LocalTravel.requiredPropellantKg(current, design, ship,
                    fleet.location().current(), destination);
            if (!Double.isFinite(needed) || needed <= 0.0) continue;
            double room = design.fuelCapacityKg() - ship.currentFuelKg();
            var currentHub = current.commercialHubs().stream()
                    .filter(item -> hubBody.equals(item.entityId())).findFirst().orElse(null);
            boolean normalPriceFull = currentHub != null
                    && com.spaceconquest.engine.ship.ShipFuelPurchasePolicy.normalPriceForFullTank(current, ship, currentHub);
            double reserve = fleet.fuelPolicy().reserveKg(current, fleet, ship);
            double safeAllowance = Math.max(1.0, needed * 1.05 + reserve - ship.currentFuelKg());
            double quantity = Math.min(room, normalPriceFull ? room : safeAllowance);
            if (quantity > 0.0)
                current = ShipFueling.refuel(current, ship.id(), hubBody, quantity);
        }
        return current;
    }

    private double balance(GameState state, String ownerId) {
        return state.corporations().stream().filter(item -> ownerId.equals(item.id()))
                .mapToDouble(Corporation::liquidCapitalReserves).findFirst().orElseGet(() ->
                state.empires().stream().filter(item -> ownerId.equals(item.id()))
                        .mapToDouble(Empire::treasuryCredits).findFirst().orElse(0.0));
    }

    private double hubCash(GameState state, String hubId) {
        return state.marketAccounts().stream().filter(account -> hubId.equals(account.hubId()))
                .mapToDouble(MarketAccount::unsettledSalesCredits).findFirst().orElse(0.0);
    }

    private Shipment affordableShipment(GameState state, TradeRoute route, CommercialHub origin,
                                        ShipDesign design, double desiredKg, double pricePerKg,
                                        double availableCredits, boolean orbitalPickup,
                                        double onboardPayloadKg, boolean passengers) {
        Shipment desired = affordableCandidate(state, route, origin, design, desiredKg,
                pricePerKg, availableCredits, orbitalPickup, onboardPayloadKg, passengers);
        if (desired != null) return desired;
        double low = 0.0;
        double high = desiredKg;
        for (int attempt = 0; attempt < 36; attempt++) {
            double trial = (low + high) * 0.5;
            if (affordableCandidate(state, route, origin, design, trial, pricePerKg,
                    availableCredits, orbitalPickup, onboardPayloadKg, passengers) != null) low = trial;
            else high = trial;
        }
        if (low <= 0.000001) return new Shipment(0.0, null);
        return affordableCandidate(state, route, origin, design, low, pricePerKg,
                availableCredits, orbitalPickup, onboardPayloadKg, passengers);
    }

    private Shipment affordableCandidate(GameState state, TradeRoute route,
                                          CommercialHub origin, ShipDesign design,
                                          double quantity, double pricePerKg,
                                          double availableCredits, boolean orbitalPickup,
                                          double onboardPayloadKg, boolean passengers) {
        if (quantity <= 0.0 || quantity * pricePerKg > availableCredits) return null;
        if (FleetPositioning.hubSite(state, origin).kind() != FleetLocation.Kind.SURFACE)
            return new Shipment(quantity, null);
        GameState afterCargo = changeHubStock(state, origin.id(), route.materialId(),
                -quantity, pricePerKg);
        double launchPayload = orbitalPickup ? quantity : quantity + onboardPayloadKg;
        LaunchService.Plan launch = LaunchService.choose(afterCargo, origin.entityId(),
                route.ownerEntityId(), launchPayload, passengers, !orbitalPickup,
                design.totalDryMassKg());
        return launch != null && quantity * pricePerKg
                + LaunchService.payerOperatingCost(state, launch, route.ownerEntityId())
                <= availableCredits + 0.000001 ? new Shipment(quantity, launch) : null;
    }

    private CarrierDeparture departFromSurface(GameState state, String fleetId, String bodyId) {
        Fleet departing = state.fleets().stream().filter(fleet -> fleet.id().equals(fleetId)).findFirst().orElse(null);
        if (departing == null) return new CarrierDeparture(state, 0);
        FleetLocation.Site destination = FleetLocation.Site.orbit(bodyId);
        GameState ready = com.spaceconquest.engine.ship.ShipPowerResupply.prepareLocal(
                refuelForLocalLeg(state, departing, destination), departing, destination);
        ready = refuelForLocalLeg(ready, departing, destination);
        Fleet updated = ready.fleets().stream().filter(fleet -> fleet.id().equals(fleetId)).findFirst().orElseThrow();
        LocalTravel.Plan plan = TradeLocalPlan.plan(ready, updated, destination);
        if (plan == null || !com.spaceconquest.engine.ship.ShipPowerForecast.ready(
                com.spaceconquest.engine.ship.ShipPowerForecast.departure(ready, updated, destination, plan, null)))
            return new CarrierDeparture(state, 0);
        LaunchService.Plan launch = LocalTravel.surfaceLaunchPlan(ready, updated);
        if (launch == null) return new CarrierDeparture(state, 0);
        ready = LaunchService.settle(ready, updated.ownerEntityId(), launch);
        state = ready;
        GameState departureState = state;
        List<Fleet> fleets = state.fleets().stream().map(fleet ->
                fleetId.equals(fleet.id()) ? LocalTravel.depart(fleet,
                        FleetLocation.Site.orbit(bodyId), TradeLocalPlan.plan(departureState, fleet,
                                FleetLocation.Site.orbit(bodyId))) : fleet).toList();
        return new CarrierDeparture(state.withFleets(fleets),
                LaunchService.payerOperatingCost(ready, launch, updated.ownerEntityId()));
    }

    /** Splits a buyer payment between the source hub and tariff governments. */
    private GameState settleMarketPurchase(GameState state, String ownerId, String hubId,
                                           double totalPayment, Map<String, Double> tariffs) {
        double tariffTotal = tariffs.values().stream().mapToDouble(Double::doubleValue).sum();
        GameState current = settleHub(state, ownerId, hubId,
                -Math.max(0.0, totalPayment - tariffTotal));
        for (var tariff : tariffs.entrySet())
            current = charge(current, ownerId, tariff.getKey(), 0.0, tariff.getValue());
        return current;
    }

    /** Positive ownerDelta sells to the hub; negative ownerDelta buys from it. */
    private GameState settleHub(GameState state, String ownerId, String hubId,
                                double ownerDelta) {
        if (ownerDelta == 0.0) return state;
        List<MarketAccount> accounts = new ArrayList<>(state.marketAccounts());
        accounts.removeIf(account -> hubId.equals(account.hubId()));
        MarketAccount previous = state.marketAccounts().stream().filter(account -> hubId.equals(account.hubId()))
                .findFirst().orElse(new MarketAccount(hubId, 0.0));
        accounts.add(previous.adjustCash(-ownerDelta));
        List<Corporation> corporations = state.corporations().stream().map(item ->
                ownerId.equals(item.id()) ? new Corporation(item.id(), item.name(),
                        item.empireId(), item.headquartersEntityId(), item.marketOrientation(),
                        item.liquidCapitalReserves() + ownerDelta, item.ownedFacilityIds(),
                        item.ownedShipIds(), item.claimedVeinIds(), item.controlledSystemIds()) : item).toList();
        List<Empire> empires = state.empires().stream().map(item ->
                ownerId.equals(item.id()) ? new Empire(item.id(), item.name(), item.raceId(),
                        item.societyStructure(), item.treasuryCredits() + ownerDelta,
                        item.corporateTaxRate(), item.controlledSystemIds(), item.ministries(),
                        item.systemGovernorAssignments(), item.unlockedTechIds(),
                        item.activeShipDesignIds(), item.corporateInterestExpenseDeductibility()) : item).toList();
        return state.toBuilder().marketAccounts(accounts).corporations(corporations)
                .empires(empires).build();
    }

    private String controllingEmpire(GameState state, String systemId) {
        return state.empires().stream().filter(empire ->
                empire.controlledSystemIds().contains(systemId))
                .map(Empire::id).findFirst().orElse(null);
    }

    private GameState charge(GameState state, String ownerId, String recipientId,
                             double lift, double tariff) {
        List<Corporation> corporations = state.corporations().stream().map(item ->
                ownerId.equals(item.id()) ? new Corporation(item.id(), item.name(),
                        item.empireId(), item.headquartersEntityId(), item.marketOrientation(),
                        item.liquidCapitalReserves() - lift - tariff, item.ownedFacilityIds(),
                        item.ownedShipIds(), item.claimedVeinIds(), item.controlledSystemIds()) : item).toList();
        List<Empire> empires = state.empires().stream().map(item -> {
            double delta = (recipientId != null && recipientId.equals(item.id()) ? tariff : 0.0)
                    - (ownerId.equals(item.id()) ? lift + tariff : 0.0);
            return delta == 0.0 ? item : new Empire(item.id(), item.name(), item.raceId(),
                    item.societyStructure(), item.treasuryCredits() + delta,
                    item.corporateTaxRate(), item.controlledSystemIds(), item.ministries(),
                    item.systemGovernorAssignments(), item.unlockedTechIds(),
                    item.activeShipDesignIds(), item.corporateInterestExpenseDeductibility());
        }).toList();
        return state.toBuilder().corporations(corporations).empires(empires).build();
    }
}
