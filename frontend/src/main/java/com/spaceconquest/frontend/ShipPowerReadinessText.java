package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Converts finite engine power and recovery explanations into locale-backed UI text. */
final class ShipPowerReadinessText {
    private static final Pattern SHIP_BLOCKER = Pattern.compile("^([^:]+): (.*)$");
    private static final Pattern BRAKING = Pattern.compile("braking alone needs at least ([0-9.]+) kg propellant; ([0-9.]+) kg aboard\\.");
    private static final Pattern ELECTRICAL = Pattern.compile("electrical fuel, battery charge or output is insufficient for ([0-9.]+) days of travel plus the 48-hour essential and cargo reserve\\.");

    private ShipPowerReadinessText() {}

    static String forecast(GameState state, String shipId, String explanation) {
        if (explanation == null) return LocalizationCatalog.text("ui.ship.power.readiness.unknown");
        String key = switch (explanation) {
            case "Unsupported local journey duration" -> "unsupported_duration";
            case "Missing blueprint" -> "missing_blueprint";
            case "Legacy electrical compatibility mode; endurance is unknown" -> "legacy_unknown";
            case "Electrical supply includes a 48-hour essential and cargo arrival reserve with destination eclipses" -> "ready";
            case "Insufficient electrical energy, peak output or eclipse storage; resupply or change equipment" -> "insufficient";
            default -> "unknown";
        };
        if ("unknown".equals(key)) return LocalizationCatalog.text("ui.ship.power.readiness.unknown");
        return LocalizationCatalog.format("ui.ship.power.readiness." + key, FleetDisplayNames.ship(state, shipId));
    }

    static String recovery(GameState state, String blocker) {
        if (blocker == null) return LocalizationCatalog.text("ui.ship.power.recovery.blocker.unknown");
        if (blocker.startsWith("Choose a funded circular") || blocker.startsWith("Cancel the interrupted parking")
                || blocker.startsWith("Cancel the waiting order") || blocker.startsWith("Orbital recovery from this ballistic"))
            return OrbitalTravelText.recoveryProblem(blocker);
        Matcher ship = SHIP_BLOCKER.matcher(blocker);
        String shipName = ship.matches() ? FleetDisplayNames.ship(state, ship.group(1)) : "";
        String detail = ship.matches() ? ship.group(2) : blocker;
        String key = switch (detail) {
            case "Physical recovery requires an interrupted sublight crossing." -> "interrupted_crossing";
            case "The destination system is unavailable." -> "destination_unavailable";
            case "The fleet has drifted beyond its destination; forward recovery cannot return it." -> "overshot";
            case "The fleet has no ships." -> "empty_fleet";
            case "blueprint or fleet ownership is unavailable." -> "ship_blueprint";
            case "a recognized physical drive is required." -> "physical_drive";
            case "main-drive propellant is empty." -> "empty_propellant";
            case "no powered thrust; check drive electricity and equipment." -> "no_thrust";
            case "Remaining propellant above the contingency target or travel data cannot support acceleration and braking. Resupply or explicitly authorize emergency use of contingency fuel." -> "contingency";
            default -> null;
        };
        if (key != null) return ship.matches()
                ? LocalizationCatalog.format("ui.ship.power.recovery.blocker." + key, shipName)
                : LocalizationCatalog.text("ui.ship.power.recovery.blocker." + key);
        Matcher braking = BRAKING.matcher(detail);
        if (braking.matches()) return LocalizationCatalog.format("ui.ship.power.recovery.blocker.braking",
                shipName, braking.group(1), braking.group(2));
        Matcher electrical = ELECTRICAL.matcher(detail);
        if (electrical.matches()) return LocalizationCatalog.format("ui.ship.power.recovery.blocker.electrical",
                shipName, electrical.group(1));
        if (detail.startsWith("carry compatible drive reactor feed in cargo (")) {
            String materials = detail.substring("carry compatible drive reactor feed in cargo (".length(), detail.length() - 2);
            String localized = java.util.Arrays.stream(materials.split(" or "))
                    .map(MaterialDisplayNames::name).collect(java.util.stream.Collectors.joining(
                            LocalizationCatalog.text("ui.ship.power.recovery.blocker.material_or")));
            return LocalizationCatalog.format("ui.ship.power.recovery.blocker.reactor_feed", shipName, localized);
        }
        if (detail.equals("remaining distance is too short for powered braking at current mass and thrust."))
            return LocalizationCatalog.format("ui.ship.power.recovery.blocker.stopping_distance", shipName);
        return LocalizationCatalog.text("ui.ship.power.recovery.blocker.unknown");
    }
}
