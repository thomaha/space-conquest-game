package com.spaceconquest.frontend.empire;

import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.SpaceElevator;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.SolarRadiation;
import com.spaceconquest.frontend.CorporateDisplayNames;
import com.spaceconquest.frontend.LocalizationCatalog;
import com.spaceconquest.frontend.MaterialDisplayNames;
import com.spaceconquest.frontend.StationModuleDisplayNames;
import com.spaceconquest.control.command.AddStationModuleCommand;
import javafx.geometry.Insets;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Button;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

import java.util.List;

public class StationsTab {
    private final EmpireView parent;

    public StationsTab(EmpireView parent) {
        this.parent = parent;
    }

    public VBox buildStationsTabContent() {
        VBox container = new VBox(10);
        VBox.setVgrow(container, Priority.ALWAYS);

        ScrollPane scrollPane = new ScrollPane();
        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background: transparent; -fx-background-color: transparent;");
        scrollPane.setPadding(new Insets(6));
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        VBox content = new VBox(14);
        scrollPane.setContent(content);

        List<OrbitalStation> stations = parent.getOrbitalStationsForPlayerEmpire();
        List<SpaceElevator> elevators = parent.getSpaceElevatorsForPlayerEmpire();

        Text title = new Text(LocalizationCatalog.text("ui.stations.empire_tab.title"));
        title.setFill(Color.AQUA);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 16));
        content.getChildren().add(title);

        if (stations.isEmpty() && elevators.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.stations.empire_tab.empty"));
            empty.setFill(Color.LIGHTGRAY);
            content.getChildren().add(empty);
        } else {
            for (SpaceElevator elevator : elevators) {
                content.getChildren().add(createSpaceElevatorCard(elevator));
            }
            for (OrbitalStation station : stations) {
                content.getChildren().add(createStationCard(station));
            }
        }

        container.getChildren().add(scrollPane);
        return container;
    }

    private VBox createStationCard(OrbitalStation station) {
        VBox card = new VBox(8);
        card.setPadding(new Insets(12));
        card.setStyle("-fx-background-color: rgba(30, 45, 75, 0.7); -fx-background-radius: 8; -fx-border-color: #3498db; -fx-border-width: 1;");
        
        Text name = new Text(LocalizationCatalog.format("ui.stations.station_name", station.name()));
        name.setFill(Color.GOLD);
        name.setFont(Font.font("Verdana", FontWeight.BOLD, 14));
        
        String location = CorporateDisplayNames.headquarters(parent.getLatestGameState(), station.planetOrbitId());
        Text details = new Text(LocalizationCatalog.format("ui.stations.location_modules", location,
                station.modules() != null ? station.modules().size() : 0));
        details.setFill(Color.WHITE);
        
        card.getChildren().addAll(name, details);
        Text power = new Text(LocalizationCatalog.format("ui.stations.summary.power",
                station.currentPowerDemandKw(), station.currentPowerGenerationKw()));
        power.setFill(Color.LIGHTCYAN);
        card.getChildren().add(power);
        var state = parent.getLatestGameState();
        var combatPower = com.spaceconquest.frontend.OrbitalCombatPowerStatus.forStation(state, station);
        if (combatPower != null) {
            Text combat = new Text(combatPower.displayText());
            combat.setFill(Color.LIGHTCYAN);
            card.getChildren().add(combat);
        }
        var batteryStatus = com.spaceconquest.frontend.OrbitalBatteryStatus.forStation(state, station);
        if (batteryStatus != null) {
            Text battery = new Text(batteryStatus.displayText());
            battery.setFill(Color.LIGHTCYAN);
            card.getChildren().add(battery);
        }
        if (state != null) {
            Text sunlight = new Text(LocalizationCatalog.format("ui.stations.summary.solar_illumination",
                    SolarRadiation.stationFactor(state.solarSystems(), station)));
            sunlight.setFill(Color.LIGHTCYAN);
            card.getChildren().add(sunlight);
            for (var entry : com.spaceconquest.engine.ship.ShipyardTechnology
                    .allStationModuleTemplates().entrySet()) {
                String templateId = entry.getKey();
                var template = entry.getValue();
                if (template.module().powerOutputKw() <= 0
                        && template.module().powerStorageCapacityKwh() <= 0) continue;
                var command = AddStationModuleCommand.fromTemplate(station.id(), templateId);
                boolean installed = station.modules().stream().anyMatch(module ->
                        template.module().powerStorageCapacityKwh() > 0
                                ? module.powerStorageCapacityKwh() > 0
                                : template.module().powerFuelMaterialId() != null
                                ? template.module().powerFuelMaterialId().equals(module.powerFuelMaterialId())
                                : template.module().type().equalsIgnoreCase(module.type()));
                if (parent.getHumanController() != null && !installed && command.validate(state)) {
                    Button build = new Button(LocalizationCatalog.format("ui.stations.build_module_slots",
                            StationModuleDisplayNames.name(template.module()), template.module().slotSize()));
                    String materials = MaterialDisplayNames.quantitiesKg(command.materialQuote(state));
                    build.setTooltip(new javafx.scene.control.Tooltip(LocalizationCatalog.format(
                            "ui.stations.module_materials_tooltip", materials)));
                    build.setOnAction(event -> {
                        parent.getHumanController().stageCommand(command);
                        build.setDisable(true);
                    });
                    card.getChildren().add(build);
                }
            }
        }
        return card;
    }

    private VBox createSpaceElevatorCard(SpaceElevator elevator) {
        VBox card = new VBox(8);
        card.setPadding(new Insets(12));
        card.setStyle("-fx-background-color: rgba(45, 55, 90, 0.7); -fx-background-radius: 8; -fx-border-color: #f1c40f; -fx-border-width: 1;");
        
        String terminalName = CorporateDisplayNames.headquarters(parent.getLatestGameState(), elevator.planetId());
        Text name = new Text(LocalizationCatalog.format("ui.stations.elevator_name", terminalName));
        name.setFill(Color.GOLD);
        name.setFont(Font.font("Verdana", FontWeight.BOLD, 14));
        
        String operational = LocalizationCatalog.text(elevator.isOperational()
                ? "ui.stations.operational" : "ui.stations.offline");
        Text details = new Text(LocalizationCatalog.format("ui.stations.elevator_details", terminalName, operational));
        details.setFill(Color.WHITE);
        
        card.getChildren().addAll(name, details);
        return card;
    }
}
