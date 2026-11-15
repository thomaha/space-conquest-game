package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;

import java.util.Map;

/** Localizes fleet fuel preview explanations and hides their internal ship identifiers. */
final class FleetFuelSharingExplanationDisplay {
    private static final Map<String, String> MESSAGES = Map.ofEntries(
            Map.entry("A complete fuel sharing request is required.", "complete_request"),
            Map.entry("Fill and reserve percentages must be within their allowed ranges.", "percentages"),
            Map.entry("Select distinct suppliers and receivers.", "distinct"),
            Map.entry("A ship cannot supply and receive in the same request.", "both_roles"),
            Map.entry("Select an owned receiving fleet.", "owned_fleet"),
            Map.entry("Fleet membership is ambiguous.", "ambiguous_fleet"),
            Map.entry("Selected ship membership changed or is ambiguous.", "membership_changed"),
            Map.entry("All selected ships must share the receiving fleet's owner.", "owner_mismatch"),
            Map.entry("Receivers must belong to the selected fleet.", "wrong_receiver_fleet"),
            Map.entry("Sharing requires a stationary shared site or verified coasting contact.", "location"),
            Map.entry("A selected ship has unavailable design or invalid reserves.", "invalid_ship"),
            Map.entry("Cancel the selected ship's scheduled delivery before manual sharing.", "scheduled_delivery"),
            Map.entry("Pending rescue supplies must remain reserved until contact.", "rescue_reserved"),
            Map.entry("Drive reactor feed must come from cargo or dedicated supply storage.", "reactor_source"),
            Map.entry("Assigned trade carriers cannot donate their freight; cancel the route first.", "trade_carrier"),
            Map.entry("No fuel can be shared while respecting the selected supplier reserves.", "no_transfer"));

    private FleetFuelSharingExplanationDisplay() {}

    static String text(GameState state, String explanation) {
        if (explanation == null || explanation.isBlank()) return "";
        String message = MESSAGES.get(explanation);
        if (message != null) return LocalizationCatalog.text("ui.fuel_sharing.explanation." + message);
        int separator = explanation.indexOf(": ");
        if (separator > 0) {
            String ship = FleetDisplayNames.ship(state, explanation.substring(0, separator));
            String reason = explanation.substring(separator + 2);
            String keyed = switch (reason) {
                case "legacy electrical endurance is unknown; this supplier cannot donate." -> "legacy_supplier";
                case "propulsion stock is already below the selected reserve; sharing will not reduce it further." -> "below_reserve";
                case "incompatible fuel or no compatible receiving capacity." -> "incompatible_receiver";
                case "target not reached; stock, compatibility, capacity or supplier reserves limit sharing." -> "target_shortfall";
                default -> null;
            };
            if (keyed != null) return LocalizationCatalog.format("ui.fuel_sharing.explanation." + keyed, ship);
        }
        return LocalizationCatalog.text("ui.fuel_sharing.explanation.generic");
    }
}
