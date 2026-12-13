package com.spaceconquest.frontend;

import com.spaceconquest.control.ai.EmpireResearchNeeds;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.technology.*;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import java.util.*;

/** Snapshot-only receipts with optional developer inspection of other empires. */
final class ResearchHistoryCard {
    private final boolean debug;
    private String inspectedEmpire;
    ResearchHistoryCard(boolean debug) { this.debug = debug; }
    VBox create(GameState state, String playerId, List<Technology> catalog) {
        var card = new VBox(8); card.getChildren().add(new Label(LocalizationCatalog.text("ui.research_history.title")));
        card.getChildren().add(history(state, playerId, catalog));
        if (debug) {
            var selector = new ComboBox<String>(); selector.setId("research-debug-empire");
            state.empires().forEach(empire -> selector.getItems().add(empire.id()));
            selector.setConverter(new javafx.util.StringConverter<>() {
                @Override public String toString(String id) { return EmpireDisplayNames.name(state, id); }
                @Override public String fromString(String value) { return state.empires().stream()
                        .filter(empire -> empire.name().equals(value)).map(Empire::id).findFirst().orElse(null); }
            });
            if (!selector.getItems().contains(inspectedEmpire)) inspectedEmpire = playerId;
            selector.setValue(inspectedEmpire); var detail = new VBox(6);
            card.getChildren().addAll(new Label(LocalizationCatalog.text("ui.research_history.inspector")), selector, detail);
            render(detail, state, inspectedEmpire, catalog);
            selector.setOnAction(event -> { inspectedEmpire = selector.getValue(); render(detail, state, inspectedEmpire, catalog); });
        }
        return card;
    }
    private void render(VBox detail, GameState state, String empireId, List<Technology> catalog) {
        detail.getChildren().clear();
        state.researchProjects().stream().filter(project -> project.ownerType()
                == com.spaceconquest.engine.technology.ResearchOwnerType.EMPIRE
                && Objects.equals(empireId, project.empireId())).forEach(project -> {
            detail.getChildren().add(text(ResearchFeedback.name(project.targetTechOrAppId(), catalog)));
            detail.getChildren().add(reason(project)); detail.getChildren().add(context(state, project, catalog));
        });
        detail.getChildren().add(history(state, empireId, catalog));
    }
    static Text reason(ResearchProject project) {
        var decision = project.decision();
        var text = text(decision == null ? LocalizationCatalog.text("ui.research_history.no_reason")
                : LocalizationCatalog.format("ui.research_history.choice",
                actorName(decision.actor()), ResearchHistoryDisplayText.decisionReason(decision.reason())));
        text.setId("research-reason-" + project.id()); return text;
    }
    static Text context(GameState state, ResearchProject project, List<Technology> catalog) {
        String message = LocalizationCatalog.text("ui.research_history.general_context");
        var empire = state.empires().stream().filter(value -> project.empireId().equals(value.id())).findFirst().orElse(null);
        String goal = project.decision() == null ? null : project.decision().goalApplicationId();
        if (empire != null && goal != null) {
            var app = catalog.stream().flatMap(technology -> technology.applications().stream()).filter(value -> goal.equals(value.id())).findFirst().orElse(null);
            if (app != null) message = LocalizationCatalog.format("ui.research_history.application_context",
                    TechnologyDisplayNames.application(app.id(), app.name()),
                    ResearchHistoryDisplayText.applicationContext(new EmpireResearchNeeds(state, empire).reason(app)));
        }
        var text = text(message); text.setId("research-context-" + project.id()); return text;
    }
    private static VBox history(GameState state, String empireId, List<Technology> catalog) {
        var rows = new VBox(6); rows.setId("research-history-" + empireId);
        var events = state.researchHistory().stream().filter(event -> event.ownerType()
                == com.spaceconquest.engine.technology.ResearchOwnerType.EMPIRE
                && Objects.equals(empireId, event.empireId())).toList().reversed();
        if (events.isEmpty()) rows.getChildren().add(text(LocalizationCatalog.text("ui.research_history.empty")));
        events.stream().limit(12).forEach(event -> rows.getChildren().add(text(LocalizationCatalog.format(
                "ui.research_history.event", event.turn(), eventKind(event.kind()),
                ResearchFeedback.name(event.targetId(), catalog), actorName(event.decision().actor()),
                ResearchHistoryDisplayText.decisionReason(event.decision().reason()), outcome(event.outcome())))));
        return rows;
    }

    private static String actorName(ResearchDecision.Actor actor) {
        return LocalizationCatalog.text("ui.research_history.actor." + actor.name().toLowerCase(Locale.ROOT));
    }

    private static String eventKind(ResearchEvent.Kind kind) {
        return LocalizationCatalog.text("ui.research_history.kind." + kind.name().toLowerCase(Locale.ROOT));
    }

    private static String outcome(ResearchVarianceResult outcome) {
        if (outcome == null) return "";
        String type = LocalizationCatalog.text("ui.research_history.outcome_type."
                + outcome.outcomeType().toLowerCase(Locale.ROOT));
        return LocalizationCatalog.format("ui.research_history.outcome", type,
                outcome.effectMultiplier() * 100, outcome.costMultiplier() * 100, outcome.complexityShift());
    }
    private static Text text(String message) { var text = new Text(message); text.setFill(Color.LIGHTSKYBLUE); text.setWrappingWidth(740); return text; }
}
