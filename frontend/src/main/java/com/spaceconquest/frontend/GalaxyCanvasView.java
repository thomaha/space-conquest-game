package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.BuildMegastructureCommand;
import com.spaceconquest.control.command.ColonizePlanetCommand;
import com.spaceconquest.control.command.MoveFleetCommand;
import com.spaceconquest.control.command.ScanSystemCommand;
import com.spaceconquest.control.command.StartProspectingMissionCommand;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.galaxy.FogOfWarState;
import com.spaceconquest.engine.combat.FleetEngagementRecord;
import com.spaceconquest.engine.megastructure.Megastructure;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.IndependentShip;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * High-performance 2D Graphics Canvas displaying procedural stellar cartography, hyperlane graphs,
 * orbiting planetary bodies, animated fleet warp vectors and deep-space megastructures.
 */
public class GalaxyCanvasView {
    private record FleetProjectionRequest(long revision, List<SolarSystem> systems, List<Fleet> fleets,
                                         List<IndependentShip> independentShips, List<OrbitalStation> stations,
                                         GalaxyFleetProjection.Viewport viewport) {}

    private VBox root;
    private Canvas canvas;
    private Label statusLabel;
    private VBox contextActionRow;
    private VBox sensorContacts;
    private GameState snapshot;
    private final java.util.Set<String> expandedSensorSystems = new java.util.HashSet<>();
    private final Menubar menubar;
    private HumanController humanController;
    private String playerEmpireId = "terran_confederation";

    private final List<SolarSystem> solarSystems = new ArrayList<>();
    private final List<Fleet> fleets = new ArrayList<>();
    private final List<IndependentShip> independentShips = new ArrayList<>();
    private final List<Megastructure> megastructures = new ArrayList<>();
    private final List<OrbitalStation> orbitalStations = new ArrayList<>();
    private final List<FogOfWarState> fogOfWarStates = new ArrayList<>();
    private final List<FleetEngagementRecord> fleetEngagements = new ArrayList<>();
    private final AtomicLong fleetProjectionRevision = new AtomicLong();
    private final AtomicBoolean fleetProjectionRunning = new AtomicBoolean();
    private volatile FleetProjectionRequest latestFleetProjectionRequest;
    private volatile GalaxyFleetProjection.Positions fleetProjection;

    private double zoomFactor = 1.0;
    private double panOffsetX = 0.0;
    private double panOffsetY = 0.0;
    private double dragStartX = 0.0;
    private double dragStartY = 0.0;

    private SolarSystem selectedSystem = null;
    private Planet selectedPlanet = null;
    private Fleet selectedFleet = null;

    public GalaxyCanvasView(Menubar menubar) {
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
        root = new VBox(10);
        root.setPadding(new Insets(15));
        root.setStyle("-fx-background-color: rgba(10, 14, 28, 0.98); " +
                "-fx-border-color: #00cec9; -fx-border-width: 2; " +
                "-fx-border-radius: 8; -fx-background-radius: 8;");
        root.setPrefSize(960, 680);

        Text title = new Text(LocalizationCatalog.text("ui.map.title"));
        title.setFill(Color.WHITE);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 18));

        Button zoomInBtn = new Button(LocalizationCatalog.text("ui.map.zoom_in"));
        zoomInBtn.setStyle("-fx-background-color: #0984e3; -fx-text-fill: white; -fx-font-weight: bold;");
        zoomInBtn.setOnAction(e -> {
            zoomFactor = Math.min(3.0, zoomFactor + 0.2);
            requestFleetProjection();
            drawCanvas();
        });

        Button zoomOutBtn = new Button(LocalizationCatalog.text("ui.map.zoom_out"));
        zoomOutBtn.setStyle("-fx-background-color: #0984e3; -fx-text-fill: white; -fx-font-weight: bold;");
        zoomOutBtn.setOnAction(e -> {
            zoomFactor = Math.max(0.4, zoomFactor - 0.2);
            requestFleetProjection();
            drawCanvas();
        });

        Button resetViewBtn = new Button(LocalizationCatalog.text("ui.map.reset"));
        resetViewBtn.setStyle("-fx-background-color: #636e72; -fx-text-fill: white; -fx-font-weight: bold;");
        resetViewBtn.setOnAction(e -> {
            zoomFactor = 1.0;
            panOffsetX = 0.0;
            panOffsetY = 0.0;
            selectedFleet = null;
            selectedSystem = null;
            selectedPlanet = null;
            updateContextRow();
            requestFleetProjection();
            drawCanvas();
        });

        Button closeBtn = new Button(LocalizationCatalog.text("ui.common.close"));
        closeBtn.setStyle("-fx-background-color: #c0392b; -fx-text-fill: white; -fx-font-weight: bold;");
        closeBtn.setOnAction(e -> hide());

        HBox controls = new HBox(10, title);
        controls.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(title, Priority.ALWAYS);

        javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        controls.getChildren().addAll(spacer, zoomInBtn, zoomOutBtn, resetViewBtn, closeBtn);

        canvas = new Canvas(920, 520);
        canvas.setStyle("-fx-background-color: #050811;");

        setupCanvasInteractions();

        statusLabel = new Label(LocalizationCatalog.text("ui.map.ready"));
        statusLabel.setTextFill(Color.LIGHTCYAN);
        statusLabel.setFont(Font.font("Verdana", 11));

        contextActionRow = new VBox(8);
        contextActionRow.setAlignment(Pos.CENTER_LEFT);
        contextActionRow.setPadding(new Insets(5));
        contextActionRow.setStyle("-fx-background-color: rgba(20, 30, 55, 0.7); -fx-background-radius: 6;");
        sensorContacts = new VBox(4);
        updateContextRow();

        root.getChildren().addAll(controls, canvas, statusLabel, contextActionRow, sensorContacts);
        root.setVisible(false);
    }

    private void setupCanvasInteractions() {
        canvas.setOnMousePressed(e -> {
            dragStartX = e.getX() - panOffsetX;
            dragStartY = e.getY() - panOffsetY;
        });

        canvas.setOnMouseDragged(e -> {
            panOffsetX = e.getX() - dragStartX;
            panOffsetY = e.getY() - dragStartY;
            drawCanvas();
        });
        canvas.setOnMouseReleased(e -> requestFleetProjection());

        canvas.setOnMouseClicked(e -> {
            double cx = canvas.getWidth() / 2.0 + panOffsetX;
            double cy = canvas.getHeight() / 2.0 + panOffsetY;
            double mouseX = e.getX();
            double mouseY = e.getY();

            if (e.getButton() == MouseButton.PRIMARY) {
                handlePrimaryClick(cx, cy, mouseX, mouseY);
            } else if (e.getButton() == MouseButton.SECONDARY && selectedFleet != null) {
                handleSecondaryClick(cx, cy, mouseX, mouseY);
            }
        });
    }

    private void handlePrimaryClick(double cx, double cy, double mouseX, double mouseY) {
        Fleet hitFleet = findHitFleet(cx, cy, mouseX, mouseY);
        if (hitFleet != null) {
            selectedFleet = hitFleet;
            selectedSystem = null;
            selectedPlanet = null;
            statusLabel.setText(LocalizationCatalog.format("ui.map.selected_fleet",
                    hitFleet.name(), hitFleet.ships().size()));
            statusLabel.setTextFill(Color.LIGHTGREEN);
            updateContextRow();
            drawCanvas();
            return;
        }

        HitResult hit = findHitPlanetOrSystem(cx, cy, mouseX, mouseY);
        if (hit.planet != null) {
            selectedPlanet = hit.planet;
            selectedSystem = hit.system;
            selectedFleet = null;
            statusLabel.setText(LocalizationCatalog.format("ui.map.target_planet",
                    planetName(hit.planet), PlanetaryBodyEntry.typeName(hit.planet.type()),
                    PlanetaryBodyEntry.atmosphereName(hit.planet.atmosphere()), systemName(hit.system)));
            statusLabel.setTextFill(Color.GOLD);
        } else if (hit.system != null) {
            selectedSystem = hit.system;
            selectedPlanet = null;
            selectedFleet = null;
            statusLabel.setText(LocalizationCatalog.format("ui.map.target_system",
                    systemName(hit.system), hit.system.planets().size()));
            statusLabel.setTextFill(Color.GOLD);
        } else {
            selectedFleet = null;
            selectedSystem = null;
            selectedPlanet = null;
            statusLabel.setText(LocalizationCatalog.text("ui.map.ready_inspect"));
            statusLabel.setTextFill(Color.LIGHTCYAN);
        }

        updateContextRow();
        drawCanvas();
    }

    private record HitResult(SolarSystem system, Planet planet) {}

    private Fleet findHitFleet(double cx, double cy, double mouseX, double mouseY) {
        for (Fleet f : fleets) {
            if (!isFleetVisible(f)) continue;
            Point2D position = fleetPixel(f);
            if (Math.hypot(mouseX - position.getX(), mouseY - position.getY())
                    < 15.0 * zoomFactor) {
                return f;
            }
        }
        return null;
    }

    private HitResult findHitPlanetOrSystem(double cx, double cy, double mouseX, double mouseY) {
        for (SolarSystem sys : solarSystems) {
            double sx = cx + sys.x() * 1.5 * zoomFactor;
            double sy = cy + sys.y() * 1.5 * zoomFactor;

            int pIndex = 1;
            for (Planet p : sys.planets()) {
                double orbitRadius = (25.0 + pIndex * 15.0) * zoomFactor;
                double angle = (pIndex * 1.2);
                double px = sx + Math.cos(angle) * orbitRadius;
                double py = sy + Math.sin(angle) * orbitRadius;

                if (Math.hypot(mouseX - px, mouseY - py) < 10.0 * zoomFactor) {
                    return new HitResult(sys, p);
                }
                pIndex++;
            }

            if (Math.hypot(mouseX - sx, mouseY - sy) < 20.0 * zoomFactor) {
                return new HitResult(sys, null);
            }
        }
        return new HitResult(null, null);
    }

    private void handleSecondaryClick(double cx, double cy, double mouseX, double mouseY) {
        SolarSystem targetSys = null;
        double closestDist = Double.MAX_VALUE;

        for (SolarSystem sys : solarSystems) {
            double sx = cx + sys.x() * 1.5 * zoomFactor;
            double sy = cy + sys.y() * 1.5 * zoomFactor;
            double d = Math.hypot(mouseX - sx, mouseY - sy);
            if (d < 40.0 * zoomFactor && d < closestDist) {
                closestDist = d;
                targetSys = sys;
            }
        }

        if (targetSys != null && humanController != null) {
            humanController.stageCommand(new MoveFleetCommand(selectedFleet.id(), targetSys.id()));
            statusLabel.setText(LocalizationCatalog.format("ui.map.fleet_dispatched",
                    selectedFleet.name(), systemName(targetSys)));
            statusLabel.setTextFill(Color.LIGHTGREEN);
            drawCanvas();
        }
    }

    private void updateContextRow() {
        contextActionRow.getChildren().clear();
        sensorContacts.getChildren().clear();
        String contactSystem = selectedSystem != null ? selectedSystem.id() : selectedFleet != null ? selectedFleet.currentSystemId() : null;
        if (snapshot != null && contactSystem != null) sensorContacts.getChildren().add(SensorContactCard.create(
                snapshot, playerEmpireId, contactSystem, selectedFleet, () -> snapshot, expandedSensorSystems, contactSystem));

        if (selectedPlanet != null) {
            populatePlanetActions();
        } else if (selectedSystem != null) {
            populateSystemActions();
        } else if (selectedFleet != null) {
            populateFleetActions();
        } else {
            Label noSel = new Label(LocalizationCatalog.text("ui.map.no_selection"));
            noSel.setTextFill(Color.LIGHTGRAY);
            contextActionRow.getChildren().add(noSel);
        }
    }

    private void populatePlanetActions() {
        Label targetLbl = new Label(LocalizationCatalog.format("ui.map.planet_actions", planetName(selectedPlanet)));
        targetLbl.setTextFill(Color.GOLD);
        targetLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 11));

        Button prospectBtn = new Button(LocalizationCatalog.text("ui.map.establish_survey"));
        prospectBtn.setStyle("-fx-background-color: #6c5ce7; -fx-text-fill: white; -fx-font-size: 10px; -fx-font-weight: bold;");
        prospectBtn.setOnAction(e -> {
            if (humanController != null) {
                humanController.stageCommand(new StartProspectingMissionCommand(selectedPlanet.id(), playerEmpireId));
                statusLabel.setText(LocalizationCatalog.format("ui.map.survey_requested", planetName(selectedPlanet)));
                statusLabel.setTextFill(Color.LIGHTGREEN);
            }
        });

        Button detailsBtn = new Button(LocalizationCatalog.text("ui.map.planet.open_details"));
        detailsBtn.setStyle("-fx-background-color: #0984e3; -fx-text-fill: white; -fx-font-size: 10px; -fx-font-weight: bold;");
        detailsBtn.setDisable(menubar == null || snapshot == null);
        detailsBtn.setOnAction(e -> {
            if (menubar != null && snapshot != null) menubar.showPlanetDetails(
                    PlanetaryBodyEntry.fromPlanet(selectedPlanet, selectedSystem, snapshot.geologicalDeposits()));
        });

        Button colonizeBtn = new Button(LocalizationCatalog.text("ui.colonization.deploy"));
        colonizeBtn.setStyle("-fx-background-color: #16a085; -fx-text-fill: white; -fx-font-size: 10px; -fx-font-weight: bold;");
        var colonyFleet = new ComboBox<com.spaceconquest.engine.ship.Fleet>();
        colonyFleet.setId("map-colony-fleet");
        colonyFleet.setPromptText(LocalizationCatalog.text("ui.colonization.select_fleet"));
        colonyFleet.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(com.spaceconquest.engine.ship.Fleet fleet) {
                return fleet == null ? "" : fleet.name();
            }
            @Override public com.spaceconquest.engine.ship.Fleet fromString(String value) { return null; }
        });
        colonyFleet.getItems().setAll(eligibleColonyFleets(selectedSystem, selectedPlanet));
        colonyFleet.getSelectionModel().selectFirst();
        boolean targetUnsettled = selectedPlanet.populations().stream()
                .mapToLong(com.spaceconquest.engine.Population::totalCount).sum() == 0;
        colonizeBtn.setDisable(colonyFleet.getItems().isEmpty() || !targetUnsettled || humanController == null);
        colonizeBtn.setTooltip(new javafx.scene.control.Tooltip(LocalizationCatalog.text(colonyFleet.getItems().isEmpty()
                ? colonizationBlocker(selectedSystem, selectedPlanet) : !targetUnsettled
                ? "ui.colonization.target_settled" : "ui.colonization.deploy_tooltip")));
        colonizeBtn.setOnAction(e -> {
            var fleet = colonyFleet.getValue();
            var command = fleet == null ? null : new ColonizePlanetCommand(
                    playerEmpireId, selectedSystem.id(), selectedPlanet.id(), fleet.id());
            if (humanController != null && snapshot != null && command != null && command.validate(snapshot)) {
                humanController.stageCommand(command);
                statusLabel.setText(LocalizationCatalog.format("ui.colonization.queued",
                        fleet.name(), selectedPlanet.name()));
                statusLabel.setTextFill(Color.LIGHTGREEN);
            } else {
                statusLabel.setText(LocalizationCatalog.text("ui.colonization.requirements_changed"));
                statusLabel.setTextFill(Color.SALMON);
            }
        });

        contextActionRow.getChildren().add(targetLbl);
        contextActionRow.getChildren().add(new HBox(10, prospectBtn, detailsBtn, colonyFleet, colonizeBtn));
    }

    private List<com.spaceconquest.engine.ship.Fleet> eligibleColonyFleets(SolarSystem system, Planet planet) {
        if (snapshot == null || system == null || planet == null) return List.of();
        return snapshot.fleets().stream()
                .filter(fleet -> playerEmpireId.equals(fleet.ownerEntityId())
                        && system.id().equals(fleet.currentSystemId())
                        && !fleet.hasInterstellarOrder()
                        && fleet.location().isAt(com.spaceconquest.engine.ship.FleetLocation.Site.orbit(planet.id()))
                        && com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(snapshot, fleet)
                        && com.spaceconquest.engine.combat.ColonizationProcessor
                        .hasResearchedColonizationModule(snapshot, playerEmpireId, fleet))
                .toList();
    }

    private String colonizationBlocker(SolarSystem system, Planet planet) {
        if (snapshot == null || system == null || planet == null) return "ui.colonization.no_eligible_fleet";
        var orbitingFleets = snapshot.fleets().stream()
                .filter(fleet -> playerEmpireId.equals(fleet.ownerEntityId())
                        && system.id().equals(fleet.currentSystemId()) && !fleet.hasInterstellarOrder()
                        && fleet.location().isAt(com.spaceconquest.engine.ship.FleetLocation.Site.orbit(planet.id()))
                        && com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(snapshot, fleet))
                .toList();
        var designs = orbitingFleets.stream().flatMap(fleet -> fleet.ships().stream())
                .flatMap(ship -> snapshot.shipDesigns().stream().filter(design -> design.id().equals(ship.designId())))
                .toList();
        if (designs.isEmpty()) return "ui.colonization.no_eligible_fleet";
        var owner = snapshot.empires().stream().filter(empire -> playerEmpireId.equals(empire.id())).findFirst().orElse(null);
        boolean researched = com.spaceconquest.engine.ship.ShipApplicationProduction.technologyModuleIds().stream()
                .filter(id -> {
                    var module = com.spaceconquest.engine.ship.ShipComponentCatalog.module(id);
                    return module != null && module.operationalStats().getOrDefault("colonizationCapacity", 0.0) > 0;
                })
                .map(com.spaceconquest.engine.ship.ShipApplicationProduction::applicationId)
                .filter(java.util.Objects::nonNull)
                .anyMatch(app -> com.spaceconquest.engine.technology.ApplicationProduction.isAvailable(owner, app));
        if (!researched) return "ui.colonization.research_required";
        boolean moduleInstalled = designs.stream()
                .anyMatch(com.spaceconquest.engine.combat.ColonizationProcessor::hasColonizationModule);
        return moduleInstalled ? "ui.colonization.no_eligible_fleet" : "ui.colonization.module_required";
    }

    private void populateSystemActions() {
        boolean explored = isSystemExplored(selectedSystem.id());
        Label targetLbl = new Label(LocalizationCatalog.format(explored
                        ? "ui.map.system_actions" : "ui.map.system_actions_unexplored",
                systemName(selectedSystem)));
        targetLbl.setTextFill(explored ? Color.GOLD : Color.ORANGERED);
        targetLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 11));
        FleetEngagementRecord recentBattle = explored ? recentPlayerEngagement(selectedSystem.id()) : null;
        if (recentBattle != null) {
            Label battleSummary = new Label(combatSummary(recentBattle));
            battleSummary.setTextFill(Color.LIGHTCYAN);
            battleSummary.setWrapText(true);
            contextActionRow.getChildren().add(battleSummary);
        }

        if (!explored) {
            Button scanBtn = new Button(LocalizationCatalog.text("ui.map.launch_scan"));
            scanBtn.setStyle("-fx-background-color: #9b59b6; -fx-text-fill: white; -fx-font-size: 10px; -fx-font-weight: bold;");
            scanBtn.setOnAction(e -> {
                if (humanController != null) {
                    humanController.stageCommand(new ScanSystemCommand(playerEmpireId, selectedSystem.id()));
                    statusLabel.setText(LocalizationCatalog.format("ui.map.scan_dispatched", systemName(selectedSystem)));
                    statusLabel.setTextFill(Color.LIGHTGREEN);
                }
            });
            contextActionRow.getChildren().add(targetLbl);
            contextActionRow.getChildren().add(new HBox(10, scanBtn));
        } else {
            Button stationBtn = new Button(LocalizationCatalog.text("ui.stations.open_builder"));
            stationBtn.setStyle("-fx-background-color: #d63031; -fx-text-fill: white; -fx-font-size: 10px; -fx-font-weight: bold;");
            stationBtn.setOnAction(e -> {
                if (humanController != null) {
                    menubar.hideAllPanels();
                    menubar.openPage();
                    menubar.getOrbitalStationView().showForSystem(selectedSystem.id());
                }
            });

            Button dysonBtn = new Button(LocalizationCatalog.text("ui.map.commission_dyson_swarm"));
            dysonBtn.setStyle("-fx-background-color: #f39c12; -fx-text-fill: white; -fx-font-size: 10px; -fx-font-weight: bold;");
            dysonBtn.setOnAction(e -> {
                if (humanController != null) {
                    humanController.stageCommand(new BuildMegastructureCommand(playerEmpireId, "dyson_swarm",
                            selectedSystem.id(), null, LocalizationCatalog.text("ui.map.dyson_project_name")));
                    statusLabel.setText(LocalizationCatalog.format("ui.map.dyson_commissioned", systemName(selectedSystem)));
                    statusLabel.setTextFill(Color.LIGHTGREEN);
                }
            });

            contextActionRow.getChildren().add(targetLbl);
            Label sovereignty = new Label(SystemSovereigntyDisplayNames.summary(snapshot, selectedSystem.id()));
            sovereignty.setTextFill(Color.LIGHTGRAY);
            contextActionRow.getChildren().add(sovereignty);
            contextActionRow.getChildren().add(new HBox(10, stationBtn, dysonBtn));
        }
        if (explored) contextActionRow.getChildren().add(createSystemOrbitalStationsSection());
    }

    private VBox createSystemOrbitalStationsSection() {
        VBox section = new VBox(4);
        Label title = new Label(LocalizationCatalog.text("ui.stations.system_section"));
        title.setTextFill(Color.LIGHTCYAN);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 11));
        section.getChildren().add(title);
        var stations = orbitalStations.stream().filter(station -> selectedSystem.id().equals(station.systemId())).toList();
        if (stations.isEmpty()) {
            Label empty = new Label(LocalizationCatalog.text("ui.stations.system_empty"));
            empty.setTextFill(Color.LIGHTGRAY);
            section.getChildren().add(empty);
        } else {
            stations.forEach(station -> {
                Label item = new Label(OrbitalStationDisplayNames.summary(snapshot, station));
                item.setTextFill(Color.WHITE);
                item.setWrapText(true);
                section.getChildren().add(item);
            });
        }
        return section;
    }

    private String combatSummary(FleetEngagementRecord engagement) {
        String result = "DRAW".equalsIgnoreCase(engagement.winnerEmpireId())
                ? LocalizationCatalog.text("ui.map.combat.in_progress") : winnerSummary(engagement.winnerEmpireId());
        int destroyed = engagement.destroyedShipIds().size();
        String losses = LocalizationCatalog.format(destroyed == 1
                        ? "ui.map.combat.one_ship_destroyed" : "ui.map.combat.ships_destroyed",
                destroyed);
        return LocalizationCatalog.format("ui.map.combat.summary", engagement.turn(), result, losses);
    }

    private String winnerSummary(String winnerId) {
        String winner = empireName(winnerId);
        return winner.isBlank() ? LocalizationCatalog.text("ui.map.combat.no_victor")
                : LocalizationCatalog.format("ui.map.combat.winner", winner);
    }

    private String systemName(SolarSystem system) {
        return system == null ? LocalizationCatalog.text("ui.fleets.unknown_system")
                : LocalizationCatalog.textOr("system." + system.id() + ".name", system.name());
    }

    private String planetName(Planet planet) {
        return planet == null ? LocalizationCatalog.text("ui.fleets.unknown_site")
                : LocalizationCatalog.textOr("body." + planet.id() + ".name", planet.name());
    }

    private String empireName(String empireId) {
        if (empireId == null || empireId.isBlank() || snapshot == null) return "";
        return snapshot.empires().stream().filter(empire -> empireId.equals(empire.id()))
                .map(com.spaceconquest.engine.Empire::name).findFirst()
                .orElse(LocalizationCatalog.text("ui.map.unknown_empire"));
    }

    private void populateFleetActions() {
        Label fleetLbl = new Label(LocalizationCatalog.format("ui.map.fleet_actions", selectedFleet.name()));
        fleetLbl.setTextFill(Color.LIGHTCYAN);
        fleetLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 11));
        contextActionRow.getChildren().add(fleetLbl);
    }

    public VBox getRoot() {
        return root;
    }

    public void show() {
        updateContextRow();
        root.setVisible(true);
        requestFleetProjection();
        drawCanvas();
        root.toFront();
    }

    public void hide() {
        root.setVisible(false);
        if (menubar != null) {
            menubar.closePage();
        }
    }

    public void updateData(List<SolarSystem> newSystems, List<Fleet> newFleets, List<Megastructure> newMegastructures) {
        updateData(newSystems, newFleets, newMegastructures, List.of());
    }

    public void updateData(List<SolarSystem> newSystems, List<Fleet> newFleets, List<Megastructure> newMegastructures, List<FogOfWarState> newFOW) {
        snapshot = null;
        fleetEngagements.clear();
        updateData(newSystems, newFleets, List.of(), newMegastructures, newFOW, List.of());
    }

    public void updateData(GameState state) {
        snapshot = state;
        fleetEngagements.clear();
        if (state.fleetEngagements() != null) fleetEngagements.addAll(state.fleetEngagements());
        updateData(state.solarSystems(), state.fleets(), state.independentShips(), state.megastructures(),
                state.fogOfWarStates(), state.orbitalStations());
    }

    private void updateData(List<SolarSystem> newSystems, List<Fleet> newFleets, List<IndependentShip> newIndependentShips,
                            List<Megastructure> newMegastructures, List<FogOfWarState> newFOW,
                            List<OrbitalStation> newStations) {
        solarSystems.clear();
        if (newSystems != null) solarSystems.addAll(newSystems);

        fleets.clear();
        if (newFleets != null) fleets.addAll(newFleets);

        independentShips.clear();
        if (newIndependentShips != null) independentShips.addAll(newIndependentShips);

        megastructures.clear();
        if (newMegastructures != null) megastructures.addAll(newMegastructures);

        orbitalStations.clear();
        if (newStations != null) orbitalStations.addAll(newStations);

        fogOfWarStates.clear();
        if (newFOW != null) fogOfWarStates.addAll(newFOW);
        if (selectedFleet != null) {
            selectedFleet = fleets.stream().filter(fleet -> fleet.id().equals(selectedFleet.id()) && isFleetVisible(fleet))
                    .findFirst().orElse(null);
        }

        if (root.isVisible()) {
            updateContextRow();
            requestFleetProjection();
            drawCanvas();
        }
    }

    private boolean isFleetVisible(Fleet fleet) {
        return playerEmpireId.equals(fleet.ownerEntityId()) || fogOfWarStates.stream()
                .anyMatch(fog -> playerEmpireId.equals(fog.empireId()) && fog.isFleetDetected(fleet.id()));
    }

    public boolean isSystemExplored(String systemId) {
        if (fogOfWarStates.isEmpty()) return true;
        for (FogOfWarState s : fogOfWarStates) {
            if (s.empireId().equals(playerEmpireId)) {
                return s.isSystemExplored(systemId);
            }
        }
        return true;
    }

    private void drawCanvas() {
        GraphicsContext gc = canvas.getGraphicsContext2D();
        double w = canvas.getWidth();
        double h = canvas.getHeight();

        drawBackground(gc, w, h);

        double centerX = w / 2.0 + panOffsetX;
        double centerY = h / 2.0 + panOffsetY;
        var viewport = currentViewport();
        var positions = fleetProjection;
        if (positions != null && !positions.viewport().equals(viewport)) positions = null;

        drawHyperlanes(gc, centerX, centerY);
        drawSolarSystems(gc, centerX, centerY);
        drawCombatIndicators(gc, centerX, centerY);
        drawFleets(gc, centerX, centerY, positions);
        drawIndependentShips(gc, positions);
        drawMegastructures(gc, centerX, centerY);
    }

    private void drawBackground(GraphicsContext gc, double w, double h) {
        gc.setFill(Color.web("#060a17"));
        gc.fillRect(0, 0, w, h);

        gc.setFill(Color.web("#2c3e50"));
        for (int i = 0; i < 60; i++) {
            double rx = ((i * 12345) % (int) w);
            double ry = ((i * 67891) % (int) h);
            gc.fillOval(rx, ry, (i % 2 == 0) ? 1.5 : 2.5, (i % 2 == 0) ? 1.5 : 2.5);
        }
    }

    private void drawHyperlanes(GraphicsContext gc, double centerX, double centerY) {
        gc.setStroke(Color.web("#1abc9c", 0.4));
        gc.setLineWidth(1.5 * zoomFactor);
        for (int i = 0; i < solarSystems.size(); i++) {
            SolarSystem s1 = solarSystems.get(i);
            double x1 = centerX + s1.x() * 1.5 * zoomFactor;
            double y1 = centerY + s1.y() * 1.5 * zoomFactor;

            for (int j = i + 1; j < solarSystems.size(); j++) {
                SolarSystem s2 = solarSystems.get(j);
                double x2 = centerX + s2.x() * 1.5 * zoomFactor;
                double y2 = centerY + s2.y() * 1.5 * zoomFactor;

                double dist = Math.hypot(x2 - x1, y2 - y1);
                if (dist < 300.0 * zoomFactor) {
                    gc.strokeLine(x1, y1, x2, y2);
                }
            }
        }
    }

    private void drawSolarSystems(GraphicsContext gc, double centerX, double centerY) {
        for (SolarSystem sys : solarSystems) {
            double sx = centerX + sys.x() * 1.5 * zoomFactor;
            double sy = centerY + sys.y() * 1.5 * zoomFactor;

            boolean isSystemSelected = selectedSystem != null && selectedSystem.id().equals(sys.id());
            boolean explored = isSystemExplored(sys.id());

            if (isSystemSelected) {
                gc.setStroke(explored ? Color.GOLD : Color.ORANGERED);
                gc.setLineWidth(2.0);
                gc.strokeOval(sx - 20 * zoomFactor, sy - 20 * zoomFactor, 40 * zoomFactor, 40 * zoomFactor);
            }

            if (!explored) {
                gc.setFill(Color.web("#576574", 0.4));
                gc.fillOval(sx - 16 * zoomFactor, sy - 16 * zoomFactor, 32 * zoomFactor, 32 * zoomFactor);
                gc.setFill(Color.web("#718093"));
                gc.fillOval(sx - 7 * zoomFactor, sy - 7 * zoomFactor, 14 * zoomFactor, 14 * zoomFactor);
                gc.setFill(Color.LIGHTGRAY);
                gc.setFont(Font.font("Verdana", FontWeight.NORMAL, 9 * zoomFactor));
                gc.fillText(LocalizationCatalog.format("ui.map.system.fog_label", systemName(sys)),
                        sx - 25 * zoomFactor, sy + 20 * zoomFactor);
                continue;
            }

            gc.setFill(Color.web("#f39c12", 0.3));
            gc.fillOval(sx - 14 * zoomFactor, sy - 14 * zoomFactor, 28 * zoomFactor, 28 * zoomFactor);
            gc.setFill(Color.web("#f1c40f"));
            gc.fillOval(sx - 8 * zoomFactor, sy - 8 * zoomFactor, 16 * zoomFactor, 16 * zoomFactor);
            gc.setFill(Color.WHITE);
            gc.setFont(Font.font("Verdana", FontWeight.BOLD, 10 * zoomFactor));
            gc.fillText(systemName(sys), sx - 15 * zoomFactor, sy + 20 * zoomFactor);

            drawPlanetsForSystem(gc, sys, sx, sy);
        }
    }

    private void drawPlanetsForSystem(GraphicsContext gc, SolarSystem sys, double sx, double sy) {
        int pIndex = 1;
        for (Planet p : sys.planets()) {
            double orbitRadius = (25.0 + pIndex * 15.0) * zoomFactor;
            gc.setStroke(Color.web("#34495e", 0.5));
            gc.setLineWidth(1.0);
            gc.strokeOval(sx - orbitRadius, sy - orbitRadius, orbitRadius * 2, orbitRadius * 2);

            double angle = (pIndex * 1.2);
            double px = sx + Math.cos(angle) * orbitRadius;
            double py = sy + Math.sin(angle) * orbitRadius;

            boolean isPlanetSelected = selectedPlanet != null && selectedPlanet.id().equals(p.id());
            if (isPlanetSelected) {
                gc.setStroke(Color.AQUA);
                gc.setLineWidth(2.0);
                gc.strokeOval(px - 8 * zoomFactor, py - 8 * zoomFactor, 16 * zoomFactor, 16 * zoomFactor);
            }

            gc.setFill(p.populations().isEmpty() ? Color.web("#7f8c8d") : Color.web("#2ecc71"));
            gc.fillOval(px - 4 * zoomFactor, py - 4 * zoomFactor, 8 * zoomFactor, 8 * zoomFactor);

            pIndex++;
        }
    }

    private Point2D fleetPixel(Fleet fleet) {
        return GalaxyFleetProjection.position(fleet, solarSystems, orbitalStations, currentViewport());
    }

    private GalaxyFleetProjection.Viewport currentViewport() {
        return new GalaxyFleetProjection.Viewport(canvas.getWidth(), canvas.getHeight(),
                panOffsetX, panOffsetY, zoomFactor);
    }

    private void requestFleetProjection() {
        if (root == null || !root.isVisible()) return;
        var request = new FleetProjectionRequest(fleetProjectionRevision.incrementAndGet(),
                List.copyOf(solarSystems), List.copyOf(fleets), List.copyOf(independentShips),
                List.copyOf(orbitalStations), currentViewport());
        latestFleetProjectionRequest = request;
        startFleetProjection();
    }

    private void startFleetProjection() {
        if (!fleetProjectionRunning.compareAndSet(false, true)) return;
        FleetProjectionRequest request = latestFleetProjectionRequest;
        FrontendWorkPool.supplyAsync(() -> GalaxyFleetProjection.project(request.systems(), request.fleets(),
                request.independentShips(), request.stations(), request.viewport()))
                .whenComplete((positions, failure) -> javafx.application.Platform.runLater(() -> {
                    fleetProjectionRunning.set(false);
                    FleetProjectionRequest latest = latestFleetProjectionRequest;
                    if (failure == null && latest != null && latest.revision() == request.revision()) {
                        fleetProjection = positions;
                        if (root.isVisible()) drawCanvas();
                    }
                    if (latest != null && latest.revision() != request.revision()) startFleetProjection();
                }));
    }

    private Point2D systemPixel(SolarSystem system, double centerX, double centerY) {
        return new Point2D(centerX + system.x() * 1.5 * zoomFactor,
                centerY + system.y() * 1.5 * zoomFactor);
    }

    private void drawFleets(GraphicsContext gc, double centerX, double centerY,
                            GalaxyFleetProjection.Positions positions) {
        for (Fleet fleet : fleets) {
            if (!isFleetVisible(fleet)) continue;
            Point2D position = positions == null ? null : positions.fleets().get(fleet.id());
            if (position == null) position = fleetPixel(fleet);
            double fx = position.getX();
            double fy = position.getY();

            boolean isFleetSelected = selectedFleet != null && selectedFleet.id().equals(fleet.id());
            if (isFleetSelected) {
                gc.setStroke(Color.CYAN);
                gc.setLineWidth(2.0);
                gc.strokeOval(fx - 12 * zoomFactor, fy - 12 * zoomFactor, 24 * zoomFactor, 24 * zoomFactor);
            }

            gc.setFill(fleet.isInterstellarTransit() ? Color.web("#9b59b6") : Color.web("#e74c3c"));
            gc.fillPolygon(
                    new double[]{fx, fx - 5 * zoomFactor, fx + 5 * zoomFactor},
                    new double[]{fy - 7 * zoomFactor, fy + 5 * zoomFactor, fy + 5 * zoomFactor},
                    3
            );

            if (fleet.isInterstellarTransit()) {
                for (SolarSystem sys : solarSystems) {
                    if (sys.id().equalsIgnoreCase(fleet.targetSystemId())) {
                        double tx = centerX + sys.x() * 1.5 * zoomFactor;
                        double ty = centerY + sys.y() * 1.5 * zoomFactor;
                        gc.setStroke(Color.web("#9b59b6", 0.7));
                        gc.setLineWidth(1.5);
                        gc.strokeLine(fx, fy, tx, ty);
                        break;
                    }
                }
            }
        }
    }

    private void drawIndependentShips(GraphicsContext gc, GalaxyFleetProjection.Positions positions) {
        for (IndependentShip ship : independentShips) {
            boolean owned = playerEmpireId.equals(ship.ownerEntityId());
            boolean detected = fogOfWarStates.stream().anyMatch(fog -> playerEmpireId.equals(fog.empireId())
                    && fog.isFleetDetected(ship.id()));
            if (!owned && !detected) continue;
            Point2D point = positions == null ? null : positions.independentShips().get(ship.id());
            if (point == null) point = fleetPixel(ship.asFleetProxy());
            double radius = Math.max(3.5, 4.5 * zoomFactor);
            gc.setFill(owned ? Color.web("#1abc9c") : Color.web("#f39c12"));
            gc.fillOval(point.getX() - radius, point.getY() - radius, radius * 2, radius * 2);
            gc.setStroke(Color.web("#071018"));
            gc.setLineWidth(Math.max(0.8, zoomFactor));
            gc.strokeOval(point.getX() - radius, point.getY() - radius, radius * 2, radius * 2);
        }
    }

    private void drawCombatIndicators(GraphicsContext gc, double centerX, double centerY) {
        if (snapshot == null) return;
        for (SolarSystem system : solarSystems) {
            if (!isSystemExplored(system.id())) continue;
            FleetEngagementRecord engagement = recentPlayerEngagement(system.id());
            if (engagement == null) continue;
            Point2D point = systemPixel(system, centerX, centerY);
            double radius = 18 * zoomFactor;
            gc.setStroke(Color.web("#ff6b6b"));
            gc.setLineWidth(Math.max(1.5, 2 * zoomFactor));
            gc.strokeOval(point.getX() - radius, point.getY() - radius, radius * 2, radius * 2);
            gc.setFill(Color.web("#ff6b6b"));
            gc.setFont(Font.font("Verdana", FontWeight.BOLD, Math.max(8, 9 * zoomFactor)));
            gc.fillText(LocalizationCatalog.text("ui.map.combat.marker"),
                    point.getX() + radius, point.getY() - radius);
        }
    }

    private FleetEngagementRecord recentPlayerEngagement(String systemId) {
        long currentTurn = snapshot.turn();
        return fleetEngagements.stream()
                .filter(event -> systemId.equals(event.systemId()))
                .filter(event -> playerEmpireId.equals(event.attackerEmpireId())
                        || playerEmpireId.equals(event.defenderEmpireId()))
                .filter(event -> currentTurn >= event.turn() && currentTurn - event.turn() <= 2)
                .reduce((first, latest) -> latest)
                .orElse(null);
    }

    private void drawMegastructures(GraphicsContext gc, double centerX, double centerY) {
        for (Megastructure mega : megastructures) {
            SolarSystem sys = solarSystems.stream()
                    .filter(s -> s.id().equalsIgnoreCase(mega.systemId()) || s.name().equalsIgnoreCase(mega.systemId()))
                    .findFirst()
                    .orElse(null);

            double mx = sys != null ? centerX + sys.x() * 1.5 * zoomFactor + 30.0 * zoomFactor : centerX + 50.0 * zoomFactor;
            double my = sys != null ? centerY + sys.y() * 1.5 * zoomFactor - 30.0 * zoomFactor : centerY + 50.0 * zoomFactor;

            if (mega.isOperational()) {
                gc.setStroke(Color.web("#f1c40f"));
                gc.setLineWidth(2.0 * zoomFactor);
                gc.strokeOval(mx - 10 * zoomFactor, my - 10 * zoomFactor, 20 * zoomFactor, 20 * zoomFactor);
                gc.setFill(Color.web("#00cec9"));
                gc.fillOval(mx - 4 * zoomFactor, my - 4 * zoomFactor, 8 * zoomFactor, 8 * zoomFactor);
                gc.setFill(Color.GOLD);
                gc.setFont(Font.font("Verdana", FontWeight.BOLD, 9 * zoomFactor));
                gc.fillText(mega.name(), mx - 20 * zoomFactor, my - 14 * zoomFactor);
            } else {
                gc.setStroke(Color.web("#e67e22"));
                gc.setLineWidth(1.5 * zoomFactor);
                gc.strokeOval(mx - 8 * zoomFactor, my - 8 * zoomFactor, 16 * zoomFactor, 16 * zoomFactor);
                gc.setFill(Color.LIGHTGRAY);
                gc.setFont(Font.font("Verdana", FontWeight.NORMAL, 8 * zoomFactor));
                gc.fillText(LocalizationCatalog.format("ui.map.megastructure.construction_label", mega.name()),
                        mx - 20 * zoomFactor, my - 12 * zoomFactor);
            }
        }
    }
}
