package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.BusinessOperatingPlan;
import com.spaceconquest.engine.economy.ProductionConstraints;
import com.spaceconquest.engine.industry.*;
import javafx.scene.layout.VBox;
import javafx.scene.control.Hyperlink;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** Read-only presentation of published receipts, decisions and body-local stock. No production forecasts. */
final class FacilityOperatingStatus {
    enum Attention { NONE, REQUIRED, UNREPORTED }
    record Summary(String status, Attention attention, List<String> details, List<String> missingMaterials) {
        Summary { details = List.copyOf(details); missingMaterials = List.copyOf(missingMaterials); }
        boolean needsAttention() { return attention == Attention.REQUIRED; }
        boolean awaitingReport() { return attention == Attention.UNREPORTED; }
        VBox card(Consumer<String> showCommodity) {
            var card = new VBox(5); card.setId("facility-operating-status");
            var heading = FactoryBuildBrowser.label("Operating status: " + status);
            heading.setId("facility-status-heading"); card.getChildren().add(heading);
            details.forEach(text -> card.getChildren().add(FactoryBuildBrowser.label(text)));
            for (var material : missingMaterials) {
                var link = new Hyperlink("View local " + material.replace('_', ' ') + " stock");
                link.setId("facility-input-" + material); link.setWrapText(true);
                link.setOnAction(event -> showCommodity.accept(material)); card.getChildren().add(link);
            }
            return card;
        }
    }
    private FacilityOperatingStatus() {}

    static Summary summarize(GameState state, IndustrialFacility facility) {
        var account = state.industryAccounts().stream().filter(a -> a.facilityId().equals(facility.id())).findFirst().orElse(null);
        var decision = state.businessLedger().operatingDecisions().get(facility.id());
        var constraints = decision == null ? List.<ProductionConstraints.Constraint>of() : decision.constraints().stream()
                .filter(c -> c.required() > c.available() + Math.max(1e-9, c.required() * 1e-9)).toList();
        var detail = new ArrayList<String>();
        String construction = FactoryConstruction.status(state, facility.id());
        if (!construction.isEmpty()) detail.add(construction);
        if (account == null) detail.add("No production receipt is available yet.");
        else {
            detail.add("Last recorded day: " + (account.producedKg().isEmpty() ? "no commodity output" : quantities(account.producedKg()))
                    + String.format(Locale.ROOT, "; electricity generated: %,.2f kWh", account.generatedKwh()));
            detail.add(IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())
                    ? String.format(Locale.ROOT, "Assigned hive workers: %,d; hive labor is not cash-paid", facility.allocatedWorkers())
                    : String.format(Locale.ROOT, "Paid workers last day: %,d; assigned positions: %,d",
                    account.paidWorkers(), facility.allocatedWorkers()));
            if (account.farmingState().cultivatedBatches() > 0)
                detail.add(String.format(Locale.ROOT, "Growing crop: %,.3f accumulated harvest batches; last worked turn %d",
                        account.farmingState().cultivatedBatches(), account.farmingState().lastWorkedTurn()));
        }
        if (decision != null) detail.add("Recorded operating decision: " + decision.reason()
                + "; requested workers: " + decision.requestedWorkers());
        for (var constraint : constraints) detail.add(String.format(Locale.ROOT,
                "Recorded limit — %s: %s; available %,.2f / required %,.2f at assigned capacity",
                constraint.kind(), constraint.resource().replace('_', ' '), constraint.available(), constraint.required()));
        if (constraints.isEmpty()) detail.add("No resource blocker was recorded. Current stock is separate from last-day receipts.");
        addLocalStock(detail, state, facility);
        var status = status(state, facility, account, decision, constraints);
        var attention = attention(state, facility, account, decision, constraints);
        return new Summary(status, attention, detail, constraints.stream().filter(FacilityOperatingStatus::materialLimit)
                .map(ProductionConstraints.Constraint::resource).distinct().sorted().toList());
    }

    static boolean materialLimit(ProductionConstraints.Constraint constraint) {
        return Set.of("Material", "Deposit", "Rated generator fuel").contains(constraint.kind());
    }

    private static Attention attention(GameState state, IndustrialFacility facility, IndustryAccount account,
                                       BusinessOperatingPlan.Decision decision, List<ProductionConstraints.Constraint> constraints) {
        if (facility.tier() == 0 || facility.isUndergoingExpansion()
                || state.expansionProjects().stream().anyMatch(p -> p.facilityId().equals(facility.id()))) return Attention.NONE;
        if (!constraints.isEmpty() || decision != null && !decision.operate() || staffedShort(facility, account, decision))
            return Attention.REQUIRED;
        if (account == null || FacilityListGroups.type(facility.applicationId()) == FacilityListGroups.Type.TRANSPORT
                && account.generatedKwh() <= 0 && account.producedKg().values().stream().noneMatch(kg -> kg > 0))
            return Attention.UNREPORTED;
        return Attention.NONE;
    }

    private static boolean staffedShort(IndustrialFacility facility, IndustryAccount account, BusinessOperatingPlan.Decision decision) {
        return !IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()) && account != null
                && account.paidWorkers() < (decision == null ? facility.allocatedWorkers() : decision.requestedWorkers());
    }

    private static String status(GameState state, IndustrialFacility facility, IndustryAccount account,
                                 BusinessOperatingPlan.Decision decision, List<ProductionConstraints.Constraint> constraints) {
        if (facility.tier() == 0) return "Under construction";
        if (facility.isUndergoingExpansion() || state.expansionProjects().stream().anyMatch(p -> p.facilityId().equals(facility.id())))
            return "Expanding";
        boolean staffedShort = staffedShort(facility, account, decision);
        if (account != null && (account.generatedKwh() > 0 || account.producedKg().values().stream().anyMatch(kg -> kg > 0)))
            return "Producing" + (!constraints.isEmpty() || staffedShort || decision != null && !decision.operate() ? " (limited)" : "");
        if (has(constraints, "Material", "Deposit", "Rated generator fuel")) return "Waiting for inputs";
        if (has(constraints, "Electricity")) return "Short of power";
        if (decision != null && !decision.operate()) return "Paused";
        if (staffedShort) return "Short of workers";
        if (!constraints.isEmpty()) return "Blocked: " + constraints.getFirst().kind().toLowerCase(Locale.ROOT);
        if (account == null) return "Awaiting first report";
        if (account.farmingState().cultivatedBatches() > 0 && account.farmingState().lastWorkedTurn() >= state.turn() - 1)
            return "Growing crops";
        if (FacilityListGroups.type(facility.applicationId()) == FacilityListGroups.Type.TRANSPORT) return "Service activity not reported";
        return "No output last day";
    }

    private static boolean has(List<ProductionConstraints.Constraint> constraints, String... kinds) {
        return constraints.stream().anyMatch(c -> Arrays.asList(kinds).contains(c.kind()));
    }

    private static void addLocalStock(List<String> detail, GameState state, IndustrialFacility facility) {
        var recipe = DevelopedFactory.recipe(facility);
        var inputs = new TreeMap<String, Double>();
        if (recipe != null) inputs.putAll(recipe.inputsKg());
        var plant = PowerPlantCatalog.forFacility(facility);
        if (plant != null && plant.fuelMaterialId() != null) inputs.putIfAbsent(plant.fuelMaterialId(), plant.fuelKgPerTierDay());
        var hubs = state.commercialHubs().stream().filter(h -> h.entityId().equals(facility.planetId())).toList();
        if (!inputs.isEmpty()) {
            detail.add("Current input stock at " + facility.planetId() + " (market only; excludes other bodies and orbit):");
            inputs.forEach((material, required) -> {
                double available = hubs.stream().map(h -> h.activeOrders().get(material)).filter(Objects::nonNull)
                        .mapToDouble(order -> order.supplyKg()).sum();
                detail.add(String.format(Locale.ROOT, "%s: %,.2f kg in local market%s", material.replace('_', ' '), available,
                        recipe == null ? "" : String.format(Locale.ROOT, "; %,.2f kg per recipe batch", required)));
            });
        }
        if (hubs.isEmpty()) detail.add("No local marketplace is recorded on this body.");
    }

    private static String quantities(Map<String, Double> amounts) {
        return amounts.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(e -> String.format(Locale.ROOT, "%s %,.2f kg", e.getKey().replace('_', ' '), e.getValue()))
                .collect(Collectors.joining("; "));
    }
}
