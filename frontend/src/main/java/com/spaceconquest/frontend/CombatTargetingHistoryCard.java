package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;
import javafx.scene.control.Label;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.VBox;
import java.util.*;

/** Bounded formatting of saved decisions; no forecasting or simulation on the UI thread. */
final class CombatTargetingHistoryCard {
    private CombatTargetingHistoryCard() {}
    static TitledPane create(GameState state, Fleet fleet, String owner, Set<String> expanded) {
        String key = "targeting-history-" + fleet.id();
        var box = new VBox(5); var pane = new TitledPane(LocalizationCatalog.text("ui.combat_history.title"), box);
        pane.setId(key); pane.setExpanded(false);
        pane.expandedProperty().addListener((observable, previous, open) -> {
            if (!open) { expanded.remove(key); return; }
            expanded.add(key); box.getChildren().clear();
            for (String text : rows(state, fleet, owner)) {
                var label = new Label(text); label.setWrapText(true); box.getChildren().add(label);
            }
        });
        pane.setExpanded(expanded.contains(key)); return pane;
    }
    static List<String> rows(GameState state, Fleet fleet, String owner) {
        if (!owner.equals(fleet.ownerEntityId())) return List.of(LocalizationCatalog.text("ui.combat_history.unavailable"));
        var battles = state.fleetEngagements().reversed().stream().filter(event ->
                fleet.id().equals(event.attackerFleetId()) && owner.equals(event.attackerEmpireId())
                || fleet.id().equals(event.defenderFleetId()) && owner.equals(event.defenderEmpireId())).limit(3).toList();
        if (battles.isEmpty()) return List.of(LocalizationCatalog.text("ui.combat_history.empty"));
        var rows = new ArrayList<String>();
        rows.add(LocalizationCatalog.text("ui.combat_history.summary"));
        for (var battle : battles) {
            rows.add(LocalizationCatalog.format("ui.combat_history.battle", battle.turn(), battle.rounds(),
                    EmpireDisplayNames.name(state, battle.winnerEmpireId())));
            var decisions = battle.targetingDecisions();
            if (decisions.isEmpty()) rows.add(LocalizationCatalog.text("ui.combat_history.not_recorded"));
            else for (var decision : decisions.subList(Math.max(0, decisions.size() - 12), decisions.size()))
                rows.add(LocalizationCatalog.format("ui.combat_history.round",
                        decision.round(), CombatTargetingHistoryText.decision(state, decision)));
        }
        return List.copyOf(rows);
    }
}
