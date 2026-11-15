package com.spaceconquest.frontend;

import com.spaceconquest.control.command.FleetServiceStatus;
import com.spaceconquest.engine.GameState;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Converts simulation service explanations into localized text without showing entity IDs. */
final class FleetServiceText {
    private static final Map<String, String> PHASES = Map.ofEntries(
            Map.entry("Unavailable", "ui.fleets.service.phase.unavailable"),
            Map.entry("No paused weapon service", "ui.fleets.service.phase.none"),
            Map.entry("Returning to mission", "ui.fleets.service.phase.returning"),
            Map.entry("Travelling for service", "ui.fleets.service.phase.travelling"),
            Map.entry("Waiting for paid repair", "ui.fleets.service.phase.repair"),
            Map.entry("Waiting for weapon resupply", "ui.fleets.service.phase.resupply"),
            Map.entry("Waiting for funded service or return", "ui.fleets.service.phase.waiting"));
    private static final Map<String, String> REASONS = Map.ofEntries(
            Map.entry("Original mission target is no longer valid", "ui.fleets.service.blocker.invalid_target"),
            Map.entry("Return travel is not funded by current propulsion fuel, electrical stores and reserves", "ui.fleets.service.blocker.return_unfunded"),
            Map.entry("The return journey would leave insufficient firing power", "ui.fleets.service.blocker.return_power"),
            Map.entry("Detected or remembered hostile contact restricts service travel", "ui.fleets.service.blocker.hostile_contact"),
            Map.entry("Repair workshop unavailable at this site or aboard the fleet", "ui.fleets.service.blocker.no_repair_workshop"),
            Map.entry("Grid charging requires a surface or docked connection", "ui.fleets.service.blocker.grid_connection"),
            Map.entry("Grid charge: no stored local electricity", "ui.fleets.service.blocker.no_grid_charge"),
            Map.entry("Grid charge: local brownout prevents charging", "ui.fleets.service.blocker.grid_brownout"),
            Map.entry("Grid charge: no working battery charger", "ui.fleets.service.blocker.no_charger"),
            Map.entry("Grid charge: daily charging allowance exhausted", "ui.fleets.service.blocker.charge_limit"),
            Map.entry("Service funds unavailable", "ui.fleets.service.blocker.no_funds"),
            Map.entry("Ship is not owned by the requesting player", "ui.fleets.service.blocker.not_owned"),
            Map.entry("Ship ownership differs from fleet ownership", "ui.fleets.service.blocker.ownership_mismatch"),
            Map.entry("No installed ammunition requirement", "ui.fleets.service.blocker.no_ammunition_requirement"),
            Map.entry("Loading unavailable during travel or a queued departure", "ui.fleets.service.blocker.loading_during_travel"),
            Map.entry("No local surface hub: land, orbit or dock above a body", "ui.fleets.service.blocker.no_surface_hub"),
            Map.entry("Source body is outside the ship's system", "ui.fleets.service.blocker.wrong_system"),
            Map.entry("No surface commercial hub at this body", "ui.fleets.service.blocker.no_commercial_hub"),
            Map.entry("Invalid packaged round mass", "ui.fleets.service.blocker.invalid_round_mass"),
            Map.entry("Local stock cannot supply one whole round", "ui.fleets.service.blocker.no_round_stock"),
            Map.entry("Local ammunition price unavailable", "ui.fleets.service.blocker.no_ammunition_price"),
            Map.entry("Insufficient cargo capacity for one round", "ui.fleets.service.blocker.cargo_capacity"),
            Map.entry("Insufficient purchase funds or unavailable local stock", "ui.fleets.service.blocker.purchase_unavailable"),
            Map.entry("No affordable lift service with required fuel, power and capacity", "ui.fleets.service.blocker.no_lift_service"),
            Map.entry("Loading is unavailable at this site", "ui.fleets.service.blocker.loading_unavailable"),
            Map.entry("Paid docked stock transfer", "ui.fleets.service.detail.docked_transfer"),
            Map.entry("Local surface loading", "ui.fleets.service.detail.surface_loading"),
            Map.entry("Purchase plus orbital lift", "ui.fleets.service.detail.orbital_lift"));
    private static final Pattern DESTINATION = Pattern.compile("Destination (.+)");
    private static final Pattern ACTUAL_SERVICE = Pattern.compile("Actual local service at (.+)");
    private static final Pattern SHIP_PREFIX = Pattern.compile("([^:]+): (.+)");
    private static final Pattern DAMAGED = Pattern.compile("damaged components ([0-9.]+) points; paid repair required");
    private static final Pattern AMMUNITION = Pattern.compile("Ammunition: (.+)");
    private static final Pattern MATERIAL_SHORTAGE = Pattern.compile("(Repair materials|Onboard repair materials): ([A-Za-z0-9_./-]+) short by ([0-9.]+) kg");

    private FleetServiceText() {}

    static String phase(String value) {
        return LocalizationCatalog.text(PHASES.getOrDefault(value, "ui.fleets.service.phase.unknown"));
    }

    static String mission(GameState state, String value) {
        if (value == null || value.isBlank() || "None".equals(value)) return LocalizationCatalog.text("ui.fleets.service.none");
        if (value.startsWith("Guard ")) return LocalizationCatalog.format("ui.fleets.service.mission.guard", target(state, value.substring(6)));
        if (value.startsWith("Escort ")) return LocalizationCatalog.format("ui.fleets.service.mission.escort", fleet(state, value.substring(7)));
        if (value.startsWith("Pursue ")) return LocalizationCatalog.format("ui.fleets.service.mission.pursue", fleet(state, value.substring(7)));
        if (value.equals("Return to original site")) return LocalizationCatalog.text("ui.fleets.service.mission.return");
        return LocalizationCatalog.text("ui.fleets.service.mission.unknown");
    }

    static String destination(GameState state, String value) {
        if (value == null || value.isBlank() || "None".equals(value)) return LocalizationCatalog.text("ui.fleets.service.none");
        if ("Not selected".equals(value)) return LocalizationCatalog.text("ui.fleets.service.not_selected");
        return target(state, value);
    }

    static String blocker(GameState state, String value) {
        if (value == null) return LocalizationCatalog.text("ui.fleets.service.blocker.unknown");
        String field = REASONS.get(value);
        if (field != null) return LocalizationCatalog.text(field);
        Matcher ammunition = AMMUNITION.matcher(value);
        if (ammunition.matches()) return LocalizationCatalog.format("ui.fleets.service.blocker.ammunition", ammunitionReason(ammunition.group(1)));
        Matcher shortage = MATERIAL_SHORTAGE.matcher(value);
        if (shortage.matches()) return LocalizationCatalog.format("ui.fleets.service.blocker.material_shortage",
                MaterialDisplayNames.name(shortage.group(2)), shortage.group(3));
        Matcher ship = SHIP_PREFIX.matcher(value);
        if (ship.matches()) {
            Matcher damage = DAMAGED.matcher(ship.group(2));
            if (damage.matches()) return LocalizationCatalog.format("ui.fleets.service.blocker.damaged_components",
                    FleetDisplayNames.ship(state, ship.group(1)), damage.group(1));
            if (ship.group(2).startsWith("blueprint unavailable"))
                return LocalizationCatalog.format("ui.fleets.service.blocker.blueprint_unknown", FleetDisplayNames.ship(state, ship.group(1)));
            if (ship.group(1).contains(" / ")) return LocalizationCatalog.text("ui.fleets.service.blocker.weapon_unready");
        }
        if (value.startsWith("Base repair: ")) return LocalizationCatalog.format("ui.fleets.service.blocker.base_repair",
                FleetRepairText.blocker(value.substring(13)));
        if (value.startsWith("Onboard repair: ")) return LocalizationCatalog.format("ui.fleets.service.blocker.onboard_repair",
                FleetRepairText.blocker(value.substring(16)));
        return LocalizationCatalog.text("ui.fleets.service.blocker.unknown");
    }

    static String detail(GameState state, String value) {
        if (value == null || value.isBlank()) return LocalizationCatalog.text("ui.fleets.service.detail.unknown");
        String field = REASONS.get(value);
        if (field != null && field.startsWith("ui.fleets.service.detail.")) return LocalizationCatalog.text(field);
        Matcher destination = DESTINATION.matcher(value);
        if (destination.matches()) return LocalizationCatalog.format("ui.fleets.service.detail.destination", target(state, destination.group(1)));
        Matcher actual = ACTUAL_SERVICE.matcher(value);
        if (actual.matches()) return LocalizationCatalog.format("ui.fleets.service.detail.actual", target(state, actual.group(1)));
        if (value.startsWith("Guard ") || value.startsWith("Escort ") || value.startsWith("Pursue ") || value.equals("Return to original site"))
            return mission(state, value);
        return LocalizationCatalog.text("ui.fleets.service.detail.unknown");
    }

    private static String ammunitionReason(String reason) {
        return LocalizationCatalog.text(REASONS.getOrDefault(reason, "ui.fleets.service.blocker.unknown"));
    }

    private static String target(GameState state, String id) {
        String fleetName = fleet(state, id);
        if (!fleetName.equals(LocalizationCatalog.text("ui.fleets.unknown_fleet"))) return fleetName;
        return FleetDisplayNames.body(state, id);
    }

    private static String fleet(GameState state, String id) {
        if (state == null || id == null) return LocalizationCatalog.text("ui.fleets.unknown_fleet");
        return state.fleets().stream().filter(item -> item.id().equals(id)).map(item -> item.name()).findFirst()
                .orElse(LocalizationCatalog.text("ui.fleets.unknown_fleet"));
    }
}
