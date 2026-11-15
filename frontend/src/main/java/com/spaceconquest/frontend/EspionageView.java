package com.spaceconquest.frontend;

import com.spaceconquest.engine.espionage.EspionageOperation;
import com.spaceconquest.engine.espionage.PirateBase;
import com.spaceconquest.engine.espionage.SleeperAgent;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * Interactive UI panel displaying imperial sleeper agents, active covert operations
 * and syndicate rogue pirate strongholds.
 */
public class EspionageView {

    private VBox root;
    private VBox content;
    private final Menubar menubar;
    private final List<SleeperAgent> agents = new ArrayList<>();
    private final List<EspionageOperation> operations = new ArrayList<>();
    private final List<PirateBase> pirateBases = new ArrayList<>();
    private List<Corporation> corporations = List.of();
    private List<Empire> empires = List.of();
    private GameState snapshot;

    public EspionageView(Menubar menubar) {
        this.menubar = menubar;
    }

    public void initializeAfterConstruction() {
        build();
    }

    private void build() {
        root = new VBox(15);
        content = new VBox(12);
        ScrollPane scrollPane = new ScrollPane(content);

        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: rgba(14, 22, 45, 0.96); " +
                "-fx-border-color: #8e44ad; -fx-border-width: 2; " +
                "-fx-border-radius: 10; -fx-background-radius: 10;");
        root.setPrefSize(920, 700);

        Text title = new Text(LocalizationCatalog.text("ui.espionage.title"));
        title.setFill(Color.WHITE);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 22));

        Button closeButton = new Button(LocalizationCatalog.text("ui.common.close"));
        closeButton.setStyle("-fx-background-color: #c0392b; -fx-text-fill: white; -fx-font-weight: bold;");
        closeButton.setOnAction(e -> hide());

        HBox header = new HBox(title);
        header.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(title, Priority.ALWAYS);

        javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        header.getChildren().addAll(spacer, closeButton);

        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background: transparent; -fx-background-color: transparent;");
        scrollPane.setPadding(new Insets(10));

        root.getChildren().addAll(header, scrollPane);
        root.setVisible(false);
    }

    public VBox getRoot() {
        return root;
    }

    public void show() {
        renderContent();
        root.setVisible(true);
        root.toFront();
    }

    public void hide() {
        root.setVisible(false);
        if (menubar != null) {
            menubar.closePage();
        }
    }

    public void updateData(GameState state) {
        snapshot = state;
        agents.clear();
        operations.clear();
        pirateBases.clear();
        corporations = state == null ? List.of() : state.corporations();
        empires = state == null ? List.of() : state.empires();
        if (state != null) {
            agents.addAll(state.sleeperAgents());
            operations.addAll(state.espionageOperations());
            pirateBases.addAll(state.pirateBases());
        }

        if (root.isVisible()) {
            renderContent();
        }
    }

    private void renderContent() {
        content.getChildren().clear();

        // 1. Sleeper Agents Section
        content.getChildren().add(createAgentsSection());

        // 2. Covert Operations Section
        content.getChildren().add(createOperationsSection());

        // 3. Pirate Bases Section
        content.getChildren().add(createPirateBasesSection());
    }

    private VBox createAgentsSection() {
        VBox section = new VBox(10);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(25, 40, 70, 0.7); -fx-background-radius: 8; -fx-border-color: #9b59b6; -fx-border-width: 1; -fx-border-radius: 8;");

        Text header = new Text(LocalizationCatalog.text("ui.espionage.agents.title"));
        header.setFill(Color.MEDIUMPURPLE);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        section.getChildren().add(header);

        if (agents.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.espionage.agents.empty"));
            empty.setFill(Color.LIGHTGRAY);
            section.getChildren().add(empty);
        } else {
            for (SleeperAgent agent : agents) {
                VBox aBox = new VBox(4);
                aBox.setPadding(new Insets(6));
                aBox.setStyle("-fx-background-color: rgba(15, 30, 55, 0.6); -fx-background-radius: 6;");

                Text aTitle = new Text(LocalizationCatalog.format("ui.espionage.agent",
                        entityName(agent.targetEntityId()), PeopleDisplayNames.profession(agent.coverProfessionId()),
                        agent.infiltrationLevel(), LocalizationCatalog.text(agent.isCompromised()
                                ? "ui.espionage.agent.compromised" : "ui.espionage.agent.active")));
                aTitle.setFill(agent.isCompromised() ? Color.SALMON : Color.LIGHTGREEN);
                aTitle.setFont(Font.font("Verdana", 11));

                aBox.getChildren().add(aTitle);
                section.getChildren().add(aBox);
            }
        }

        return section;
    }

    private VBox createOperationsSection() {
        VBox section = new VBox(10);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(25, 40, 70, 0.7); -fx-background-radius: 8; -fx-border-color: #e74c3c; -fx-border-width: 1; -fx-border-radius: 8;");

        Text header = new Text(LocalizationCatalog.text("ui.espionage.operations.title"));
        header.setFill(Color.TOMATO);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        section.getChildren().add(header);

        if (operations.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.espionage.operations.empty"));
            empty.setFill(Color.LIGHTGRAY);
            section.getChildren().add(empty);
        } else {
            for (EspionageOperation op : operations) {
                VBox oBox = new VBox(4);
                oBox.setPadding(new Insets(6));
                oBox.setStyle("-fx-background-color: rgba(15, 30, 55, 0.6); -fx-background-radius: 6;");

                Text oTitle = new Text(LocalizationCatalog.format("ui.espionage.operation",
                        operationTypeName(op.operationType()), entityName(op.targetEntityId()),
                        empireName(op.targetEmpireId()), op.progressPercent(),
                        op.successProbability() * 100.0, operationStatus(op)));
                oTitle.setFill(Color.WHITE);
                oTitle.setFont(Font.font("Verdana", 11));

                oBox.getChildren().add(oTitle);
                section.getChildren().add(oBox);
            }
        }

        return section;
    }

    private VBox createPirateBasesSection() {
        VBox section = new VBox(10);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(25, 40, 70, 0.7); -fx-background-radius: 8; -fx-border-color: #e67e22; -fx-border-width: 1; -fx-border-radius: 8;");

        Text header = new Text(LocalizationCatalog.text("ui.espionage.pirate_bases.title"));
        header.setFill(Color.ORANGE);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        section.getChildren().add(header);

        if (pirateBases.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.espionage.pirate_bases.empty"));
            empty.setFill(Color.LIGHTGRAY);
            section.getChildren().add(empty);
        } else {
            for (PirateBase base : pirateBases) {
                VBox bBox = new VBox(4);
                bBox.setPadding(new Insets(6));
                bBox.setStyle("-fx-background-color: rgba(15, 30, 55, 0.6); -fx-background-radius: 6;");

                String actor = base.sponsorCorporationId() == null || base.sponsorCorporationId().isBlank()
                        ? LocalizationCatalog.text("ui.espionage.independent_syndicate")
                        : LocalizationCatalog.format("ui.espionage.corporate_pirate",
                        corporationName(base.sponsorCorporationId()));
                Text bText = new Text(LocalizationCatalog.format("ui.espionage.pirate_base",
                        actor, locationName(base.celestialLocationId()), systemName(base.systemId()),
                        base.illicitCapitalStored(), base.pirateShipCount(), LocalizationCatalog.text(
                                base.isHidden() ? "ui.espionage.pirate_base.hidden"
                                        : "ui.espionage.pirate_base.revealed")));
                bText.setFill(Color.GOLD);
                bText.setFont(Font.font("Verdana", 11));

                bBox.getChildren().add(bText);
                if (base.sponsorCorporationId() != null && !base.sponsorCorporationId().isBlank()) {
                    String targets = base.targetEmpireIds().isEmpty()
                            ? LocalizationCatalog.format("ui.espionage.no_target_nations")
                            : base.targetEmpireIds().stream()
                            .map(this::empireName).collect(java.util.stream.Collectors.joining(", "));
                    Text targetText = new Text(LocalizationCatalog.format("ui.espionage.target_nations", targets));
                    targetText.setFill(Color.LIGHTGOLDENRODYELLOW);
                    targetText.setFont(Font.font("Verdana", 11));
                    bBox.getChildren().add(targetText);
                    if (base.dailyExtortionLimitCredits() > 0.0) {
                        Text limitText = new Text(LocalizationCatalog.format("ui.espionage.daily_piracy_limit",
                                base.dailyExtortionLimitCredits()));
                        limitText.setFill(Color.LIGHTGOLDENRODYELLOW);
                        limitText.setFont(Font.font("Verdana", 11));
                        bBox.getChildren().add(limitText);
                    }
                }
                section.getChildren().add(bBox);
            }
        }

        return section;
    }

    private String corporationName(String corporationId) {
        return corporations.stream().filter(corporation -> corporation.id().equals(corporationId))
                .map(Corporation::name).findFirst()
                .orElse(LocalizationCatalog.text("ui.espionage.unknown_corporation"));
    }

    private String empireName(String empireId) {
        return empires.stream().filter(empire -> empire.id().equals(empireId))
                .map(Empire::name).findFirst().orElse(LocalizationCatalog.text("ui.espionage.unknown_empire"));
    }

    private String entityName(String entityId) {
        if (entityId == null || entityId.isBlank() || snapshot == null)
            return LocalizationCatalog.text("ui.espionage.unknown_target");
        String empire = empires.stream().filter(item -> entityId.equals(item.id())).map(Empire::name).findFirst().orElse(null);
        if (empire != null) return empire;
        String corporation = corporations.stream().filter(item -> entityId.equals(item.id()))
                .map(Corporation::name).findFirst().orElse(null);
        if (corporation != null) return corporation;
        String system = snapshot.solarSystems().stream().filter(item -> entityId.equals(item.id()))
                .map(this::localizedSystemName).findFirst().orElse(null);
        if (system != null) return system;
        String body = snapshot.solarSystems().stream().flatMap(item -> item.planets().stream())
                .filter(item -> entityId.equals(item.id())).map(item -> LocalizationCatalog.textOr(
                        "body." + item.id() + ".name", item.name())).findFirst()
                .orElseGet(() -> snapshot.solarSystems().stream().flatMap(item -> item.planets().stream())
                        .flatMap(item -> item.moons().stream()).filter(item -> entityId.equals(item.id()))
                        .map(item -> LocalizationCatalog.textOr("body." + item.id() + ".name", item.name()))
                        .findFirst().orElse(null));
        if (body != null) return body;
        return snapshot.orbitalStations().stream().filter(item -> entityId.equals(item.id()))
                .map(com.spaceconquest.engine.macrostructure.OrbitalStation::name).findFirst()
                .orElse(LocalizationCatalog.text("ui.espionage.unknown_target"));
    }

    private String locationName(String entityId) {
        if (snapshot == null || entityId == null || entityId.isBlank())
            return LocalizationCatalog.text("ui.espionage.unknown_location");
        return snapshot.solarSystems().stream().flatMap(system -> system.asteroidBelts().stream())
                .filter(belt -> entityId.equals(belt.id())).map(AsteroidBeltDisplayNames::name).findFirst()
                .orElseGet(() -> entityName(entityId));
    }

    private String systemName(String systemId) {
        return snapshot == null || systemId == null || systemId.isBlank()
                ? LocalizationCatalog.text("ui.fleets.unknown_system")
                : snapshot.solarSystems().stream().filter(item -> systemId.equals(item.id()))
                .map(this::localizedSystemName).findFirst().orElse(LocalizationCatalog.text("ui.fleets.unknown_system"));
    }

    private String localizedSystemName(com.spaceconquest.engine.SolarSystem system) {
        return LocalizationCatalog.textOr("system." + system.id() + ".name", system.name());
    }

    private String operationTypeName(String type) {
        if (type == null || type.isBlank()) return LocalizationCatalog.text("ui.espionage.unknown_operation");
        return LocalizationCatalog.textOr("ui.espionage.operation_type." + type.toLowerCase(java.util.Locale.ROOT),
                LocalizationCatalog.text("ui.espionage.unknown_operation"));
    }

    private String operationStatus(EspionageOperation operation) {
        String key = !operation.isCompleted() ? "in_progress"
                : operation.wasDetected() ? "completed_detected" : "completed_covert";
        return LocalizationCatalog.text("ui.espionage.operation_status." + key);
    }
}
