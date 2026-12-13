package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.CancelTradeRouteCommand;
import com.spaceconquest.control.command.CreateTradeRouteCommand;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.logistics.TradeRoute;
import com.spaceconquest.engine.market.CorporateInvestmentPolicy;
import com.spaceconquest.engine.market.MarketHubPricing;
import com.spaceconquest.engine.ship.ShipRole;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.CheckBox;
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
import java.util.Locale;

/**
 * UI panel displaying active commercial hubs, commodity spot prices, supply-demand bars,
 * shortcoming scores and automated civilian trade route logistics.
 */
public class CommercialHubView {

    private VBox root;
    private VBox content;
    private Label feedbackLabel;
    private final Menubar menubar;
    private HumanController humanController;
    private String playerEmpireId = "terran_confederation";
    private final List<CommercialHub> activeHubs = new ArrayList<>();
    private final List<TradeRoute> activeTradeRoutes = new ArrayList<>();
    private GameState snapshot;
    private final Map<String, String> coverageSelections = new java.util.HashMap<>();

    public CommercialHubView(Menubar menubar) {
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

        root.setPadding(new Insets(15));
        root.setStyle("-fx-background-color: rgba(12, 20, 42, 0.96); " +
                "-fx-border-color: #78aaff; -fx-border-width: 2; " +
                "-fx-border-radius: 10; -fx-background-radius: 10;");
        root.setPrefSize(880, 680);

        Text title = new Text(LocalizationCatalog.text("ui.commercial_hubs.title"));
        title.setFill(Color.WHITE);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 22));

        Button closeButton = new Button(LocalizationCatalog.text("ui.commercial_hubs.close"));
        closeButton.setStyle("-fx-background-color: #c0392b; -fx-text-fill: white; -fx-font-weight: bold;");
        closeButton.setOnAction(e -> hide());

        HBox header = new HBox(title);
        header.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(title, Priority.ALWAYS);

        javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        header.getChildren().addAll(spacer, closeButton);

        feedbackLabel = new Label(LocalizationCatalog.text("ui.commercial_hubs.ready"));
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

    public void show(List<CommercialHub> hubs) {
        show(hubs, List.of());
    }

    public void updateData(GameState state) {
        if (state == null) return;
        boolean changed = !activeHubs.equals(state.commercialHubs())
                || !activeTradeRoutes.equals(state.tradeRoutes());
        snapshot = state;
        if (root.isVisible() && changed)
            show(state.commercialHubs(), state.tradeRoutes());
    }

    public void show(List<CommercialHub> hubs, List<TradeRoute> routes) {
        activeHubs.clear();
        if (hubs != null) activeHubs.addAll(hubs);

        activeTradeRoutes.clear();
        if (routes != null) activeTradeRoutes.addAll(routes);

        renderView();
        root.setVisible(true);
        root.toFront();
    }

    public void hide() {
        root.setVisible(false);
        if (menubar != null) {
            menubar.closePage();
        }
    }

    private void renderView() {
        content.getChildren().clear();

        // 1. Interactive Trade Route Establishment Workbench
        content.getChildren().add(createTradeRouteWorkbench());

        // 2. Active Trade Routes List
        content.getChildren().add(createActiveRoutesSection());

        // 3. Commercial Hubs List & Spot Prices
        content.getChildren().add(createHubsSection());
    }

    private VBox createTradeRouteWorkbench() {
        VBox section = new VBox(8);
        section.setPadding(new Insets(12));
        section.setStyle("-fx-background-color: rgba(25, 45, 80, 0.75); -fx-background-radius: 8; -fx-border-color: #f39c12; -fx-border-width: 1; -fx-border-radius: 8;");
        Text title = new Text(LocalizationCatalog.text("ui.commercial_hubs.create_route.title"));
        title.setFill(Color.ORANGE);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 15));

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(8);

        Label originLbl = new Label(LocalizationCatalog.text("ui.commercial_hubs.create_route.origin"));
        originLbl.setTextFill(Color.LIGHTCYAN);
        ComboBox<String> originCombo = new ComboBox<>();
        for (CommercialHub hub : activeHubs) {
            originCombo.getItems().add(hub.id());
        }
        if (!originCombo.getItems().isEmpty())
            originCombo.setValue(originCombo.getItems().getFirst());
        originCombo.setConverter(hubConverter());

        Label destLbl = new Label(LocalizationCatalog.text("ui.commercial_hubs.create_route.destination"));
        destLbl.setTextFill(Color.LIGHTCYAN);
        ComboBox<String> destCombo = new ComboBox<>();
        for (CommercialHub hub : activeHubs) {
            destCombo.getItems().add(hub.id());
        }
        if (!destCombo.getItems().isEmpty())
            destCombo.setValue(destCombo.getItems().get(destCombo.getItems().size() > 1 ? 1 : 0));
        destCombo.setConverter(hubConverter());

        Label freighterLabel = new Label(LocalizationCatalog.text("ui.commercial_hubs.create_route.freighter"));
        freighterLabel.setTextFill(Color.LIGHTCYAN);
        ComboBox<String> freighterCombo = availableFreighters();

        Label matLbl = new Label(LocalizationCatalog.text("ui.commercial_hubs.create_route.material"));
        matLbl.setTextFill(Color.LIGHTCYAN);
        ComboBox<String> matCombo = new ComboBox<>();
        matCombo.getItems().addAll("refined_iron", "refined_copper", "refined_aluminum", "consumer_goods", "fusion_fuel_pellets", "inconel_alloy", "food_rations");
        matCombo.setValue("refined_iron");
        matCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return MaterialDisplayNames.name(id); }
            @Override public String fromString(String name) { return matCombo.getItems().stream()
                    .filter(id -> MaterialDisplayNames.name(id).equals(name)).findFirst().orElse(null); }
        });

        Label amountLbl = new Label(LocalizationCatalog.text("ui.commercial_hubs.create_route.transfer"));
        amountLbl.setTextFill(Color.LIGHTCYAN);
        Spinner<Integer> amountSpinner = new Spinner<>(100, 20000, 1500, 100);
        amountSpinner.setPrefWidth(90);

        Label thresholdLbl = new Label(LocalizationCatalog.text("ui.commercial_hubs.create_route.minimum_stock"));
        thresholdLbl.setTextFill(Color.LIGHTCYAN);
        Spinner<Integer> thresholdSpinner = new Spinner<>(0, 50000, 1000, 500);
        thresholdSpinner.setPrefWidth(90);

        Button establishBtn = new Button(LocalizationCatalog.text("ui.commercial_hubs.create_route.commission"));
        CheckBox roaming = new CheckBox(LocalizationCatalog.text("ui.commercial_hubs.create_route.roaming"));
        roaming.setId("roaming-trade-mode");
        roaming.setTextFill(Color.LIGHTCYAN);
        roaming.selectedProperty().addListener((observable, old, selected) -> {
            destCombo.setDisable(selected);
            matCombo.setDisable(selected);
            establishBtn.setDisable(activeHubs.size() < (selected ? 1 : 2) || freighterCombo.getItems().isEmpty());
        });
        establishBtn.setDisable(activeHubs.size() < 2 || freighterCombo.getItems().isEmpty());
        establishBtn.setStyle("-fx-background-color: #e67e22; -fx-text-fill: white; -fx-font-weight: bold;");
        establishBtn.setOnAction(e -> {
            if (humanController != null) {
                String routeName = routeName(roaming.isSelected(), originCombo.getValue(), destCombo.getValue(), matCombo.getValue());
                humanController.stageCommand(new CreateTradeRouteCommand(
                        playerEmpireId,
                        routeName,
                        originCombo.getValue(),
                        roaming.isSelected() ? originCombo.getValue() : destCombo.getValue(),
                        matCombo.getValue(),
                        amountSpinner.getValue(),
                        thresholdSpinner.getValue(),
                        50000.0,
                        List.of(freighterCombo.getValue()), roaming.isSelected()
                ));
                feedbackLabel.setText(LocalizationCatalog.format(roaming.isSelected()
                                ? "ui.commercial_hubs.create_route.queued_roaming"
                                : "ui.commercial_hubs.create_route.queued_fixed", routeName));
                feedbackLabel.setTextFill(Color.LIGHTGREEN);
            }
        });

        grid.add(originLbl, 0, 0);
        grid.add(originCombo, 1, 0);
        grid.add(destLbl, 2, 0);
        grid.add(destCombo, 3, 0);

        grid.add(matLbl, 0, 1);
        grid.add(matCombo, 1, 1);
        grid.add(amountLbl, 2, 1);
        grid.add(amountSpinner, 3, 1);

        grid.add(thresholdLbl, 0, 2);
        grid.add(thresholdSpinner, 1, 2);
        grid.add(freighterLabel, 2, 2);
        grid.add(freighterCombo, 3, 2);
        grid.add(establishBtn, 2, 3, 2, 1);

        section.getChildren().addAll(title, roaming, grid);
        return section;
    }

    private ComboBox<String> availableFreighters() {
        ComboBox<String> choices = new ComboBox<>();
        if (snapshot == null) return choices;
        choices.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return FleetDisplayNames.ship(snapshot, id); }
            @Override public String fromString(String name) { return java.util.stream.Stream.concat(
                    snapshot.fleets().stream().flatMap(fleet -> fleet.ships().stream()),
                    snapshot.independentShips().stream().map(com.spaceconquest.engine.ship.IndependentShip::ship))
                    .filter(ship -> FleetDisplayNames.ship(snapshot, ship.id()).equals(name))
                    .map(com.spaceconquest.engine.ship.ShipInstance::id).findFirst().orElse(null); }
        });
        var carriers = java.util.stream.Stream.concat(snapshot.fleets().stream().flatMap(fleet -> fleet.ships().stream()),
                snapshot.independentShips().stream().map(com.spaceconquest.engine.ship.IndependentShip::ship));
        carriers.filter(ship -> playerEmpireId.equals(ship.ownerEntityId()))
                .filter(ship -> activeTradeRoutes.stream().filter(TradeRoute::isActive)
                        .flatMap(route -> route.assignedFreighterIds().stream())
                        .noneMatch(id -> id.equals(ship.id())))
                .filter(ship -> snapshot.shipDesigns().stream().anyMatch(design ->
                        design.id().equals(ship.designId())
                                && com.spaceconquest.engine.ship.ShipCapabilities.cargo(design)))
                .map(ship -> ship.id()).forEach(choices.getItems()::add);
        if (!choices.getItems().isEmpty()) choices.setValue(choices.getItems().getFirst());
        return choices;
    }

    private String routePhaseName(String phase) {
        if (phase == null || phase.isBlank()) return LocalizationCatalog.text("ui.commercial_hubs.route_phase.unknown");
        return LocalizationCatalog.textOr("ui.commercial_hubs.route_phase." + phase.toLowerCase(Locale.ROOT),
                LocalizationCatalog.text("ui.commercial_hubs.route_phase.unknown"));
    }

    private String routeStatusName(TradeRoute route) {
        if (TradeRoute.LOST.equals(route.phase()))
            return LocalizationCatalog.text("ui.commercial_hubs.route_status.lost");
        if (TradeRoute.RECOVERING.equals(route.phase()))
            return LocalizationCatalog.text("ui.commercial_hubs.route_status.recovering");
        if (TradeRoute.RECOVERED.equals(route.phase()))
            return LocalizationCatalog.text("ui.commercial_hubs.route_status.recovered");
        return LocalizationCatalog.text(route.isActive()
                ? "ui.commercial_hubs.route_status.active" : "ui.commercial_hubs.route_status.closing");
    }

    private VBox createActiveRoutesSection() {
        VBox section = new VBox(6);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(20, 35, 60, 0.7); -fx-background-radius: 6;");

        Text header = new Text(LocalizationCatalog.text("ui.commercial_hubs.routes.heading"));
        header.setFill(Color.GOLD);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 14));
        section.getChildren().add(header);

        if (activeTradeRoutes.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.commercial_hubs.routes.empty"));
            empty.setFill(Color.LIGHTGRAY);
            section.getChildren().add(empty);
        } else {
            for (TradeRoute r : activeTradeRoutes) {
                HBox row = new HBox(10);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setPadding(new Insets(6));
                row.setStyle("-fx-background-color: rgba(30, 45, 70, 0.6); -fx-background-radius: 4;");

                String cargoType = r.cargoManifest().size() > 1
                        ? LocalizationCatalog.text("ui.commercial_hubs.routes.mixed_cargo")
                        : MaterialDisplayNames.name(r.materialId());
                Text info = new Text(LocalizationCatalog.format("ui.commercial_hubs.routes.row", routeName(r),
                        format(r.transferAmountPerTurnKg()), cargoType, format(r.totalVolumeMovedKg()),
                        routePhaseName(r.phase()), format(r.onboardKg()), routeStatusName(r)));
                info.setFill(r.isActive() ? Color.LIGHTGREEN : Color.GRAY);
                info.setFont(Font.font("Verdana", 11));
                Text finances = new Text(LocalizationCatalog.format("ui.commercial_hubs.routes.finances",
                        format(r.onboardCostCredits()), signed(r.dailyOperatingResultCredits()),
                        signed(r.cumulativeOperatingResultCredits())));
                finances.setFill(r.dailyOperatingResultCredits() < 0.0 ? Color.SALMON : Color.LIGHTCYAN);
                finances.setFont(Font.font("Verdana", 10));
                VBox routeDetails = new VBox(2, info, finances);
                if (TradeRoute.LOST.equals(r.phase()) || TradeRoute.RECOVERING.equals(r.phase())
                        || TradeRoute.RECOVERED.equals(r.phase())) {
                    String detailKey = TradeRoute.LOST.equals(r.phase()) ? "lost_details"
                            : TradeRoute.RECOVERING.equals(r.phase()) ? "recovering_details" : "recovered_details";
                    Label freightStatus = new Label(LocalizationCatalog.text("ui.commercial_hubs.route_status." + detailKey));
                    freightStatus.setTextFill(TradeRoute.RECOVERED.equals(r.phase()) ? Color.LIGHTGREEN : Color.SALMON);
                    routeDetails.getChildren().add(freightStatus);
                }
                if (!r.cargoManifest().isEmpty()) {
                    Label cargo = new Label(r.cargoManifest().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey())
                            .map(item -> LocalizationCatalog.format("ui.commercial_hubs.routes.manifest_item",
                                    MaterialDisplayNames.name(item.getKey()), format(item.getValue().massKg())))
                            .collect(java.util.stream.Collectors.joining(LocalizationCatalog.text(
                                    "ui.commercial_hubs.routes.manifest_separator"))));
                    cargo.setTextFill(Color.LIGHTGRAY);
                    routeDetails.getChildren().add(cargo);
                }
                Label mode = new Label(LocalizationCatalog.text(r.roaming()
                        ? "ui.commercial_hubs.routes.mode_roaming" : "ui.commercial_hubs.routes.mode_fixed"));
                mode.setTextFill(Color.LIGHTCYAN);
                routeDetails.getChildren().add(mode);
                if (snapshot != null) routeDetails.getChildren().add(TradeLegStatusCard.create(snapshot, r));
                HBox.setHgrow(routeDetails, Priority.ALWAYS);

                if (r.isActive()) {
                    Button cancelBtn = new Button(LocalizationCatalog.text("ui.commercial_hubs.routes.cancel"));
                    cancelBtn.setStyle("-fx-background-color: #d63031; -fx-text-fill: white; -fx-font-size: 10px;");
                    cancelBtn.setOnAction(e -> {
                        if (humanController != null) {
                            humanController.stageCommand(new CancelTradeRouteCommand(r.id(), playerEmpireId));
                            feedbackLabel.setText(LocalizationCatalog.format("ui.commercial_hubs.routes.decommissioned",
                                    routeName(r)));
                            feedbackLabel.setTextFill(Color.LIGHTGREEN);
                        }
                    });
                    row.getChildren().addAll(routeDetails, cancelBtn);
                } else {
                    row.getChildren().add(routeDetails);
                }
                section.getChildren().add(row);
            }
        }
        return section;
    }

    private VBox createHubsSection() {
        VBox section = new VBox(8);
        if (activeHubs.isEmpty()) {
            Text emptyText = new Text(LocalizationCatalog.text("ui.commercial_hubs.empty"));
            emptyText.setFill(Color.LIGHTGRAY);
            section.getChildren().add(emptyText);
        } else {
            for (CommercialHub hub : activeHubs) {
                section.getChildren().add(createHubBox(hub));
            }
        }
        return section;
    }

    private javafx.util.StringConverter<String> hubConverter() {
        return new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return hubDisplayName(id); }
            @Override public String fromString(String name) { return activeHubs.stream()
                    .map(CommercialHub::id).filter(id -> hubDisplayName(id).equals(name)).findFirst().orElse(null); }
        };
    }

    private String hubDisplayName(String hubId) {
        var hub = activeHubs.stream().filter(candidate -> candidate.id().equals(hubId)).findFirst().orElse(null);
        if (hub == null) return LocalizationCatalog.text("ui.commercial_hubs.unknown_hub");
        String location = CorporateDisplayNames.headquarters(snapshot, hub.entityId());
        long sameLocationCount = activeHubs.stream().filter(candidate -> candidate.entityId().equals(hub.entityId())).count();
        if (sameLocationCount <= 1) return location;
        int ordinal = (int) activeHubs.stream().filter(candidate -> candidate.entityId().equals(hub.entityId()))
                .sorted(java.util.Comparator.comparing(CommercialHub::id)).takeWhile(candidate -> !candidate.id().equals(hubId)).count() + 1;
        return LocalizationCatalog.format("ui.commercial_hubs.hub_at_number", location, ordinal);
    }

    private String routeName(boolean roaming, String originId, String destinationId, String materialId) {
        if (roaming) return LocalizationCatalog.format("ui.commercial_hubs.route_name.roaming", hubDisplayName(originId));
        return LocalizationCatalog.format("ui.commercial_hubs.route_name.fixed", hubDisplayName(originId),
                hubDisplayName(destinationId), MaterialDisplayNames.name(materialId));
    }

    private String routeName(TradeRoute route) {
        return routeName(route.roaming(), route.originEntityId(), route.destinationEntityId(), route.materialId());
    }

    private static String format(double value) { return String.format(Locale.getDefault(), "%,.2f", value); }
    private static String signed(double value) { return String.format(Locale.getDefault(), "%+,.2f", value); }

    private VBox createHubBox(CommercialHub hub) {
        VBox box = new VBox(8);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: rgba(40, 60, 100, 0.6); -fx-background-radius: 6;");

        Text nameText = new Text(LocalizationCatalog.format("ui.commercial_hubs.hub_at", CorporateDisplayNames.headquarters(snapshot, hub.entityId())));
        nameText.setFill(Color.LIGHTBLUE);
        nameText.setFont(Font.font("Verdana", FontWeight.BOLD, 16));

        boolean storageLimited = com.spaceconquest.engine.market.MarketStoragePolicy
                .capacityLimited(snapshot, hub.entityId());
        String storage = storageLimited
                ? LocalizationCatalog.format("ui.commercial_hubs.storage_finite",
                        format(hub.currentStoredWeightKg()), format(hub.storageCapacityKg()))
                : LocalizationCatalog.format("ui.commercial_hubs.storage_unlimited",
                        format(hub.currentStoredWeightKg()));
        Text metricsText = new Text(LocalizationCatalog.format("ui.commercial_hubs.metrics",
                format(hub.transactionTariffRate() * 100.0), storage,
                format(hub.logisticsRangeUnits())));
        metricsText.setFill(Color.GAINSBORO);
        metricsText.setFont(Font.font("Verdana", 12));

        box.getChildren().addAll(nameText, metricsText);
        box.getChildren().add(HubCapitalCard.create(snapshot, hub, playerEmpireId,
                humanController, feedbackLabel));
        box.getChildren().add(HubProfitMarginCard.create(snapshot, hub, playerEmpireId,
                humanController, feedbackLabel));
        box.getChildren().add(HubFuelCoverageCard.create(snapshot, hub, coverageSelections.get(hub.id()),
                fuelId -> coverageSelections.put(hub.id(), fuelId)));
        box.getChildren().add(HubStockTargetCard.create(snapshot, hub, playerEmpireId, humanController, feedbackLabel));

        if (!hub.activeOrders().isEmpty()) {
            Text orderHeader = new Text(LocalizationCatalog.text("ui.commercial_hubs.orders.heading"));
            orderHeader.setFill(Color.GOLD);
            orderHeader.setFont(Font.font("Verdana", FontWeight.BOLD, 13));
            box.getChildren().add(orderHeader);

            for (Map.Entry<String, MarketOrder> entry : hub.activeOrders().entrySet()) {
                MarketOrder o = entry.getValue();
                Text orderText = new Text(LocalizationCatalog.format("ui.commercial_hubs.orders.row",
                        MaterialDisplayNames.name(entry.getKey()), format(MarketHubPricing.buyerPrice(hub, o.pricePerKg())), format(o.supplyKg()),
                        format(o.demandKg()), format(o.shortcomingScore())));
                orderText.setFill(CorporateInvestmentPolicy.current()
                        .qualifiesForInfrastructure(o.shortcomingScore()) ? Color.ORANGERED : Color.LIGHTGREEN);
                orderText.setFont(Font.font("Verdana", 11));
                box.getChildren().add(orderText);

                var flow = hub.stockHistory().average(entry.getKey(), snapshot.turn());
                if (flow.observedDays() > 0) {
                    Text movementText = new Text(LocalizationCatalog.format(
                            "ui.commercial_hubs.orders.movement",
                            format(flow.dailyWithdrawalKg()), format(flow.dailyDeliveryKg()),
                            flow.observedDays()));
                    movementText.setFill(Color.GAINSBORO);
                    movementText.setFont(Font.font("Verdana", 10));
                    movementText.setWrappingWidth(790);
                    box.getChildren().add(movementText);
                }
            }
        }

        return box;
    }
}
