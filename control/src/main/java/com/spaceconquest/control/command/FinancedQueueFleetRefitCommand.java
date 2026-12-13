package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.EconomicOwnership;
import com.spaceconquest.engine.ship.ShipConstructionOrder;
import com.spaceconquest.engine.ship.ShipyardPayments;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Funds a fleet refit as one purchase and records a separate reserve on each ship's yard order. */
public record FinancedQueueFleetRefitCommand(String ownerEntityId, String fleetId, String targetDesignId)
        implements InvestmentOrderCommand {
    private QueueFleetRefitCommand queue() {
        return new QueueFleetRefitCommand(ownerEntityId, fleetId, targetDesignId,
                QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE);
    }

    @Override public boolean belongsTo(GameState state, String ownerType, String ownerId) {
        if (state == null || ownerEntityId == null || !ownerEntityId.equals(ownerId)
                || !java.util.Objects.equals(ownerType, InvestmentOrderPurchaseQuote.ownerType(state, ownerId))) return false;
        return state.fleets().stream().anyMatch(fleet -> fleetId.equals(fleet.id())
                && ownerId.equals(fleet.ownerEntityId()) && fleet.ships().size() > 1
                && fleet.ships().stream().allMatch(ship -> ownerId.equals(ship.ownerEntityId())));
    }

    @Override public boolean validate(GameState state) {
        String ownerType = InvestmentOrderPurchaseQuote.ownerType(state, ownerEntityId);
        if (!belongsTo(state, ownerType, ownerEntityId)) return false;
        GameState funded = InvestmentOrderPurchaseQuote.quoteFundedSnapshot(state, ownerType, ownerEntityId);
        if (funded == null || !queue().validate(funded)) return false;
        double escrow = escrowTotal(funded);
        return Double.isFinite(escrow) && escrow > 0 && EconomicOwnership.cash(state, ownerEntityId) >= escrow;
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        String ownerType = InvestmentOrderPurchaseQuote.ownerType(state, ownerEntityId);
        GameState funded = InvestmentOrderPurchaseQuote.quoteFundedSnapshot(state, ownerType, ownerEntityId);
        double originalCash = EconomicOwnership.cash(state, ownerEntityId);
        Map<String, Double> escrowByShip = escrowByShip(funded);
        GameState queued = queue().apply(funded);
        Set<String> existingOrderIds = state.shipConstructionOrders().stream()
                .map(ShipConstructionOrder::id).collect(Collectors.toSet());
        var created = queued.shipConstructionOrders().stream().filter(order -> !existingOrderIds.contains(order.id())
                && order.refit() != null).toList();
        if (created.size() != escrowByShip.size()) return state;
        double totalEscrow = escrowByShip.values().stream().mapToDouble(Double::doubleValue).sum();
        var orders = new ArrayList<>(queued.shipConstructionOrders());
        for (ShipConstructionOrder order : created) {
            Double escrow = escrowByShip.get(order.refit().shipId());
            if (escrow == null) return state;
            var reserved = withEscrow(order, escrow);
            orders.replaceAll(candidate -> candidate.id().equals(order.id()) ? reserved : candidate);
        }
        double targetCash = originalCash - totalEscrow;
        double currentCash = EconomicOwnership.cash(queued, ownerEntityId);
        var debited = ShipyardPayments.change(queued, ownerEntityId, targetCash - currentCash);
        return debited.withShipConstructionOrders(orders);
    }

    private double escrowTotal(GameState state) {
        return escrowByShip(state).values().stream().mapToDouble(Double::doubleValue).sum();
    }

    private Map<String, Double> escrowByShip(GameState state) {
        var fleet = state.fleets().stream().filter(item -> fleetId.equals(item.id())
                && ownerEntityId.equals(item.ownerEntityId())).findFirst().orElse(null);
        if (fleet == null) return Map.of();
        Map<String, Double> result = new HashMap<>();
        for (var ship : fleet.ships()) {
            if (ship.currentHullHealth() <= 0) continue;
            var quote = ShipRefitQuote.inspect(state, ownerEntityId, ship.id(), targetDesignId);
            if (quote.comparison() == null || quote.comparison().noChange()) continue;
            if (!quote.ready() && !quote.financingEligible()) return Map.of();
            double amount = quote.materialCostCredits() + quote.serviceFeeCredits();
            if (!Double.isFinite(amount) || amount < 0) return Map.of();
            result.put(ship.id(), amount);
        }
        return Map.copyOf(result);
    }

    private ShipConstructionOrder withEscrow(ShipConstructionOrder order, double escrow) {
        return new ShipConstructionOrder(order.id(), order.ownerEntityId(), order.designId(), order.systemId(),
                order.yardBodyId(), order.accumulatedWorkHours(), order.requiredWorkHours(),
                order.requiredMaterialsKg(), order.consumedMaterialsKg(), order.yardContract(), order.priority(),
                order.deployment(), order.refit(), order.replacement(), order.retirement(),
                order.consumedSourcesKg(), order.constructionType(), escrow);
    }
}
