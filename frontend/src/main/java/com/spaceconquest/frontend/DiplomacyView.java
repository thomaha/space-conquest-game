package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.DeclareWarCommand;
import com.spaceconquest.control.command.EndWarCommand;
import com.spaceconquest.control.command.GameCommand;
import com.spaceconquest.control.command.ProposeDiplomaticPactCommand;
import com.spaceconquest.control.command.ResolveDiplomaticProposalCommand;
import com.spaceconquest.control.command.RevokeConstructionLicenseCommand;
import com.spaceconquest.control.command.WithdrawDiplomaticProposalCommand;
import com.spaceconquest.engine.DiplomaticRelation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.governance.DiplomaticPact;
import com.spaceconquest.engine.governance.DiplomaticParticipant;
import com.spaceconquest.engine.governance.DiplomaticProposal;
import com.spaceconquest.engine.governance.DiplomacyProcessor;
import com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import java.util.List;

/**
 * UI panel displaying galactic diplomatic relations, treaties, influence values, and bilateral stances.
 */
public class DiplomacyView {
    private VBox root;
    private VBox content;
    private List<Empire> empires = List.of();
    private List<Corporation> independentCorporations = List.of();
    private List<DiplomaticRelation> relations = List.of();
    private List<DiplomaticProposal> proposals = List.of();
    private long currentTurn;
    private GameState snapshot;
    private final Menubar menubar;
    private final DiplomacyProcessor diplomacyProcessor = new DiplomacyProcessor();
    private HumanController humanController;

    public DiplomacyView(Menubar menubar) {
        this.menubar = menubar;
    }

    public void initializeAfterConstruction() {
        build();
    }

    private void build() {
        root = new VBox(20);
        content = new VBox(15);
        ScrollPane scrollPane = new ScrollPane(content);

        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: rgba(12, 20, 42, 0.95); " +
                "-fx-border-color: #78aaff; -fx-border-width: 2; " +
                "-fx-border-radius: 10; -fx-background-radius: 10;");
        root.setPrefSize(750, 550);

        Text title = new Text(LocalizationCatalog.text("ui.diplomacy.title"));
        title.setFill(Color.WHITE);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 22));

        Button closeButton = new Button(LocalizationCatalog.text("ui.common.close"));
        closeButton.setStyle("-fx-background-color: #c0392b; -fx-text-fill: white; -fx-font-weight: bold;");
        closeButton.setOnAction(e -> hide());

        HBox header = new HBox(title);
        header.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(title, Priority.ALWAYS);

        javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        header.getChildren().addAll(spacer, closeButton);

        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background: transparent; -fx-background-color: transparent;");
        scrollPane.setPadding(new Insets(10));

        root.getChildren().addAll(header, scrollPane);
        root.setVisible(false);
    }

    public VBox getRoot() {
        return root;
    }

    public void setHumanController(HumanController humanController) {
        this.humanController = humanController;
    }

    public void show() {
        loadData();
        root.setVisible(true);
        root.toFront();
    }

    public void updateData(GameState state) {
        snapshot = state;
        empires = state == null ? List.of() : state.empires();
        independentCorporations = state == null ? List.of() : state.corporations().stream()
                .filter(Corporation::isIndependentNation).toList();
        relations = state == null ? List.of() : state.diplomaticRelations();
        proposals = state == null ? List.of() : state.diplomaticProposals();
        currentTurn = state == null ? 0 : state.turn();
        if (root.isVisible()) loadData();
    }

    public void hide() {
        root.setVisible(false);
        if (menubar != null) {
            menubar.closePage();
        }
    }

    private void loadData() {
        content.getChildren().clear();
        content.getChildren().add(SensorSharingCard.create(snapshot, menubar.getPlayerEmpireId(), humanController));
        for (Empire empire : empires) {
            content.getChildren().add(createDiplomacyBox(empire, empires, relations, proposals));
        }
    }

    private VBox createDiplomacyBox(Empire empire, List<Empire> allEmpires,
                                    List<DiplomaticRelation> diplomaticRelations,
                                    List<DiplomaticProposal> diplomaticProposals) {
        VBox box = new VBox(8);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: rgba(40, 60, 100, 0.6); -fx-background-radius: 6;");

        Text nameText = new Text(empire.name() + " (" + PeopleDisplayNames.race(empire.raceId()) + ")");
        nameText.setFill(Color.LIGHTBLUE);
        nameText.setFont(Font.font("Verdana", FontWeight.BOLD, 16));

        Text postureText = new Text(LocalizationCatalog.format("ui.diplomacy.ideology",
                SocietyDisplayNames.name(empire.societyStructure())));
        postureText.setFill(Color.GAINSBORO);
        postureText.setFont(Font.font("Verdana", 12));

        box.getChildren().addAll(nameText, postureText);

        if (empire.id().equals(menubar.getPlayerEmpireId())) {
            List<DiplomaticProposal> relevantProposals = diplomaticProposals.stream()
                    .filter(proposal -> proposal.sender().equals(DiplomaticParticipant.empire(empire.id()))
                            || proposal.receiver().equals(DiplomaticParticipant.empire(empire.id())))
                    .toList();
            if (!relevantProposals.isEmpty()) {
                Text proposalHeading = new Text(LocalizationCatalog.text("ui.diplomacy.proposals.title"));
                proposalHeading.setFill(Color.WHITE);
                proposalHeading.setFont(Font.font("Verdana", FontWeight.BOLD, 13));
                box.getChildren().add(proposalHeading);
            }
            for (DiplomaticProposal proposal : diplomaticProposals) {
                DiplomaticParticipant player = DiplomaticParticipant.empire(empire.id());
                boolean isSender = player.equals(proposal.sender());
                boolean isReceiver = player.equals(proposal.receiver());
                if (!isSender && !isReceiver) continue;
                DiplomaticParticipant otherParty = isSender ? proposal.receiver() : proposal.sender();
                String otherName = participantName(otherParty, allEmpires);
                if (otherName == null) continue;
                HBox proposalRow = new HBox(8);
                proposalRow.setAlignment(Pos.CENTER_LEFT);
                String status = DiplomaticProposal.STATUS_PENDING.equals(proposal.status())
                        && currentTurn >= proposal.expiresOnTurn()
                        ? DiplomaticProposal.STATUS_EXPIRED : proposal.status();
                Text proposalText = new Text(LocalizationCatalog.format(isSender
                                ? "ui.diplomacy.proposal.sent" : "ui.diplomacy.proposal.received",
                        otherName, proposalTypeName(proposal.proposalType()), proposalStatusName(status)));
                proposalText.setFill(Color.LIGHTGOLDENRODYELLOW);
                proposalRow.getChildren().add(proposalText);
                if (proposal.isPendingAtTurn(currentTurn)) {
                    String tier = diplomacyProcessor.getDiplomaticTier(player, otherParty, relations);
                    if (DiplomacyProcessor.TOTAL_WAR.equalsIgnoreCase(tier)) {
                        proposalText.setText(LocalizationCatalog.format("ui.diplomacy.proposal.accept_unavailable_war",
                                proposalText.getText()));
                        if (isReceiver) {
                            Button rejectButton = new Button(LocalizationCatalog.text("ui.diplomacy.proposal.reject"));
                            rejectButton.setOnAction(e -> stageCommand(ResolveDiplomaticProposalCommand.forReceiver(
                                    proposal.id(), player, false)));
                            proposalRow.getChildren().add(rejectButton);
                        } else {
                            Button withdrawButton = new Button(LocalizationCatalog.text("ui.diplomacy.proposal.withdraw"));
                            withdrawButton.setOnAction(e -> stageCommand(new WithdrawDiplomaticProposalCommand(
                                    proposal.id(), empire.id())));
                            proposalRow.getChildren().add(withdrawButton);
                        }
                    } else if (isReceiver) {
                        boolean highTrustForMilitary = !DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE
                                .equalsIgnoreCase(proposal.proposalType())
                                || com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy
                                .militaryLicenseTrustSatisfied(snapshot, proposal.sender(), proposal.receiver());
                        if (highTrustForMilitary) {
                            Button acceptButton = new Button(LocalizationCatalog.text("ui.diplomacy.proposal.accept"));
                            acceptButton.setOnAction(e -> stageCommand(ResolveDiplomaticProposalCommand.forReceiver(
                                    proposal.id(), player, true)));
                            proposalRow.getChildren().add(acceptButton);
                        } else {
                            proposalText.setText(LocalizationCatalog.format(
                                    "ui.diplomacy.proposal.military_license_trust_required",
                                    proposalText.getText(), tierName(tier)));
                        }
                        Button rejectButton = new Button(LocalizationCatalog.text("ui.diplomacy.proposal.reject"));
                        rejectButton.setOnAction(e -> stageCommand(ResolveDiplomaticProposalCommand.forReceiver(
                                proposal.id(), player, false)));
                        proposalRow.getChildren().add(rejectButton);
                    } else {
                        Button withdrawButton = new Button(LocalizationCatalog.text("ui.diplomacy.proposal.withdraw"));
                        withdrawButton.setOnAction(e -> stageCommand(new WithdrawDiplomaticProposalCommand(
                                proposal.id(), empire.id())));
                        proposalRow.getChildren().add(withdrawButton);
                    }
                } else if (isConstructionLicense(proposal.proposalType())
                        && DiplomaticProposal.STATUS_ACCEPTED.equals(proposal.status())) {
                    String revokeKey = DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE.equalsIgnoreCase(proposal.proposalType())
                            ? "ui.diplomacy.military_construction_license.revoke"
                            : "ui.diplomacy.civilian_construction_license.revoke";
                    Button revoke = new Button(LocalizationCatalog.text(revokeKey));
                    revoke.setOnAction(event -> stageCommand(new RevokeConstructionLicenseCommand(proposal.id(), player)));
                    proposalRow.getChildren().add(revoke);
                }
                box.getChildren().add(proposalRow);
            }
        }

        for (Empire other : allEmpires) {
            if (!other.id().equals(empire.id())) {
                String tier = diplomacyProcessor.getDiplomaticTier(empire.id(), other.id(), diplomaticRelations);
                double discount = getTariffDiscount(empire.id(), other.id(), tier, diplomaticRelations);
                
                HBox row = new HBox(10);
                row.setAlignment(Pos.CENTER_LEFT);

                Text rel = new Text(LocalizationCatalog.format("ui.diplomacy.relation",
                        other.name(), tierName(tier), discount * 100.0));
                rel.setFill(Color.LIGHTSKYBLUE);
                rel.setFont(Font.font("Verdana", 11));

                Button proposeTradeBtn = new Button(LocalizationCatalog.text("ui.diplomacy.propose_trade"));
                proposeTradeBtn.setStyle("-fx-background-color: #27ae60; -fx-text-fill: white; -fx-font-size: 10px;");
                proposeTradeBtn.setOnAction(e -> stageCommand(new ProposeDiplomaticPactCommand(
                        menubar.getPlayerEmpireId(), other.id(), DiplomaticPact.MUTUAL_TRADE_AGREEMENT)));
                Button requestCivilianLicense = new Button(LocalizationCatalog.text(
                        "ui.diplomacy.civilian_construction_license.request"));
                requestCivilianLicense.setOnAction(event -> stageCommand(new ProposeDiplomaticPactCommand(
                        menubar.getPlayerEmpireId(), other.id(), DiplomaticPact.CIVILIAN_CONSTRUCTION_LICENSE)));
                Button requestMilitaryLicense = new Button(LocalizationCatalog.text(
                        "ui.diplomacy.military_construction_license.request"));
                requestMilitaryLicense.setOnAction(event -> stageCommand(new ProposeDiplomaticPactCommand(
                        menubar.getPlayerEmpireId(), other.id(), DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE)));

                Button declareWarBtn = new Button(LocalizationCatalog.text("ui.diplomacy.declare_war"));
                declareWarBtn.setStyle("-fx-background-color: #c0392b; -fx-text-fill: white; -fx-font-size: 10px;");
                declareWarBtn.setOnAction(e -> stageCommand(new DeclareWarCommand(
                        menubar.getPlayerEmpireId(), other.id(), null)));

                Button endWarBtn = new Button(LocalizationCatalog.text("ui.diplomacy.end_war"));
                endWarBtn.setStyle("-fx-background-color: #2980b9; -fx-text-fill: white; -fx-font-size: 10px;");
                endWarBtn.setOnAction(e -> stageCommand(new EndWarCommand(
                        menubar.getPlayerEmpireId(), other.id())));

                row.getChildren().add(rel);
                if (empire.id().equals(menubar.getPlayerEmpireId())) {
                    if (DiplomacyProcessor.TOTAL_WAR.equalsIgnoreCase(tier)) {
                        row.getChildren().add(endWarBtn);
                    } else if (hasPendingProposal(DiplomaticParticipant.empire(empire.id()),
                            DiplomaticParticipant.empire(other.id()), diplomaticProposals, currentTurn)) {
                        Text pending = new Text(LocalizationCatalog.text("ui.diplomacy.proposal.pending"));
                        pending.setFill(Color.LIGHTGOLDENRODYELLOW);
                        row.getChildren().add(pending);
                    } else {
                        row.getChildren().addAll(proposeTradeBtn, requestCivilianLicense, requestMilitaryLicense, declareWarBtn);
                    }
                }
                box.getChildren().add(row);
            }
        }

        if (empire.id().equals(menubar.getPlayerEmpireId())) {
            for (Corporation corporation : independentCorporations) {
                addIndependentCorporationRow(box, empire, corporation, diplomaticProposals);
            }
        }

        return box;
    }

    private void addIndependentCorporationRow(VBox box, Empire playerEmpire, Corporation corporation,
                                               List<DiplomaticProposal> diplomaticProposals) {
        DiplomaticParticipant player = DiplomaticParticipant.empire(playerEmpire.id());
        DiplomaticParticipant corporateParty = DiplomaticParticipant.corporation(corporation.id());
        String tier = diplomacyProcessor.getDiplomaticTier(player, corporateParty, relations);
        VBox entry = new VBox(4);
        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_LEFT);
        Text relation = new Text(LocalizationCatalog.format("ui.diplomacy.independent_relation",
                corporation.name(), tierName(tier)));
        relation.setFill(Color.LIGHTSKYBLUE);
        relation.setFont(Font.font("Verdana", 11));
        row.getChildren().add(relation);
        if (DiplomacyProcessor.TOTAL_WAR.equalsIgnoreCase(tier)) {
            Button endWar = new Button(LocalizationCatalog.text("ui.diplomacy.end_war"));
            endWar.setOnAction(event -> stageCommand(EndWarCommand.forParticipants(player, corporateParty)));
            row.getChildren().add(endWar);
        } else if (hasPendingProposal(player, corporateParty, diplomaticProposals, currentTurn)) {
            Text pending = new Text(LocalizationCatalog.text("ui.diplomacy.proposal.pending"));
            pending.setFill(Color.LIGHTGOLDENRODYELLOW);
            row.getChildren().add(pending);
        } else {
            Button propose = new Button(LocalizationCatalog.text("ui.diplomacy.propose_trade"));
            propose.setOnAction(event -> stageCommand(ProposeDiplomaticPactCommand.forParties(player,
                    corporateParty, DiplomaticPact.MUTUAL_TRADE_AGREEMENT)));
            Button requestCivilianLicense = new Button(LocalizationCatalog.text(
                    "ui.diplomacy.civilian_construction_license.request"));
            requestCivilianLicense.setOnAction(event -> stageCommand(ProposeDiplomaticPactCommand.forParties(
                    player, corporateParty, DiplomaticPact.CIVILIAN_CONSTRUCTION_LICENSE)));
            Button requestMilitaryLicense = new Button(LocalizationCatalog.text(
                    "ui.diplomacy.military_construction_license.request"));
            requestMilitaryLicense.setOnAction(event -> stageCommand(ProposeDiplomaticPactCommand.forParties(
                    player, corporateParty, DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE)));
            Button declareWar = new Button(LocalizationCatalog.text("ui.diplomacy.declare_war"));
            declareWar.setOnAction(event -> stageCommand(DeclareWarCommand.forParticipants(player,
                    corporateParty, null)));
            row.getChildren().add(propose);
            if (!hasAcceptedConstructionLicense(player, corporateParty, DiplomaticPact.CIVILIAN_CONSTRUCTION_LICENSE, diplomaticProposals))
                row.getChildren().add(requestCivilianLicense);
            if (!hasAcceptedConstructionLicense(player, corporateParty, DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE, diplomaticProposals))
                row.getChildren().add(requestMilitaryLicense);
            row.getChildren().add(declareWar);
        }
        Text territory = new Text(LocalizationCatalog.format("ui.diplomacy.independent_territory",
                territoryNames(corporation)));
        territory.setFill(Color.GAINSBORO);
        territory.setFont(Font.font("Verdana", 10));
        territory.setWrappingWidth(680);
        entry.getChildren().addAll(row, territory);
        box.getChildren().add(entry);
    }

    private String territoryNames(Corporation corporation) {
        if (corporation.controlledSystemIds().isEmpty()) {
            return LocalizationCatalog.text("ui.diplomacy.independent_territory.none");
        }
        DiplomaticParticipant corporationParty = DiplomaticParticipant.corporation(corporation.id());
        return corporation.controlledSystemIds().stream()
                .filter(systemId -> corporationParty.equals(ConstructionAccessPolicy.sovereignForSystem(snapshot, systemId)))
                .map(this::systemName)
                .sorted(String.CASE_INSENSITIVE_ORDER).collect(java.util.stream.Collectors.joining(", "));
    }

    private String systemName(String systemId) {
        if (snapshot == null) return systemId;
        return snapshot.solarSystems().stream().filter(system -> system.id().equals(systemId))
                .map(system -> LocalizationCatalog.textOr("system." + system.id() + ".name", system.name()))
                .findFirst().orElse(systemId);
    }

    private String participantName(DiplomaticParticipant participant, List<Empire> allEmpires) {
        if (participant.type() == DiplomaticParticipant.Type.EMPIRE) {
            return allEmpires.stream().filter(empire -> empire.id().equals(participant.id()))
                    .map(Empire::name).findFirst().orElse(null);
        }
        return independentCorporations.stream().filter(corporation -> corporation.id().equals(participant.id()))
                .map(Corporation::name).findFirst().orElse(null);
    }

    private String tierName(String tier) {
        if (tier == null || tier.isBlank()) return LocalizationCatalog.text("ui.diplomacy.unknown_tier");
        return LocalizationCatalog.textOr("ui.diplomacy.tier." + tier.toLowerCase(java.util.Locale.ROOT),
                LocalizationCatalog.text("ui.diplomacy.unknown_tier"));
    }

    private String proposalTypeName(String type) {
        if (type == null || type.isBlank()) return LocalizationCatalog.text("ui.diplomacy.unknown_proposal");
        return LocalizationCatalog.textOr("ui.diplomacy.pact." + type.toLowerCase(java.util.Locale.ROOT),
                LocalizationCatalog.text("ui.diplomacy.unknown_proposal"));
    }

    private String proposalStatusName(String status) {
        if (status == null || status.isBlank()) return LocalizationCatalog.text("ui.diplomacy.proposal.unknown_status");
        return LocalizationCatalog.textOr("ui.diplomacy.proposal.status." + status.toLowerCase(java.util.Locale.ROOT),
                LocalizationCatalog.text("ui.diplomacy.proposal.unknown_status"));
    }

    private boolean hasPendingProposal(DiplomaticParticipant partyA, DiplomaticParticipant partyB,
                                      List<DiplomaticProposal> diplomaticProposals, long turn) {
        return diplomaticProposals.stream().anyMatch(proposal ->
                proposal.isPendingAtTurn(turn)
                        && ((partyA.equals(proposal.sender()) && partyB.equals(proposal.receiver()))
                        || (partyB.equals(proposal.sender()) && partyA.equals(proposal.receiver()))));
    }

    private boolean hasAcceptedConstructionLicense(DiplomaticParticipant sender, DiplomaticParticipant receiver,
                                                    String licenseType,
                                                    List<DiplomaticProposal> diplomaticProposals) {
        return diplomaticProposals.stream().anyMatch(proposal ->
                licenseType.equalsIgnoreCase(proposal.proposalType())
                        && DiplomaticProposal.STATUS_ACCEPTED.equals(proposal.status())
                        && sender.equals(proposal.sender()) && receiver.equals(proposal.receiver()));
    }

    private boolean isConstructionLicense(String type) {
        return DiplomaticPact.CIVILIAN_CONSTRUCTION_LICENSE.equalsIgnoreCase(type)
                || DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE.equalsIgnoreCase(type);
    }

    private void stageCommand(GameCommand command) {
        if (humanController != null) {
            humanController.stageCommand(command);
        }
    }

    private double getTariffDiscount(String empireAId, String empireBId, String tier,
                                     List<DiplomaticRelation> diplomaticRelations) {
        return diplomaticRelations.stream()
                .filter(relation -> (relation.partyA().equals(DiplomaticParticipant.empire(empireAId))
                        && relation.partyB().equals(DiplomaticParticipant.empire(empireBId)))
                        || (relation.partyA().equals(DiplomaticParticipant.empire(empireBId))
                        && relation.partyB().equals(DiplomaticParticipant.empire(empireAId))))
                .mapToDouble(DiplomaticRelation::mutualTariffDiscount)
                .findFirst()
                .orElseGet(() -> diplomacyProcessor.getDefaultTariffDiscount(tier));
    }
}
