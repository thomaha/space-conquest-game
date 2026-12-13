package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Snapshot-only population-led producer summary; it exposes no facility or line construction actions. */
public final class ArtisanActivityPanel {
    private static final class HouseholdTotals {
        private long workers;
        private double effectiveWorkerDays;
        private double incomeCredits;
        private double farmlandHectares;
        private final Map<String, Double> inputStockKg = new HashMap<>();
        private final Map<String, Double> proceedsByActivity = new HashMap<>();
        private void add(com.spaceconquest.engine.economy.HouseholdAccount account) {
            if (account.employment() != null) {
                workers += account.employment().artisanWorkers();
                effectiveWorkerDays += account.employment().artisanEffectiveWorkerDays();
            }
            incomeCredits += account.selfEmploymentIncomeCredits();
            if (account.artisanInventory() == null) return;
            farmlandHectares += account.artisanInventory().farmlandHectares();
            account.artisanInventory().stockKg().forEach((id, amount) -> inputStockKg.merge(id, amount, Double::sum));
        }
        private boolean hasActivity() {
            return workers > 0 || incomeCredits > 0 || farmlandHectares > 0 || !inputStockKg.isEmpty()
                    || !proceedsByActivity.isEmpty();
        }
    }
    private ArtisanActivityPanel() {}

    public static VBox forBody(GameState state, String bodyId) {
        return create(state, bodyId, null);
    }

    public static VBox forEmpire(GameState state, String empireId) {
        Set<String> bodies = controlledBodies(state, empireId);
        return create(state, null, bodies);
    }

    private static VBox create(GameState state, String selectedBody, Set<String> bodyScope) {
        VBox root = new VBox(10);
        root.setId("artisan-activity-panel");
        AccessibleUi.apply(root);
        addLabel(root, LocalizationCatalog.text("ui.artisans.title"), 15, Color.WHITE, true);
        addLabel(root, LocalizationCatalog.text("ui.artisans.description"), 12, Color.LIGHTCYAN, false);
        Map<String, HouseholdTotals> households = collectHouseholds(state, selectedBody, bodyScope);
        if (households.values().stream().noneMatch(HouseholdTotals::hasActivity)) {
            addLabel(root, LocalizationCatalog.text("ui.artisans.empty"), 12, Color.LIGHTCYAN, false);
            return root;
        }
        households.entrySet().stream().filter(entry -> entry.getValue().hasActivity())
                .sorted(Map.Entry.comparingByKey()).forEach(entry -> renderHouseholds(root, state, entry.getKey(), entry.getValue()));
        return root;
    }

    private static Map<String, HouseholdTotals> collectHouseholds(GameState state, String selectedBody,
            Set<String> bodyScope) {
        Map<String, HouseholdTotals> result = new HashMap<>();
        if (state == null) return result;
        for (var account : state.householdAccounts()) {
            if (!included(account.bodyId(), selectedBody, bodyScope)) continue;
            result.computeIfAbsent(account.bodyId(), ignored -> new HouseholdTotals()).add(account);
        }
        collectCurrentDayActivitySales(state, result);
        return result;
    }

    private static void collectCurrentDayActivitySales(GameState state, Map<String, HouseholdTotals> totals) {
        for (var batch : state.financialDebtLedger().journal()) {
            if (batch.turn() != state.turn() || !"HOUSEHOLD_MATERIAL_SALE".equals(batch.eventType())) continue;
            String[] reference = batch.referenceId().split(":", 3);
            if (reference.length < 2 || !reference[0].startsWith("artisan-")) continue;
            int householdEnd = reference[1].indexOf('/');
            if (householdEnd <= 0) continue;
            String bodyId = reference[1].substring(0, householdEnd);
            var body = totals.get(bodyId);
            if (body == null) continue;
            double proceeds = batch.postings().stream().filter(posting -> "HOUSEHOLD".equals(posting.accountType())
                            && "CASH".equals(posting.accountClass()))
                    .mapToDouble(com.spaceconquest.engine.economy.FinancialPosting::debitCredits).sum();
            if (proceeds > 0) body.proceedsByActivity.merge(reference[0], proceeds, Double::sum);
        }
    }

    private static void renderHouseholds(VBox root, GameState state, String bodyId, HouseholdTotals totals) {
        VBox card = new VBox(5);
        card.setId("artisan-households-" + bodyId);
        card.setPadding(new javafx.geometry.Insets(8));
        card.setStyle("-fx-background-color: rgba(30, 50, 90, 0.7); -fx-background-radius: 5;");
        addLabel(card, LocalizationCatalog.format("ui.artisans.household_title",
                CorporateDisplayNames.headquarters(state, bodyId)), 12, Color.GOLD, true);
        row(card, "household_workers", String.format(Locale.getDefault(), "%,d", totals.workers));
        double utilization = totals.workers <= 0 ? 0 : totals.effectiveWorkerDays / totals.workers;
        row(card, "workday_utilization", String.format(Locale.getDefault(), "%.1f%%", utilization * 100));
        row(card, "self_employment_income", LocalizationCatalog.format("ui.artisans.credits", money(totals.incomeCredits)));
        if (totals.farmlandHectares > 0) row(card, "farmland",
                LocalizationCatalog.format("ui.artisans.hectares", String.format(Locale.getDefault(), "%,.2f", totals.farmlandHectares)));
        if (!totals.inputStockKg.isEmpty()) row(card, "household_inputs", quantities(totals.inputStockKg));
        totals.proceedsByActivity.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(entry -> row(card, "activity_proceeds", LocalizationCatalog.format(
                        "ui.artisans.activity_proceeds_value", activityName(entry.getKey()),
                        LocalizationCatalog.format("ui.artisans.credits", money(entry.getValue())))));
        root.getChildren().add(card);
    }

    private static String activityName(String activity) {
        return LocalizationCatalog.textOr("ui.artisans.activity." + activity, activity);
    }

    private static boolean included(String bodyId, String selectedBody, Set<String> bodyScope) {
        if (selectedBody != null) return selectedBody.equals(bodyId);
        return bodyScope == null || bodyScope.contains(bodyId);
    }

    private static void row(VBox card, String field, String value) {
        Label label = new Label(LocalizationCatalog.format("ui.artisans." + field, value));
        label.setWrapText(true);
        label.setTextFill(Color.LIGHTCYAN);
        card.getChildren().add(label);
    }

    private static String quantities(Map<String, Double> quantities) {
        if (quantities.isEmpty()) return LocalizationCatalog.text("ui.material.none");
        return new TreeMap<>(quantities).entrySet().stream()
                .map(entry -> LocalizationCatalog.format("ui.artisans.quantity",
                        MaterialDisplayNames.name(entry.getKey()),
                        String.format(Locale.getDefault(), "%,.1f", entry.getValue())))
                .collect(java.util.stream.Collectors.joining(
                        LocalizationCatalog.text("ui.material.quantity_separator")));
    }

    private static Set<String> controlledBodies(GameState state, String empireId) {
        if (state == null || empireId == null) return Set.of();
        var empire = state.empires().stream().filter(candidate -> candidate.id().equals(empireId))
                .findFirst().orElse(null);
        if (empire == null) return Set.of();
        Set<String> bodies = new HashSet<>();
        state.solarSystems().stream().filter(system -> empire.controlledSystemIds().contains(system.id()))
                .forEach(system -> system.planets().forEach(planet -> {
                    bodies.add(planet.id());
                    planet.moons().forEach(moon -> bodies.add(moon.id()));
                }));
        return Set.copyOf(bodies);
    }

    private static String money(double credits) {
        return String.format(Locale.getDefault(), "%,.2f", credits);
    }

    private static void addLabel(VBox parent, String value, int size, Color color, boolean bold) {
        Label label = new Label(value);
        label.setWrapText(true);
        label.setTextFill(color);
        label.setFont(Font.font("Verdana", bold ? FontWeight.BOLD : FontWeight.NORMAL, size));
        parent.getChildren().add(label);
    }
}
