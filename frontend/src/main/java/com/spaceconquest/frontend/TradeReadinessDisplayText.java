package com.spaceconquest.frontend;

import com.spaceconquest.engine.logistics.TradeLegReadiness;
import com.spaceconquest.engine.logistics.TradeRoute;
import com.spaceconquest.engine.ship.FleetPortReadiness;
import com.spaceconquest.engine.GameState;

import java.util.Map;
import java.util.stream.Collectors;

/** Localized presentation for the stable readiness explanations returned by logistics checks. */
final class TradeReadinessDisplayText {
    private static final Map<String, String> TRADE_FIELDS = Map.ofEntries(
            Map.entry("Waiting: destination port is unavailable.", "destination_unavailable"),
            Map.entry("Waiting: destination station is not operational.", "station_offline"),
            Map.entry("Travel is already in progress.", "in_progress"),
            Map.entry("At the trading port.", "at_port"),
            Map.entry("Waiting: local maneuver propellant or drive feed is insufficient.", "local_fuel"),
            Map.entry("Local leg requires electricity and an arrival reserve.", "local_power"),
            Map.entry("Waiting: departure maneuver propellant or drive feed is insufficient.", "departure_fuel"),
            Map.entry("Waiting: departure maneuver electricity is insufficient.", "departure_power"),
            Map.entry("Waiting: crossing propellant or reactor feed cannot retain destination approach fuel.", "crossing_fuel"),
            Map.entry("Waiting: crossing electricity and arrival reserve are insufficient.", "crossing_power"),
            Map.entry("Waiting: outbound electrical endurance is insufficient.", "outbound_power"),
            Map.entry("Waiting: warp electricity is insufficient.", "warp_power"),
            Map.entry("Waiting: destination approach propellant or reactor feed is insufficient.", "approach_fuel"),
            Map.entry("Waiting: destination approach electricity and 48-hour port reserve are insufficient.", "approach_power"),
            Map.entry("Next port is reachable with an electrical arrival reserve.", "electrical_arrival"),
            Map.entry("Waiting: unknown arrival equipment.", "unknown_equipment"),
            Map.entry("Waiting: destination shortages or a journey over two days require carried electricity for a 60-day port wait.", "port_wait_power"),
            Map.entry("Next port is reachable with carried electricity for a 60-day wait.", "long_wait_power"));

    private TradeReadinessDisplayText() {}

    static String tradeLeg(String message) {
        String field = TRADE_FIELDS.get(message);
        if (field != null) return LocalizationCatalog.text("ui.trade_leg.reason." + field);
        if (message.startsWith("Waiting: "))
            return LocalizationCatalog.format("ui.trade_leg.waiting_problem",
                    OrbitalTravelDisplayText.translate(message.substring("Waiting: ".length())));
        return OrbitalTravelDisplayText.translate(message);
    }

    static String port(FleetPortReadiness.Report report) {
        if (report.available()) return LocalizationCatalog.text("ui.trade_leg.port_available");
        String explanation = report.explanation();
        if (explanation.equals("No accessible trading port.")) return LocalizationCatalog.text("ui.trade_leg.port_inaccessible");
        if (explanation.equals("The destination station is not operational.")) return LocalizationCatalog.text("ui.trade_leg.station_offline");
        if (explanation.equals("Unknown ship equipment.")) return LocalizationCatalog.text("ui.trade_leg.unknown_equipment");
        if (explanation.startsWith("Port refill stock is insufficient: ")) {
            String ids = explanation.substring("Port refill stock is insufficient: ".length(), explanation.length() - 1);
            String materials = java.util.Arrays.stream(ids.split(", ")).map(MaterialDisplayNames::name).collect(Collectors.joining(", "));
            return LocalizationCatalog.format("ui.trade_leg.port_shortages", materials);
        }
        return LocalizationCatalog.text("ui.trade_leg.port_unavailable");
    }

    static String savedRouteStatus(GameState state, TradeRoute route) {
        String source = route.status();
        if (source == null || source.isBlank()) return "";
        var destination = state.commercialHubs().stream()
                .filter(hub -> hub.id().equals(route.destinationEntityId())).findFirst().orElse(null);
        String destinationName = destination == null ? LocalizationCatalog.text("ui.trade_leg.unknown_destination")
                : CorporateDisplayNames.headquarters(state, destination.entityId());
        String cargo = route.cargoManifest().isEmpty()
                ? MaterialDisplayNames.name(route.materialId())
                : route.cargoManifest().keySet().stream().sorted().map(MaterialDisplayNames::name)
                        .collect(Collectors.joining(", "));
        if (source.startsWith("Waiting at port:"))
            return LocalizationCatalog.text("ui.trade_leg.roaming_waiting");
        if (source.startsWith("Prioritized configured fuel shortage."))
            return LocalizationCatalog.format("ui.trade_leg.roaming_prioritized", cargo, destinationName,
                    route.onboardKg(), Math.max(1, route.cargoManifest().size()));
        if (source.startsWith("Selected "))
            return LocalizationCatalog.format("ui.trade_leg.roaming_selected", cargo, destinationName,
                    route.onboardKg(), Math.max(1, route.cargoManifest().size()));
        if (source.startsWith("Intermediate stop interrupted:"))
            return LocalizationCatalog.text("ui.trade_leg.intermediate_interrupted");
        if (source.startsWith("Intermediate stop completed;"))
            return LocalizationCatalog.text("ui.trade_leg.intermediate_completed");
        return LocalizationCatalog.text("ui.trade_leg.saved_status");
    }
}
