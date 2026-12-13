package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.EconomicOwnership;
import com.spaceconquest.engine.industry.ConstructionProgress;
import com.spaceconquest.engine.market.MarketPurchaseQueue;

/** Holds the current work fee before buying materials, then pays only for work those materials actually support. */
final class ContractShipConstruction {
    private ContractShipConstruction() {}
    record Step(ConstructionProgress.Step progress, ShipyardContract contract) {}
    static Step advance(GameState state, ShipConstructionOrder order, double capacity, boolean orbital) {
        return advance(state, order, capacity, orbital, null);
    }
    static Step advance(GameState state, ShipConstructionOrder order, double capacity, boolean orbital,
                        MarketPurchaseQueue sharedPurchases) {
        var contract = order.yardContract(); double daily = Math.min(Math.max(0, capacity), Math.max(0, order.requiredWorkHours() - order.accumulatedWorkHours()));
        double rate = contract == null ? 0 : contract.feeCreditsPerWorkUnit();
        if (rate > 0) daily = Math.min(daily, Math.max(0, EconomicOwnership.cash(state, order.ownerEntityId())) / rate);
        double hold = rate * daily;
        var held = hold > 0 ? ShipyardPayments.change(state, order.ownerEntityId(), -hold) : state;
        var step = orbital ? ConstructionProgress.advanceOrbital(held, order.systemId(), order.yardBodyId(), order.ownerEntityId(), order.requiredMaterialsKg(),
                order.consumedMaterialsKg(), order.consumedSourcesKg(), order.accumulatedWorkHours(), order.requiredWorkHours(), daily, sharedPurchases)
                : ConstructionProgress.advance(held, order.yardBodyId(), order.ownerEntityId(), order.requiredMaterialsKg(),
                order.consumedMaterialsKg(), order.consumedSourcesKg(), order.accumulatedWorkHours(), order.requiredWorkHours(), daily, sharedPurchases);
        double used = Math.max(0, step.workHours() - order.accumulatedWorkHours()); double fee = used * rate;
        var paid = hold > 0 ? ShipyardPayments.change(step.state(), order.ownerEntityId(), Math.max(0, hold - fee)) : step.state();
        if (fee > 0) paid = ShipyardPayments.change(paid, contract.providerOwnerId(), fee);
        if (fee > 0) {
            String payerType = paid.corporations().stream().anyMatch(owner ->
                    owner.id().equals(order.ownerEntityId())) ? "CORPORATION" : "EMPIRE";
            String providerType = paid.corporations().stream().anyMatch(owner ->
                    owner.id().equals(contract.providerOwnerId())) ? "CORPORATION" : "EMPIRE";
            var ledger = paid.financialDebtLedger().recordCashTransfer(payerType, order.ownerEntityId(),
                    providerType, contract.providerOwnerId(), fee, paid.turn(), "SHIPYARD_SERVICE_PAYMENT",
                    order.id() + ":" + paid.turn());
            paid = paid.toBuilder().financialDebtLedger(ledger).build();
        }
        return new Step(new ConstructionProgress.Step(paid, step.workHours(), step.consumedKg(),
                step.consumedSourcesKg(), step.complete()), contract == null ? null : contract.withPayment(fee));
    }
}
