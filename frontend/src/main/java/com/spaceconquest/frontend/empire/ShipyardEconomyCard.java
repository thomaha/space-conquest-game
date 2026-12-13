package com.spaceconquest.frontend.empire;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.EconomicOwnership;
import com.spaceconquest.engine.ship.ShipyardDiagnostics;
import com.spaceconquest.engine.ship.ShipDeploymentIntent;
import com.spaceconquest.frontend.CorporateDisplayNames;
import com.spaceconquest.frontend.FleetDisplayNames;
import com.spaceconquest.frontend.LocalizationCatalog;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import java.util.*;

/** Bounded read-only construction and payment history from the injected snapshot. */
public final class ShipyardEconomyCard {
    private ShipyardEconomyCard() {}
    public static List<String> rows(GameState state, String empireId) {
        if (state == null) return List.of(LocalizationCatalog.text("ui.economy.shipyard.no_data"));
        var rows = new ArrayList<String>();
        var orders = ShipyardDiagnostics.orders(state, empireId);
        rows.add(LocalizationCatalog.format("ui.economy.shipyard.queue", orders.size()));
        orders.stream().limit(10).forEach(order -> rows.add(LocalizationCatalog.format("ui.economy.shipyard.order",
                organizationName(state, order.customer()), locationName(state, order.yard()), formatPercent(order.progressPercent()),
                organizationName(state, order.provider()), format(order.paidFees()), orderStatus(state, order.status()))));
        rows.add(LocalizationCatalog.text("ui.economy.shipyard.history_heading"));
        state.shipyardLedger().history().reversed().stream().filter(receipt -> {
            var provider = EconomicOwnership.empireFor(state, receipt.providerId()); var customer = EconomicOwnership.empireFor(state, receipt.customerId());
            return provider != null && empireId.equals(provider.id()) || customer != null && empireId.equals(customer.id());
        }).limit(12).forEach(receipt -> rows.add(LocalizationCatalog.format("ui.economy.shipyard.receipt",
                receipt.turn(), locationName(state, receipt.yardId()), organizationName(state, receipt.providerId()),
                receipt.customerId().isBlank() ? "" : LocalizationCatalog.format("ui.economy.shipyard.customer_suffix",
                        organizationName(state, receipt.customerId())), format(receipt.workUnits()),
                format(receipt.feeCredits()), format(receipt.wageCostsCredits()), statusText(receipt.status()))));
        if (rows.size() == 2) rows.add(LocalizationCatalog.text("ui.economy.shipyard.no_activity"));
        var deployments = state.shipyardLedger().deployments().entrySet().stream().filter(entry -> {
            var home = EconomicOwnership.empireFor(state, entry.getValue().ownerId()); return home != null && empireId.equals(home.id());
        }).sorted(java.util.Map.Entry.comparingByKey()).limit(8).toList();
        for (int i = 0; i < deployments.size(); i++) {
            var intent = deployments.get(i).getValue();
            rows.add(LocalizationCatalog.format("ui.economy.shipyard.deployment", i + 1,
                    deploymentKind(intent.kind().name()),
                    locationName(state, intent.targetId()), statusText(intent.status())));
        }
        var ownedTaxes = state.corporateTaxAccounts().stream().filter(account -> {
            var home = EconomicOwnership.empireFor(state, account.corporationId());
            return home != null && empireId.equals(home.id());
        }).sorted(Comparator.comparingDouble(
                com.spaceconquest.engine.economy.CorporateTaxAccount::unpaidTaxCredits).reversed()
                .thenComparing(com.spaceconquest.engine.economy.CorporateTaxAccount::corporationId)).toList();
        if (!ownedTaxes.isEmpty()) rows.add(LocalizationCatalog.format("ui.economy.shipyard.tax_summary",
                ownedTaxes.size(), format(ownedTaxes.stream().mapToDouble(
                        com.spaceconquest.engine.economy.CorporateTaxAccount::assessedTaxCredits).sum()),
                format(ownedTaxes.stream().mapToDouble(
                        com.spaceconquest.engine.economy.CorporateTaxAccount::paidTaxCredits).sum()),
                format(ownedTaxes.stream().mapToDouble(
                        com.spaceconquest.engine.economy.CorporateTaxAccount::unpaidTaxCredits).sum())));
        ownedTaxes.stream().limit(6).forEach(account -> rows.add(LocalizationCatalog.format("ui.economy.shipyard.tax",
                organizationName(state, account.corporationId()), format(account.assessedTaxCredits()),
                format(account.paidTaxCredits()), format(account.unpaidTaxCredits()),
                format(account.lossCarryforwardCredits()))));
        return List.copyOf(rows);
    }
    public static VBox create(GameState state, String empireId) {
        var card = new VBox(8); card.setStyle("-fx-background-color: #1a2744; -fx-padding: 14; -fx-background-radius: 8;");
        var title = new Label(LocalizationCatalog.text("ui.economy.shipyard.title")); title.setTextFill(Color.GOLD); card.getChildren().add(title);
        rows(state, empireId).forEach(text -> { var label = new Label(text); label.setWrapText(true); label.setTextFill(Color.LIGHTCYAN); card.getChildren().add(label); });
        return card;
    }

    private static String orderStatus(GameState state, String value) {
        var matcher = java.util.regex.Pattern.compile("Waiting for manufacturing capability: needs (\\d+), yard supports (\\d+)")
                .matcher(value);
        if (matcher.matches()) return LocalizationCatalog.format("ui.economy.shipyard.status.manufacturing_capability",
                matcher.group(1), matcher.group(2));
        var parts = value.split(" \\| ");
        return java.util.Arrays.stream(parts).map(part -> {
            if (part.startsWith("Planned ")) {
                var detail = part.substring("Planned ".length()).split(" ", 2);
                String kind = detail.length == 0 ? "" : detail[0];
                String target = detail.length < 2 ? "" : locationName(state, detail[1]);
                return LocalizationCatalog.format("ui.economy.shipyard.status.planned_deployment",
                        deploymentKind(kind), target);
            }
            if (part.startsWith("Refitting ")) return LocalizationCatalog.format(
                    "ui.economy.shipyard.status.refitting", FleetDisplayNames.ship(state,
                            part.substring("Refitting ".length())));
            if (part.startsWith("Retiring ")) return LocalizationCatalog.format(
                    "ui.economy.shipyard.status.retiring", FleetDisplayNames.ship(state,
                            part.substring("Retiring ".length())));
            if (part.startsWith("Replacing ")) return LocalizationCatalog.format(
                    "ui.economy.shipyard.status.replacing", FleetDisplayNames.ship(state,
                            part.substring("Replacing ".length())));
            return statusText(part);
        }).collect(java.util.stream.Collectors.joining(LocalizationCatalog.text("ui.economy.shipyard.status_separator")));
    }

    static String statusText(String value) {
        if (value == null || value.isBlank()) return LocalizationCatalog.text("ui.economy.shipyard.status.unknown");
        if (value.startsWith("Retired ")) return LocalizationCatalog.text("ui.economy.shipyard.status.retired");
        String priority = priorityReason(value);
        if (priority != null) return priority;
        String key = value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
        String fieldId = "ui.economy.shipyard.status." + key;
        String localized = LocalizationCatalog.text(fieldId);
        return localized.startsWith("⟦") ? LocalizationCatalog.text("ui.economy.shipyard.status.unknown") : localized;
    }

    private static String priorityReason(String value) {
        boolean protectedOrder = value.startsWith("Protected waiting order; ");
        String reason = protectedOrder ? value.substring("Protected waiting order; ".length()) : value;
        var days = java.util.regex.Pattern.compile("^(.*); ([0-9]+(?:\\.[0-9]+)?) work days remaining$").matcher(reason);
        String duration = "";
        if (days.matches()) { reason = days.group(1); duration = days.group(2); }
        boolean replacement = reason.endsWith("; fleet replacement");
        if (replacement) reason = reason.substring(0, reason.length() - "; fleet replacement".length());
        String reasonKey = switch (reason) {
            case "Wartime threat reduction estimate" -> "priority.wartime_combat";
            case "Combat reinforcement estimate" -> "priority.combat";
            case "Paid retirement" -> "priority.retirement";
            case "Ordinary construction" -> "priority.ordinary";
            case "Essential facility supply" -> "priority.essential_supply";
            default -> null;
        };
        if (reasonKey == null) return null;
        return LocalizationCatalog.format("ui.economy.shipyard.status.priority",
                LocalizationCatalog.text("ui.economy.shipyard.status." + reasonKey),
                replacement ? LocalizationCatalog.text("ui.economy.shipyard.status.priority_replacement") : "",
                duration.isBlank() ? "" : LocalizationCatalog.format(
                        "ui.economy.shipyard.status.priority_duration", duration),
                protectedOrder ? LocalizationCatalog.text("ui.economy.shipyard.status.priority_protected") : "");
    }

    static String deploymentKind(String value) {
        if (value == null || value.isBlank()) return LocalizationCatalog.text("ui.economy.shipyard.deployment_kind.unknown");
        return LocalizationCatalog.textOr("ui.economy.shipyard.deployment_kind." + value.toLowerCase(Locale.ROOT),
                LocalizationCatalog.text("ui.economy.shipyard.deployment_kind.unknown"));
    }

    private static String organizationName(GameState state, String id) {
        String name = ShipyardDiagnostics.name(state, id);
        return name.equals(id) ? LocalizationCatalog.text("ui.economy.shipyard.unknown_organization") : name;
    }

    private static String locationName(GameState state, String id) {
        return CorporateDisplayNames.headquarters(state, id);
    }

    private static String format(double value) { return String.format(Locale.getDefault(), "%,.1f", value); }
    private static String formatPercent(double value) { return String.format(Locale.getDefault(), "%.0f", value); }
}
