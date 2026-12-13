package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.InvestmentLoanOffers;
import com.spaceconquest.control.command.InvestmentOrderCommand;
import com.spaceconquest.control.command.InvestmentOrderPurchaseQuote;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.EconomicOwnership;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Optional;

/** Offers only lender choices that can fund and validate this exact purchase. */
public final class InvestmentLoanConfirmation {
    public enum Result { NO_OFFER, CANCELLED, INVALID, STAGED }

    private InvestmentLoanConfirmation() {}

    public static Result offer(HumanController controller, GameState state, String borrowerType,
                               String borrowerId, String purpose, double principal,
                               InvestmentOrderCommand purchase) {
        if (controller == null) return Result.NO_OFFER;
        List<InvestmentLoanOffers.Offer> offers = InvestmentLoanOffers.forPurchase(state, borrowerType,
                borrowerId, purpose, principal, purchase);
        return offerPrepared(controller, purpose, principal, offers);
    }

    public static Result offerPrepared(HumanController controller, String purpose, double principal,
                                       List<InvestmentLoanOffers.Offer> offers) {
        if (controller == null || offers == null || offers.isEmpty()) return Result.NO_OFFER;
        double rate = offers.getFirst().command().annualInterestRate();
        var dialog = new Dialog<InvestmentLoanOffers.Offer>();
        dialog.setTitle(LocalizationCatalog.text("ui.finance.loan.title"));
        dialog.setHeaderText(LocalizationCatalog.format("ui.finance.loan.summary", money(principal),
                String.format(java.util.Locale.ROOT, "%.2f", rate * 100.0), purchaseName(purpose)));
        var sources = new ComboBox<InvestmentLoanOffers.Offer>();
        sources.getItems().setAll(offers);
        sources.getSelectionModel().selectFirst();
        sources.setMaxWidth(Double.MAX_VALUE);
        sources.setConverter(new javafx.util.StringConverter<InvestmentLoanOffers.Offer>() {
            @Override public String toString(InvestmentLoanOffers.Offer offer) {
                if (offer == null) return "";
                return LocalizationCatalog.format("ui.finance.loan.source_option", offer.creditorName(),
                        money(offer.availableCredits()), money(principal * offer.command().annualInterestRate()));
            }
            @Override public InvestmentLoanOffers.Offer fromString(String value) { return null; }
        });
        dialog.getDialogPane().setContent(new VBox(8,
                new Label(LocalizationCatalog.text("ui.finance.loan.choose_source")), sources));
        ButtonType confirm = new ButtonType(LocalizationCatalog.text("ui.finance.loan.confirm"),
                ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType(LocalizationCatalog.text("ui.finance.loan.cancel"),
                ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(confirm, cancel);
        dialog.setResultConverter(button -> confirm.equals(button) ? sources.getValue() : null);
        Optional<InvestmentLoanOffers.Offer> selected = dialog.showAndWait();
        if (selected.isEmpty()) return Result.CANCELLED;
        controller.stageCommand(selected.get().command());
        return Result.STAGED;
    }

    public static Result submitOrOffer(HumanController controller, GameState state, String borrowerType,
                                       String borrowerId, String purpose, InvestmentOrderCommand purchase) {
        if (controller == null || purchase == null) return Result.INVALID;
        if (purchase.validate(state)) {
            controller.stageCommand(purchase);
            return Result.STAGED;
        }
        var total = InvestmentOrderPurchaseQuote.totalCost(state, borrowerType, borrowerId, purchase);
        if (total.isEmpty()) return Result.INVALID;
        double shortfall = total.getAsDouble() - EconomicOwnership.cash(state, borrowerId);
        if (shortfall <= 0.000001) return Result.INVALID;
        return offer(controller, state, borrowerType, borrowerId, purpose, shortfall, purchase);
    }

    public static boolean canSubmitOrOffer(GameState state, String borrowerType, String borrowerId,
                                           InvestmentOrderCommand purchase) {
        return purchase != null && (purchase.validate(state)
                || InvestmentOrderPurchaseQuote.totalCost(state, borrowerType, borrowerId, purchase).isPresent());
    }

    private static String money(double credits) {
        return String.format(java.util.Locale.ROOT, "%,.2f", credits);
    }

    private static String purchaseName(String purpose) {
        return switch (purpose) {
            case "megastructure_construction" -> LocalizationCatalog.text("ui.finance.loan.purpose.megastructure");
            case "terraforming_project" -> LocalizationCatalog.text("ui.finance.loan.purpose.terraforming");
            case "ship_supply_purchase" -> LocalizationCatalog.text("ui.finance.loan.purpose.ship_supply");
            case "ship_cargo_purchase" -> LocalizationCatalog.text("ui.finance.loan.purpose.ship_cargo");
            case "ship_ammunition_purchase" -> LocalizationCatalog.text("ui.finance.loan.purpose.ship_ammunition");
            case "ship_generator_fuel_purchase" -> LocalizationCatalog.text("ui.finance.loan.purpose.ship_generator_fuel");
            case "ship_propellant_purchase" -> LocalizationCatalog.text("ui.finance.loan.purpose.ship_propellant");
            case "ship_grid_electricity_purchase" -> LocalizationCatalog.text("ui.finance.loan.purpose.ship_grid_electricity");
            case "ship_refit_purchase" -> LocalizationCatalog.text("ui.finance.loan.purpose.ship_refit");
            case "ship_construction_purchase" -> LocalizationCatalog.text("ui.finance.loan.purpose.ship_construction");
            case "market_hub_capitalization" -> LocalizationCatalog.text("ui.finance.loan.purpose.market_hub_capitalization");
            default -> purpose;
        };
    }
}
