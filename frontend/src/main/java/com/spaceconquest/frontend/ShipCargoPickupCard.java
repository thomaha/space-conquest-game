package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.LoadDockedCargoCommand;
import com.spaceconquest.control.command.LoadOrbitalCargoCommand;
import com.spaceconquest.control.command.LoadSurfaceCargoCommand;
import com.spaceconquest.control.command.LoadShipCargoFromStationCommand;
import com.spaceconquest.control.command.InvestmentOrderCommand;
import com.spaceconquest.control.command.InvestmentOrderPurchaseQuote;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Loads cargo from station stock or buys it from a local commercial hub. */
final class ShipCargoPickupCard {
    private ShipCargoPickupCard() {}

    static VBox create(GameState state, ShipInstance ship, FleetLocation location,
                       HumanController controller, Label feedback) {
        var card = new VBox(4);
        if (state == null || ship == null || location == null || location.inTransit()) return card;
        FleetLocation.Kind kind = location.current().kind();
        if (kind != FleetLocation.Kind.DOCKED && kind != FleetLocation.Kind.SURFACE
                && kind != FleetLocation.Kind.ORBIT) return card;
        String siteId = location.current().entityId();
        OrbitalStation station = kind == FleetLocation.Kind.DOCKED ? state.orbitalStations().stream()
                .filter(item -> item.id().equals(siteId))
                .filter(OrbitalStation::isOperational)
                .findFirst().orElse(null) : null;
        ShipDesign design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId()))
                .findFirst().orElse(null);
        if (design == null) return card;
        double freeCapacity = com.spaceconquest.engine.ship.ShipPayloadCapacity.remainingKg(design, ship);
        if (freeCapacity < .001) return card;
        if (station != null && station.cargoCapacityKg() > 0
                && station.ownerEntityId().equals(ship.ownerEntityId()))
            addStationStockControls(card, state, station, ship, controller, feedback, freeCapacity);
        var market = marketPurchase(state, ship, location, controller, feedback, freeCapacity);
        if (!market.getChildren().isEmpty()) card.getChildren().add(market);
        if (kind == FleetLocation.Kind.DOCKED && station != null) {
            var planetaryMarket = state.commercialHubs().stream()
                    .filter(hub -> station.planetOrbitId().equals(hub.entityId())).findFirst().orElse(null);
            if (planetaryMarket != null) {
                var freightOrders = new VBox(4);
                addStationResupplyControls(freightOrders, state, ship, planetaryMarket,
                        controller, feedback, true);
                if (!freightOrders.getChildren().isEmpty()) card.getChildren().add(freightOrders);
            }
        }
        return card;
    }

    private static void addStationStockControls(VBox card, GameState state, OrbitalStation station, ShipInstance ship,
                                                HumanController controller, Label feedback, double freeCapacity) {
        var materials = new ComboBox<String>();
        materials.setId("station-cargo-material-" + ship.id());
        materials.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return MaterialDisplayNames.name(id); }
            @Override public String fromString(String name) { return materials.getItems().stream()
                    .filter(id -> MaterialDisplayNames.name(id).equals(name)).findFirst().orElse(null); }
        });
        station.storedCargoKg().entrySet().stream().filter(entry -> entry.getValue() >= .001)
                .map(java.util.Map.Entry::getKey).sorted().forEach(materials.getItems()::add);
        if (materials.getItems().isEmpty()) return;
        materials.setValue(materials.getItems().getFirst());
        double maximum = Math.min(freeCapacity, station.storedCargoKg().get(materials.getValue()));
        var quantity = new Spinner<Double>(.001, maximum, Math.min(100, maximum), .1);
        quantity.setId("station-cargo-quantity-" + ship.id());
        quantity.setEditable(true);
        Button load = new Button(LocalizationCatalog.text("ui.ship_cargo.load_from_station"));
        load.setId("load-cargo-from-station-" + ship.id());
        load.setDisable(controller == null);
        materials.valueProperty().addListener((observable, old, selected) -> {
            if (selected == null) return;
            double updatedMaximum = Math.min(freeCapacity, station.storedCargoKg().getOrDefault(selected, 0.0));
            ((javafx.scene.control.SpinnerValueFactory.DoubleSpinnerValueFactory)
                    quantity.getValueFactory()).setMax(updatedMaximum);
            if (quantity.getValue() > updatedMaximum) quantity.getValueFactory().setValue(updatedMaximum);
        });
        load.setOnAction(event -> {
            var command = new LoadShipCargoFromStationCommand(ship.id(), station.id(), materials.getValue(), quantity.getValue());
            if (!command.validate(state)) {
                feedback.setText(LocalizationCatalog.text("ui.ship_cargo.load_unavailable"));
                return;
            }
            controller.stageCommand(command);
            load.setDisable(true);
            feedback.setText(LocalizationCatalog.format("ui.ship_cargo.load_queued",
                    MaterialDisplayNames.name(materials.getValue()), quantity.getValue()));
        });
        card.setId("station-cargo-pickup-" + ship.id());
        card.getChildren().addAll(new Label(LocalizationCatalog.text("ui.ship_cargo.station_stock")),
                new HBox(6, materials, quantity, load));
    }

    private static VBox marketPurchase(GameState state, ShipInstance ship, FleetLocation location,
                                       HumanController controller, Label feedback, double freeCapacity) {
        var box = new VBox(4);
        FleetLocation.Kind kind = location.current().kind();
        String marketEntityId = kind == FleetLocation.Kind.DOCKED
                ? state.orbitalStations().stream().filter(item -> item.id().equals(location.current().entityId()))
                    .filter(com.spaceconquest.engine.macrostructure.OrbitalStation::isOperational)
                    .map(OrbitalStation::id).findFirst().orElse(null)
                : location.current().entityId();
        if (marketEntityId == null) return box;
        var market = state.commercialHubs().stream().filter(item -> item.entityId().equals(marketEntityId))
                .findFirst().orElse(null);
        if (market == null || freeCapacity < .001) return box;
        var materials = new ComboBox<String>();
        materials.setId("market-cargo-material-" + ship.id());
        materials.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return MaterialDisplayNames.name(id); }
            @Override public String fromString(String name) { return materials.getItems().stream()
                    .filter(id -> MaterialDisplayNames.name(id).equals(name)).findFirst().orElse(null); }
        });
        market.activeOrders().values().stream().filter(order -> order.supplyKg() >= .001
                        && Double.isFinite(order.pricePerKg()) && order.pricePerKg() >= 0)
                .map(com.spaceconquest.engine.MarketOrder::resourceId).sorted().forEach(materials.getItems()::add);
        if (materials.getItems().isEmpty()) {
            addStationResupplyControls(box, state, ship, market, controller, feedback,
                    kind == FleetLocation.Kind.SURFACE);
            return box;
        }
        materials.setValue(materials.getItems().getFirst());
        if (kind == FleetLocation.Kind.ORBIT)
            return orbitalManifestPurchase(state, ship, controller, feedback, freeCapacity, market, materials, box);
        double maximum = Math.min(freeCapacity, market.activeOrders().get(materials.getValue()).supplyKg());
        var quantity = new Spinner<Double>(.001, maximum, Math.min(100, maximum), .1);
        quantity.setEditable(true);
        var estimate = new Label();
        Button buy = new Button(LocalizationCatalog.text("ui.ship_cargo.buy_from_market"));
        buy.setId("buy-market-cargo-" + ship.id());
        buy.setDisable(controller == null);
        Runnable refresh = () -> {
            String selected = materials.getValue();
            if (selected == null) return;
            double stock = market.activeOrders().get(selected).supplyKg();
            double limit = Math.min(freeCapacity, stock);
            ((javafx.scene.control.SpinnerValueFactory.DoubleSpinnerValueFactory) quantity.getValueFactory()).setMax(limit);
            if (quantity.getValue() > limit) quantity.getValueFactory().setValue(limit);
            double price = com.spaceconquest.engine.market.MarketTariffPolicy.quote(state, market,
                    ship.ownerEntityId(), market.activeOrders().get(selected).pricePerKg()).totalPricePerKg();
            estimate.setText(LocalizationCatalog.format("ui.ship_cargo.market_estimate", stock,
                    quantity.getValue() * price));
        };
        materials.valueProperty().addListener((observable, old, selected) -> refresh.run());
        quantity.valueProperty().addListener((observable, old, selected) -> refresh.run());
        buy.setOnAction(event -> {
            var command = marketOrder(ship, location, market, materials.getValue(), quantity.getValue());
            if (command == null) return;
            if (submitMarketPurchase(state, ship, command, controller, feedback,
                    LocalizationCatalog.format("ui.ship_cargo.market_purchase_queued",
                            MaterialDisplayNames.name(materials.getValue()), quantity.getValue())))
                buy.setDisable(true);
        });
        refresh.run();
        String heading = switch (kind) {
            case ORBIT -> "ui.ship_cargo.market_stock_orbit";
            case SURFACE -> "ui.ship_cargo.market_stock_surface";
            default -> "ui.ship_cargo.market_stock";
        };
        box.getChildren().addAll(new Label(LocalizationCatalog.text(heading)),
                new HBox(6, materials, quantity, buy), estimate);
        if (kind == FleetLocation.Kind.SURFACE)
            addStationResupplyControls(box, state, ship, market, controller, feedback, true);
        if (kind == FleetLocation.Kind.ORBIT)
            box.getChildren().add(new Label(LocalizationCatalog.text("ui.ship_cargo.orbital_lift_fee_extra")));
        AccessibleUi.apply(box);
        return box;
    }

    private static VBox orbitalManifestPurchase(GameState state, ShipInstance ship,
            HumanController controller, Label feedback, double freeCapacity,
            com.spaceconquest.engine.CommercialHub market, ComboBox<String> materials, VBox box) {
        var quantity = new Spinner<Double>(.001, freeCapacity, Math.min(100, freeCapacity), .1);
        quantity.setEditable(true);
        var manifest = new java.util.TreeMap<String, Double>();
        var manifestView = new javafx.scene.control.ListView<String>();
        manifestView.setPrefHeight(90);
        manifestView.setCellFactory(view -> new javafx.scene.control.ListCell<>() {
            @Override protected void updateItem(String material, boolean empty) {
                super.updateItem(material, empty);
                setText(empty || material == null ? null : MaterialDisplayNames.name(material) + " — "
                        + String.format(java.util.Locale.ROOT, "%.1f kg", manifest.getOrDefault(material, 0.0)));
            }
        });
        Button add = new Button(LocalizationCatalog.text("ui.ship_cargo.add_to_manifest"));
        add.setId("add-orbital-manifest-item-" + ship.id());
        Button remove = new Button(LocalizationCatalog.text("ui.ship_cargo.remove_from_manifest"));
        Button buy = new Button(LocalizationCatalog.text("ui.ship_cargo.launch_manifest"));
        buy.setId("launch-orbital-manifest-" + ship.id());
        var estimate = new Label();
        add.setDisable(controller == null);
        remove.setDisable(true);
        buy.setDisable(controller == null);
        manifestView.getSelectionModel().selectedItemProperty().addListener((obs, old, value) ->
                remove.setDisable(value == null));
        Runnable refresh = () -> {
            double packed = manifest.values().stream().mapToDouble(Double::doubleValue).sum();
            String selected = materials.getValue();
            if (selected == null) return;
            double stock = market.activeOrders().get(selected).supplyKg();
            double alreadySelected = manifest.getOrDefault(selected, 0.0);
            double limit = Math.min(stock - alreadySelected, Math.max(0.0, freeCapacity - packed));
            add.setDisable(controller == null || limit < .001);
            limit = Math.max(.001, limit);
            ((javafx.scene.control.SpinnerValueFactory.DoubleSpinnerValueFactory)
                    quantity.getValueFactory()).setMax(limit);
            if (quantity.getValue() > limit) quantity.getValueFactory().setValue(limit);
            manifestView.getItems().setAll(manifest.keySet());
            estimate.setText(LocalizationCatalog.format("ui.ship_cargo.manifest_capacity",
                    packed, freeCapacity, manifest.size()));
        };
        materials.valueProperty().addListener((obs, old, selected) -> refresh.run());
        quantity.valueProperty().addListener((obs, old, value) -> refresh.run());
        add.setOnAction(event -> {
            String material = materials.getValue();
            if (material == null) return;
            double amount = quantity.getValue();
            manifest.merge(material, amount, Double::sum);
            refresh.run();
        });
        remove.setOnAction(event -> {
            String selected = manifestView.getSelectionModel().getSelectedItem();
            if (selected == null) return;
            manifest.remove(selected);
            refresh.run();
        });
        buy.setOnAction(event -> {
            var command = new com.spaceconquest.control.command.LoadOrbitalCargoManifestCommand(
                    ship.id(), market.id(), manifest);
            if (submitMarketPurchase(state, ship, command, controller, feedback,
                    LocalizationCatalog.format("ui.ship_cargo.manifest_queued",
                            manifest.values().stream().mapToDouble(Double::doubleValue).sum(), manifest.size())))
                buy.setDisable(true);
        });
        refresh.run();
        String heading = "ui.ship_cargo.market_stock_orbit";
        box.getChildren().addAll(new Label(LocalizationCatalog.text(heading)),
                new HBox(6, materials, quantity, add), manifestView, new HBox(6, remove, buy), estimate,
                new Label(LocalizationCatalog.text("ui.ship_cargo.orbital_lift_fee_extra")));
        addStationResupplyControls(box, state, ship, market, controller, feedback, false);
        AccessibleUi.apply(box);
        return box;
    }

    private static boolean submitMarketPurchase(GameState state, ShipInstance ship,
            InvestmentOrderCommand purchase, HumanController controller, Label feedback, String queuedMessage) {
        if (purchase.validate(state)) {
            controller.stageCommand(purchase);
            feedback.setText(queuedMessage);
            return true;
        }
        String ownerId = ship.ownerEntityId();
        String ownerType = InvestmentOrderPurchaseQuote.ownerType(state, ownerId);
        var totalCost = InvestmentOrderPurchaseQuote.totalCost(state, ownerType, ownerId, purchase);
        if (ownerType == null || totalCost.isEmpty()) {
            feedback.setText(LocalizationCatalog.text("ui.ship_cargo.market_purchase_unavailable"));
            return false;
        }
        double shortfall = totalCost.getAsDouble()
                - com.spaceconquest.engine.economy.EconomicOwnership.cash(state, ownerId);
        if (shortfall <= 0.000001) {
            feedback.setText(LocalizationCatalog.text("ui.ship_cargo.market_purchase_unavailable"));
            return false;
        }
        var result = InvestmentLoanConfirmation.offer(controller, state, ownerType, ownerId,
                "ship_cargo_purchase", shortfall, purchase);
        if (result == InvestmentLoanConfirmation.Result.STAGED) {
            feedback.setText(LocalizationCatalog.text("ui.finance.loan.confirmed"));
            return true;
        }
        if (result == InvestmentLoanConfirmation.Result.NO_OFFER)
            feedback.setText(LocalizationCatalog.text("ui.finance.loan.unavailable"));
        return false;
    }

    private static void addStationResupplyControls(VBox box, GameState state, ShipInstance ship,
            com.spaceconquest.engine.CommercialHub market, HumanController controller, Label feedback,
            boolean sourceSurfaceLaunch) {
        var existing = state.orbitalFreightOrders().stream()
                .filter(order -> order.shipId().equals(ship.id())).findFirst().orElse(null);
        if (existing != null) {
            box.getChildren().add(new Label(LocalizationCatalog.text("ui.ship_cargo.orbital_freight_round_trip_fuel")));
            String message = existing.mission() == com.spaceconquest.engine.logistics.OrbitalFreightOrder.Mission.STATION_RESUPPLY
                    ? LocalizationCatalog.format("ui.ship_cargo.station_resupply_active",
                            existing.triggerDays(), existing.targetDays())
                    : LocalizationCatalog.text("ui.ship_cargo.construction_freight_active");
            Button cancel = new Button(LocalizationCatalog.text("ui.ship_cargo.cancel_automatic_freight"));
            cancel.setDisable(controller == null);
            cancel.setOnAction(event -> {
                var command = new com.spaceconquest.control.command.CancelOrbitalFreightOrderCommand(
                        ship.ownerEntityId(), ship.id());
                if (!command.validate(state)) {
                    feedback.setText(LocalizationCatalog.text("ui.ship_cargo.cancel_freight_unavailable"));
                    return;
                }
                controller.stageCommand(command);
                cancel.setDisable(true);
                feedback.setText(LocalizationCatalog.text("ui.ship_cargo.cancel_freight_queued"));
            });
            box.getChildren().addAll(new Label(message), cancel);
            return;
        }
        String systemId = com.spaceconquest.engine.industry.ConstructionMaterials
                .systemForBody(state, market.entityId());
        var stations = state.orbitalStations().stream().filter(OrbitalStation::isOperational)
                .filter(station -> station.ownerEntityId().equals(ship.ownerEntityId()))
                .filter(station -> station.cargoCapacityKg() > 0)
                .filter(station -> station.systemId().equals(systemId))
                .filter(station -> !station.id().equals(market.entityId()))
                .sorted(java.util.Comparator.comparing(OrbitalStation::name)).toList();
        if (controller == null) return;
        if (!stations.isEmpty()) addResupplyControls(box, state, ship, market, controller, feedback,
                stations, sourceSurfaceLaunch);
        var projects = state.constructionProjects().stream().filter(project -> !project.isCompleted())
                .filter(project -> ship.ownerEntityId().equals(project.ownerEntityId()))
                .filter(project -> project.targetStationId() != null && !project.targetStationId().isBlank())
                .filter(project -> project.targetSystemId().equals(systemId))
                .sorted(java.util.Comparator.comparing(project -> project.structureName() == null
                        ? project.projectId() : project.structureName())).toList();
        if (!stations.isEmpty() || !projects.isEmpty())
            box.getChildren().add(new Label(LocalizationCatalog.text("ui.ship_cargo.orbital_freight_round_trip_fuel")));
        if (!projects.isEmpty()) addConstructionFreightControls(box, state, ship, market, controller, feedback,
                projects, sourceSurfaceLaunch);
    }

    private static void addResupplyControls(VBox box, GameState state, ShipInstance ship,
            com.spaceconquest.engine.CommercialHub market, HumanController controller, Label feedback,
            java.util.List<OrbitalStation> stations, boolean sourceSurfaceLaunch) {
        var target = new ComboBox<OrbitalStation>();
        target.setItems(javafx.collections.FXCollections.observableArrayList(stations));
        target.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(OrbitalStation station) { return station == null ? "" : station.name(); }
            @Override public OrbitalStation fromString(String value) { return target.getItems().stream()
                    .filter(station -> station.name().equals(value)).findFirst().orElse(null); }
        });
        target.setValue(stations.getFirst());
        var policy = com.spaceconquest.engine.logistics.OrbitalFreightPolicy.load();
        var trigger = new Spinner<Double>(1, 3650, policy.triggerDays(), 1);
        var targetDays = new Spinner<Double>(2, 3650, policy.targetStockDays(), 1);
        trigger.setEditable(true);
        targetDays.setEditable(true);
        Button start = new Button(LocalizationCatalog.text("ui.ship_cargo.start_station_resupply"));
        start.setId("start-station-resupply-" + ship.id());
        start.setOnAction(event -> {
            var command = new com.spaceconquest.control.command.StartOrbitalStationResupplyCommand(
                    ship.ownerEntityId(), ship.id(), target.getValue().id(), market.id(),
                    sourceSurfaceLaunch, trigger.getValue(), targetDays.getValue());
            if (!command.validate(state)) {
                feedback.setText(LocalizationCatalog.text("ui.ship_cargo.station_resupply_unavailable"));
                return;
            }
            controller.stageCommand(command);
            start.setDisable(true);
            feedback.setText(LocalizationCatalog.format("ui.ship_cargo.station_resupply_queued",
                    target.getValue().name(), trigger.getValue(), targetDays.getValue()));
        });
        box.getChildren().addAll(new Label(LocalizationCatalog.text("ui.ship_cargo.station_resupply_heading")),
                new HBox(6, target, new Label(LocalizationCatalog.text("ui.ship_cargo.resupply_trigger_days")),
                        trigger, new Label(LocalizationCatalog.text("ui.ship_cargo.resupply_target_days")),
                        targetDays, start));
    }

    private static void addConstructionFreightControls(VBox box, GameState state, ShipInstance ship,
            com.spaceconquest.engine.CommercialHub market, HumanController controller, Label feedback,
            java.util.List<com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject> projects,
            boolean sourceSurfaceLaunch) {
        var target = new ComboBox<com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject>();
        target.setItems(javafx.collections.FXCollections.observableArrayList(projects));
        target.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject project) {
                return project == null ? "" : (project.structureName() == null || project.structureName().isBlank()
                        ? project.projectId() : project.structureName());
            }
            @Override public com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject fromString(String value) {
                return target.getItems().stream().filter(project -> project.projectId().equals(value)
                        || java.util.Objects.equals(project.structureName(), value)).findFirst().orElse(null);
            }
        });
        target.setValue(projects.getFirst());
        Button start = new Button(LocalizationCatalog.text("ui.ship_cargo.start_construction_freight"));
        start.setId("start-construction-freight-" + ship.id());
        start.setOnAction(event -> {
            var command = new com.spaceconquest.control.command.StartOrbitalConstructionFreightCommand(
                    ship.ownerEntityId(), ship.id(), target.getValue().projectId(), market.id(), sourceSurfaceLaunch);
            if (!command.validate(state)) {
                feedback.setText(LocalizationCatalog.text("ui.ship_cargo.construction_freight_unavailable"));
                return;
            }
            controller.stageCommand(command);
            start.setDisable(true);
            feedback.setText(LocalizationCatalog.format("ui.ship_cargo.construction_freight_queued",
                    target.getValue().structureName() == null ? target.getValue().projectId()
                            : target.getValue().structureName()));
        });
        box.getChildren().addAll(new Label(LocalizationCatalog.text("ui.ship_cargo.construction_freight_heading")),
                new HBox(6, target, start));
    }

    private static InvestmentOrderCommand marketOrder(ShipInstance ship,
            FleetLocation location, com.spaceconquest.engine.CommercialHub market,
            String material, double quantity) {
        return switch (location.current().kind()) {
            case DOCKED -> new LoadDockedCargoCommand(ship.id(), location.current().entityId(), material, quantity);
            case SURFACE -> new LoadSurfaceCargoCommand(ship.id(), market.id(), material, quantity);
            case ORBIT -> new LoadOrbitalCargoCommand(ship.id(), market.id(), material, quantity);
            default -> null;
        };
    }
}
