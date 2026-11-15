package com.spaceconquest.frontend;

import com.spaceconquest.engine.ship.OrbitalFlight;
import java.util.Map;

/** Localized orbital-flight labels and recovery explanations. */
final class OrbitalTravelText {
    private static final Map<String, String> MESSAGES = Map.ofEntries(
            Map.entry("Funded parking maneuver planned from recovered physical coast", "ui.orbital_travel.message.recovered_parking"),
            Map.entry("Preparing funded docking or undocking approach", "ui.orbital_travel.message.docking"),
            Map.entry("Preparing parking transfer", "ui.orbital_travel.message.parking_transfer"),
            Map.entry("Waiting for launch window", "ui.orbital_travel.message.launch_window"),
            Map.entry("Funded departure burn completed; coasting", "ui.orbital_travel.message.departure_burn"),
            Map.entry("Funded escape completed; coasting", "ui.orbital_travel.message.escape_burn"),
            Map.entry("Funded circularization completed; approaching destination", "ui.orbital_travel.message.circularized"));

    private OrbitalTravelText() {}

    static String status(OrbitalFlight.Status status) {
        return LocalizationCatalog.text("ui.orbital_travel.status." + status.name().toLowerCase(java.util.Locale.ROOT));
    }

    static String fleetStatus(OrbitalFlight.Status status) {
        if (status == null) return LocalizationCatalog.text("ui.fleets.orbital_status.unknown");
        return LocalizationCatalog.textOr("ui.fleets.orbital_status."
                        + status.name().toLowerCase(java.util.Locale.ROOT),
                LocalizationCatalog.text("ui.fleets.orbital_status.unknown"));
    }

    static String message(OrbitalFlight flight) {
        if (flight.failed()) return LocalizationCatalog.text("ui.orbital_travel.message.failed");
        return LocalizationCatalog.text(MESSAGES.getOrDefault(flight.message(), "ui.orbital_travel.message.progress"));
    }

    static String recoveryProblem(String reason) {
        if (reason == null || reason.isBlank()) return "";
        if (reason.startsWith("Choose a funded circular stellar recovery orbit"))
            return LocalizationCatalog.text("ui.orbital_travel.recovery.stellar");
        if (reason.startsWith("Choose a funded circular parking recovery orbit"))
            return LocalizationCatalog.text("ui.orbital_travel.recovery.parking");
        String key = switch (reason) {
            case "Cancel the interrupted parking maneuver and replan from the actual coast" -> "interrupted_parking";
            case "Cancel the waiting order and plan a new funded parking maneuver from this site" -> "waiting_parking";
            case "Cancel the waiting order and plan a new funded launch window from this base" -> "waiting_launch";
            case "Orbital recovery from this ballistic state is unsupported; no free capture or docking is available" -> "unsupported";
            default -> "unknown";
        };
        return LocalizationCatalog.text("ui.orbital_travel.recovery." + key);
    }
}
