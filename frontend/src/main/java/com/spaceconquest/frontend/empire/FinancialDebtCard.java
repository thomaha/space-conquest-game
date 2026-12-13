package com.spaceconquest.frontend.empire;

import com.spaceconquest.control.command.RepayDebtCommand;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.DebtInstrument;
import com.spaceconquest.frontend.LocalizationCatalog;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

import java.util.List;

/** Shows saved interest-bearing contracts for the player's empire and its corporations. */
final class FinancialDebtCard {
    private FinancialDebtCard() {}

    static VBox create(EmpireView parent, Empire empire) {
        VBox card = new VBox(8);
        card.setPadding(new Insets(12));
        card.setStyle("-fx-background-color: rgba(35, 48, 62, 0.88); -fx-background-radius: 8; -fx-border-color: #70b7c9; -fx-border-radius: 8;");
        Label title = new Label(LocalizationCatalog.text("ui.finance.debt.title"));
        title.setTextFill(Color.LIGHTCYAN);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 14));
        card.getChildren().add(title);

        GameState state = parent.getLatestGameState();
        if (state == null) {
            card.getChildren().add(new Label(LocalizationCatalog.text("ui.finance.debt.unavailable")));
            return card;
        }
        List<String> corporationIds = parent.getCorporationsForPlayerEmpire().stream().map(Corporation::id).toList();
        List<DebtInstrument> debts = state.financialDebtLedger().instruments().stream()
                .filter(FinancialDebtCard::hasBalance).toList();
        List<DebtInstrument> liabilities = debts.stream()
                .filter(debt -> isPlayerParty(debt.borrowerType(), debt.borrowerId(), empire.id(), corporationIds))
                .toList();
        List<DebtInstrument> receivables = debts.stream()
                .filter(debt -> isPlayerParty(debt.creditorType(), debt.creditorId(), empire.id(), corporationIds))
                .toList();
        double unpaidCorporateTax = state.corporateTaxAccounts().stream()
                .filter(account -> corporationIds.contains(account.corporationId()))
                .mapToDouble(com.spaceconquest.engine.economy.CorporateTaxAccount::unpaidTaxCredits).sum();
        double unpaidPublicFacilityTax = state.businessLedger().unpaidPublicProfitTaxByFacility().entrySet().stream()
                .filter(entry -> empire.id().equals(state.businessLedger()
                        .publicProfitTaxOwnerByFacility().get(entry.getKey())))
                .mapToDouble(java.util.Map.Entry::getValue).sum();
        double unpaidProfitTax = unpaidCorporateTax + unpaidPublicFacilityTax;
        double loanLiabilities = liabilities.stream().mapToDouble(debt ->
                debt.principalCredits() + debt.accruedInterestCredits()).sum();
        List<com.spaceconquest.engine.economy.PlanetaryBalanceSheet> localDebts = state.planetaryBalanceSheets().stream()
                .filter(sheet -> empire.id().equals(sheet.empireId()) && sheet.outstandingDebtCredits() > 0.005)
                .sorted(java.util.Comparator.comparingDouble(
                        com.spaceconquest.engine.economy.PlanetaryBalanceSheet::outstandingDebtCredits).reversed())
                .toList();
        double localShortfall = localDebts.stream()
                .mapToDouble(com.spaceconquest.engine.economy.PlanetaryBalanceSheet::outstandingDebtCredits).sum();
        double imperialShortfall = state.imperialBalanceSheets().stream()
                .filter(sheet -> empire.id().equals(sheet.empireId()))
                .max(java.util.Comparator.comparingLong(
                        com.spaceconquest.engine.economy.ImperialBalanceSheet::turn))
                .map(com.spaceconquest.engine.economy.ImperialBalanceSheet::outstandingDebtCredits).orElse(0.0);
        double fiscalShortfalls = localShortfall + imperialShortfall;
        double totalPayables = loanLiabilities + unpaidProfitTax + fiscalShortfalls;
        if (totalPayables <= 0.005 && receivables.isEmpty()) {
            card.getChildren().add(new Label(LocalizationCatalog.text("ui.finance.debt.empty")));
            return card;
        }
        if (totalPayables > 0.005) card.getChildren().add(new Label(LocalizationCatalog.format(
                "ui.finance.debt.total_payables", money(totalPayables))));
        if (unpaidProfitTax > 0.005) {
            card.getChildren().add(new Label(LocalizationCatalog.format(
                    "ui.finance.debt.tax_payable", money(unpaidProfitTax))));
        }
        if (fiscalShortfalls > 0.005) {
            card.getChildren().add(new Label(LocalizationCatalog.format(
                    "ui.finance.debt.fiscal_shortfall", money(localShortfall), money(imperialShortfall))));
            Label warning = new Label(LocalizationCatalog.text("ui.finance.debt.fiscal_warning"));
            warning.setTextFill(Color.WHITE);
            warning.setWrapText(true);
            warning.setStyle("-fx-background-color: #8b1c1c; -fx-padding: 8; -fx-background-radius: 4;");
            card.getChildren().add(warning);
            localDebts.stream().limit(5).forEach(sheet -> card.getChildren().add(new Label(
                    LocalizationCatalog.format("ui.finance.debt.local_shortfall_entry",
                            com.spaceconquest.frontend.CorporateDisplayNames.headquarters(state, sheet.planetId()),
                            money(sheet.outstandingDebtCredits())))));
        }
        if (!liabilities.isEmpty()) addExposureSummary(card, "ui.finance.debt.liabilities", liabilities);
        if (!receivables.isEmpty()) addExposureSummary(card, "ui.finance.debt.receivables", receivables);
        for (DebtInstrument debt : liabilities) card.getChildren().add(createDebtRow(parent, state, debt, true));
        for (DebtInstrument debt : receivables) card.getChildren().add(createDebtRow(parent, state, debt, false));
        return card;
    }

    private static void addExposureSummary(VBox card, String key, List<DebtInstrument> debts) {
        double principal = debts.stream().mapToDouble(DebtInstrument::principalCredits).sum();
        double interest = debts.stream().mapToDouble(DebtInstrument::accruedInterestCredits).sum();
        double annualInterest = debts.stream().mapToDouble(debt ->
                debt.principalCredits() * debt.annualInterestRate()).sum();
        card.getChildren().add(new Label(LocalizationCatalog.format(key,
                money(principal), money(interest), money(principal + interest), money(annualInterest))));
    }

    private static boolean isPlayerParty(String type, String id, String empireId, List<String> corporationIds) {
        return "EMPIRE".equals(type) && empireId.equals(id)
                || "CORPORATION".equals(type) && corporationIds.contains(id);
    }

    private static boolean hasBalance(DebtInstrument debt) {
        return debt.principalCredits() + debt.accruedInterestCredits() > 0.005;
    }

    private static VBox createDebtRow(EmpireView parent, GameState state, DebtInstrument debt, boolean canRepay) {
        VBox row = new VBox(5);
        row.setPadding(new Insets(8));
        row.setStyle("-fx-background-color: rgba(15, 25, 38, 0.75); -fx-background-radius: 5;");
        String borrower = partyName(state, debt.borrowerType(), debt.borrowerId());
        String creditor = partyName(state, debt.creditorType(), debt.creditorId());
        Label detail = new Label(LocalizationCatalog.format("ui.finance.debt.contract",
                borrower, creditor, purposeName(debt.purpose()), money(debt.principalCredits()),
                money(debt.accruedInterestCredits()), String.format("%.2f", debt.annualInterestRate() * 100.0)));
        detail.setTextFill(Color.WHITE);
        detail.setWrapText(true);
        row.getChildren().add(detail);
        if (canRepay) row.getChildren().add(createRepaymentControl(parent, debt));
        return row;
    }

    private static String purposeName(String purpose) {
        return switch (purpose) {
            case "megastructure_construction" -> LocalizationCatalog.text("ui.finance.loan.purpose.megastructure");
            case "terraforming_project" -> LocalizationCatalog.text("ui.finance.loan.purpose.terraforming");
            default -> purpose;
        };
    }

    private static HBox createRepaymentControl(EmpireView parent, DebtInstrument debt) {
        HBox repayment = new HBox(6);
        repayment.setFillHeight(true);
        Label amountLabel = new Label(LocalizationCatalog.text("ui.finance.debt.repay_amount"));
        TextField amount = new TextField(String.format("%.2f", debt.principalCredits() + debt.accruedInterestCredits()));
        amount.setPrefColumnCount(10);
        Button repay = new Button(LocalizationCatalog.text("ui.finance.debt.repay"));
        repay.setOnAction(event -> stageRepayment(parent, debt, amount));
        repayment.getChildren().addAll(amountLabel, amount, repay);
        return repayment;
    }

    private static void stageRepayment(EmpireView parent, DebtInstrument debt, TextField amount) {
        if (parent.getHumanController() == null) return;
        try {
            double credits = Double.parseDouble(amount.getText().trim().replace(",", ""));
            parent.getHumanController().stageCommand(new RepayDebtCommand(debt.id(), debt.borrowerType(),
                    debt.borrowerId(), credits));
        } catch (NumberFormatException ignored) {
            amount.setStyle("-fx-border-color: #d9534f;");
        }
    }

    private static String partyName(GameState state, String type, String id) {
        if ("EMPIRE".equals(type)) return state.empires().stream().filter(empire -> id.equals(empire.id()))
                .map(Empire::name).findFirst().orElse(id);
        if ("CORPORATION".equals(type)) return state.corporations().stream().filter(corporation -> id.equals(corporation.id()))
                .map(Corporation::name).findFirst().orElse(id);
        return id;
    }

    private static String money(double amount) {
        return String.format("%,.2f", amount);
    }
}
