package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.CourierArrivalProcessor;
import com.spaceconquest.engine.CourierShip;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustrialFacility;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FinancialDebtProcessorLedgerTest {
    @Test
    void investmentPaymentDebitsCashAndCapitalizesTheSameAmount() {
        FinancialDebtLedger ledger = FinancialDebtLedger.empty()
                .recordInvestmentPayment("CORPORATION", "company", 125, 1, "factory");
        FinancialPostingBatch batch = ledger.journal().getFirst();

        assertEquals("INVESTMENT_PAYMENT", batch.eventType());
        assertEquals(125, amount(batch, "CORPORATION", "company", "CASH", true), 1e-9);
        assertEquals(125, amount(batch, "CORPORATION", "company", "CAPITALIZED_INVESTMENT", false), 1e-9);
        assertEquals(totalDebits(batch), totalCredits(batch), 1e-9);
    }

    @Test
    void courierRemittancePostsOnlyWhenItArrivesOrIsLost() {
        Empire empire = empire("government", 0);
        CourierShip arriving = new CourierShip("courier_tax_earth_1", empire.id(), 40,
                "sol", "alpha", 1, false);
        var arrival = new CourierArrivalProcessor().advance(List.of(arriving), List.of(empire), List.of());
        assertEquals(40, arrival.empires().getFirst().treasuryCredits(), 1e-9);
        FinancialDebtLedger settled = FinancialDebtLedger.empty()
                .recordCourierSettlements(List.of(arriving), arrival.couriers(), 2);
        FinancialPostingBatch arrivalBatch = settled.journal().getFirst();
        assertEquals("COURIER_SETTLEMENT", arrivalBatch.eventType());
        assertEquals(40, amount(arrivalBatch, "EMPIRE", empire.id(), "CASH", false), 1e-9);
        assertEquals(40, amount(arrivalBatch, "EMPIRE", empire.id(), "CASH_IN_TRANSIT", true), 1e-9);

        CourierShip delayed = new CourierShip("courier_tax_earth_2", empire.id(), 70,
                "sol", "alpha", 3, false);
        var inFlight = new CourierArrivalProcessor().advance(List.of(delayed), List.of(empire), List.of());
        FinancialDebtLedger unchanged = settled.recordCourierSettlements(List.of(delayed), inFlight.couriers(), 2);
        assertEquals(settled, unchanged, "in-flight remittance must not settle early");

        CourierShip intercepted = new CourierShip("courier_tax_earth_3", empire.id(), 25,
                "sol", "alpha", 3, true);
        FinancialDebtLedger lost = settled.recordCourierSettlements(List.of(intercepted), List.of(), 2);
        FinancialPostingBatch lossBatch = lost.journal().getLast();
        assertEquals("COURIER_SETTLEMENT", lossBatch.eventType());
        assertEquals(25, amount(lossBatch, "EMPIRE", empire.id(), "COURIER_LOSS_EXPENSE", false), 1e-9);
        assertEquals(25, amount(lossBatch, "EMPIRE", empire.id(), "CASH_IN_TRANSIT", true), 1e-9);
    }

    @Test
    void loanInterestAndRepaymentMatchCashAndLedgerPostings() {
        GameState opening = GameState.builder()
                .turn(1)
                .empires(List.of(empire("lender", 10_000)))
                .corporations(List.of(corporation("borrower", 50)))
                .industrialFacilities(List.of(new IndustrialFacility("borrower-factory", "earth",
                        "consumer_goods_mfg", "borrower", IndustrialFacility.PRIVATE_CORPORATE,
                        1, 0, "industrial_worker", false, 0.0)))
                .build();
        FinancialDebtProcessor processor = new FinancialDebtProcessor();

        GameState originated = processor.issueInvestmentLoan(opening, "CORPORATION", "borrower",
                "EMPIRE", "lender", "factory", 2_000, 0.10);
        assertEquals(2_050, originated.corporations().getFirst().liquidCapitalReserves(), 1e-9);
        assertEquals(8_000, originated.empires().getFirst().treasuryCredits(), 1e-9);
        assertEquals("LOAN_ORIGINATION", originated.financialDebtLedger().journal().getFirst().eventType());

        GameState interestPaid = processor.settleInterest(originated, 366);
        double annualInterest = 2_000 * 0.10 * 365 / 365.25;
        assertEquals(2_050 - annualInterest, interestPaid.corporations().getFirst().liquidCapitalReserves(), 1e-9);
        assertEquals(8_000 + annualInterest, interestPaid.empires().getFirst().treasuryCredits(), 1e-9);
        assertEquals(2_000, interestPaid.financialDebtLedger().instruments().getFirst().principalCredits(), 1e-9);
        assertEquals(0, interestPaid.financialDebtLedger().instruments().getFirst().accruedInterestCredits(), 1e-9);

        GameState repaid = processor.repay(interestPaid, interestPaid.financialDebtLedger()
                .instruments().getFirst().id(), "CORPORATION", "borrower", 50);
        assertEquals(2_000 - annualInterest, repaid.corporations().getFirst().liquidCapitalReserves(), 1e-9);
        assertEquals(8_050 + annualInterest, repaid.empires().getFirst().treasuryCredits(), 1e-9);
        assertEquals(1_950, repaid.financialDebtLedger().instruments().getFirst().principalCredits(), 1e-9);
        assertEquals(List.of("LOAN_ORIGINATION", "INTEREST_ACCRUAL", "INTEREST_PAYMENT", "DEBT_REPAYMENT"),
                repaid.financialDebtLedger().journal().stream().map(FinancialPostingBatch::eventType).toList());
        assertEquals(4, repaid.financialDebtLedger().journal().size());
        for (FinancialPostingBatch batch : repaid.financialDebtLedger().journal())
            assertEquals(totalDebits(batch), totalCredits(batch), 1e-9, batch.eventType());

        FinancialPostingBatch interest = repaid.financialDebtLedger().journal().get(2);
        assertEquals(annualInterest, amount(interest, "CORPORATION", "borrower", "CASH", true), 1e-9);
        assertEquals(annualInterest, amount(interest, "EMPIRE", "lender", "CASH", false), 1e-9);
        FinancialPostingBatch principal = repaid.financialDebtLedger().journal().get(3);
        assertEquals(50, amount(principal, "CORPORATION", "borrower", "CASH", true), 1e-9);
        assertEquals(50, amount(principal, "EMPIRE", "lender", "CASH", false), 1e-9);
    }

    private Empire empire(String id, double cash) {
        return new Empire(id, id, "human", "Democracy", cash, 0, List.of(), List.of(), Map.of(),
                List.of(), List.of());
    }

    private Corporation corporation(String id, double cash) {
        return new Corporation(id, id, "lender", "earth", "INDUSTRY", cash,
                List.of(), List.of(), List.of());
    }

    private double totalDebits(FinancialPostingBatch batch) {
        return batch.postings().stream().mapToDouble(FinancialPosting::debitCredits).sum();
    }

    private double totalCredits(FinancialPostingBatch batch) {
        return batch.postings().stream().mapToDouble(FinancialPosting::creditCredits).sum();
    }

    private double amount(FinancialPostingBatch batch, String type, String id, String account, boolean credit) {
        return batch.postings().stream().filter(posting -> posting.accountType().equals(type)
                        && posting.accountId().equals(id) && posting.accountClass().equals(account))
                .mapToDouble(posting -> credit ? posting.creditCredits() : posting.debitCredits()).sum();
    }
}
