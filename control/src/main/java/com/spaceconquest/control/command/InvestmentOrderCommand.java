package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;

/** An investment action that can be atomically paired with its financing. */
public interface InvestmentOrderCommand extends GameCommand {
    boolean belongsTo(GameState state, String ownerType, String ownerId);
}
