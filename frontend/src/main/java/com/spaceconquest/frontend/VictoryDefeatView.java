package com.spaceconquest.frontend;

import com.spaceconquest.engine.scenario.VictoryConditionChecker;
import com.spaceconquest.engine.GameState;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

/**
 * Interactive UI panel presenting campaign victory or defeat outcomes, winning empire details and summary statistics.
 */
public class VictoryDefeatView {

    private VBox root;
    private final Menubar menubar;
    private Text outcomeTitle;
    private Text winnerText;
    private Text conditionText;
    private Text summaryText;
    private boolean sandboxModeActive = false;

    public VictoryDefeatView(Menubar menubar) {
        this.menubar = menubar;
    }

    public void initializeAfterConstruction() {
        build();
    }

    private void build() {
        root = new VBox(20);
        root.setPadding(new Insets(30));
        root.setAlignment(Pos.CENTER);
        root.setStyle("-fx-background-color: rgba(10, 15, 30, 0.98); " +
                "-fx-border-color: #f1c40f; -fx-border-width: 3; " +
                "-fx-border-radius: 12; -fx-background-radius: 12;");
        root.setPrefSize(750, 520);

        outcomeTitle = new Text(LocalizationCatalog.text("ui.victory.title"));
        outcomeTitle.setFill(Color.GOLD);
        outcomeTitle.setFont(Font.font("Verdana", FontWeight.BOLD, 26));

        VBox card = new VBox(15);
        card.setPadding(new Insets(20));
        card.setStyle("-fx-background-color: rgba(25, 35, 60, 0.7); -fx-background-radius: 8;");

        winnerText = new Text();
        winnerText.setFill(Color.LIGHTGREEN);
        winnerText.setFont(Font.font("Verdana", FontWeight.BOLD, 18));

        conditionText = new Text();
        conditionText.setFill(Color.LIGHTCYAN);
        conditionText.setFont(Font.font("Verdana", FontWeight.BOLD, 14));

        summaryText = new Text();
        summaryText.setFill(Color.WHITE);
        summaryText.setFont(Font.font("Verdana", 13));
        summaryText.setWrappingWidth(650);

        card.getChildren().addAll(winnerText, conditionText, summaryText);

        HBox actions = new HBox(15);
        actions.setAlignment(Pos.CENTER);

        Button continueBtn = new Button(LocalizationCatalog.text("ui.victory.continue_sandbox"));
        continueBtn.setStyle("-fx-background-color: #27ae60; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 13px;");
        continueBtn.setOnAction(e -> {
            sandboxModeActive = true;
            hide();
        });

        Button closeBtn = new Button(LocalizationCatalog.text("ui.victory.close"));
        closeBtn.setStyle("-fx-background-color: #c0392b; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 13px;");
        closeBtn.setOnAction(e -> hide());

        actions.getChildren().addAll(continueBtn, closeBtn);

        root.getChildren().addAll(outcomeTitle, card, actions);
        root.setVisible(false);
    }

    public VBox getRoot() {
        return root;
    }

    public void showVictory(VictoryConditionChecker.VictoryCheckResult result, String playerEmpireId) {
        showVictory(result, playerEmpireId, null);
    }

    public void showVictory(VictoryConditionChecker.VictoryCheckResult result, String playerEmpireId, GameState state) {
        if (sandboxModeActive || result == null) return;

        boolean isPlayerWin = playerEmpireId != null && playerEmpireId.equalsIgnoreCase(result.winningEmpireId());
        outcomeTitle.setText(LocalizationCatalog.text(isPlayerWin ? "ui.victory.player_title" : "ui.victory.other_title"));
        outcomeTitle.setFill(isPlayerWin ? Color.GOLD : Color.SALMON);

        String winner = state == null ? LocalizationCatalog.text("ui.victory.unknown_empire")
                : EmpireDisplayNames.name(state, result.winningEmpireId());
        String conditionKey = "ui.victory.condition." + result.victoryConditionType().toLowerCase(java.util.Locale.ROOT);
        conditionText.setText(LocalizationCatalog.format("ui.victory.condition_met", LocalizationCatalog.text(conditionKey)));
        winnerText.setText(LocalizationCatalog.format("ui.victory.winner", winner));
        summaryText.setText(result.summary());

        root.setVisible(true);
        root.toFront();
    }

    public void hide() {
        root.setVisible(false);
        if (menubar != null) {
            menubar.closePage();
        }
    }

    public boolean isSandboxModeActive() {
        return sandboxModeActive;
    }
}
