package com.spaceconquest.frontend;

import com.spaceconquest.control.command.DecommissionDevelopedFactoryQuote;

/** Resolves structured factory-decommission blockers into localized UI text. */
final class DecommissionBlockerDisplay {
    private DecommissionBlockerDisplay() {}

    static String text(DecommissionDevelopedFactoryQuote.BlockerData blocker) {
        String material = blocker.materialId() == null ? "" : MaterialDisplayNames.name(blocker.materialId());
        return switch (blocker.code()) {
            case OWNED_FACTORY_REQUIRED -> LocalizationCatalog.text("ui.industry.decommission.owned_factory_required");
            case FACTORY_INCOMPLETE_OR_PROJECT -> LocalizationCatalog.text("ui.industry.decommission.factory_incomplete");
            case CLEAR_FACTORY_INVENTORY -> LocalizationCatalog.text("ui.industry.decommission.clear_inventory");
            case NO_CAPTURED_CONSTRUCTION_RECEIPT -> LocalizationCatalog.text("ui.industry.decommission.no_construction_receipt");
            case NO_CAPTURED_CONSTRUCTION_RECOVERY_ROUTE -> LocalizationCatalog.format(
                    "ui.industry.decommission.no_captured_recovery_route", material);
            case NO_CONSTRUCTION_RECOVERY_ROUTE -> LocalizationCatalog.format(
                    "ui.industry.decommission.no_construction_recovery_route", material);
            case NO_MACHINERY_RECOVERY_ROUTE -> LocalizationCatalog.format(
                    "ui.industry.decommission.no_machinery_recovery_route", material);
            case LOCAL_MARKET_REQUIRED -> LocalizationCatalog.text("ui.industry.decommission.local_market_required");
            case STORAGE_CAPACITY -> LocalizationCatalog.text("ui.industry.decommission.storage_capacity");
            case INVALID_TARIFF -> LocalizationCatalog.text("ui.industry.decommission.invalid_tariff");
            case INVALID_RECOVERY_PRICE -> LocalizationCatalog.format(
                    "ui.industry.decommission.invalid_recovery_price", material);
            case INSUFFICIENT_MARKET_FUNDS -> LocalizationCatalog.text("ui.industry.decommission.insufficient_market_funds");
        };
    }
}
