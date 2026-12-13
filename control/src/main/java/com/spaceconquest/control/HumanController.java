package com.spaceconquest.control;

import com.spaceconquest.control.command.CommandQueue;
import com.spaceconquest.control.command.GameCommand;
import com.spaceconquest.control.command.CommandOutcome;
import com.spaceconquest.engine.GameState;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.concurrent.CompletableFuture;

/**
 * Human player controller handling UI command dispatch and game state updates.
 */
public class HumanController implements Controller {
    private static final Logger logger = LogManager.getLogger(HumanController.class);
    private final CommandQueue commandQueue;
    private GameState lastObservedState;

    public HumanController() {
        this(new CommandQueue());
    }

    public HumanController(CommandQueue commandQueue) {
        this.commandQueue = commandQueue;
    }

    public CommandQueue getCommandQueue() {
        return commandQueue;
    }

    public GameState getLastObservedState() {
        return lastObservedState;
    }

    public void dispatchCommand(GameCommand command) {
        if (commandQueue != null && command != null) {
            commandQueue.submit(command);
        }
    }

    public void stageCommand(GameCommand command) {
        dispatchCommand(command);
    }

    public CompletableFuture<CommandOutcome> stageTrackedCommand(GameCommand command) {
        return commandQueue == null ? CompletableFuture.completedFuture(CommandOutcome.CANCELLED)
                : commandQueue.submitTracked(command);
    }

    @Override
    public void onGameStateUpdate(GameState state) {
        this.lastObservedState = state;
        if (state != null) {
            state.shipyardLedger().travelIntents().keySet().stream().sorted()
                    .map(com.spaceconquest.control.command.ResumeShipyardTravelCommand::new)
                    .filter(command -> command.validate(state)).forEach(this::dispatchCommand);
            logger.info("Human Controller received update: Turn {} [{}]", state.turn(), state.status());
        }
    }
}
