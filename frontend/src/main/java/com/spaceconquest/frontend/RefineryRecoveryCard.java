package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.*;

import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import java.util.function.Supplier;

/** Read-only automatic refinery operation and published recovery receipts. */
public final class RefineryRecoveryCard extends VBox {

    public RefineryRecoveryCard(GameState snapshot, IndustrialFacility facility, String empireId,
                                HumanController controller, Supplier<GameState> current) {
        super(5);
        var recipe = IndustryRecipeCatalog.find(facility.applicationId());
        if (recipe == null || recipe.refineryProcess() == null) return;
        String owner = snapshot.corporations().stream().filter(c -> c.id().equals(facility.ownerEntityId()))
                .map(com.spaceconquest.engine.Corporation::empireId).findFirst().orElse(facility.ownerEntityId());
        if (!owner.equals(empireId)) return;
        var inventory = RefineryProcess.inventory(snapshot, facility.id());
        var profile = recipe.refineryProcess().profile(snapshot, facility.ownerEntityId());
        var status = new Label("Automatic input selection and recovery; method: " + profile.requiredApplicationId().replace('_', ' '));
        status.setId("refinery-status"); status.setWrapText(true);
        var storage = new Label(String.format("Retained tailings: %,.3f / %,.0f kg", inventory.storedKg(), recipe.refineryProcess().storageCapacityKg(facility)));
        storage.setId("refinery-storage");
        getChildren().addAll(status, storage);
        var fractions = new Label("Recovery fractions: " + profile.recoveryFractions()); fractions.setWrapText(true);
        var costs = new Label(String.format("Per process batch: %,.0f work units, %,.0f kWh; reagents (kg): %s",
                profile.work().workPerBatch(), profile.work().energyKwhPerBatch(), profile.reagentsKg())); costs.setWrapText(true);
        getChildren().addAll(fractions, costs);
        if (inventory.latestReceipt() != null) {
            var receipt = inventory.latestReceipt();
            String source = recipe.refineryProcess().feedstocks().contains(receipt.intake().source())
                    ? receipt.intake().source().replace('_', ' ') : "retained tailings";
            var intake = new Label(String.format("Last processed input: %s; %,.3f kg", source, receipt.intake().massKg()));
            intake.setWrapText(true); getChildren().add(intake);
            var recovered = new Label("Last recovered products (kg): " + receipt.productsKg()); recovered.setId("refinery-products"); recovered.setWrapText(true);
            var residue = new Label("Last residue elements (kg): " + receipt.residue().elementsKg()); residue.setId("refinery-elements"); residue.setWrapText(true);
            getChildren().addAll(recovered, residue);
        }
    }
}
