package com.spaceconquest.frontend;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

import static com.almasb.fxgl.dsl.FXGL.*;

/**
 * A UI component that visualizes the game menu (Save, Load, Settings, Exit).
 */
public class GameMenuView {

    private VBox root;
    private Button quickSaveButton;
    private final Menubar menubar;

    public GameMenuView(Menubar menubar) {
        this.menubar = menubar;
    }

    public void initializeAfterConstruction() {
        build();
    }

    private void build() {
        root = new VBox(20);
        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: rgba(12, 20, 42, 0.95); " +
                      "-fx-border-color: #78aaff; -fx-border-width: 2; " +
                      "-fx-border-radius: 10; -fx-background-radius: 10;");
        root.setPrefSize(400, 560);
        root.setAlignment(Pos.TOP_CENTER);

        Text title = new Text(LocalizationCatalog.text("ui.game_menu.title"));
        title.setFill(Color.WHITE);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 24));

        Button closeButton = new Button("X");
        closeButton.setAccessibleText(LocalizationCatalog.text("ui.common.close"));
        closeButton.setStyle("-fx-background-color: transparent; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 16px; -fx-cursor: hand;");
        closeButton.setCursor(javafx.scene.Cursor.HAND);
        closeButton.setOnAction(e -> hide());

        HBox header = new HBox(title);
        header.setAlignment(Pos.CENTER);
        HBox.setHgrow(title, Priority.ALWAYS);
        
        javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        
        HBox headerContainer = new HBox(spacer, title, new HBox(spacer, closeButton));
        headerContainer.setAlignment(Pos.CENTER);
        headerContainer.setPrefWidth(360);

        VBox buttonsBox = new VBox(15);
        buttonsBox.setAlignment(Pos.CENTER);
        buttonsBox.setPadding(new Insets(20));

        Button btnNewGame = createMenuButton("ui.game_menu.new_game");
        btnNewGame.setOnAction(e -> {
            hide();
            menubar.startNewGameSetup();
        });

        Button btnSave = createMenuButton("ui.game_menu.quick_save");
        quickSaveButton = btnSave;
        btnSave.setOnAction(e -> {
            if (menubar.getMainApp() != null) {
                menubar.getMainApp().quickSave();
            }
            hide();
        });

        Button btnCampaign = createMenuButton("ui.game_menu.load_game");
        btnCampaign.setOnAction(e -> {
            hide();
            if (menubar.getCampaignManagerView() != null) {
                menubar.getCampaignManagerView().show();
            }
        });

        Button btnAudioSettings = createMenuButton("ui.game_menu.audio_settings");
        btnAudioSettings.setOnAction(e -> {
            hide();
            if (menubar.getAudioSettingsView() != null) {
                menubar.getAudioSettingsView().show();
            }
        });

        Button btnScreenSettings = createMenuButton("ui.game_menu.screen_settings");
        btnScreenSettings.setOnAction(e -> {
            hide();
            if (menubar.getScreenSettingsView() != null) {
                menubar.getScreenSettingsView().show();
            }
        });

        Button btnExit = createMenuButton("ui.game_menu.exit_to_desktop");
        btnExit.setStyle("-fx-background-color: #c0392b; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 18px; -fx-cursor: hand;");
        btnExit.setCursor(javafx.scene.Cursor.HAND);
        btnExit.setOnMouseEntered(e -> btnExit.setStyle("-fx-background-color: #e74c3c; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 18px; -fx-cursor: hand;"));
        btnExit.setOnMouseExited(e -> btnExit.setStyle("-fx-background-color: #c0392b; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 18px; -fx-cursor: hand;"));
        btnExit.setOnAction(e -> getGameController().exit());

        buttonsBox.getChildren().addAll(btnNewGame, btnSave, btnCampaign, btnAudioSettings, btnScreenSettings, btnExit);

        root.getChildren().addAll(headerContainer, buttonsBox);
        root.setVisible(false);
    }

    private Button createMenuButton(String fieldId) {
        Button btn = new Button(LocalizationCatalog.text(fieldId));
        btn.setPrefWidth(300);
        btn.setPrefHeight(50);
        btn.setCursor(javafx.scene.Cursor.HAND);
        btn.setStyle("-fx-background-color: #34495e; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 18px; -fx-cursor: hand;");
        
        btn.setOnMouseEntered(e -> btn.setStyle("-fx-background-color: #4e6a85; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 18px; -fx-cursor: hand;"));
        btn.setOnMouseExited(e -> btn.setStyle("-fx-background-color: #34495e; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 18px; -fx-cursor: hand;"));
        
        return btn;
    }

    public VBox getRoot() {
        return root;
    }

    public void show() {
        quickSaveButton.setDisable(menubar.getMainApp() == null
                || !menubar.getMainApp().hasActiveCampaign());
        root.setVisible(true);
        root.toFront();
        menubar.openPage();
    }

    public void hide() {
        root.setVisible(false);
        menubar.closePage();
    }
}
