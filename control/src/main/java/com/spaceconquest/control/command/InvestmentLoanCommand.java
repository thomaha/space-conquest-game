package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.FinancialDebtProcessor;

/** Stages an explicitly priced investment loan between existing empire or corporation treasuries. */
public record InvestmentLoanCommand(
        String borrowerType,
        String borrowerId,
        String creditorType,
        String creditorId,
        String investmentPurpose,
        double principalCredits,
        double annualInterestRate,
        InvestmentOrderCommand investmentOrder
) implements GameCommand {
    private static final FinancialDebtProcessor FINANCE = new FinancialDebtProcessor();

    @Override
    public boolean validate(GameState state) {
        if (state == null || investmentOrder == null || !investmentOrder.belongsTo(state, borrowerType, borrowerId)
                || !FINANCE.canIssueInvestmentLoan(state, borrowerType, borrowerId, creditorType,
                creditorId, investmentPurpose, principalCredits, annualInterestRate)) return false;
        GameState financed = FINANCE.issueInvestmentLoan(state, borrowerType, borrowerId, creditorType,
                creditorId, investmentPurpose, principalCredits, annualInterestRate);
        if (!investmentOrder.validate(financed)) return false;
        GameState invested = investmentOrder.apply(financed);
        return borrowerCash(invested) <= borrowerCash(state) + 1e-6;
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        GameState financed = FINANCE.issueInvestmentLoan(state, borrowerType, borrowerId, creditorType,
                creditorId, investmentPurpose, principalCredits, annualInterestRate);
        return investmentOrder.apply(financed);
    }

    private double borrowerCash(GameState state) {
        if ("EMPIRE".equals(borrowerType)) {
            return state.empires().stream().filter(empire -> borrowerId.equals(empire.id()))
                    .mapToDouble(com.spaceconquest.engine.Empire::treasuryCredits).findFirst().orElse(0.0);
        }
        return state.corporations().stream().filter(corporation -> borrowerId.equals(corporation.id()))
                .mapToDouble(com.spaceconquest.engine.Corporation::liquidCapitalReserves).findFirst().orElse(0.0);
    }
}
