package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Localized presentation for repair-priority diagnostics emitted by the simulation. */
final class FleetRepairText {
    private static final Map<String, String> BLOCKERS = Map.ofEntries(
            Map.entry("Ship unavailable", "ui.fleet_repair.blocker.ship_unavailable"),
            Map.entry("All workshops disabled", "ui.fleet_repair.blocker.workshops_disabled"),
            Map.entry("No supported electrical profile", "ui.fleet_repair.blocker.no_power_profile"),
            Map.entry("Workshop power demand missing from design", "ui.fleet_repair.blocker.workshop_power_missing"),
            Map.entry("Recorded power shortfall", "ui.fleet_repair.blocker.power_shortfall"),
            Map.entry("Workshop switched off for power shortage", "ui.fleet_repair.blocker.workshop_powered_off"),
            Map.entry("Interrupted flight or recovery", "ui.fleet_repair.blocker.interrupted_flight"),
            Map.entry("Repair cargo protected for trade delivery", "ui.fleet_repair.blocker.trade_cargo_protected"),
            Map.entry("No base repair access", "ui.fleet_repair.blocker.no_base_access"),
            Map.entry("Departure order prevents base service", "ui.fleet_repair.blocker.departure_order"),
            Map.entry("Repair station unavailable", "ui.fleet_repair.blocker.station_unavailable"),
            Map.entry("Repair station power shortage", "ui.fleet_repair.blocker.station_power_shortage"),
            Map.entry("Base workshop absent", "ui.fleet_repair.blocker.no_base_workshop"),
            Map.entry("All base workshops offline", "ui.fleet_repair.blocker.base_workshops_offline"),
            Map.entry("No paid repair workshop staff", "ui.fleet_repair.blocker.no_paid_staff"),
            Map.entry("No repair needed", "ui.fleet_repair.blocker.no_repair_needed"),
            Map.entry("Invalid repair price", "ui.fleet_repair.blocker.invalid_price"),
            Map.entry("Insufficient repair funds", "ui.fleet_repair.blocker.insufficient_funds"),
            Map.entry("Limited by repair funds", "ui.fleet_repair.blocker.limited_funds"),
            Map.entry("Limited by local material stock", "ui.fleet_repair.blocker.limited_material_stock"));
    private static final Pattern MATERIAL_PRICE = Pattern.compile("Missing local material or valid price: ([A-Za-z0-9_./-]+)");

    private FleetRepairText() {}

    static String blocker(String message) {
        if (message != null) {
            Matcher material = MATERIAL_PRICE.matcher(message);
            if (material.matches()) return LocalizationCatalog.format("ui.fleet_repair.blocker.missing_material",
                    MaterialDisplayNames.name(material.group(1)));
        }
        return LocalizationCatalog.text(BLOCKERS.getOrDefault(message, "ui.fleet_repair.blocker.unknown"));
    }

    static String mission(GameState state, String mission) {
        if (mission == null || mission.isBlank()) return "";
        if (mission.startsWith("Guard ")) return LocalizationCatalog.format("ui.fleet_repair.mission.guard", target(state, mission.substring(6)));
        if (mission.startsWith("Rejoin escort of ")) return LocalizationCatalog.format("ui.fleet_repair.mission.rejoin_escort", fleet(state, mission.substring(17)));
        if (mission.startsWith("Resume escort ")) return LocalizationCatalog.format("ui.fleet_repair.mission.resume_escort", fleet(state, mission.substring(14)));
        if (mission.startsWith("Intercept ")) return LocalizationCatalog.format("ui.fleet_repair.mission.intercept", fleet(state, mission.substring(10)));
        if (mission.equals("Return to original site")) return LocalizationCatalog.text("ui.fleet_repair.mission.return_original");
        if (mission.startsWith("Restore stance ")) {
            String stance = mission.substring(15).toLowerCase(java.util.Locale.ROOT);
            return LocalizationCatalog.format("ui.fleet_repair.mission.restore_stance",
                    LocalizationCatalog.textOr("ui.fleets.stance." + stance, LocalizationCatalog.text("ui.fleet_repair.unknown_stance")));
        }
        return LocalizationCatalog.text("ui.fleet_repair.mission.unknown");
    }

    private static String fleet(GameState state, String id) {
        if (state == null || id == null) return LocalizationCatalog.text("ui.fleets.unknown_fleet");
        return state.fleets().stream().filter(item -> item.id().equals(id)).map(item -> item.name()).findFirst()
                .orElse(LocalizationCatalog.text("ui.fleets.unknown_fleet"));
    }

    private static String target(GameState state, String id) {
        String fleet = fleet(state, id);
        if (!fleet.equals(LocalizationCatalog.text("ui.fleets.unknown_fleet"))) return fleet;
        return FleetDisplayNames.body(state, id);
    }
}
