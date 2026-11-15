package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.SetRefineryOperatingConditionCommand;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.*;

import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import java.util.*;
import java.util.function.Supplier;

/** Read-only automatic refinery operation and published recovery receipts. */
public final class RefineryRecoveryCard extends VBox {

    public RefineryRecoveryCard(GameState snapshot, IndustrialFacility facility, String empireId,
                                HumanController controller, Supplier<GameState> current) {
        super(5);
        var recipe = DevelopedFactory.recipe(facility);
        if (recipe == null || recipe.refineryProcess() == null) return;
        String owner = snapshot.corporations().stream().filter(c -> c.id().equals(facility.ownerEntityId()))
                .map(com.spaceconquest.engine.Corporation::empireId).findFirst().orElse(facility.ownerEntityId());
        if (!owner.equals(empireId)) return;
        var inventory = RefineryProcess.inventory(snapshot, facility.id());
        var profile = recipe.refineryProcess().profile(snapshot, facility.ownerEntityId());
        var status = new Label(LocalizationCatalog.format("ui.industry.refinery.automatic_status",
                TechnologyDisplayNames.application(profile.requiredApplicationId())));
        status.setId("refinery-status"); status.setWrapText(true);
        var storage = new Label(LocalizationCatalog.format("ui.industry.refinery.retained_tailings",
                number(inventory.storedKg(), 3), number(recipe.refineryProcess().storageCapacityKg(facility), 0)));
        storage.setId("refinery-storage");
        getChildren().addAll(status, storage);
        addOperatingConditionControls(snapshot, facility, controller, current, recipe.refineryProcess(), inventory, status);
        var fractions = new Label(LocalizationCatalog.format("ui.industry.refinery.recovery_fractions", profile.recoveryFractions().entrySet()
                .stream().sorted(Map.Entry.comparingByKey()).map(entry -> LocalizationCatalog.format(
                        "ui.industry.refinery.recovery_fraction_item", MaterialDisplayNames.name(entry.getKey()),
                        number(entry.getValue() * 100, 1))).collect(java.util.stream.Collectors.joining(", "))));
        fractions.setWrapText(true);
        var costs = new Label(LocalizationCatalog.format("ui.industry.refinery.batch_costs",
                number(profile.work().workPerBatch(), 0), number(profile.work().energyKwhPerBatch(), 0),
                MaterialDisplayNames.quantitiesKg(profile.reagentsKg()))); costs.setWrapText(true);
        getChildren().addAll(fractions, costs);
        if (inventory.latestReceipt() != null) {
            var receipt = inventory.latestReceipt();
            String source = recipe.refineryProcess().feedstocks().contains(receipt.intake().source())
                    ? MaterialDisplayNames.name(receipt.intake().source())
                    : LocalizationCatalog.text("ui.industry.refinery.retained_tailings_source");
            var intake = new Label(LocalizationCatalog.format("ui.industry.refinery.last_input", source,
                    number(receipt.intake().massKg(), 3)));
            intake.setWrapText(true); getChildren().add(intake);
            var recovered = new Label(LocalizationCatalog.format("ui.industry.refinery.last_recovered_products",
                    MaterialDisplayNames.quantitiesKg(receipt.productsKg()))); recovered.setId("refinery-products"); recovered.setWrapText(true);
            var residue = new Label(LocalizationCatalog.format("ui.industry.refinery.last_residue_elements",
                    elementQuantities(receipt.residue().elementsKg()))); residue.setId("refinery-elements"); residue.setWrapText(true);
            getChildren().addAll(recovered, residue);
        }
    }

    private void addOperatingConditionControls(GameState snapshot, IndustrialFacility facility,
                                               HumanController controller, Supplier<GameState> current,
                                               RefineryProcess process, RefineryState inventory, Label status) {
        var profile = process.profile(snapshot, facility.ownerEntityId());
        var responses = profile.operatingYieldResponses().values().stream().toList();
        var parameters = responses.stream().map(RefineryProcess.OperatingYieldResponse::parameter).distinct().sorted().toList();
        for (var parameter : parameters) {
            var response = responses.stream().filter(r -> r.parameter().equals(parameter)).findFirst().orElseThrow();
            var points = response.yieldCurve().stream().map( p -> p.signal()).distinct().sorted().toList();
            var control = new ComboBox<Double>(); control.getItems().setAll(points);
            control.setId("refinery-condition-" + parameter);
            control.setConverter(new javafx.util.StringConverter<>() {
                @Override public String toString(Double value) { return value == null ? "" : String.format("%.0f", value); }
                @Override public Double fromString(String value) { return Double.valueOf(value); }
            });
            double selected = inventory.operatingConditionOverrides().getOrDefault(parameter,
                    profile.operatingConditions().get(parameter));
            control.setValue(selected);
            var label = new Label(LocalizationCatalog.textOr("industry.refinery.parameter." + parameter,
                    LocalizationCatalog.text("ui.industry.refinery.unknown_parameter")) + ":");
            control.setOnAction(event -> {
                var state = current.get(); double value = control.getValue();
                var command = new SetRefineryOperatingConditionCommand(snapshot.empires().stream()
                        .filter(e -> e.id().equals(facility.ownerEntityId())).map(com.spaceconquest.engine.Empire::id)
                        .findFirst().orElseGet(() -> snapshot.corporations().stream()
                                .filter(c -> c.id().equals(facility.ownerEntityId())).map(com.spaceconquest.engine.Corporation::empireId)
                                .findFirst().orElse(facility.ownerEntityId())), facility.id(), parameter, value);
                if (state != null && command.validate(state)) {
                    controller.stageCommand(command);
                    status.setText(LocalizationCatalog.text("ui.industry.refinery.condition_queued"));
                } else status.setText(LocalizationCatalog.text("ui.industry.refinery.condition_invalid"));
            });
            getChildren().addAll(label, control);
        }
    }

    private static String number(double value, int decimals) {
        return String.format(Locale.getDefault(), "%,." + decimals + "f", value);
    }

    private static String elementQuantities(Map<String, Double> elements) {
        return elements.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(entry -> LocalizationCatalog.format("ui.industry.refinery.element_quantity",
                        entry.getKey(), number(entry.getValue(), 3)))
                .collect(java.util.stream.Collectors.joining(", "));
    }
}
