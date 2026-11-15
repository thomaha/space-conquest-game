package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.ShipSupplyTransfer;

/** Converts stored supply outcome messages into localized, identifier-free UI text. */
final class ShipSupplyOutcomeDisplay {
    private ShipSupplyOutcomeDisplay() {}

    static String text(GameState state, String outcome) {
        if (outcome == null || outcome.isBlank()) return "";
        return switch (outcome) {
            case "Scheduled coasting delivery; reserved stock covers all pending orders." ->
                    LocalizationCatalog.text("ui.ship_supply_storage.outcome_scheduled");
            case "Scheduled delivery cancelled." -> LocalizationCatalog.text("ui.ship_supply_storage.outcome_cancelled");
            case "Scheduled delivery cancelled: membership, ownership or itinerary changed." ->
                    LocalizationCatalog.text("ui.ship_supply_storage.outcome_changed");
            case "Scheduled delivery cancelled: thrust unavailable before contact." ->
                    LocalizationCatalog.text("ui.ship_supply_storage.outcome_thrust_unavailable");
            default -> delivered(state, outcome);
        };
    }

    private static String delivered(GameState state, String outcome) {
        String prefix = "Delivered ";
        String quantityEnd = " kg ";
        String receiverStart = " to ";
        String suffix = " during coasting. Replanned the remaining coast and powered braking.";
        if (!outcome.startsWith(prefix) || !outcome.endsWith(suffix)) return generic();
        int kgIndex = outcome.indexOf(quantityEnd, prefix.length());
        int receiverIndex = outcome.indexOf(receiverStart, kgIndex + quantityEnd.length());
        if (kgIndex < 0 || receiverIndex < 0) return generic();
        String destination = outcome.substring(kgIndex + quantityEnd.length(), receiverIndex);
        String receiverId = outcome.substring(receiverIndex + receiverStart.length(), outcome.length() - suffix.length());
        try {
            var destinationKind = ShipSupplyTransfer.Destination.valueOf(destination);
            String destinationName = LocalizationCatalog.text("ui.ship_supply.destination." + destinationKind.name().toLowerCase(java.util.Locale.ROOT));
            return LocalizationCatalog.format("ui.ship_supply_storage.outcome_delivered",
                    outcome.substring(prefix.length(), kgIndex), destinationName, FleetDisplayNames.ship(state, receiverId));
        } catch (IllegalArgumentException exception) {
            return generic();
        }
    }

    private static String generic() { return LocalizationCatalog.text("ui.ship_supply_storage.outcome_generic"); }
}
