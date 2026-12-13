package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.*;

/** Snapshot-only weapon diagnostics and paid resupply actions, quoted away from the JavaFX thread. */
final class FleetWeaponStatusCard {
    record Entry(ShipWeaponReadiness readiness, List<AmmunitionResupplyQuote> resupply) {
        Entry { resupply = List.copyOf(resupply); }
    }
    private FleetWeaponStatusCard() {}
    static TitledPane create(GameState state, Fleet fleet, String owner, HumanController controller,
                            Label feedback, Supplier<GameState> current, Set<String> expanded) {
        var box = new VBox(5); var pane = new TitledPane(LocalizationCatalog.text("ui.fleets.weapon.title"), box);
        pane.setId("weapon-status-" + fleet.id()); pane.setExpanded(false); pane.setDisable(state == null);
        pane.expandedProperty().addListener((observable, old, open) -> {
            if (!open) { expanded.remove(fleet.id()); box.setUserData(new Object()); return; }
            expanded.add(fleet.id());
            refresh(box, state, current, () -> FrontendWorkPool.supplyAsync(() -> inspect(state, fleet, owner)),
                    controller == null ? null : controller::stageTrackedCommand, feedback, fleet, controller);
        });
        if (state != null) pane.setExpanded(expanded.contains(fleet.id()));
        return pane;
    }
    static List<Entry> inspect(GameState state, Fleet fleet, String owner) {
        if (!fleet.ownerEntityId().equals(owner)) return List.of();
        var entries = new ArrayList<Entry>();
        boolean firing = !com.spaceconquest.engine.combat.TacticalCombatProcessor.STANCE_EVASIVE_RETREAT.equalsIgnoreCase(fleet.fleetStance());
        for (var ship : fleet.ships()) {
            var design = state.shipDesigns().stream().filter(d -> d.id().equals(ship.designId())).findFirst().orElse(null);
            var readiness = ShipWeaponReadiness.inspect(state, design, ship, firing);
            var markets = reachableMarkets(state, fleet);
            var quotes = readiness.weapons().stream().filter(w -> !w.ammunitionId().isBlank())
                    .flatMap(w -> markets.isEmpty()
                            ? java.util.stream.Stream.of(AmmunitionResupplyQuote.inspect(state, owner, ship.id(), w.moduleId()))
                            : markets.stream().map(hubId -> AmmunitionResupplyQuote.inspect(
                                    state, owner, ship.id(), w.moduleId(), hubId)))
                    .toList();
            entries.add(new Entry(readiness, quotes));
        }
        return List.copyOf(entries);
    }
    static void refresh(VBox box, GameState state, Supplier<GameState> current,
                        Supplier<CompletableFuture<List<Entry>>> calculation,
                        Function<GameCommand, CompletableFuture<CommandOutcome>> submit, Label feedback) {
        refresh(box, state, current, calculation, submit, feedback, null, null);
    }

    static void refresh(VBox box, GameState state, Supplier<GameState> current,
                        Supplier<CompletableFuture<List<Entry>>> calculation,
                        Function<GameCommand, CompletableFuture<CommandOutcome>> submit, Label feedback,
                        Fleet fleet) {
        refresh(box, state, current, calculation, submit, feedback, fleet, null);
    }

    static void refresh(VBox box, GameState state, Supplier<GameState> current,
                        Supplier<CompletableFuture<List<Entry>>> calculation,
                        Function<GameCommand, CompletableFuture<CommandOutcome>> submit, Label feedback,
                        Fleet fleet, HumanController controller) {
        var request = new Object(); box.setUserData(request);
        box.getChildren().setAll(line(LocalizationCatalog.text("ui.fleets.weapon.loading"), "weapon-loading"));
        calculation.get().whenComplete((entries, failure) -> Platform.runLater(() -> {
            if (box.getUserData() != request || current.get() != state) return;
            if (failure != null) box.getChildren().setAll(line(LocalizationCatalog.text("ui.fleets.weapon.error"), "weapon-error"));
            else render(box, entries, state, current, submit, feedback, fleet, controller);
        }));
    }
    static void render(VBox box, List<Entry> entries, GameState state, Supplier<GameState> current,
                       Function<GameCommand, CompletableFuture<CommandOutcome>> submit, Label feedback) {
        render(box, entries, state, current, submit, feedback, null, null);
    }

    static void render(VBox box, List<Entry> entries, GameState state, Supplier<GameState> current,
                       Function<GameCommand, CompletableFuture<CommandOutcome>> submit, Label feedback,
                       Fleet fleet) {
        render(box, entries, state, current, submit, feedback, fleet, null);
    }

    static void render(VBox box, List<Entry> entries, GameState state, Supplier<GameState> current,
                       Function<GameCommand, CompletableFuture<CommandOutcome>> submit, Label feedback,
                       Fleet fleet, HumanController controller) {
        box.getChildren().clear();
        for (var entry : entries) {
            var readiness = entry.readiness();
            String shipName = FleetDisplayNames.ship(state, readiness.shipId());
            box.getChildren().add(line(LocalizationCatalog.format("ui.fleets.weapon.ship", shipName), "weapon-ship-" + readiness.shipId()));
            if (readiness.weapons().isEmpty()) box.getChildren().add(line(LocalizationCatalog.format("ui.fleets.weapon.empty", ShipWeaponText.note(readiness.note())), "weapon-empty-" + readiness.shipId()));
            for (var weapon : readiness.weapons()) {
                String key = readiness.shipId() + "-" + weapon.moduleId();
                String mounts = String.join(LocalizationCatalog.text("ui.fleets.weapon.mount_separator"), weapon.mounts().stream().map(m ->
                        LocalizationCatalog.format(m.condition() <= 0 ? "ui.fleets.weapon.mount_disabled" : "ui.fleets.weapon.mount",
                                m.number(), m.condition() * 100)).toList());
                box.getChildren().add(line(LocalizationCatalog.format("ui.fleets.weapon.readiness", ShipModuleDisplayNames.name(weapon.moduleId()), mounts,
                        ShipWeaponText.status(weapon), weapon.fundedShots()), "weapon-ready-" + key));
                if (!weapon.ammunitionId().isBlank()) {
                    String rounds = LocalizationCatalog.format(weapon.wholeRounds() == 1 ? "ui.fleets.weapon.ammo_one" : "ui.fleets.weapon.ammo_many",
                            resource(weapon.ammunitionId()), weapon.wholeRounds(), weapon.roundMassKg(), weapon.cargoKg());
                    box.getChildren().add(line(LocalizationCatalog.format("ui.fleets.weapon.ammo_shared", rounds, weapon.sharedMounts()), "weapon-ammo-" + key));
                    var quotes = entry.resupply().stream().filter(q -> q.moduleId().equals(weapon.moduleId())).toList();
                    if (!quotes.isEmpty()) resupply(box, quotes, key, state, current, submit, feedback, fleet, controller);
                }
            }
            if (!readiness.weapons().isEmpty()) box.getChildren().add(line(ShipWeaponText.note(readiness.note()), "weapon-note-" + readiness.shipId()));
        }
        box.getChildren().add(line(LocalizationCatalog.text("ui.fleets.weapon.resupply_note"), "weapon-resupply-note"));
    }
    private static void resupply(VBox box, List<AmmunitionResupplyQuote> quotes, String key, GameState state,
                                 Supplier<GameState> current, Function<GameCommand, CompletableFuture<CommandOutcome>> submit,
                                 Label feedback, Fleet fleet, HumanController controller) {
        ComboBox<AmmunitionResupplyQuote> market = new ComboBox<>();
        market.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(AmmunitionResupplyQuote quote) { return marketName(state, quote); }
            @Override public AmmunitionResupplyQuote fromString(String value) { return null; }
        });
        market.getItems().setAll(quotes);
        market.setValue(quotes.getFirst());
        if (quotes.size() > 1) {
            market.setId("weapon-market-" + key);
            market.setPromptText(LocalizationCatalog.text("ui.fleets.weapon.market"));
            box.getChildren().add(market);
        }
        Label quoteLine = line("", "weapon-resupply-" + key);
        Button buy = new Button(LocalizationCatalog.text("ui.fleets.weapon.buy_one"));
        buy.setId("weapon-load-" + key);
        CommandLinkStatus.gateFleet(state, fleet, buy);
        Runnable update = () -> updateResupplyQuote(quoteLine, buy, market.getValue(), key, state, submit, fleet);
        market.valueProperty().addListener((observable, old, selected) -> update.run());
        update.run();
        buy.setOnAction(event -> submitResupply(market.getValue(), key, state, current, submit,
                feedback, buy, controller));
        box.getChildren().addAll(quoteLine, buy);
    }

    private static void updateResupplyQuote(Label quoteLine, Button buy, AmmunitionResupplyQuote quote,
                                            String key, GameState state,
                                            Function<GameCommand, CompletableFuture<CommandOutcome>> submit,
                                            Fleet fleet) {
        if (quote == null) { quoteLine.setText(""); buy.setDisable(true); return; }
        boolean financing = quote.totalCostCredits() != null && "Financing required".equals(quote.reason());
        String purchase = financing ? LocalizationCatalog.format("ui.fleets.weapon.total_cost", quote.totalCostCredits())
                : quote.purchaseCredits() == null ? LocalizationCatalog.text("ui.fleets.weapon.price_unavailable")
                : LocalizationCatalog.format("ui.fleets.weapon.purchase_price", quote.purchaseCredits());
        String lift = financing ? LocalizationCatalog.text("ui.fleets.weapon.lift_included")
                : quote.liftCredits() == null ? LocalizationCatalog.text("ui.fleets.weapon.lift_unquoted")
                : LocalizationCatalog.format("ui.fleets.weapon.loading_cost", quote.liftCredits());
        String body = quote.marketHubId() == null ? (quote.bodyId().isBlank()
                ? LocalizationCatalog.text("ui.fleets.weapon.unavailable")
                : FleetDisplayNames.body(state, quote.bodyId())) : marketName(state, quote);
        String reason = financing ? LocalizationCatalog.text("ui.fleets.weapon.financing_available")
                : ShipWeaponText.resupplyReason(quote.reason());
        quoteLine.setText(LocalizationCatalog.format("ui.fleets.weapon.resupply_quote", body, quote.localStockKg(),
                resource(quote.ammunitionId()), quote.quantityKg(), purchase, lift, reason));
        buy.setDisable(!quote.available() || submit == null);
        CommandLinkStatus.gateFleet(state, fleet, buy);
    }

    private static void submitResupply(AmmunitionResupplyQuote quote, String key, GameState state,
            Supplier<GameState> current, Function<GameCommand, CompletableFuture<CommandOutcome>> submit,
            Label feedback, Button buy, HumanController controller) {
        if (quote == null || submit == null || current.get() != state) {
            feedback.setText(LocalizationCatalog.text("ui.fleets.weapon.snapshot_changed"));
            buy.setDisable(true);
            return;
        }
        if (quote.totalCostCredits() != null && "Financing required".equals(quote.reason())) {
            submitFinancedResupply(quote, state, controller, feedback, buy);
            return;
        }
        buy.setDisable(true);
        feedback.setText(LocalizationCatalog.format("ui.fleets.weapon.queued", resource(quote.ammunitionId()),
                FleetDisplayNames.ship(state, quote.shipId())));
        submit.apply(quote.command()).whenComplete((outcome, failure) -> Platform.runLater(() -> {
            feedback.setText(failure != null ? LocalizationCatalog.text("ui.fleets.weapon.load_failed")
                    : outcome == CommandOutcome.EXECUTED ? LocalizationCatalog.text("ui.fleets.weapon.load_completed")
                    : LocalizationCatalog.text("ui.fleets.weapon.load_rejected"));
            feedback.setTextFill(failure == null && outcome == CommandOutcome.EXECUTED ? Color.LIGHTGREEN : Color.SALMON);
        }));
    }

    private static void submitFinancedResupply(AmmunitionResupplyQuote quote, GameState state,
            HumanController controller, Label feedback, Button buy) {
        if (controller == null || quote.totalCostCredits() == null) {
            feedback.setText(LocalizationCatalog.text("ui.fleets.weapon.load_rejected"));
            buy.setDisable(false);
            return;
        }
        String ownerId = InvestmentOrderPurchaseQuote.shipOwner(state, quote.shipId());
        String ownerType = InvestmentOrderPurchaseQuote.ownerType(state, ownerId);
        double shortfall = quote.totalCostCredits()
                - com.spaceconquest.engine.economy.EconomicOwnership.cash(state, ownerId);
        if (ownerType == null || shortfall <= 0.000001) {
            feedback.setText(LocalizationCatalog.text("ui.fleets.weapon.load_rejected"));
            buy.setDisable(false);
            return;
        }
        var result = InvestmentLoanConfirmation.offer(controller, state, ownerType, ownerId,
                "ship_ammunition_purchase", shortfall, quote.command());
        if (result == InvestmentLoanConfirmation.Result.STAGED) {
            buy.setDisable(true);
            feedback.setText(LocalizationCatalog.text("ui.finance.loan.confirmed"));
            feedback.setTextFill(Color.LIGHTGREEN);
        } else {
            buy.setDisable(false);
            if (result == InvestmentLoanConfirmation.Result.NO_OFFER) {
                feedback.setText(LocalizationCatalog.text("ui.finance.loan.unavailable"));
                feedback.setTextFill(Color.SALMON);
            }
        }
    }

    private static List<String> reachableMarkets(GameState state, Fleet fleet) {
        String current = fleet.location().current().entityId();
        var station = state.orbitalStations().stream().filter(item -> item.id().equals(current)).findFirst().orElse(null);
        String body = station == null ? current : station.planetOrbitId();
        return state.commercialHubs().stream().filter(hub ->
                        hub.entityId().equals(current) || hub.entityId().equals(body))
                .filter(hub -> fleet.currentSystemId().equals(FleetPositioning.systemForHub(state, hub)))
                .map(com.spaceconquest.engine.CommercialHub::id).sorted().toList();
    }

    private static String marketName(GameState state, AmmunitionResupplyQuote quote) {
        if (quote.marketHubId() == null) return LocalizationCatalog.text("ui.fleets.weapon.unavailable");
        var hub = state.commercialHubs().stream().filter(item -> quote.marketHubId().equals(item.id()))
                .findFirst().orElse(null);
        if (hub == null) return LocalizationCatalog.text("ui.fleets.weapon.unavailable");
        int ordinal = (int) state.commercialHubs().stream().filter(item -> hub.entityId().equals(item.entityId()))
                .sorted(java.util.Comparator.comparing(com.spaceconquest.engine.CommercialHub::id))
                .takeWhile(item -> !item.id().equals(hub.id())).count() + 1;
        return FleetDisplayNames.body(state, hub.entityId()) + " · "
                + LocalizationCatalog.format("ui.ship.power.market_number", ordinal);
    }
    private static String resource(String id) { return MaterialDisplayNames.name(id); }
    private static Label line(String text, String id) {
        var label = new Label(text); label.setId(id); label.setWrapText(true); label.setTextFill(Color.LIGHTCYAN); return label;
    }
}
