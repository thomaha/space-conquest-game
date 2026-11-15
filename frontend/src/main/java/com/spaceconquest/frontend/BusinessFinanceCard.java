package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.SupplyContract;

import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;

import java.util.function.Supplier;
import java.util.Locale;

/** Published business receipts and explicit owner finance actions. Supply contracts are managed by the simulation. */
public final class BusinessFinanceCard extends VBox {
    public BusinessFinanceCard(GameState snapshot, IndustrialFacility facility, String empireId,
                               HumanController controller, Supplier<GameState> current) {
        super(5);
        var book = snapshot.businessLedger().account(facility.ownerEntityId());
        var reserve = new Label(LocalizationCatalog.format("ui.industry.finance.replacement_reserve",
                String.format(Locale.getDefault(), "%,.2f", book.replacementReserveCredits())));
        reserve.setId("business-reserve"); getChildren().add(reserve);
        getChildren().add(new Label(LocalizationCatalog.format("ui.industry.finance.unfunded_target",
                String.format(Locale.getDefault(), "%,.2f",
                        Math.max(0, book.replacementFundingTargetCredits() - book.replacementReserveCredits())))));
        var decision = snapshot.businessLedger().operatingDecisions().get(facility.id());
        if (decision != null) {
            var label = new Label(LocalizationCatalog.format("ui.industry.finance.operating_decision",
                    OperatingDecisionText.reason(decision.reason()), decision.requestedWorkers()));
            label.setId("business-decision"); label.setWrapText(true); getChildren().add(label);
            for (var constraint : decision.constraints()) {
                var detail = new Label(FacilityOperatingStatus.constraintDetail(snapshot, constraint));
                detail.setWrapText(true); getChildren().add(detail);
            }
        }
        var status = new Label(); status.setId("supply-contract-status"); status.setWrapText(true);
        snapshot.businessLedger().contracts().stream().filter(c -> c.facilityId().equals(facility.id()) && SupplyContract.OPEN.equals(c.status()))
                .forEach(c -> {
                    var label = new Label(LocalizationCatalog.format("ui.industry.finance.contract",
                            String.format(Locale.getDefault(), "%,.2f", c.deliveredKg()),
                            String.format(Locale.getDefault(), "%,.2f", c.quantityKg()), MaterialDisplayNames.name(c.materialId()),
                            String.format(Locale.getDefault(), "%,.2f", c.escrowCredits()), c.deadlineTurn()));
                    label.setWrapText(true); getChildren().add(label);
                });
        var ownerEmpire = com.spaceconquest.engine.economy.EconomicOwnership.empireFor(snapshot, facility.ownerEntityId());
        if (ownerEmpire != null && ownerEmpire.id().equals(empireId) && book.replacementReserveCredits() > 0 && controller != null) {
            var release = new Button(LocalizationCatalog.text("ui.industry.finance.release_reserve"));
            release.setId("business-release-reserve");
            release.setOnAction(e -> stage(new ReleaseReplacementReserveCommand(empireId, facility.ownerEntityId(), book.replacementReserveCredits()),
                    release, status, snapshot, current, controller)); getChildren().add(release);
        }
        getChildren().add(status);
    }
    private static void stage(GameCommand command, Button button, Label status, GameState snapshot,
                              Supplier<GameState> current, HumanController controller) {
        if (current.get() != snapshot) return;
        button.setDisable(true); status.setText(LocalizationCatalog.text("ui.industry.finance.queued"));
        controller.stageTrackedCommand(command).whenComplete((outcome, failure) -> Platform.runLater(() -> {
            if (current.get() != snapshot) return;
            status.setText(failure != null ? LocalizationCatalog.text("ui.industry.finance.request_failed")
                    : LocalizationCatalog.text(switch (outcome) {
                        case EXECUTED -> "ui.industry.finance.request_executed";
                        case REJECTED -> "ui.industry.finance.request_rejected";
                        case CANCELLED -> "ui.industry.finance.request_cancelled";
                    }));
            button.setDisable(false);
        }));
    }
}
