package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.ExpandOrbitalStationFrameCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.ShipyardTechnology;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;

/** Queued frame expansion controls for one orbital station. */
final class OrbitalStationFrameExpansionCard {
    private record BlueprintChoice(String id, String name) {
        @Override public String toString() { return name; }
    }

    private OrbitalStationFrameExpansionCard() { }

    static VBox create(GameState state, String owner, HumanController controller, OrbitalStation station) {
        var box = new VBox(4);
        AccessibleUi.apply(box);
        var count = new Spinner<Integer>(1, Integer.MAX_VALUE - station.totalSlots(), 12, 1);
        count.setEditable(true);
        count.setId("station-frame-expansion-count-" + station.id());
        var blueprints = new ComboBox<BlueprintChoice>();
        blueprints.setId("station-frame-expansion-blueprint-" + station.id());
        ShipyardTechnology.allStationBlueprints().forEach((id, blueprint) ->
                blueprints.getItems().add(new BlueprintChoice(id, LocalizationCatalog.textOr(
                        "station_blueprint." + id + ".name", blueprint.name()))));
        blueprints.getItems().stream().filter(choice -> "standard_orbital_station".equals(choice.id()))
                .findFirst().ifPresent(blueprints::setValue);
        if (blueprints.getValue() == null && !blueprints.getItems().isEmpty())
            blueprints.setValue(blueprints.getItems().getFirst());
        var limit = new Label();
        limit.setWrapText(true);
        var constructorStatus = new Label();
        constructorStatus.setId("station-frame-expansion-constructor-status-" + station.id());
        constructorStatus.setWrapText(true);
        var materialBill = new VBox(2);
        materialBill.setId("station-frame-expansion-material-bill-" + station.id());
        var feedback = new Label(LocalizationCatalog.text("ui.stations.frame_expansion.instructions"));
        feedback.setWrapText(true);
        var expand = new Button(LocalizationCatalog.text("ui.stations.frame_expansion.action"));
        expand.setId("expand-station-frame-" + station.id());
        Runnable refresh = () -> {
            BlueprintChoice selected = blueprints.getValue();
            var command = selected == null ? null
                    : new ExpandOrbitalStationFrameCommand(station.id(), count.getValue(), selected.id());
            if (selected != null) {
                var blueprint = ShipyardTechnology.stationBlueprint(selected.id());
                String id = station.structuralMaterialId().isBlank() ? blueprint.defaultStructuralMaterialId() : station.structuralMaterialId();
                int maximum = ShipyardTechnology.maximumStationFrameSlots(state, station.ownerEntityId(), selected.id(), id);
                limit.setText(maximum <= station.totalSlots()
                        ? LocalizationCatalog.text("ui.stations.frame_expansion.at_limit")
                        : LocalizationCatalog.format("ui.stations.frame_expansion.limit_details",
                                station.totalSlots(), station.totalSlots() + count.getValue(), maximum,
                                blueprint.structuralMaterialKgPerSlot() * count.getValue(), MaterialDisplayNames.name(id)));
            }
            updateConstructorStatus(constructorStatus, state, station);
            updateMaterialBill(materialBill, command, state);
            expand.setDisable(owner == null || controller == null || selected == null
                    || !command.validate(state));
        };
        Runnable updateSlotRange = () -> {
            BlueprintChoice selected = blueprints.getValue();
            if (selected == null) return;
            var blueprint = ShipyardTechnology.stationBlueprint(selected.id());
            int maximumFrame = ShipyardTechnology.maximumStationFrameSlots(state, station.ownerEntityId(),
                    selected.id(), station.structuralMaterialId());
            int maximumAdded = Math.max(0, maximumFrame - station.totalSlots());
            var range = (javafx.scene.control.SpinnerValueFactory.IntegerSpinnerValueFactory) count.getValueFactory();
            range.setMax(Math.max(1, maximumAdded));
            count.getValueFactory().setValue(Math.min(count.getValue(), Math.max(1, maximumAdded)));
            count.setDisable(maximumAdded == 0);
            refresh.run();
        };
        count.valueProperty().addListener((observable, oldValue, newValue) -> refresh.run());
        blueprints.valueProperty().addListener((observable, oldValue, newValue) -> updateSlotRange.run());
        expand.setOnAction(event -> {
            var command = new ExpandOrbitalStationFrameCommand(station.id(), count.getValue(),
                    blueprints.getValue().id());
            controller.stageTrackedCommand(command).whenComplete((outcome, failure) -> Platform.runLater(() ->
                    feedback.setText(failure == null
                            ? LocalizationCatalog.format("ui.stations.frame_expansion.queued", outcome)
                            : LocalizationCatalog.text("ui.stations.frame_expansion.failed"))));
            expand.setDisable(true);
        });
        box.getChildren().addAll(new Label(LocalizationCatalog.text("ui.stations.frame_expansion.heading")),
                new FlowPane(12, 6, OrbitalStationConstructionCard.field(
                                LocalizationCatalog.text("ui.stations.field.additional_slots"), count),
                        OrbitalStationConstructionCard.field(LocalizationCatalog.text("ui.stations.field.blueprint"), blueprints)), limit,
                constructorStatus, materialBill, expand, feedback);
        updateSlotRange.run();
        return box;
    }

    private static void updateConstructorStatus(Label status, GameState state, OrbitalStation station) {
        if (ShipyardTechnology.reusableConstructionModulePresentAtSite(state, station.ownerEntityId(),
                station.systemId(), station.id())) {
            status.setText(LocalizationCatalog.text("ui.stations.frame_constructor_reusable_present"));
            return;
        }
        var oneShot = ShipyardTechnology.yard(ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
        String mass = String.format(java.util.Locale.getDefault(), "%,.0f", oneShot == null ? 0 : oneShot.dryMassKg());
        boolean packagePresent = ShipyardTechnology.oneShotConstructionPackagePresentAtSite(state,
                station.ownerEntityId(), station.systemId(), station.id());
        status.setText(LocalizationCatalog.format(packagePresent
                ? "ui.stations.frame_constructor_one_shot_present"
                : "ui.stations.frame_constructor_one_shot_required", mass));
    }

    private static void updateMaterialBill(VBox bill, ExpandOrbitalStationFrameCommand command, GameState state) {
        var rows = new java.util.ArrayList<javafx.scene.Node>();
        rows.add(new Label(LocalizationCatalog.text("ui.stations.construction_material_heading")));
        if (command == null) {
            rows.add(new Label(LocalizationCatalog.text("ui.stations.construction_material_unavailable")));
            bill.getChildren().setAll(rows);
            return;
        }
        var quote = command.materialQuote(state);
        if (quote.isEmpty()) rows.add(new Label(LocalizationCatalog.text("ui.stations.construction_material_unavailable")));
        quote.entrySet().stream().sorted(java.util.Map.Entry.comparingByKey()).forEach(entry -> {
            var line = new Label(LocalizationCatalog.format("ui.stations.construction_material_row",
                    MaterialDisplayNames.name(entry.getKey()), String.format(java.util.Locale.getDefault(),
                    "%,.0f", entry.getValue())));
            line.setId("station-frame-expansion-material-" + entry.getKey()
                    .replaceAll("[^a-zA-Z0-9_-]", "_"));
            rows.add(line);
        });
        bill.getChildren().setAll(rows);
    }
}
