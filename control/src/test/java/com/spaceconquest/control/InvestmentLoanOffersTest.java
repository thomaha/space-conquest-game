package com.spaceconquest.control;

import com.spaceconquest.control.command.InvestmentLoanOffers;
import com.spaceconquest.control.command.InvestmentOrderCommand;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InvestmentLoanOffersTest {
    @Test
    void offersFundPurchaseFromExistingLenderCashAndApplyAtomically() {
        var borrower = empire("borrower", 20.0);
        var lender = empire("lender", 200.0);
        var tooSmall = empire("too_small", 79.0);
        var state = GameState.builder().empires(List.of(borrower, lender, tooSmall)).build();
        InvestmentOrderCommand purchase = new TestPurchase("borrower", 100.0);

        var offers = InvestmentLoanOffers.forPurchase(state, "EMPIRE", "borrower",
                "test_purchase", 80.0, purchase);

        assertEquals(1, offers.size());
        assertEquals("lender", offers.getFirst().creditorId());
        assertEquals(200.0, offers.getFirst().availableCredits());
        var completed = offers.getFirst().command().apply(state);
        assertEquals(0.0, cash(completed, "borrower"), 1e-6);
        assertEquals(120.0, cash(completed, "lender"), 1e-6);
        assertEquals(1, completed.financialDebtLedger().instruments().size());
        assertEquals(80.0, completed.financialDebtLedger().instruments().getFirst().principalCredits(), 1e-6);
    }

    @Test
    void doesNotOfferLoanWhenNoSingleLenderCanCoverTheShortfall() {
        var state = GameState.builder().empires(List.of(empire("borrower", 0.0),
                empire("lender_a", 40.0), empire("lender_b", 40.0))).build();

        var offers = InvestmentLoanOffers.forPurchase(state, "EMPIRE", "borrower",
                "test_purchase", 80.0, new TestPurchase("borrower", 80.0));

        assertTrue(offers.isEmpty());
    }

    @Test
    void corporationCanBeSelectedAsLenderAndItsCashIsActuallyTransferred() {
        var corporation = new Corporation("company", "Company", "borrower", "world", "INDUSTRY",
                125.0, List.of(), List.of(), List.of());
        var state = GameState.builder().empires(List.of(empire("borrower", 0.0)))
                .corporations(List.of(corporation)).build();

        var offers = InvestmentLoanOffers.forPurchase(state, "EMPIRE", "borrower",
                "test_purchase", 100.0, new TestPurchase("borrower", 100.0));

        assertEquals(1, offers.size());
        assertEquals("CORPORATION", offers.getFirst().creditorType());
        assertEquals("company", offers.getFirst().creditorId());
        var completed = offers.getFirst().command().apply(state);
        assertEquals(0.0, cash(completed, "borrower"), 1e-6);
        assertEquals(25.0, completed.corporations().getFirst().liquidCapitalReserves(), 1e-6);
    }

    private Empire empire(String id, double cash) {
        return new Empire(id, id, "human", "Individualist", cash, 0.0,
                List.of(), List.of(), Map.of(), List.of(), List.of());
    }

    private double cash(GameState state, String id) {
        return state.empires().stream().filter(empire -> id.equals(empire.id()))
                .mapToDouble(Empire::treasuryCredits).findFirst().orElseThrow();
    }

    private record TestPurchase(String empireId, double price) implements InvestmentOrderCommand {
        @Override
        public boolean validate(GameState state) {
            return state != null && state.empires().stream().anyMatch(empire ->
                    empireId.equals(empire.id()) && empire.treasuryCredits() >= price);
        }

        @Override
        public GameState apply(GameState state) {
            if (!validate(state)) return state;
            var empires = state.empires().stream().map(empire -> empireId.equals(empire.id())
                    ? new Empire(empire.id(), empire.name(), empire.raceId(), empire.societyStructure(),
                    empire.treasuryCredits() - price, empire.corporateTaxRate(), empire.controlledSystemIds(),
                    empire.ministries(), empire.systemGovernorAssignments(), empire.unlockedTechIds(),
                    empire.activeShipDesignIds(), empire.corporateInterestExpenseDeductibility())
                    : empire).toList();
            return state.withEmpires(empires);
        }

        @Override
        public boolean belongsTo(GameState state, String ownerType, String ownerId) {
            return "EMPIRE".equals(ownerType) && empireId.equals(ownerId)
                    && state.empires().stream().anyMatch(empire -> empireId.equals(empire.id()));
        }
    }
}
