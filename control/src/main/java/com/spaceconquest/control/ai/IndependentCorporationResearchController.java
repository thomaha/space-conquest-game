package com.spaceconquest.control.ai;

import com.spaceconquest.control.Controller;
import com.spaceconquest.control.command.CommandQueue;
import com.spaceconquest.engine.GameState;

/** Stages autonomous research decisions for sovereign independent corporations. */
public final class IndependentCorporationResearchController implements Controller {
    private final CommandQueue commands;

    public IndependentCorporationResearchController(CommandQueue commands) {
        this.commands = commands;
    }

    @Override
    public void onGameStateUpdate(GameState state) {
        if (state == null || commands == null) return;
        state.corporations().stream().filter(corporation -> corporation.isIndependentNation())
                .flatMap(corporation -> IndependentCorporationResearchPlanner.plan(state, corporation).stream())
                .forEach(commands::submit);
    }
}
