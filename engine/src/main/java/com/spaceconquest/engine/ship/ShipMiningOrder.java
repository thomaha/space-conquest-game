package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.PhysicalUnitRounding;

/** Saved extraction intent. Travel and sale remain separately paid commands. */
public record ShipMiningOrder(String ownerId, String shipId, String depositId, String preferredMaterialId,
        long lastWorkedTurn, double extractedKg, String status, String selectedDepositId,
        ShipMiningDecision selectedDecision, ShipMiningDecision skippedDecision) {
    public ShipMiningOrder(String ownerId, String shipId, String depositId, String preferredMaterialId,
                           long lastWorkedTurn, double extractedKg, String status, String selectedDepositId) {
        this(ownerId, shipId, depositId, preferredMaterialId, lastWorkedTurn, extractedKg, status,
                selectedDepositId, null, null);
    }

    public ShipMiningOrder(String ownerId, String shipId, String depositId, String preferredMaterialId,
                           long lastWorkedTurn, double extractedKg, String status) {
        this(ownerId, shipId, depositId, preferredMaterialId, lastWorkedTurn, extractedKg, status, null);
    }

    public ShipMiningOrder(String ownerId, String shipId, String depositId, long lastWorkedTurn,
                          double extractedKg, String status) {
        this(ownerId, shipId, depositId, null, lastWorkedTurn, extractedKg, status, null);
    }

    public ShipMiningOrder {
        extractedKg = PhysicalUnitRounding.kilograms(extractedKg);
        if (ownerId == null || shipId == null || depositId == null || ownerId.isBlank() || shipId.isBlank() || depositId.isBlank()
                || !Double.isFinite(extractedKg) || extractedKg < 0) throw new IllegalArgumentException("Invalid mining order");
        status = status == null ? "" : status;
        preferredMaterialId = preferredMaterialId == null || preferredMaterialId.isBlank() ? null : preferredMaterialId;
        selectedDepositId = selectedDepositId == null || selectedDepositId.isBlank() ? null : selectedDepositId;
    }

    public ShipMiningOrder withEconomicDecisions(ShipMiningDecision selected, ShipMiningDecision skipped) {
        return new ShipMiningOrder(ownerId, shipId, depositId, preferredMaterialId, lastWorkedTurn,
                extractedKg, status, selectedDepositId, selected, skipped);
    }
}
