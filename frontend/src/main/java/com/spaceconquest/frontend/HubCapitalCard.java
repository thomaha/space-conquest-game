package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.SetMarketHubCapitalCommand;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.economy.MarketHubOwner;
import com.spaceconquest.engine.logistics.HubReplenishment;
import com.spaceconquest.engine.market.MarketHubPricing;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.Locale;
import java.text.NumberFormat;
import java.text.ParsePosition;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Lets the hub owner move credits between its treasury and local market account. */
final class HubCapitalCard {
    private HubCapitalCard() {}

    static VBox create(GameState state, CommercialHub hub, String empireId,
                       HumanController controller, Label feedback) {
        VBox box = new VBox(5);
        var owner = MarketHubOwner.resolve(state, hub).orElse(null);
        if (controller == null || owner == null || !empireId.equals(owner.empireId())) return box;
        double current = state.marketAccounts().stream().filter(account -> hub.id().equals(account.hubId()))
                .mapToDouble(MarketAccount::unsettledSalesCredits).findFirst().orElse(0);
        double operatingTarget = state.marketAccounts().stream().filter(account -> hub.id().equals(account.hubId()))
                .mapToDouble(MarketAccount::targetOperatingCapitalCredits).findFirst().orElse(current);
        double available = Math.max(0, MarketHubOwner.availableCredits(state, owner));
        double targetValue = targetRestockValue(state, hub);
        Label balance = new Label(LocalizationCatalog.format("ui.commercial_hubs.capital.balance",
                format(current), format(available)));
        Label coverage = new Label(coverageText(current, targetValue));
        coverage.setWrapText(true);
        Label help = new Label(LocalizationCatalog.text("ui.commercial_hubs.capital.help"));
        help.setWrapText(true);
        TextField target = new TextField(format(operatingTarget));
        target.setId("hub-capital-target");
        target.setPrefColumnCount(12);
        Button useEstimate = new Button(LocalizationCatalog.text("ui.commercial_hubs.capital.use_estimate"));
        useEstimate.setId("hub-capital-use-estimate");
        useEstimate.setOnAction(event -> target.setText(format(targetValue)));
        Button withdrawSurplus = new Button(LocalizationCatalog.text("ui.commercial_hubs.capital.withdraw_surplus"));
        withdrawSurplus.setId("hub-capital-withdraw-surplus");
        withdrawSurplus.setDisable(current <= targetValue);
        withdrawSurplus.setOnAction(event -> {
            target.setText(format(Math.min(current, targetValue)));
            submit(state, hub, empireId, controller, feedback, target);
        });
        Button set = new Button(LocalizationCatalog.text("ui.commercial_hubs.capital.set"));
        set.setId("hub-capital-set");
        set.setOnAction(event -> submit(state, hub, empireId, controller, feedback, target));
        box.getChildren().addAll(balance, coverage, help, new HBox(6,
                new Label(LocalizationCatalog.text("ui.commercial_hubs.capital.target")), target),
                new HBox(6, useEstimate, withdrawSurplus, set));
        return box;
    }

    private static double targetRestockValue(GameState state, CommercialHub hub) {
        double value = 0;
        double missingKg = 0;
        Map<String, Double> inboundByMaterial = inboundCargoByMaterial(state, hub);
        double inboundKg = inboundByMaterial.values().stream().mapToDouble(Double::doubleValue).sum();
        for (var order : hub.activeOrders().values()) {
            if (!Double.isFinite(order.pricePerKg()) || order.pricePerKg() < 0) continue;
            boolean surfaceWater = "purified_water".equals(order.resourceId())
                    && com.spaceconquest.engine.market.MarketStoragePolicy.surfaceWaterOnDemand(
                    state, hub.entityId());
            double target = surfaceWater ? order.demandKg()
                    : HubReplenishment.targetStockKg(hub, order.resourceId());
            double inbound = inboundByMaterial.getOrDefault(order.resourceId(), 0.0);
            double missing = Math.max(0, target - order.supplyKg() - inbound);
            double lineValue = missing * MarketHubPricing.buyerPrice(hub, order.pricePerKg());
            if (Double.isFinite(lineValue) && Double.isFinite(value + lineValue)
                    && Double.isFinite(missingKg + missing)) {
                value += lineValue;
                missingKg += missing;
            }
        }
        double freeStorage = Math.max(0,
                com.spaceconquest.engine.market.MarketStoragePolicy.availableKg(state, hub) - inboundKg);
        return missingKg <= 0 ? 0 : value * Math.min(1, freeStorage / missingKg);
    }

    private static Map<String, Double> inboundCargoByMaterial(GameState state, CommercialHub hub) {
        Map<String, com.spaceconquest.engine.ship.ShipInstance> ships = new HashMap<>();
        state.fleets().forEach(fleet -> fleet.ships().forEach(ship -> ships.put(ship.id(), ship)));
        Map<String, Double> inbound = new HashMap<>();
        Set<String> countedShips = new HashSet<>();
        for (var route : state.tradeRoutes()) {
            if (!hub.id().equals(route.destinationEntityId())
                    || !com.spaceconquest.engine.logistics.TradeRoute.DELIVERING.equals(route.phase())) continue;
            for (String shipId : route.assignedFreighterIds()) {
                var ship = ships.get(shipId);
                if (ship == null || !countedShips.add(ship.id())) continue;
                route.cargoManifest().forEach((materialId, cargo) -> {
                    double stored = ship.storedCargoKg().getOrDefault(materialId, 0.0);
                    double deliveredMass = Math.max(0, Math.min(cargo.massKg(), stored));
                    inbound.merge(materialId, deliveredMass, Double::sum);
                });
            }
        }
        return inbound;
    }

    private static String coveragePercent(double funds, double targetValue) {
        double percent = targetValue <= 0 ? 100 : Math.min(100, funds / targetValue * 100);
        return String.format(Locale.getDefault(), "%.1f", percent);
    }

    private static String coverageText(double funds, double targetValue) {
        if (targetValue <= 0) return LocalizationCatalog.text("ui.commercial_hubs.capital.fully_stocked");
        if (funds >= targetValue) return LocalizationCatalog.format(
                "ui.commercial_hubs.capital.covered", format(targetValue));
        return LocalizationCatalog.format("ui.commercial_hubs.capital.shortfall",
                coveragePercent(funds, targetValue), format(targetValue - funds), format(targetValue));
    }

    private static void submit(GameState state, CommercialHub hub, String empireId,
                               HumanController controller, Label feedback, TextField target) {
        try {
            double amount = parseAmount(target.getText());
            var command = new SetMarketHubCapitalCommand(empireId, hub.id(), amount);
            var owner = MarketHubOwner.resolve(state, hub).orElse(null);
            if (owner == null) {
                feedback.setText(LocalizationCatalog.text("ui.commercial_hubs.capital.unavailable"));
                return;
            }
            String ownerType = owner.corporation() ? "CORPORATION" : "EMPIRE";
            boolean direct = command.validate(state);
            var result = InvestmentLoanConfirmation.submitOrOffer(controller, state, ownerType,
                    owner.entityId(), "market_hub_capitalization", command);
            if (result == InvestmentLoanConfirmation.Result.STAGED) {
                feedback.setText(direct ? LocalizationCatalog.text("ui.commercial_hubs.capital.queued")
                        : LocalizationCatalog.text("ui.finance.loan.confirmed"));
            } else if (result == InvestmentLoanConfirmation.Result.NO_OFFER) {
                feedback.setText(LocalizationCatalog.text("ui.finance.loan.unavailable"));
            } else if (result == InvestmentLoanConfirmation.Result.INVALID) {
                feedback.setText(LocalizationCatalog.text("ui.commercial_hubs.capital.unavailable"));
            }
        } catch (NumberFormatException failure) {
            feedback.setText(LocalizationCatalog.text("ui.commercial_hubs.capital.invalid"));
        }
    }

    private static String format(double value) {
        return String.format(Locale.getDefault(), "%,.2f", value);
    }

    private static double parseAmount(String input) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.getDefault());
        ParsePosition position = new ParsePosition(0);
        Number parsed = format.parse(input.trim(), position);
        if (parsed == null || position.getIndex() != input.trim().length())
            throw new NumberFormatException("Invalid market account amount");
        return parsed.doubleValue();
    }
}
