package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.PlaceFacilityOnTileCommand;
import com.spaceconquest.control.command.StartProspectingMissionCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.frontend.components.SurfaceBiomeGridView;
import com.spaceconquest.engine.industry.GeologicalDeposit;
import com.spaceconquest.engine.industry.PowerGridState;
import com.spaceconquest.engine.megastructure.Megastructure;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * Interactive UI panel displaying planetary geological prospecting data, power grid balances and surface commands.
 */
public class PlanetDetailView {
    private VBox root;
    private VBox content;
    private ScrollPane scrollPane;
    private Label feedbackLabel;
    private final Menubar menubar;
    private GameState snapshot;
    private HumanController humanController;
    private String playerEmpireId = "terran_confederation";
    private PlanetaryBodyEntry selectedBody;
    private final List<GeologicalDeposit> deposits = new ArrayList<>();
    private final List<PowerGridState> powerGrids = new ArrayList<>();
    private final List<Megastructure> megastructures = new ArrayList<>();
    private final java.util.Set<String> expandedBatteryPanels = new java.util.HashSet<>();

    public PlanetDetailView(Menubar menubar) {
        this.menubar = menubar;
    }

    public void setHumanController(HumanController controller) {
        this.humanController = controller;
    }

    public void setPlayerEmpireId(String empireId) {
        if (empireId != null && !empireId.isEmpty()) {
            this.playerEmpireId = empireId;
            if (root != null && root.isVisible()) renderContent();
        }
    }

    public void setSelectedBody(PlanetaryBodyEntry body) {
        if (body != null && (this.selectedBody == null || !this.selectedBody.id().equals(body.id()))) {
            this.selectedBody = body;
            if (root != null && root.isVisible()) {
                renderContent();
            }
        }
    }

    public List<Megastructure> getMegastructures() {
        return megastructures;
    }

    public void initializeAfterConstruction() {
        build();
    }

    private void build() {
        root = new VBox(15);
        AccessibleUi.apply(root);
        content = new VBox(12);
        scrollPane = new ScrollPane(content);

        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: rgba(10, 18, 38, 0.96); " +
                "-fx-border-color: #2ed573; -fx-border-width: 2; " +
                "-fx-border-radius: 10; -fx-background-radius: 10;");
        root.setPrefSize(920, 700);

        Text title = new Text(LocalizationCatalog.text("ui.planet.detail.title"));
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

        feedbackLabel = new Label(LocalizationCatalog.text("ui.planet.detail.ready"));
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
        if (snapshot != null) {
            renderContent();
        } else if (!root.isVisible()) {
            renderContent();
        }
        if (root != null) {
            root.setVisible(true);
            root.toFront();
        }
    }

    public void hide() {
        root.setVisible(false);
        if (menubar != null) {
            menubar.closePage();
        }
    }

    public void updateData(GameState state) {
        if (state == null) return;
        snapshot = state;
        var choices = bodyChoices();
        selectedBody = choices.stream().filter(c -> selectedBody != null && selectedBody.id().equals(c.id())
                && selectedBody.systemId().equals(c.system().id())).findFirst()
                .or(() -> choices.stream().findFirst()).map(c -> c.entry(state)).orElse(null);
        updateData(state.geologicalDeposits(), state.powerGrids(), state.megastructures());
    }

    public void updateData(List<GeologicalDeposit> newDeposits, List<PowerGridState> newGrids) {
        updateData(newDeposits, newGrids, null);
    }

    public void updateData(List<GeologicalDeposit> newDeposits, List<PowerGridState> newGrids, List<Megastructure> newMegastructures) {
        deposits.clear();
        if (newDeposits != null) deposits.addAll(newDeposits);

        powerGrids.clear();
        if (newGrids != null) powerGrids.addAll(newGrids);

        megastructures.clear();
        if (newMegastructures != null) megastructures.addAll(newMegastructures);

        renderContent();
    }

    private void renderContent() {
        content.getChildren().clear();

        // Use a GridPane to organize sections and avoid vertical stacking duplication/clutter
        GridPane mainGrid = new GridPane();
        mainGrid.setHgap(16);
        mainGrid.setVgap(16);
        ColumnConstraints col1 = new ColumnConstraints();
        col1.setPercentWidth(50);
        ColumnConstraints col2 = new ColumnConstraints();
        col2.setPercentWidth(50);
        mainGrid.getColumnConstraints().addAll(col1, col2);

        // 1. Planetary Quick Action Workbench
        mainGrid.add(createActionWorkbench(), 0, 0, 2, 1);

        // 2. Interactive Surface Biome Grid - Span both columns as requested
        VBox surfaceSection = createSurfaceBiomeGridSection();
        surfaceSection.setPrefHeight(450); // Larger height for detail view
        mainGrid.add(surfaceSection, 0, 2, 2, 1);

        // 3. Power Grids Section
        mainGrid.add(createPowerGridsSection(), 0, 3);

        // 4. Megastructures Section
        mainGrid.add(createMegastructuresSection(), 1, 3);

        // 5. Geological Mineral Veins Section
        mainGrid.add(createGeologicalDepositsSection(), 0, 4, 2, 1);

        content.getChildren().add(mainGrid);
        if (snapshot != null && selectedBody != null) {
            String body = selectedBody.id(); String owner = playerEmpireId;
            mainGrid.add(AuxiliarySupplyCard.createSurface(snapshot, body, owner, humanController, feedbackLabel,
                    () -> selectedBody != null && body.equals(selectedBody.id()) && owner.equals(playerEmpireId) ? snapshot : null,
                    expandedBatteryPanels), 0, 1, 2, 1);
        }
    }

    private VBox createSurfaceBiomeGridSection() {
        if (selectedBody == null) {
            VBox placeholder = new VBox(new Label(LocalizationCatalog.text("ui.planet.detail.no_body_surface_scan")));
            placeholder.setPadding(new Insets(10));
            return placeholder;
        }

        SurfaceBiomeGridView gridView = PostConstructionInitializer.initialize(
                new SurfaceBiomeGridView(selectedBody, humanController, playerEmpireId, (id, tileIdx) -> {
            if (humanController != null) {
                var command = new PlaceFacilityOnTileCommand(
                        id, tileIdx, "solar_power_array", playerEmpireId, "PUBLIC_STATE", 50, "technician");
                if (snapshot != null && command.validate(snapshot)) {
                    humanController.stageCommand(command);
                    feedbackLabel.setText(LocalizationCatalog.format("ui.planet.detail.facility_commissioned",
                            tileIdx, selectedBody.localizedName()));
                    feedbackLabel.setTextFill(Color.LIGHTGREEN);
                } else {
                    feedbackLabel.setText(LocalizationCatalog.text("ui.planet.detail.actions.requirements_not_met"));
                    feedbackLabel.setTextFill(Color.SALMON);
                }
            }
        }), SurfaceBiomeGridView::initializeAfterConstruction);

        return gridView;
    }

    private record BodyChoice(com.spaceconquest.engine.SolarSystem system, com.spaceconquest.engine.Planet planet,
                              com.spaceconquest.engine.Moon moon) {
        String id() { return moon == null ? planet.id() : moon.id(); }
        @Override public String toString() {
            String bodyId = moon == null ? planet.id() : moon.id();
            String bodyName = LocalizationCatalog.textOr("body." + bodyId + ".name",
                    moon == null ? planet.name() : moon.name());
            String systemName = LocalizationCatalog.textOr("system." + system.id() + ".name", system.name());
            return bodyName + " (" + systemName + ")";
        }
        PlanetaryBodyEntry entry(GameState state) {
            return moon == null ? PlanetaryBodyEntry.fromPlanet(planet, system, state.geologicalDeposits())
                    : PlanetaryBodyEntry.fromMoon(moon, planet, system, state.geologicalDeposits());
        }
    }

    private List<BodyChoice> bodyChoices() {
        var choices = new ArrayList<BodyChoice>();
        if (snapshot != null) for (var system : snapshot.solarSystems()) for (var planet : system.planets()) {
            choices.add(new BodyChoice(system, planet, null));
            for (var moon : planet.moons()) choices.add(new BodyChoice(system, planet, moon));
        }
        return choices;
    }

    private VBox createActionWorkbench() {
        VBox section = new VBox(8);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(20, 45, 65, 0.75); -fx-background-radius: 8; -fx-border-color: #2ed573; -fx-border-width: 1; -fx-border-radius: 8;");

        Text title = new Text(LocalizationCatalog.text("ui.planet.detail.actions.title"));
        title.setFill(Color.LIGHTGREEN);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 14));

        HBox controls = new HBox(12);
        controls.setAlignment(Pos.CENTER_LEFT);

        String bodyId = selectedBody == null ? null : selectedBody.id();
        String bodyName = selectedBody == null ? LocalizationCatalog.text("ui.planet.detail.actions.select_body")
                : selectedBody.localizedName();

        Button surveyBtn = new Button(LocalizationCatalog.text("ui.planet.detail.actions.survey"));
        surveyBtn.setStyle("-fx-background-color: #2ed573; -fx-text-fill: black; -fx-font-weight: bold;");
        surveyBtn.setDisable(bodyId == null || humanController == null);
        surveyBtn.setOnAction(e -> {
            if (humanController != null) {
                humanController.stageCommand(new StartProspectingMissionCommand(
                        bodyId, playerEmpireId
                ));
                feedbackLabel.setText(LocalizationCatalog.format("ui.planet.detail.actions.survey_requested", bodyName));
                feedbackLabel.setTextFill(Color.LIGHTGREEN);
            }
        });

        Button industryBtn = new Button(LocalizationCatalog.text("ui.planet.detail.actions.open_industry"));
        industryBtn.setStyle("-fx-background-color: #f39c12; -fx-text-fill: white; -fx-font-weight: bold;");
        boolean constructionAccess = selectedBody != null && snapshot != null
                && com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy
                .canConstruct(snapshot, playerEmpireId, selectedBody.systemId());
        industryBtn.setDisable(bodyId == null || menubar == null || !constructionAccess);
        industryBtn.setOnAction(e -> {
            if (bodyId != null && menubar != null && constructionAccess) menubar.showIndustryForBody(bodyId);
        });

        var picker = new ComboBox<BodyChoice>();
        picker.setAccessibleText(LocalizationCatalog.text("ui.planet.detail.actions.body_selector"));
        picker.getItems().setAll(bodyChoices());
        picker.getItems().stream().filter(c -> c.id().equals(bodyId) && c.system().id().equals(selectedBody.systemId()))
                .findFirst().ifPresent(picker::setValue);
        picker.setOnAction(event -> {
            if (picker.getValue() != null) setSelectedBody(picker.getValue().entry(snapshot));
        });
        controls.getChildren().addAll(new Label(LocalizationCatalog.text("ui.planet.detail.actions.body_selector")), picker, surveyBtn, industryBtn);
        section.getChildren().addAll(title, controls);
        return section;
    }

    private VBox createPowerGridsSection() {
        VBox section = new VBox(8);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(20, 35, 60, 0.7); -fx-background-radius: 8; -fx-border-color: #ffa502; -fx-border-width: 1; -fx-border-radius: 8;");

        Text header = new Text(LocalizationCatalog.text("ui.planet.detail.power_grids.title"));
        header.setFill(Color.GOLD);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        section.getChildren().add(header);

        if (selectedBody != null) {
            double geothermalPotential = selectedBody.planet() != null
                    ? selectedBody.planet().geothermalPotentialIndex()
                    : selectedBody.moon() != null ? selectedBody.moon().geothermalPotentialIndex() : 0.0;
            boolean activeVolcanism = selectedBody.planet() != null
                    ? selectedBody.planet().activeVolcanism()
                    : selectedBody.moon() != null && selectedBody.moon().activeVolcanism();
            Label volcanism = new Label(LocalizationCatalog.format(
                    "ui.planet.detail.power_grids.volcanism_status", selectedBody.localizedName(),
                    LocalizationCatalog.text(activeVolcanism
                            ? "ui.planet.detail.power_grids.volcanism_present"
                            : "ui.planet.detail.power_grids.volcanism_not_present")));
            volcanism.setId("planet-volcanism-status");
            volcanism.setTextFill(Color.LIGHTCYAN);
            volcanism.setFont(Font.font("Verdana", 11));
            volcanism.setWrapText(true);
            Label geothermal = new Label(LocalizationCatalog.format(
                    "ui.planet.detail.power_grids.geothermal_potential", selectedBody.localizedName(),
                    String.format(java.util.Locale.getDefault(), "%.2f", geothermalPotential)));
            geothermal.setId("planet-geothermal-potential");
            geothermal.setTextFill(Color.LIGHTCYAN);
            geothermal.setFont(Font.font("Verdana", 11));
            geothermal.setWrapText(true);
            section.getChildren().addAll(volcanism, geothermal);
        }

        var localGrids = powerGrids.stream().filter(g -> selectedBody != null && selectedBody.id().equals(g.entityId())).toList();
        if (localGrids.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.planet.detail.power_grids.empty"));
            empty.setFill(Color.LIGHTGRAY);
            section.getChildren().add(empty);
        } else {
            for (PowerGridState grid : localGrids) {
                VBox card = new VBox(4);
                card.setPadding(new Insets(6));
                card.setStyle("-fx-background-color: rgba(15, 25, 45, 0.6); -fx-background-radius: 6;");

                Text gridInfo = new Text(LocalizationCatalog.format("ui.planet.detail.power_grids.summary",
                        selectedBody.localizedName(), String.format("%.1f", grid.totalGenerationKw()),
                        String.format("%.1f", grid.totalDemandKw()), String.format("%.1f", grid.netBalanceKw()),
                        String.format("%.1f", grid.currentStoredKwh()), String.format("%.1f", grid.batteryCapacityKwh()),
                        String.format(java.util.Locale.getDefault(), "%.4f", grid.electricityTariffCreditsPerKwh()),
                        LocalizationCatalog.text(grid.isDeficitBrownoutActive() ? "ui.planet.detail.power_grids.brownout" : "ui.planet.detail.power_grids.stable")));
                gridInfo.setFill(grid.isDeficitBrownoutActive() ? Color.RED : (grid.netBalanceKw() >= 0 ? Color.LIGHTGREEN : Color.ORANGE));
                gridInfo.setFont(Font.font("Verdana", 11));

                card.getChildren().add(gridInfo);
                section.getChildren().add(card);
            }
        }

        return section;
    }

    private VBox createMegastructuresSection() {
        VBox section = new VBox(8);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(20, 35, 60, 0.7); -fx-background-radius: 8; -fx-border-color: #f1c40f; -fx-border-width: 1; -fx-border-radius: 8;");

        var local = megastructures.stream().filter(m -> selectedBody != null && selectedBody.id().equals(m.targetCelestialId()) && selectedBody.systemId().equals(m.systemId())).toList();
        Text header = new Text(LocalizationCatalog.format("ui.planet.detail.megastructures.title", local.size()));
        header.setFill(Color.GOLD);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        section.getChildren().add(header);

        if (local.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.planet.detail.megastructures.empty"));
            empty.setFill(Color.LIGHTGRAY);
            section.getChildren().add(empty);
        } else {
            for (Megastructure mega : local) {
                VBox card = new VBox(4);
                card.setPadding(new Insets(6));
                card.setStyle("-fx-background-color: rgba(15, 25, 45, 0.6); -fx-background-radius: 6; " +
                        "-fx-border-color: " + (mega.isOperational() ? "#2ecc71" : "#e67e22") + "; -fx-border-width: 1; -fx-border-radius: 6;");

                HBox cardHeader = new HBox(8);
                cardHeader.setAlignment(Pos.CENTER_LEFT);

                Text mName = new Text(LocalizationCatalog.format("ui.planet.detail.megastructures.name",
                        mega.name(), MegastructureDisplayNames.type(mega.type())));
                mName.setFill(Color.WHITE);
                mName.setFont(Font.font("Verdana", FontWeight.BOLD, 12));

                Label statusBadge = new Label(LocalizationCatalog.text(mega.isOperational()
                        ? "ui.planet.detail.megastructures.operational" : "ui.planet.detail.megastructures.under_construction"));
                statusBadge.setStyle("-fx-background-color: " + (mega.isOperational() ? "#27ae60" : "#d35400") + "; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 2 6 2 6; -fx-background-radius: 4; -fx-font-size: 9;");

                cardHeader.getChildren().addAll(mName, statusBadge);

                String turnsRemaining = mega.isOperational() ? "" : LocalizationCatalog.format(
                        "ui.planet.detail.megastructures.turns_remaining",
                        String.format("%.0f", Math.max(0, mega.requiredStageProgress() - mega.currentStageProgress())));
                Text specText = new Text(LocalizationCatalog.format("ui.planet.detail.megastructures.summary",
                        mega.currentStage(), mega.totalStages(), String.format("%,.0f", mega.energyYieldKw()),
                        String.format("%,d", mega.habitableCapacity()), turnsRemaining));
                specText.setFill(Color.LIGHTCYAN);
                specText.setFont(Font.font("Verdana", 10));

                card.getChildren().addAll(cardHeader, specText);
                section.getChildren().add(card);
            }
        }

        return section;
    }

    private VBox createGeologicalDepositsSection() {
        VBox section = new VBox(8);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(20, 35, 60, 0.7); -fx-background-radius: 8; -fx-border-color: #2ed573; -fx-border-width: 1; -fx-border-radius: 8;");

        Text header = new Text(LocalizationCatalog.text("ui.planet.detail.deposits.title"));
        header.setFill(Color.LIGHTGREEN);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        section.getChildren().add(header);

        var surveyed = deposits.stream().filter(d -> selectedBody != null && selectedBody.id().equals(d.planetId()) && d.isDiscovered()).toList();
        if (surveyed.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.planet.detail.deposits.empty"));
            empty.setFill(Color.LIGHTGRAY);
            section.getChildren().add(empty);
        } else {
            for (GeologicalDeposit dep : surveyed) {
                VBox card = new VBox(4);
                card.setPadding(new Insets(6));
                card.setStyle("-fx-background-color: rgba(15, 25, 45, 0.6); -fx-background-radius: 6;");

                Text depInfo = new Text(LocalizationCatalog.format("ui.planet.detail.deposits.summary",
                        selectedBody.localizedName(), MaterialDisplayNames.name(dep.materialId()),
                        String.format("%.0f", dep.remainingVolumeKg()), String.format("%.0f", dep.initialVolumeKg()),
                        String.format("%.1f", dep.getDepletionPercentage()), String.format("%.2f", dep.concentrationModifier()),
                        depositOwnerName(dep.ownerEntityId())));
                depInfo.setFill(dep.isDiscovered() ? Color.WHITE : Color.GRAY);
                depInfo.setFont(Font.font("Verdana", 11));

                card.getChildren().add(depInfo);
                section.getChildren().add(card);
            }
        }

        return section;
    }

    private String depositOwnerName(String ownerId) {
        if (ownerId == null || ownerId.isBlank()) return LocalizationCatalog.text("ui.planet.detail.deposits.unknown_owner");
        if ("PUBLIC_STATE".equals(ownerId)) return LocalizationCatalog.text("ui.planet.detail.deposits.public_state");
        if (snapshot == null) return LocalizationCatalog.text("ui.planet.detail.deposits.unknown_owner");
        return snapshot.empires().stream().filter(empire -> ownerId.equals(empire.id())).map(com.spaceconquest.engine.Empire::name)
                .findFirst().or(() -> snapshot.corporations().stream()
                        .filter(corporation -> ownerId.equals(corporation.id())).map(com.spaceconquest.engine.Corporation::name).findFirst())
                .orElse(LocalizationCatalog.text("ui.planet.detail.deposits.unknown_owner"));
    }
}
