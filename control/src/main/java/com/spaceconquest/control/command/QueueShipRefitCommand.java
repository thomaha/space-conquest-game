package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.*;
import java.util.*;

/** Revalidates the current quote at the tick and reserves the existing ship for paid yard work. */
public record QueueShipRefitCommand(String ownerEntityId, String shipId, String targetDesignId,
                                    StockPolicy stockPolicy) implements GameCommand {
    public enum StockPolicy { BEST_AVAILABLE, WAIT_FOR_REQUESTED }
    public QueueShipRefitCommand(String ownerEntityId, String shipId, String targetDesignId) {
        this(ownerEntityId, shipId, targetDesignId, StockPolicy.BEST_AVAILABLE);
    }
    public QueueShipRefitCommand {
        stockPolicy = stockPolicy == null ? StockPolicy.BEST_AVAILABLE : stockPolicy;
    }
    private ShipRefitQuote quote(GameState state) {
        return stockPolicy == StockPolicy.WAIT_FOR_REQUESTED
                ? ShipRefitQuote.inspectRequested(state, ownerEntityId, shipId, targetDesignId)
                : ShipRefitQuote.inspect(state, ownerEntityId, shipId, targetDesignId);
    }
    @Override public boolean validate(GameState state) {
        if (!hasCommandAuthorization(state)) return false;
        var quote = quote(state);
        return quote.ready() || stockPolicy == StockPolicy.WAIT_FOR_REQUESTED && quote.canWaitForStock();
    }
    public boolean validateForFinancing(GameState state) {
        if (stockPolicy != StockPolicy.BEST_AVAILABLE || !hasCommandAuthorization(state)) return false;
        var current = quote(state);
        if (current.ready()) return true;
        double requiredEscrow = current.materialCostCredits() == null ? Double.POSITIVE_INFINITY
                : current.materialCostCredits() + current.serviceFeeCredits();
        return current.financingEligible() && Double.isFinite(requiredEscrow) && requiredEscrow > 0
                && com.spaceconquest.engine.economy.EconomicOwnership.cash(state, ownerEntityId) >= requiredEscrow;
    }
    @Override public GameState apply(GameState state) {
        if (!hasCommandAuthorization(state)) return state;
        var quote = quote(state);
        if (!quote.ready() && !(stockPolicy == StockPolicy.WAIT_FOR_REQUESTED && quote.canWaitForStock())) return state;
        var fleet = ShipMiningProcessor.fleet(state, shipId);
        String id = "refit_" + UUID.randomUUID();
        var blueprint = state.shipDesigns().stream().filter(item -> targetDesignId.equals(item.id())
                && ownerEntityId.equals(item.ownerEntityId()) && !item.isRealizedEquipmentSnapshot()).findFirst().orElse(null);
        if (fleet == null || blueprint == null || quote.resolvedTargetDesign() == null) return state;
        var resolved = ShipBlueprintFactory.resolveForRefit(state, blueprint, "built_equipment_refit_" + id,
                quote.resolvedTargetDesign().equippedModuleIds());
        if (!resolved.valid()) return state;
        var designs = new ArrayList<>(state.shipDesigns());
        designs.add(resolved.design());
        var receipt = quote.comparison().total();
        var contract = ownerEntityId.equals(quote.providerId()) ? null : new ShipyardContract(quote.providerId(), ShipyardAccessPolicy.current().feeCreditsPerWorkUnit(), 0);
        var order = new ShipConstructionOrder(id, ownerEntityId, resolved.design().id(), fleet.currentSystemId(), quote.yardId(), 0,
                receipt.workHours(), receipt.materialsKg(), Map.of(), contract).withRefit(new ShipRefitPlan(shipId, quote.sourceDesignId(), quote.comparison().retainedIdentities()));
        var orders = new ArrayList<>(state.shipConstructionOrders()); orders.add(order);
        return state.toBuilder().shipDesigns(designs).shipConstructionOrders(orders).build();
    }

    /** Queues a ready refit and reserves its quoted materials and service fee in saved order escrow. */
    public GameState applyWithInvestmentEscrow(GameState state) {
        if (!validateForFinancing(state)) return state;
        ShipRefitQuote quote = quote(state);
        double escrow = quote.materialCostCredits() + quote.serviceFeeCredits();
        double cash = com.spaceconquest.engine.economy.EconomicOwnership.cash(state, ownerEntityId);
        if (!Double.isFinite(escrow) || escrow <= 0.0 || cash < escrow)
            return state;
        double previewBuffer = quote.ready() ? 0 : Math.max(0, quote.estimatedCostCredits() - cash) + 1e-6;
        var quoteState = previewBuffer == 0 ? state
                : com.spaceconquest.engine.ship.ShipyardPayments.change(state, ownerEntityId, previewBuffer);
        var queued = apply(quoteState);
        if (queued == quoteState) return state;
        var before = state.shipConstructionOrders().stream().map(ShipConstructionOrder::id)
                .collect(java.util.stream.Collectors.toSet());
        var created = queued.shipConstructionOrders().stream()
                .filter(order -> !before.contains(order.id()) && order.refit() != null
                        && shipId.equals(order.refit().shipId())).findFirst().orElse(null);
        if (created == null) return state;
        var reserved = new ShipConstructionOrder(created.id(), created.ownerEntityId(), created.designId(),
                created.systemId(), created.yardBodyId(), created.accumulatedWorkHours(), created.requiredWorkHours(),
                created.requiredMaterialsKg(), created.consumedMaterialsKg(), created.yardContract(), created.priority(),
                created.deployment(), created.refit(), created.replacement(), created.retirement(),
                created.consumedSourcesKg(), created.constructionType(), escrow);
        var orders = queued.shipConstructionOrders().stream().map(order -> order.id().equals(created.id())
                ? reserved : order).toList();
        var debited = com.spaceconquest.engine.ship.ShipyardPayments.change(queued, ownerEntityId,
                -(previewBuffer + escrow));
        return debited.withShipConstructionOrders(orders);
    }

    private boolean hasCommandAuthorization(GameState state) {
        if (state == null || ownerEntityId == null || shipId == null || targetDesignId == null) return false;
        var fleet = ShipMiningProcessor.fleet(state, shipId);
        if (fleet == null || !ownerEntityId.equals(fleet.ownerEntityId())) return false;
        if (com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(state, fleet)) return true;
        var intent = state.shipyardLedger().travelIntents().get(fleet.id());
        return intent != null && intent.queuesRefit() && ownerEntityId.equals(intent.ownerId())
                && targetDesignId.equals(intent.targetDesignId())
                && (intent.wholeFleet() || shipId.equals(intent.shipId()))
                && intent.systemId().equals(fleet.currentSystemId()) && fleet.location() != null
                && !fleet.location().inTransit()
                && fleet.location().current().kind() == intent.destinationKind()
                && intent.yardId().equals(fleet.location().current().entityId());
    }
}
