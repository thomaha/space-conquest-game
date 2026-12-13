package com.spaceconquest.frontend;

import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.SpaceElevator;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.SolarRadiation;
import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.AddStationModuleCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.ShipyardWorkCapacity;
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
 * Interactive UI panel displaying orbital space stations, attached module slots,
 * power grid balance, shipyard capabilities and space elevator tethers.
 */
public class OrbitalStationView {

    private VBox root;
    private VBox content;
    private final Menubar menubar;
    private GameState gameState;
    private String playerEmpireId;
    private String constructionSystemId;
    private final List<OrbitalStation> stations = new ArrayList<>();
    private final List<SpaceElevator> elevators = new ArrayList<>();

    public OrbitalStationView(Menubar menubar) {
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
                "-fx-border-color: #3498db; -fx-border-width: 2; " +
                "-fx-border-radius: 10; -fx-background-radius: 10;");
        root.setPrefSize(920, 700);

        Text title = new Text(LocalizationCatalog.text("ui.stations.view.title"));
        title.setFill(Color.WHITE);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 22));

        Button closeButton = new Button(LocalizationCatalog.text("ui.action.close"));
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
        constructionSystemId = null;
        display();
    }

    public void showForSystem(String systemId) {
        constructionSystemId = systemId;
        display();
    }

    private void display() {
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

    public void updateData(List<OrbitalStation> newStations, List<SpaceElevator> newElevators) {
        stations.clear();
        if (newStations != null) stations.addAll(newStations);

        elevators.clear();
        if (newElevators != null) elevators.addAll(newElevators);

        if (root.isVisible()) {
            renderContent();
        }
    }

    public void updateData(GameState state, String empireId) {
        gameState = state;
        playerEmpireId = empireId;
        if (state != null) updateData(state.orbitalStations(), state.spaceElevators());
    }

    public void updateData(GameState state) {
        updateData(state, playerEmpireId);
    }

    private void renderContent() {
        content.getChildren().clear();
        content.getChildren().add(OrbitalStationConstructionCard.create(gameState, playerEmpireId,
                menubar == null ? null : menubar.getHumanController(), constructionSystemId));
        content.getChildren().add(OrbitalConstructionProgressCard.create(gameState, constructionSystemId));

        // 1. Orbital Stations Section
        content.getChildren().add(createStationsSection());

        // 2. Space Elevators Section
        content.getChildren().add(createElevatorsSection());
    }

    private String stationModuleSummary(OrbitalStation station, StationModule module, String cargo) {
        String type = StationModuleDisplayNames.type(module);
        Object[] details = {module.slotSize(), module.powerDrawKw(), module.powerOutputKw(),
                PeopleDisplayNames.profession(module.workforceProfessionId()),
                ShipyardWorkCapacity.requiredWorkers(gameState, station.ownerEntityId(), module),
                LocalizationCatalog.text(module.isOnline() ? "ui.stations.operational" : "ui.stations.offline"), cargo};
        boolean applicationBuilt = module.productionApplicationId() != null
                && !module.productionApplicationId().isBlank();
        Object[] summary = new Object[details.length + (applicationBuilt ? 2 : 1)];
        summary[0] = type;
        int detailOffset = 1;
        String template = "ui.stations.summary.module_generic";
        if (applicationBuilt) {
            summary[1] = StationModuleDisplayNames.name(module);
            detailOffset = 2;
            template = "ui.stations.summary.module";
        }
        System.arraycopy(details, 0, summary, detailOffset, details.length);
        return LocalizationCatalog.format(template, summary);
    }

    private String stationOrbitName(OrbitalStation station) {
        if (station.planetOrbitId() == null || station.planetOrbitId().isBlank()
                || station.systemId().equals(station.planetOrbitId()))
            return LocalizationCatalog.text("ui.stations.orbit.system_space");
        if ((station.systemId() + "_star").equals(station.planetOrbitId()))
            return LocalizationCatalog.text("ui.stations.orbit.star");
        return FleetDisplayNames.body(gameState, station.planetOrbitId());
    }

    private VBox createStationsSection() {
        VBox section = new VBox(10);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(25, 40, 70, 0.7); -fx-background-radius: 8; -fx-border-color: #3498db; -fx-border-width: 1; -fx-border-radius: 8;");

        Text header = new Text(LocalizationCatalog.text("ui.stations.view.station_section"));
        header.setFill(Color.LIGHTCYAN);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        section.getChildren().add(header);

        if (stations.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.stations.view.no_stations"));
            empty.setFill(Color.LIGHTGRAY);
            section.getChildren().add(empty);
        } else {
            for (OrbitalStation station : stations) {
                VBox sBox = new VBox(6);
                sBox.setPadding(new Insets(8));
                sBox.setStyle("-fx-background-color: rgba(15, 30, 55, 0.6); -fx-background-radius: 6;");

                Text sTitle = new Text(LocalizationCatalog.format("ui.stations.summary.title", station.name(),
                        FleetDisplayNames.system(gameState, station.systemId()), stationOrbitName(station)));
                sTitle.setFill(Color.LIGHTGREEN);
                sTitle.setFont(Font.font("Verdana", FontWeight.BOLD, 13));

                String electricityTariff = gameState.powerGrids().stream()
                        .filter(grid -> grid.entityId().equals(station.id()))
                        .map(grid -> String.format(java.util.Locale.getDefault(), "%.4f",
                                grid.electricityTariffCreditsPerKwh()))
                        .findFirst().orElse(LocalizationCatalog.text("ui.economy.system.not_recorded"));
                Text stats = new Text(LocalizationCatalog.format("ui.stations.summary.stats",
                        station.getAllocatedSlots(), station.totalSlots(), station.residentCount(),
                        station.habitationCapacity(), station.ratedFoodProductionCapacityKgPerDay(),
                        station.currentPowerDemandKw(), station.currentPowerGenerationKw(),
                        station.currentShieldHealth(), station.maxShieldHealth(), station.currentHullHealth(), station.maxHullHealth(),
                        MaterialDisplayNames.name(station.armorMaterialId()), station.armorThicknessCm(), station.armorRating(),
                        LocalizationCatalog.text(station.isOperational()
                                ? "ui.stations.operational" : "ui.stations.offline"), electricityTariff));
                stats.setFill(Color.WHITE);
                stats.setFont(Font.font("Verdana", 11));

                Text parking = new Text(LocalizationCatalog.format("ui.stations.summary.parking",
                        station.effectiveParkingAltitudeKm(), LocalizationCatalog.text(station.parkingAltitudeKm() == null
                                ? "ui.stations.parking.legacy" : "ui.stations.parking.transfer")));
                parking.setFill(Color.LIGHTCYAN);
                sBox.getChildren().addAll(sTitle, stats, parking);
                addConstructionBacklog(sBox, station);
                sBox.getChildren().add(OrbitalStationFrameExpansionCard.create(gameState, playerEmpireId,
                        menubar == null ? null : menubar.getHumanController(), station));
                var commandLink = CommandLinkStatus.label(CommandLinkStatus.forStation(gameState, station));
                if (commandLink != null) sBox.getChildren().add(commandLink);
                OrbitalCombatPowerStatus combatPower = OrbitalCombatPowerStatus.forStation(gameState, station);
                if (combatPower != null) {
                    Text combat = new Text(combatPower.displayText());
                    combat.setFill(Color.LIGHTCYAN);
                    sBox.getChildren().add(combat);
                }
                OrbitalBatteryStatus batteryStatus = OrbitalBatteryStatus.forStation(gameState, station);
                if (batteryStatus != null) {
                    Text battery = new Text(batteryStatus.displayText());
                    battery.setFill(Color.LIGHTCYAN);
                    sBox.getChildren().add(battery);
                }
                var atmosphereSupply = OrbitalAtmosphereSupplyCard.create(station);
                if (atmosphereSupply != null) sBox.getChildren().add(atmosphereSupply);
                var householdSupply = OrbitalHouseholdSupplyCard.create(station,
                        gameState == null ? List.of() : gameState.householdAccounts());
                if (householdSupply != null) sBox.getChildren().add(householdSupply);
                sBox.getChildren().add(OrbitalCargoStockCard.create(station));
                var cargoTransferCard = OrbitalStationCargoTransferCard.create(gameState, station, playerEmpireId,
                        menubar == null ? null : menubar.getHumanController());
                if (cargoTransferCard != null) sBox.getChildren().add(cargoTransferCard);
                var fuelCard = StationFuelCard.create(gameState, station, playerEmpireId,
                        menubar == null ? null : menubar.getHumanController());
                if (fuelCard != null) sBox.getChildren().add(fuelCard);
                var debrisCard = StationDebrisSalvageCard.create(gameState, station);
                if (debrisCard != null) sBox.getChildren().add(debrisCard);
                if (gameState != null && station.modules().stream().anyMatch(module -> StationModule.TYPE_SOLAR_ARRAY.equalsIgnoreCase(module.type()))) {
                    Text sunlight = new Text(LocalizationCatalog.format("ui.stations.summary.solar_illumination",
                            SolarRadiation.stationFactor(gameState.solarSystems(), station)));
                    sunlight.setFill(Color.LIGHTCYAN);
                    sBox.getChildren().add(sunlight);
                }

                for (StationModule mod : station.modules()) {
                    String cargo = mod.cargoCapacityKg() <= 0 ? ""
                            : StationModule.TYPE_STORAGE.equalsIgnoreCase(mod.type())
                            ? LocalizationCatalog.format("ui.stations.module.external_storage", mod.cargoCapacityKg())
                            : LocalizationCatalog.format("ui.stations.module.hangar_transfer", mod.cargoCapacityKg());
                    if (mod.shipBerthCapacitySlots() > 0) {
                        String fit = LocalizationCatalog.format("ui.stations.module.ship_fit_capacity",
                                mod.shipBerthCapacitySlots());
                        cargo = cargo.isBlank() ? fit : cargo + " · " + fit;
                    }
                    Text mText = new Text(stationModuleSummary(station, mod, cargo));
                    if (mod.combatModule() != null) {
                        double craftCapacity = mod.combatModule().operationalStats()
                                .getOrDefault("hangarCraftCapacity", 0.0);
                        String capability = craftCapacity > 0
                                ? LocalizationCatalog.format("ui.stations.module.hangar_rating", craftCapacity)
                                : LocalizationCatalog.format("ui.stations.module.weapon", StationModuleDisplayNames.name(mod));
                        mText.setText(mText.getText() + " | " + capability);
                    }
                    mText.setFill(mod.isOnline() ? Color.LIGHTGRAY : Color.SALMON);
                    mText.setFont(Font.font("Verdana", 10));
                    sBox.getChildren().add(mText);
                }

                Button habitationButton = habitationModuleButton(station);
                if (habitationButton != null) sBox.getChildren().add(
                        CommandLinkStatus.gateStation(gameState, station, habitationButton));
                Button lifeSupportButton = lifeSupportModuleButton(station);
                if (lifeSupportButton != null) sBox.getChildren().add(
                        CommandLinkStatus.gateStation(gameState, station, lifeSupportButton));
                Button foodProductionButton = foodProductionModuleButton(station);
                if (foodProductionButton != null) sBox.getChildren().add(
                        CommandLinkStatus.gateStation(gameState, station, foodProductionButton));
                sBox.getChildren().add(CommandLinkStatus.gateStation(gameState, station, hangarModuleButtons(station)));
                sBox.getChildren().add(CommandLinkStatus.gateStation(gameState, station, weaponModuleButtons(station)));
                Button commerceButton = commerceModuleButton(station);
                if (commerceButton != null) sBox.getChildren().add(
                        CommandLinkStatus.gateStation(gameState, station, commerceButton));
                sBox.getChildren().add(CommandLinkStatus.gateStation(gameState, station, powerModuleButtons(station)));
                sBox.getChildren().add(CommandLinkStatus.gateStation(gameState, station, controlModuleButtons(station)));
                sBox.getChildren().add(CommandLinkStatus.gateStation(gameState, station, sensorModuleButtons(station)));
                Button repairButton = repairModuleButton(station);
                if (repairButton != null) sBox.getChildren().add(
                        CommandLinkStatus.gateStation(gameState, station, repairButton));
                Button assemblyButton = assemblyModuleButton(station);
                if (assemblyButton != null) sBox.getChildren().add(
                        CommandLinkStatus.gateStation(gameState, station, assemblyButton));
                sBox.getChildren().add(CommandLinkStatus.gateStation(gameState, station,
                        shipyardModuleButtons(station)));
                sBox.getChildren().add(CommandLinkStatus.gateStation(gameState, station, factoryModuleButtons(station)));

                section.getChildren().add(sBox);
            }
        }

        return section;
    }

    private void addConstructionBacklog(VBox stationBox, OrbitalStation station) {
        if (gameState == null || station == null) return;
        gameState.constructionProjects().stream()
                .filter(project -> project.isCompleted()
                        && com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject.TYPE_ORBITAL_STATION
                        .equalsIgnoreCase(project.targetStructureType())
                        && station.id().equals("station_" + project.projectId()))
                .map(project -> ConstructionBacklogDisplay.create(gameState, project, playerEmpireId,
                        () -> gameState, menubar == null ? null : menubar.getHumanController(), null))
                .filter(java.util.Objects::nonNull)
                .forEach(stationBox.getChildren()::add);
    }

    private javafx.scene.layout.HBox sensorModuleButtons(OrbitalStation station) {
        var row = new javafx.scene.layout.HBox(8);
        if (gameState == null || menubar == null || !station.ownerEntityId().equals(playerEmpireId)) return row;
        for (String id : com.spaceconquest.engine.ship.SensorModuleCatalog.IDS) {
            var module = com.spaceconquest.engine.ship.SensorModuleCatalog.stationModule(id);
            var command = new AddStationModuleCommand(station.id(), module.name(), id, module.slotSize(),
                    module.dryMassKg(), module.powerDrawKw(), 0, module.workforceProfessionId(), module.requiredWorkers());
            var button = new Button(LocalizationCatalog.format("ui.stations.build_named_module",
                    ShipModuleDisplayNames.name(id)));
            addModuleMaterialTooltip(button, command);
            button.setDisable(!command.validate(gameState));
            button.setOnAction(event -> {
                var controller = menubar.getHumanController();
                if (controller != null) { controller.stageCommand(command); button.setDisable(true); }
            });
            row.getChildren().add(button);
        }
        return row;
    }

    private javafx.scene.layout.HBox factoryModuleButtons(OrbitalStation station) {
        var row = new javafx.scene.layout.HBox(8);
        if (gameState == null || menubar == null || playerEmpireId == null
                || !playerEmpireId.equals(station.ownerEntityId())) return row;
        var owner = gameState.empires().stream().filter(empire -> empire.id().equals(playerEmpireId)).findFirst().orElse(null);
        if (owner == null) return row;
        var choices = new java.util.ArrayList<FactoryChoice>();
        for (var recipe : com.spaceconquest.engine.industry.IndustryRecipeCatalog.all()) {
            if (recipe.factory() == null || recipe.work() == null
                    || !"MICROGRAVITY_NATIVE".equals(recipe.factory().environment())
                    || !com.spaceconquest.engine.technology.ApplicationProduction.isAvailable(owner, recipe.applicationId())) continue;
            var definition = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(recipe.applicationId());
            if (definition == null) continue;
            for (var generation : definition.generations()) {
                if (generation.level() < 1 || generation.level() > gameState.developmentKnowledge()
                        .level(gameState, playerEmpireId, recipe.applicationId())) continue;
                if (!gameState.developmentKnowledge().meets(gameState, playerEmpireId,
                        generation.constructionRequirements())) continue;
                for (int size = 1; size <= 10; size++) {
                    var design = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign
                            .create(recipe.applicationId(), generation.level(), size);
                    if (design != null) choices.add(new FactoryChoice(recipe.applicationId(), generation.level(), size,
                            TechnologyDisplayNames.application(recipe.applicationId())));
                }
            }
        }
        choices.sort(java.util.Comparator.comparing(FactoryChoice::name)
                .thenComparingInt(FactoryChoice::generation).thenComparingInt(FactoryChoice::size));
        if (choices.isEmpty()) return row;
        var selector = new javafx.scene.control.ComboBox<FactoryChoice>();
        selector.getItems().setAll(choices);
        selector.setPromptText(LocalizationCatalog.text("ui.stations.process_selector_prompt"));
        selector.setMaxWidth(320);
        var button = new Button(LocalizationCatalog.text("ui.stations.build_orbital_process_module"));
        button.setDisable(true);
        selector.valueProperty().addListener((observable, previous, selected) -> {
            if (selected == null) { button.setDisable(true); return; }
            var command = AddStationModuleCommand.forFactoryApplication(station.id(), selected.applicationId(),
                    selected.generation(), selected.size());
            var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(selected.applicationId());
            var design = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign.create(selected.applicationId(),
                    selected.generation(), selected.size());
            if (design == null) { button.setDisable(true); return; }
            String localizedProcessName = TechnologyDisplayNames.application(selected.applicationId());
            button.setText(LocalizationCatalog.format("ui.stations.build_named_module",
                    localizedProcessName));
            button.setDisable(!command.validate(gameState));
            button.setTooltip(new javafx.scene.control.Tooltip(LocalizationCatalog.format(
                    "ui.stations.factory_module_tooltip", selected.generation(), selected.size(),
                    command.slotSize(), command.dryMassKg(), localizedProcessName,
                    recipe.powerDrawKw(), design.module("preview").requiredWorkers())));
            addModuleMaterialTooltip(button, command);
        });
        button.setOnAction(event -> {
            var selected = selector.getValue();
            if (selected == null) return;
            var command = AddStationModuleCommand.forFactoryApplication(station.id(), selected.applicationId(),
                    selected.generation(), selected.size());
            var controller = menubar.getHumanController();
            if (controller != null && command.validate(gameState)) {
                controller.stageCommand(command);
                button.setDisable(true);
            }
        });
        row.getChildren().addAll(selector, button);
        return row;
    }

    private record FactoryChoice(String applicationId, int generation, int size, String name) {
        @Override public String toString() {
            return LocalizationCatalog.format("ui.stations.factory_choice", name, generation, size);
        }
    }

    private javafx.scene.layout.HBox hangarModuleButtons(OrbitalStation station) {
        var row = new javafx.scene.layout.HBox(8);
        if (gameState == null || menubar == null || playerEmpireId == null
                || !playerEmpireId.equals(station.ownerEntityId())) return row;
        for (var entry : com.spaceconquest.engine.ship.ShipyardTechnology.allStationModuleTemplates().entrySet()) {
            var module = entry.getValue().module();
            if (!StationModule.TYPE_CIVILIAN_HANGAR.equalsIgnoreCase(module.type())
                    && !StationModule.TYPE_MILITARY_HANGAR.equalsIgnoreCase(module.type())
                    && !StationModule.TYPE_STORAGE.equalsIgnoreCase(module.type())
                    && !StationModule.TYPE_FUEL_STORAGE.equalsIgnoreCase(module.type())) continue;
            var command = AddStationModuleCommand.fromTemplate(station.id(), entry.getKey());
            var label = hangarTemplateLabel(module);
            var button = new Button(label);
            addModuleMaterialTooltip(button, command);
            button.setDisable(!command.validate(gameState));
            button.setOnAction(event -> {
                var controller = menubar.getHumanController();
                if (controller != null) { controller.stageCommand(command); button.setDisable(true); }
            });
            row.getChildren().add(button);
        }
        return row;
    }

    private javafx.scene.layout.HBox weaponModuleButtons(OrbitalStation station) {
        var row = new javafx.scene.layout.HBox(8);
        if (gameState == null || menubar == null || playerEmpireId == null
                || !playerEmpireId.equals(station.ownerEntityId())) return row;
        for (var entry : com.spaceconquest.engine.ship.ShipyardTechnology.allStationModuleTemplates().entrySet()) {
            var template = entry.getValue();
            if (template.combatModuleId().isBlank()) continue;
            if (StationModule.TYPE_MILITARY_HANGAR.equalsIgnoreCase(template.module().type())) continue;
            var command = AddStationModuleCommand.fromTemplate(station.id(), entry.getKey());
            var module = template.combatModule();
            var button = new Button(LocalizationCatalog.format("ui.stations.build_named_module",
                    ShipModuleDisplayNames.name(module)));
            button.setTooltip(new javafx.scene.control.Tooltip(CombatModuleDisplayText.description(module)));
            addModuleMaterialTooltip(button, command);
            button.setDisable(!command.validate(gameState));
            button.setOnAction(event -> {
                var controller = menubar.getHumanController();
                if (controller != null) { controller.stageCommand(command); button.setDisable(true); }
            });
            row.getChildren().add(button);
        }
        return row;
    }

    private static String hangarTemplateLabel(StationModule module) {
        if (StationModule.TYPE_CIVILIAN_HANGAR.equalsIgnoreCase(module.type()))
            return LocalizationCatalog.format("ui.stations.build_civilian_hangar", StationModuleDisplayNames.type(module),
                    module.cargoCapacityKg(), module.fuelStorageCapacityKg(), module.shipBerthCapacitySlots());
        if (StationModule.TYPE_MILITARY_HANGAR.equalsIgnoreCase(module.type()))
            return LocalizationCatalog.format("ui.stations.build_military_hangar", StationModuleDisplayNames.type(module),
                    module.shipBerthCapacitySlots());
        if (StationModule.TYPE_STORAGE.equalsIgnoreCase(module.type()))
            return LocalizationCatalog.format("ui.stations.build_storage_module", StationModuleDisplayNames.type(module),
                    module.cargoCapacityKg());
        if (StationModule.TYPE_FUEL_STORAGE.equalsIgnoreCase(module.type()))
            return LocalizationCatalog.format("ui.stations.build_fuel_storage_module", StationModuleDisplayNames.type(module),
                    module.fuelStorageCapacityKg());
        return LocalizationCatalog.format("ui.stations.build_named_module", StationModuleDisplayNames.type(module));
    }

    private Button repairModuleButton(OrbitalStation station) {
        if (gameState == null || menubar == null || !station.ownerEntityId().equals(playerEmpireId)) return null;
        var module = com.spaceconquest.engine.ship.BaseRepairCatalog.module();
        var command = new AddStationModuleCommand(station.id(), module.name(), module.type(), module.slotSize(),
                module.dryMassKg(), module.powerDrawKw(), 0, module.workforceProfessionId(), module.requiredWorkers());
        if (!command.validate(gameState)) return null;
        var button = new Button(LocalizationCatalog.format("ui.stations.build_repair_workshop",
                module.slotSize(), module.powerDrawKw()));
        button.setTooltip(new javafx.scene.control.Tooltip(LocalizationCatalog.format(
                "ui.stations.repair_workshop_details", module.requiredWorkers(), module.powerDrawKw())));
        addModuleMaterialTooltip(button, command);
        button.setOnAction(event -> {
            var controller = menubar.getHumanController();
            if (controller != null) { controller.stageCommand(command); button.setDisable(true); }
        });
        return button;
    }

    private Button assemblyModuleButton(OrbitalStation station) {
        if (gameState == null || menubar == null || playerEmpireId == null
                || !playerEmpireId.equals(station.ownerEntityId())) return null;
        var capability = com.spaceconquest.engine.ship.ShipyardTechnology.yard(
                StationModule.TYPE_COMPONENT_ASSEMBLY);
        if (capability == null) return null;
        var module = capability.module(StationModule.TYPE_COMPONENT_ASSEMBLY);
        int reservedSlots = gameState.constructionProjects().stream()
                .filter(project -> station.id().equals(project.targetStationId()) && project.plannedModule() != null)
                .mapToInt(project -> project.plannedModule().slotSize()).sum();
        if (!station.hasAvailableSlots(reservedSlots + module.slotSize())) return null;
        var command = new AddStationModuleCommand(station.id(), module.name(), module.type(), module.slotSize(),
                module.dryMassKg(), module.powerDrawKw(), 0, module.workforceProfessionId(), module.requiredWorkers());
        if (!command.validate(gameState)) return null;
        var button = new Button(LocalizationCatalog.format("ui.stations.build_assembly_module",
                module.slotSize(), module.dryMassKg()));
        button.setTooltip(new javafx.scene.control.Tooltip(LocalizationCatalog.format(
                "ui.stations.assembly_module_details", capability.workPerDay(),
                capability.orbitalConstructionWorkMultiplier(), module.requiredWorkers(), module.powerDrawKw())));
        addModuleMaterialTooltip(button, command);
        button.setOnAction(event -> {
            var controller = menubar.getHumanController();
            if (controller != null) { controller.stageCommand(command); button.setDisable(true); }
        });
        return button;
    }

    private javafx.scene.layout.HBox shipyardModuleButtons(OrbitalStation station) {
        var row = new javafx.scene.layout.HBox(8);
        if (gameState == null || menubar == null || playerEmpireId == null
                || !playerEmpireId.equals(station.ownerEntityId())) return row;
        for (var entry : com.spaceconquest.engine.ship.ShipyardTechnology.allYards().entrySet()) {
            String type = entry.getKey();
            var capability = entry.getValue();
            if (!capability.buildsShips() || capability.surface()
                    || !isDisplayedOrbitalYard(type)) continue;
            var module = capability.module(type);
            if (hasYardModuleOrProject(station, type)) continue;
            var command = new AddStationModuleCommand(station.id(), module.name(), type,
                    module.slotSize(), module.dryMassKg(), module.powerDrawKw(), module.powerOutputKw(),
                    module.workforceProfessionId(), module.requiredWorkers());
            if (!command.validate(gameState)) continue;
            var button = new Button(LocalizationCatalog.format("ui.stations.build_module_slots",
                    StationModuleDisplayNames.type(module), module.slotSize()));
            addModuleMaterialTooltip(button, command);
            button.setOnAction(event -> {
                var controller = menubar.getHumanController();
                if (controller != null) {
                    controller.stageCommand(command);
                    button.setDisable(true);
                }
            });
            row.getChildren().add(button);
        }
        return row;
    }

    private boolean isDisplayedOrbitalYard(String type) {
        return StationModule.TYPE_SHIPYARD_GRID.equalsIgnoreCase(type)
                || StationModule.TYPE_CAPITAL_SLIPWAY.equalsIgnoreCase(type);
    }

    private boolean hasYardModuleOrProject(OrbitalStation station, String type) {
        return station.modules().stream().anyMatch(module -> type.equalsIgnoreCase(module.type()))
                || gameState.constructionProjects().stream().anyMatch(project ->
                station.id().equals(project.targetStationId()) && project.plannedModule() != null
                        && type.equalsIgnoreCase(project.plannedModule().type()));
    }

    private Button commerceModuleButton(OrbitalStation station) {
        if (gameState == null || menubar == null || playerEmpireId == null
                || !playerEmpireId.equals(station.ownerEntityId())) return null;
        boolean alreadyPlanned = gameState.constructionProjects().stream()
                .anyMatch(project -> station.id().equals(project.targetStationId())
                        && project.plannedModule() != null
                        && StationModule.TYPE_COMMERCE.equalsIgnoreCase(project.plannedModule().type()));
        boolean hasCommerce = station.modules().stream().anyMatch(module ->
                StationModule.TYPE_COMMERCE.equalsIgnoreCase(module.type()));
        var command = AddStationModuleCommand.fromTemplate(station.id(), "orbital_commerce_hub");
        if (alreadyPlanned || hasCommerce || !command.validate(gameState)) return null;
        var module = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_commerce_hub").module();
        Button button = new Button(LocalizationCatalog.format("ui.stations.build_commerce_module",
                module.slotSize()));
        addModuleMaterialTooltip(button, command);
        button.setOnAction(event -> {
            HumanController controller = menubar.getHumanController();
            if (controller != null) {
                controller.stageCommand(command);
                button.setDisable(true);
            }
        });
        return button;
    }

    private javafx.scene.layout.HBox powerModuleButtons(OrbitalStation station) {
        var row = new javafx.scene.layout.HBox(8);
        if (gameState == null || menubar == null || playerEmpireId == null
                || !playerEmpireId.equals(station.ownerEntityId())) return row;
        for (var entry : com.spaceconquest.engine.ship.ShipyardTechnology
                .allStationModuleTemplates().entrySet()) {
            String templateId = entry.getKey();
            var template = entry.getValue();
            if (!isPowerModule(template.module())) continue;
            if (!StationModule.TYPE_SOLAR_ARRAY.equalsIgnoreCase(template.module().type())
                    && hasStationModuleOrProject(station, template.module())) continue;
            var command = AddStationModuleCommand.fromTemplate(station.id(), templateId);
            if (!command.validate(gameState)) continue;
            Button button = new Button(LocalizationCatalog.format("ui.stations.build_module_slots",
                    StationModuleDisplayNames.name(template.module()), template.module().slotSize()));
            addModuleMaterialTooltip(button, command);
            button.setOnAction(event -> {
                HumanController controller = menubar.getHumanController();
                if (controller != null) {
                    controller.stageCommand(command);
                    button.setDisable(true);
                }
            });
            row.getChildren().add(button);
        }
        return row;
    }

    private javafx.scene.layout.HBox controlModuleButtons(OrbitalStation station) {
        var row = new javafx.scene.layout.HBox(8);
        if (gameState == null || menubar == null || playerEmpireId == null
                || !playerEmpireId.equals(station.ownerEntityId())) return row;
        for (var entry : com.spaceconquest.engine.ship.ShipyardTechnology
                .allStationModuleTemplates().entrySet()) {
            String templateId = entry.getKey();
            var module = entry.getValue().module();
            if (!StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type())
                    || hasControlModuleOrProject(station, module.name())) continue;
            var command = AddStationModuleCommand.fromTemplate(station.id(), templateId);
            if (!command.validate(gameState)) continue;
            Button button = new Button(LocalizationCatalog.format("ui.stations.build_module_slots",
                    module.name(), module.slotSize()));
            addModuleMaterialTooltip(button, command);
            button.setOnAction(event -> {
                HumanController controller = menubar.getHumanController();
                if (controller != null) {
                    controller.stageCommand(command);
                    button.setDisable(true);
                }
            });
            row.getChildren().add(button);
        }
        return row;
    }

    private boolean hasControlModuleOrProject(OrbitalStation station, String moduleName) {
        return station.modules().stream().anyMatch(module -> moduleName.equals(module.name()))
                || gameState.constructionProjects().stream().anyMatch(project ->
                station.id().equals(project.targetStationId()) && project.plannedModule() != null
                        && moduleName.equals(project.plannedModule().name()));
    }

    private boolean isPowerModule(StationModule module) {
        return module.powerOutputKw() > 0 || module.powerStorageCapacityKwh() > 0;
    }

    private boolean hasStationModuleOrProject(OrbitalStation station, StationModule template) {
        return station.modules().stream().anyMatch(module -> samePowerModule(template, module))
                || gameState.constructionProjects().stream().anyMatch(project ->
                station.id().equals(project.targetStationId()) && project.plannedModule() != null
                        && samePowerModule(template, project.plannedModule()));
    }

    private boolean samePowerModule(StationModule template, StationModule installed) {
        if (template.powerStorageCapacityKwh() > 0) return installed.powerStorageCapacityKwh() > 0;
        if (template.powerFuelMaterialId() != null)
            return template.powerFuelMaterialId().equals(installed.powerFuelMaterialId());
        return template.type().equalsIgnoreCase(installed.type());
    }

    private Button habitationModuleButton(OrbitalStation station) {
        if (gameState == null || menubar == null || playerEmpireId == null
                || !playerEmpireId.equals(station.ownerEntityId())) return null;
        var command = AddStationModuleCommand.fromTemplate(station.id(), "orbital_habitation_block");
        if (!command.validate(gameState)) return null;
        var module = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_habitation_block").module();
        Button button = new Button(LocalizationCatalog.format("ui.stations.build_habitation_module",
                module.slotSize(), module.habitationCapacityResidents()));
        addModuleMaterialTooltip(button, command);
        button.setOnAction(event -> {
            HumanController controller = menubar.getHumanController();
            if (controller != null) {
                controller.stageCommand(command);
                button.setDisable(true);
            }
        });
        return button;
    }

    private Button lifeSupportModuleButton(OrbitalStation station) {
        if (gameState == null || menubar == null || playerEmpireId == null
                || !playerEmpireId.equals(station.ownerEntityId())) return null;
        var command = AddStationModuleCommand.fromTemplate(station.id(), "orbital_life_support");
        if (!command.validate(gameState)) return null;
        var module = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_life_support").module();
        Button button = new Button(LocalizationCatalog.format("ui.stations.build_life_support_module",
                module.slotSize(), module.habitationSupportCapacity()));
        addModuleMaterialTooltip(button, command);
        button.setOnAction(event -> {
            HumanController controller = menubar.getHumanController();
            if (controller != null) {
                controller.stageCommand(command);
                button.setDisable(true);
            }
        });
        return button;
    }

    private Button foodProductionModuleButton(OrbitalStation station) {
        if (gameState == null || menubar == null || playerEmpireId == null
                || !playerEmpireId.equals(station.ownerEntityId())) return null;
        var command = AddStationModuleCommand.fromTemplate(station.id(), "orbital_food_production");
        if (!command.validate(gameState)) return null;
        var module = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_food_production").module();
        Button button = new Button(LocalizationCatalog.format("ui.stations.build_food_production_module",
                module.slotSize(), module.foodProductionCapacityKgPerDay()));
        button.setTooltip(new javafx.scene.control.Tooltip(LocalizationCatalog.format(
                "ui.stations.food_production_details", module.cultivationFacilityCapacitySlots())));
        addModuleMaterialTooltip(button, command);
        button.setOnAction(event -> {
            HumanController controller = menubar.getHumanController();
            if (controller != null) {
                controller.stageCommand(command);
                button.setDisable(true);
            }
        });
        return button;
    }

    private void addModuleMaterialTooltip(Button button, AddStationModuleCommand command) {
        String quote = MaterialDisplayNames.quantitiesKg(command.materialQuote(gameState));
        String bill = LocalizationCatalog.format("ui.stations.module_materials_tooltip", quote);
        String existing = button.getTooltip() == null ? "" : button.getTooltip().getText();
        button.setTooltip(new javafx.scene.control.Tooltip(existing.isBlank() ? bill : existing + "\n\n" + bill));
    }

    private VBox createElevatorsSection() {
        VBox section = new VBox(10);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(25, 40, 70, 0.7); -fx-background-radius: 8; -fx-border-color: #f1c40f; -fx-border-width: 1; -fx-border-radius: 8;");

        Text header = new Text(LocalizationCatalog.text("ui.stations.view.elevator_section"));
        header.setFill(Color.GOLD);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        section.getChildren().add(header);

        if (elevators.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.stations.view.no_elevators"));
            empty.setFill(Color.LIGHTGRAY);
            section.getChildren().add(empty);
        } else {
            for (SpaceElevator elevator : elevators) {
                VBox card = new VBox(4);
                card.setPadding(new Insets(6));
                card.setStyle("-fx-background-color: rgba(15, 30, 55, 0.6); -fx-background-radius: 6;");

                Text eInfo = new Text(LocalizationCatalog.format("ui.stations.elevator.summary",
                        FleetDisplayNames.body(gameState, elevator.planetId()), organizationName(elevator.ownerEntityId()),
                        elevator.transitThroughputCapacityKgPerTurn(), elevator.surfaceToOrbitCostDiscount() * 100.0,
                        elevator.structuralIntegrityPercent()));
                eInfo.setFill(Color.LIGHTGREEN);
                eInfo.setFont(Font.font("Verdana", 11));

                card.getChildren().add(eInfo);
                section.getChildren().add(card);
            }
        }

        return section;
    }

    private String organizationName(String ownerId) {
        if (gameState == null || ownerId == null) return LocalizationCatalog.text("ui.economy.shipyard.unknown_organization");
        String empire = gameState.empires().stream().filter(item -> ownerId.equals(item.id()))
                .map(com.spaceconquest.engine.Empire::name).findFirst().orElse(null);
        if (empire != null) return empire;
        return gameState.corporations().stream().filter(item -> ownerId.equals(item.id()))
                .map(com.spaceconquest.engine.Corporation::name).findFirst()
                .orElse(LocalizationCatalog.text("ui.economy.shipyard.unknown_organization"));
    }
}
