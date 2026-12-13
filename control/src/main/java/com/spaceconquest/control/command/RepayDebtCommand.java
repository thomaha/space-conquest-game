package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.FinancialDebtProcessor;

/** Stages a partial or full repayment by the recorded borrower to its named creditor. */
public record RepayDebtCommand(String instrumentId, String borrowerType, String borrowerId,
                               double requestedCredits) implements GameCommand {
    private static final FinancialDebtProcessor FINANCE = new FinancialDebtProcessor();

    @Override
    public boolean validate(GameState state) {
        return FINANCE.canRepay(state, instrumentId, borrowerType, borrowerId, requestedCredits);
    }

    @Override
    public GameState apply(GameState state) {
        return FINANCE.repay(state, instrumentId, borrowerType, borrowerId, requestedCredits);
    }
}
