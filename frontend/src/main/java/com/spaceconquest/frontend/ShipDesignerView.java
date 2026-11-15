package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.DesignShipCommand;
import com.spaceconquest.control.command.GameCommand;
import com.spaceconquest.control.command.CommandOutcome;
import com.spaceconquest.control.command.UpdateShipDesignCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.habitation.PassengerStasis;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipDesignSpecification;
import com.spaceconquest.engine.ship.ShipBlueprintFactory;
import com.spaceconquest.engine.ship.ShipComponentCatalog;
import com.spaceconquest.engine.ship.ShipDesignValidator;
import com.spaceconquest.engine.ship.ShipConstructionRequirements;
import com.spaceconquest.engine.ship.ShipModule;
import com.spaceconquest.engine.ship.ShipMissionProfile;
import com.spaceconquest.engine.ship.PropulsionCatalog;
import com.spaceconquest.engine.ship.HullTechnology;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.util.StringConverter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Interactive UI panel for custom starframe engineering, real-time physics validation and blueprint dispatching.
 */
public class ShipDesignerView {
    private VBox root;
    private VBox content;
    private ScrollPane scrollPane;
    private Label feedbackLabel;
    private final Menubar menubar;
    private HumanController humanController;
    private String playerEmpireId = "terran_confederation";
    private final List<ShipDesign> registeredDesigns = new ArrayList<>();
    private final Map<String, PendingDesign> pendingDesigns = new LinkedHashMap<>();
    private GameState snapshot;
    private String editingDesignId;
    private ComboBox<String> sensorChoice;
    private ComboBox<String> controlModuleChoice;
    private Spinner<Integer> hullCapacityChoice;
    private Spinner<Double> hullLengthChoice;
    private Spinner<Double> hullDiameterChoice;
    private Spinner<Double> hullNoseLengthChoice;
    private ComboBox<ShipMissionProfile> missionProfileChoice;
    private String colonizationModuleId;
    private Spinner<Integer> colonizationModuleCount;
    private HBox colonizationModuleRow;
    private final java.util.Map<String, Spinner<Integer>> combatChoices = new java.util.LinkedHashMap<>();
    private final java.util.Map<String, Spinner<Integer>> equipmentChoices = new java.util.LinkedHashMap<>();

    private record PendingDesign(ShipDesign design, CompletableFuture<CommandOutcome> completion,
                                 boolean updating) {}

    public ShipDesignerView(Menubar menubar) {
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
        scrollPane = new ScrollPane(content);

        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: rgba(10, 18, 38, 0.96); " +
                "-fx-border-color: #00d2d3; -fx-border-width: 2; " +
                "-fx-border-radius: 10; -fx-background-radius: 10;");
        root.setPrefSize(920, 700);

        Text title = new Text(LocalizationCatalog.text("ui.ship_designer.title"));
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

        feedbackLabel = new Label(LocalizationCatalog.text("ui.ship_designer.ready"));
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

    public void hide() {
        root.setVisible(false);
        if (menubar != null) {
            menubar.closePage();
        }
    }

    public void updateDesigns(List<ShipDesign> designs) {
        registeredDesigns.clear();
        if (designs != null) {
            registeredDesigns.addAll(designs.stream().filter(design -> !design.isRealizedEquipmentSnapshot()).toList());
        }
        if (root.isVisible()) {
            renderContent();
        }
    }

    public void updateData(GameState state) {
        snapshot = state;
        if (state != null) {
            List<PendingDesign> confirmed = new ArrayList<>();
            List<PendingDesign> rejected = new ArrayList<>();
            pendingDesigns.values().forEach(pending -> {
                if (!pending.completion().isDone()) return;
                if (pending.completion().isCompletedExceptionally()) rejected.add(pending);
                else if (pending.completion().getNow(null) == CommandOutcome.EXECUTED) confirmed.add(pending);
                else rejected.add(pending);
            });
            confirmed.forEach(pending -> pendingDesigns.remove(pending.design().id()));
            rejected.forEach(pending -> pendingDesigns.remove(pending.design().id()));
            if (!confirmed.isEmpty()) {
                PendingDesign latest = confirmed.getLast();
                feedbackLabel.setText(latest.updating()
                        ? LocalizationCatalog.format("ui.ship_designer.blueprint_updated", latest.design().name())
                        : LocalizationCatalog.format("ui.ship_designer.blueprint_ready", latest.design().name()));
                feedbackLabel.setTextFill(Color.LIGHTGREEN);
            }
            if (!rejected.isEmpty()) {
                PendingDesign latest = rejected.getLast();
                feedbackLabel.setText(failedSubmissionMessage(latest));
                feedbackLabel.setTextFill(Color.SALMON);
            }
        }
        updateDesigns(state == null ? List.of() : state.shipDesigns());
    }

    private String failedSubmissionMessage(PendingDesign pending) {
        if (pending.completion().isCompletedExceptionally())
            return LocalizationCatalog.format("ui.ship_designer.submission_failed", pending.design().name());
        if (pending.completion().getNow(null) == CommandOutcome.CANCELLED)
            return LocalizationCatalog.format("ui.ship_designer.submission_cancelled", pending.design().name());
        return pending.updating()
                ? LocalizationCatalog.format("ui.ship_designer.update_rejected", pending.design().name())
                : LocalizationCatalog.format("ui.ship_designer.blueprint_rejected", pending.design().name());
    }

    private void renderContent() {
        content.getChildren().clear();

        content.getChildren().add(createDesignerWorkbenchSection());
        content.getChildren().add(TankerDesignCard.create(snapshot, playerEmpireId, humanController, feedbackLabel));
        content.getChildren().add(ChemicalFreighterDesignCard.create(snapshot, playerEmpireId, humanController, feedbackLabel));
        content.getChildren().add(createRegisteredBlueprintsSection());
    }

    private VBox createDesignerWorkbenchSection() {
        VBox section = new VBox(10);
        section.setPadding(new Insets(12));
        section.setStyle("-fx-background-color: rgba(20, 35, 60, 0.75); -fx-background-radius: 8; -fx-border-color: #00cec9; -fx-border-width: 1; -fx-border-radius: 8;");

        Text header = new Text(LocalizationCatalog.text("ui.ship_designer.workbench"));
        header.setFill(Color.LIGHTCYAN);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 16));

        TextField nameField = new TextField(LocalizationCatalog.text("ui.ship_designer.custom_name"));
        ComboBox<String> matCombo = new ComboBox<>();
        matCombo.getItems().addAll(HullTechnology.baselineStructuralMaterialIds());
        matCombo.setConverter(materialConverter(matCombo));
        matCombo.setValue(HullTechnology.baselineStructuralMaterialId());

        ComboBox<String> armorCombo = armorMaterialChoice(snapshot, playerEmpireId);

        double initialArmorLimit = com.spaceconquest.engine.ship.HullTechnology.maximumArmorThicknessCm(
                snapshot, playerEmpireId, matCombo.getValue(), com.spaceconquest.engine.ship.HullTechnology.initialCapacity());
        Spinner<Double> armorSpinner = new Spinner<>(0.5, initialArmorLimit,
                Math.min(2.0, initialArmorLimit), 0.5);
        armorSpinner.setPrefWidth(80);
        Label armorRating = armorRatingLabel(armorCombo, armorSpinner);
        ComboBox<ShipModule> engineCombo = moduleCombo();
        List<String> unlocked = snapshot == null ? List.of() : snapshot.empires().stream()
                .filter(empire -> empire.id().equals(playerEmpireId))
                .map(empire -> empire.unlockedTechIds()).findFirst().orElse(List.of());
        ComboBox<String> returnProtectionChoice = new ComboBox<>();
        returnProtectionChoice.setConverter(new StringConverter<>() {
            @Override public String toString(String id) { return id == null || id.equals("none")
                    ? LocalizationCatalog.text("ui.ship_designer.no_return_protection") : MaterialDisplayNames.name(id); }
            @Override public String fromString(String value) { return choiceId(returnProtectionChoice.getItems(), value); }
        });
        for (String moduleId : PropulsionCatalog.availableMainDriveIds()) {
            if (PropulsionCatalog.researched(List.of(moduleId), unlocked))
                engineCombo.getItems().add(PropulsionCatalog.module(moduleId));
        }
        if (!engineCombo.getItems().isEmpty()) engineCombo.setValue(engineCombo.getItems().getFirst());
        ComboBox<ShipPowerOption> powerCombo = new ComboBox<>();
        powerCombo.getItems().addAll(ShipPowerOption.available(unlocked));
        powerCombo.setValue(powerCombo.getItems().getFirst());
        boolean stasisResearched = snapshot != null && snapshot.empires().stream()
                .anyMatch(empire -> empire.id().equals(playerEmpireId)
                        && empire.unlockedTechIds().contains(PassengerStasis.TECHNOLOGY_ID));
        CheckBox stasisPod = new CheckBox(LocalizationCatalog.text("ui.ship_designer.stasis_pod"));
        stasisPod.setDisable(!stasisResearched);
        stasisPod.setTextFill(Color.LIGHTCYAN);
        if (!stasisResearched) stasisPod.setText(LocalizationCatalog.text("ui.ship_designer.stasis_pod_locked"));
        ShipDesign editingDesign = registeredDesigns.stream()
                .filter(design -> design.id().equals(editingDesignId)
                        && playerEmpireId.equals(design.ownerEntityId())
                        && !design.isProprietaryCorporateDesign())
                .findFirst().orElse(null);
        restoreEditingChoices(editingDesign, nameField, matCombo, armorCombo, armorSpinner, engineCombo, powerCombo, stasisPod);
        updateReturnProtectionOptions(returnProtectionChoice, matCombo.getValue());
        if (editingDesign != null && editingDesign.returnProtectionMaterialId() != null
                && returnProtectionChoice.getItems().contains(editingDesign.returnProtectionMaterialId()))
            returnProtectionChoice.setValue(editingDesign.returnProtectionMaterialId());
        missionProfileChoice = new ComboBox<>();
        missionProfileChoice.getItems().setAll(ShipMissionProfile.values());
        missionProfileChoice.setConverter(new StringConverter<>() {
            @Override public String toString(ShipMissionProfile profile) { return ShipMissionProfileDisplayNames.name(profile); }
            @Override public ShipMissionProfile fromString(String value) { return java.util.Arrays.stream(ShipMissionProfile.values())
                    .filter(profile -> ShipMissionProfileDisplayNames.name(profile).equals(value)).findFirst().orElse(null); }
        });
        missionProfileChoice.setValue(editingDesign == null ? ShipMissionProfile.GENERAL_PURPOSE : editingDesign.missionProfile());

        var sensorRow = createSensorChoice(editingDesign);
        var controlModuleRow = createControlModuleChoice(editingDesign, unlocked);
        colonizationModuleRow = createColonizationModuleChoice(editingDesign);
        var hullRow = createHullCapacityChoice(editingDesign);
        var geometryRow = createHullGeometryChoice(editingDesign, matCombo.getValue());
        var combatRows = createCombatChoices(editingDesign);
        var equipmentRows = createEquipmentChoices(editingDesign, engineCombo.getValue() == null
                ? PropulsionCatalog.FUEL_TANK_MODULE_ID
                : PropulsionCatalog.tankModuleForDrive(engineCombo.getValue().id(), snapshot, playerEmpireId));
        GridPane grid = createWorkbenchForm(nameField, matCombo, armorCombo,
                armorSpinner, armorRating, engineCombo, powerCombo);

        VBox statsBox = new VBox(6);
        VBox estimateBox = new VBox(4);
        Runnable refreshStats = () -> refreshWorkbenchStats(statsBox, estimateBox, "GENERAL_PURPOSE",
                matCombo.getValue(), armorCombo.getValue(), armorSpinner, returnProtectionChoice.getValue(),
                engineCombo.getValue(), powerCombo.getValue(), stasisPod.isSelected(), controlModuleChoice.getValue(),
                new com.spaceconquest.engine.ship.ShipHullGeometry(hullLengthChoice.getValue(), hullDiameterChoice.getValue(), hullNoseLengthChoice.getValue()));
        refreshStats.run();
        hullCapacityChoice.valueProperty().addListener((observable, old, selected) -> refreshStats.run());
        hullLengthChoice.valueProperty().addListener((observable, old, selected) -> refreshStats.run());
        hullDiameterChoice.valueProperty().addListener((observable, old, selected) -> refreshStats.run());
        hullNoseLengthChoice.valueProperty().addListener((observable, old, selected) -> refreshStats.run());
        sensorChoice.valueProperty().addListener((observable, old, selected) -> refreshStats.run());
        combatChoices.values().forEach(choice -> choice.valueProperty().addListener((observable, old, selected) -> refreshStats.run()));
        equipmentChoices.values().forEach(choice -> choice.valueProperty().addListener((observable, old, selected) -> refreshStats.run()));
        engineCombo.valueProperty().addListener((observable, old, selected) -> refreshStats.run());
        powerCombo.valueProperty().addListener((observable, old, selected) -> refreshStats.run());
        if (colonizationModuleCount != null)
            colonizationModuleCount.valueProperty().addListener((observable, old, selected) -> refreshStats.run());
        matCombo.valueProperty().addListener((observable, old, selected) -> {
            updateReturnProtectionOptions(returnProtectionChoice, selected);
            refreshStats.run();
        });
        armorCombo.valueProperty().addListener((observable, old, selected) -> {
            refreshStats.run();
        });
        armorSpinner.valueProperty().addListener((observable, old, selected) -> {
            refreshStats.run();
        });
        returnProtectionChoice.valueProperty().addListener((observable, old, selected) -> refreshStats.run());
        stasisPod.selectedProperty().addListener((observable, old, selected) -> refreshStats.run());
        controlModuleChoice.valueProperty().addListener((observable, old, selected) -> refreshStats.run());
        missionProfileChoice.valueProperty().addListener((observable, old, selected) -> refreshStats.run());
        Button saveBlueprintBtn = createSaveBlueprintButton(nameField, matCombo,
                armorCombo, armorSpinner, returnProtectionChoice, hullLengthChoice, hullDiameterChoice, hullNoseLengthChoice,
                stasisPod, engineCombo, powerCombo, controlModuleChoice, editingDesign);
        boolean inUse = editingDesign != null && snapshot != null
                && (snapshot.shipConstructionOrders().stream().anyMatch(order -> editingDesign.id().equals(order.designId()))
                || snapshot.fleets().stream().flatMap(fleet -> fleet.ships().stream())
                        .anyMatch(ship -> editingDesign.id().equals(ship.designId())));
        saveBlueprintBtn.setDisable(engineCombo.getItems().isEmpty() || inUse);
        if (inUse) section.getChildren().add(new Label(LocalizationCatalog.text("ui.ship_designer.blueprint_in_use")));

        if (editingDesign != null) {
            Button cancelEdit = new Button(LocalizationCatalog.text("ui.ship_designer.cancel_editing"));
            cancelEdit.setOnAction(event -> {
                editingDesignId = null;
                renderContent();
            });
            section.getChildren().addAll(header, new Label(LocalizationCatalog.format("ui.ship_designer.editing", editingDesign.name())),
                    grid, hullRow, geometryRow, new HBox(8, new Label(LocalizationCatalog.text("ui.ship_designer.return_protection")), returnProtectionChoice), new HBox(8, new Label(LocalizationCatalog.text("ui.ship_designer.mission_profile")), missionProfileChoice), stasisPod, sensorRow, controlModuleRow, colonizationModuleRow, equipmentRows, combatRows, statsBox, estimateBox,
                    new HBox(8, saveBlueprintBtn, cancelEdit));
        } else {
            section.getChildren().addAll(header, grid, hullRow, geometryRow, new HBox(8, new Label(LocalizationCatalog.text("ui.ship_designer.return_protection")), returnProtectionChoice), new HBox(8, new Label(LocalizationCatalog.text("ui.ship_designer.mission_profile")), missionProfileChoice), stasisPod, sensorRow, controlModuleRow, colonizationModuleRow, equipmentRows, combatRows, statsBox, estimateBox,
                    saveBlueprintBtn);
        }
        return section;
    }

    private static ComboBox<ShipModule> moduleCombo() {
        ComboBox<ShipModule> combo = new ComboBox<>();
        combo.setConverter(new StringConverter<>() {
            @Override public String toString(ShipModule module) {
                return ShipModuleDisplayNames.name(module);
            }
            @Override public ShipModule fromString(String value) { return combo.getItems().stream()
                    .filter(module -> ShipModuleDisplayNames.name(module).equals(value)).findFirst().orElse(null); }
        });
        return combo;
    }

    private static StringConverter<String> materialConverter(ComboBox<String> choices) {
        return new StringConverter<>() {
            @Override public String toString(String id) { return MaterialDisplayNames.name(id); }
            @Override public String fromString(String name) { return choices.getItems().stream()
                    .filter(id -> MaterialDisplayNames.name(id).equals(name)).findFirst().orElse(null); }
        };
    }

    private static String choiceId(List<String> choices, String displayName) {
        return choices.stream().filter(id -> id.equals("none")
                ? LocalizationCatalog.text("ui.ship_designer.no_return_protection").equals(displayName)
                : MaterialDisplayNames.name(id).equals(displayName)).findFirst().orElse(null);
    }

    private GridPane createWorkbenchForm(TextField nameField, ComboBox<String> matCombo, ComboBox<String> armorCombo,
                                        Spinner<Double> armorSpinner, Label armorRating,
                                        ComboBox<ShipModule> engineCombo, ComboBox<ShipPowerOption> powerCombo) {
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(8);

        Label nameLbl = new Label(LocalizationCatalog.text("ui.ship_designer.design_name"));
        nameLbl.setTextFill(Color.LIGHTCYAN);
        Label matLbl = new Label(LocalizationCatalog.text("ui.ship_designer.structural_stock"));
        matLbl.setTextFill(Color.LIGHTCYAN);
        Label armorLbl = new Label(LocalizationCatalog.text("ui.ship_designer.armor_material_thickness"));
        armorLbl.setTextFill(Color.LIGHTCYAN);
        Label engineLbl = new Label(LocalizationCatalog.text("ui.ship_designer.propulsion_drive"));
        engineLbl.setTextFill(Color.LIGHTCYAN);

        grid.add(nameLbl, 0, 0);
        grid.add(nameField, 1, 0);
        grid.add(matLbl, 0, 1);
        grid.add(matCombo, 1, 1);
        grid.add(armorLbl, 2, 1);
        grid.add(new HBox(5, armorCombo, armorSpinner, armorRating), 3, 1);
        grid.add(engineLbl, 0, 2);
        grid.add(engineCombo, 1, 2);
        Label powerLbl = new Label(LocalizationCatalog.text("ui.ship_designer.electrical_power"));
        powerLbl.setTextFill(Color.LIGHTCYAN);
        grid.add(powerLbl, 2, 2);
        grid.add(powerCombo, 3, 2);
        return grid;
    }

    static Label armorRatingLabel(ComboBox<String> material, Spinner<Double> thickness) {
        var label = new Label();
        label.setId("ship-armor-rating");
        label.setTextFill(Color.LIGHTCYAN);
        Runnable refresh = () -> {
            if (material.getValue() == null || thickness.getValue() == null) {
                label.setText("");
                return;
            }
            String materialId = material.getValue();
            double thicknessCm = thickness.getValue();
            label.setText(LocalizationCatalog.format("ui.ship_designer.armor_material_profile",
                    com.spaceconquest.engine.ArmorRating.calculate(materialId, 1),
                    com.spaceconquest.engine.ArmorRating.densityRatio(materialId),
                    com.spaceconquest.engine.ArmorRating.calculate(materialId, thicknessCm),
                    com.spaceconquest.engine.ArmorRating.massKgPerSquareMeter(materialId, thicknessCm)));
        };
        material.valueProperty().addListener((observable, old, selected) -> refresh.run());
        thickness.valueProperty().addListener((observable, old, selected) -> refresh.run());
        refresh.run();
        return label;
    }

    static ComboBox<String> armorMaterialChoice() {
        var materials = new ComboBox<String>();
        materials.getItems().addAll(com.spaceconquest.engine.ArmorRating.knownMaterialIds());
        materials.setConverter(materialConverter(materials));
        String defaultArmor = com.spaceconquest.engine.ArmorRating.defaultMaterialId();
        if (materials.getItems().contains(defaultArmor)) materials.setValue(defaultArmor);
        else if (!materials.getItems().isEmpty()) materials.setValue(materials.getItems().getFirst());
        return materials;
    }

    static ComboBox<String> armorMaterialChoice(com.spaceconquest.engine.GameState state, String ownerId) {
        var materials = new ComboBox<String>();
        materials.getItems().addAll(com.spaceconquest.engine.ArmorRating.availableMaterialIds(state, ownerId));
        materials.setConverter(materialConverter(materials));
        String defaultArmor = com.spaceconquest.engine.ArmorRating.defaultMaterialId();
        if (materials.getItems().contains(defaultArmor)) materials.setValue(defaultArmor);
        else if (!materials.getItems().isEmpty()) materials.setValue(materials.getItems().getFirst());
        return materials;
    }

    private VBox createWorkbenchStatsBox(ShipDesignValidator.ValidationResult valRes) {
        VBox statsBox = new VBox(6);
        statsBox.setPadding(new Insets(8));
        statsBox.setStyle("-fx-background-color: rgba(10, 20, 40, 0.6); -fx-background-radius: 6;");

        Text integrityLabel = new Text(LocalizationCatalog.format("ui.ship_designer.structural_integrity",
                valRes.structuralIntegrity(), ShipDesignValidator.MIN_STRUCTURAL_INTEGRITY_THRESHOLD,
                LocalizationCatalog.text(valRes.structuralIntegrity() >= ShipDesignValidator.MIN_STRUCTURAL_INTEGRITY_THRESHOLD
                        ? "ui.common.passed" : "ui.common.failed")));
        integrityLabel.setFill(valRes.structuralIntegrity() >= ShipDesignValidator.MIN_STRUCTURAL_INTEGRITY_THRESHOLD ? Color.LIGHTGREEN : Color.RED);

        Text powerLabel = new Text(LocalizationCatalog.format("ui.ship_designer.power_balance", valRes.powerBalanceKw()));
        powerLabel.setFill(valRes.powerBalanceKw() >= 0 ? Color.LIGHTGREEN : Color.RED);

        Text thrustLabel = new Text(LocalizationCatalog.format("ui.ship_designer.launch_propulsion",
                valRes.totalThrustN() / 1000.0, valRes.minLaunchThrustRequiredN() / 1000.0,
                LocalizationCatalog.text(valRes.isLaunchCapable()
                        ? "ui.ship_designer.surface_launch_ready" : "ui.ship_designer.orbital_only")));
        thrustLabel.setFill(valRes.isLaunchCapable() ? Color.LIGHTGREEN : Color.ORANGE);
        Text accelerationLabel = new Text(thrustMassAccelerationSummary(valRes));
        accelerationLabel.setId("ship-thrust-mass-acceleration");
        accelerationLabel.setFill(Color.LIGHTCYAN);

        statsBox.getChildren().addAll(integrityLabel, powerLabel, thrustLabel, accelerationLabel);
        return statsBox;
    }

    static String thrustMassAccelerationSummary(com.spaceconquest.engine.ship.ShipDesignValidator.ValidationResult validation) {
        double dryMass = Math.max(1, validation.totalDryMassKg());
        double loadedMass = Math.max(1, validation.totalDryMassKg()
                + validation.maxCargoMassKg() + validation.fuelCapacityKg());
        return LocalizationCatalog.format("ui.ship_designer.thrust_mass_acceleration",
                validation.totalThrustN() / dryMass, validation.totalThrustN() / loadedMass);
    }

    private void refreshWorkbenchStats(VBox statsBox, VBox estimateBox, String role,
                                       String hullMaterialId,
                                       String armorMaterialId, Spinner<Double> armorThickness, String returnProtectionMaterialId,
                                       ShipModule selectedDrive, ShipPowerOption selectedPower, boolean stasisSelected,
                                       String selectedControlModuleId, com.spaceconquest.engine.ship.ShipHullGeometry hullGeometry) {
        statsBox.getChildren().clear();
        estimateBox.getChildren().clear();
        if (selectedDrive == null) {
            estimateBox.getChildren().add(new Label(LocalizationCatalog.text("ui.ship_designer.research_drive")));
            return;
        }
        double armorLimit = com.spaceconquest.engine.ship.HullTechnology.maximumArmorThicknessCm(snapshot,
                playerEmpireId, hullMaterialId, hullCapacityChoice.getValue());
        var armorRange = (javafx.scene.control.SpinnerValueFactory.DoubleSpinnerValueFactory)
                armorThickness.getValueFactory();
        armorRange.setMax(armorLimit);
        if (armorThickness.getValue() > armorLimit)
            armorThickness.getValueFactory().setValue(armorLimit);
        var moduleIds = workbenchModules(selectedDrive.id(), stasisSelected, selectedPower, selectedControlModuleId);
        var specification = new ShipDesignSpecification("preview", "Preview", playerEmpireId,
                role, hullMaterialId, moduleIds, armorMaterialId, armorThickness.getValue(), hullCapacityChoice.getValue(), installationIdentities(moduleIds, "preview"), missionProfileChoice.getValue(),
                "none".equals(returnProtectionMaterialId) ? null : returnProtectionMaterialId, hullGeometry);
        var evaluation = ShipBlueprintFactory.evaluate(snapshot, specification);
        if (evaluation.physics() != null)
            statsBox.getChildren().setAll(createWorkbenchStatsBox(evaluation.physics()).getChildren());
        if (evaluation.physics() != null) {
            var modules = specification.moduleIds().stream().map(ShipComponentCatalog::module)
                    .filter(java.util.Objects::nonNull).map(module -> com.spaceconquest.engine.ship.ShipApplicationProduction
                            .optimize(snapshot, playerEmpireId, module)).toList();
            var power = evaluation.design() == null ? com.spaceconquest.engine.ship.ShipPowerProfile.capture(modules)
                    : evaluation.design().powerProfile();
            statsBox.getChildren().add(createPowerDemandBox(power, modules, evaluation.physics().maxCargoMassKg()));
        }
        if (!evaluation.valid()) {
            estimateBox.getChildren().add(new Label(ShipDesignValidationText.join(evaluation.errors(), "; ")));
            return;
        }
        var manufacturing = evaluation.design().manufacturingProfile();
        ShipConstructionRequirements.Estimate estimate = ShipConstructionRequirements.estimate(evaluation.design());
        long minimumTurns = (long) Math.ceil(estimate.workUnits() / 100.0);
        List<javafx.scene.Node> estimateLines = new ArrayList<>();
        Text estimateHeader = new Text(LocalizationCatalog.text("ui.ship_designer.production_requirements"));
        estimateHeader.setFill(Color.LIGHTBLUE);
        estimateHeader.setFont(Font.font("Verdana", FontWeight.BOLD, 12));
        estimateLines.add(estimateHeader);
        Text work = new Text(LocalizationCatalog.format("ui.ship_designer.production_work",
                estimate.workUnits(), minimumTurns));
        work.setFill(Color.LIGHTCYAN);
        estimateLines.add(work);
        appendArmorAndGeometryPreview(estimateLines, evaluation.design());
        if (manufacturing.stasisCapacity() != null && manufacturing.stasisCapacity() > 0) {
            Text stasis = new Text(LocalizationCatalog.format("ui.ship_designer.stasis_capacity", manufacturing.stasisCapacity()));
            stasis.setFill(Color.LIGHTCYAN);
            estimateLines.add(stasis);
        }
        estimate.materialsKg().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(entry -> {
                    Text material = new Text(String.format("%s: %.0f kg",
                            MaterialDisplayNames.name(entry.getKey()), entry.getValue()));
                    material.setFill(Color.GAINSBORO);
                    estimateLines.add(material);
                });
        Text caveat = new Text(LocalizationCatalog.text("ui.ship_designer.production_caveat"));
        caveat.setFill(Color.LIGHTGRAY);
        estimateLines.add(caveat);
        estimateBox.getChildren().setAll(estimateLines);
    }

    static void appendArmorAndGeometryPreview(List<javafx.scene.Node> rows,
                                              com.spaceconquest.engine.ship.ShipDesign design) {
        var assembly = design.assembly();
        if (assembly != null) {
            double armorMassKg = assembly.armor().materialsKg().getOrDefault(design.armorMaterialId(), 0.0);
            var armorCost = new Label(LocalizationCatalog.format("ui.ship_designer.armor_cost_preview",
                    MaterialDisplayNames.name(design.armorMaterialId()),
                    String.format(java.util.Locale.getDefault(), "%,.0f", armorMassKg),
                    String.format(java.util.Locale.getDefault(), "%,.1f", assembly.armor().workHours())));
            armorCost.setId("ship-armor-cost-preview");
            armorCost.setTextFill(Color.LIGHTCYAN);
            rows.add(armorCost);
            rows.add(new Label(LocalizationCatalog.format("ui.ship_designer.work_breakdown",
                    assembly.frame().workHours(), assembly.armor().workHours(), assembly.returnProtection().workHours(),
                    assembly.installations().stream().mapToDouble(item -> item.production().workHours()).sum(),
                    assembly.integration().workHours())));
            if (assembly.returnProtectionAreaM2() > 0)
                rows.add(new Label(LocalizationCatalog.format("ui.ship_designer.tps_coverage",
                        assembly.returnProtectionAreaM2())));
        }
        if (design.hullGeometry() != null) {
            var geometry = design.hullGeometry();
            rows.add(new Label(LocalizationCatalog.format("ui.ship_designer.hull_envelope",
                    geometry.cylindricalLengthM(), geometry.diameterM(), geometry.noseLengthM(),
                    geometry.internalVolumeM3())));
            rows.add(new Label(LocalizationCatalog.format("ui.ship_designer.armor_coverage",
                    geometry.externalSurfaceAreaM2())));
        }
    }

    private VBox createPowerDemandBox(com.spaceconquest.engine.ship.ShipPowerProfile power,
                                     List<ShipModule> modules, double cargoCapacity) {
        double normal = power.hotelKw() + power.cargoKw() * (cargoCapacity > 0 ? 1 : .1);
        double salvo = modules.stream().mapToDouble(module -> com.spaceconquest.engine.ship.WeaponSalvo.of(module).energyKwh()
                + module.operationalStats().getOrDefault("pointDefenseCapacity", 0.0) * module.operationalStats().getOrDefault("pointDefenseShotKwh", 0.0)).sum();
        double shield = modules.stream().mapToDouble(module -> module.operationalStats().getOrDefault("shieldRechargePointsPerHour", 0.0)
                * module.operationalStats().getOrDefault("shieldRechargeKwhPerPoint", 0.0)).sum();
        double hours = com.spaceconquest.engine.combat.TacticalCombatProcessor.SECONDS_PER_ROUND / 3600;
        double combat = normal + salvo / hours + shield;
        var box = new VBox(4);
        var normalLine = new Text(LocalizationCatalog.format("ui.ship_designer.normal_operations", normal, normal * 24));
        normalLine.setId("designer-normal-power"); normalLine.setFill(Color.LIGHTCYAN);
        var travelLine = new Text(LocalizationCatalog.format("ui.ship_designer.powered_travel", normal + power.driveKw()));
        travelLine.setId("designer-travel-power"); travelLine.setFill(Color.LIGHTCYAN);
        var combatLine = new Text(LocalizationCatalog.format("ui.ship_designer.full_combat", combat,
                combat * hours, com.spaceconquest.engine.combat.TacticalCombatProcessor.SECONDS_PER_ROUND));
        combatLine.setId("designer-combat-power"); combatLine.setFill(Color.LIGHTCYAN);
        var breakdown = new Text(LocalizationCatalog.format("ui.ship_designer.combat_power_breakdown", salvo, shield));
        breakdown.setFill(Color.LIGHTGRAY);
        var propulsion = new Text(LocalizationCatalog.format("ui.ship_designer.combat_with_propulsion", combat + power.driveKw()));
        propulsion.setFill(Color.LIGHTCYAN);
        var supply = new Text(LocalizationCatalog.format("ui.ship_designer.rated_supply",
                power.chemicalKw() + power.fissionKw(), power.solarKw(), power.dischargeKw()));
        supply.setFill(Color.LIGHTGRAY);
        var assumptions = new Text(LocalizationCatalog.text("ui.ship_designer.power_assumptions"));
        assumptions.setFill(Color.LIGHTGRAY); assumptions.setWrappingWidth(620);
        var limits = new Text(LocalizationCatalog.text("ui.ship_designer.power_limits"));
        limits.setFill(Color.LIGHTGRAY); limits.setWrappingWidth(620);
        breakdown.setWrappingWidth(620); supply.setWrappingWidth(620);
        box.getChildren().addAll(normalLine, travelLine, combatLine, breakdown, propulsion, supply, assumptions, limits);
        return box;
    }

    private Button createSaveBlueprintButton(TextField nameField, ComboBox<String> matCombo, ComboBox<String> armorCombo,
                                            Spinner<Double> armorSpinner, ComboBox<String> returnProtectionChoice,
                                            Spinner<Double> hullLengthChoice, Spinner<Double> hullDiameterChoice,
                                            Spinner<Double> hullNoseLengthChoice, CheckBox stasisPod,
                                            ComboBox<ShipModule> engineCombo, ComboBox<ShipPowerOption> powerCombo,
                                            ComboBox<String> controlModuleChoice, ShipDesign editingDesign) {
        Button saveBlueprintBtn = new Button(LocalizationCatalog.text(editingDesign == null
                ? "ui.ship_designer.register_blueprint" : "ui.ship_designer.save_blueprint_changes"));
        saveBlueprintBtn.setStyle("-fx-background-color: #00cec9; -fx-text-fill: black; -fx-font-weight: bold;");
        saveBlueprintBtn.setOnAction(e -> {
            if (engineCombo.getValue() == null) return;
            String id = editingDesign == null ? "design_" + UUID.randomUUID().toString().substring(0, 8)
                    : editingDesign.id();
            var moduleIds = workbenchModules(engineCombo.getValue().id(), stasisPod.isSelected(),
                    powerCombo.getValue(), controlModuleChoice.getValue());
            var specification = new ShipDesignSpecification(id, nameField.getText(), playerEmpireId,
                    "GENERAL_PURPOSE", matCombo.getValue(), moduleIds,
                    armorCombo.getValue(), armorSpinner.getValue(), hullCapacityChoice.getValue(), installationIdentities(moduleIds, id), missionProfileChoice.getValue(),
                    "none".equals(returnProtectionChoice.getValue()) ? null : returnProtectionChoice.getValue(),
                    new com.spaceconquest.engine.ship.ShipHullGeometry(hullLengthChoice.getValue(), hullDiameterChoice.getValue(), hullNoseLengthChoice.getValue()));
            var evaluation = ShipBlueprintFactory.evaluate(snapshot, specification);
            if (!evaluation.valid()) {
                feedbackLabel.setText(LocalizationCatalog.format("ui.ship_designer.blueprint_invalid",
                        ShipDesignValidationText.join(evaluation.errors(), ", ")));
                feedbackLabel.setTextFill(Color.SALMON);
                return;
            }
            ShipDesign newDesign = evaluation.design();

            if (humanController != null) {
                GameCommand command;
                boolean updating = editingDesign != null;
                if (!updating) {
                    command = new DesignShipCommand(specification);
                } else {
                    command = new UpdateShipDesignCommand(specification);
                    editingDesignId = null;
                }
                feedbackLabel.setText(updating
                        ? LocalizationCatalog.text("ui.ship_designer.blueprint_changes_queued")
                        : LocalizationCatalog.text("ui.ship_designer.blueprint_queued"));
                pendingDesigns.put(newDesign.id(), new PendingDesign(newDesign,
                        humanController.stageTrackedCommand(command), updating));
                feedbackLabel.setTextFill(Color.LIGHTGREEN);
                renderContent();
            } else {
                feedbackLabel.setText(LocalizationCatalog.text("ui.ship_designer.queue_unavailable"));
                feedbackLabel.setTextFill(Color.SALMON);
            }
        });
        return saveBlueprintBtn;
    }

    private VBox createRegisteredBlueprintsSection() {
        VBox section = new VBox(10);
        section.setPadding(new Insets(12));
        section.setStyle("-fx-background-color: rgba(20, 35, 60, 0.7); -fx-background-radius: 8; -fx-border-color: #74b9ff; -fx-border-width: 1; -fx-border-radius: 8;");

        Text header = new Text(LocalizationCatalog.format("ui.ship_designer.registry_count", registeredDesigns.size()));
        header.setFill(Color.LIGHTBLUE);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        section.getChildren().add(header);

        if (!pendingDesigns.isEmpty()) {
            Text pendingHeader = new Text(LocalizationCatalog.text("ui.ship_designer.pending_changes"));
            pendingHeader.setFill(Color.LIGHTYELLOW);
            pendingHeader.setFont(Font.font("Verdana", FontWeight.BOLD, 12));
            section.getChildren().add(pendingHeader);
            for (PendingDesign pending : pendingDesigns.values()) {
                Text pendingText = new Text(pending.design().name() + " ["
                        + ShipCapabilityDisplayNames.summary(pending.design()) + "] — pending registration");
                pendingText.setFill(Color.LIGHTYELLOW);
                pendingText.setFont(Font.font("Verdana", 11));
                section.getChildren().add(pendingText);
            }
        }

        if (registeredDesigns.isEmpty()) {
            Text emptyText = new Text(LocalizationCatalog.text("ui.ship_designer.no_blueprints"));
            emptyText.setFill(Color.LIGHTGRAY);
            section.getChildren().add(emptyText);
        } else {
            for (ShipDesign design : registeredDesigns) {
                VBox card = new VBox(4);
                card.setPadding(new Insets(8));
                card.setStyle("-fx-background-color: rgba(15, 25, 45, 0.6); -fx-background-radius: 6;");

                HBox cardHeader = new HBox(10);
                Text nameText = new Text(design.name() + " [" + ShipCapabilityDisplayNames.summary(design) + "]");
                nameText.setFill(Color.WHITE);
                nameText.setFont(Font.font("Verdana", FontWeight.BOLD, 13));

                Text propTag = new Text(LocalizationCatalog.text(design.isProprietaryCorporateDesign()
                        ? "ui.ship_designer.corporate_proprietary" : "ui.ship_designer.public_blueprint"));
                propTag.setFill(design.isProprietaryCorporateDesign() ? Color.GOLD : Color.AQUA);
                propTag.setFont(Font.font("Verdana", 11));

                cardHeader.getChildren().addAll(nameText, propTag);

                Text specs = new Text(LocalizationCatalog.format("ui.ship_designer.blueprint_specs",
                        design.totalDryMassKg(), design.maxCargoMassKg(), design.powerBalanceKw(),
                        design.calculatedStructuralIntegrity(), LocalizationCatalog.text(design.isValidForLaunch()
                                ? "ui.common.yes" : "ui.common.no")));
                specs.setFill(Color.GAINSBORO);
                specs.setFont(Font.font("Verdana", 11));

                card.getChildren().addAll(cardHeader, specs);
                if (playerEmpireId.equals(design.ownerEntityId())
                        && !design.isProprietaryCorporateDesign()) {
                    Button editButton = new Button(LocalizationCatalog.text("ui.ship_designer.edit_design"));
                    editButton.setOnAction(event -> {
                        editingDesignId = design.id();
                        renderContent();
                        scrollPane.setVvalue(0.0);
                    });
                    card.getChildren().add(editButton);
                }
                section.getChildren().add(card);
            }
        }

        return section;
    }

    private HBox createSensorChoice(ShipDesign editing) {
        sensorChoice = new ComboBox<>();
        sensorChoice.getItems().add("none");
        var technologies = snapshot == null ? List.<String>of() : snapshot.empires().stream()
                .filter(empire -> playerEmpireId.equals(empire.id())).map(com.spaceconquest.engine.Empire::unlockedTechIds)
                .findFirst().orElse(List.of());
        com.spaceconquest.engine.ship.SensorModuleCatalog.IDS.stream()
                .filter(id -> com.spaceconquest.engine.ship.SensorModuleCatalog.researched(List.of(id), technologies))
                .forEach(sensorChoice.getItems()::add);
        sensorChoice.setConverter(new StringConverter<>() {
            @Override public String toString(String id) {
                var module = com.spaceconquest.engine.ship.SensorModuleCatalog.module(id);
                return module == null ? LocalizationCatalog.text("ui.ship_designer.no_sensor_module")
                        : ShipModuleDisplayNames.name(module);
            }
            @Override public String fromString(String value) { return sensorChoice.getItems().stream()
                    .filter(id -> toString(id).equals(value)).findFirst().orElse(null); }
        });
        String selected = editing == null ? "none" : editing.equippedModuleIds().stream()
                .filter(id -> com.spaceconquest.engine.ship.SensorModuleCatalog.module(id) != null).findFirst().orElse("none");
        if (!sensorChoice.getItems().contains(selected)) sensorChoice.getItems().add(selected);
        sensorChoice.setValue(selected);
        return new HBox(8, new Label(LocalizationCatalog.text("ui.ship_designer.sensors")), sensorChoice);
    }

    private VBox createCombatChoices(ShipDesign editing) {
        combatChoices.clear(); var rows = new VBox(6);
        var technologies = snapshot == null ? List.<String>of() : snapshot.empires().stream()
                .filter(empire -> playerEmpireId.equals(empire.id())).map(com.spaceconquest.engine.Empire::unlockedTechIds)
                .findFirst().orElse(List.of());
        var hardwareIds = new ArrayList<>(com.spaceconquest.engine.ship.CombatModuleCatalog.IDS);
        hardwareIds.add(com.spaceconquest.engine.ship.ShipRepairModuleCatalog.WORKSHOP);
        hardwareIds.addAll(com.spaceconquest.engine.ship.ShipMiningModuleCatalog.ids());
        for (String id : hardwareIds) {
            int installed = editing == null ? 0 : (int) editing.equippedModuleIds().stream().filter(id::equals).count();
            String applicationId = com.spaceconquest.engine.ship.ShipApplicationProduction.applicationId(id);
            if (installed == 0 && applicationId != null && !technologies.contains(applicationId)) continue;
            if (installed == 0 && (!com.spaceconquest.engine.ship.CombatModuleCatalog.researched(List.of(id), technologies)
                    || !com.spaceconquest.engine.ship.ShipRepairModuleCatalog.researched(List.of(id), technologies)
                    || !com.spaceconquest.engine.ship.ShipMiningModuleCatalog.researched(List.of(id), technologies))) continue;
            var module = ShipComponentCatalog.module(id);
            int capacity = com.spaceconquest.engine.ship.HullTechnology.maximumCapacity(snapshot, playerEmpireId);
            var count = new Spinner<Integer>(0, Math.max(capacity / module.slotCost(), installed), installed); count.setPrefWidth(90);
            if (com.spaceconquest.engine.ship.ShipRepairModuleCatalog.WORKSHOP.equals(id))
                count.setTooltip(new javafx.scene.control.Tooltip(LocalizationCatalog.format(
                        "ui.ship_designer.repair_workshop_help",
                        module.operationalStats().getOrDefault("repairPointsPerDay", 0.0))));
            if (com.spaceconquest.engine.ship.CombatModuleCatalog.application(id) != null)
                count.setTooltip(new javafx.scene.control.Tooltip(CombatModuleDisplayText.description(
                        com.spaceconquest.engine.ship.ShipApplicationProduction.optimize(snapshot, playerEmpireId, module))));
            combatChoices.put(id, count); rows.getChildren().add(new HBox(8, new Label(ShipModuleDisplayNames.name(module) + ":"), count));
        }
        return rows;
    }

    private HBox createColonizationModuleChoice(ShipDesign editing) {
        var owner = snapshot == null ? null : snapshot.empires().stream()
                .filter(empire -> playerEmpireId.equals(empire.id())).findFirst().orElse(null);
        var availableModules = com.spaceconquest.engine.ship.ShipApplicationProduction.technologyModuleIds().stream()
                .filter(id -> {
                    var module = ShipComponentCatalog.module(id);
                    return module != null && module.operationalStats().getOrDefault("colonizationCapacity", 0.0) > 0;
                })
                .filter(id -> {
                    String application = com.spaceconquest.engine.ship.ShipApplicationProduction.applicationId(id);
                    return owner != null && com.spaceconquest.engine.technology.ApplicationProduction
                            .isAvailable(owner, application)
                            && com.spaceconquest.engine.ship.ShipApplicationProduction
                            .moduleRequirementsMet(snapshot, playerEmpireId, List.of(id));
                })
                .toList();
        colonizationModuleId = editing == null ? null : editing.equippedModuleIds().stream()
                .filter(availableModules::contains).findFirst().orElse(null);
        if (colonizationModuleId == null)
            colonizationModuleId = availableModules.stream()
                    .max(java.util.Comparator.comparingInt(id -> ShipComponentCatalog.module(id).manufacturingGrade()))
                    .orElse(null);
        if (colonizationModuleId == null) {
            colonizationModuleCount = null;
            var unavailable = new HBox();
            unavailable.setManaged(false);
            unavailable.setVisible(false);
            return unavailable;
        }
        var module = ShipComponentCatalog.module(colonizationModuleId);
        int installed = editing == null ? 0
                : (int) editing.equippedModuleIds().stream().filter(colonizationModuleId::equals).count();
        int maximum = Math.max(installed, com.spaceconquest.engine.ship.HullTechnology
                .maximumCapacity(snapshot, playerEmpireId) / module.slotCost());
        colonizationModuleCount = new Spinner<>(0, Math.max(0, maximum), installed);
        colonizationModuleCount.setPrefWidth(90);
        var row = new HBox(8, new Label(LocalizationCatalog.text("ui.ship_designer.colonization_modules")
                + " " + ShipModuleDisplayNames.name(module) + ":"), colonizationModuleCount);
        return row;
    }
    private void restoreEditingChoices(ShipDesign editing, TextField name, ComboBox<String> material,
                                       ComboBox<String> armor, Spinner<Double> thickness, ComboBox<ShipModule> engine,
                                       ComboBox<ShipPowerOption> power, CheckBox stasis) {
        if (editing == null) return;
        name.setText(editing.name()); material.setValue(editing.hullMaterialId());
        if (armor.getItems().contains(editing.armorMaterialId())) armor.setValue(editing.armorMaterialId());
        double maxArmorThickness = com.spaceconquest.engine.ship.HullTechnology.maximumArmorThicknessCm(editing.hullFrame());
        thickness.getValueFactory().setValue(Math.clamp(editing.armorThicknessCm(), .5, maxArmorThickness));
        PropulsionCatalog.availableMainDriveIds().stream().filter(editing.equippedModuleIds()::contains).map(PropulsionCatalog::module).findFirst().ifPresent(engine::setValue);
        power.getItems().stream().filter(option -> option.matches(editing.equippedModuleIds())).findFirst().ifPresent(power::setValue);
        stasis.setSelected(editing.equippedModuleIds().contains(PassengerStasis.MODULE_ID));
    }
    private VBox createEquipmentChoices(ShipDesign editing, String tankModuleId) {
        equipmentChoices.clear(); var rows = new VBox(6);
        int capacity = com.spaceconquest.engine.ship.HullTechnology.maximumCapacity(snapshot, playerEmpireId);
        String cargoModuleId = com.spaceconquest.engine.ship.ShipApplicationProduction.highestResearchedModule(
                "pressurized_cargo_holds", snapshot, playerEmpireId);
        if (cargoModuleId == null) cargoModuleId = "mod_cargo_vault";
        if (editing != null) {
            String existingCargo = editing.equippedModuleIds().stream()
                    .filter(id -> "pressurized_cargo_holds".equals(
                            com.spaceconquest.engine.ship.ShipApplicationProduction.applicationId(id)))
                    .filter(id -> ShipComponentCatalog.module(id) != null).findFirst().orElse(null);
            if (existingCargo != null) cargoModuleId = existingCargo;
            var desired = com.spaceconquest.engine.ship.ShipApplicationProduction.tankCapability(tankModuleId);
            String existingTank = editing.equippedModuleIds().stream()
                    .filter(id -> com.spaceconquest.engine.ship.ShipApplicationProduction.tankCapability(id) != null)
                    .filter(id -> desired != null && com.spaceconquest.engine.ship.ShipApplicationProduction
                            .tankCapability(id).acceptsAll(desired.compatiblePropellantMaterialIds()))
                    .findFirst().orElse(null);
            if (existingTank != null) tankModuleId = existingTank;
        }
        for (String id : List.of(cargoModuleId, tankModuleId, ShipComponentCatalog.BATTERY_ID)) {
            var module = ShipComponentCatalog.module(id);
            int installed = editing == null ? 1 : (int) editing.equippedModuleIds().stream().filter(id::equals).count();
            if (com.spaceconquest.engine.ship.ShipApplicationProduction.tankCapability(id) != null
                    && installed == 0) installed = 1;
            var count = new Spinner<Integer>(0, Math.max(installed, capacity / module.slotCost()), installed); count.setPrefWidth(90);
            equipmentChoices.put(id, count); rows.getChildren().add(new HBox(8, new Label(ShipModuleDisplayNames.name(module) + ":"), count));
        }
        return rows;
    }
    private HBox createHullCapacityChoice(ShipDesign editing) {
        int maximum = Math.max(1, com.spaceconquest.engine.ship.HullTechnology.maximumCapacity(snapshot, playerEmpireId));
        int selected = editing == null || editing.hullFrame() == null ? com.spaceconquest.engine.ship.HullTechnology.initialCapacity() : editing.hullFrame().totalSlots();
        hullCapacityChoice = new Spinner<Integer>(1, Math.max(maximum, selected), selected);
        hullCapacityChoice.setPrefWidth(100);
        return new HBox(8, new Label(LocalizationCatalog.text("ui.ship_designer.hull_capacity")), hullCapacityChoice,
                new Label(LocalizationCatalog.format("ui.ship_designer.capacity_limit", maximum)));
    }
    private HBox createHullGeometryChoice(ShipDesign editing, String structuralMaterialId) {
        var frame = com.spaceconquest.engine.ship.HullTechnology.frame(snapshot, playerEmpireId,
                structuralMaterialId, hullCapacityChoice.getValue());
        var geometry = editing != null && editing.hullGeometry() != null ? editing.hullGeometry()
                : frame == null ? com.spaceconquest.engine.ship.HullTechnology.defaultGeometryForCapacity(hullCapacityChoice.getValue())
                : com.spaceconquest.engine.ship.HullTechnology.defaultGeometry(frame);
        hullLengthChoice = new Spinner<>(0.1, 10_000, Math.clamp(geometry.cylindricalLengthM(), 0.1, 10_000), 0.5);
        hullDiameterChoice = new Spinner<>(0.1, 10_000, Math.clamp(geometry.diameterM(), 0.1, 10_000), 0.5);
        hullNoseLengthChoice = new Spinner<>(0.0, 10_000, Math.clamp(geometry.noseLengthM(), 0, 10_000), 0.5);
        hullLengthChoice.setPrefWidth(110); hullDiameterChoice.setPrefWidth(100); hullNoseLengthChoice.setPrefWidth(100);
        String guidance = LocalizationCatalog.text("ui.ship_designer.hull_geometry_guidance");
        hullLengthChoice.setTooltip(new javafx.scene.control.Tooltip(guidance));
        hullDiameterChoice.setTooltip(new javafx.scene.control.Tooltip(guidance));
        hullNoseLengthChoice.setTooltip(new javafx.scene.control.Tooltip(guidance));
        return new HBox(8, new Label(LocalizationCatalog.text("ui.ship_designer.cylinder_length")), hullLengthChoice,
                new Label(LocalizationCatalog.text("ui.ship_designer.diameter")), hullDiameterChoice,
                new Label(LocalizationCatalog.text("ui.ship_designer.nose_length")), hullNoseLengthChoice);
    }
    private void updateReturnProtectionOptions(ComboBox<String> choice, String hullMaterialId) {
        String selected = choice.getValue();
        var options = new ArrayList<String>(); options.add("none");
        var frame = com.spaceconquest.engine.ship.HullTechnology.frame(snapshot, playerEmpireId,
                hullMaterialId, com.spaceconquest.engine.ship.HullTechnology.initialCapacity());
        if (frame != null) {
            var policy = com.spaceconquest.engine.ship.HullTechnology.assemblyTechnology(frame);
            var owner = snapshot == null ? null : snapshot.empires().stream()
                    .filter(empire -> empire.id().equals(playerEmpireId)).findFirst().orElse(null);
            if (policy.returnProtectionMaterialFamily() != null && owner != null
                    && com.spaceconquest.engine.technology.ApplicationProduction.isAvailable(owner,
                    policy.returnProtectionApplicationId()))
                com.spaceconquest.engine.industry.MaterialGradePolicy.catalog().stream()
                        .filter(material -> policy.returnProtectionMaterialFamily().equals(material.gradeFamily()))
                        .map(com.spaceconquest.engine.Material::id).sorted().forEach(options::add);
        }
        choice.getItems().setAll(options);
        choice.setValue(options.contains(selected) ? selected : "none");
    }
    private List<String> installationIdentities(List<String> modules, String designId) {
        var previous = registeredDesigns.stream().filter(design -> design.id().equals(editingDesignId)).findFirst().orElse(null);
        return com.spaceconquest.engine.ship.ShipBlueprintAssembly.identitiesFor(previous, modules, designId);
    }
    private HBox createControlModuleChoice(ShipDesign editing, List<String> unlocked) {
        controlModuleChoice = new ComboBox<>();
        controlModuleChoice.getItems().add("");
        var available = com.spaceconquest.engine.ship.ShipApplicationProduction.controlModuleIds().stream()
                .filter(id -> {
                    String application = com.spaceconquest.engine.ship.ShipApplicationProduction.applicationId(id);
                    return application != null && unlocked.contains(application)
                            && com.spaceconquest.engine.ship.ShipApplicationProduction
                            .moduleRequirementsMet(snapshot, playerEmpireId, List.of(id));
                }).toList();
        controlModuleChoice.getItems().addAll(available);
        controlModuleChoice.setConverter(new StringConverter<>() {
            @Override public String toString(String id) {
                var module = ShipComponentCatalog.module(id);
                return module == null ? LocalizationCatalog.text("ui.ship_designer.none_control_module")
                        : ShipModuleDisplayNames.name(module);
            }
            @Override public String fromString(String value) { return controlModuleChoice.getItems().stream()
                    .filter(id -> toString(id).equals(value)).findFirst().orElse(null); }
        });
        String selected = editing == null ? available.stream().max(java.util.Comparator
                .comparingDouble((String id) -> ShipComponentCatalog.module(id).operationalStats()
                        .getOrDefault("autonomousControl", 0.0))
                .thenComparingInt(id -> ShipComponentCatalog.module(id).manufacturingGrade())).orElse("")
                : editing.equippedModuleIds().stream()
                        .filter(com.spaceconquest.engine.ship.ShipApplicationProduction.controlModuleIds()::contains)
                        .findFirst().orElse("");
        if (!controlModuleChoice.getItems().contains(selected)) controlModuleChoice.getItems().add(selected);
        controlModuleChoice.setValue(selected);
        var label = new Label(LocalizationCatalog.text("ui.ship_designer.control_module"));
        label.setTextFill(Color.LIGHTCYAN);
        return new HBox(8, label, controlModuleChoice);
    }

    private List<String> workbenchModules(String drive, boolean stasis, ShipPowerOption power, String controlModuleId) {
        List<String> modules = new ArrayList<>(ShipComponentCatalog.workbenchModules(drive, stasis, power.primaryId(), power.solarSupport()));
        if (controlModuleId != null && !controlModuleId.isBlank()) modules.add(controlModuleId);
        String compatibleTank = PropulsionCatalog.tankModuleForDrive(drive, snapshot, playerEmpireId);
        for (var entry : equipmentChoices.entrySet()) {
            String applicationId = com.spaceconquest.engine.ship.ShipApplicationProduction.applicationId(entry.getKey());
            if (com.spaceconquest.engine.ship.ShipApplicationProduction.tankCapability(entry.getKey()) != null) {
                if (!entry.getKey().equals(compatibleTank)) continue;
                modules.removeIf(id -> com.spaceconquest.engine.ship.ShipApplicationProduction.tankCapability(id) != null);
            } else if ("pressurized_cargo_holds".equals(applicationId)) {
                modules.removeIf(id -> "pressurized_cargo_holds".equals(
                        com.spaceconquest.engine.ship.ShipApplicationProduction.applicationId(id)));
            } else {
                modules.removeIf(entry.getKey()::equals);
            }
            for (int count = 0; count < entry.getValue().getValue(); count++) modules.add(entry.getKey());
        }
        if (sensorChoice != null && com.spaceconquest.engine.ship.SensorModuleCatalog.module(sensorChoice.getValue()) != null)
            modules.add(sensorChoice.getValue());
        for (var entry : combatChoices.entrySet())
            for (int i = 0; i < entry.getValue().getValue(); i++) modules.add(entry.getKey());
        if (colonizationModuleId != null && colonizationModuleCount != null)
            for (int i = 0; i < colonizationModuleCount.getValue(); i++) modules.add(colonizationModuleId);
        ShipDesign editing = registeredDesigns.stream().filter(design -> design.id().equals(editingDesignId)).findFirst().orElse(null);
        if (editing != null && editing.equippedModuleIds().contains(com.spaceconquest.engine.ship.ChemicalFreighterCatalog.MAIN_TANK)) {
            modules.removeIf(id -> "pressurized_cargo_holds".equals(
                    com.spaceconquest.engine.ship.ShipApplicationProduction.applicationId(id)));
            modules.remove(PropulsionCatalog.FUEL_TANK_MODULE_ID);
            modules.add(com.spaceconquest.engine.ship.ChemicalFreighterCatalog.CARGO_HOLD);
              modules.add(com.spaceconquest.engine.ship.ChemicalFreighterCatalog.MAIN_TANK);
              var ordered = new ArrayList<String>();
              editing.equippedModuleIds().stream().filter(modules::contains).forEach(ordered::add);
              modules.stream().filter(id -> !ordered.contains(id)).forEach(ordered::add);
              modules = ordered;
        }
        if (editing != null && com.spaceconquest.engine.ship.ShipSupplyCatalog.totalCapacity(editing) > 0) {
            modules.removeIf(id -> "pressurized_cargo_holds".equals(
                    com.spaceconquest.engine.ship.ShipApplicationProduction.applicationId(id)));
            editing.equippedModuleIds().stream().filter(id -> com.spaceconquest.engine.ship.ShipSupplyCatalog.STORAGE_IDS.contains(id)
                    || com.spaceconquest.engine.ship.ShipSupplyCatalog.TRANSFER_PUMP.equals(id)
                    || com.spaceconquest.engine.ship.ShipSupplyCatalog.SERVICE_HOLD.equals(id)).forEach(modules::add);
        }
        return List.copyOf(modules);
    }
}
