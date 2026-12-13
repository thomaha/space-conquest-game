package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.InvestmentCreditPolicy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Valid loan sources whose existing cash can fund one specific purchase. */
public final class InvestmentLoanOffers {
    public record Offer(String creditorType, String creditorId, String creditorName,
                        double availableCredits, InvestmentLoanCommand command) {}

    private InvestmentLoanOffers() {}

    public static List<Offer> forPurchase(GameState state, String borrowerType, String borrowerId,
                                          String purpose, double principal,
                                          InvestmentOrderCommand purchase) {
        if (state == null || borrowerType == null || borrowerId == null || purchase == null
                || !Double.isFinite(principal) || principal <= 0.0) return List.of();
        double rate = InvestmentCreditPolicy.current().standardAnnualInterestRate();
        List<Offer> offers = new ArrayList<>();
        state.empires().stream().filter(empire -> !("EMPIRE".equals(borrowerType)
                        && borrowerId.equals(empire.id())) && empire.treasuryCredits() >= principal)
                .forEach(empire -> addIfValid(offers, state, borrowerType, borrowerId, "EMPIRE",
                        empire.id(), empire.name(), empire.treasuryCredits(), purpose, principal, rate, purchase));
        state.corporations().stream().filter(corporation -> !("CORPORATION".equals(borrowerType)
                        && borrowerId.equals(corporation.id())) && corporation.liquidCapitalReserves() >= principal)
                .forEach(corporation -> addIfValid(offers, state, borrowerType, borrowerId, "CORPORATION",
                        corporation.id(), corporation.name(), corporation.liquidCapitalReserves(), purpose,
                        principal, rate, purchase));
        return offers.stream().sorted(Comparator.comparing(Offer::creditorName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Offer::creditorType).thenComparing(Offer::creditorId)).toList();
    }

    private static void addIfValid(List<Offer> offers, GameState state, String borrowerType, String borrowerId,
                                   String creditorType, String creditorId, String creditorName,
                                   double available, String purpose, double principal, double rate,
                                   InvestmentOrderCommand purchase) {
        var command = new InvestmentLoanCommand(borrowerType, borrowerId, creditorType, creditorId,
                purpose, principal, rate, purchase);
        if (command.validate(state))
            offers.add(new Offer(creditorType, creditorId, creditorName, available, command));
    }
}
