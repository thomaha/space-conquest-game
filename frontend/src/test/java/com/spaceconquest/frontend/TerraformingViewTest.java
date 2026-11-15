package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.CommandQueue;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SpaceConquestEngine;
import com.spaceconquest.engine.terraforming.TerraformingTechnology;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.Scene;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.concurrent.FutureTask;

import static org.junit.jupiter.api.Assertions.*;

class TerraformingViewTest {
    @BeforeAll
    static void startJavaFx() {
        try { Platform.startup(() -> {}); }
        catch (IllegalStateException alreadyStarted) { /* Toolkit is shared across frontend tests. */ }
    }

    @Test
    void contextualControlsTargetSelectedPlanetAndRequireResearch() throws Exception {
        GameState base = SpaceConquestEngine.fromSolScenario().getGameState();
        GameState researched = withGeoengineeringResearch(base, true);
        GameState unresearched = withGeoengineeringResearch(base, false);
        fx(() -> {
            var view = new TerraformingView(null);
            view.setPlayerEmpireId("terran_confederation");
            view.setHumanController(new HumanController(new CommandQueue()));
            view.initializeAfterConstruction();
            new Scene(view.getRoot());
            view.showForPlanet(researched, "mars");
            view.getRoot().applyCss();
            assertEquals("Mars", ((Label) view.getRoot().lookup("#terraforming-target-name")).getText());
            assertFalse(((Button) view.getRoot().lookup("#terraforming-start-button")).isDisabled());
            view.showForPlanet(unresearched, "mars");
            assertTrue(((Button) view.getRoot().lookup("#terraforming-start-button")).isDisabled());
        });
    }

    private static GameState withGeoengineeringResearch(GameState state, boolean researched) {
        var empires = state.empires().stream().map(empire -> {
            if (!"terran_confederation".equals(empire.id())) return empire;
            var technologies = new ArrayList<>(empire.unlockedTechIds());
            technologies.remove(TerraformingTechnology.TECHNOLOGY_ID);
            if (researched) technologies.add(TerraformingTechnology.TECHNOLOGY_ID);
            return new Empire(empire.id(), empire.name(), empire.raceId(), empire.societyStructure(),
                    empire.treasuryCredits(), empire.corporateTaxRate(), empire.controlledSystemIds(),
                    empire.ministries(), empire.systemGovernorAssignments(), technologies,
                    empire.activeShipDesignIds());
        }).toList();
        return state.toBuilder().empires(empires).build();
    }

    private static void fx(Runnable action) throws Exception {
        var task = new FutureTask<>(action, null);
        Platform.runLater(task);
        task.get();
    }
}
