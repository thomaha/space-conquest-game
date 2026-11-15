package com.spaceconquest.engine.ship;

/** Snapshot of the last economic screen applied to an automatic asteroid find. */
public record ShipMiningDecision(String depositId, String materialId, String receiverId,
                                 double saleCredits, double minerFuelCostCredits,
                                 double freightCostCredits, double netCredits,
                                 boolean profitable, String reason) {
    public ShipMiningDecision {
        if (depositId == null || depositId.isBlank() || materialId == null || materialId.isBlank()
                || !Double.isFinite(saleCredits) || saleCredits < 0
                || !Double.isFinite(minerFuelCostCredits) || minerFuelCostCredits < 0
                || !Double.isFinite(freightCostCredits) || freightCostCredits < 0
                || !Double.isFinite(netCredits)) throw new IllegalArgumentException("Invalid mining decision");
        receiverId = receiverId == null ? "" : receiverId;
        reason = reason == null ? "" : reason;
    }
}
