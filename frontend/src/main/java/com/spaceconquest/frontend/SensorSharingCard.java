package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.galaxy.SensorSharing;
import com.spaceconquest.engine.governance.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.LinkedHashMap;

/** Snapshot-only sensor agreement controls. Every change is queued for the simulation tick. */
final class SensorSharingCard {
    private SensorSharingCard() {}
    static VBox create(GameState state, String empireId, HumanController controller) {
        var box = new VBox(6); box.setId("sensor-sharing-card");
        box.getChildren().add(label(LocalizationCatalog.text("ui.sensor_sharing.title")));
        if (state == null || empireId == null) return box;
        var names = new LinkedHashMap<String, String>();
        state.empires().forEach(empire -> names.put(empire.id(), EmpireDisplayNames.name(state, empire.id())));
        state.corporations().forEach(corporation -> names.put(corporation.id(), LocalizationCatalog.format(
                "ui.sensor_sharing.corporation", corporation.name())));
        box.getChildren().add(label(LocalizationCatalog.text("ui.sensor_sharing.description")));
        for (var proposal : state.diplomaticProposals()) {
            if (!DiplomaticPact.SENSOR_DATA_SHARING.equalsIgnoreCase(proposal.proposalType())
                    || !empireId.equals(proposal.senderEmpireId()) && !empireId.equals(proposal.receiverEmpireId())) continue;
            String other = empireId.equals(proposal.senderEmpireId()) ? proposal.receiverEmpireId() : proposal.senderEmpireId();
            String otherName = names.getOrDefault(other, LocalizationCatalog.text("ui.diplomacy.unknown_party"));
            var row = new HBox(6, label(LocalizationCatalog.format("ui.sensor_sharing.proposal",
                    otherName, proposalStatus(state.turn(), proposal))));
            if (DiplomaticProposal.STATUS_ACCEPTED.equals(proposal.status()))
                row.getChildren().add(action(LocalizationCatalog.text("ui.sensor_sharing.revoke"), "revoke-sensors-" + proposal.id(), controller,
                        new RevokeSensorSharingCommand(proposal.id(), empireId)));
            else if (proposal.isPendingAtTurn(state.turn())) {
                if (empireId.equals(proposal.receiverEmpireId())) row.getChildren().addAll(
                        action(LocalizationCatalog.text("ui.sensor_sharing.accept"), "accept-sensors-" + proposal.id(), controller, new ResolveDiplomaticProposalCommand(proposal.id(), empireId, true)),
                        action(LocalizationCatalog.text("ui.sensor_sharing.reject"), "reject-sensors-" + proposal.id(), controller, new ResolveDiplomaticProposalCommand(proposal.id(), empireId, false)));
                else row.getChildren().add(action(LocalizationCatalog.text("ui.sensor_sharing.withdraw"), "withdraw-sensors-" + proposal.id(), controller,
                        new WithdrawDiplomaticProposalCommand(proposal.id(), empireId)));
            }
            box.getChildren().add(row);
        }
        for (var party : names.entrySet()) {
            if (empireId.equals(party.getKey()) || empireId.equals(SensorSharing.homeEmpire(state, party.getKey()))) continue;
            var command = new ProposeDiplomaticPactCommand(empireId, party.getKey(), DiplomaticPact.SENSOR_DATA_SHARING);
            var button = action(LocalizationCatalog.text("ui.sensor_sharing.propose"),
                    "propose-sensors-" + party.getKey(), controller, command);
            button.setDisable(controller == null || !command.validate(state));
            box.getChildren().add(new HBox(6, label(party.getValue()), button));
        }
        return box;
    }

    private static String proposalStatus(long turn, DiplomaticProposal proposal) {
        String status = DiplomaticProposal.STATUS_PENDING.equals(proposal.status())
                && !proposal.isPendingAtTurn(turn) ? DiplomaticProposal.STATUS_EXPIRED : proposal.status();
        String key = status == null || status.isBlank() ? "unknown_status" : status.toLowerCase(java.util.Locale.ROOT);
        return LocalizationCatalog.textOr("ui.diplomacy.proposal.status." + key,
                LocalizationCatalog.text("ui.diplomacy.proposal.unknown_status"));
    }
    private static Button action(String label, String id, HumanController controller, GameCommand command) {
        var button = new Button(label); button.setId(id); button.setDisable(controller == null);
        button.setOnAction(event -> { if (controller != null) controller.stageCommand(command); });
        return button;
    }
    private static Label label(String text) {
        var label = new Label(text); label.setStyle("-fx-text-fill: #dce8ff;"); label.setWrapText(true); return label;
    }
}
