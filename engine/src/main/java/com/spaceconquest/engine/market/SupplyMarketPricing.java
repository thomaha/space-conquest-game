package com.spaceconquest.engine.market;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.GridSupplyPricing;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.logistics.*;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.FleetPositioning;
import java.util.*;

/** Finite supply offers influence scarcity prices without manufacturing goods or buyer cash. */
public final class SupplyMarketPricing {
    private static final double MIN_MEANINGFUL_REPLACEMENT_SHARE = 1e-6;
    private static final double FULL_SUPPLIER_FLOOR_SHARE = 0.10;
    private record TradeSource(Fleet fleet, CommercialHub hub, String systemId) {}
    private record TradeSourceKey(String systemId, String materialId) {}
    private record TradeSiteKey(String systemId, FleetLocation.Site site) {}
    private record HubLocation(String systemId, FleetLocation.Site site) {}

    private SupplyMarketPricing() {}
    public static List<CommercialHub> refresh(GameState state) {
        long forecastTimingStart = MarketPerformanceDiagnostics.start();
        var forecast = GridSupplyPricing.forecast(state);
        MarketPerformanceDiagnostics.finish("supply_grid_forecast", state.commercialHubs().size(),
                forecastTimingStart);
        var tariffs = forecast.tariffs();
        var hubs = state.commercialHubs();
        var facilitiesByHub = MarketFacilityIndex.byHub(state, hubs);
        var accountsByFacility = accountsByFacility(state);
        var quoteIndexes = FacilitySupplyPricing.quoteIndexes(state);
        var locationsByHub = hubLocations(state, hubs);
        long marketTimingStart = MarketPerformanceDiagnostics.start();
        long sourceTimingStart = MarketPerformanceDiagnostics.start();
        var sources = tradeSources(state, hubs, locationsByHub);
        MarketPerformanceDiagnostics.finish("trade_source_index", state.fleets().size(), sourceTimingStart);
        var result = MarketWorkPool.invoke(() -> {
            var work = hubs.size() >= 4 ? hubs.parallelStream() : hubs.stream();
            return work.map(hub -> refreshHub(state, hub, forecast, tariffs, sources,
                    facilitiesByHub.getOrDefault(hub.id(), List.of()), quoteIndexes,
                    locationsByHub.get(hub.id()), accountsByFacility)).toList();
        });
        MarketPerformanceDiagnostics.finish("supply_pricing_by_hub", hubs.size(), marketTimingStart);
        return result;
    }

    private static CommercialHub refreshHub(GameState state, CommercialHub hub, GridSupplyPricing.Forecast forecast,
                                             Map<String, Double> tariffs,
                                             Map<TradeSourceKey, List<TradeSource>> tradeSources,
                                             List<IndustrialFacility> hubFacilities,
                                             FacilitySupplyPricing.QuoteIndexes quoteIndexes,
                                             HubLocation hubLocation,
                                             Map<String, IndustryAccount> accountsByFacility) {
        var base = new MarketProcessor();
        var leadTimes = SupplyLeadTimes.local(state, hub, hubFacilities, accountsByFacility);
        double energy = tariffs.getOrDefault(hub.entityId(), 0.0);
        long offersTimingStart = MarketPerformanceDiagnostics.start();
        var offers = new ArrayList<>(FacilitySupplyPricing.priceSignalOffers(state, hub, energy,
                forecast.priceSignalEnergyKwh(), hubFacilities, quoteIndexes));
        MarketPerformanceDiagnostics.finish("hub_facility_offers", hubFacilities.size(), offersTimingStart);
        var rankedOrders = hub.activeOrders().values().stream().sorted(Comparator.comparingDouble(MarketOrder::shortcomingScore)
                .reversed().thenComparing(MarketOrder::resourceId)).toList();
        int candidates = 0;
        String targetSystem = hubLocation == null ? null : hubLocation.systemId();
        long importTimingStart = MarketPerformanceDiagnostics.start();
        for (var order : rankedOrders) {
            if (order.supplyKg() >= order.demandKg()) continue;
            var localSources = tradeSources.getOrDefault(new TradeSourceKey(targetSystem, order.resourceId()), List.of());
            for (var sourceOffer : localSources) {
                if (candidates >= SupplyPricingPolicy.current().maximumImportCandidates()) break;
                var source = sourceOffer.hub();
                if (source.id().equals(hub.id())) continue;
                candidates++;
                var offer = TradeSupplyPricing.quote(state, sourceOffer.fleet(), source, hub, order.resourceId());
                if (offer != null) offers.add(offer);
            }
        }
        MarketPerformanceDiagnostics.finish("hub_import_quotes", candidates, importTimingStart);
        var offersByMaterial = new HashMap<String, List<SupplyOffer>>();
        for (var offer : offers) offersByMaterial.computeIfAbsent(offer.materialId(), ignored -> new ArrayList<>()).add(offer);
        long repricingTimingStart = MarketPerformanceDiagnostics.start();
        var work = rankedOrders.size() >= 16 ? rankedOrders.parallelStream() : rankedOrders.stream();
        var orders = work.collect(HashMap<String, MarketOrder>::new,
                (result, order) -> result.put(order.resourceId(), reprice(base, hub, order, leadTimes,
                        offersByMaterial.getOrDefault(order.resourceId(), List.of()),
                        isNativeSurfaceWaterFlow(state, hub, order))), HashMap::putAll);
        MarketPerformanceDiagnostics.finish("hub_order_repricing", rankedOrders.size(), repricingTimingStart);
        return new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(), hub.storageCapacityKg(),
                hub.currentStoredWeightKg(), hub.logisticsRangeUnits(), orders, hub.stockTargets(),
                hub.stockHistory(), hub.reservedTradeFuel(), hub.transactionProfitMarginRate());
    }

    private static Map<String, IndustryAccount> accountsByFacility(GameState state) {
        Map<String, IndustryAccount> indexed = new HashMap<>();
        state.industryAccounts().forEach(account -> indexed.putIfAbsent(account.facilityId(), account));
        return Map.copyOf(indexed);
    }

    private static Map<TradeSourceKey, List<TradeSource>> tradeSources(GameState state,
            List<CommercialHub> hubs, Map<String, HubLocation> locationsByHub) {
        Map<TradeSiteKey, List<CommercialHub>> hubsBySite = new HashMap<>();
        for (CommercialHub hub : hubs) {
            HubLocation location = locationsByHub.get(hub.id());
            if (location == null || location.site() == null || location.systemId() == null) continue;
            hubsBySite.computeIfAbsent(new TradeSiteKey(location.systemId(), location.site()),
                    ignored -> new ArrayList<>()).add(hub);
        }
        hubsBySite.replaceAll((key, local) -> List.copyOf(local));
        Map<TradeSourceKey, List<TradeSource>> indexed = new HashMap<>();
        for (var fleet : state.fleets()) {
            if (fleet.hasInterstellarOrder() || fleet.currentSystemId() == null) continue;
            if (!fleet.location().stationaryAt(fleet.location().current())) continue;
            var candidates = hubsBySite.getOrDefault(new TradeSiteKey(fleet.currentSystemId(),
                    fleet.location().current()), List.of());
            CommercialHub source = candidates.isEmpty() ? null : candidates.getFirst();
            if (source == null) continue;
            String systemId = fleet.currentSystemId();
            TradeSource tradeSource = new TradeSource(fleet, source, systemId);
            source.activeOrders().values().stream().filter(order -> order.supplyKg() > 0)
                    .forEach(order -> indexed.computeIfAbsent(new TradeSourceKey(systemId, order.resourceId()),
                            ignored -> new ArrayList<>()).add(tradeSource));
        }
        indexed.replaceAll((key, sources) -> List.copyOf(sources));
        return Map.copyOf(indexed);
    }

    private static Map<String, HubLocation> hubLocations(GameState state, List<CommercialHub> hubs) {
        Map<String, String> systemByHubEntity = new HashMap<>();
        Map<String, FleetLocation.Site> siteByHubEntity = new HashMap<>();
        for (var station : state.orbitalStations()) {
            systemByHubEntity.putIfAbsent(station.id(), station.systemId());
            siteByHubEntity.putIfAbsent(station.id(), FleetLocation.Site.docked(station.id()));
        }
        for (var system : state.solarSystems()) {
            for (var belt : system.asteroidBelts()) {
                systemByHubEntity.putIfAbsent(belt.id(), system.id());
                siteByHubEntity.put(belt.id(), FleetLocation.Site.deepSpace(belt.id()));
            }
            for (var planet : system.planets()) {
                systemByHubEntity.putIfAbsent(planet.id(), system.id());
                siteByHubEntity.putIfAbsent(planet.id(), FleetLocation.Site.surface(planet.id()));
                for (var moon : planet.moons()) {
                    systemByHubEntity.putIfAbsent(moon.id(), system.id());
                    siteByHubEntity.putIfAbsent(moon.id(), FleetLocation.Site.surface(moon.id()));
                }
            }
        }
        Map<String, HubLocation> result = new HashMap<>();
        for (CommercialHub hub : hubs) {
            String entityId = hub.entityId();
            result.putIfAbsent(hub.id(), new HubLocation(systemByHubEntity.get(entityId),
                    siteByHubEntity.get(entityId)));
        }
        return Map.copyOf(result);
    }

    static MarketOrder reprice(MarketProcessor base, CommercialHub hub, MarketOrder order,
                                       Map<String, Double> leadTimes, List<SupplyOffer> offers) {
        return reprice(base, hub, order, leadTimes, offers, false);
    }

    static MarketOrder reprice(MarketProcessor base, CommercialHub hub, MarketOrder order,
                               Map<String, Double> leadTimes, List<SupplyOffer> offers,
                               boolean nativeSurfaceWaterFlow) {
        double leadDays = offers.stream().mapToDouble(SupplyOffer::deliveryDays).max().orElse(0);
        double priceTargetDays = MarketStockpilePolicy.priceTargetDays();
        double buffer = MarketStockpilePolicy.targetStockKg(order, priceTargetDays
                + Math.max(leadDays, leadTimes.getOrDefault(order.resourceId(), 0.0)));
        double wanted = Math.max(0, buffer - order.supplyKg());
        double price = nativeSurfaceWaterFlow
                ? base.calculateSpotPrice(MarketProcessor.basePricePerKg(order.resourceId()),
                order.supplyKg(), order.demandKg())
                : base.calculateInventorySpotPrice(MarketProcessor.basePricePerKg(order.resourceId()),
                order.supplyKg(), order.demandKg());
        double supplierSignal = 0;
        double supplierCostFloor = 0;
        // Supplier viability follows daily purchase flow when inventory is near its
        // normal reserve. A mature opening stock must not hide production costs,
        // while an unusually large surplus should still ease the price.
        double requestedKg = order.demandKg();
        double stockCoverageDays = order.demandKg() > 0
                ? order.supplyKg() / order.demandKg() : Double.POSITIVE_INFINITY;
        // A single extra kg above normal coverage must not erase the entire supplier quote.
        // Ease it out continuously between 110% and twice the normal stock horizon.
        double surplus = Math.clamp((stockCoverageDays / MarketStockpilePolicy.refillHorizonDays()
                - 1.10) / 0.90, 0, 1);
        double influence = nativeSurfaceWaterFlow || wanted > buffer * 1e-9 ? 1 : 1 - surplus * surplus;
        if (requestedKg > 0 && influence > 0) {
            supplierSignal = price + influence * (replacementPriceSignal(price, offers, requestedKg) - price);
            supplierCostFloor = influence * replacementPriceSignal(0, offers, requestedKg);
        }
        price *= OrePricing.stockFactor(order, hub);
        double targetPrice = Math.max(price, supplierSignal);
        price = SupplyPricingPolicy.current().adjustMarketPrice(order.pricePerKg(), targetPrice);
        // A supplier cost floor is a viability constraint, not a price target: smoothing below it
        // leaves facilities unprofitable and idle while inventory drains toward a later shortage.
        price = Math.max(price, supplierCostFloor);
        price = MarketProcessor.applyMarketPriceCeiling(order.resourceId(), price);
        double reference = MarketProcessor.basePricePerKg(order.resourceId());
        double modifier = reference == 0 ? 0 : price / reference;
        return new MarketOrder(order.resourceId(), order.supplyKg(), order.demandKg(), price,
                base.calculateShortcomingScore(order.supplyKg(), order.demandKg(), modifier),
                order.withSupply(order.supplyKg()).oreInventory());
    }

    private static boolean isNativeSurfaceWaterFlow(GameState state, CommercialHub hub, MarketOrder order) {
        return "purified_water".equals(order.resourceId())
                && MarketStoragePolicy.surfaceWaterOnDemand(state, hub.entityId());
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

    /** Meaningful supplier capacity sets a viable price floor; vanishing quotes retain only proportional influence. */
    static double replacementPriceSignal(double marketTarget, List<SupplyOffer> offers, double requestedKg) {
        if (!Double.isFinite(marketTarget) || marketTarget < 0 || !Double.isFinite(requestedKg) || requestedKg <= 0)
            return marketTarget;
        double availableKg = offers.stream().mapToDouble(SupplyOffer::quantityKg)
                .filter(quantity -> Double.isFinite(quantity) && quantity > 0).sum();
        if (availableKg <= 0) return marketTarget;
        double supplierFloor = replacementFloor(offers, requestedKg);
        double attainableShare = Math.min(1, availableKg / requestedKg);
        double influence = replacementInfluence(attainableShare);
        return marketTarget + (Math.max(marketTarget, supplierFloor) - marketTarget) * influence;
    }

    private static double replacementInfluence(double attainableShare) {
        if (attainableShare < MIN_MEANINGFUL_REPLACEMENT_SHARE)
            return attainableShare * attainableShare / MIN_MEANINGFUL_REPLACEMENT_SHARE;
        double progress = Math.clamp((attainableShare - MIN_MEANINGFUL_REPLACEMENT_SHARE)
                / (FULL_SUPPLIER_FLOOR_SHARE - MIN_MEANINGFUL_REPLACEMENT_SHARE), 0, 1);
        double smooth = progress * progress * (3 - 2 * progress);
        return attainableShare + (1 - attainableShare) * smooth;
    }
}
