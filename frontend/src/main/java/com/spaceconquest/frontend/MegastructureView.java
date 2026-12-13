package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.BuildMegastructureCommand;
import com.spaceconquest.engine.megastructure.Megastructure;
import com.spaceconquest.engine.GameState;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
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

/**
 * Interactive UI panel displaying stellar megastructures, construction phases, power generation, gateways and commissioning commands.
 */
public class MegastructureView {

    private VBox root;
    private VBox content;
    private Label feedbackLabel;
    private final Menubar menubar;
    private HumanController humanController;
    private String playerEmpireId = "terran_confederation";
    private final List<Megastructure> megastructures = new ArrayList<>();
    private GameState snapshot = new GameState();

    public MegastructureView(Menubar menubar) {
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
        root.setStyle("-fx-background-color: rgba(22, 16, 40, 0.96); " +
                "-fx-border-color: #9b59b6; -fx-border-width: 2; " +
                "-fx-border-radius: 10; -fx-background-radius: 10;");
        root.setPrefSize(920, 700);

        Text title = new Text(LocalizationCatalog.text("ui.megastructure.title"));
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

        feedbackLabel = new Label(LocalizationCatalog.text("ui.megastructure.ready"));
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

    public void updateData(GameState state) {
        if (state == null) return;
        snapshot = state;
        megastructures.clear();
        megastructures.addAll(state.megastructures());

        if (root.isVisible()) {
            renderContent();
        }
    }

    private void renderContent() {
        content.getChildren().clear();

        // 1. Commission Megastructure Workbench
        content.getChildren().add(createMegastructureWorkbench());

        // 2. Active Megastructures List
        VBox section = new VBox(10);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(35, 25, 55, 0.7); -fx-background-radius: 8; -fx-border-color: #8e44ad; -fx-border-width: 1; -fx-border-radius: 8;");

        Text header = new Text(LocalizationCatalog.text("ui.megastructure.active_header"));
        header.setFill(Color.LIGHTPINK);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        section.getChildren().add(header);

        if (megastructures.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.megastructure.empty"));
            empty.setFill(Color.LIGHTGRAY);
            section.getChildren().add(empty);
        } else {
            for (Megastructure mega : megastructures) {
                VBox card = new VBox(6);
                card.setPadding(new Insets(8));
                card.setStyle("-fx-background-color: rgba(25, 15, 45, 0.6); -fx-background-radius: 6;");

                Text mTitle = new Text(LocalizationCatalog.format("ui.megastructure.item_title", mega.name(),
                        MegastructureDisplayNames.type(mega.type()), EmpireDisplayNames.name(snapshot, mega.ownerEmpireId()),
                        FleetDisplayNames.system(snapshot, mega.systemId())));
                mTitle.setFill(Color.LIGHTGREEN);
                mTitle.setFont(Font.font("Verdana", FontWeight.BOLD, 13));

                Text stageInfo = new Text(LocalizationCatalog.format("ui.megastructure.stage_info",
                        mega.currentStage(), mega.totalStages(), mega.currentStageProgress(), mega.requiredStageProgress(),
                        LocalizationCatalog.text(mega.isOperational() ? "ui.common.yes" : "ui.common.no"),
                        mega.energyYieldKw(), mega.habitableCapacity()));
                stageInfo.setFill(Color.WHITE);
                stageInfo.setFont(Font.font("Verdana", 11));

                card.getChildren().addAll(mTitle, stageInfo);

                if (!mega.materialHarvestYieldKgPerTurn().isEmpty()) {
                    String harvest = mega.materialHarvestYieldKgPerTurn().entrySet().stream()
                            .map(entry -> LocalizationCatalog.format("ui.megastructure.harvest_item",
                                    MaterialDisplayNames.name(entry.getKey()), entry.getValue()))
                            .collect(java.util.stream.Collectors.joining(LocalizationCatalog.text("ui.material.quantity_separator")));
                    Text hText = new Text(LocalizationCatalog.format("ui.megastructure.harvest", harvest));
                    hText.setFill(Color.GOLD);
                    hText.setFont(Font.font("Verdana", 10));
                    card.getChildren().add(hText);
                }

                section.getChildren().add(card);
            }
        }

        content.getChildren().add(section);
    }

    private VBox createMegastructureWorkbench() {
        VBox section = new VBox(10);
        section.setPadding(new Insets(12));
        section.setStyle("-fx-background-color: rgba(35, 25, 55, 0.75); -fx-background-radius: 8; -fx-border-color: #9b59b6; -fx-border-width: 1; -fx-border-radius: 8;");

        Text title = new Text(LocalizationCatalog.text("ui.megastructure.commission_title"));
        title.setFill(Color.LIGHTPINK);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 15));

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(8);

        Label sysLbl = new Label(LocalizationCatalog.text("ui.megastructure.target_system"));
        sysLbl.setTextFill(Color.LIGHTCYAN);
        ComboBox<String> sysCombo = new ComboBox<>();
        snapshot.solarSystems().forEach(system -> sysCombo.getItems().add(system.id()));
        sysCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return FleetDisplayNames.system(snapshot, id); }
            @Override public String fromString(String name) { return snapshot.solarSystems().stream()
                    .filter(system -> FleetDisplayNames.system(snapshot, system.id()).equals(name))
                    .map(com.spaceconquest.engine.SolarSystem::id).findFirst().orElse(null); }
        });
        if (!sysCombo.getItems().isEmpty()) sysCombo.setValue(sysCombo.getItems().getFirst());

        Label typeLbl = new Label(LocalizationCatalog.text("ui.megastructure.type"));
        typeLbl.setTextFill(Color.LIGHTCYAN);
        ComboBox<String> typeCombo = new ComboBox<>();
        typeCombo.getItems().addAll(
                Megastructure.TYPE_DYSON_SWARM,
                Megastructure.TYPE_DYSON_SPHERE,
                Megastructure.TYPE_STAR_LIFTER,
                Megastructure.TYPE_RINGWORLD,
                Megastructure.TYPE_HYPERLANE_GATEWAY,
                Megastructure.TYPE_ORBITAL_HABITAT
        );
        typeCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return MegastructureDisplayNames.type(id); }
            @Override public String fromString(String name) { return typeCombo.getItems().stream()
                    .filter(id -> MegastructureDisplayNames.type(id).equals(name)).findFirst().orElse(null); }
        });
        typeCombo.setValue(Megastructure.TYPE_DYSON_SWARM);

        Button buildBtn = new Button(LocalizationCatalog.text("ui.megastructure.authorize"));
        buildBtn.setStyle("-fx-background-color: #8e44ad; -fx-text-fill: white; -fx-font-weight: bold;");
        buildBtn.setOnAction(e -> {
            if (humanController == null || snapshot == null || sysCombo.getValue() == null) return;
            var command = new BuildMegastructureCommand(playerEmpireId, typeCombo.getValue(), sysCombo.getValue(),
                    "star_" + sysCombo.getValue(), "Megastructure " + typeCombo.getValue());
            if (command.validate(snapshot)) {
                humanController.stageCommand(command);
                showMegastructureQueued(typeCombo.getValue(), sysCombo.getValue());
                return;
            }
            double cash = snapshot.empires().stream().filter(empire -> playerEmpireId.equals(empire.id()))
                    .mapToDouble(com.spaceconquest.engine.Empire::treasuryCredits).findFirst().orElse(0.0);
            double cost = com.spaceconquest.engine.economy.InvestmentProjectPricing.current()
                    .megastructureConstructionCredits();
            double shortfall = Math.max(0.0, cost - cash);
            if (shortfall <= 0.0) return;
            var result = InvestmentLoanConfirmation.offer(humanController, snapshot, "EMPIRE", playerEmpireId,
                    "megastructure_construction", shortfall, command);
            if (result == InvestmentLoanConfirmation.Result.STAGED) showFinancedPurchaseQueued();
            else if (result == InvestmentLoanConfirmation.Result.NO_OFFER) showLoanUnavailable();
        });

        grid.add(sysLbl, 0, 0);
        grid.add(sysCombo, 1, 0);
        grid.add(typeLbl, 2, 0);
        grid.add(typeCombo, 3, 0);

        HBox actions = new HBox(12, buildBtn);
        actions.setAlignment(Pos.CENTER_LEFT);

        section.getChildren().addAll(title, grid, actions);
        return section;
    }

    private void showMegastructureQueued(String type, String systemId) {
        feedbackLabel.setText(LocalizationCatalog.format("ui.megastructure.authorized",
                MegastructureDisplayNames.type(type), FleetDisplayNames.system(snapshot, systemId)));
        feedbackLabel.setTextFill(Color.LIGHTGREEN);
    }

    private void showFinancedPurchaseQueued() {
        feedbackLabel.setText(LocalizationCatalog.text("ui.finance.loan.confirmed"));
        feedbackLabel.setTextFill(Color.LIGHTGREEN);
    }

    private void showLoanUnavailable() {
        feedbackLabel.setText(LocalizationCatalog.text("ui.finance.loan.unavailable"));
        feedbackLabel.setTextFill(Color.SALMON);
    }
}
