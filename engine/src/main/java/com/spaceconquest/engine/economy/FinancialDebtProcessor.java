package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Accrues contract interest and settles affordable interest between named empire and corporate accounts. */
public final class FinancialDebtProcessor {
    private static final String EMPIRE = "EMPIRE";
    private static final String CORPORATION = "CORPORATION";

    public boolean canIssueInvestmentLoan(GameState state, String borrowerType, String borrowerId,
                                          String creditorType, String creditorId, String purpose,
                                          double principal, double annualInterestRate) {
        if (state == null || !partyExists(borrowerType, borrowerId, indexEmpires(state.empires()),
                indexCorporations(state.corporations()))
                || !partyExists(creditorType, creditorId, indexEmpires(state.empires()),
                indexCorporations(state.corporations()))
                || borrowerType.equals(creditorType) && borrowerId.equals(creditorId)
                || purpose == null || purpose.isBlank() || !Double.isFinite(principal) || principal <= 0.0
                || !Double.isFinite(annualInterestRate) || annualInterestRate <= 0.0) return false;
        DebtInstrument compatible = compatibleInstrument(state, borrowerType, borrowerId, creditorType,
                creditorId, purpose, annualInterestRate);
        if (compatible == null
                && principal + 1e-9 < InvestmentCreditPolicy.current().minimumInitialLoanCredits()) return false;
        if (CORPORATION.equals(borrowerType)) {
            Corporation borrower = state.corporations().stream()
                    .filter(corporation -> corporation.id().equals(borrowerId)).findFirst().orElse(null);
            if (borrower == null) return false;
            CorporateValuation.Valuation valuation = CorporateValuation.value(state, borrower);
            if (valuation.netWorthCredits() <= 0.0
                    || principal > valuation.securedCollateralCredits() + 1e-9) return false;
        }
        return cash(creditorType, creditorId, state.empires(), state.corporations(),
                indexEmpires(state.empires()), indexCorporations(state.corporations())) >= principal;
    }

    /** Transfers existing lender funds and records an investment loan for a corporation or empire. */
    public GameState issueInvestmentLoan(GameState state, String borrowerType, String borrowerId,
                                         String creditorType, String creditorId, String purpose,
                                         double principal, double annualInterestRate) {
        if (!canIssueInvestmentLoan(state, borrowerType, borrowerId, creditorType, creditorId,
                purpose, principal, annualInterestRate)) return state;
        List<Empire> empires = new ArrayList<>(state.empires());
        List<Corporation> corporations = new ArrayList<>(state.corporations());
        Map<String, Integer> empireIndexes = indexEmpires(empires);
        Map<String, Integer> corporationIndexes = indexCorporations(corporations);
        transfer(creditorType, creditorId, borrowerType, borrowerId, principal,
                empires, corporations, empireIndexes, corporationIndexes);
        var ledger = state.financialDebtLedger();
        DebtInstrument compatible = compatibleInstrument(state, borrowerType, borrowerId, creditorType,
                creditorId, purpose, annualInterestRate);
        if (compatible != null) {
            ledger = ledger.addAdvance(compatible.id(), principal, state.turn());
        } else {
            String id = "investment_loan_" + state.turn() + "_" + ledger.instruments().size();
            ledger = ledger.add(new DebtInstrument(id, borrowerType, borrowerId, creditorType, creditorId,
                    purpose, principal, annualInterestRate, 0.0, state.turn(), state.turn()));
        }
        return state.toBuilder().empires(empires).corporations(corporations).financialDebtLedger(ledger).build();
    }

    private DebtInstrument compatibleInstrument(GameState state, String borrowerType, String borrowerId,
            String creditorType, String creditorId, String purpose, double annualInterestRate) {
        return state.financialDebtLedger().instruments().stream()
                .filter(debt -> debt.principalCredits() > 0.0 || debt.accruedInterestCredits() > 0.0)
                .filter(debt -> debt.borrowerType().equals(borrowerType)
                        && debt.borrowerId().equals(borrowerId)
                        && debt.creditorType().equals(creditorType)
                        && debt.creditorId().equals(creditorId)
                        && debt.purpose().equals(purpose)
                        && Double.compare(debt.annualInterestRate(), annualInterestRate) == 0)
                .findFirst().orElse(null);
    }

    public GameState settleInterest(GameState state, long turn) {
        List<Empire> empires = new ArrayList<>(state.empires());
        List<Corporation> corporations = new ArrayList<>(state.corporations());
        var debtLedger = state.financialDebtLedger().accrueThrough(turn);
        List<DebtInstrument> debts = new ArrayList<>(debtLedger.instruments());
        Map<String, Integer> empireIndexes = indexEmpires(empires);
        Map<String, Integer> corporationIndexes = indexCorporations(corporations);
        debts.sort(Comparator.comparing(DebtInstrument::id));
        Map<Party, List<Integer>> claimsByBorrower = indexPayableInterest(debts, empireIndexes, corporationIndexes);
        for (var entry : claimsByBorrower.entrySet()) debtLedger = settleBorrowerInterest(entry.getKey(),
                entry.getValue(), debts, debtLedger, turn, empires, corporations, empireIndexes, corporationIndexes);
        return state.toBuilder().empires(empires).corporations(corporations)
                .financialDebtLedger(debtLedger.withInstruments(debts)).build();
    }

    private Map<Party, List<Integer>> indexPayableInterest(List<DebtInstrument> debts,
                                                            Map<String, Integer> empireIndexes,
                                                            Map<String, Integer> corporationIndexes) {
        Map<Party, List<Integer>> grouped = new LinkedHashMap<>();
        for (int i = 0; i < debts.size(); i++) {
            DebtInstrument debt = debts.get(i);
            if (debt.accruedInterestCredits() <= 0.0 || !partyExists(debt.creditorType(), debt.creditorId(),
                    empireIndexes, corporationIndexes)) continue;
            Party borrower = new Party(debt.borrowerType(), debt.borrowerId());
            grouped.computeIfAbsent(borrower, ignored -> new ArrayList<>()).add(i);
        }
        return grouped;
    }

    private com.spaceconquest.engine.economy.FinancialDebtLedger settleBorrowerInterest(
            Party borrower, List<Integer> debtIndexes, List<DebtInstrument> debts,
            com.spaceconquest.engine.economy.FinancialDebtLedger ledger, long turn,
            List<Empire> empires, List<Corporation> corporations,
            Map<String, Integer> empireIndexes, Map<String, Integer> corporationIndexes) {
        double totalInterest = debtIndexes.stream().mapToDouble(index ->
                debts.get(index).accruedInterestCredits()).sum();
        double available = cash(borrower.type(), borrower.id(), empires, corporations,
                empireIndexes, corporationIndexes);
        double paymentBudget = Math.min(available, totalInterest);
        if (paymentBudget <= 0.0 || totalInterest <= 0.0) return ledger;
        double remainingBudget = paymentBudget;
        for (int position = 0; position < debtIndexes.size(); position++) {
            int debtIndex = debtIndexes.get(position);
            DebtInstrument debt = debts.get(debtIndex);
            double payment = position == debtIndexes.size() - 1 ? remainingBudget
                    : paymentBudget * debt.accruedInterestCredits() / totalInterest;
            payment = Math.min(debt.accruedInterestCredits(), Math.max(0.0, payment));
            if (payment <= 0.0) continue;
            transfer(borrower.type(), borrower.id(), debt.creditorType(), debt.creditorId(), payment,
                    empires, corporations, empireIndexes, corporationIndexes);
            debts.set(debtIndex, debt.repay(payment).remaining());
            ledger = ledger.settleInterest(debt.id(), payment, turn);
            remainingBudget -= payment;
        }
        return ledger;
    }

    private record Party(String type, String id) {}

    public boolean canRepay(GameState state, String instrumentId, String borrowerType,
                            String borrowerId, double requestedCredits) {
        if (state == null || instrumentId == null || !Double.isFinite(requestedCredits) || requestedCredits <= 0.0)
            return false;
        DebtInstrument debt = state.financialDebtLedger().instruments().stream()
                .filter(item -> instrumentId.equals(item.id())).findFirst().orElse(null);
        if (debt == null || !debt.borrowerType().equals(borrowerType) || !debt.borrowerId().equals(borrowerId)) return false;
        Map<String, Integer> empireIndexes = indexEmpires(state.empires());
        Map<String, Integer> corporationIndexes = indexCorporations(state.corporations());
        double due = debt.principalCredits() + debt.accruedInterestCredits();
        return partyExists(debt.creditorType(), debt.creditorId(), empireIndexes, corporationIndexes)
                && Math.min(requestedCredits, Math.min(due, cash(borrowerType, borrowerId,
                state.empires(), state.corporations(), empireIndexes, corporationIndexes))) > 0.0;
    }

    /** Repays accrued interest first and then principal, transferring only the amount actually due. */
    public GameState repay(GameState state, String instrumentId, String borrowerType,
                           String borrowerId, double requestedCredits) {
        if (!canRepay(state, instrumentId, borrowerType, borrowerId, requestedCredits)) return state;
        DebtInstrument debt = state.financialDebtLedger().instruments().stream()
                .filter(item -> instrumentId.equals(item.id())).findFirst().orElseThrow();
        Map<String, Integer> currentEmpireIndexes = indexEmpires(state.empires());
        Map<String, Integer> currentCorporationIndexes = indexCorporations(state.corporations());
        double available = cash(borrowerType, borrowerId, state.empires(), state.corporations(),
                currentEmpireIndexes, currentCorporationIndexes);
        double due = debt.principalCredits() + debt.accruedInterestCredits();
        double actualPayment = Math.min(requestedCredits, Math.min(available, due));
        var result = state.financialDebtLedger().repay(instrumentId, actualPayment);
        double paid = result.interestPaidCredits() + result.principalPaidCredits();
        List<Empire> empires = new ArrayList<>(state.empires());
        List<Corporation> corporations = new ArrayList<>(state.corporations());
        Map<String, Integer> empireIndexes = indexEmpires(empires);
        Map<String, Integer> corporationIndexes = indexCorporations(corporations);
        transfer(borrowerType, borrowerId, debt.creditorType(), debt.creditorId(), paid,
                empires, corporations, empireIndexes, corporationIndexes);
        return state.toBuilder().empires(empires).corporations(corporations)
                .financialDebtLedger(result.ledger()).build();
    }

    private Map<String, Integer> indexEmpires(List<Empire> empires) {
        Map<String, Integer> indexes = new HashMap<>();
        for (int i = 0; i < empires.size(); i++) indexes.put(empires.get(i).id(), i);
        return indexes;
    }

    private Map<String, Integer> indexCorporations(List<Corporation> corporations) {
        Map<String, Integer> indexes = new HashMap<>();
        for (int i = 0; i < corporations.size(); i++) indexes.put(corporations.get(i).id(), i);
        return indexes;
    }

    private double cash(String type, String id, List<Empire> empires, List<Corporation> corporations,
                        Map<String, Integer> empireIndexes, Map<String, Integer> corporationIndexes) {
        if (EMPIRE.equals(type)) {
            Integer index = empireIndexes.get(id);
            return index == null ? 0.0 : Math.max(0.0, empires.get(index).treasuryCredits());
        }
        if (CORPORATION.equals(type)) {
            Integer index = corporationIndexes.get(id);
            return index == null ? 0.0 : Math.max(0.0, corporations.get(index).liquidCapitalReserves());
        }
        return 0.0;
    }

    private boolean partyExists(String type, String id, Map<String, Integer> empireIndexes,
                                Map<String, Integer> corporationIndexes) {
        return EMPIRE.equals(type) ? empireIndexes.containsKey(id)
                : CORPORATION.equals(type) && corporationIndexes.containsKey(id);
    }

    private void transfer(String borrowerType, String borrowerId, String creditorType, String creditorId,
                          double credits, List<Empire> empires, List<Corporation> corporations,
                          Map<String, Integer> empireIndexes, Map<String, Integer> corporationIndexes) {
        adjust(borrowerType, borrowerId, -credits, empires, corporations, empireIndexes, corporationIndexes);
        adjust(creditorType, creditorId, credits, empires, corporations, empireIndexes, corporationIndexes);
    }

    private void adjust(String type, String id, double delta, List<Empire> empires,
                        List<Corporation> corporations, Map<String, Integer> empireIndexes,
                        Map<String, Integer> corporationIndexes) {
        if (EMPIRE.equals(type)) {
            int index = empireIndexes.get(id);
            Empire old = empires.get(index);
            empires.set(index, new Empire(old.id(), old.name(), old.raceId(), old.societyStructure(),
                    Math.max(0.0, old.treasuryCredits() + delta), old.corporateTaxRate(),
                    old.controlledSystemIds(), old.ministries(), old.systemGovernorAssignments(),
                    old.unlockedTechIds(), old.activeShipDesignIds(), old.corporateInterestExpenseDeductibility()));
            return;
        }
        int index = corporationIndexes.get(id);
        Corporation old = corporations.get(index);
        corporations.set(index, new Corporation(old.id(), old.name(), old.empireId(),
                old.headquartersEntityId(), old.marketOrientation(),
                Math.max(0.0, old.liquidCapitalReserves() + delta), old.ownedFacilityIds(),
                old.ownedShipIds(), old.claimedVeinIds(), old.controlledSystemIds()));
    }
}
