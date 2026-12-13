package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.market.SupplyProcurement;

import java.util.List;

/** Settles reversible pre-transfer obligations identified by the corporate liquidation plan. */
public final class CorporateLiquidationPreparation {
    private CorporateLiquidationPreparation() {}

    public record Result(GameState state, List<String> refundedContractIds,
                         List<String> remainingContractIds,
                         CorporateLiquidationPlanner.Plan liquidationPlan) {
        public Result {
            refundedContractIds = List.copyOf(refundedContractIds);
            remainingContractIds = List.copyOf(remainingContractIds);
        }

        public boolean contractsSettled() { return remainingContractIds.isEmpty(); }

        public boolean readyForTransfer() {
            return contractsSettled() && liquidationPlan != null && liquidationPlan.readyForTransfer();
        }
    }

    /** Cancels open supplier contracts so their unspent escrow returns to the purchasing hub. */
    public static Result refundOpenContracts(GameState state, String corporationId) {
        CorporateLiquidationPlanner.Plan initial = CorporateLiquidationPlanner.plan(state, corporationId);
        GameState current = state;
        var refunded = new java.util.ArrayList<String>();
        for (String contractId : initial.contractsToCancel()) {
            GameState next = SupplyProcurement.cancel(current, contractId);
            if (next != current) refunded.add(contractId);
            current = next;
        }
        List<String> remaining = CorporateLiquidationPlanner.plan(current, corporationId).contractsToCancel();
        CorporateLiquidationPlanner.Plan finalPlan = CorporateLiquidationPlanner.plan(current, corporationId);
        return new Result(current, refunded, remaining, finalPlan);
    }
}
