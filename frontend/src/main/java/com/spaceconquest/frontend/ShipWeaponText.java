package com.spaceconquest.frontend;

import com.spaceconquest.engine.ship.ShipWeaponReadiness;
import java.util.Map;

/** Localized weapon readiness, quote status and preview explanations. */
final class ShipWeaponText {
    private static final Map<String, String> STATUSES = Map.ofEntries(
            Map.entry("Destroyed ship", "ui.fleets.weapon.status.destroyed"),
            Map.entry("Disabled hardware", "ui.fleets.weapon.status.disabled"),
            Map.entry("Fire held while withdrawing", "ui.fleets.weapon.status.held"),
            Map.entry("Empty magazine: no whole round", "ui.fleets.weapon.status.empty"),
            Map.entry("Electrical profile unavailable; firing power unverified", "ui.fleets.weapon.status.no_profile"),
            Map.entry("Condition too low for a whole defensive shot", "ui.fleets.weapon.status.condition"),
            Map.entry("Ready for quoted round", "ui.fleets.weapon.status.ready"),
            Map.entry("Limited by shared ammunition", "ui.fleets.weapon.status.shared_ammunition"),
            Map.entry("Reduced salvo: insufficient firing power", "ui.fleets.weapon.status.reduced_power"),
            Map.entry("Insufficient firing power or unfunded weapon upkeep", "ui.fleets.weapon.status.power"),
            Map.entry("Ready", "ui.fleets.weapon.status.ready"));

    private ShipWeaponText() {}

    static String status(ShipWeaponReadiness.Weapon weapon) {
        String field = STATUSES.get(weapon.status());
        if (field != null) return LocalizationCatalog.text(field);
        return LocalizationCatalog.text("ui.fleets.weapon.status." + weapon.blocker().name().toLowerCase(java.util.Locale.ROOT));
    }

    static String note(String note) {
        if (note == null) return LocalizationCatalog.text("ui.fleets.weapon.note.unknown");
        if (note.startsWith("Current-store preview at zero separation"))
            return LocalizationCatalog.text(note.contains("limited to 10,000 incoming targets")
                    ? "ui.fleets.weapon.note.limited" : "ui.fleets.weapon.note.full");
        if (note.startsWith("Current-store preview; range and targeting checked in combat."))
            return LocalizationCatalog.text("ui.fleets.weapon.note.combat");
        return LocalizationCatalog.text("ui.fleets.weapon.note.unknown");
    }

    static String resupplyReason(String reason) {
        String detail = FleetServiceText.detail(null, reason);
        if (!detail.equals(LocalizationCatalog.text("ui.fleets.service.detail.unknown"))) return detail;
        return FleetServiceText.blocker(null, reason);
    }
}
