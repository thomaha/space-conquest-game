package com.spaceconquest.frontend;

import com.spaceconquest.engine.combat.BatteryStatus;
import java.util.*;

/** Formats immutable engine diagnostics inside the existing background auxiliary inspection. */
final class BatteryStatusRows {
    private BatteryStatusRows() {}
    static List<AuxiliarySupplyCard.Row> rows(BatteryStatus status) {
        var firing = status.firing(); var repair = status.repair(); var rows = new ArrayList<AuxiliarySupplyCard.Row>();
        rows.add(row(status.id() + "-readiness", LocalizationCatalog.format("ui.battery_status.firing",
                firingStatus(firing.status()), firing.fundedShots(), firing.fullSalvoShots(),
                String.format(Locale.getDefault(), "%.0f", firing.rangeMeters() / 1000),
                String.format(Locale.getDefault(), "%.2f", firing.upkeepKwh()), String.format(Locale.getDefault(), "%.2f", firing.salvoKwh()))));
        rows.add(row(status.id() + "-targeting", LocalizationCatalog.text("ui.battery_status.targeting")));
        String firstJob = repair.firstJob().isBlank() ? "" : LocalizationCatalog.format("ui.battery_status.first_job",
                LocalizationCatalog.text(repair.firstJob().equalsIgnoreCase("Hull") ? "ui.battery_status.hull" : "ui.battery_status.weapon_electronics"));
        rows.add(row(status.id() + "-repair", LocalizationCatalog.format("ui.battery_status.repair",
                repairStatus(repair.status()), firstJob, String.format(Locale.getDefault(), "%.2f", repair.projectedMountPoints()),
                String.format(Locale.getDefault(), "%.2f", repair.projectedHullPoints()), String.format(Locale.getDefault(), "%.2f", repair.sharedYardHours()))));
        if (!repair.shortages().isEmpty()) {
            String shortages = new TreeMap<>(repair.shortages()).entrySet().stream()
                    .map(e -> LocalizationCatalog.format("ui.battery_status.material_shortage",
                            MaterialDisplayNames.name(e.getKey()), String.format(Locale.getDefault(), "%.2f", e.getValue())))
                    .collect(java.util.stream.Collectors.joining("; "));
            rows.add(row(status.id() + "-shortages", LocalizationCatalog.format("ui.battery_status.shortages", shortages)));
        }
        rows.add(row(status.id() + "-repair-note", repairNote(repair.note())));
        return List.copyOf(rows);
    }
    private static String firingStatus(String value) {
        String reduced = "Reduced salvo: ";
        if (value != null && value.startsWith(reduced)) return LocalizationCatalog.format("ui.battery_status.reduced_salvo", firingStatus(value.substring(reduced.length())));
        String key = switch (value) {
            case "Destroyed battery" -> "destroyed"; case "Battery inactive or unstaffed" -> "inactive";
            case "Weapon electronics disabled" -> "electronics_disabled"; case "Empty magazine: no whole round" -> "empty_magazine";
            case "No whole round remains" -> "no_round"; case "Insufficient firing energy" -> "insufficient_energy";
            case "No active weapon units" -> "no_active_units"; case "Out of range" -> "out_of_range";
            case "No offensive capability" -> "no_offense"; case "Insufficient energy for weapon upkeep" -> "upkeep_energy";
            case "Ready with reduced weapon condition" -> "ready_reduced"; case "Ready for quoted salvo" -> "ready";
            default -> null;
        };
        return key == null ? value : LocalizationCatalog.text("ui.battery_status.firing_state." + key);
    }
    private static String repairStatus(String value) {
        String key = switch (value) {
            case "Destroyed: dismantle to free slots" -> "destroyed"; case "No repairs needed" -> "none_needed";
            case "Owner does not control this system" -> "no_control"; case "No owned surface yard of sufficient complexity" -> "no_yard";
            case "No paid yard staffing or operational work capacity" -> "no_staff"; case "Paid repair work available in preview" -> "available";
            case "Application supplies no work rate for this repair" -> "no_rate"; case "Captured hardware has no repair material recipe" -> "no_recipe";
            case "No local commercial hub" -> "no_market"; case "Waiting for shared yard work or paid materials" -> "queued";
            case "Missing repair materials" -> "shortages"; case "Insufficient funds or invalid local material prices" -> "funds";
            default -> null;
        };
        return key == null ? value : LocalizationCatalog.text("ui.battery_status.repair_state." + key);
    }
    private static String repairNote(String value) {
        if (value.startsWith("Current paid staffing and stores; construction and earlier batteries share work."))
            return LocalizationCatalog.text(value.contains("Shortages quote") ? "ui.battery_status.note_competing_jobs" : "ui.battery_status.note");
        return value;
    }
    private static AuxiliarySupplyCard.Row row(String id, String text) { return new AuxiliarySupplyCard.Row(id, text, null, false); }
}
