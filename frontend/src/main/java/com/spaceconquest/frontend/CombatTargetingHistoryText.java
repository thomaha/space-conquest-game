package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.FleetEngagementRecord;
import com.spaceconquest.engine.ship.ShipComponentCatalog;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Formats saved targeting forecasts and resolves the recorded target and weapon names for display. */
final class CombatTargetingHistoryText {
    private static final Pattern DECISION = Pattern.compile("(.+?) prioritizes .+?: (.+?); funded firepower ([0-9.]+) per round; combined funded threat ([0-9.]+); expected hits to neutralize ([^;]+); expected immediate threat reduction ([0-9.]+); committed fire reduction ([0-9.]+); guidance threat ([0-9.]+)\\. Forecasts are estimates, not guaranteed damage\\.");
    private CombatTargetingHistoryText() {}

    static String decision(GameState state, FleetEngagementRecord.TargetingDecision decision) {
        if (decision.explanation() == null) return LocalizationCatalog.text("ui.combat_history.legacy_decision");
        Matcher matcher = DECISION.matcher(decision.explanation());
        if (!matcher.matches()) return LocalizationCatalog.text("ui.combat_history.legacy_decision");
        String weapon = weaponName(state, matcher.group(1));
        String target = FleetDisplayNames.ship(state, decision.targetId());
        String reason = reason(matcher.group(2));
        return LocalizationCatalog.format("ui.combat_history.decision", weapon, target, reason,
                matcher.group(3), matcher.group(4), matcher.group(5), matcher.group(6), matcher.group(7), matcher.group(8));
    }

    private static String reason(String source) {
        String field = switch (source) {
            case "no effective impact projected on remaining targets" -> "no_impact";
            case "no reducible funded threat; fallback to useful damage" -> "fallback_damage";
            case "reduce incoming damage by neutralizing funded weapons or critical missile guidance" -> "reduce_threat";
            default -> "other";
        };
        return LocalizationCatalog.text("ui.combat_history.reason." + field);
    }

    private static String weaponName(GameState state, String sourceName) {
        return state.shipDesigns().stream().flatMap(design -> design.equippedModuleIds().stream())
                .distinct().map(ShipComponentCatalog::module).filter(java.util.Objects::nonNull)
                .filter(module -> module.name().equals(sourceName)).map(ShipModuleDisplayNames::name)
                .findFirst().orElse(LocalizationCatalog.text("ui.combat_history.unknown_weapon"));
    }
}
