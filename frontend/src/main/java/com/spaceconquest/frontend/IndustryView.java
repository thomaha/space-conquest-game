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
    private static final String ALL_LOCATIONS = "__all_locations__";
    private record ProductionGroup(String ownerId, String bodyId, String applicationId,
                                   List<IndustrialFacility> lines) {
        String key() { return ownerId + "\u0000" + bodyId + "\u0000" + applicationId; }
        double totalRatedWork() {
            return lines.stream().mapToDouble(IndustryView::ratedWorkPerDay).sum();
        }
    }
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
    private String facilitySite = ALL_LOCATIONS, facilitySearch = "", selectedFactoryGroup = "", selectedFactoryLine = "";
    private String buildOwnerId = "", buildOwnerSite = "";
    private final FactoryBuildBrowser.Selection buildSelection = new FactoryBuildBrowser.Selection();
    private String fixedBuildSite;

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

        Text title = new Text(LocalizationCatalog.text("ui.industry.title"));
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

        feedbackLabel = new Label(LocalizationCatalog.text("ui.industry.ready"));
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

    public void showForBody(String bodyId) {
        buildOwnerId = ""; buildOwnerSite = "";
        if (bodyId != null) {
            buildSelection.site = bodyId;
            fixedBuildSite = bodyId;
        }
        buildSelection.filter = "researched";
        activeTab = 1;
        show();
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
        String[] titleKeys = {"ui.industry.tabs.existing", "ui.industry.tabs.build",
                "ui.industry.tabs.projects", "ui.industry.tabs.infrastructure", "ui.industry.tabs.artisans"};
        for (String titleKey : titleKeys) tabs.getTabs().add(new Tab(LocalizationCatalog.text(titleKey)));
        Runnable render = () -> {
            activeTab = tabs.getSelectionModel().getSelectedIndex(); var tab = tabs.getTabs().get(activeTab);
            if (tab.getContent() != null) return;
            switch (activeTab) {
                case 0 -> tab.setContent(createExistingBrowser());
                case 1 -> tab.setContent(createBuildBrowser());
                case 2 -> tab.setContent(createExpansionSection());
                case 4 -> tab.setContent(ArtisanActivityPanel.forEmpire(snapshot, playerEmpireId));
                default -> {
                    var section = new VBox(12, createConstructionWorkbench(), SupplyInvestmentStatusCard.create(
                            snapshot, playerEmpireId, () -> snapshot, expandedInspections));
                    var scroll = new ScrollPane(section); scroll.setFitToWidth(true); scroll.setStyle("-fx-background: #101b30; -fx-background-color: transparent;"); tab.setContent(scroll);
                }
            }
        };
        tabs.getSelectionModel().select(activeTab);
        tabs.getSelectionModel().selectedIndexProperty().addListener((o, old, value) -> {
            if (old.intValue() == 1 && value.intValue() != 1) { buildOwnerId = ""; buildOwnerSite = ""; }
            render.run();
        });
        render.run(); VBox.setVgrow(tabs, Priority.ALWAYS); content.getChildren().add(tabs);
    }

    private VBox createBuildBrowser() {
        String requestedSite = fixedBuildSite;
        fixedBuildSite = null;
        String owner = buildOwnerId.isBlank() ? playerEmpireId : buildOwnerId;
        if (!buildOwnerSite.isBlank()) requestedSite = buildOwnerSite;
        return FactoryBuildBrowser.create(snapshot, owner, () -> snapshot,
                command -> { if (humanController != null) humanController.stageCommand(command); },
                buildSelection, requestedSite);
    }

    private VBox createExistingBrowser() {
        var section = new VBox(10); section.setId("industry-existing");
        var sites = new ComboBox<String>(); sites.setId("industry-location"); sites.getItems().add(ALL_LOCATIONS);
        var owned = facilities.stream().filter(f -> affiliated(f.ownerEntityId()))
                .filter(f -> !isPopulationInitiated(f)).toList();
        owned.stream().map(IndustrialFacility::planetId).distinct().sorted().forEach(sites.getItems()::add);
        sites.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return ALL_LOCATIONS.equals(id)
                    ? LocalizationCatalog.text("ui.industry.all_locations") : CorporateDisplayNames.headquarters(snapshot, id); }
            @Override public String fromString(String value) { return sites.getItems().stream()
                    .filter(id -> toString(id).equals(value)).findFirst().orElse(null); }
        });
        sites.setValue(sites.getItems().contains(facilitySite) ? facilitySite : ALL_LOCATIONS);
        var search = new TextField(facilitySearch); search.setId("industry-search");
        search.setPromptText(LocalizationCatalog.text("ui.industry.existing.search"));
        var count = new Label(); count.setId("industry-factory-count"); count.setTextFill(Color.LIGHTCYAN);
        var list = new ListView<ProductionGroup>(); list.setId("industry-factory-list"); list.setMinWidth(220);
        list.setStyle("-fx-control-inner-background: #15233b;");
        list.setCellFactory(view -> new ListCell<>() {
            @Override protected void updateItem(ProductionGroup item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); return; }
                double capacity = item.totalRatedWork();
                String mix = item.lines().stream().limit(3).map(line -> lineCapacityLabel(line, capacity))
                        .collect(java.util.stream.Collectors.joining(" | "));
                if (item.lines().size() > 3) mix += " | +" + (item.lines().size() - 3);
                setText(TechnologyDisplayNames.application(item.applicationId())
                        + "\n" + FacilityOwnerDisplayNames.name(snapshot, item.ownerId())
                        + " | " + CorporateDisplayNames.headquarters(snapshot, item.bodyId())
                        + " | " + LocalizationCatalog.format("ui.industry.production_lines.count", item.lines().size())
                        + "\n" + mix);
            }
        });
        var details = new VBox(10); details.setId("industry-factory-details");
        var scroll = new ScrollPane(details); scroll.setFitToWidth(true); scroll.setStyle("-fx-background: #101b30; -fx-background-color: transparent;");
        var split = new SplitPane(list, scroll); split.setDividerPositions(.34); VBox.setVgrow(split, Priority.ALWAYS);
        list.getSelectionModel().selectedItemProperty().addListener((o, old, selected) -> {
            if (selected != null) {
                selectedFactoryGroup = selected.key();
                details.getChildren().setAll(createProductionGroupSection(selected));
            }
        });
        Runnable filter = () -> {
            facilitySite = sites.getValue(); facilitySearch = search.getText();
            String query = facilitySearch.strip().toLowerCase(java.util.Locale.ROOT);
            var rows = productionGroups(owned).stream()
                    .filter(group -> ALL_LOCATIONS.equals(facilitySite) || group.bodyId().equals(facilitySite))
                    .filter(group -> groupMatches(group, query))
                    .sorted(java.util.Comparator.comparing(ProductionGroup::applicationId)
                            .thenComparing(ProductionGroup::bodyId).thenComparing(ProductionGroup::ownerId)).toList();
            list.getItems().setAll(rows);
            count.setText(LocalizationCatalog.format("ui.industry.existing.count", rows.size(), owned.size()));
            list.getSelectionModel().select(rows.stream().filter(group -> group.key().equals(selectedFactoryGroup)).findFirst().orElse(null));
            if (list.getSelectionModel().getSelectedItem() == null && !rows.isEmpty()) list.getSelectionModel().selectFirst();
            if (rows.isEmpty()) details.getChildren().setAll(FactoryBuildBrowser.label(
                    LocalizationCatalog.text("ui.industry.existing.no_matches")));
        };
        sites.valueProperty().addListener((o, old, value) -> filter.run()); search.textProperty().addListener((o, old, value) -> filter.run());
        section.getChildren().addAll(new HBox(8, FactoryBuildBrowser.label(
                LocalizationCatalog.text("ui.industry.existing.location")), sites, count), search, split); filter.run(); return section;
    }

    private boolean isPopulationInitiated(com.spaceconquest.engine.industry.IndustrialFacility facility) {
        var work = com.spaceconquest.engine.industry.ProductionWork.definition(snapshot, facility);
        return work != null && work.populationInitiated();
    }

    private List<ProductionGroup> productionGroups(List<IndustrialFacility> owned) {
        return owned.stream().collect(java.util.stream.Collectors.groupingBy(facility -> List.of(
                        facility.ownerEntityId(), facility.planetId(), facility.applicationId()),
                java.util.LinkedHashMap::new, java.util.stream.Collectors.toList()))
                .entrySet().stream().map(entry -> new ProductionGroup(entry.getKey().get(0), entry.getKey().get(1),
                        entry.getKey().get(2), entry.getValue().stream()
                        .sorted(java.util.Comparator.comparingInt(this::lineGeneration)
                                .thenComparingInt(this::lineSize).thenComparing(IndustrialFacility::id)).toList()))
                .toList();
    }

    private boolean groupMatches(ProductionGroup group, String query) {
        String searchable = TechnologyDisplayNames.application(group.applicationId()) + " " + group.applicationId()
                + " " + group.bodyId() + " " + group.lines().stream().map(IndustrialFacility::id)
                .collect(java.util.stream.Collectors.joining(" "));
        return searchable.toLowerCase(java.util.Locale.ROOT).contains(query);
    }

    private String lineCapacityLabel(IndustrialFacility line, double totalCapacity) {
        var installation = com.spaceconquest.engine.industry.DevelopedFactory.installation(line);
        int generation = installation == null ? line.tier() : installation.sophistication();
        int size = installation == null ? line.tier() : installation.size();
        double share = totalCapacity <= 0 ? 0 : 100 * ratedWorkPerDay(line) / totalCapacity;
        return LocalizationCatalog.format("ui.industry.production_lines.mix_item", generation, size,
                lineCapacityScale(line),
                String.format(java.util.Locale.getDefault(), "%.0f", share));
    }

    private static double ratedWorkPerDay(IndustrialFacility line) {
        return line.productionEquipment() == null ? 0 : line.productionEquipment().ratedWorkPerDay();
    }

    private int lineGeneration(IndustrialFacility line) {
        var installation = com.spaceconquest.engine.industry.DevelopedFactory.installation(line);
        return installation == null ? line.tier() : installation.sophistication();
    }

    private int lineSize(IndustrialFacility line) {
        var installation = com.spaceconquest.engine.industry.DevelopedFactory.installation(line);
        return installation == null ? line.tier() : installation.size();
    }

    private int lineCapacityScale(IndustrialFacility line) {
        return line.productionEquipment() == null ? 1 : line.productionEquipment().lineSize();
    }

    private VBox createProductionGroupSection(ProductionGroup group) {
        VBox section = new VBox(8);
        section.setId("industry-production-group-details");
        Label heading = new Label(TechnologyDisplayNames.application(group.applicationId()) + " | "
                + FacilityOwnerDisplayNames.name(snapshot, group.ownerId()) + " | "
                + CorporateDisplayNames.headquarters(snapshot, group.bodyId()));
        heading.setTextFill(Color.WHITE); heading.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        Button addLine = new Button(LocalizationCatalog.text("ui.industry.production_lines.add"));
        addLine.setId("industry-add-production-line");
        addLine.setOnAction(event -> {
            buildOwnerId = group.ownerId(); buildOwnerSite = group.bodyId();
            buildSelection.application = group.applicationId();
            buildSelection.site = group.bodyId();
            buildSelection.target = DevelopedFactoryCard.NEW_FACILITY;
            buildSelection.generation = null;
            buildSelection.size = null;
            buildSelection.type = "all";
            buildSelection.filter = "researched";
            buildSelection.search = "";
            activeTab = 1;
            renderContent();
        });
        section.getChildren().addAll(heading, addLine,
                FactoryBuildBrowser.label(LocalizationCatalog.format("ui.industry.production_lines.capacity_note",
                        group.totalRatedWork())));
        var details = new VBox(8); details.setId("industry-production-line-details");
        if (group.lines().size() > 1) {
            section.getChildren().add(FactoryBuildBrowser.label(
                    LocalizationCatalog.text("ui.industry.production_lines.section")));
            var selector = new ComboBox<IndustrialFacility>(); selector.setId("industry-production-line-selector");
            selector.getItems().setAll(group.lines());
            selector.setConverter(new javafx.util.StringConverter<>() {
                @Override public String toString(IndustrialFacility line) {
                    if (line == null) return "";
                    return LocalizationCatalog.format("ui.industry.production_lines.selector_item",
                            group.lines().indexOf(line) + 1, lineGeneration(line), lineSize(line), lineCapacityScale(line));
                }
                @Override public IndustrialFacility fromString(String value) { return selector.getItems().stream()
                        .filter(line -> toString(line).equals(value)).findFirst().orElse(null); }
            });
            var preferred = group.lines().stream().filter(line -> line.id().equals(selectedFactoryLine))
                    .findFirst().orElse(group.lines().getFirst());
            selector.setValue(preferred);
            selector.valueProperty().addListener((observable, oldLine, line) -> {
                if (line != null) renderProductionLine(details, line);
            });
            section.getChildren().add(selector);
            renderProductionLine(details, preferred);
        } else renderProductionLine(details, group.lines().getFirst());
        section.getChildren().add(details);
        return section;
    }

    private void renderProductionLine(VBox details, IndustrialFacility line) {
        selectedFactoryLine = line.id();
        var card = createFacilitiesSection(List.of(line)); card.setId("industry-selected-production-line");
        details.getChildren().setAll(card);
    }

    private boolean affiliated(String owner) {
        return playerEmpireId.equals(owner) || snapshot != null && snapshot.corporations().stream()
                .anyMatch(c -> c.id().equals(owner) && c.empireId().equals(playerEmpireId));
    }

    private VBox createConstructionWorkbench() {
        VBox section = new VBox(10);
        section.setPadding(new Insets(12));
        section.setStyle("-fx-background-color: rgba(25, 45, 75, 0.75); -fx-background-radius: 8; -fx-border-color: #00cec9; -fx-border-width: 1; -fx-border-radius: 8;");
        Text title = new Text(LocalizationCatalog.text("ui.industry.infrastructure.title"));
        title.setFill(Color.AQUA);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(8);
        Label planetLbl = new Label(LocalizationCatalog.text("ui.industry.workbench.target_body"));
        planetLbl.setTextFill(Color.LIGHTCYAN);
        ComboBox<String> planetCombo = new ComboBox<>();
        if (snapshot != null) snapshot.commercialHubs().stream().map(com.spaceconquest.engine.CommercialHub::entityId).distinct().sorted().forEach(planetCombo.getItems()::add);
        planetCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return CorporateDisplayNames.headquarters(snapshot, id); }
            @Override public String fromString(String name) { return planetCombo.getItems().stream()
                    .filter(id -> CorporateDisplayNames.headquarters(snapshot, id).equals(name)).findFirst().orElse(null); }
        });
        planetCombo.getSelectionModel().selectFirst();
        Label appLbl = new Label(LocalizationCatalog.text("ui.industry.workbench.facility_application"));
        appLbl.setTextFill(Color.LIGHTCYAN);
        ComboBox<String> appCombo = new ComboBox<>();
        com.spaceconquest.engine.ship.ShipyardTechnology.allYards().entrySet().stream().filter(e -> e.getValue().surface()).map(java.util.Map.Entry::getKey).sorted().forEach(appCombo.getItems()::add);
        com.spaceconquest.engine.logistics.InfrastructureService.all().entrySet().stream().filter(e -> e.getValue().capability().mode() != com.spaceconquest.engine.logistics.LaunchService.Mode.SPACE_ELEVATOR).map(java.util.Map.Entry::getKey).sorted().forEach(appCombo.getItems()::add);
        appCombo.getSelectionModel().selectFirst();
        appCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return TechnologyDisplayNames.application(id); }
            @Override public String fromString(String value) { return value; }
        });
        Label profLbl = new Label(LocalizationCatalog.text("ui.industry.workbench.worker_profession"));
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
        profCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return PeopleDisplayNames.profession(id); }
            @Override public String fromString(String value) { return profCombo.getItems().stream()
                    .filter(id -> PeopleDisplayNames.profession(id).equals(value)).findFirst().orElse(null); }
        });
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
        Label tierLbl = new Label(LocalizationCatalog.text("ui.industry.workbench.facility_tier"));
        tierLbl.setTextFill(Color.LIGHTCYAN);
        Spinner<Integer> tierSpinner = new Spinner<>(1, 4, 1);
        tierSpinner.setPrefWidth(70);
        Button buildBtn = new Button(LocalizationCatalog.text("ui.industry.workbench.order_construction"));
        buildBtn.setStyle("-fx-background-color: #0984e3; -fx-text-fill: white; -fx-font-weight: bold;");
        Runnable refreshBuildAvailability = () -> {
            String site = planetCombo.getValue();
            String application = appCombo.getValue();
            String profession = profCombo.getValue();
            var command = site == null || application == null || profession == null ? null
                    : new BuildFacilityCommand(playerEmpireId, site, application, profession, tierSpinner.getValue());
            boolean valid = snapshot != null && command != null && command.validate(snapshot);
            buildBtn.setDisable(!valid || humanController == null);
            var service = com.spaceconquest.engine.logistics.InfrastructureService.find(application);
            String hint = service != null && !com.spaceconquest.engine.technology.ApplicationProduction.isAvailable(
                    snapshot == null ? null : snapshot.empires().stream()
                            .filter(empire -> empire.id().equals(playerEmpireId)).findFirst().orElse(null), service.applicationId())
                    ? LocalizationCatalog.format("ui.industry.workbench.research_launch_service",
                            TechnologyDisplayNames.application(service.applicationId()))
                    : LocalizationCatalog.text(valid ? "ui.industry.workbench.construction_valid"
                            : "ui.industry.workbench.construction_invalid");
            buildBtn.setTooltip(new javafx.scene.control.Tooltip(hint));
        };
        planetCombo.valueProperty().addListener((observable, previous, selected) -> refreshBuildAvailability.run());
        profCombo.valueProperty().addListener((observable, previous, selected) -> refreshBuildAvailability.run());
        tierSpinner.valueProperty().addListener((observable, previous, selected) -> refreshBuildAvailability.run());
        appCombo.valueProperty().addListener((observable, previous, selected) -> refreshBuildAvailability.run());
        refreshBuildAvailability.run();
        buildBtn.setOnAction(e -> {
            var command = new BuildFacilityCommand(
                    playerEmpireId, planetCombo.getValue(), appCombo.getValue(), profCombo.getValue(), tierSpinner.getValue());
            if (humanController != null && snapshot != null && command.validate(snapshot)) {
                humanController.stageCommand(command);
                feedbackLabel.setText(LocalizationCatalog.format("ui.industry.workbench.construction_dispatched",
                        TechnologyDisplayNames.application(appCombo.getValue()),
                        CorporateDisplayNames.headquarters(snapshot, planetCombo.getValue())));
                feedbackLabel.setTextFill(Color.LIGHTGREEN);
            } else {
                feedbackLabel.setText(LocalizationCatalog.text("ui.industry.workbench.construction_invalid"));
                feedbackLabel.setTextFill(Color.SALMON);
            }
        });
        Button prospectBtn = new Button(LocalizationCatalog.text("ui.industry.workbench.establish_survey_team"));
        prospectBtn.setStyle("-fx-background-color: #6c5ce7; -fx-text-fill: white; -fx-font-weight: bold;");
        prospectBtn.setOnAction(e -> {
            if (humanController != null) {
                humanController.stageCommand(new StartProspectingMissionCommand(
                        planetCombo.getValue(), playerEmpireId
                ));
                feedbackLabel.setText(LocalizationCatalog.format("ui.industry.workbench.survey_team_requested",
                        CorporateDisplayNames.headquarters(snapshot, planetCombo.getValue())));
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
    private VBox createFacilitiesSection(List<IndustrialFacility> selectedLines) {
        VBox section = new VBox(8);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(20, 35, 60, 0.7); -fx-background-radius: 8; -fx-border-color: #a29bfe; -fx-border-width: 1; -fx-border-radius: 8;");
        Text header = new Text(LocalizationCatalog.text("ui.industry.production_lines.section"));
        header.setFill(Color.MEDIUMPURPLE);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        section.getChildren().add(header);
        if (selectedLines == null || selectedLines.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.industry.selected_facility.empty"));
            empty.setFill(Color.LIGHTGRAY);
            section.getChildren().add(empty);
        } else {
            for (IndustrialFacility fac : selectedLines) {
                VBox card = new VBox(6);
                card.setUserData(fac.id());
                card.setPadding(new Insets(8));
                card.setStyle("-fx-background-color: rgba(15, 25, 45, 0.6); -fx-background-radius: 6;");
                HBox topRow = new HBox(10);
                topRow.setAlignment(Pos.CENTER_LEFT);
                var installed = com.spaceconquest.engine.industry.DevelopedFactory.installation(fac);
                Label facTitle = new Label(LocalizationCatalog.format("ui.industry.selected_facility.summary",
                        TechnologyDisplayNames.application(fac.applicationId()),
                        CorporateDisplayNames.headquarters(snapshot, fac.planetId()),
                        installed == null ? LocalizationCatalog.format("ui.industry.facility.tier", fac.tier())
                                : LocalizationCatalog.format("ui.industry.facility.generation_size",
                                installed.sophistication(), installed.size()),
                        fac.allocatedWorkers(), displayProfession(fac.workerProfessionId()),
                        LocalizationCatalog.textOr("ui.industry.ownership." + fac.ownershipType().toLowerCase(java.util.Locale.ROOT),
                                LocalizationCatalog.text("ui.industry.ownership.unknown"))));
                facTitle.setWrapText(true); facTitle.setMaxWidth(Double.MAX_VALUE); facTitle.setTextFill(Color.WHITE);
                facTitle.setFont(Font.font("Verdana", FontWeight.BOLD, 12));
                HBox.setHgrow(facTitle, Priority.ALWAYS);
                Button upgradeBtn = new Button(LocalizationCatalog.text(installed == null
                        ? "ui.industry.selected_facility.upgrade_tier" : "ui.industry.selected_facility.expand_factory"));
                upgradeBtn.setStyle("-fx-background-color: #fdcb6e; -fx-text-fill: black; -fx-font-weight: bold; -fx-font-size: 10px;");
                upgradeBtn.setOnAction(e -> {
                    if (installed != null) {
                        buildOwnerId = fac.ownerEntityId(); buildOwnerSite = fac.planetId();
                        buildSelection.application = fac.applicationId(); buildSelection.site = fac.planetId(); buildSelection.target = fac.id();
                        buildSelection.filter = "All facilities"; buildSelection.search = "";
                        buildSelection.type = "all";
                        buildSelection.generation = installed.sophistication(); buildSelection.size = Math.min(10, installed.size() + 1);
                        activeTab = 1; renderContent(); return;
                    }
                    if (humanController != null) {
                        humanController.stageCommand(new ExpandFacilityCommand(
                                fac.id(), fac.tier() + 1, 5000.0
                        ));
                        feedbackLabel.setText(LocalizationCatalog.format("ui.industry.selected_facility.upgrade_dispatched",
                                DevelopedFactoryCard.facilityChoiceName(snapshot, fac.id()), fac.tier() + 1));
                        feedbackLabel.setTextFill(Color.LIGHTGREEN);
                    }
                });
                boolean projectActive = expansionProjects.stream()
                        .anyMatch(project -> fac.id().equals(project.facilityId()));
                upgradeBtn.setDisable(projectActive || !affiliated(fac.ownerEntityId()) || installed != null && installed.size() == 10
                        || snapshot.spaceElevators().stream().anyMatch(e -> e.id().equals(fac.id())));
                topRow.getChildren().add(facTitle);
                topRow.getChildren().add(upgradeBtn);
                Text facStatus = new Text(LocalizationCatalog.format("ui.industry.selected_facility.throughput_status",
                        String.format(java.util.Locale.getDefault(), "%.2f", fac.getEffectiveThroughputMultiplier()
                                * (installed == null ? 1 : com.spaceconquest.engine.industry.FactorySizing.multiplier(installed.size()))),
                        LocalizationCatalog.text(fac.isUndergoingExpansion() ? "ui.industry.facility.expansion_in_progress"
                                : "ui.industry.facility.installed_capacity")));
                facStatus.setFill(fac.isUndergoingExpansion() ? Color.ORANGE : Color.LIGHTGREEN);
                facStatus.setFont(Font.font("Verdana", 11));
                facStatus.wrappingWidthProperty().bind(card.widthProperty().subtract(20));
                card.getChildren().addAll(topRow, facStatus);
                snapshot.industryAccounts().stream().filter(account -> account.facilityId().equals(fac.id())).findFirst()
                        .ifPresent(account -> card.getChildren().add(FactoryBuildBrowser.label(LocalizationCatalog.format(
                                "ui.industry.selected_facility.maintenance",
                                String.format(java.util.Locale.getDefault(), "%.2f", account.maintenanceCostsCredits()),
                                String.format(java.util.Locale.getDefault(), "%.0f", account.maintenanceCoverageFraction() * 100)))));
                if (com.spaceconquest.engine.industry.DevelopedFactory.installation(fac) == null
                        && !com.spaceconquest.engine.ship.ShipyardTechnology.isSurface(fac.applicationId())
                        && com.spaceconquest.engine.logistics.InfrastructureService.find(fac.applicationId()) == null)
                    recipeControls(card, fac);
                if (com.spaceconquest.engine.logistics.InfrastructureService.find(fac.applicationId()) != null)
                    card.getChildren().add(new LaunchServiceStatusCard(snapshot, fac, playerEmpireId, humanController));
                Text complexity = new Text(LocalizationCatalog.format("ui.industry.selected_facility.complexity",
                        FacilityManufacturingCapacity.required(snapshot, fac.ownerEntityId(), fac.applicationId()),
                        FacilityManufacturingCapacity.available(fac.applicationId(), fac.tier()),
                        FacilityManufacturingCapacity.canOperate(snapshot, fac) ? ""
                                : " | " + LocalizationCatalog.text("ui.industry.facility.production_paused")));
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

    private void recipeControls(VBox card, IndustrialFacility facility) {
        var recipeCombo = new ComboBox<String>();
        recipeCombo.setId("facility-recipe-" + facility.id());
        recipeCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) {
                return id == null ? "" : TechnologyDisplayNames.application(id);
            }
            @Override public String fromString(String name) {
                return recipeCombo.getItems().stream().filter(id -> TechnologyDisplayNames.application(id).equals(name))
                        .findFirst().orElse(null);
            }
        });
        var compatible = com.spaceconquest.engine.industry.IndustryRecipeCatalog.all().stream()
                .map(com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe::applicationId)
                .filter(id -> {
                    var work = com.spaceconquest.engine.industry.ProductionWork.definition(id);
                    return work == null || !work.populationInitiated();
                })
                .distinct().filter(id -> com.spaceconquest.engine.industry.ProductionWork.supports(facility, id))
                .sorted(java.util.Comparator.comparing(TechnologyDisplayNames::application)).toList();
        recipeCombo.getItems().setAll(compatible);
        if (compatible.contains(facility.applicationId())) recipeCombo.setValue(facility.applicationId());
        else if (!compatible.isEmpty()) recipeCombo.setValue(compatible.getFirst());

        Button recipeButton = new Button(LocalizationCatalog.text("ui.industry.recipe.set"));
        recipeButton.setId("set-facility-recipe-" + facility.id());
        recipeButton.setStyle("-fx-background-color: #00b894; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 10px;");
        var recipeStatus = new Label();
        recipeStatus.setWrapText(true);
        recipeCombo.setDisable(compatible.isEmpty());
        Runnable refreshRecipeStatus = () -> {
            String selectedRecipe = recipeCombo.getValue();
            boolean available = selectedRecipe != null && snapshot != null
                    && new SetFacilityRecipeCommand(facility.id(), selectedRecipe).validate(snapshot);
            recipeButton.setDisable(!available || humanController == null);
            recipeStatus.setText(LocalizationCatalog.text(available
                    ? "ui.industry.recipe.available" : "ui.industry.recipe.requirements_not_met"));
        };
        recipeCombo.valueProperty().addListener((observable, previous, selected) -> refreshRecipeStatus.run());
        recipeButton.setTooltip(new javafx.scene.control.Tooltip(LocalizationCatalog.text("ui.industry.recipe.requirements_not_met")));
        refreshRecipeStatus.run();
        recipeButton.setOnAction(event -> {
            String selectedRecipe = recipeCombo.getValue();
            var command = new SetFacilityRecipeCommand(facility.id(), selectedRecipe);
            if (humanController == null || snapshot == null || !command.validate(snapshot)) {
                feedbackLabel.setText(LocalizationCatalog.text("ui.industry.recipe.requirements_changed"));
                feedbackLabel.setTextFill(Color.SALMON);
                return;
            }
            humanController.stageCommand(command);
            feedbackLabel.setText(LocalizationCatalog.format("ui.industry.recipe.queued",
                    TechnologyDisplayNames.application(selectedRecipe)));
            feedbackLabel.setTextFill(Color.LIGHTGREEN);
            recipeButton.setDisable(true);
        });
        card.getChildren().addAll(new HBox(8, recipeCombo, recipeButton), recipeStatus);
    }

    private List<javafx.scene.Node> createSurfaceShipyardStatus(IndustrialFacility facility) {
        List<javafx.scene.Node> nodes = new ArrayList<>();
        FacilityExpansionProject project = expansionProjects.stream()
                .filter(item -> facility.id().equals(item.facilityId()))
                .findFirst().orElse(null);
        if (project != null) {
            String phase = LocalizationCatalog.text(facility.tier() == 0
                    ? "ui.industry.shipyard.construction_phase" : "ui.industry.shipyard.upgrade_phase");
            ProgressBar progress = new ProgressBar(project.getProgressPercentage() / 100.0);
            progress.setPrefWidth(220);
            double requiredKg = project.requiredMaterialsKg().values().stream()
                    .mapToDouble(Double::doubleValue).sum();
            double consumedKg = project.consumedMaterialsKg().values().stream()
                    .mapToDouble(Double::doubleValue).sum();
            Text progressText = new Text(LocalizationCatalog.format("ui.industry.shipyard.project_progress",
                    phase, String.format(java.util.Locale.getDefault(), "%.0f", project.getProgressPercentage()),
                    String.format(java.util.Locale.getDefault(), "%,.0f", project.accumulatedWorkHours()),
                    String.format(java.util.Locale.getDefault(), "%,.0f", project.requiredWorkHours()),
                    String.format(java.util.Locale.getDefault(), "%,.0f", consumedKg),
                    String.format(java.util.Locale.getDefault(), "%,.0f", requiredKg)));
            progressText.setFill(Color.LIGHTCYAN);
            progressText.setFont(Font.font("Verdana", 11));
            HBox progressRow = new HBox(8, progress, progressText);
            progressRow.setAlignment(Pos.CENTER_LEFT);
            nodes.add(progressRow);
            if (facility.tier() == 0) {
                Text materials = new Text(LocalizationCatalog.text("ui.industry.shipyard.operational_after_construction"));
                materials.setFill(Color.LIGHTYELLOW);
                materials.setFont(Font.font("Verdana", 11));
                nodes.add(materials);
            }
        }

        if (snapshot == null) {
            Text workforce = new Text(LocalizationCatalog.format("ui.industry.shipyard.staffing_after_completion",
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
            Text pending = new Text(LocalizationCatalog.text("ui.industry.shipyard.pending_tier_one"));
            pending.setFill(Color.LIGHTYELLOW);
            pending.setFont(Font.font("Verdana", 11));
            nodes.add(pending);
        } else {
            Text rate = new Text(LocalizationCatalog.format("ui.industry.shipyard.surface_capacity",
                    facility.tier(), String.format(java.util.Locale.getDefault(), "%,.0f", profile.baseWorkPerDay()),
                    String.format(java.util.Locale.getDefault(), "%,.1f", profile.workPerDay()),
                    facility.isUndergoingExpansion()
                            ? LocalizationCatalog.text("ui.industry.shipyard.expansion_throttle") : ""));
            rate.setFill(profile.workPerDay() > 0.0 ? Color.LIGHTCYAN : Color.LIGHTYELLOW);
            rate.setFont(Font.font("Verdana", 11));
            nodes.add(rate);
        }
        profile.staffingByProfession().values().forEach(staff -> {
            long assignable = ShipyardWorkCapacity.assignableWorkers(snapshot, facility);
            Text staffing = new Text(LocalizationCatalog.format("ui.industry.shipyard.staffing_status",
                    String.format(java.util.Locale.getDefault(), "%,d", staff.filledWorkers()),
                    String.format(java.util.Locale.getDefault(), "%,d", staff.requiredWorkers()),
                    displayProfession(staff.professionId()), String.format(java.util.Locale.getDefault(), "%,d", facility.allocatedWorkers()),
                    String.format(java.util.Locale.getDefault(), "%.0f", staff.filledFraction() * 100.0),
                    String.format(java.util.Locale.getDefault(), "%,d", assignable),
                    LocalizationCatalog.text(profile.isFullyStaffed()
                            ? "ui.industry.shipyard.fully_staffed" : "ui.industry.shipyard.understaffed")));
            staffing.setFill(staff.filledFraction() >= 0.999 ? Color.LIGHTGREEN : Color.LIGHTYELLOW);
            staffing.setFont(Font.font("Verdana", 11));
            nodes.add(staffing);
        });
        snapshot.industryAccounts().stream()
                .filter(account -> facility.id().equals(account.facilityId()))
                .findFirst().ifPresent(account -> {
                    Text payroll = new Text(LocalizationCatalog.format("ui.industry.shipyard.last_daily_payroll",
                            String.format(java.util.Locale.getDefault(), "%,.2f", account.wageCostsCredits())));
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
        Button apply = new Button(LocalizationCatalog.text("ui.industry.shipyard.set_assigned_workers"));
        apply.setOnAction(event -> {
            if (humanController == null) return;
            int requested = workers.getValue();
            humanController.stageCommand(new SetSurfaceShipyardStaffingCommand(
                    playerEmpireId, facility.id(), requested));
            feedbackLabel.setText(LocalizationCatalog.format("ui.industry.shipyard.staffing_order_staged",
                    requested, displayProfession(facility.workerProfessionId()),
                    TechnologyDisplayNames.application(facility.applicationId())));
            feedbackLabel.setTextFill(Color.LIGHTGREEN);
        });
        Label label = new Label(LocalizationCatalog.text("ui.industry.shipyard.assigned_workers"));
        label.setTextFill(Color.LIGHTCYAN);
        Label availability = new Label(LocalizationCatalog.format("ui.industry.shipyard.maximum_assignable",
                String.format(java.util.Locale.getDefault(), "%,d", assignable)));
        availability.setTextFill(Color.GAINSBORO);
        HBox row = new HBox(8, label, workers, apply, availability);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private String displayProfession(String professionId) {
        return professionId == null || professionId.isBlank()
                ? PeopleDisplayNames.profession("industrial_worker") : PeopleDisplayNames.profession(professionId);
    }

    private VBox createExpansionSection() {
        var section = new VBox(10); section.setId("industry-projects");
        var rows = expansionProjects.stream().filter(project -> facilities.stream()
                .anyMatch(f -> f.id().equals(project.facilityId()) && affiliated(f.ownerEntityId()))).toList();
        section.getChildren().add(FactoryBuildBrowser.label(LocalizationCatalog.format(
                "ui.industry.projects.count", rows.size())));
        var list = new ListView<FacilityExpansionProject>(); list.setId("industry-project-list"); list.getItems().setAll(rows);
        list.setStyle("-fx-control-inner-background: #15233b;");
        list.setCellFactory(view -> new ListCell<>() {
            @Override protected void updateItem(FacilityExpansionProject project, boolean empty) {
                super.updateItem(project, empty);
                setText(empty || project == null ? null : LocalizationCatalog.format("ui.industry.projects.list_item",
                        DevelopedFactoryCard.facilityChoiceName(snapshot, project.facilityId()),
                        String.format(java.util.Locale.getDefault(), "%.0f", project.getProgressPercentage())));
            }
        });
        var detail = new VBox(8); var scroll = new ScrollPane(detail); scroll.setFitToWidth(true); scroll.setStyle("-fx-background: #101b30; -fx-background-color: transparent;");
        var split = new SplitPane(list, scroll); split.setDividerPositions(.34); VBox.setVgrow(split, Priority.ALWAYS);
        list.getSelectionModel().selectedItemProperty().addListener((o, old, project) -> {
            if (project == null) return;
            var installed = project.targetEquipment() == null ? null : project.targetEquipment().installation();
            String target = installed == null ? LocalizationCatalog.format("ui.industry.facility.tier", project.targetTier())
                    : LocalizationCatalog.format("ui.industry.facility.generation_size", installed.sophistication(), installed.size());
            detail.getChildren().setAll(FactoryBuildBrowser.label(LocalizationCatalog.format("ui.industry.projects.detail_title",
                            DevelopedFactoryCard.facilityChoiceName(snapshot, project.facilityId()), target)),
                    new ProgressBar(project.getProgressPercentage() / 100),
                    FactoryBuildBrowser.label(LocalizationCatalog.format("ui.industry.projects.work",
                            String.format(java.util.Locale.getDefault(), "%,.0f", project.accumulatedWorkHours()),
                            String.format(java.util.Locale.getDefault(), "%,.0f", project.requiredWorkHours()))),
                    FactoryBuildBrowser.label(LocalizationCatalog.text("ui.industry.projects.materials_progress")));
            new java.util.TreeMap<>(project.requiredMaterialsKg()).forEach((id, kg) -> detail.getChildren().add(FactoryBuildBrowser.label(
                    LocalizationCatalog.format("ui.industry.projects.material_line", MaterialDisplayNames.name(id),
                            String.format(java.util.Locale.getDefault(), "%,.2f", project.consumedMaterialsKg().getOrDefault(id, 0.0)),
                            String.format(java.util.Locale.getDefault(), "%,.2f", kg)))));
        });
        if (rows.isEmpty()) detail.getChildren().add(FactoryBuildBrowser.label(
                LocalizationCatalog.text("ui.industry.projects.empty")));
        else list.getSelectionModel().selectFirst();
        section.getChildren().add(split); return section;
    }
}
