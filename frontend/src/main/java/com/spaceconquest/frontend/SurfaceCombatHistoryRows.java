package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import java.util.*;

/** Bounded saved history, including wrecked or dismantled battery receipts. */
final class SurfaceCombatHistoryRows {
    private SurfaceCombatHistoryRows() {}
    static List<AuxiliarySupplyCard.Row> inspect(GameState state, String body, String owner) {
        var history = state.fleetEngagements().reversed().stream().filter(e -> "SURFACE_BATTERY".equals(e.siteKind())
                && body.equals(e.siteEntityId()) && (owner.equals(e.attackerEmpireId()) || owner.equals(e.defenderEmpireId()))).limit(5).toList();
        var rows = new ArrayList<AuxiliarySupplyCard.Row>();
        if (!history.isEmpty()) rows.add(row("surface-history-title", LocalizationCatalog.text("ui.surface_combat.history.title")));
        int index = 0;
        for (var event : history) {
            String key = "surface-history-" + index++; var summary = event.surfaceCombat();
            rows.add(row(key, LocalizationCatalog.format("ui.surface_combat.history.encounter", event.turn(), event.rounds(),
                    fleetName(state, event.attackerFleetId()), winnerName(state, event.winnerEmpireId()),
                    event.destroyedShipIds().size())));
            if (summary == null) {
                if (event.combatEvents().isEmpty()) {
                    rows.add(row(key + "-legacy", LocalizationCatalog.text("ui.surface_combat.history.legacy")));
                } else {
                    rows.add(row(key + "-events", LocalizationCatalog.text("ui.surface_combat.history.events")));
                    for (int eventIndex = 0; eventIndex < event.combatEvents().size(); eventIndex++)
                        rows.add(row(key + "-event-" + eventIndex, event.combatEvents().get(eventIndex)));
                }
                continue;
            }
            rows.add(row(key + "-fleet", LocalizationCatalog.format("ui.surface_combat.history.fleet_damage",
                    LocalizationCatalog.text(summary.fleetWithdrew() ? "ui.surface_combat.history.withdrew" : "ui.surface_combat.history.held_course"),
                    String.format(Locale.getDefault(), "%.2f", summary.fleetHullLost()), String.format(Locale.getDefault(), "%.2f", summary.fleetShieldLost()),
                    String.format(Locale.getDefault(), "%.2f", summary.fleetComponentDamageAdded()))));
            int batteryNumber = 1;
            for (var battery : summary.batteries()) rows.add(row(key + "-" + battery.id(), LocalizationCatalog.format(
                    "ui.surface_combat.history.battery", LocalizationCatalog.format("ui.auxiliary_supply.battery_name", batteryNumber++),
                    TechnologyDisplayNames.application(battery.weaponApplicationId()), battery.paidShots(),
                    String.format(Locale.getDefault(), "%.2f", battery.energySpentKwh()), ammunition(battery.ammunitionSpentKg()),
                    String.format(Locale.getDefault(), "%.2f", battery.hullLost()), String.format(Locale.getDefault(), "%.2f", battery.componentDamageAdded()),
                    String.format(Locale.getDefault(), "%.2f", battery.finalHull()), String.format(Locale.getDefault(), "%.1f", 100 * battery.finalCondition()))));
        }
        return List.copyOf(rows);
    }
    private static AuxiliarySupplyCard.Row row(String id, String text) { return new AuxiliarySupplyCard.Row(id, text, null, false); }
    private static String ammunition(Map<String, Double> spent) {
        return spent.isEmpty() ? LocalizationCatalog.text("ui.surface_combat.history.no_ammunition") : new TreeMap<>(spent).entrySet().stream()
                .map(e -> LocalizationCatalog.format("ui.surface_combat.history.ammunition",
                        String.format(Locale.getDefault(), "%.2f", e.getValue()), MaterialDisplayNames.name(e.getKey())))
                .collect(java.util.stream.Collectors.joining("; "));
    }
    private static String fleetName(GameState state, String fleetId) {
        return state.fleets().stream().filter(fleet -> fleet.id().equals(fleetId)).map(fleet -> fleet.name()).findFirst()
                .orElse(LocalizationCatalog.text("ui.fleets.unknown_fleet"));
    }
    private static String winnerName(GameState state, String winnerId) {
        return "DRAW".equals(winnerId) ? LocalizationCatalog.text("ui.surface_combat.history.draw")
                : EmpireDisplayNames.name(state, winnerId);
    }
}
