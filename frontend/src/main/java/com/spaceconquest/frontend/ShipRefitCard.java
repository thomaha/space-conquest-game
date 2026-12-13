package com.spaceconquest.frontend;

import com.spaceconquest.control.command.ShipRefitQuote;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.ShipModelComparison;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** User-requested background refit estimates with snapshot and request identity guards. */
final class ShipRefitCard {
    private ShipRefitCard() {}
    private record Choice(String id, String label) { @Override public String toString() { return label; } }
    private record BaseChoice(String id, String systemId, String label, com.spaceconquest.engine.ship.FleetLocation.Kind kind,
                              double travelDays) {
        @Override public String toString() { return label; }
    }
    private record RemoteFacility(com.spaceconquest.engine.industry.IndustrialFacility facility, String systemId) {}
    private record BaseQuotePreview(String shipId, ShipRefitQuote requested, ShipRefitQuote best) {}
    private record FleetRefitCheck(boolean queueable, boolean stockMissing, boolean noChanges,
                                   boolean fundingShortfall, String blocker,
                                   double loanPrincipal,
                                   List<com.spaceconquest.control.command.InvestmentLoanOffers.Offer> loanOffers) {}
    record RefitPreview(GameState state, String shipId, String targetId, ShipRefitQuote quote,
                        com.spaceconquest.control.command.FinancedQueueShipRefitCommand financedPurchase,
                        double loanPrincipal, List<com.spaceconquest.control.command.InvestmentLoanOffers.Offer> loanOffers) {
        RefitPreview(GameState state, String shipId, String targetId, ShipRefitQuote quote) {
            this(state, shipId, targetId, quote, null, 0, List.of());
        }
        boolean matches(GameState snapshot, String selectedShip, String selectedTarget) {
            return state == snapshot && shipId.equals(selectedShip) && targetId.equals(selectedTarget);
        }
    }
    static TitledPane create(GameState state, String owner, Supplier<GameState> current) {
        return create(state, owner, current, null);
    }
    static TitledPane create(GameState state, String owner, Supplier<GameState> current, com.spaceconquest.control.HumanController controller) {
        var box = new VBox(6); var results = new VBox(5); var ship = new ComboBox<Choice>(); var target = new ComboBox<Choice>();
        var start = new Button(LocalizationCatalog.text("ui.ship_refit.start")); start.setId("refit-start"); start.setDisable(true);
        var fleetStart = new Button(LocalizationCatalog.text("ui.ship_refit.start_fleet")); fleetStart.setId("refit-fleet-start"); fleetStart.setDisable(true);
        ship.setId("refit-ship"); target.setId("refit-model");
        if (state != null) {
            state.fleets().stream().filter(fleet -> owner.equals(fleet.ownerEntityId())).forEach(fleet -> fleet.ships().stream()
                    .filter(item -> owner.equals(item.ownerEntityId()) && item.currentHullHealth() > 0).forEach(item -> ship.getItems()
                            .add(new Choice(item.id(), fleet.name() + " / " + FleetDisplayNames.ship(state, item.id())))));
            state.independentShips().stream().filter(item -> owner.equals(item.ownerEntityId())
                    && item.ship().currentHullHealth() > 0).forEach(item -> ship.getItems()
                    .add(new Choice(item.id(), LocalizationCatalog.format("ui.ship_refit.independent_ship",
                            FleetDisplayNames.ship(state, item.ship().id())))));
            state.shipDesigns().stream().filter(model -> owner.equals(model.ownerEntityId())
                            && !model.isProprietaryCorporateDesign() && !model.isRealizedEquipmentSnapshot())
                    .sorted(Comparator.comparing(model -> model.name())).forEach(model -> target.getItems().add(new Choice(model.id(), model.name())));
        }
        var preview = new Button(LocalizationCatalog.text("ui.ship_refit.preview")); preview.setDisable(ship.getItems().isEmpty() || target.getItems().isEmpty());
        if (!ship.getItems().isEmpty()) ship.getSelectionModel().selectFirst();
        if (!target.getItems().isEmpty()) target.getSelectionModel().selectFirst();
        preview.setOnAction(event -> {
            if (ship.getValue() == null || target.getValue() == null) return;
            String shipId = ship.getValue().id(), targetId = target.getValue().id();
            start.setDisable(true);
            Object request = new Object(); results.setUserData(request);
            results.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.loading"), "refit-loading"));
            FrontendWorkPool.supplyAsync(() -> inspectPreview(state, owner, shipId, targetId))
                    .whenComplete((value, failure) -> Platform.runLater(() -> {
                        if (current.get() != state || results.getUserData() != request
                                || failure != null || value == null) {
                            if (failure != null && current.get() == state && results.getUserData() == request)
                                results.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.error"), "refit-error"));
                            return;
                        }
                        updateStart(start, value, state, shipId, controller);
                        start.setUserData(value);
                        updateFleetStart(fleetStart, state, shipId, controller);
                        results.getChildren().setAll(line(previewStatus(value), "refit-preview-status"));
                    }));
        });
        start.setOnAction(event -> {
            if (controller == null || current.get() != state || ship.getValue() == null || target.getValue() == null
                    || !CommandLinkStatus.shipCanReceiveOrders(state, ship.getValue().id())) return;
            String shipId = ship.getValue().id(), targetId = target.getValue().id();
            RefitPreview cached = start.getUserData() instanceof RefitPreview value
                    && value.matches(state, shipId, targetId) ? value : null;
            Object request = new Object(); start.setUserData(request); start.setDisable(true);
            if (cached != null) {
                completeStartQuote(cached, null, request, start, ship, target, current, state,
                        controller, owner, shipId, targetId, results);
                return;
            }
            results.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.loading"), "refit-loading"));
            FrontendWorkPool.supplyAsync(() -> inspectPreview(state, owner, shipId, targetId))
                    .whenComplete((value, failure) -> Platform.runLater(() -> {
                        completeStartQuote(value, failure, request, start, ship, target, current, state,
                                controller, owner, shipId, targetId, results);
                    }));
        });
        fleetStart.setOnAction(event -> {
            if (controller == null || current.get() != state || ship.getValue() == null || target.getValue() == null) return;
            String shipId = ship.getValue().id(), targetId = target.getValue().id();
            var fleet = fleetForShip(state, shipId);
            if (fleet == null || !CommandLinkStatus.shipCanReceiveOrders(state, shipId)) return;
            Object request = new Object(); fleetStart.setUserData(request);
            Object resultsRequest = results.getUserData();
            start.setDisable(true);
            fleetStart.setDisable(true);
            results.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.loading"), "refit-loading"));
            FrontendWorkPool.supplyAsync(() -> inspectFleetRefit(state, owner, fleet, targetId))
                    .whenComplete((check, failure) -> Platform.runLater(() -> {
                if (current.get() != state || fleetStart.getUserData() != request
                        || ship.getValue() == null || target.getValue() == null
                        || !shipId.equals(ship.getValue().id()) || !targetId.equals(target.getValue().id())) return;
                if (failure != null) {
                    results.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.error"), "refit-error"));
                    return;
                }
                if (!check.queueable()) {
                    String message = check.noChanges() ? LocalizationCatalog.text("ui.ship_refit.status.no_change")
                            : check.fundingShortfall() && check.blocker() == null
                            ? LocalizationCatalog.text("ui.finance.loan.unavailable")
                            : check.blocker() == null ? LocalizationCatalog.text("ui.ship_refit.not_accepted")
                            : ShipYardBlockerDisplay.display(check.blocker());
                    results.getChildren().setAll(line(message, "refit-error"));
                    return;
                }
                if (check.stockMissing()) {
                    showStockChoices(state, current, controller, owner, shipId, targetId, results, true,
                            () -> updateFleetStart(fleetStart, state, shipId, controller));
                    return;
                }
                if (!check.loanOffers().isEmpty()) {
                    var offered = com.spaceconquest.frontend.InvestmentLoanConfirmation.offerPrepared(
                            controller, "ship_refit_purchase", check.loanPrincipal(), check.loanOffers());
                    if (offered == com.spaceconquest.frontend.InvestmentLoanConfirmation.Result.STAGED)
                        results.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.finance_queued"), "refit-finance"));
                    else if (offered == com.spaceconquest.frontend.InvestmentLoanConfirmation.Result.NO_OFFER)
                        results.getChildren().setAll(line(LocalizationCatalog.text("ui.finance.loan.unavailable"), "refit-finance"));
                    else if (offered == com.spaceconquest.frontend.InvestmentLoanConfirmation.Result.CANCELLED) {
                        updateFleetStart(fleetStart, state, shipId, controller);
                        results.getChildren().setAll(line(LocalizationCatalog.text("ui.finance.loan.cancelled"), "refit-finance"));
                    }
                    return;
                }
                controller.stageTrackedCommand(new com.spaceconquest.control.command.QueueFleetRefitCommand(owner, fleet.id(), targetId))
                        .whenComplete((outcome, commandFailure) -> showSubmission(current, state, results,
                                resultsRequest, outcome, commandFailure));
            }));
        });
        ship.valueProperty().addListener((observable, old, selected) -> { start.setDisable(true); start.setUserData(new Object()); fleetStart.setDisable(true); fleetStart.setUserData(new Object()); start.setTooltip(null); });
        target.valueProperty().addListener((observable, old, selected) -> { start.setDisable(true); start.setUserData(new Object()); fleetStart.setDisable(true); fleetStart.setUserData(new Object()); start.setTooltip(null); });
        ship.valueProperty().addListener((observable, old, selected) -> clear(results)); target.valueProperty().addListener((observable, old, selected) -> clear(results));
        box.getChildren().add(line(LocalizationCatalog.text("ui.ship_refit.description"), "refit-description"));
        travelRows(state, owner, current, controller).forEach(box.getChildren()::add);
        box.getChildren().addAll(new HBox(8, new Label(LocalizationCatalog.text("ui.ship_refit.ship")), ship),
                new HBox(8, new Label(LocalizationCatalog.text("ui.ship_refit.target_model")), target, new HBox(8, preview, start, fleetStart)), results);
        if (state != null) state.shipConstructionOrders().stream().filter(order -> owner.equals(order.ownerEntityId()) && (order.refit() != null || order.retirement() != null))
                .forEach(order -> workRow(box, state, current, controller, owner, order));
        box.getChildren().add(ShipRetirementCard.create(state, owner, current, controller));
        var pane = new TitledPane(title(state, owner), box); pane.setExpanded(false);
        pane.expandedProperty().addListener((observable, old, expanded) -> { if (!expanded) { results.setUserData(new Object()); start.setUserData(new Object()); fleetStart.setUserData(new Object()); start.setDisable(true); fleetStart.setDisable(true); } });
        return pane;
    }

    private static String title(GameState state, String owner) {
        long trips = state == null ? 0 : state.shipyardLedger().travelIntents().values().stream()
                .filter(intent -> owner.equals(intent.ownerId())).count();
        if (trips == 0) return LocalizationCatalog.text("ui.ship_refit.title");
        String key = trips == 1 ? "ui.ship_refit.title.active_singular" : "ui.ship_refit.title.active_plural";
        return LocalizationCatalog.format(key, trips);
    }

    private static List<javafx.scene.Node> travelRows(GameState state, String owner,
            Supplier<GameState> current, com.spaceconquest.control.HumanController controller) {
        if (state == null) return List.of();
        return state.shipyardLedger().travelIntents().values().stream().filter(intent -> owner.equals(intent.ownerId()))
                .sorted(Comparator.comparing(com.spaceconquest.engine.ship.ShipyardTravelIntent::fleetId))
                .map(intent -> travelRow(state, intent, current, controller)).toList();
    }

    private static javafx.scene.Node travelRow(GameState state,
            com.spaceconquest.engine.ship.ShipyardTravelIntent intent, Supplier<GameState> current,
            com.spaceconquest.control.HumanController controller) {
        var fleet = travelFleet(state, intent.fleetId());
        String asset = intent.wholeFleet() && fleet != null ? fleet.name()
                : !intent.shipId().isBlank() ? FleetDisplayNames.ship(state, intent.shipId())
                : fleet != null && !fleet.ships().isEmpty() ? FleetDisplayNames.ship(state, fleet.ships().getFirst().id())
                : intent.fleetId();
        String system = FleetDisplayNames.system(state, intent.systemId());
        String destination = system + " / " + baseName(state, intent.yardId());
        boolean atDestination = fleet != null && !fleet.location().inTransit()
                && fleet.currentSystemId().equals(intent.systemId())
                && fleet.location().current().kind() == intent.destinationKind()
                && intent.yardId().equals(fleet.location().current().entityId());
        String stage = fleet == null ? "ui.ship_refit.travel_status.unavailable"
                : fleet.hasInterstellarOrder() || fleet.isInWarp() ? "ui.ship_refit.travel_status.crossing"
                : fleet.location().inTransit() ? "ui.ship_refit.travel_status.approaching"
                : atDestination && intent.queuesRefit() ? "ui.ship_refit.travel_status.refit_pending"
                : atDestination ? "ui.ship_refit.travel_status.arrived" : "ui.ship_refit.travel_status.queued";
        String choice = switch (intent.refitPolicy()) {
            case NONE -> LocalizationCatalog.text("ui.ship_refit.travel_policy.travel_only");
            case BEST_AVAILABLE -> LocalizationCatalog.text("ui.ship_refit.travel_policy.best_available");
            case WAIT_FOR_REQUESTED -> LocalizationCatalog.text("ui.ship_refit.travel_policy.wait_for_stock");
        };
        var status = line(LocalizationCatalog.format(stage, asset, destination, choice), "refit-travel-intent");
        var row = new VBox(3, status);
        if (controller != null) {
            var results = new VBox(3);
            var actions = new HBox(6);
            if (atDestination) {
                var review = new Button(LocalizationCatalog.text("ui.ship_refit.travel_status.review"));
                review.setId("refit-travel-review");
                boolean linked = fleet != null
                        && com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(state, fleet);
                review.setDisable(!linked);
                String linkMessage = linked ? null : fleet == null
                        ? null : CommandLinkStatus.forFleet(state, fleet);
                if (linkMessage != null) review.setTooltip(new Tooltip(linkMessage));
                review.setOnAction(event -> reviewArrivedChoice(state, current, controller, intent, results));
                actions.getChildren().add(review);
            }
            String cancelKey = intent.queuesRefit() ? "ui.ship_refit.travel_status.cancel_plan"
                    : "ui.ship_refit.travel_status.cancel_trip";
            var cancel = new Button(LocalizationCatalog.text(cancelKey));
            cancel.setId("refit-travel-cancel");
            boolean linked = fleet != null
                    && com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(state, fleet);
            cancel.setDisable(!linked);
            String linkMessage = linked ? null : fleet == null
                    ? CommandLinkStatus.forShip(state, intent.shipId()) : CommandLinkStatus.forFleet(state, fleet);
            if (linkMessage != null) cancel.setTooltip(new Tooltip(linkMessage));
            cancel.setOnAction(event -> cancelSavedPlan(state, current, controller, intent, results, cancel));
            actions.getChildren().add(cancel);
            row.getChildren().addAll(actions, results);
        }
        return row;
    }

    private static void cancelSavedPlan(GameState state, Supplier<GameState> current,
            com.spaceconquest.control.HumanController controller,
            com.spaceconquest.engine.ship.ShipyardTravelIntent intent, VBox results, Button button) {
        Object request = new Object(); results.setUserData(request); button.setDisable(true);
        results.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.travel_status.cancel_queued"),
                "refit-travel-cancelled"));
        controller.stageTrackedCommand(new com.spaceconquest.control.command.CancelShipyardTravelIntentCommand(
                intent.ownerId(), intent.fleetId())).whenComplete((outcome, failure) -> Platform.runLater(() -> {
            if (!isCurrentRequest(current, state, results, request)) return;
            String key = failure != null ? "ui.ship_refit.submit_failed"
                    : outcome == com.spaceconquest.control.command.CommandOutcome.EXECUTED
                    ? intent.queuesRefit() ? "ui.ship_refit.travel_status.refit_cancelled"
                    : "ui.ship_refit.travel_status.trip_cancelled" : "ui.ship_refit.not_accepted";
            results.getChildren().setAll(line(LocalizationCatalog.text(key), "refit-travel-cancelled"));
        }));
    }

    private static void reviewArrivedChoice(GameState state, Supplier<GameState> current,
            com.spaceconquest.control.HumanController controller,
            com.spaceconquest.engine.ship.ShipyardTravelIntent intent, VBox results) {
        var fleet = travelFleet(state, intent.fleetId());
        if (fleet == null) return;
        var site = fleet.location().current();
        var base = new BaseChoice(site.entityId(), fleet.currentSystemId(), baseName(state, site.entityId()), site.kind(), 0);
        openStockChoices(state, current, controller, intent.ownerId(), intent.shipId(), intent.targetDesignId(),
                results, intent.wholeFleet(), fleet, List.of(base), () -> {}, true);
    }

    private static com.spaceconquest.engine.ship.Fleet travelFleet(GameState state, String fleetId) {
        var fleet = state.fleets().stream().filter(item -> fleetId.equals(item.id())).findFirst().orElse(null);
        if (fleet != null || !fleetId.startsWith(com.spaceconquest.engine.ship.IndependentShip.FLEET_PROXY_PREFIX)) return fleet;
        String shipId = fleetId.substring(com.spaceconquest.engine.ship.IndependentShip.FLEET_PROXY_PREFIX.length());
        return state.independentShips().stream().filter(ship -> shipId.equals(ship.id()))
                .findFirst().map(com.spaceconquest.engine.ship.IndependentShip::asFleetProxy).orElse(null);
    }

    static void updateStart(Button start, ShipRefitQuote quote, GameState state, String shipId,
                            com.spaceconquest.control.HumanController controller) {
        boolean linked = CommandLinkStatus.shipCanReceiveOrders(state, shipId);
        start.setDisable(controller == null || !(quote.ready() || quote.canWaitForStock()) || !linked);
        String message = linked ? null : CommandLinkStatus.forShip(state, shipId);
        start.setTooltip(message == null ? null : new Tooltip(message));
    }
    private static void updateStart(Button start, RefitPreview preview, GameState state, String shipId,
                                    com.spaceconquest.control.HumanController controller) {
        boolean finance = preview != null && preview.financedPurchase() != null && !preview.loanOffers().isEmpty();
        updateStart(start, preview.quote(), state, shipId, controller);
        if (finance && controller != null && CommandLinkStatus.shipCanReceiveOrders(state, shipId))
            start.setDisable(false);
    }

    private static RefitPreview inspectPreview(GameState state, String owner, String shipId, String targetId) {
        ShipRefitQuote quote = ShipRefitQuote.inspectRequested(state, owner, shipId, targetId);
        if (quote.ready() || quote.canWaitForStock() || quote.comparison() == null || quote.comparison().noChange())
            return new RefitPreview(state, shipId, targetId, quote, null, 0, List.of());
        var purchase = new com.spaceconquest.control.command.FinancedQueueShipRefitCommand(owner, shipId, targetId);
        String ownerType = com.spaceconquest.control.command.InvestmentOrderPurchaseQuote.ownerType(state, owner);
        var total = com.spaceconquest.control.command.InvestmentOrderPurchaseQuote.totalCost(
                state, ownerType, owner, purchase);
        if (total.isEmpty()) return new RefitPreview(state, shipId, targetId, quote, null, 0, List.of());
        double principal = total.getAsDouble()
                - com.spaceconquest.engine.economy.EconomicOwnership.cash(state, owner);
        if (principal <= 0) return new RefitPreview(state, shipId, targetId, quote, null, 0, List.of());
        var offers = com.spaceconquest.control.command.InvestmentLoanOffers.forPurchase(
                state, ownerType, owner, "ship_refit_purchase", principal, purchase);
        return new RefitPreview(state, shipId, targetId, quote, purchase, principal, offers);
    }
    private static String previewStatus(RefitPreview preview) {
        if (!preview.loanOffers().isEmpty())
            return LocalizationCatalog.format("ui.ship_refit.finance_available", preview.loanPrincipal());
        if (preview.quote().ready() || preview.quote().canWaitForStock())
            return LocalizationCatalog.text("ui.ship_refit.preview_ready");
        return preview.quote().blockers().isEmpty() ? LocalizationCatalog.text("ui.ship_refit.not_accepted")
                : ShipYardBlockerDisplay.display(preview.quote().blockers().getFirst());
    }
    private static void submitShipRefit(com.spaceconquest.control.HumanController controller,
            Supplier<GameState> current, GameState state, String owner, String shipId, String targetId, VBox results) {
        Object request = results.getUserData();
        controller.stageTrackedCommand(new com.spaceconquest.control.command.QueueShipRefitCommand(owner, shipId, targetId))
                .whenComplete((outcome, failure) -> Platform.runLater(() -> {
                    if (!isCurrentRequest(current, state, results, request)) return;
                    String key = failure != null ? "ui.ship_refit.submit_failed"
                            : outcome == com.spaceconquest.control.command.CommandOutcome.EXECUTED
                            ? "ui.ship_refit.accepted" : "ui.ship_refit.not_accepted";
                    results.getChildren().setAll(line(LocalizationCatalog.text(key), "refit-submission"));
                }));
        results.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.queued"), "refit-submission"));
    }
    private static void updateFleetStart(Button button, GameState state, String shipId,
            com.spaceconquest.control.HumanController controller) {
        var fleet = fleetForShip(state, shipId);
        if (fleet == null || fleet.ships().size() < 2 || controller == null
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(state, fleet)) {
            button.setDisable(true); return;
        }
        button.setDisable(fleet.ships().stream().noneMatch(ship -> ship.currentHullHealth() > 0));
    }
    private static FleetRefitCheck inspectFleetRefit(GameState state, String owner,
            com.spaceconquest.engine.ship.Fleet fleet, String targetId) {
        var quotes = fleet.ships().stream().filter(ship -> ship.currentHullHealth() > 0)
                .map(ship -> ShipRefitQuote.inspectRequested(state, owner, ship.id(), targetId)).toList();
        boolean changed = quotes.stream().anyMatch(quote -> quote.comparison() != null && !quote.comparison().noChange());
        boolean missing = quotes.stream().anyMatch(ShipRefitQuote::canWaitForStock);
        String blocker = quotes.stream().filter(quote -> !quote.ready() && !quote.canWaitForStock()
                        && (quote.comparison() == null || !quote.comparison().noChange()))
                .flatMap(quote -> quote.blockers().stream()).findFirst().orElse(null);
        var purchase = new com.spaceconquest.control.command.FinancedQueueFleetRefitCommand(owner, fleet.id(), targetId);
        String ownerType = com.spaceconquest.control.command.InvestmentOrderPurchaseQuote.ownerType(state, owner);
        var total = changed && !missing
                ? com.spaceconquest.control.command.InvestmentOrderPurchaseQuote.totalCost(state, ownerType, owner, purchase)
                : java.util.OptionalDouble.empty();
        double principal = total.isEmpty() ? 0 : total.getAsDouble()
                - com.spaceconquest.engine.economy.EconomicOwnership.cash(state, owner);
        var offers = principal > 0 ? com.spaceconquest.control.command.InvestmentLoanOffers.forPurchase(
                state, ownerType, owner, "ship_refit_purchase", principal, purchase) : List.<com.spaceconquest.control.command.InvestmentLoanOffers.Offer>of();
        boolean fundingShortfall = principal > 0;
        boolean queueable = changed && (offers.isEmpty() ? blocker == null && !fundingShortfall : true);
        return new FleetRefitCheck(queueable, missing, !changed, fundingShortfall, blocker, principal, offers);
    }
    private static com.spaceconquest.engine.ship.Fleet fleetForShip(GameState state, String shipId) {
        return state.fleets().stream().filter(item -> item.ships().stream().anyMatch(ship -> shipId.equals(ship.id())))
                .findFirst().orElse(null);
    }
    private static com.spaceconquest.engine.ship.Fleet shipFleetView(GameState state, String shipId) {
        var fleet = fleetForShip(state, shipId);
        if (fleet != null) return fleet;
        return state.independentShips().stream().filter(ship -> shipId.equals(ship.id()))
                .findFirst().map(com.spaceconquest.engine.ship.IndependentShip::asFleetProxy).orElse(null);
    }
    private static void showSubmission(Supplier<GameState> current, GameState state, VBox results, Object request,
            com.spaceconquest.control.command.CommandOutcome outcome, Throwable failure) {
        Platform.runLater(() -> {
            if (!isCurrentRequest(current, state, results, request)) return;
            String key = failure != null ? "ui.ship_refit.submit_failed"
                    : outcome == com.spaceconquest.control.command.CommandOutcome.EXECUTED
                    ? "ui.ship_refit.accepted" : "ui.ship_refit.not_accepted";
            results.getChildren().setAll(line(LocalizationCatalog.text(key), "refit-submission"));
        });
    }
    static boolean isCurrentRequest(Supplier<GameState> current, GameState state, VBox results, Object request) {
        return current.get() == state && results.getUserData() == request;
    }
    static void cancelStockChoices(VBox results, Runnable retryAction) {
        results.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.stock_choice.cancelled"), "refit-stock-cancelled"));
        retryAction.run();
    }
    private static void showStockChoices(GameState state, Supplier<GameState> current,
            com.spaceconquest.control.HumanController controller, String owner, String shipId,
            String targetId, VBox results, boolean fleetMode, Runnable retryAction) {
        var fleet = shipFleetView(state, shipId);
        Object request = new Object(); results.setUserData(request);
        results.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.loading"), "refit-stock-loading"));
        FrontendWorkPool.supplyAsync(() -> bases(state, owner, fleet, targetId)).whenComplete((bases, failure) -> Platform.runLater(() -> {
            if (current.get() != state || results.getUserData() != request) return;
            if (failure != null || bases == null || bases.isEmpty()) {
                String key = failure == null ? "ui.ship_refit.stock_choice.no_accessible_base" : "ui.ship_refit.error";
                results.getChildren().setAll(line(LocalizationCatalog.text(key), "refit-error"));
                retryAction.run();
                return;
            }
            openStockChoices(state, current, controller, owner, shipId, targetId, results,
                    fleetMode, fleet, bases, retryAction);
        }));
    }
    private static void openStockChoices(GameState state, Supplier<GameState> current,
            com.spaceconquest.control.HumanController controller, String owner, String shipId,
            String targetId, VBox results, boolean fleetMode, com.spaceconquest.engine.ship.Fleet fleet,
            List<BaseChoice> bases, Runnable retryAction) {
        openStockChoices(state, current, controller, owner, shipId, targetId, results, fleetMode,
                fleet, bases, retryAction, false);
    }
    private static void openStockChoices(GameState state, Supplier<GameState> current,
            com.spaceconquest.control.HumanController controller, String owner, String shipId,
            String targetId, VBox results, boolean fleetMode, com.spaceconquest.engine.ship.Fleet fleet,
            List<BaseChoice> bases, Runnable retryAction, boolean resolveSavedIntent) {
        if (bases.isEmpty()) {
            retryAction.run();
            return;
        }
        var options = new Dialog<ButtonType>();
        options.setTitle(LocalizationCatalog.text("ui.ship_refit.stock_choice.title"));
        options.setHeaderText(LocalizationCatalog.text("ui.ship_refit.stock_choice.header"));
        var go = new RadioButton(LocalizationCatalog.text("ui.ship_refit.stock_choice.travel"));
        var use = new RadioButton(LocalizationCatalog.text("ui.ship_refit.stock_choice.best"));
        var wait = new RadioButton(LocalizationCatalog.text("ui.ship_refit.stock_choice.wait"));
        var group = new ToggleGroup(); go.setToggleGroup(group); use.setToggleGroup(group); wait.setToggleGroup(group);
        var base = new ComboBox<BaseChoice>(); base.setId("refit-stock-base"); base.getItems().setAll(bases);
        base.getSelectionModel().selectFirst();
        go.setDisable(!canTravelToBase(fleet, base.getValue()));
        base.valueProperty().addListener((observable, old, selected) ->
                go.setDisable(!canTravelToBase(fleet, selected)));
        var stockPreview = new VBox(4); stockPreview.setId("refit-stock-preview");
        var bestCheck = new Object[1];
        var previewScroll = new ScrollPane(stockPreview); previewScroll.setFitToWidth(true); previewScroll.setPrefViewportHeight(150);
        previewScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        var content = new VBox(8, go, use, wait, new Label(LocalizationCatalog.text("ui.ship_refit.stock_choice.base_scope")),
                base, new Label(LocalizationCatalog.text("ui.ship_refit.stock_choice.preview")), previewScroll);
        options.getDialogPane().setContent(content);
        options.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        var accept = (Button) options.getDialogPane().lookupButton(ButtonType.OK);
        go.selectedProperty().addListener((observable, old, selected) -> updateStockChoiceAccept(accept, go, use, wait));
        use.selectedProperty().addListener((observable, old, selected) -> updateStockChoiceAccept(accept, go, use, wait));
        wait.selectedProperty().addListener((observable, old, selected) -> updateStockChoiceAccept(accept, go, use, wait));
        base.valueProperty().addListener((observable, old, selected) ->
                refreshBaseStockPreview(go, use, wait, accept, stockPreview, bestCheck, state, current, owner, fleet, shipId, targetId, selected, fleetMode));
        refreshBaseStockPreview(go, use, wait, accept, stockPreview, bestCheck, state, current, owner, fleet, shipId, targetId, base.getValue(), fleetMode);
        var choice = options.showAndWait();
        if (choice.isEmpty() || !ButtonType.OK.equals(choice.get())) {
            cancelStockChoices(results, retryAction);
            return;
        }
        if (current.get() != state || base.getValue() == null) {
            cancelStockChoices(results, retryAction);
            return;
        }
        BaseChoice selected = base.getValue();
        var here = fleet == null ? null : fleet.location().current();
        boolean sameSite = here != null && fleet.currentSystemId().equals(selected.systemId())
                && here.kind() == selected.kind() && selected.id().equals(here.entityId());
        if (go.isSelected()) {
            if (sameSite) { cancelStockChoices(results, retryAction); return; }
            routeToBase(state, current, controller, fleet, selected, shipId, targetId, fleetMode, null, results);
        } else {
            var policy = wait.isSelected() ? com.spaceconquest.control.command.QueueShipRefitCommand.StockPolicy.WAIT_FOR_REQUESTED
                    : com.spaceconquest.control.command.QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE;
            if (!sameSite && !fleet.currentSystemId().equals(selected.systemId()))
                routeToBase(state, current, controller, fleet, selected, shipId, targetId, fleetMode, policy, results);
            else queueSelectedRefit(state, current, controller, owner, shipId, targetId, results,
                    fleetMode, fleet, selected, sameSite, wait.isSelected(), resolveSavedIntent);
        }
    }
    private static void queueSelectedRefit(GameState state, Supplier<GameState> current,
            com.spaceconquest.control.HumanController controller, String owner, String shipId,
            String targetId, VBox results, boolean fleetMode, com.spaceconquest.engine.ship.Fleet fleet,
            BaseChoice selected, boolean sameSite, boolean waitForStock, boolean resolveSavedIntent) {
        var policy = waitForStock
                ? com.spaceconquest.control.command.QueueShipRefitCommand.StockPolicy.WAIT_FOR_REQUESTED
                : com.spaceconquest.control.command.QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE;
        var independent = fleet.id().startsWith(com.spaceconquest.engine.ship.IndependentShip.FLEET_PROXY_PREFIX);
        var command = resolveSavedIntent
                ? new com.spaceconquest.control.command.ResolveArrivedShipyardRefitCommand(owner, fleet.id(), shipId,
                    targetId, fleetMode, policy)
                : !sameSite && independent
                ? new com.spaceconquest.control.command.QueueAndRouteIndependentShipRefitCommand(owner, shipId,
                    targetId, selected.kind(), selected.id(), policy)
                : !sameSite
                ? new com.spaceconquest.control.command.QueueAndRouteShipRefitCommand(owner, fleet.id(), shipId,
                    targetId, selected.kind(), selected.id(), fleetMode, policy)
                : fleetMode
                    ? new com.spaceconquest.control.command.QueueFleetRefitCommand(owner, fleet.id(), targetId, policy)
                    : new com.spaceconquest.control.command.QueueShipRefitCommand(owner, shipId, targetId, policy);
        Object request = results.getUserData();
        controller.stageTrackedCommand(command).whenComplete((outcome, failure) -> {
            if (sameSite) showSubmission(current, state, results, request, outcome, failure);
            else Platform.runLater(() -> showQueuedRemoteRefit(current, state, results, request, selected, outcome, failure));
        });
    }
    private static void showQueuedRemoteRefit(Supplier<GameState> current, GameState state, VBox results,
            Object request, BaseChoice selected, com.spaceconquest.control.command.CommandOutcome outcome, Throwable failure) {
        if (!isCurrentRequest(current, state, results, request)) return;
        String key = failure != null ? "ui.ship_refit.submit_failed"
                : outcome == com.spaceconquest.control.command.CommandOutcome.EXECUTED
                ? "ui.ship_refit.stock_choice.refit_queued" : "ui.ship_refit.not_accepted";
        String message = "ui.ship_refit.stock_choice.refit_queued".equals(key)
                ? LocalizationCatalog.format(key, selected.label()) : LocalizationCatalog.text(key);
        results.getChildren().setAll(line(message, "refit-submission"));
    }
    private static void refreshBaseStockPreview(RadioButton go, RadioButton use, RadioButton wait,
            Button accept, VBox preview, Object[] currentCheck, GameState state,
            Supplier<GameState> current, String owner, com.spaceconquest.engine.ship.Fleet fleet, String shipId, String targetId,
            BaseChoice base, boolean fleetMode) {
        Object check = new Object(); currentCheck[0] = check;
        go.setDisable(true); use.setDisable(true); wait.setDisable(true); updateStockChoiceAccept(accept, go, use, wait);
        if (base == null) { preview.getChildren().clear(); return; }
        if (!fleet.currentSystemId().equals(base.systemId())) {
            boolean reachable = canTravelToBase(fleet, base);
            enableRemoteStockChoices(go, use, wait, accept, reachable);
            preview.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.stock_choice.remote_quote_after_arrival"),
                    "refit-stock-remote"));
            return;
        }
        preview.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.loading"), "refit-stock-loading"));
        FrontendWorkPool.supplyAsync(() -> {
            List<com.spaceconquest.engine.ship.ShipInstance> ships = fleetMode && fleet != null ? fleet.ships().stream()
                    .filter(item -> item.currentHullHealth() > 0).toList()
                    : fleet == null ? List.<com.spaceconquest.engine.ship.ShipInstance>of() : fleet.ships().stream()
                    .filter(item -> shipId.equals(item.id())).toList();
            return ships.stream().map(item -> new BaseQuotePreview(item.id(),
                    ShipRefitQuote.inspectAtBase(state, owner, item.id(), targetId, base.kind(), base.id(), false),
                    ShipRefitQuote.inspectAtBase(state, owner, item.id(), targetId, base.kind(), base.id(), true))).toList();
        }).whenComplete((quotes, failure) -> Platform.runLater(() -> {
            if (currentCheck[0] != check || current.get() != state) return;
            boolean available = failure == null && quotes != null && !quotes.isEmpty() && quotes.stream()
                    .allMatch(item -> item.best().ready() || item.best().comparison() != null && item.best().comparison().noChange());
            boolean requestedPossible = failure == null && quotes != null && !quotes.isEmpty()
                    && quotes.stream().allMatch(item -> refitCanBeQueued(item.requested()));
            go.setDisable(!canTravelToBase(fleet, base));
            use.setDisable(!available);
            wait.setDisable(!requestedPossible);
            updateStockChoiceAccept(accept, go, use, wait);
            if (failure != null || quotes == null) {
                preview.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.error"), "refit-stock-error"));
                return;
            }
            preview.getChildren().setAll(quotes.stream().flatMap(item -> java.util.stream.Stream.of(
                    line(FleetDisplayNames.ship(state, item.shipId()), "refit-stock-ship"),
                    baseQuoteLine(item.requested(), true), baseQuoteLine(item.best(), false))).toList());
        }));
    }
    private static boolean refitCanBeQueued(ShipRefitQuote quote) {
        return quote.ready() || quote.canWaitForStock()
                || quote.comparison() != null && quote.comparison().noChange();
    }
    static void updateStockChoiceAccept(Button accept, RadioButton go, RadioButton use, RadioButton wait) {
        accept.setDisable(!(go.isSelected() && !go.isDisabled()
                || use.isSelected() && !use.isDisabled()
                || wait.isSelected() && !wait.isDisabled()));
    }
    static void enableRemoteStockChoices(RadioButton go, RadioButton use, RadioButton wait,
            Button accept, boolean reachable) {
        go.setDisable(!reachable); use.setDisable(!reachable); wait.setDisable(!reachable);
        updateStockChoiceAccept(accept, go, use, wait);
    }
    private static void completeStartQuote(RefitPreview preview, Throwable failure, Object request,
            Button start, ComboBox<Choice> ship, ComboBox<Choice> target, Supplier<GameState> current,
            GameState state, com.spaceconquest.control.HumanController controller, String owner,
            String shipId, String targetId, VBox results) {
        if (current.get() != state || start.getUserData() != request || ship.getValue() == null || target.getValue() == null
                || !shipId.equals(ship.getValue().id()) || !targetId.equals(target.getValue().id())) return;
        if (failure != null) {
            results.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.error"), "refit-error"));
        } else if (preview.quote().canWaitForStock()) {
            start.setUserData(preview);
            showStockChoices(state, current, controller, owner, shipId, targetId, results, false,
                    () -> updateStart(start, preview, state, shipId, controller));
        } else if (preview.quote().ready()) {
            submitShipRefit(controller, current, state, owner, shipId, targetId, results);
        } else if (preview.financedPurchase() != null && !preview.loanOffers().isEmpty()) {
            var offered = com.spaceconquest.frontend.InvestmentLoanConfirmation.offerPrepared(
                    controller, "ship_refit_purchase", preview.loanPrincipal(), preview.loanOffers());
            if (offered == com.spaceconquest.frontend.InvestmentLoanConfirmation.Result.NO_OFFER)
                results.getChildren().setAll(line(LocalizationCatalog.text("ui.finance.loan.unavailable"), "refit-finance"));
            else if (offered == com.spaceconquest.frontend.InvestmentLoanConfirmation.Result.STAGED)
                results.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.finance_queued"), "refit-finance"));
            else {
                start.setUserData(preview);
                updateStart(start, preview, state, shipId, controller);
            }
        } else {
            results.getChildren().setAll(line(String.join("; ", preview.quote().blockers()), "refit-error"));
        }
    }
    static Label baseQuoteLine(ShipRefitQuote quote, boolean requested) {
        String lineId = requested ? "refit-stock-requested" : "refit-stock-best";
        String equipment = equipmentSummary(quote);
        if (quote.ready() || quote.comparison() != null && quote.comparison().noChange())
            return line(LocalizationCatalog.format(requested ? "ui.ship_refit.stock_choice.requested_ready"
                    : "ui.ship_refit.stock_choice.best_ready", equipment,
                    MaterialDisplayNames.quantitiesKg(quote.comparison().total().materialsKg()),
                    quote.estimatedCostCredits() == null ? 0 : quote.estimatedCostCredits()), lineId);
        if (quote.canWaitForStock())
            return line(LocalizationCatalog.format(requested ? "ui.ship_refit.stock_choice.requested_wait"
                    : "ui.ship_refit.stock_choice.best_wait", equipment,
                    MaterialDisplayNames.quantitiesKg(quote.comparison().total().materialsKg())), lineId);
        String reason = quote.blockers().isEmpty() ? LocalizationCatalog.text("ui.ship_refit.not_accepted")
                : ShipYardBlockerDisplay.display(quote.blockers().getFirst());
        return line(LocalizationCatalog.format("ui.ship_refit.stock_choice.unavailable", reason), lineId);
    }
    private static String equipmentSummary(ShipRefitQuote quote) {
        if (quote.comparison() == null) return LocalizationCatalog.text("ui.ship_refit.not_accepted");
        return quote.comparison().components().stream().map(change -> {
            var item = change.target() == null ? change.source() : change.target();
            String name = item.applicationId().isBlank() ? ShipModuleDisplayNames.name(item.hardware())
                    : TechnologyDisplayNames.application(item.applicationId());
            return item.hardware().manufacturingGrade() > 0
                    ? LocalizationCatalog.format("ui.ship_refit.equipment_grade", name, item.hardware().manufacturingGrade())
                    : name;
        }).collect(java.util.stream.Collectors.joining(", "));
    }
    static boolean canTravelToBase(com.spaceconquest.engine.ship.Fleet fleet,
            com.spaceconquest.engine.ship.FleetLocation.Kind kind, String id) {
        if (fleet == null || kind == null || id == null) return false;
        var site = fleet.location().current();
        return site.kind() != kind || !site.entityId().equals(id);
    }
    private static boolean canTravelToBase(com.spaceconquest.engine.ship.Fleet fleet, BaseChoice base) {
        return base != null && canTravelToBase(fleet, base.kind(), base.id());
    }
    private static List<BaseChoice> bases(GameState state, String owner, com.spaceconquest.engine.ship.Fleet fleet,
            String targetId) {
        if (fleet == null) return List.of();
        var target = state.shipDesigns().stream().filter(item -> targetId.equals(item.id())
                && owner.equals(item.ownerEntityId())).findFirst().orElse(null);
        if (target == null) return List.of();
        var result = new ArrayList<BaseChoice>(); var here = fleet.location().current();
        if (here.kind() == com.spaceconquest.engine.ship.FleetLocation.Kind.DOCKED
                || here.kind() == com.spaceconquest.engine.ship.FleetLocation.Kind.SURFACE)
            result.add(new BaseChoice(here.entityId(), fleet.currentSystemId(), baseName(state, here.entityId()), here.kind(), 0));
        state.orbitalStations().stream().filter(station -> fleet.currentSystemId().equals(station.systemId())
                && !station.id().equals(here.entityId())
                && com.spaceconquest.control.command.ShipRefitQuote.provider(state, owner,
                fleet.currentSystemId(), station.id(), target) != null)
                .map(station -> baseChoice(state, fleet, fleet.currentSystemId(), station.id(), station.name(),
                        com.spaceconquest.engine.ship.FleetLocation.Kind.DOCKED))
                .filter(Objects::nonNull)
                .forEach(result::add);
        state.industrialFacilities().stream().filter(facility -> facility.tier() > 0
                && fleet.currentSystemId().equals(com.spaceconquest.engine.industry.ConstructionMaterials.systemForBody(state, facility.planetId()))
                && !facility.planetId().equals(here.entityId())
                && com.spaceconquest.control.command.ShipRefitQuote.provider(state, owner,
                fleet.currentSystemId(), facility.planetId(), target) != null)
                .map(facility -> baseChoice(state, fleet, fleet.currentSystemId(), facility.planetId(), baseName(state, facility.planetId()),
                        com.spaceconquest.engine.ship.FleetLocation.Kind.SURFACE))
                .filter(Objects::nonNull).forEach(result::add);
        state.orbitalStations().stream().filter(station -> !fleet.currentSystemId().equals(station.systemId())
                && com.spaceconquest.control.command.ShipRefitQuote.provider(state, owner, station.systemId(), station.id(), target) != null)
                .map(station -> baseChoice(state, fleet, station.systemId(), station.id(), station.name(),
                        com.spaceconquest.engine.ship.FleetLocation.Kind.DOCKED))
                .filter(Objects::nonNull).forEach(result::add);
        state.industrialFacilities().stream().filter(facility -> facility.tier() > 0
                && com.spaceconquest.engine.ship.ShipyardTechnology.isSurface(facility.applicationId()))
                .map(facility -> new RemoteFacility(facility,
                        com.spaceconquest.engine.industry.ConstructionMaterials.systemForBody(state, facility.planetId())))
                .filter(pair -> pair.systemId() != null && !fleet.currentSystemId().equals(pair.systemId()))
                .filter(pair -> com.spaceconquest.control.command.ShipRefitQuote.provider(state, owner,
                        pair.systemId(), pair.facility().planetId(), target) != null)
                .map(pair -> baseChoice(state, fleet, pair.systemId(), pair.facility().planetId(),
                        baseName(state, pair.facility().planetId()), com.spaceconquest.engine.ship.FleetLocation.Kind.SURFACE))
                .filter(Objects::nonNull).forEach(result::add);
        result.sort(Comparator.comparingDouble(BaseChoice::travelDays)
                .thenComparing(BaseChoice::label));
        return List.copyOf(result);
    }
    private static BaseChoice baseChoice(GameState state, com.spaceconquest.engine.ship.Fleet fleet,
            String systemId, String id, String name, com.spaceconquest.engine.ship.FleetLocation.Kind kind) {
        boolean remote = !fleet.currentSystemId().equals(systemId);
        if (!remote && !reachableBase(state, fleet, kind, id)) return null;
        if (remote && !reachableRemoteBase(state, fleet, systemId, kind, id)) return null;
        var site = new com.spaceconquest.engine.ship.FleetLocation.Site(kind, id, null);
        var localPlan = remote ? null : com.spaceconquest.engine.ship.LocalTravel.plan(state, fleet, site);
        double days = remote ? remoteTravelDays(state, fleet, systemId, site)
                : localPlan == null ? Double.NaN : localPlan.days();
        if (!Double.isFinite(days)) return null;
        String displayName = name;
        if (remote) {
            String systemName = state.solarSystems().stream().filter(system -> systemId.equals(system.id()))
                    .map(com.spaceconquest.engine.SolarSystem::name).findFirst().orElse("");
            if (!systemName.isBlank()) displayName = systemName + " / " + displayName;
        }
        String label = days < 1
                ? LocalizationCatalog.format("ui.ship_refit.stock_choice.base_eta_hours", displayName, days * 24)
                : LocalizationCatalog.format("ui.ship_refit.stock_choice.base_eta_days", displayName, days);
        return new BaseChoice(id, systemId, label, kind, days);
    }
    private static boolean reachableRemoteBase(GameState state, com.spaceconquest.engine.ship.Fleet fleet,
            String systemId, com.spaceconquest.engine.ship.FleetLocation.Kind kind, String id) {
        var planning = withIndependentProxy(state, fleet);
        var crossing = new com.spaceconquest.control.command.MoveFleetCommand(fleet.id(), systemId).preview(planning, false);
        if (crossing == null || !crossing.ready()) return false;
        var destination = new com.spaceconquest.engine.ship.FleetLocation.Site(kind, id, null);
        return com.spaceconquest.engine.ship.FleetDeploymentArrival.project(planning, fleet, systemId,
                crossing.local(), crossing.crossing(), destination, 0) != null;
    }
    private static double remoteTravelDays(GameState state,
            com.spaceconquest.engine.ship.Fleet fleet, String systemId,
            com.spaceconquest.engine.ship.FleetLocation.Site destination) {
        var planning = withIndependentProxy(state, fleet);
        var crossing = new com.spaceconquest.control.command.MoveFleetCommand(fleet.id(), systemId).preview(planning, false);
        if (crossing == null) return Double.NaN;
        return com.spaceconquest.engine.ship.FleetDeploymentArrival.project(planning, fleet, systemId,
                crossing.local(), crossing.crossing(), destination, 0) == null
                ? Double.NaN : crossing.totalDays();
    }
    private static GameState withIndependentProxy(GameState state, com.spaceconquest.engine.ship.Fleet fleet) {
        if (!fleet.id().startsWith(com.spaceconquest.engine.ship.IndependentShip.FLEET_PROXY_PREFIX)) return state;
        return state.withFleets(java.util.stream.Stream.concat(state.fleets().stream(), java.util.stream.Stream.of(fleet)).toList());
    }
    private static boolean reachableBase(GameState state, com.spaceconquest.engine.ship.Fleet fleet,
            com.spaceconquest.engine.ship.FleetLocation.Kind kind, String id) {
        if (fleet.id().startsWith(com.spaceconquest.engine.ship.IndependentShip.FLEET_PROXY_PREFIX))
            return new com.spaceconquest.control.command.MoveIndependentShipLocalCommand(fleet.ownerEntityId(),
                    fleet.ships().getFirst().id(), kind, id, false, null).validate(state);
        return new com.spaceconquest.control.command.MoveFleetLocalCommand(fleet.id(), kind, id).validate(state);
    }
    private static String baseName(GameState state, String id) {
        return state.orbitalStations().stream().filter(item -> id.equals(item.id())).map(item -> item.name()).findFirst()
                .orElseGet(() -> state.solarSystems().stream().flatMap(system -> system.planets().stream())
                        .filter(item -> id.equals(item.id()))
                        .map(item -> item.name()).findFirst().orElse(id));
    }
    private static void routeToBase(GameState state, Supplier<GameState> current,
            com.spaceconquest.control.HumanController controller, com.spaceconquest.engine.ship.Fleet fleet,
            BaseChoice selected, String shipId, String targetDesignId, boolean fleetMode,
            com.spaceconquest.control.command.QueueShipRefitCommand.StockPolicy refitPolicy, VBox results) {
        if (fleet == null) return;
        var command = !fleet.currentSystemId().equals(selected.systemId())
                ? new com.spaceconquest.control.command.QueueCrossSystemShipyardTravelCommand(fleet.ownerEntityId(),
                    fleet.id(), targetDesignId, selected.systemId(), selected.kind(), selected.id(),
                    refitPolicy == null ? "" : shipId, refitPolicy != null && fleetMode,
                    refitPolicy == null ? com.spaceconquest.engine.ship.ShipyardTravelIntent.RefitPolicy.NONE
                            : refitPolicy == com.spaceconquest.control.command.QueueShipRefitCommand.StockPolicy.WAIT_FOR_REQUESTED
                            ? com.spaceconquest.engine.ship.ShipyardTravelIntent.RefitPolicy.WAIT_FOR_REQUESTED
                            : com.spaceconquest.engine.ship.ShipyardTravelIntent.RefitPolicy.BEST_AVAILABLE)
                : fleet.id().startsWith(com.spaceconquest.engine.ship.IndependentShip.FLEET_PROXY_PREFIX)
                ? new com.spaceconquest.control.command.MoveIndependentShipLocalCommand(fleet.ownerEntityId(),
                    fleet.ships().getFirst().id(), selected.kind(), selected.id(), false, null)
                : new com.spaceconquest.control.command.MoveFleetLocalCommand(fleet.id(), selected.kind(), selected.id());
        Object request = results.getUserData();
        controller.stageTrackedCommand(command).whenComplete((outcome, failure) -> Platform.runLater(() -> {
            if (!isCurrentRequest(current, state, results, request)) return;
            String key = failure != null ? "ui.ship_refit.submit_failed"
                    : outcome != com.spaceconquest.control.command.CommandOutcome.EXECUTED ? "ui.ship_refit.not_accepted"
                    : refitPolicy == null ? "ui.ship_refit.stock_choice.travel_queued"
                    : "ui.ship_refit.stock_choice.refit_queued";
            results.getChildren().setAll(line(LocalizationCatalog.format(key, selected.label()), "refit-submission"));
        }));
    }
    private static void workRow(VBox box, GameState state, Supplier<GameState> current, com.spaceconquest.control.HumanController controller,
                                String owner, com.spaceconquest.engine.ship.ShipConstructionOrder order) {
        boolean refit = order.refit() != null; var cancel = new Button(LocalizationCatalog.text("ui.ship_refit.cancel_work")); cancel.setId("yard-work-cancel"); cancel.setDisable(controller == null);
        var status = line(LocalizationCatalog.format("ui.ship_refit.progress",
                FleetDisplayNames.ship(state, refit ? order.refit().shipId() : order.retirement().shipId()),
                LocalizationCatalog.text("ui.ship_refit.work_type." + (refit ? "refit" : "retirement")),
                Math.min(100, order.accumulatedWorkHours() * 100 / Math.max(1, order.requiredWorkHours()))), refit ? "refit-progress" : "retirement-progress");
        var details = line(LocalizationCatalog.format("ui.ship_refit.work_spent", MaterialDisplayNames.quantitiesKg(order.consumedMaterialsKg()),
                order.yardContract() == null ? 0 : order.yardContract().paidFeesCredits(),
                order.investmentEscrowCredits()), "yard-work-spent");
        cancel.setOnAction(event -> {
            if (controller == null || current.get() != state) return; cancel.setDisable(true);
            controller.stageTrackedCommand(new com.spaceconquest.control.command.CancelShipYardWorkCommand(owner, order.id()))
                    .whenComplete((outcome, failure) -> Platform.runLater(() -> { if (current.get() == state) status.setText(failure == null
                            && outcome == com.spaceconquest.control.command.CommandOutcome.EXECUTED ? LocalizationCatalog.text("ui.ship_refit.cancelled") : LocalizationCatalog.text("ui.ship_refit.cancel_failed")); }));
        });
        box.getChildren().addAll(new HBox(8, status, cancel), details);
    }
    private static void clear(VBox box) { box.setUserData(new Object()); box.getChildren().clear(); }
    static void refresh(VBox box, GameState state, Supplier<GameState> current, Supplier<CompletableFuture<ShipRefitQuote>> calculation) {
        refresh(box, state, current, calculation, quote -> {});
    }
    private static void refresh(VBox box, GameState state, Supplier<GameState> current, Supplier<CompletableFuture<ShipRefitQuote>> calculation,
                                java.util.function.Consumer<ShipRefitQuote> rendered) {
        var request = new Object(); box.setUserData(request); box.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.loading"), "refit-loading"));
        calculation.get().whenComplete((quote, failure) -> Platform.runLater(() -> {
            if (box.getUserData() != request || current.get() != state) return;
            if (failure != null) box.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.error"), "refit-error"));
            else { render(box, quote); rendered.accept(quote); }
        }));
    }
    static void render(VBox box, ShipRefitQuote quote) {
        String status = quote.comparison() != null && quote.comparison().noChange() ? LocalizationCatalog.text("ui.ship_refit.status.no_change")
                : quote.ready() ? LocalizationCatalog.text("ui.ship_refit.status.feasible") : LocalizationCatalog.text("ui.ship_refit.status.preparation");
        box.getChildren().setAll(line(status, "refit-status"));
        if (quote.comparison() != null) {
            var changes = quote.comparison(); var counts = new EnumMap<ShipModelComparison.Kind, Long>(ShipModelComparison.Kind.class);
            changes.components().forEach(change -> counts.merge(change.kind(), 1L, Long::sum));
            box.getChildren().add(line(LocalizationCatalog.format("ui.ship_refit.components", counts.getOrDefault(ShipModelComparison.Kind.RETAINED, 0L), counts.getOrDefault(ShipModelComparison.Kind.REPLACED, 0L),
                    counts.getOrDefault(ShipModelComparison.Kind.ADDED, 0L), counts.getOrDefault(ShipModelComparison.Kind.REMOVED, 0L)), "refit-components"));
            box.getChildren().add(line(LocalizationCatalog.format("ui.ship_refit.work_hours",
                    changes.equipment().workHours(), changes.installation().workHours(), changes.structure().workHours(),
                    changes.armor().workHours(), changes.returnProtection().workHours()), "refit-work"));
            box.getChildren().add(line(LocalizationCatalog.format("ui.ship_refit.materials", MaterialDisplayNames.quantitiesKg(changes.total().materialsKg())), "refit-materials"));
            for (var change : changes.components()) {
                var item = change.target() == null ? change.source() : change.target();
                String hardwareName = item.applicationId().isBlank() ? ShipModuleDisplayNames.name(item.hardware())
                        : TechnologyDisplayNames.application(item.applicationId());
                if (item.hardware().manufacturingGrade() > 0)
                    hardwareName = LocalizationCatalog.format("ui.ship_refit.equipment_grade", hardwareName,
                            item.hardware().manufacturingGrade());
                box.getChildren().add(line(LocalizationCatalog.format("ui.ship_refit.change",
                        LocalizationCatalog.text("ui.ship_refit.change_kind." + change.kind().name().toLowerCase(Locale.ROOT)), hardwareName), "refit-change"));
            }
        }
        box.getChildren().add(line(quote.estimatedCostCredits() == null ? LocalizationCatalog.text("ui.ship_refit.cost_unfunded")
                : LocalizationCatalog.format("ui.ship_refit.cost", quote.materialCostCredits(), quote.serviceFeeCredits(), quote.estimatedYardOperatingCredits(), quote.estimatedCostCredits()), "refit-cost"));
        if (Double.isFinite(quote.workDays())) box.getChildren().add(line(LocalizationCatalog.format("ui.ship_refit.duration", quote.workDays(), quote.queuedDays()), "refit-duration"));
        quote.blockers().forEach(reason -> box.getChildren().add(line(ShipYardBlockerDisplay.display(reason), "refit-blocker")));
        box.getChildren().add(line(LocalizationCatalog.text("ui.ship_refit.retention"), "refit-retention"));
    }
    private static Label line(String text, String id) { var label = new Label(text); label.setId(id); label.setWrapText(true); return label; }
}
