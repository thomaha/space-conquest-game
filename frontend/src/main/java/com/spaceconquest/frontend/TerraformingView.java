package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.StartTerraformingProjectCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.terraforming.AtmosphericComposition;
import com.spaceconquest.engine.terraforming.GeoengineeringProject;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Interactive UI panel for planetary atmospheric engineering, greenhouse control, geoengineering dispatch and terraforming projects.
 */
public class TerraformingView {

    private VBox root;
    private VBox content;
    private Label feedbackLabel;
    private final Menubar menubar;
    private HumanController humanController;
    private String playerEmpireId = "terran_confederation";
    private GameState snapshot;
    private String selectedPlanetId;
    private final List<AtmosphericComposition> atmospheres = new ArrayList<>();
    private final List<GeoengineeringProject> projects = new ArrayList<>();

    public TerraformingView(Menubar menubar) {
        this.menubar = menubar;
    }

    public void setHumanController(HumanController controller) {
        this.humanController = controller;
    }

    public void setPlayerEmpireId(String empireId) {
        if (empireId != null && !empireId.isEmpty()) {
            this.playerEmpireId = empireId;
        }
    }

    public void initializeAfterConstruction() {
        build();
    }

    private void build() {
        root = new VBox(15);
        content = new VBox(12);
        ScrollPane scrollPane = new ScrollPane(content);

        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: rgba(12, 25, 40, 0.96); " +
                "-fx-border-color: #27ae60; -fx-border-width: 2; " +
                "-fx-border-radius: 10; -fx-background-radius: 10;");
        root.setPrefSize(920, 700);

        Text title = new Text(LocalizationCatalog.text("ui.terraforming.title"));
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

        feedbackLabel = new Label(LocalizationCatalog.text("ui.terraforming.ready"));
        feedbackLabel.setTextFill(Color.LIGHTCYAN);
        feedbackLabel.setFont(Font.font("Verdana", 11));

        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background: transparent; -fx-background-color: transparent;");
        scrollPane.setPadding(new Insets(10));

        root.getChildren().addAll(header, feedbackLabel, scrollPane);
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

    public void showForPlanet(GameState state, String planetId) {
        if (planetId == null || planetId.isBlank()) return;
        selectedPlanetId = planetId;
        updateData(state);
        renderContent();
        root.setVisible(true);
        root.toFront();
        if (menubar != null) menubar.openPage();
    }

    public void hide() {
        root.setVisible(false);
        if (menubar != null) {
            menubar.closePage();
        }
    }

    public void updateData(List<AtmosphericComposition> newAtmos, List<GeoengineeringProject> newProjects) {
        atmospheres.clear();
        if (newAtmos != null) atmospheres.addAll(newAtmos);

        projects.clear();
        if (newProjects != null) projects.addAll(newProjects);

        if (root.isVisible()) {
            renderContent();
        }
    }

    public void updateData(GameState state) {
        if (state == null) return;
        snapshot = state;
        updateData(state.atmosphericCompositions(), state.terraformingProjects());
    }

    private void renderContent() {
        content.getChildren().clear();

        // 1. Commission Geoengineering Project Workbench
        content.getChildren().add(createTerraformingWorkbench());

        // 2. Planetary Atmospheres Section
        content.getChildren().add(createAtmospheresSection());

        // 3. Active Geoengineering Projects Section
        content.getChildren().add(createProjectsSection());
    }

    private VBox createTerraformingWorkbench() {
        VBox section = new VBox(10);
        section.setPadding(new Insets(12));
        section.setStyle("-fx-background-color: rgba(20, 45, 35, 0.75); -fx-background-radius: 8; -fx-border-color: #27ae60; -fx-border-width: 1; -fx-border-radius: 8;");

        Text title = new Text(LocalizationCatalog.text("ui.terraforming.commission_title"));
        title.setFill(Color.LIGHTGREEN);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 15));

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(8);

        Label planetLbl = new Label(LocalizationCatalog.text("ui.terraforming.target_world"));
        planetLbl.setTextFill(Color.LIGHTCYAN);
        Label planetName = new Label(selectedPlanetId == null ? LocalizationCatalog.text("ui.terraforming.select_planet")
                : FleetDisplayNames.body(snapshot, selectedPlanetId));
        planetName.setId("terraforming-target-name");
        planetName.setTextFill(Color.WHITE);

        Label typeLbl = new Label(LocalizationCatalog.text("ui.terraforming.project_type_label"));
        typeLbl.setTextFill(Color.LIGHTCYAN);
        ComboBox<String> typeCombo = new ComboBox<>();
        typeCombo.getItems().addAll(
                GeoengineeringProject.TYPE_SOLAR_MIRROR,
                GeoengineeringProject.TYPE_GREENHOUSE_FACTORY,
                GeoengineeringProject.TYPE_CYANOBACTERIA_SEEDING,
                GeoengineeringProject.TYPE_CARBON_SEQUESTRATION,
                GeoengineeringProject.TYPE_MAGNETIC_FIELD_GENERATOR
        );
        typeCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String type) { return projectTypeName(type); }
            @Override public String fromString(String value) { return typeCombo.getItems().stream()
                    .filter(type -> projectTypeName(type).equals(value)).findFirst().orElse(null); }
        });
        typeCombo.setValue(GeoengineeringProject.TYPE_GREENHOUSE_FACTORY);

        Label pressLbl = new Label(LocalizationCatalog.text("ui.terraforming.target_pressure"));
        pressLbl.setTextFill(Color.LIGHTCYAN);
        Spinner<Double> pressSpinner = new Spinner<>(0.1, 5.0, 1.0, 0.1);
        pressSpinner.setPrefWidth(80);

        Label tempLbl = new Label(LocalizationCatalog.text("ui.terraforming.target_temperature"));
        tempLbl.setTextFill(Color.LIGHTCYAN);
        Spinner<Double> tempSpinner = new Spinner<>(150.0, 400.0, 288.0, 5.0);
        tempSpinner.setPrefWidth(90);

        Button startBtn = new Button(LocalizationCatalog.text("ui.terraforming.launch"));
        startBtn.setId("terraforming-start-button");
        startBtn.setStyle("-fx-background-color: #27ae60; -fx-text-fill: white; -fx-font-weight: bold;");
        startBtn.setDisable(selectedPlanetId == null || !hasResearch() || humanController == null);
        if (!hasResearch()) startBtn.setTooltip(new javafx.scene.control.Tooltip(
                LocalizationCatalog.text("ui.terraforming.required_research")));
        startBtn.setOnAction(e -> {
            if (!hasResearch()) {
                feedbackLabel.setText(LocalizationCatalog.text("ui.terraforming.required_research"));
                return;
            }
            if (humanController != null && selectedPlanetId != null) {
                var command = new StartTerraformingProjectCommand(
                        playerEmpireId, selectedPlanetId, typeCombo.getValue(),
                        pressSpinner.getValue(), tempSpinner.getValue(),
                        Map.of("oxygen_gas", 0.21, "nitrogen_gas", 0.78, "carbon_dioxide", 0.01)
                );
                if (snapshot != null && command.validate(snapshot)) {
                    humanController.stageCommand(command);
                    feedbackLabel.setText(LocalizationCatalog.format("ui.terraforming.project_queued",
                            projectTypeName(typeCombo.getValue()), FleetDisplayNames.body(snapshot, selectedPlanetId)));
                    feedbackLabel.setTextFill(Color.LIGHTGREEN);
                    return;
                }
                double cash = snapshot == null ? 0.0 : snapshot.empires().stream()
                        .filter(empire -> playerEmpireId.equals(empire.id()))
                        .mapToDouble(com.spaceconquest.engine.Empire::treasuryCredits).findFirst().orElse(0.0);
                double cost = com.spaceconquest.engine.economy.InvestmentProjectPricing.current()
                        .terraformingProjectCredits();
                double shortfall = Math.max(0.0, cost - cash);
                if (shortfall <= 0.0) return;
                var result = InvestmentLoanConfirmation.offer(humanController, snapshot, "EMPIRE", playerEmpireId,
                        "terraforming_project", shortfall, command);
                if (result == InvestmentLoanConfirmation.Result.STAGED) {
                    feedbackLabel.setText(LocalizationCatalog.text("ui.finance.loan.confirmed"));
                    feedbackLabel.setTextFill(Color.LIGHTGREEN);
                } else if (result == InvestmentLoanConfirmation.Result.NO_OFFER) {
                    feedbackLabel.setText(LocalizationCatalog.text("ui.finance.loan.unavailable"));
                    feedbackLabel.setTextFill(Color.SALMON);
                }
            }
        });

        grid.add(planetLbl, 0, 0);
        grid.add(planetName, 1, 0);
        grid.add(typeLbl, 2, 0);
        grid.add(typeCombo, 3, 0);

        grid.add(pressLbl, 0, 1);
        grid.add(pressSpinner, 1, 1);
        grid.add(tempLbl, 2, 1);
        grid.add(tempSpinner, 3, 1);

        HBox actions = new HBox(12, startBtn);
        actions.setAlignment(Pos.CENTER_LEFT);

        section.getChildren().addAll(title, grid, actions);
        return section;
    }

    private VBox createAtmospheresSection() {
        VBox section = new VBox(10);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(20, 45, 35, 0.7); -fx-background-radius: 8; -fx-border-color: #2ecc71; -fx-border-width: 1; -fx-border-radius: 8;");

        Text header = new Text(LocalizationCatalog.text("ui.terraforming.atmospheres_header"));
        header.setFill(Color.LIGHTGREEN);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        section.getChildren().add(header);

        List<AtmosphericComposition> visibleAtmospheres = atmospheres.stream().filter(atmo -> selectedPlanetId == null
                || selectedPlanetId.equals(atmo.planetId())).toList();
        if (visibleAtmospheres.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.terraforming.no_atmospheres"));
            empty.setFill(Color.LIGHTGRAY);
            section.getChildren().add(empty);
        } else {
            for (AtmosphericComposition atmo : visibleAtmospheres) {
                VBox card = new VBox(6);
                card.setPadding(new Insets(8));
                card.setStyle("-fx-background-color: rgba(10, 30, 25, 0.6); -fx-background-radius: 6;");

                Text pTitle = new Text(LocalizationCatalog.format("ui.terraforming.atmosphere_title",
                        FleetDisplayNames.body(snapshot, atmo.planetId()), biomeName(atmo.biomeType()),
                        LocalizationCatalog.text(atmo.isBreathable() ? "ui.terraforming.breathable" : "ui.terraforming.hostile")));
                pTitle.setFill(atmo.isBreathable() ? Color.LIGHTGREEN : Color.SALMON);
                pTitle.setFont(Font.font("Verdana", FontWeight.BOLD, 13));

                Text env = new Text(LocalizationCatalog.format("ui.terraforming.atmosphere_environment",
                        atmo.surfacePressureAtm(), atmo.surfaceTemperatureK(), atmo.greenhouseFactor(), atmo.radiationLevelRad()));
                env.setFill(Color.WHITE);
                env.setFont(Font.font("Verdana", 11));

                String gasList = atmo.gasRatios().entrySet().stream().map(gas -> LocalizationCatalog.format(
                        "ui.terraforming.gas", MaterialDisplayNames.name(gas.getKey()), gas.getValue() * 100))
                        .collect(java.util.stream.Collectors.joining(LocalizationCatalog.text("ui.material.quantity_separator")));
                Text gasText = new Text(LocalizationCatalog.format("ui.terraforming.gases", gasList));
                gasText.setFill(Color.LIGHTGRAY);
                gasText.setFont(Font.font("Verdana", 10));

                card.getChildren().addAll(pTitle, env, gasText);
                section.getChildren().add(card);
            }
        }

        return section;
    }

    private VBox createProjectsSection() {
        VBox section = new VBox(10);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(20, 45, 35, 0.7); -fx-background-radius: 8; -fx-border-color: #f39c12; -fx-border-width: 1; -fx-border-radius: 8;");

        Text header = new Text(LocalizationCatalog.text("ui.terraforming.projects_header"));
        header.setFill(Color.ORANGE);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        section.getChildren().add(header);

        List<GeoengineeringProject> visibleProjects = projects.stream().filter(project -> selectedPlanetId == null
                || selectedPlanetId.equals(project.planetId())).toList();
        if (visibleProjects.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.terraforming.no_projects"));
            empty.setFill(Color.LIGHTGRAY);
            section.getChildren().add(empty);
        } else {
            for (GeoengineeringProject proj : visibleProjects) {
                VBox card = new VBox(4);
                card.setPadding(new Insets(6));
                card.setStyle("-fx-background-color: rgba(10, 30, 25, 0.6); -fx-background-radius: 6;");

                Text pInfo = new Text(LocalizationCatalog.format("ui.terraforming.project_info",
                        projectTypeName(proj.projectType()), FleetDisplayNames.body(snapshot, proj.planetId()),
                        EmpireDisplayNames.name(snapshot, proj.ownerEmpireId()), proj.accumulatedProgress(),
                        proj.requiredProgress(), LocalizationCatalog.text(proj.isCompleted()
                                ? "ui.terraforming.project_status.completed" : "ui.terraforming.project_status.in_progress")));
                pInfo.setFill(Color.LIGHTCYAN);
                pInfo.setFont(Font.font("Verdana", 11));

                card.getChildren().add(pInfo);
                section.getChildren().add(card);
            }
        }

        return section;
    }

    private boolean hasResearch() {
        return snapshot != null && snapshot.empires().stream().filter(empire -> playerEmpireId.equals(empire.id()))
                .anyMatch(empire -> empire.unlockedTechIds().contains(
                        com.spaceconquest.engine.terraforming.TerraformingTechnology.TECHNOLOGY_ID));
    }

    private static String projectTypeName(String type) {
        if (type == null || type.isBlank()) return "";
        String field = "ui.terraforming.project_type." + type.toLowerCase(java.util.Locale.ROOT);
        return LocalizationCatalog.textOr(field, LocalizationCatalog.text("ui.terraforming.unknown_project_type"));
    }

    private static String biomeName(String biomeId) {
        if (biomeId == null || biomeId.isBlank()) return LocalizationCatalog.text("ui.terraforming.unknown_biome");
        String key = biomeId.toLowerCase(java.util.Locale.ROOT).replace(' ', '_');
        return LocalizationCatalog.textOr("biome." + key + ".name", LocalizationCatalog.text("ui.terraforming.unknown_biome"));
    }
}
