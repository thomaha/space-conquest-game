package com.spaceconquest.frontend;

import java.util.Map;

/** Localized explanations for the bounded orbital-travel prototype's stable rejection messages. */
final class OrbitalTravelDisplayText {
    private static final Map<String, String> FIELDS = Map.ofEntries(
            Map.entry("Finish the ship refit before departing", "refit_first"),
            Map.entry("Choose a known fleet and destination", "choose_fleet"),
            Map.entry("Cancel or recover the current physical flight before planning departure", "flight_in_progress"),
            Map.entry("Fleet is already at this destination", "already_there"),
            Map.entry("No funded station rendezvous from this parking orbit", "no_station_rendezvous"),
            Map.entry("Choose a stationary nonempty fleet", "stationary_fleet"),
            Map.entry("Scheduled orbital supply rendezvous are unsupported", "supply_rendezvous_unsupported"),
            Map.entry("Orbital transfers require two known planetary or lunar parking sites", "parking_sites_required"),
            Map.entry("Lunar transfers require a moon and its own parent planet", "lunar_parent_required"),
            Map.entry("Every fleet member needs an owned blueprint", "owned_blueprint_required"),
            Map.entry("Every fleet member needs an owned blueprint with electrical equipment", "electrical_equipment_required"),
            Map.entry("This orbital prototype requires a recognized short-burn drive", "short_burn_drive_required"),
            Map.entry("Parking transfers require a recognized short-burn drive", "parking_drive_required"),
            Map.entry("Main fuel cannot fund escape, capture and approach with protected reserve", "main_fuel_insufficient"),
            Map.entry("Main fuel cannot fund departure, circularization and approach with protected reserve", "parking_fuel_insufficient"),
            Map.entry("Drive reactor feed cannot fund all maneuvers", "reactor_feed_insufficient"),
            Map.entry("Drive reactor feed cannot fund all parking maneuvers", "parking_reactor_feed_insufficient"),
            Map.entry("No funded station rendezvous after orbital capture", "capture_rendezvous_unfunded"),
            Map.entry("Native capture and station approach require the same drive feed", "incompatible_drive_feed"),
            Map.entry("Parking orbit is outside the planetary sphere-of-influence approximation", "outside_influence"),
            Map.entry("Fleet already occupies this parking orbit", "same_parking_orbit"),
            Map.entry("Maneuver exceeds the prototype's six-hour short-burn limit", "burn_limit"));

    private OrbitalTravelDisplayText() {}

    static String translate(String message) {
        String field = FIELDS.get(message);
        return field == null ? LocalizationCatalog.text("ui.orbital_travel.problem.other")
                : LocalizationCatalog.text("ui.orbital_travel.problem." + field);
    }
}
