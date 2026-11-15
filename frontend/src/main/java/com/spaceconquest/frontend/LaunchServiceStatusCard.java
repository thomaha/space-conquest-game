package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.SetLaunchServiceStaffingCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.logistics.LaunchServiceWork;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;

/** Cosmetic service work preview and queued staffing changes from an immutable snapshot. */
public final class LaunchServiceStatusCard extends VBox {
    public LaunchServiceStatusCard(GameState state, IndustrialFacility facility, String empireId, HumanController controller) {
        super(4);
        var quote = LaunchServiceWork.quote(state, facility);
        double remaining = Math.max(0, quote.capacityKg() - state.launchUsageKg().getOrDefault(facility.id(), 0.0));
        var capacity = new Label(LocalizationCatalog.format("ui.industry.launch_service.capacity",
                String.format(java.util.Locale.getDefault(), "%,.1f", quote.workUnitsPerDay()),
                String.format(java.util.Locale.getDefault(), "%,.1f", remaining)));
        capacity.setId("launch-work-capacity"); capacity.setWrapText(true);
        var cost = new Label(LocalizationCatalog.format("ui.industry.launch_service.cost",
                String.format(java.util.Locale.getDefault(), "%,.1f", quote.payrollCredits()),
                String.format(java.util.Locale.getDefault(), "%,.1f", quote.maintenanceCredits()),
                String.format(java.util.Locale.getDefault(), "%,.1f", quote.capitalReserveCredits())));
        cost.setId("launch-work-cost"); cost.setWrapText(true);
        getChildren().addAll(capacity, cost);
        int paid = state.industryAccounts().stream().filter(a -> a.facilityId().equals(facility.id())).mapToInt(a -> a.paidWorkers()).findFirst().orElse(0);
        getChildren().add(new Label(LocalizationCatalog.format("ui.industry.launch_service.crew",
                paid, facility.allocatedWorkers(), String.format(java.util.Locale.getDefault(), "%.2f",
                        facility.productionEquipment().operatorSkill()),
                String.format(java.util.Locale.getDefault(), "%.0f", facility.productionEquipment().autonomousFraction() * 100))));
        if (controller == null || !empireId.equals(facility.ownerEntityId()) || !IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) return;
        int maximum = (int) Math.min(Integer.MAX_VALUE, facility.productionEquipment().referenceCrew());
        var workers = new Spinner<Integer>(0, maximum, Math.clamp(facility.allocatedWorkers(), 0, maximum));
        workers.setId("launch-service-workers");
        var apply = new Button(LocalizationCatalog.text("ui.industry.launch_service.set_staffing"));
        apply.setId("launch-service-staffing");
        apply.setOnAction(event -> controller.stageCommand(new SetLaunchServiceStaffingCommand(empireId, facility.id(), workers.getValue())));
        getChildren().addAll(workers, apply);
    }
}
