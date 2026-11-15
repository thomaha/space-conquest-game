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
            var heading = FactoryBuildBrowser.label(LocalizationCatalog.format("ui.industry.status.heading", status));
            heading.setId("facility-status-heading"); card.getChildren().add(heading);
            details.forEach(text -> card.getChildren().add(FactoryBuildBrowser.label(text)));
            for (var material : missingMaterials) {
                var link = new Hyperlink(LocalizationCatalog.format("ui.industry.status.view_stock", MaterialDisplayNames.name(material)));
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
        String construction = constructionStatus(FactoryConstruction.status(state, facility.id()));
        if (!construction.isEmpty()) detail.add(construction);
        if (account == null) detail.add(LocalizationCatalog.text("ui.industry.status.no_receipt"));
        else {
            detail.add(LocalizationCatalog.format("ui.industry.status.last_day",
                    account.producedKg().isEmpty() ? LocalizationCatalog.text("ui.industry.status.no_output") : quantities(account.producedKg()),
                    String.format(Locale.getDefault(), "%,.2f", account.generatedKwh())));
            detail.add(IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())
                    ? LocalizationCatalog.format("ui.industry.status.hive_workers", facility.allocatedWorkers())
                    : LocalizationCatalog.format("ui.industry.status.paid_workers", account.paidWorkers(), facility.allocatedWorkers()));
            if (account.farmingState().cultivatedBatches() > 0)
                detail.add(LocalizationCatalog.format("ui.industry.status.growing_crop",
                        String.format(Locale.getDefault(), "%,.3f", account.farmingState().cultivatedBatches()), account.farmingState().lastWorkedTurn()));
        }
        if (decision != null) detail.add(LocalizationCatalog.format("ui.industry.status.decision",
                OperatingDecisionText.reason(decision.reason()), decision.requestedWorkers()));
        for (var constraint : constraints) detail.add(constraintDetail(state, constraint));
        if (constraints.isEmpty()) detail.add(LocalizationCatalog.text("ui.industry.status.no_blocker"));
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
        if (facility.tier() == 0) return LocalizationCatalog.text("ui.industry.status.under_construction");
        if (facility.isUndergoingExpansion() || state.expansionProjects().stream().anyMatch(p -> p.facilityId().equals(facility.id())))
            return LocalizationCatalog.text("ui.industry.status.expanding");
        boolean staffedShort = staffedShort(facility, account, decision);
        if (account != null && (account.generatedKwh() > 0 || account.producedKg().values().stream().anyMatch(kg -> kg > 0)))
            return LocalizationCatalog.text(!constraints.isEmpty() || staffedShort || decision != null && !decision.operate()
                    ? "ui.industry.status.producing_limited" : "ui.industry.status.producing");
        if (has(constraints, "Material", "Deposit", "Rated generator fuel")) return LocalizationCatalog.text("ui.industry.status.waiting_inputs");
        if (has(constraints, "Electricity")) return LocalizationCatalog.text("ui.industry.status.short_power");
        if (decision != null && !decision.operate()) return LocalizationCatalog.text("ui.industry.status.paused");
        if (staffedShort) return LocalizationCatalog.text("ui.industry.status.short_workers");
        if (!constraints.isEmpty()) return LocalizationCatalog.format("ui.industry.status.blocked",
                constraintName(constraints.getFirst().kind()));
        if (account == null) return LocalizationCatalog.text("ui.industry.status.awaiting_report");
        if (account.farmingState().cultivatedBatches() > 0 && account.farmingState().lastWorkedTurn() >= state.turn() - 1)
            return LocalizationCatalog.text("ui.industry.status.growing_crops");
        if (FacilityListGroups.type(facility.applicationId()) == FacilityListGroups.Type.TRANSPORT)
            return LocalizationCatalog.text("ui.industry.status.service_unreported");
        return LocalizationCatalog.text("ui.industry.status.no_output_last_day");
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
        var market = LocalIndustryMarket.forFacility(state, facility);
        if (!inputs.isEmpty()) {
            detail.add(LocalizationCatalog.format("ui.industry.status.current_input_stock",
                    FleetDisplayNames.body(state, facility.planetId())));
            var stockByGrade = new HashMap<String, Double>();
            if (market != null) market.activeOrders().values().forEach(order ->
                    stockByGrade.put(order.resourceId(), order.supplyKg()));
            inputs.forEach((material, required) -> {
                double available = MaterialGradePolicy.qualifyingMaterialIds(material, MaterialGradePolicy.catalog()).stream()
                        .mapToDouble(id -> stockByGrade.getOrDefault(id, 0.0)).sum();
                detail.add(LocalizationCatalog.format("ui.industry.status.local_market_stock", MaterialDisplayNames.name(material),
                        String.format(Locale.getDefault(), "%,.2f", available), recipe == null ? "" : LocalizationCatalog.format(
                                "ui.industry.status.recipe_batch", String.format(Locale.getDefault(), "%,.2f", required))));
            });
        }
        if (market == null) detail.add(LocalizationCatalog.text("ui.industry.status.no_local_market"));
    }

    private static String quantities(Map<String, Double> amounts) {
        return amounts.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(e -> LocalizationCatalog.format("ui.industry.status.quantity", MaterialDisplayNames.name(e.getKey()),
                        String.format(Locale.getDefault(), "%,.2f", e.getValue())))
                .collect(Collectors.joining(LocalizationCatalog.text("ui.industry.status.separator")));
    }

    static String constraintName(String kind) {
        String key = kind.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
        return LocalizationCatalog.textOr("ui.industry.constraint." + key,
                LocalizationCatalog.text("ui.industry.constraint.other"));
    }

    static String resourceName(GameState state, ProductionConstraints.Constraint constraint) {
        if (materialLimit(constraint)) return MaterialDisplayNames.name(constraint.resource());
        return switch (constraint.kind()) {
            case "Research", "Manufacturing capacity", "Generator environment" ->
                    TechnologyDisplayNames.application(constraint.resource());
            case "Local marketplace" -> FleetDisplayNames.body(state, constraint.resource());
            case "Electricity" -> LocalizationCatalog.text("ui.industry.resource.electricity");
            case "Working capital", "Rated generator funding" -> LocalizationCatalog.text("ui.industry.resource.credits");
            case "Market storage" -> LocalizationCatalog.text("ui.industry.resource.kilograms");
            case "Work or site" -> workBlocker(constraint.resource());
            default -> LocalizationCatalog.text("ui.industry.resource.unknown");
        };
    }

    static String constraintDetail(GameState state, ProductionConstraints.Constraint constraint) {
        return LocalizationCatalog.format("ui.industry.status.limit", constraintName(constraint.kind()),
                resourceName(state, constraint), String.format(Locale.getDefault(), "%,.2f", constraint.available()),
                String.format(Locale.getDefault(), "%,.2f", constraint.required()));
    }

    private static String workBlocker(String blocker) {
        String key = blocker.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
        return LocalizationCatalog.textOr("ui.industry.work_blocker." + key,
                LocalizationCatalog.text("ui.industry.work_blocker.unknown"));
    }

    private static String constructionStatus(FactoryConstruction.Status status) {
        return switch (status.kind()) {
            case NONE -> "";
            case WAITING_FOR_TEAM -> LocalizationCatalog.text("ui.industry.construction.waiting_for_team");
            case WAITING_FOR_BLOCKER -> LocalizationCatalog.format("ui.industry.construction.blocked",
                    constructionBlocker(status.blocker()));
            case SHARED_WORK -> LocalizationCatalog.format("ui.industry.construction.shared_work", status.paidWorkers(),
                    status.workers(), String.format(Locale.getDefault(), "%,.2f", status.allocatedWork()), status.lastWorkedTurn(),
                    status.blocker().isEmpty() ? "" : LocalizationCatalog.format("ui.industry.construction.blocker_suffix",
                            constructionBlocker(status.blocker())));
        };
    }

    private static String constructionBlocker(String blocker) {
        String key = blocker.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
        return LocalizationCatalog.textOr("ui.industry.construction.blocker." + key,
                LocalizationCatalog.text("ui.industry.construction.blocker.unknown"));
    }
}
