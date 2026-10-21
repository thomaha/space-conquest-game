package com.spaceconquest.frontend;

import com.spaceconquest.engine.industry.FacilityManufacturingCapacity;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.BuildFacilityCommand;
import com.spaceconquest.control.command.ExpandFacilityCommand;
import com.spaceconquest.control.command.SetFacilityRecipeCommand;
import com.spaceconquest.control.command.SetSurfaceShipyardStaffingCommand;
import com.spaceconquest.control.command.StartProspectingMissionCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.industry.FacilityExpansionProject;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.ship.ShipyardWorkCapacity;
import com.spaceconquest.engine.industry.refinement.RefinementProcessor;
import com.spaceconquest.engine.industry.refinement.RefinementRecipe;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.ListView;
import javafx.scene.control.ListCell;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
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
 * Snapshot-driven industry browsers with queued construction, expansion and survey commands.
 */
public class IndustryView {
    private VBox root;
    private VBox content;
    private Label feedbackLabel;
    private final Menubar menubar;
    private HumanController humanController;
    private GameState snapshot;
    private String playerEmpireId = "terran_confederation";
    private final List<IndustrialFacility> facilities = new ArrayList<>();
    private final List<FacilityExpansionProject> expansionProjects = new ArrayList<>();
    private final java.util.Set<String> expandedInspections = new java.util.HashSet<>();
    private int activeTab;
    private String facilitySite = "All locations", facilitySearch = "", selectedFacility = "";
    private final FactoryBuildBrowser.Selection buildSelection = new FactoryBuildBrowser.Selection();

    public IndustryView(Menubar menubar) {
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

        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: rgba(10, 18, 38, 0.96); " +
                "-fx-border-color: #a29bfe; -fx-border-width: 2; " +
                "-fx-border-radius: 10; -fx-background-radius: 10;");
        root.setPrefSize(920, 700);

        Text title = new Text("Industry");
        title.setFill(Color.WHITE);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 22));

        Button closeButton = new Button("Close");
        closeButton.setStyle("-fx-background-color: #c0392b; -fx-text-fill: white; -fx-font-weight: bold;");
        closeButton.setOnAction(e -> hide());

        HBox header = new HBox(title);
        header.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(title, Priority.ALWAYS);

        javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        header.getChildren().addAll(spacer, closeButton);

        feedbackLabel = new Label("Ready | Commission facilities or initiate prospecting surveys.");
        feedbackLabel.setTextFill(Color.LIGHTCYAN);
        feedbackLabel.setFont(Font.font("Verdana", 11));

        VBox.setVgrow(content, Priority.ALWAYS);
        root.getChildren().addAll(header, feedbackLabel, content);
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
        facilities.clear();
        if (state != null) facilities.addAll(state.industrialFacilities());

        expansionProjects.clear();
        if (state != null) expansionProjects.addAll(state.expansionProjects());

        if (root.isVisible()) {
            renderContent();
        }
    }

    private void renderContent() {
        content.getChildren().clear();
        var tabs = new TabPane(); tabs.setId("industry-tabs"); tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        String[] titles = {"Existing factories", "Build factories", "Construction projects", "Infrastructure and supply"};
        for (String title : titles) tabs.getTabs().add(new Tab(title));
        Runnable render = () -> {
            activeTab = tabs.getSelectionModel().getSelectedIndex(); var tab = tabs.getTabs().get(activeTab);
            if (tab.getContent() != null) return;
            switch (activeTab) {
                case 0 -> tab.setContent(createExistingBrowser());
                case 1 -> tab.setContent(FactoryBuildBrowser.create(snapshot, playerEmpireId, () -> snapshot,
                        command -> { if (humanController != null) humanController.stageCommand(command); }, buildSelection));
                case 2 -> tab.setContent(createExpansionSection());
                default -> {
                    var section = new VBox(12, createConstructionWorkbench(), SupplyInvestmentStatusCard.create(
                            snapshot, playerEmpireId, () -> snapshot, expandedInspections));
                    var scroll = new ScrollPane(section); scroll.setFitToWidth(true); scroll.setStyle("-fx-background: #101b30; -fx-background-color: transparent;"); tab.setContent(scroll);
                }
            }
        };
        tabs.getSelectionModel().select(activeTab);
        tabs.getSelectionModel().selectedIndexProperty().addListener((o, old, value) -> render.run());
        render.run(); VBox.setVgrow(tabs, Priority.ALWAYS); content.getChildren().add(tabs);
    }

    private VBox createExistingBrowser() {
        var section = new VBox(10); section.setId("industry-existing");
        var sites = new ComboBox<String>(); sites.setId("industry-location"); sites.getItems().add("All locations");
        var owned = facilities.stream().filter(f -> affiliated(f.ownerEntityId())).toList();
        owned.stream().map(IndustrialFacility::planetId).distinct().sorted().forEach(sites.getItems()::add);
        sites.setValue(sites.getItems().contains(facilitySite) ? facilitySite : "All locations");
        var search = new TextField(facilitySearch); search.setId("industry-search"); search.setPromptText("Find an existing factory");
        var count = new Label(); count.setId("industry-factory-count"); count.setTextFill(Color.LIGHTCYAN);
        var list = new ListView<IndustrialFacility>(); list.setId("industry-factory-list"); list.setMinWidth(220);
        list.setStyle("-fx-control-inner-background: #15233b;");
        list.setCellFactory(view -> new ListCell<>() {
            @Override protected void updateItem(IndustrialFacility item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : com.spaceconquest.engine.industry.IndustryRecipeCatalog.applicationName(item.applicationId())
                        + "\n" + item.planetId() + " | " + (item.tier() == 0 ? "Under construction" : item.isUndergoingExpansion() ? "Expanding" : "Installed"));
            }
        });
        var details = new VBox(10); details.setId("industry-factory-details");
        var scroll = new ScrollPane(details); scroll.setFitToWidth(true); scroll.setStyle("-fx-background: #101b30; -fx-background-color: transparent;");
        var split = new SplitPane(list, scroll); split.setDividerPositions(.34); VBox.setVgrow(split, Priority.ALWAYS);
        list.getSelectionModel().selectedItemProperty().addListener((o, old, selected) -> {
            if (selected != null) { selectedFacility = selected.id(); details.getChildren().setAll(createFacilitiesSection(selected)); }
        });
        Runnable filter = () -> {
            facilitySite = sites.getValue(); facilitySearch = search.getText();
            String query = facilitySearch.strip().toLowerCase(java.util.Locale.ROOT);
            var rows = owned.stream().filter(f -> "All locations".equals(facilitySite) || f.planetId().equals(facilitySite))
                    .filter(f -> (com.spaceconquest.engine.industry.IndustryRecipeCatalog.applicationName(f.applicationId()) + " "
                            + f.applicationId() + " " + f.id() + " " + f.planetId()).toLowerCase(java.util.Locale.ROOT).contains(query))
                    .sorted(java.util.Comparator.comparing(IndustrialFacility::applicationId).thenComparing(IndustrialFacility::id)).toList();
            list.getItems().setAll(rows); count.setText(rows.size() + " shown / " + owned.size() + " empire facilities");
            list.getSelectionModel().select(rows.stream().filter(f -> f.id().equals(selectedFacility)).findFirst().orElse(null));
            if (list.getSelectionModel().getSelectedItem() == null && !rows.isEmpty()) list.getSelectionModel().selectFirst();
            if (rows.isEmpty()) details.getChildren().setAll(FactoryBuildBrowser.label("No matching factories. Open Build factories to construct one."));
        };
        sites.valueProperty().addListener((o, old, value) -> filter.run()); search.textProperty().addListener((o, old, value) -> filter.run());
        section.getChildren().addAll(new HBox(8, FactoryBuildBrowser.label("Location"), sites, count), search, split); filter.run(); return section;
    }
    private boolean affiliated(String owner) {
        return playerEmpireId.equals(owner) || snapshot != null && snapshot.corporations().stream()
                .anyMatch(c -> c.id().equals(owner) && c.empireId().equals(playerEmpireId));
    }

    private VBox createConstructionWorkbench() {
        VBox section = new VBox(10);
        section.setPadding(new Insets(12));
        section.setStyle("-fx-background-color: rgba(25, 45, 75, 0.75); -fx-background-radius: 8; -fx-border-color: #00cec9; -fx-border-width: 1; -fx-border-radius: 8;");
        Text title = new Text("Infrastructure services and geological surveys");
        title.setFill(Color.AQUA);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(8);
        Label planetLbl = new Label("Target planet:");
        planetLbl.setTextFill(Color.LIGHTCYAN);
        ComboBox<String> planetCombo = new ComboBox<>();
        if (snapshot != null) snapshot.commercialHubs().stream().map(com.spaceconquest.engine.CommercialHub::entityId).distinct().sorted().forEach(planetCombo.getItems()::add);
        planetCombo.getSelectionModel().selectFirst();
        Label appLbl = new Label("Facility application:");
        appLbl.setTextFill(Color.LIGHTCYAN);
        ComboBox<String> appCombo = new ComboBox<>();
        com.spaceconquest.engine.ship.ShipyardTechnology.allYards().entrySet().stream().filter(e -> e.getValue().surface()).map(java.util.Map.Entry::getKey).sorted().forEach(appCombo.getItems()::add);
        com.spaceconquest.engine.logistics.InfrastructureService.all().entrySet().stream().filter(e -> e.getValue().capability().mode() != com.spaceconquest.engine.logistics.LaunchService.Mode.SPACE_ELEVATOR).map(java.util.Map.Entry::getKey).sorted().forEach(appCombo.getItems()::add);
        appCombo.getSelectionModel().selectFirst();
        appCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return com.spaceconquest.engine.industry.IndustryRecipeCatalog.applicationName(id); }
            @Override public String fromString(String value) { return value; }
        });
        Label profLbl = new Label("Worker profession:");
        profLbl.setTextFill(Color.LIGHTCYAN);
        ComboBox<String> profCombo = new ComboBox<>();
        profCombo.getItems().add("industrial_worker");
        com.spaceconquest.engine.industry.PowerPlantCatalog.all().values().stream()
                .map(com.spaceconquest.engine.industry.PowerPlantCatalog.Plant::workerProfessionId).distinct().sorted()
                .filter(id -> !profCombo.getItems().contains(id)).forEach(id -> profCombo.getItems().add(id));
        com.spaceconquest.engine.industry.IndustryRecipeCatalog.all().stream()
                .map(recipe -> com.spaceconquest.engine.industry.ProductionWork.definition(recipe.applicationId()))
                .filter(java.util.Objects::nonNull).map(work -> work.equipment().operatorProfession()).distinct().sorted()
                .filter(id -> !profCombo.getItems().contains(id)).forEach(id -> profCombo.getItems().add(id));
        profCombo.setValue("industrial_worker");
        appCombo.valueProperty().addListener((observable, previous, selected) -> {
            var service = com.spaceconquest.engine.logistics.InfrastructureService.find(selected); if (service != null) profCombo.setValue(service.capability().professionId());
            var yard = com.spaceconquest.engine.ship.ShipyardTechnology.yard(selected);
            if (yard != null) profCombo.setValue(yard.professionId());
            var plant = com.spaceconquest.engine.industry.PowerPlantCatalog.find(selected);
            if (plant != null) profCombo.setValue(plant.workerProfessionId());
            var work = com.spaceconquest.engine.industry.ProductionWork.definition(selected);
            if (work != null) profCombo.setValue(work.equipment().operatorProfession());
        });
        Label tierLbl = new Label("Facility tier:");
        tierLbl.setTextFill(Color.LIGHTCYAN);
        Spinner<Integer> tierSpinner = new Spinner<>(1, 4, 1);
        tierSpinner.setPrefWidth(70);
        Button buildBtn = new Button("Order facility construction");
        buildBtn.setStyle("-fx-background-color: #0984e3; -fx-text-fill: white; -fx-font-weight: bold;");
        buildBtn.setOnAction(e -> {
            if (humanController != null) {
                humanController.stageCommand(new BuildFacilityCommand(
                        playerEmpireId, planetCombo.getValue(), appCombo.getValue(), profCombo.getValue(), tierSpinner.getValue()
                ));
                feedbackLabel.setText("Dispatched construction order for " + appCombo.getValue() + " on " + planetCombo.getValue().toUpperCase());
                feedbackLabel.setTextFill(Color.LIGHTGREEN);
            }
        });
        Button prospectBtn = new Button("Establish survey team");
        prospectBtn.setStyle("-fx-background-color: #6c5ce7; -fx-text-fill: white; -fx-font-weight: bold;");
        prospectBtn.setOnAction(e -> {
            if (humanController != null) {
                humanController.stageCommand(new StartProspectingMissionCommand(
                        planetCombo.getValue(), playerEmpireId
                ));
                feedbackLabel.setText("Requested a funded standing survey team on " + planetCombo.getValue().toUpperCase());
                feedbackLabel.setTextFill(Color.LIGHTGREEN);
            }
        });
        grid.add(planetLbl, 0, 0);
        grid.add(planetCombo, 1, 0);
        grid.add(appLbl, 2, 0);
        grid.add(appCombo, 3, 0);
        grid.add(profLbl, 0, 1);
        grid.add(profCombo, 1, 1);
        grid.add(tierLbl, 2, 1);
        grid.add(tierSpinner, 3, 1);
        HBox actions = new HBox(12, buildBtn, prospectBtn);
        actions.setAlignment(Pos.CENTER_LEFT);
        section.getChildren().addAll(title, grid, actions);
        return section;
    }
    private VBox createFacilitiesSection(IndustrialFacility selected) {
        VBox section = new VBox(8);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(20, 35, 60, 0.7); -fx-background-radius: 8; -fx-border-color: #a29bfe; -fx-border-width: 1; -fx-border-radius: 8;");
        Text header = new Text("Selected facility");
        header.setFill(Color.MEDIUMPURPLE);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        section.getChildren().add(header);
        if (selected == null) {
            Text empty = new Text("No industrial manufacturing or refining facilities constructed.");
            empty.setFill(Color.LIGHTGRAY);
            section.getChildren().add(empty);
        } else {
            for (IndustrialFacility fac : List.of(selected)) {
                VBox card = new VBox(6);
                card.setPadding(new Insets(8));
                card.setStyle("-fx-background-color: rgba(15, 25, 45, 0.6); -fx-background-radius: 6;");
                HBox topRow = new HBox(10);
                topRow.setAlignment(Pos.CENTER_LEFT);
                var installed = com.spaceconquest.engine.industry.DevelopedFactory.installation(fac);
                Label facTitle = new Label(com.spaceconquest.engine.industry.IndustryRecipeCatalog.applicationName(fac.applicationId())
                        + "\n" + fac.planetId() + " | " + (installed == null ? "Tier " + fac.tier() : "Generation " + installed.sophistication() + "; size " + installed.size())
                        + "\n" + fac.allocatedWorkers() + " " + fac.workerProfessionId() + " | " + fac.ownershipType());
                facTitle.setWrapText(true); facTitle.setMaxWidth(Double.MAX_VALUE); facTitle.setTextFill(Color.WHITE);
                facTitle.setFont(Font.font("Verdana", FontWeight.BOLD, 12));
                HBox.setHgrow(facTitle, Priority.ALWAYS);
                Button upgradeBtn = new Button(installed == null ? "Upgrade tier (+1)" : "Expand factory");
                upgradeBtn.setStyle("-fx-background-color: #fdcb6e; -fx-text-fill: black; -fx-font-weight: bold; -fx-font-size: 10px;");
                upgradeBtn.setOnAction(e -> {
                    if (installed != null) {
                        buildSelection.application = fac.applicationId(); buildSelection.site = fac.planetId(); buildSelection.target = fac.id();
                        buildSelection.filter = "All facilities"; buildSelection.search = "";
                        buildSelection.type = "All types";
                        buildSelection.generation = installed.sophistication(); buildSelection.size = Math.min(10, installed.size() + 1);
                        activeTab = 1; renderContent(); return;
                    }
                    if (humanController != null) {
                        humanController.stageCommand(new ExpandFacilityCommand(
                                fac.id(), fac.tier() + 1, 5000.0
                        ));
                        feedbackLabel.setText("Dispatched upgrade order for facility " + fac.id() + " to Tier " + (fac.tier() + 1));
                        feedbackLabel.setTextFill(Color.LIGHTGREEN);
                    }
                });
                boolean projectActive = expansionProjects.stream()
                        .anyMatch(project -> fac.id().equals(project.facilityId()));
                upgradeBtn.setDisable(projectActive || !playerEmpireId.equals(fac.ownerEntityId()) || installed != null && installed.size() == 10
                        || snapshot.spaceElevators().stream().anyMatch(e -> e.id().equals(fac.id())));
                topRow.getChildren().add(facTitle);
                if (com.spaceconquest.engine.industry.DevelopedFactory.installation(fac) == null && !com.spaceconquest.engine.ship.ShipyardTechnology.isSurface(fac.applicationId())
                        && com.spaceconquest.engine.logistics.InfrastructureService.find(fac.applicationId()) == null) {
                    ComboBox<String> recipeCombo = new ComboBox<>();
                    for (RefinementRecipe rec : RefinementProcessor.STANDARD_RECIPES) {
                        recipeCombo.getItems().add(rec.id());
                    }
                    recipeCombo.setValue(RefinementProcessor.STANDARD_RECIPES.getFirst().id());
                    recipeCombo.setStyle("-fx-font-size: 10px;");
                    Button recipeBtn = new Button("Set recipe");
                    recipeBtn.setStyle("-fx-background-color: #00b894; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 10px;");
                    recipeBtn.setOnAction(e -> {
                        if (humanController != null) {
                            String selectedRecipe = recipeCombo.getValue();
                            humanController.stageCommand(new SetFacilityRecipeCommand(
                                    fac.id(), selectedRecipe
                            ));
                            feedbackLabel.setText("Updated active manufacturing recipe for facility " + fac.id() + " to " + selectedRecipe);
                            feedbackLabel.setTextFill(Color.LIGHTGREEN);
                        }
                    });
                    topRow.getChildren().addAll(recipeCombo, recipeBtn);
                }
                topRow.getChildren().add(upgradeBtn);
                Text facStatus = new Text(String.format("  Throughput multiplier: %.2fx | Expansion status: %s",
                        fac.getEffectiveThroughputMultiplier() * (installed == null ? 1 : com.spaceconquest.engine.industry.FactorySizing.multiplier(installed.size())),
                        fac.isUndergoingExpansion() ? "Expansion in progress" : "Installed capacity"));
                facStatus.setFill(fac.isUndergoingExpansion() ? Color.ORANGE : Color.LIGHTGREEN);
                facStatus.setFont(Font.font("Verdana", 11));
                facStatus.wrappingWidthProperty().bind(card.widthProperty().subtract(20));
                card.getChildren().addAll(topRow, facStatus);
                if (com.spaceconquest.engine.logistics.InfrastructureService.find(fac.applicationId()) != null)
                    card.getChildren().add(new LaunchServiceStatusCard(snapshot, fac, playerEmpireId, humanController));
                Text complexity = new Text("  Manufacturing complexity: "
                        + FacilityManufacturingCapacity.required(snapshot, fac.ownerEntityId(), fac.applicationId())
                        + " required / " + FacilityManufacturingCapacity.available(fac.applicationId(), fac.tier())
                        + " available" + (FacilityManufacturingCapacity.canOperate(snapshot, fac) ? "" : " | Production paused"));
                complexity.setFill(FacilityManufacturingCapacity.canOperate(snapshot, fac) ? Color.LIGHTCYAN : Color.ORANGE);
                complexity.wrappingWidthProperty().bind(card.widthProperty().subtract(20));
                card.getChildren().add(complexity);
                if (com.spaceconquest.engine.ship.ShipyardTechnology.isSurface(fac.applicationId())) {
                    card.getChildren().addAll(createSurfaceShipyardStatus(fac));
                    if (playerEmpireId.equals(fac.ownerEntityId())) {
                        card.getChildren().add(createShipyardStaffingControls(fac));
                    }
                }
                section.getChildren().add(card);
            }
        }
        return section;
    }

    private List<javafx.scene.Node> createSurfaceShipyardStatus(IndustrialFacility facility) {
        List<javafx.scene.Node> nodes = new ArrayList<>();
        FacilityExpansionProject project = expansionProjects.stream()
                .filter(item -> facility.id().equals(item.facilityId()))
                .findFirst().orElse(null);
        if (project != null) {
            String phase = facility.tier() == 0 ? "Shipyard construction" : "Shipyard tier upgrade";
            ProgressBar progress = new ProgressBar(project.getProgressPercentage() / 100.0);
            progress.setPrefWidth(220);
            double requiredKg = project.requiredMaterialsKg().values().stream()
                    .mapToDouble(Double::doubleValue).sum();
            double consumedKg = project.consumedMaterialsKg().values().stream()
                    .mapToDouble(Double::doubleValue).sum();
            Text progressText = new Text(String.format(
                    "%s: %.0f%% | work %.0f / %.0f units | materials %.0f / %.0f kg",
                    phase, project.getProgressPercentage(), project.accumulatedWorkHours(),
                    project.requiredWorkHours(), consumedKg, requiredKg));
            progressText.setFill(Color.LIGHTCYAN);
            progressText.setFont(Font.font("Verdana", 11));
            HBox progressRow = new HBox(8, progress, progressText);
            progressRow.setAlignment(Pos.CENTER_LEFT);
            nodes.add(progressRow);
            if (facility.tier() == 0) {
                Text materials = new Text("Shipyard becomes operational when its tier 1 construction project completes.");
                materials.setFill(Color.LIGHTYELLOW);
                materials.setFont(Font.font("Verdana", 11));
                nodes.add(materials);
            }
        }

        if (snapshot == null) {
            Text workforce = new Text(String.format("Staffing after completion: %d %s assigned",
                    facility.allocatedWorkers(), displayProfession(facility.workerProfessionId())));
            workforce.setFill(Color.GAINSBORO);
            workforce.setFont(Font.font("Verdana", 11));
            nodes.add(workforce);
            return nodes;
        }

        String systemId = ConstructionMaterials.systemForBody(snapshot, facility.planetId());
        ShipyardWorkCapacity.Profile profile = systemId == null ? null
                : ShipyardWorkCapacity.forYard(snapshot, facility.ownerEntityId(), systemId,
                facility.planetId());
        if (profile == null || "Unavailable".equals(profile.yardType())) {
            return nodes;
        }
        if (facility.tier() == 0) {
            Text pending = new Text("Yard is not operational until tier 1 construction completes.");
            pending.setFill(Color.LIGHTYELLOW);
            pending.setFont(Font.font("Verdana", 11));
            nodes.add(pending);
        } else {
            Text rate = new Text(String.format(
                    "Surface yard capacity: tier %d | %.0f current base work-hours/day | %.1f effective work-hours/day%s",
                    facility.tier(), profile.baseWorkPerDay(), profile.workPerDay(),
                    facility.isUndergoingExpansion() ? " (50% expansion throttle applied)" : ""));
            rate.setFill(profile.workPerDay() > 0.0 ? Color.LIGHTCYAN : Color.LIGHTYELLOW);
            rate.setFont(Font.font("Verdana", 11));
            nodes.add(rate);
        }
        profile.staffingByProfession().values().forEach(staff -> {
            long assignable = ShipyardWorkCapacity.assignableWorkers(snapshot, facility);
            Text staffing = new Text(String.format(
                    "Staffing: %,d paid / %,d required %s; %,d jobs allocated (%.0f%% filled); maximum assignable: %,d%s",
                    staff.filledWorkers(), staff.requiredWorkers(),
                    displayProfession(staff.professionId()), facility.allocatedWorkers(),
                    staff.filledFraction() * 100.0,
                    assignable, profile.isFullyStaffed() ? " — fully staffed" : " — understaffed"));
            staffing.setFill(staff.filledFraction() >= 0.999 ? Color.LIGHTGREEN : Color.LIGHTYELLOW);
            staffing.setFont(Font.font("Verdana", 11));
            nodes.add(staffing);
        });
        snapshot.industryAccounts().stream()
                .filter(account -> facility.id().equals(account.facilityId()))
                .findFirst().ifPresent(account -> {
                    Text payroll = new Text(String.format("Last daily payroll: %.2f credits",
                            account.wageCostsCredits()));
                    payroll.setFill(Color.GAINSBORO);
                    payroll.setFont(Font.font("Verdana", 11));
                    nodes.add(payroll);
                });
        return nodes;
    }

    private HBox createShipyardStaffingControls(IndustrialFacility facility) {
        long assignable = ShipyardWorkCapacity.assignableWorkers(snapshot, facility);
        int maximum = (int) Math.clamp(assignable,
                (long) facility.allocatedWorkers(), (long) Integer.MAX_VALUE);
        Spinner<Integer> workers = new Spinner<>(0, maximum, facility.allocatedWorkers());
        workers.setEditable(true);
        workers.setPrefWidth(105);
        Button apply = new Button("Set assigned workers");
        apply.setOnAction(event -> {
            if (humanController == null) return;
            int requested = workers.getValue();
            humanController.stageCommand(new SetSurfaceShipyardStaffingCommand(
                    playerEmpireId, facility.id(), requested));
            feedbackLabel.setText("Staffing order staged: " + requested + " "
                    + displayProfession(facility.workerProfessionId()) + " for " + facility.id());
            feedbackLabel.setTextFill(Color.LIGHTGREEN);
        });
        Label label = new Label("Assigned workers:");
        label.setTextFill(Color.LIGHTCYAN);
        Label availability = new Label(String.format("Maximum assignable: %,d", assignable));
        availability.setTextFill(Color.GAINSBORO);
        HBox row = new HBox(8, label, workers, apply, availability);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private String displayProfession(String professionId) {
        return professionId == null || professionId.isBlank()
                ? "industrial worker" : professionId.replace('_', ' ');
    }

    private VBox createExpansionSection() {
        var section = new VBox(10); section.setId("industry-projects");
        var rows = expansionProjects.stream().filter(project -> facilities.stream()
                .anyMatch(f -> f.id().equals(project.facilityId()) && affiliated(f.ownerEntityId()))).toList();
        section.getChildren().add(FactoryBuildBrowser.label(rows.size() + " active construction and expansion projects"));
        var list = new ListView<FacilityExpansionProject>(); list.setId("industry-project-list"); list.getItems().setAll(rows);
        list.setStyle("-fx-control-inner-background: #15233b;");
        list.setCellFactory(view -> new ListCell<>() {
            @Override protected void updateItem(FacilityExpansionProject project, boolean empty) {
                super.updateItem(project, empty);
                setText(empty || project == null ? null : project.facilityId() + " | " + String.format("%.0f%%", project.getProgressPercentage()));
            }
        });
        var detail = new VBox(8); var scroll = new ScrollPane(detail); scroll.setFitToWidth(true); scroll.setStyle("-fx-background: #101b30; -fx-background-color: transparent;");
        var split = new SplitPane(list, scroll); split.setDividerPositions(.34); VBox.setVgrow(split, Priority.ALWAYS);
        list.getSelectionModel().selectedItemProperty().addListener((o, old, project) -> {
            if (project == null) return;
            var installed = project.targetEquipment() == null ? null : project.targetEquipment().installation();
            String target = installed == null ? "Tier " + project.targetTier() : "Generation " + installed.sophistication() + "; size " + installed.size();
            detail.getChildren().setAll(FactoryBuildBrowser.label(project.facilityId() + " | " + target),
                    new ProgressBar(project.getProgressPercentage() / 100),
                    FactoryBuildBrowser.label(String.format("Work: %.0f / %.0f units", project.accumulatedWorkHours(), project.requiredWorkHours())),
                    FactoryBuildBrowser.label("Materials incorporated / required:"));
            new java.util.TreeMap<>(project.requiredMaterialsKg()).forEach((id, kg) -> detail.getChildren().add(FactoryBuildBrowser.label(
                    id.replace('_', ' ') + ": " + project.consumedMaterialsKg().getOrDefault(id, 0.0) + " / " + kg + " kg")));
        });
        if (rows.isEmpty()) detail.getChildren().add(FactoryBuildBrowser.label("No active construction projects."));
        else list.getSelectionModel().selectFirst();
        section.getChildren().add(split); return section;
    }
}
