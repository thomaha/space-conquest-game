package com.spaceconquest.frontend;

import com.spaceconquest.engine.DiplomaticRelation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.governance.DiplomaticParticipant;
import com.spaceconquest.engine.governance.DiplomaticPact;
import com.spaceconquest.engine.governance.DiplomaticProposal;
import com.spaceconquest.engine.governance.DiplomacyProcessor;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class DiplomacyViewWarProposalTest {
    @BeforeAll
    static void startJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Toolkit already initialized.
        }
    }

    @Test
    void receivedProposalCanBeRejectedButNotAcceptedDuringTotalWar() throws Exception {
        var player = empire("terran_confederation");
        var other = empire("other");
        var proposal = proposal(DiplomaticParticipant.empire(other.id()), DiplomaticParticipant.empire(player.id()));
        var state = state(player, other, proposal);

        var buttons = buttonsFor(state);

        assertTrue(hasButton(buttons, "ui.diplomacy.proposal.reject"));
        assertFalse(hasButton(buttons, "ui.diplomacy.proposal.accept"));
    }

    @Test
    void sentProposalCanBeWithdrawnDuringTotalWar() throws Exception {
        var player = empire("terran_confederation");
        var other = empire("other");
        var proposal = proposal(DiplomaticParticipant.empire(player.id()), DiplomaticParticipant.empire(other.id()));
        var state = state(player, other, proposal);

        var buttons = buttonsFor(state);

        assertTrue(hasButton(buttons, "ui.diplomacy.proposal.withdraw"));
        assertFalse(hasButton(buttons, "ui.diplomacy.proposal.accept"));
    }

    @Test
    void militaryLicenseCannotBeAcceptedBeforeCommercialAlliance() throws Exception {
        var player = empire("terran_confederation");
        var other = empire("other");
        var proposal = new DiplomaticProposal("proposal", DiplomaticParticipant.empire(other.id()),
                DiplomaticParticipant.empire(player.id()), DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE,
                100, DiplomaticProposal.STATUS_PENDING);
        var neutral = GameState.builder().turn(1).empires(List.of(player, other))
                .diplomaticProposals(List.of(proposal)).build();

        var buttons = buttonsFor(neutral);

        assertTrue(hasButton(buttons, "ui.diplomacy.proposal.reject"));
        assertFalse(hasButton(buttons, "ui.diplomacy.proposal.accept"));
    }

    private static List<Button> buttonsFor(GameState state) throws Exception {
        return fx(() -> {
            var menubar = new Menubar();
            var view = new DiplomacyView(menubar);
            view.initializeAfterConstruction();
            view.setHumanController(menubar.getHumanController());
            view.updateData(state);
            view.show();
            var scroll = view.getRoot().getChildren().stream().filter(ScrollPane.class::isInstance)
                    .map(ScrollPane.class::cast).findFirst().orElseThrow();
            return descendants(scroll.getContent()).stream().filter(Button.class::isInstance)
                    .map(Button.class::cast).toList();
        });
    }

    private static List<Node> descendants(Node root) {
        var result = new ArrayList<Node>();
        result.add(root);
        if (root instanceof Parent parent) parent.getChildrenUnmodifiable().forEach(child -> result.addAll(descendants(child)));
        return result;
    }

    private static boolean hasButton(List<Button> buttons, String localizationKey) {
        String text = LocalizationCatalog.text(localizationKey);
        return buttons.stream().anyMatch(button -> text.equals(button.getText()));
    }

    private static GameState state(Empire player, Empire other, DiplomaticProposal proposal) {
        var war = new DiplomaticRelation(player.id(), other.id(), DiplomacyProcessor.TOTAL_WAR, 0);
        return GameState.builder().turn(1).empires(List.of(player, other))
                .diplomaticRelations(List.of(war)).diplomaticProposals(List.of(proposal)).build();
    }

    private static DiplomaticProposal proposal(DiplomaticParticipant sender, DiplomaticParticipant receiver) {
        return new DiplomaticProposal("proposal", sender, receiver, DiplomaticPact.CONSTRUCTION_LICENSE,
                100, DiplomaticProposal.STATUS_PENDING);
    }

    private static Empire empire(String id) {
        return new Empire(id, id, "human", "Individualist", 1_000, 0,
                List.of(), List.of(), Map.of(), List.of(), List.of());
    }

    private static <T> T fx(Callable<T> work) throws Exception {
        var task = new FutureTask<>(work);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }
}
