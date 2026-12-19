package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;

import java.util.Optional;

/** Recovers a legacy operating invoice's payee from its bill key and live asset location. */
public final class BusinessCreditorResolver {
    private BusinessCreditorResolver() {}

    public static Optional<BusinessCreditor> resolve(GameState state, String ownerId, String billId) {
        if (state == null || ownerId == null || ownerId.isBlank() || billId == null || billId.isBlank())
            return Optional.empty();
        BusinessCreditor recorded = state.businessLedger().unpaidExpenseCreditors().get(billId);
        if (recorded != null) return Optional.of(recorded);
        String prefix = BusinessServices.ownerPrefix(ownerId);
        if (billId == null || !billId.startsWith(prefix)) return Optional.empty();
        String assetBill = billId.substring(prefix.length());
        if (assetBill.startsWith("facility:") || assetBill.startsWith("factory-service:")
                || assetBill.startsWith("factory-transport:")) {
            String facilityId = assetBill.substring(assetBill.indexOf(':') + 1);
            return state.industrialFacilities().stream().filter(facility -> facility.id().equals(facilityId))
                    .map(facility -> new BusinessCreditor("SERVICE_WORKERS", facility.planetId())).findFirst();
        }
        if (assetBill.startsWith("ship:")) return shipPaymentCreditor(state,
                assetBill.substring("ship:".length()));
        return Optional.empty();
    }

    private static Optional<BusinessCreditor> shipPaymentCreditor(GameState state, String shipId) {
        return state.financialDebtLedger().journal().stream()
                .filter(batch -> batch.turn() == state.turn()
                        && batch.eventType().equals("SHIP_OPERATING_SERVICE_PAYMENT")
                        && batch.referenceId().equals(shipId))
                .flatMap(batch -> batch.postings().stream())
                .filter(posting -> posting.debitCredits() > 0.0
                        && (posting.accountType().equals("SERVICE_WORKERS")
                        || posting.accountType().equals("SERVICE_CLEARING")))
                .map(posting -> new BusinessCreditor(posting.accountType(), posting.accountId()))
                .findFirst();
    }
}
