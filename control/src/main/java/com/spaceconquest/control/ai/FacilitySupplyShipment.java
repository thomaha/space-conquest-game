package com.spaceconquest.control.ai;

import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.logistics.*;
import com.spaceconquest.engine.ship.*;
import java.util.*;

/** Discarded paid shipment execution: cargo, travel, buyer funding and protected return use the ordinary route preview. */
public record FacilitySupplyShipment(GameState state, TradeRoute route, String fleetId, double departureCostCredits, double operatingDays, double estimatedOperatingProfitCredits) {
    public static boolean available(GameState state, Empire empire, Fleet fleet) {
        if (state.supplyDevelopmentPlans().stream().anyMatch(p -> !p.closed() && p.fleetId().equals(fleet.id()))) return false;
        if (ShipRefitPlan.reserved(state, fleet) || fleet.ships().stream().anyMatch(ship -> state.shipyardLedger().deployments().containsKey(ship.id()))) return false;
        return com.spaceconquest.engine.economy.EconomicOwnership.transportOperator(state, empire, fleet.ownerEntityId()) && fleet.ships().size() == 1 && "PASSIVE".equalsIgnoreCase(fleet.fleetStance())
                && !fleet.hasInterstellarOrder() && !fleet.location().inTransit() && fleet.escortOrder() == null
                && fleet.guardOrder() == null && fleet.interceptOrder() == null && fleet.ships().getFirst().currentHullHealth() > 0
                && state.shipDesigns().stream().anyMatch(design -> design.id().equals(fleet.ships().getFirst().designId())
                        && fleet.ownerEntityId().equals(design.ownerEntityId()) && com.spaceconquest.engine.ship.ShipCapabilities.cargo(design))
                && state.tradeRoutes().stream().noneMatch(route -> route.carrierCommitted() && route.assignedFreighterIds().contains(fleet.ships().getFirst().id()));
    }
    public static FacilitySupplyShipment quote(GameState state, Empire empire, FacilitySupplyNeeds.Need need, String shipId, String routeId, LogisticsPolicy policy) {
        var fleet = state.fleets().stream().filter(value -> value.ships().stream().anyMatch(ship -> ship.id().equals(shipId))).findFirst().orElse(null);
        if (fleet == null || !available(state, empire, fleet)) return null;
        // Internal stores occupy the shared hold; the amount calculation below uses the remaining payload capacity.
        var ship = fleet.ships().getFirst(); if (!fleet.ownerEntityId().equals(ship.ownerEntityId()) || ship.passengerCount() > 0) return null;
        var design = state.shipDesigns().stream().filter(value -> ship.designId().equals(value.id()) && fleet.ownerEntityId().equals(value.ownerEntityId())
                && com.spaceconquest.engine.ship.ShipCapabilities.cargo(value)).findFirst().orElse(null);
        if (design == null) return null;
        var source = state.commercialHubs().stream().filter(hub -> FleetPositioning.atHub(state, fleet, hub)
                && empire.controlledSystemIds().contains(FleetPositioning.systemForHub(state, hub))).findFirst().orElse(null);
        var destination = state.commercialHubs().stream().filter(hub -> need.hubId().equals(hub.id())).findFirst().orElse(null);
        if (source == null || destination == null || source.id().equals(destination.id())) return null;
        var stock = source.activeOrders().get(need.materialId()); if (stock == null) return null;
        double keep = Math.max(0, stock.demandKg() - SupplyDevelopmentDemand.requests(state, source.id()).getOrDefault(need.materialId(), 0.0)) * policy.sourceReserveDays();
        var configuredSource = source.stockTargets().get(need.materialId()); if (configuredSource != null) keep = Math.max(keep, configuredSource.targetStockKg());
        keep += FacilitySupplyStaging.claimedSourceKg(state, source.id(), need.materialId());
        double amount = Math.min(ShipPayloadCapacity.remainingKg(design, ship),
                Math.min(stock.supplyKg() - keep, need.targetKg() - need.positionKg()));
        if (!Double.isFinite(amount) || amount < need.dailyKg() * policy.minimumDeliveryDays()) return null;
        var prepared = state;
        if (!destination.stockTargets().containsKey(need.materialId())) {
            var target = new SetHubStockTargetCommand(empire.id(), destination.id(), need.materialId(), need.reorderThresholdKg(), need.targetKg());
            if (!target.validate(state)) return null; prepared = target.apply(state);
        }
        var proposal = new CreateTradeRouteCommand(fleet.ownerEntityId(), "AI facility supply", source.id(), destination.id(), need.materialId(), amount, keep, need.targetKg(), List.of(shipId));
        if (!proposal.validate(prepared)) return null;
        var route = new TradeRoute(routeId, "AI facility supply", fleet.ownerEntityId(), source.id(), destination.id(), need.materialId(), amount, keep, need.targetKg(), List.of(shipId), 0, true);
        var preview = new LogisticsProcessor().previewShipment(prepared, route, amount, true);
        if (preview == null || preview.route().onboardKg() < need.dailyKg() * policy.minimumDeliveryDays()) return null;
        double remaining = com.spaceconquest.engine.economy.EconomicOwnership.cash(preview.state(), fleet.ownerEntityId());
        double cost = com.spaceconquest.engine.economy.EconomicOwnership.cash(state, fleet.ownerEntityId()) - remaining;
        double reserve = empire.id().equals(fleet.ownerEntityId()) ? policy.treasuryReserveCredits()
                : Math.max(policy.treasuryReserveCredits(), TransportConstructionPolicy.current().corporateReserveCredits());
        if (remaining < reserve || cost > policy.maximumDepartureCostCredits()) return null;
        double profit = empire.id().equals(fleet.ownerEntityId()) ? Double.NaN : TradeOperatingProfit.estimate(preview, source, destination);
        if (!empire.id().equals(fleet.ownerEntityId()) && (!Double.isFinite(profit) || profit < TransportConstructionPolicy.current().minimumOperatingProfitCredits())) return null;
        return new FacilitySupplyShipment(preview.state(), preview.route().withActive(false), fleet.id(), cost, preview.route().onboardKg() / need.dailyKg(), profit);
    }

    /** Bundles the needy hub's currently observed inputs into one paid departure. */
    public static FacilitySupplyShipment quoteBasket(GameState state, Empire empire, FacilitySupplyNeeds.Need primary,
            String shipId, String routeId, LogisticsPolicy policy) {
        if (state == null || empire == null || primary == null || shipId == null || routeId == null || policy == null) return null;
        var fleet = state.fleets().stream().filter(value -> value.ships().stream().anyMatch(ship -> shipId.equals(ship.id()))).findFirst().orElse(null);
        if (fleet == null || !available(state, empire, fleet)) return null;
        var ship = fleet.ships().getFirst();
        if (!fleet.ownerEntityId().equals(ship.ownerEntityId()) || ship.passengerCount() > 0) return null;
        var design = state.shipDesigns().stream().filter(value -> ship.designId().equals(value.id())
                && fleet.ownerEntityId().equals(value.ownerEntityId()) && ShipCapabilities.cargo(value)).findFirst().orElse(null);
        var source = state.commercialHubs().stream().filter(hub -> FleetPositioning.atHub(state, fleet, hub)
                && empire.controlledSystemIds().contains(FleetPositioning.systemForHub(state, hub))).findFirst().orElse(null);
        var destination = state.commercialHubs().stream().filter(hub -> primary.hubId().equals(hub.id())).findFirst().orElse(null);
        if (design == null || source == null || destination == null || source.id().equals(destination.id())) return null;

        var liveNeeds = FacilitySupplyNeeds.shortages(state, empire, policy).stream()
                .filter(need -> destination.id().equals(need.hubId())).toList();
        var selected = liveNeeds.stream().filter(need -> primary.materialId().equals(need.materialId())).findFirst().orElse(null);
        if (selected == null) return null;
        var requested = basket(state, source, destination, fleet, design, primary.materialId(), liveNeeds, policy, routeId);
        if (requested.isEmpty()) return null;
        GameState prepared = configureBasketTargets(state, empire, destination, liveNeeds, requested, policy);
        if (prepared == null) return null;
        var target = prepared.commercialHubs().stream().filter(hub -> destination.id().equals(hub.id())).findFirst().orElseThrow();

        double quantity = requested.values().stream().mapToDouble(Double::doubleValue).sum();
        var route = new TradeRoute(routeId, "AI facility supply", fleet.ownerEntityId(), source.id(), target.id(),
                primary.materialId(), quantity, 0, target.storageCapacityKg(), List.of(shipId), 0, true);
        var preview = new LogisticsProcessor().previewBasket(prepared, route, requested, true);
        if (preview == null) return null;
        double remaining = com.spaceconquest.engine.economy.EconomicOwnership.cash(preview.state(), fleet.ownerEntityId());
        double cost = com.spaceconquest.engine.economy.EconomicOwnership.cash(state, fleet.ownerEntityId()) - remaining;
        double reserve = empire.id().equals(fleet.ownerEntityId()) ? policy.treasuryReserveCredits()
                : Math.max(policy.treasuryReserveCredits(), TransportConstructionPolicy.current().corporateReserveCredits());
        if (remaining < reserve || cost > policy.maximumDepartureCostCredits()) return null;
        double profit = empire.id().equals(fleet.ownerEntityId()) ? Double.NaN : TradeOperatingProfit.estimate(preview, source, target);
        if (!empire.id().equals(fleet.ownerEntityId()) && (!Double.isFinite(profit)
                || profit < TransportConstructionPolicy.current().minimumOperatingProfitCredits())) return null;
        double daily = liveNeeds.stream().filter(need -> requested.containsKey(need.materialId()))
                .mapToDouble(FacilitySupplyNeeds.Need::dailyKg).sum();
        return new FacilitySupplyShipment(preview.state(), preview.route().withActive(false), fleet.id(), cost,
                daily <= 0 ? 0 : preview.route().onboardKg() / daily, profit);
    }

    private static GameState configureBasketTargets(GameState state, Empire empire, CommercialHub destination,
            List<FacilitySupplyNeeds.Need> needs, Map<String, Double> requested, LogisticsPolicy policy) {
        GameState prepared = state;
        for (var need : needs) {
            if (!requested.containsKey(need.materialId())) continue;
            var hub = prepared.commercialHubs().stream().filter(value -> destination.id().equals(value.id())).findFirst().orElseThrow();
            if (hub.stockTargets().containsKey(need.materialId())) continue;
            var command = new SetHubStockTargetCommand(empire.id(), hub.id(), need.materialId(),
                    need.reorderThresholdKg(), need.targetKg());
            if (!command.validate(prepared)) return null;
            prepared = command.apply(prepared);
        }
        return prepared;
    }

    private static Map<String, Double> basket(GameState state, CommercialHub source,
            CommercialHub destination, Fleet fleet, ShipDesign design, String primaryMaterial,
            List<FacilitySupplyNeeds.Need> needs, LogisticsPolicy policy, String routeId) {
        var sorted = new ArrayList<>(needs);
        sorted.sort(Comparator.comparing((FacilitySupplyNeeds.Need need) -> !primaryMaterial.equals(need.materialId()))
                .thenComparing(Comparator.comparing((FacilitySupplyNeeds.Need need) -> !need.generationFuel())
                        .thenComparingDouble(need -> need.positionKg() / need.dailyKg()).thenComparing(FacilitySupplyNeeds.Need::materialId)));
        double room = Math.min(ShipPayloadCapacity.remainingKg(design, fleet.ships().getFirst()),
                HubReplenishment.storageRoomKg(state, destination, routeId));
        double buyerCash = HubReplenishment.buyerCashAvailable(state, destination, routeId);
        var requested = new LinkedHashMap<String, Double>();
        for (var need : sorted) {
            var seller = source.activeOrders().get(need.materialId());
            if (seller == null || room <= 1e-6 || buyerCash <= 0) continue;
            double keep = Math.max(0, seller.demandKg()
                    - SupplyDevelopmentDemand.requests(state, source.id()).getOrDefault(need.materialId(), 0.0))
                    * policy.sourceReserveDays();
            var sourceTarget = source.stockTargets().get(need.materialId());
            if (sourceTarget != null) keep = Math.max(keep, sourceTarget.targetStockKg());
            keep += FacilitySupplyStaging.claimedSourceKg(state, source.id(), need.materialId());
            double bid = com.spaceconquest.engine.market.OrePricing.incomingBid(destination, seller)
                    * com.spaceconquest.engine.industry.IndustryMarketProcessor.WHOLESALE_SHARE;
            if (!Double.isFinite(bid) || bid <= 0) continue;
            double available = Math.max(0, seller.supplyKg() - keep);
            double targetGap = Math.max(0, need.targetKg() - need.positionKg());
            double amount = Math.min(room, Math.min(targetGap, Math.min(available, buyerCash / bid)));
            if (amount + 1e-6 < need.dailyKg() * policy.minimumDeliveryDays()) continue;
            requested.put(need.materialId(), amount);
            room -= amount;
            buyerCash -= amount * bid;
        }
        return Collections.unmodifiableMap(new LinkedHashMap<>(requested));
    }
}
