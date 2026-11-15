package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.FleetEngagementRecord;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;

import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static com.almasb.fxgl.dsl.FXGL.*;

/**
 * Builds and manages the on-screen HUD: zoom controls, the goto search box and
 * the info panel for the currently focused celestial body.
 */
public class GameHud {
    private final CameraController camera;
    private final GalaxyRegistry registry;
    private final Menubar menubar;

    private Label infoLabel;
    private VBox infoPanel;
    private Label combatTitle;
    private Label combatParticipants;
    private Label combatLocation;
    private VBox combatNotice;
    private VBox combatBattleChoices;

    public GameHud(CameraController camera, GalaxyRegistry registry) {
        this.camera = camera;
        this.registry = registry;
        this.menubar = new Menubar();
    }

    public Menubar getMenubar() {
        return menubar;
    }

    public void build(Main main) {
        menubar.build(main);
        addZoomControls();
        addSearchControls();
        addInfoPanel();
        addCombatNotice();
        camera.setInfoUpdater(this::updateInfoPanel);
        camera.updateZoom();
    }

    public void showCombatFocus(FleetEngagementRecord encounter, GameState state) {
        showCombatFocus(encounter, state, List.of(), ignored -> {});
    }

    public void showCombatFocus(FleetEngagementRecord encounter, GameState state,
                                List<FleetEngagementRecord> activeEncounters,
                                Consumer<FleetEngagementRecord> onSelect) {
        if (encounter == null || combatNotice == null) return;
        String systemName = state == null ? LocalizationCatalog.text("ui.combat.unknown_system") : state.solarSystems().stream()
                .filter(system -> system.id().equals(encounter.systemId())).map(com.spaceconquest.engine.SolarSystem::name)
                .findFirst().orElse(LocalizationCatalog.text("ui.combat.unknown_system"));
        String titleKey = "DRAW".equalsIgnoreCase(encounter.winnerEmpireId())
                ? "ui.combat.encounter_at" : "ui.combat.result_at";
        combatTitle.setText(LocalizationCatalog.format(titleKey, systemName));
        combatParticipants.setText(participantName(encounter, encounter.attackerFleetId(), state)
                + LocalizationCatalog.text("ui.combat.participant_separator")
                + participantName(encounter, encounter.defenderFleetId(), state));
        combatLocation.setText(locationName(encounter, state));
        updateCombatBattleChoices(encounter, state, activeEncounters, onSelect);
        combatNotice.setVisible(true);
    }

    public void clearCombatFocus() {
        if (combatNotice != null) combatNotice.setVisible(false);
    }

    private void addCombatNotice() {
        double scale = ScreenSettingsManager.getInstance().getUiScale();
        combatTitle = new Label();
        combatTitle.setTextFill(Color.WHITE);
        combatTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 15px;");
        Button close = new Button("×");
        close.setAccessibleText(LocalizationCatalog.text("ui.common.close"));
        close.setStyle("-fx-background-color: transparent; -fx-text-fill: white; -fx-font-weight: bold;");
        close.setOnAction(event -> clearCombatFocus());
        HBox heading = new HBox(combatTitle, close);
        HBox.setHgrow(combatTitle, javafx.scene.layout.Priority.ALWAYS);
        combatParticipants = new Label();
        combatParticipants.setTextFill(Color.WHITE);
        combatParticipants.setWrapText(true);
        combatLocation = new Label();
        combatLocation.setTextFill(Color.LIGHTCYAN);
        combatBattleChoices = new VBox(3);
        combatNotice = new VBox(4, heading, combatParticipants, combatLocation, combatBattleChoices);
        combatNotice.setPadding(new javafx.geometry.Insets(10));
        combatNotice.setMinWidth(300);
        combatNotice.setMaxWidth(420);
        combatNotice.setStyle("-fx-background-color: rgba(74, 18, 24, 0.96); -fx-border-color: #ff6262;"
                + " -fx-border-width: 2; -fx-border-radius: 5; -fx-background-radius: 5;");
        combatNotice.setVisible(false);
        combatNotice.getTransforms().setAll(new javafx.scene.transform.Scale(scale, scale, 0, 0));
        combatNotice.setTranslateX(50 * scale);
        combatNotice.setTranslateY(170 * scale);
        Menubar.setupOverlayEventInterception(combatNotice);
        addUINode(combatNotice);
    }

    private void updateCombatBattleChoices(FleetEngagementRecord focused, GameState state,
                                           List<FleetEngagementRecord> activeEncounters,
                                           Consumer<FleetEngagementRecord> onSelect) {
        combatBattleChoices.getChildren().clear();
        if (!shouldShowCombatBattleChoices(focused, activeEncounters)) {
            combatBattleChoices.setVisible(false);
            combatBattleChoices.setManaged(false);
            return;
        }
        combatBattleChoices.setVisible(true);
        combatBattleChoices.setManaged(true);
        combatBattleChoices.getChildren().add(new Label(LocalizationCatalog.text("ui.combat.active_battles")));
        VBox rows = new VBox(2);
        for (FleetEngagementRecord encounter : activeEncounters) {
            Button choice = new Button(activeBattleLabel(encounter, state));
            choice.setMaxWidth(Double.MAX_VALUE);
            choice.setWrapText(true);
            choice.setOnAction(event -> onSelect.accept(encounter));
            if (sameEncounter(focused, encounter)) choice.setDefaultButton(true);
            rows.getChildren().add(choice);
        }
        ScrollPane list = new ScrollPane(rows);
        list.setFitToWidth(true);
        list.setPrefViewportHeight(112);
        list.setMaxHeight(128);
        list.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        combatBattleChoices.getChildren().add(list);
    }

    static boolean shouldShowCombatBattleChoices(FleetEngagementRecord focused,
                                                  List<FleetEngagementRecord> activeEncounters) {
        if (activeEncounters == null || activeEncounters.isEmpty()) return false;
        return activeEncounters.size() > 1
                || activeEncounters.stream().noneMatch(encounter -> sameEncounter(focused, encounter));
    }

    private String activeBattleLabel(FleetEngagementRecord encounter, GameState state) {
        String systemName = state == null ? LocalizationCatalog.text("ui.combat.unknown_system") : state.solarSystems().stream()
                .filter(system -> system.id().equals(encounter.systemId())).map(com.spaceconquest.engine.SolarSystem::name)
                .findFirst().orElse(LocalizationCatalog.text("ui.combat.unknown_system"));
        return LocalizationCatalog.format("ui.combat.battle_choice", systemName,
                participantName(encounter, encounter.attackerFleetId(), state),
                participantName(encounter, encounter.defenderFleetId(), state));
    }

    private static boolean sameEncounter(FleetEngagementRecord first, FleetEngagementRecord second) {
        if (first == null || second == null) return false;
        return first.attackerFleetId().equals(second.attackerFleetId())
                && first.defenderFleetId().equals(second.defenderFleetId())
                || first.attackerFleetId().equals(second.defenderFleetId())
                && first.defenderFleetId().equals(second.attackerFleetId());
    }

    private String participantName(FleetEngagementRecord encounter, String participantId, GameState state) {
        String empireId = encounter.attackerFleetId().equals(participantId)
                ? encounter.attackerEmpireId() : encounter.defenderEmpireId();
        return CombatParticipantName.resolve(participantId, encounter.siteKind(), empireId, state);
    }

    private String locationName(FleetEngagementRecord encounter, GameState state) {
        if ("SURFACE_BATTERY".equals(encounter.siteKind()) && state != null) {
            return LocalizationCatalog.format("ui.combat.planetary_defense_at", bodyName(state, encounter.siteEntityId()));
        }
        if ("DOCKED".equals(encounter.siteKind()) && state != null) {
            return state.orbitalStations().stream().filter(station -> station.id().equals(encounter.siteEntityId()))
                    .map(com.spaceconquest.engine.macrostructure.OrbitalStation::name)
                    .map(name -> LocalizationCatalog.format("ui.combat.at_station", name))
                    .findFirst().orElse(LocalizationCatalog.text("ui.combat.unknown_site"));
        }
        return LocalizationCatalog.text("ui.combat.unknown_site");
    }

    private String bodyName(GameState state, String bodyId) {
        String planetName = state.solarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.id().equals(bodyId)).map(com.spaceconquest.engine.Planet::name)
                .findFirst().orElse(null);
        if (planetName != null) return planetName;
        return state.solarSystems().stream().flatMap(system -> system.planets().stream())
                .flatMap(planet -> planet.moons().stream())
                .filter(moon -> moon.id().equals(bodyId)).map(com.spaceconquest.engine.Moon::name)
                .findFirst().orElse(LocalizationCatalog.text("ui.combat.unknown_location"));
    }

    private void addZoomControls() {
        double scale = ScreenSettingsManager.getInstance().getUiScale();
        Button btnPlus = new Button("+");
        btnPlus.setAccessibleText(LocalizationCatalog.text("ui.map.zoom_in"));
        btnPlus.setStyle("-fx-cursor: hand;");
        btnPlus.setCursor(javafx.scene.Cursor.HAND);
        btnPlus.setOnAction(e -> camera.zoomIn());

        Button btnMinus = new Button("-");
        btnMinus.setAccessibleText(LocalizationCatalog.text("ui.map.zoom_out"));
        btnMinus.setStyle("-fx-cursor: hand;");
        btnMinus.setCursor(javafx.scene.Cursor.HAND);
        btnMinus.setOnAction(e -> camera.zoomOut());

        Text zoomLabel = getUIFactoryService().newText(LocalizationCatalog.text("ui.hud.zoom") + " ", Color.WHITE, 18.0);
        Text zoomValue = getUIFactoryService().newText("", Color.WHITE, 18.0);
        zoomValue.textProperty().bind(getip("zoomLevel").asString());

        HBox zoomControls = new HBox(10, zoomLabel, zoomValue, btnPlus, btnMinus);
        zoomControls.setAlignment(Pos.CENTER);
        zoomControls.getTransforms().setAll(new javafx.scene.transform.Scale(scale, scale, 0, 0));
        zoomControls.setTranslateX(50 * scale);
        zoomControls.setTranslateY(110 * scale);
        Menubar.setupOverlayEventInterception(zoomControls);
        if (zoomControls.getParent() == null) {
            addUINode(zoomControls);
        }
    }

    private void addSearchControls() {
        double scale = ScreenSettingsManager.getInstance().getUiScale();
        TextField searchField = new TextField();
        searchField.setPromptText(LocalizationCatalog.text("ui.hud.goto_prompt"));
        searchField.setPrefWidth(200);

        ListView<String> suggestions = new ListView<>();
        suggestions.setPrefSize(200, 150);
        suggestions.setStyle("-fx-cursor: hand;");
        suggestions.setCursor(javafx.scene.Cursor.HAND);
        suggestions.setVisible(false);

        searchField.textProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal.isEmpty()) {
                suggestions.setVisible(false);
            } else {
                List<String> matches = registry.names().stream()
                        .filter(name -> name.startsWith(newVal.toLowerCase()))
                        .sorted()
                        .map(name -> name + " (" + registry.getType(name) + ")")
                        .collect(Collectors.toList());

                if (matches.isEmpty()) {
                    suggestions.setVisible(false);
                } else {
                    suggestions.getItems().setAll(matches);
                    suggestions.setVisible(true);
                }
            }
        });

        suggestions.setOnMouseClicked(e -> {
            String selected = suggestions.getSelectionModel().getSelectedItem();
            if (selected != null) {
                // Strip the trailing " (type)" indicator to recover the entity name.
                int idx = selected.lastIndexOf(" (");
                String name = idx >= 0 ? selected.substring(0, idx) : selected;
                camera.gotoEntity(name);
                searchField.clear();
                suggestions.setVisible(false);
            }
        });

        VBox searchControls = new VBox(0, searchField, suggestions);
        searchControls.getTransforms().setAll(new javafx.scene.transform.Scale(scale, scale, 0, 0));
        searchControls.setTranslateX(getAppWidth() - (250 * scale));
        searchControls.setTranslateY(110 * scale);
        Menubar.setupOverlayEventInterception(searchControls);
        if (searchControls.getParent() == null) {
            addUINode(searchControls);
        }
    }

    private void addInfoPanel() {
        double scale = ScreenSettingsManager.getInstance().getUiScale();
        Button btnClose = new Button("X");
        btnClose.setAccessibleText(LocalizationCatalog.text("ui.common.close"));
        btnClose.setStyle("-fx-background-color: transparent; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnClose.setCursor(javafx.scene.Cursor.HAND);
        btnClose.setOnAction(e -> infoPanel.setVisible(false));

        Text infoTitle = getUIFactoryService().newText(LocalizationCatalog.text("ui.hud.info"), Color.WHITE, 16.0);
        
        HBox header = new HBox(10, infoTitle, btnClose);
        header.setAlignment(Pos.CENTER_LEFT);
        // Push the close button to the right
        header.setPrefWidth(220);
        btnClose.setTranslateX(150);

        infoLabel = new Label();
        infoLabel.setTextFill(Color.WHITE);
        infoLabel.setWrapText(true);
        infoLabel.setPrefWidth(220);

        infoPanel = new VBox(5, header, infoLabel);
        infoPanel.setPrefSize(230, 250);
        infoPanel.getTransforms().setAll(new javafx.scene.transform.Scale(scale, scale, 0, 0));
        infoPanel.setTranslateX(getAppWidth() - (250 * scale));
        infoPanel.setTranslateY(230 * scale);
        infoPanel.setVisible(false);
        infoPanel.setStyle("-fx-background-color: rgba(50, 50, 100, 0.7); -fx-padding: 10; -fx-background-radius: 5;");
        Menubar.setupOverlayEventInterception(infoPanel);

        if (infoPanel.getParent() == null) {
            addUINode(infoPanel);
        }
    }

    private void updateInfoPanel(String info) {
        if (infoPanel == null || infoLabel == null) {
            return;
        }
        if (info == null || info.isEmpty()) {
            infoPanel.setVisible(false);
            infoLabel.setText("");
        } else {
            infoLabel.setText(info);
            infoPanel.setVisible(true);
        }
    }
}
