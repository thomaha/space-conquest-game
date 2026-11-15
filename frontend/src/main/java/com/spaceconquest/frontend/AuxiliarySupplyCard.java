package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.*;
import com.spaceconquest.engine.ship.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.*;

/** Saved auxiliary supplies from snapshots; paid purchase previews run away from the FX thread. */
final class AuxiliarySupplyCard {
    record Row(String id, String text, GameCommand command, boolean available) {}
    private AuxiliarySupplyCard() {}
    static TitledPane create(GameState state, Fleet fleet, String owner, HumanController controller, Label feedback,
                            Supplier<GameState> current, Set<String> expanded) {
        return create(state, LocalizationCatalog.text("ui.auxiliary_supply.fleet_title"), "aux-" + fleet.id(), () -> inspect(state, fleet, owner),
                controller, feedback, current, expanded, fleet);
    }
    static TitledPane createSurface(GameState state, String body, String owner, HumanController controller, Label feedback,
            Supplier<GameState> current, Set<String> expanded) {
        var pane = create(state, LocalizationCatalog.text("ui.auxiliary_supply.surface_title"), "battery-" + owner + "-" + body, () -> inspectSurface(state, body, owner),
                controller, feedback, current, expanded, null);
        pane.setId("planet-batteries"); return pane;
    }
    private static TitledPane create(GameState state, String title, String key, Supplier<List<Row>> inspect,
            HumanController controller, Label feedback, Supplier<GameState> current, Set<String> expanded,
            Fleet commandLinkTarget) {
        var box = new VBox(5); var pane = new TitledPane(title, box); pane.setExpanded(false);
        pane.expandedProperty().addListener((obs, old, open) -> {
            if (!open) { expanded.remove(key); box.setUserData(new Object()); return; }
            expanded.add(key); var request = new Object(); box.setUserData(request);
            box.getChildren().setAll(label(LocalizationCatalog.text("ui.auxiliary_supply.checking")));
            FrontendWorkPool.supplyAsync(inspect).whenComplete((rows, failure) -> Platform.runLater(() -> {
                if (box.getUserData() != request || current.get() != state) return;
                if (failure != null) box.getChildren().setAll(label(LocalizationCatalog.text("ui.auxiliary_supply.unavailable")));
                else render(box, rows, state, current, controller == null ? null : controller::stageTrackedCommand,
                        feedback, commandLinkTarget);
            }));
        });
        pane.setExpanded(expanded.contains(key)); return pane;
    }
    static List<Row> inspect(GameState state, Fleet fleet, String owner) {
        if (state == null || !fleet.ownerEntityId().equals(owner)) return List.of();
        var rows = new ArrayList<Row>();
        int wingNumber = 1;
        for (var wing : state.auxiliaryForces().wingsFor(fleet)) {
            rows.add(status(wing.id(), LocalizationCatalog.format("ui.auxiliary_supply.wing_name", wingNumber++),
                    wing.weapon(), wing.stores(), wing.hardware(), wing.maxCraftCount()));
            var salvo = WeaponSalvo.of(wing.weapon());
            if (wing.activeCraftCount() == 0 || salvo.shots() == 0) continue;
            double charge = wing.activeCraftCount() * wing.weapon().powerDrawKw() * TacticalCombatProcessor.SECONDS_PER_ROUND / 3600
                    + salvo.energyKwh() / salvo.shots();
            int rounds = wing.weapon().ammunitionId().isBlank() ? 0 : 1;
            add(rows, state, wing.id() + "-load", LocalizationCatalog.format("ui.auxiliary_supply.wing_load",
                    LocalizationCatalog.text(rounds == 0 ? "ui.auxiliary_supply.energy" : "ui.auxiliary_supply.round_energy"),
                    String.format(Locale.getDefault(), "%.2f", charge)),
                    new ResupplyAuxiliaryWeaponCommand(owner, ResupplyAuxiliaryWeaponCommand.Kind.LOAD_WING,
                            wing.id(), wing.carrierShipId(), rounds, charge));
        }
        if (!fleet.location().inTransit() && fleet.location().current().kind() == FleetLocation.Kind.SURFACE) {
            rows.addAll(inspectBatteries(state, fleet.location().current().entityId(), owner, fleet.ships()));
        }
        rows.addAll(AuxiliaryBuildRows.inspect(state, fleet, owner));
        return List.copyOf(rows);
    }
    static List<Row> inspectSurface(GameState state, String body, String owner) {
        if (state == null || body == null || owner == null) return List.of();
        var sources = state.fleets().stream().filter(f -> owner.equals(f.ownerEntityId()) && !f.isInWarp() && !f.hasInterstellarOrder()
                && !f.location().inTransit() && f.location().isAt(FleetLocation.Site.surface(body)))
                .flatMap(f -> f.ships().stream()).filter(s -> owner.equals(s.ownerEntityId()) && s.currentHullHealth() > 0).toList();
        var rows = new ArrayList<>(inspectBatteries(state, body, owner, sources));
        if (rows.isEmpty()) rows.add(new Row("empty-batteries", LocalizationCatalog.text("ui.auxiliary_supply.no_batteries"), null, false));
        if (sources.isEmpty()) rows.add(new Row("battery-power-source", LocalizationCatalog.text("ui.auxiliary_supply.no_charge_source"), null, false));
        rows.addAll(AuxiliaryBuildRows.inspectSurface(state, body, owner));
        rows.addAll(SurfaceCombatHistoryRows.inspect(state, body, owner));
        return List.copyOf(rows);
    }
    private static List<Row> inspectBatteries(GameState state, String body, String owner, List<ShipInstance> sources) {
            var rows = new ArrayList<Row>(); var diagnostics = BatteryStatus.inspect(state, owner, body); int batteryNumber = 1;
            for (var owned : state.auxiliaryForces().batteries()) {
                var battery = owned.battery();
                if (!owner.equals(owned.ownerEntityId()) || !battery.planetId().equals(body)) continue;
                String batteryName = LocalizationCatalog.format("ui.auxiliary_supply.battery_name", batteryNumber++);
                String batteryStatus = LocalizationCatalog.format("ui.auxiliary_supply.battery_condition",
                        String.format(Locale.getDefault(), "%.0f", battery.hullHealth()),
                        String.format(Locale.getDefault(), "%.0f", 100 * battery.moduleDamage().condition(0)));
                rows.add(status(battery.id(), batteryName + batteryStatus, battery.weapon(), battery.stores(), battery.hardware(), 1));
                diagnostics.stream().filter(d -> d.id().equals(battery.id())).findFirst().ifPresent(d -> rows.addAll(BatteryStatusRows.rows(d)));
                add(rows, state, battery.id() + "-dismantle", LocalizationCatalog.text("ui.auxiliary_supply.dismantle"),
                        new DismantleBatteryCommand(owner, battery.id()));
                if (battery.hullHealth() <= 0) continue;
                if (!battery.weapon().ammunitionId().isBlank()) {
                    var command = new ResupplyAuxiliaryWeaponCommand(owner, ResupplyAuxiliaryWeaponCommand.Kind.BUY_BATTERY_AMMUNITION,
                            battery.id(), null, 1, 0);
                    var quote = command.apply(state);
                    double before = treasury(state, owner), after = treasury(quote, owner);
                    add(rows, state, battery.id() + "-buy", LocalizationCatalog.format("ui.auxiliary_supply.buy_round",
                            String.format(Locale.getDefault(), "%.2f", before - after)), command);
                }
                var salvo = WeaponSalvo.of(battery.weapon());
                if (salvo.shots() == 0) continue;
                double charge = battery.weapon().powerDrawKw() * TacticalCombatProcessor.SECONDS_PER_ROUND / 3600 + salvo.energyKwh() / salvo.shots();
                for (var source : sources) add(rows, state, battery.id() + "-charge-" + source.id(),
                        LocalizationCatalog.format("ui.auxiliary_supply.transfer_from_ship",
                                String.format(Locale.getDefault(), "%.2f", charge), FleetDisplayNames.ship(state, source.id())),
                        new ResupplyAuxiliaryWeaponCommand(owner, ResupplyAuxiliaryWeaponCommand.Kind.CHARGE_BATTERY,
                                battery.id(), source.id(), 0, charge));
            }
        return List.copyOf(rows);
    }
    private static double treasury(GameState state, String owner) {
        return state.empires().stream().filter(e -> owner.equals(e.id())).mapToDouble(e -> e.treasuryCredits()).sum();
    }
    private static Row status(String id, String name, ShipModule weapon, AuxiliaryWeaponStores stores, AuxiliaryHardware hardware, int units) {
        String ammo = weapon.ammunitionId().isBlank() ? LocalizationCatalog.text("ui.auxiliary_supply.energy_only")
                : LocalizationCatalog.format("ui.auxiliary_supply.ammunition_rounds", ShipWeaponAmmunition.rounds(stores.ammunitionKg(), weapon),
                        MaterialDisplayNames.name(weapon.ammunitionId()));
        return new Row(id, LocalizationCatalog.format("ui.auxiliary_supply.weapon_status", name, ammo,
                String.format(Locale.getDefault(), "%.2f", stores.energyKwh()),
                String.format(Locale.getDefault(), "%.2f", units * hardware.value("energyCapacityKwh")),
                String.format(Locale.getDefault(), "%.2f", stores.ammunitionKg().values().stream().mapToDouble(Double::doubleValue).sum()),
                String.format(Locale.getDefault(), "%.2f", units * hardware.value("magazineKg"))), null, false);
    }
    private static void add(List<Row> rows, GameState state, String id, String text, GameCommand command) {
        boolean available = command.validate(state);
        rows.add(new Row(id, available ? text : text + LocalizationCatalog.text("ui.auxiliary_supply.unavailable_suffix"), command, available));
    }
    static void render(VBox box, List<Row> rows, GameState state, Supplier<GameState> current,
                       Function<GameCommand, CompletableFuture<CommandOutcome>> submit, Label feedback) {
        render(box, rows, state, current, submit, feedback, null);
    }

    static void render(VBox box, List<Row> rows, GameState state, Supplier<GameState> current,
                       Function<GameCommand, CompletableFuture<CommandOutcome>> submit, Label feedback,
                       Fleet commandLinkTarget) {
        box.getChildren().clear();
        if (rows.isEmpty()) box.getChildren().add(label(LocalizationCatalog.text("ui.auxiliary_supply.empty_fleet")));
        for (var row : rows) {
            if (row.command() == null) { box.getChildren().add(label(row.text())); continue; }
            var button = new Button(row.text()); button.setId("aux-supply-" + row.id()); button.setWrapText(true);
            button.setDisable(!row.available() || submit == null);
            if (commandLinkTarget != null) CommandLinkStatus.gateFleet(state, commandLinkTarget, button);
            button.setOnAction(event -> {
                button.setDisable(true);
                if (current.get() != state) { feedback.setText(LocalizationCatalog.text("ui.auxiliary_supply.snapshot_changed")); return; }
                boolean building = row.command() instanceof BuildAuxiliaryWeaponCommand;
                boolean dismantling = row.command() instanceof DismantleBatteryCommand;
                feedback.setText(LocalizationCatalog.text(building ? "ui.auxiliary_supply.build_queued"
                        : dismantling ? "ui.auxiliary_supply.dismantle_queued" : "ui.auxiliary_supply.resupply_queued"));
                submit.apply(row.command()).whenComplete((outcome, failure) -> Platform.runLater(() ->
                        feedback.setText(failure == null && outcome == CommandOutcome.EXECUTED
                                ? LocalizationCatalog.text(building ? "ui.auxiliary_supply.build_accepted"
                                : dismantling ? "ui.auxiliary_supply.dismantled" : "ui.auxiliary_supply.resupply_completed")
                                : LocalizationCatalog.text("ui.auxiliary_supply.not_applied"))));
            });
            box.getChildren().add(button);
        }
        box.getChildren().add(label(LocalizationCatalog.text("ui.auxiliary_supply.explanation")));
    }
    private static Label label(String text) { var label = new Label(text); label.setWrapText(true); return label; }
}
