package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameStartScenario;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;

/**
 * Dialogue for starting a new game and selecting starting conditions.
 */
public class GameStartDialog extends Dialog<GameStartDialog.GameStartResult> {

    public record GameStartResult(int numSolarSystems, GameStartScenario scenario) {}

    private final GameStartScenario defaultScenario;
    private final int defaultSystems;

    public GameStartDialog(GameStartScenario defaultScenario, int defaultSystems) {
        this.defaultScenario = defaultScenario;
        this.defaultSystems = defaultSystems;
    }

    public void initializeAfterConstruction() {
        setTitle(LocalizationCatalog.text("ui.game_start.title"));
        setHeaderText(LocalizationCatalog.text("ui.game_start.header"));

        ButtonType startButtonType = new ButtonType(LocalizationCatalog.text("ui.game_start.start"),
                ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelButtonType = new ButtonType(LocalizationCatalog.text("ui.common.cancel"),
                ButtonBar.ButtonData.CANCEL_CLOSE);
        getDialogPane().getButtonTypes().addAll(startButtonType, cancelButtonType);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(14);
        grid.setPadding(new Insets(20, 20, 10, 20));

        TextField systemsField = new TextField(String.valueOf(defaultSystems > 0 ? defaultSystems : 10));

        ComboBox<GameStartScenario> scenarioBox = new ComboBox<>();
        scenarioBox.getItems().addAll(GameStartScenario.values());
        scenarioBox.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(GameStartScenario item) {
                return item == null ? "" : LocalizationCatalog.format("ui.campaign.scenario",
                        item.startTime().getYear(), LocalizationCatalog.text("scenario." + item.name() + ".name"));
            }
            @Override public GameStartScenario fromString(String value) { return null; }
        });
        scenarioBox.setValue(defaultScenario != null ? defaultScenario : GameStartScenario.PRE_SPACE_FLIGHT);
        scenarioBox.setPrefWidth(350);

        scenarioBox.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(GameStartScenario item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : LocalizationCatalog.format("ui.campaign.scenario",
                        item.startTime().getYear(), LocalizationCatalog.text("scenario." + item.name() + ".name")));
            }
        });
        scenarioBox.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(GameStartScenario item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : LocalizationCatalog.format("ui.campaign.scenario",
                        item.startTime().getYear(), LocalizationCatalog.text("scenario." + item.name() + ".name")));
            }
        });

        Label descriptionLabel = new Label(scenarioDescription(scenarioBox.getValue()));
        descriptionLabel.setWrapText(true);
        descriptionLabel.setMaxWidth(350);
        descriptionLabel.setStyle("-fx-text-fill: #555555; -fx-font-style: italic;");

        scenarioBox.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                descriptionLabel.setText(scenarioDescription(newVal));
            }
        });

        grid.add(new Label(LocalizationCatalog.text("ui.game_start.star_count")), 0, 0);
        grid.add(systemsField, 1, 0);
        grid.add(new Label(LocalizationCatalog.text("ui.campaign.setup.scenario")), 0, 1);
        grid.add(scenarioBox, 1, 1);
        grid.add(new Label(LocalizationCatalog.text("ui.game_start.details")), 0, 2);
        grid.add(descriptionLabel, 1, 2);

        getDialogPane().setContent(grid);

        setResultConverter(dialogButton -> {
            if (dialogButton == startButtonType) {
                int systems;
                try {
                    systems = Integer.parseInt(systemsField.getText().trim());
                    if (systems <= 0) systems = 10;
                } catch (NumberFormatException e) {
                    systems = 10;
                }
                return new GameStartResult(systems, scenarioBox.getValue());
            }
            return null;
        });
    }

    private static String scenarioDescription(GameStartScenario scenario) {
        return scenario == null ? "" : LocalizationCatalog.text("scenario." + scenario.name() + ".description");
    }
}
