package com.spaceconquest.frontend;

import com.spaceconquest.frontend.empire.Tab;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Interactive UI panel providing a guided tutorial campaign onboarding player rulers
 * through science, planetary industry, spaceship engineering and interstellar diplomacy.
 */
public class TutorialOnboardingView {

    public enum Tab {
        TUTORIAL("ui.tutorial.tab");

        private final String displayName;

        Tab(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return LocalizationCatalog.text(displayName);
        }
    }

    public record TutorialMission(
            int stepNumber,
            String title,
            String description,
            String hint,
            boolean isCompleted
    ) {}

    private VBox root;
    private VBox tabContentContainer;
    private final Map<Tab, Button> tabButtons = new HashMap<>();
    private final Menubar menubar;
    private Tab currentTab = Tab.TUTORIAL;
    private final List<TutorialMission> missions = new ArrayList<>();

    public TutorialOnboardingView(Menubar menubar) {
        this.menubar = menubar;
        initDefaultMissions();
    }

    public Tab getCurrentTab() {
        return currentTab;
    }

    public void selectTab(Tab tab) {
        if (tab != null) {
            this.currentTab = tab;
            updateTabButtonStyles();
            renderCurrentTab();
        }
    }

    private void initDefaultMissions() {
        missions.clear();
        missions.add(new TutorialMission(
                1, LocalizationCatalog.text("ui.tutorial.mission.1.title"),
                LocalizationCatalog.text("ui.tutorial.mission.1.description"),
                LocalizationCatalog.text("ui.tutorial.mission.1.hint"),
                false
        ));
        missions.add(new TutorialMission(
                2, LocalizationCatalog.text("ui.tutorial.mission.2.title"),
                LocalizationCatalog.text("ui.tutorial.mission.2.description"),
                LocalizationCatalog.text("ui.tutorial.mission.2.hint"),
                false
        ));
        missions.add(new TutorialMission(
                3, LocalizationCatalog.text("ui.tutorial.mission.3.title"),
                LocalizationCatalog.text("ui.tutorial.mission.3.description"),
                LocalizationCatalog.text("ui.tutorial.mission.3.hint"),
                false
        ));
        missions.add(new TutorialMission(
                4, LocalizationCatalog.text("ui.tutorial.mission.4.title"),
                LocalizationCatalog.text("ui.tutorial.mission.4.description"),
                LocalizationCatalog.text("ui.tutorial.mission.4.hint"),
                false
        ));
    }

    public void initializeAfterConstruction() {
        build();
    }

    private void build() {
        root = new VBox(12);
        root.setPadding(new Insets(16));
        root.setStyle("-fx-background-color: rgba(14, 25, 45, 0.96); " +
                "-fx-border-color: #00cec9; -fx-border-width: 2; " +
                "-fx-border-radius: 10; -fx-background-radius: 10;");
        root.setPrefSize(980, 720);

        Text title = new Text(LocalizationCatalog.text("ui.tutorial.title"));
        title.setFill(Color.WHITE);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 20));

        Button closeButton = new Button(LocalizationCatalog.text("ui.common.close"));
        closeButton.setStyle("-fx-background-color: #c0392b; -fx-text-fill: white; -fx-font-weight: bold;");
        closeButton.setCursor(javafx.scene.Cursor.HAND);
        closeButton.setOnAction(e -> hide());

        HBox topBar = new HBox(12);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.getChildren().add(title);

        HBox tabHeaderBar = new HBox(8);
        tabHeaderBar.setAlignment(Pos.CENTER_LEFT);

        for (Tab tab : Tab.values()) {
            Button tabBtn = new Button(tab.getDisplayName());
            tabBtn.setPrefHeight(34);
            tabBtn.setCursor(javafx.scene.Cursor.HAND);
            tabBtn.setOnAction(e -> selectTab(tab));
            tabButtons.put(tab, tabBtn);
            tabHeaderBar.getChildren().add(tabBtn);
        }

        updateTabButtonStyles();

        javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        topBar.getChildren().addAll(tabHeaderBar, spacer, closeButton);

        tabContentContainer = new VBox(8);
        VBox.setVgrow(tabContentContainer, Priority.ALWAYS);

        root.getChildren().addAll(topBar, tabContentContainer);
        root.setVisible(false);
    }

    private void updateTabButtonStyles() {
        for (Map.Entry<Tab, Button> entry : tabButtons.entrySet()) {
            Button btn = entry.getValue();
            boolean active = entry.getKey() == currentTab;
            if (active) {
                btn.setStyle("-fx-background-color: #00cec9; -fx-text-fill: black; -fx-font-weight: bold; " +
                        "-fx-font-family: 'Verdana'; -fx-font-size: 12px; -fx-background-radius: 6; -fx-padding: 6 14 6 14;");
            } else {
                btn.setStyle("-fx-background-color: rgba(30, 45, 75, 0.8); -fx-text-fill: #dfe6e9; -fx-font-weight: bold; " +
                        "-fx-font-family: 'Verdana'; -fx-font-size: 12px; -fx-background-radius: 6; -fx-padding: 6 14 6 14; " +
                        "-fx-border-color: #00cec9; -fx-border-width: 1; -fx-border-radius: 6;");
            }
        }
    }

    public VBox getRoot() {
        return root;
    }

    public void show() {
        show(currentTab);
    }

    public void show(Tab tab) {
        if (tab != null) {
            this.currentTab = tab;
            updateTabButtonStyles();
        }
        renderCurrentTab();
        root.setVisible(true);
        root.toFront();
    }

    public void hide() {
        root.setVisible(false);
        if (menubar != null) {
            menubar.closePage();
        }
    }

    public void markMissionCompleted(int stepNumber) {
        for (int i = 0; i < missions.size(); i++) {
            TutorialMission m = missions.get(i);
            if (m.stepNumber() == stepNumber) {
                missions.set(i, new TutorialMission(m.stepNumber(), m.title(), m.description(), m.hint(), true));
            }
        }
        if (root.isVisible() && currentTab == Tab.TUTORIAL) {
            renderCurrentTab();
        }
    }

    private void renderCurrentTab() {
        if (tabContentContainer == null) return;
        tabContentContainer.getChildren().clear();

        if (currentTab == Tab.TUTORIAL) {
            tabContentContainer.getChildren().add(buildTutorialMissionsContent());
        }
    }

    private VBox buildTutorialMissionsContent() {
        VBox content = new VBox(10);
        content.setPadding(new Insets(4));
        VBox.setVgrow(content, Priority.ALWAYS);

        ScrollPane scrollPane = new ScrollPane(content);
        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background: transparent; -fx-background-color: transparent;");
        scrollPane.setPadding(new Insets(6));
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        Text welcome = new Text(LocalizationCatalog.text("ui.tutorial.welcome"));
        welcome.setFill(Color.LIGHTCYAN);
        welcome.setFont(Font.font("Verdana", 13));
        content.getChildren().add(welcome);

        for (TutorialMission mission : missions) {
            VBox card = new VBox(6);
            card.setPadding(new Insets(10));
            card.setStyle("-fx-background-color: rgba(20, 35, 60, 0.7); -fx-background-radius: 8; -fx-border-color: " +
                    (mission.isCompleted() ? "#2ecc71" : "#00cec9") + "; -fx-border-width: 1; -fx-border-radius: 8;");

            HBox cardHeader = new HBox(10);
            cardHeader.setAlignment(Pos.CENTER_LEFT);

            CheckBox checkBox = new CheckBox();
            checkBox.setSelected(mission.isCompleted());
            checkBox.setCursor(javafx.scene.Cursor.HAND);
            checkBox.setOnAction(e -> {
                int idx = mission.stepNumber() - 1;
                if (idx >= 0 && idx < missions.size()) {
                    missions.set(idx, new TutorialMission(mission.stepNumber(), mission.title(), mission.description(), mission.hint(), checkBox.isSelected()));
                }
            });

            Text missionTitle = new Text(LocalizationCatalog.format("ui.tutorial.mission_status",
                    mission.stepNumber(), mission.title(), LocalizationCatalog.text(mission.isCompleted()
                            ? "ui.tutorial.completed" : "ui.tutorial.in_progress")));
            missionTitle.setFill(mission.isCompleted() ? Color.LIGHTGREEN : Color.AQUA);
            missionTitle.setFont(Font.font("Verdana", FontWeight.BOLD, 14));

            cardHeader.getChildren().addAll(checkBox, missionTitle);

            Text desc = new Text(mission.description());
            desc.setFill(Color.WHITE);
            desc.setFont(Font.font("Verdana", 12));
            desc.setWrappingWidth(740);

            Text hint = new Text(mission.hint());
            hint.setFill(Color.GOLD);
            hint.setFont(Font.font("Verdana", 11));

            card.getChildren().addAll(cardHeader, desc, hint);
            content.getChildren().add(card);
        }

        VBox container = new VBox(scrollPane);
        VBox.setVgrow(container, Priority.ALWAYS);
        return container;
    }

}
