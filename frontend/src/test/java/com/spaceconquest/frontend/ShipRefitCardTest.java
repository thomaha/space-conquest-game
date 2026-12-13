package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.ShipRefitQuote;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.ship.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;

class ShipRefitCardTest {
    @BeforeAll static void start() throws Exception {
        var ready = new CountDownLatch(1); try { Platform.startup(ready::countDown); } catch (IllegalStateException running) { ready.countDown(); }
        assertTrue(ready.await(5, TimeUnit.SECONDS));
    }
    private void fx(Runnable action) throws Exception {
        var done = new CompletableFuture<Void>(); Platform.runLater(() -> { try { action.run(); done.complete(null); } catch (Throwable failure) { done.completeExceptionally(failure); } });
        done.get(10, TimeUnit.SECONDS);
    }
    private ShipRefitQuote quote(String target) {
        var empty = new ShipProductionReceipt(Map.of(), 0); var hardware = new ShipModule("test", "New equipment", "SMALL", 1, 1, 0, 0, 0, 1, Map.of(), Map.of(), "", 3);
        var installation = new ShipComponentInstallation("new", hardware, "", new ShipProductionReceipt(Map.of("steel", 20.0), 40), 2);
        var comparison = new ShipModelComparison(List.of(new ShipModelComparison.ComponentChange(ShipModelComparison.Kind.ADDED, null, installation)), false, false, 0,
                installation.production(), empty, empty, new ShipProductionReceipt(Map.of(), 2));
        return new ShipRefitQuote("ship", "old", target, "yard", "owner", comparison, ShipModuleDamage.empty(), "older".equals(target) ? 99.0 : 20.0, 5, 3, 1, 2, List.of());
    }
    @Test void displaySeparatesEquipmentWorkCostsAndPreservationWithoutStartingOrders() throws Exception {
        fx(() -> {
            var box = new VBox(); ShipRefitCard.render(box, quote("new"));
            assertTrue(((Label) box.lookup("#refit-components")).getText().contains("added 1"));
            assertTrue(box.getChildren().stream().filter(node -> node.getId() != null && node.getId().equals("refit-change"))
                    .map(node -> ((Label) node).getText()).anyMatch(text -> text.contains("grade 3")));
            assertTrue(((Label) box.lookup("#refit-work")).getText().contains("equipment 40.0"));
            assertTrue(((Label) box.lookup("#refit-cost")).getText().contains("total 28.00"));
            assertTrue(((Label) box.lookup("#refit-duration")).getText().contains("workload 2.00"));
            assertTrue(((Label) box.lookup("#refit-retention")).getText().contains("damage"));
            assertTrue(box.getChildren().stream().allMatch(node -> node instanceof Label));
        });
    }
    @Test void selectedYardStockPreviewNamesEquipmentGradeMaterialsAndCost() throws Exception {
        fx(() -> {
            var requested = ShipRefitCard.baseQuoteLine(quote("new"), true);
            var best = ShipRefitCard.baseQuoteLine(quote("new"), false);
            assertTrue(requested.getText().contains("grade 3"), requested.getText());
            assertTrue(requested.getText().contains("20.0"));
            assertTrue(requested.getText().contains("28.00"));
            assertTrue(best.getText().contains("Best available equipment"));
            assertTrue(best.getText().contains("grade 3"));
        });
    }
    @Test void aSingleReachableYardRemainsSelectableForShipsNotAlreadyThere() {
        var ship = new ShipInstance("ship", "design", "owner", 100, 0, 0, Map.of());
        var fleet = new Fleet("fleet", "Fleet", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship));
        assertTrue(ShipRefitCard.canTravelToBase(fleet, FleetLocation.Kind.DOCKED, "only-yard"));
        var docked = fleet.withLocation(FleetLocation.at(new FleetLocation.Site(
                FleetLocation.Kind.DOCKED, "only-yard", null)));
        assertFalse(ShipRefitCard.canTravelToBase(docked, FleetLocation.Kind.DOCKED, "only-yard"));
        assertTrue(ShipRefitCard.canTravelToBase(docked, FleetLocation.Kind.SURFACE, "planet-yard"));
    }
    @Test void stockChoiceConfirmationRequiresAnEnabledExplicitChoice() throws Exception {
        fx(() -> {
            var accept = new Button("Confirm"); var go = new RadioButton("Travel");
            var use = new RadioButton("Best available"); var wait = new RadioButton("Wait");
            ShipRefitCard.updateStockChoiceAccept(accept, go, use, wait);
            assertTrue(accept.isDisabled());
            go.setSelected(true);
            ShipRefitCard.updateStockChoiceAccept(accept, go, use, wait);
            assertFalse(accept.isDisabled());
            go.setDisable(true);
            ShipRefitCard.updateStockChoiceAccept(accept, go, use, wait);
            assertTrue(accept.isDisabled());
            use.setSelected(true);
            ShipRefitCard.updateStockChoiceAccept(accept, go, use, wait);
            assertFalse(accept.isDisabled());
        });
    }
    @Test void reachableRemoteYardOffersTravelBestStockAndWaitChoicesWithoutAStockQuote() throws Exception {
        fx(() -> {
            var accept = new Button("Confirm"); var go = new RadioButton("Travel");
            var use = new RadioButton("Best available"); var wait = new RadioButton("Wait");
            ShipRefitCard.enableRemoteStockChoices(go, use, wait, accept, true);
            assertFalse(go.isDisabled()); assertFalse(use.isDisabled()); assertFalse(wait.isDisabled());
            assertTrue(accept.isDisabled(), "A remote option needs an explicit selection");
            wait.setSelected(true);
            ShipRefitCard.updateStockChoiceAccept(accept, go, use, wait);
            assertFalse(accept.isDisabled());
            ShipRefitCard.enableRemoteStockChoices(go, use, wait, accept, false);
            assertTrue(go.isDisabled()); assertTrue(use.isDisabled()); assertTrue(wait.isDisabled());
            assertTrue(accept.isDisabled());
        });
    }
    @Test void savedRemoteRefitTripShowsDestinationAndPolicy() throws Exception {
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("remote-yard", "Remote yard", "remote",
                "", "owner", com.spaceconquest.engine.macrostructure.OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                1, List.of(), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 0, true, List.of());
        var ship = new ShipInstance("ship", "design", "owner", 100, 0, 0, Map.of());
        var fleet = new Fleet("fleet", "Mission fleet", "owner", "remote", "", 0, 0, 0, false, "PASSIVE",
                List.of(ship), FleetLocation.at(FleetLocation.Site.docked("remote-yard")));
        var intent = new ShipyardTravelIntent("owner", "fleet", "remote", FleetLocation.Kind.DOCKED,
                "remote-yard", "ship", "target-design", false, ShipyardTravelIntent.RefitPolicy.BEST_AVAILABLE);
        var design = new ShipDesign("design", "Refit craft", "owner", ShipRole.COMBAT_SHIP, "steel", List.of(),
                "steel", 0, 100, 0, 0, 0, 1, 0, 0, false, false);
        var ledger = GameState.builder().build().shipyardLedger().travelIntent("fleet", intent);
        var state = GameState.builder().solarSystems(List.of(new SolarSystem("remote", "Remote system", "", 0, 0, 0,
                1, 1, "yellow", List.of(), List.of()))).orbitalStations(List.of(station)).fleets(List.of(fleet))
                .shipDesigns(List.of(design)).shipyardLedger(ledger).build();
        fx(() -> {
            var pane = ShipRefitCard.create(state, "owner", () -> state, new HumanController());
            assertTrue(pane.getText().contains("1 trip active"), pane.getText());
            var status = (Label) pane.getContent().lookup("#refit-travel-intent");
            assertNotNull(status);
            assertTrue(status.getText().contains("Remote system / Remote yard"), status.getText());
            assertTrue(status.getText().contains("Refit craft"), status.getText());
            assertTrue(status.getText().contains("selected refit is still pending"), status.getText());
            assertTrue(status.getText().contains("Use the best available equipment after arrival"), status.getText());
            assertNotNull(pane.getContent().lookup("#refit-travel-review"));
            assertNotNull(pane.getContent().lookup("#refit-travel-cancel"));

            var travelOnly = new ShipyardTravelIntent("owner", "fleet", "remote", FleetLocation.Kind.DOCKED,
                    "remote-yard");
            var travelOnlyState = state.toBuilder().shipyardLedger(ledger.travelIntent("fleet", travelOnly)).build();
            var travelOnlyPane = ShipRefitCard.create(travelOnlyState, "owner", () -> travelOnlyState, new HumanController());
            var cancelTrip = (Button) travelOnlyPane.getContent().lookup("#refit-travel-cancel");
            assertEquals("Cancel saved trip", cancelTrip.getText());
            assertFalse(cancelTrip.isDisabled());
        });
    }
    @Test void refitPreviewIsReusableOnlyForItsExactSnapshotAndSelection() {
        var state = new GameState();
        var preview = new ShipRefitCard.RefitPreview(state, "ship", "target", quote("target"));
        assertTrue(preview.matches(state, "ship", "target"));
        assertFalse(preview.matches(state.withTurn(1), "ship", "target"));
        assertFalse(preview.matches(state, "other-ship", "target"));
        assertFalse(preview.matches(state, "ship", "other-target"));
    }
    @Test void staleSubmissionCallbacksAreRejectedAfterSelectionOrSnapshotChanges() throws Exception {
        var state = new GameState(); var current = new AtomicReference<>(state); var results = new VBox();
        var matches = new AtomicReference<Boolean>();
        var request = new Object();
        fx(() -> { results.setUserData(request); matches.set(ShipRefitCard.isCurrentRequest(current::get, state, results, request)); });
        assertTrue(matches.get());
        fx(() -> { results.setUserData(new Object()); matches.set(ShipRefitCard.isCurrentRequest(current::get, state, results, request)); });
        assertFalse(matches.get());
        current.set(state.withTurn(1));
        fx(() -> { results.setUserData(request); matches.set(ShipRefitCard.isCurrentRequest(current::get, state, results, request)); });
        assertFalse(matches.get());
    }
    @Test void cancelingStockChoicesReplacesLoadingStateAndRestoresRetryAction() throws Exception {
        fx(() -> {
            var results = new VBox(); results.getChildren().add(new Label("Calculating..."));
            var retried = new java.util.concurrent.atomic.AtomicBoolean();
            ShipRefitCard.cancelStockChoices(results, () -> retried.set(true));
            assertTrue(retried.get());
            assertEquals("refit-stock-cancelled", results.getChildren().getFirst().getId());
            assertTrue(((Label) results.getChildren().getFirst()).getText().contains("No order was submitted"));
        });
    }
    @Test void staleResultsCannotReplaceCurrentQuoteOrCrossSnapshotBoundaries() throws Exception {
        var state = new GameState(); var current = new AtomicReference<>(state); var box = new AtomicReference<VBox>();
        var old = new CompletableFuture<ShipRefitQuote>(); var newer = new CompletableFuture<ShipRefitQuote>();
        fx(() -> { box.set(new VBox()); ShipRefitCard.refresh(box.get(), state, current::get, () -> old); ShipRefitCard.refresh(box.get(), state, current::get, () -> newer); });
        newer.complete(quote("newer")); old.complete(quote("older"));
        fx(() -> assertTrue(((Label) box.get().lookup("#refit-cost")).getText().contains("total 28.00")));
        var pending = new CompletableFuture<ShipRefitQuote>(); fx(() -> ShipRefitCard.refresh(box.get(), state, current::get, () -> pending));
        current.set(state.withTurn(1)); pending.complete(quote("wrong-snapshot")); fx(() -> assertNotNull(box.get().lookup("#refit-loading")));
        current.set(state); var failure = new CompletableFuture<ShipRefitQuote>(); fx(() -> ShipRefitCard.refresh(box.get(), state, current::get, () -> failure));
        failure.completeExceptionally(new IllegalStateException("unavailable")); fx(() -> assertNotNull(box.get().lookup("#refit-error")));
    }
    @Test void selectorExcludesForeignShipsAndModels() throws Exception {
        var own = new ShipDesign("own", "Own model", "owner", ShipRole.COMBAT_SHIP, "steel", List.of(), "steel", 0, 100, 0, 0, 0, 1, 0, 0, false, false);
        var foreign = new ShipDesign("foreign", "Foreign model", "other", ShipRole.COMBAT_SHIP, "steel", List.of(), "steel", 0, 100, 0, 0, 0, 1, 0, 0, false, false);
        var fleets = List.of(new Fleet("owned", "Owned fleet", "owner", "sol", "", 0, 0, 0, false, "PASSIVE", List.of(new ShipInstance("own-ship", "own", "owner", 100, 0, 0, Map.of()))),
                new Fleet("foreign", "Foreign fleet", "other", "sol", "", 0, 0, 0, false, "PASSIVE", List.of(new ShipInstance("other-ship", "foreign", "other", 100, 0, 0, Map.of()))));
        var state = GameState.builder().shipDesigns(List.of(own, foreign)).fleets(fleets).build();
        fx(() -> {
            var pane = ShipRefitCard.create(state, "owner", () -> state); var content = (VBox) pane.getContent();
            var ships = (ComboBox<?>) content.lookup("#refit-ship"); var models = (ComboBox<?>) content.lookup("#refit-model");
            var fleetRefit = (Button) content.lookup("#refit-fleet-start");
            assertEquals(1, ships.getItems().size()); assertTrue(ships.getItems().getFirst().toString().contains("Own model"));
            assertFalse(ships.getItems().getFirst().toString().contains("own-ship"));
            assertEquals(1, models.getItems().size()); assertEquals("Own model", models.getItems().getFirst().toString());
            assertNotNull(fleetRefit); assertTrue(fleetRefit.isDisabled());
            assertTrue(state.shipConstructionOrders().isEmpty());
        });
    }
    @Test void savedOrdersRenderDowntimeProgressAndStartingRequiresAFeasibleQuote() throws Exception {
        var order = new ShipConstructionOrder("refit", "owner", "target", "sol", "yard", 25, 100, Map.of(), Map.of())
                .withRefit(new ShipRefitPlan("ship", "source", Map.of()));
        var state = GameState.builder().shipConstructionOrders(List.of(order)).build();
        var controller = new com.spaceconquest.control.HumanController();
        fx(() -> {
            var card = ShipRefitCard.create(state, "owner", () -> state, controller); var content = (VBox) card.getContent();
            assertTrue(((Label) content.lookup("#refit-progress")).getText().contains("25.0%"));
            assertTrue(((Label) content.lookup("#refit-progress")).getText().contains("unavailable"));
            assertTrue(((Button) content.lookup("#refit-start")).isDisabled());
            assertEquals(0, controller.getCommandQueue().size()); assertEquals(List.of(order), state.shipConstructionOrders());
        });
    }

    @Test void refitAndRetirementActionsRequireLinkForAutomatedShips() throws Exception {
        var design = new ShipDesign("auto", "Autonomous probe", "owner", ShipRole.EXPLORER,
                "steel", List.of("mod_uncrewed_control_module"), "steel", 0,
                1000, 0, 1000, 0, 1, 0, 0, false, false);
        var ship = new ShipInstance("ship", design.id(), "owner", 100, 0, 0, Map.of());
        var fleet = new Fleet("fleet", "Probe fleet", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1000, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var state = GameState.builder().empires(List.of(owner)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).build();
        var intent = new com.spaceconquest.engine.ship.ShipyardTravelIntent("owner", fleet.id(), "sol",
                com.spaceconquest.engine.ship.FleetLocation.Kind.DOCKED, "yard", ship.id(), "new",
                false, com.spaceconquest.engine.ship.ShipyardTravelIntent.RefitPolicy.BEST_AVAILABLE);
        state = state.toBuilder().fleets(List.of(fleet.withLocation(com.spaceconquest.engine.ship.FleetLocation
                        .at(com.spaceconquest.engine.ship.FleetLocation.Site.docked("yard")))))
                .shipyardLedger(com.spaceconquest.engine.ship.ShipyardLedger.empty()
                        .travelIntent(fleet.id(), intent)).build();
        var snapshot = state;
        fx(() -> {
            var refit = new Button("Start refit");
            ShipRefitCard.updateStart(refit, quote("new"), snapshot, ship.id(), new HumanController());
            assertTrue(refit.isDisabled());
            assertTrue(refit.getTooltip().getText().contains("No command link"));

            var retirement = new Button("Start retirement");
            var blockedQuote = new com.spaceconquest.control.command.ShipRetirementQuote(ship.id(), design.id(),
                    "", "", null, null, 0, 0, 0, List.of("fixture"));
            ShipRetirementCard.updateStart(retirement, blockedQuote, snapshot, ship.id(), new HumanController());
            assertTrue(retirement.isDisabled());
            assertTrue(retirement.getTooltip().getText().contains("No command link"));

            var card = ShipRefitCard.create(snapshot, "owner", () -> snapshot, new HumanController());
            var review = (Button) card.getContent().lookup("#refit-travel-review");
            assertTrue(review.isDisabled());
            assertTrue(review.getTooltip().getText().contains("No command link"));
            var cancel = (Button) card.getContent().lookup("#refit-travel-cancel");
            assertTrue(cancel.isDisabled());
            assertTrue(cancel.getTooltip().getText().contains("No command link"));
        });
    }
}
