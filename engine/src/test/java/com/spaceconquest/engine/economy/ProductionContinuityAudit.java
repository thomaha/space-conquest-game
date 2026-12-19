package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.industry.PowerPlantCatalog;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Summarizes daily material output continuity and recorded zero-output decisions for an economy audit. */
final class ProductionContinuityAudit {
    private static final double OUTPUT_EPSILON_KG = 1e-6;
    private static final Map<String, String> FOOD_OUTPUTS = Map.of(
            "food_processing", "food_matrix",
            "fine_food_preparation", "fine_food",
            "exclusive_food_preparation", "exclusive_food",
            "livestock_food_production", "animal_source_food");
    private final Map<String, List<Double>> outputKgByApplication = new TreeMap<>();
    private final Map<String, Set<String>> facilitiesByApplication = new HashMap<>();
    private final Map<String, Map<String, Integer>> zeroOutputReasonsByApplication = new HashMap<>();
    private final Map<String, Integer> zeroOutputFacilityDaysByApplication = new HashMap<>();
    private final List<FoodDay> foodDays = new ArrayList<>();
    private final List<ChainDay> chainDays = new ArrayList<>();
    private int daysRecorded;

    void record(GameState state, String bodyId) {
        var facilities = state.industrialFacilities().stream()
                .filter(facility -> bodyId.equals(facility.planetId()))
                .filter(facility -> IndustryRecipeCatalog.forFacility(state, facility) != null)
                .filter(facility -> PowerPlantCatalog.forFacility(facility) == null)
                .collect(Collectors.toMap(IndustrialFacility::id, facility -> facility));
        var outputToday = new HashMap<String, Double>();
        for (IndustryAccount account : state.industryAccounts()) {
            var facility = facilities.get(account.facilityId());
            if (facility == null) continue;
            String application = facility.applicationId();
            double outputKg = account.producedKg().values().stream().mapToDouble(Double::doubleValue).sum();
            outputToday.merge(application, outputKg, Double::sum);
            if (outputKg <= OUTPUT_EPSILON_KG) recordZeroOutputReason(state, account, application);
            if (FOOD_OUTPUTS.containsKey(application)) recordFoodDay(state, facility, account, outputKg);
            if (CHAIN_OUTPUTS.containsKey(application)) recordChainDay(state, facility, account);
        }
        facilities.values().forEach(facility -> facilitiesByApplication
                .computeIfAbsent(facility.applicationId(), ignored -> new java.util.HashSet<>()).add(facility.id()));
        for (var entry : facilitiesByApplication.entrySet()) {
            List<Double> samples = outputKgByApplication.computeIfAbsent(entry.getKey(), ignored -> new ArrayList<>());
            while (samples.size() < daysRecorded) samples.add(0.0);
            samples.add(outputToday.getOrDefault(entry.getKey(), 0.0));
        }
        daysRecorded++;
    }

    private static final Map<String, String> CHAIN_OUTPUTS = Map.of(
            "hydrogen_fluoride_production", "hydrogen_fluoride",
            "caustic_soda_production", "caustic_soda",
            "bayer_alumina_refining", "alumina",
            "cryolite_synthesis", "cryolite",
            "aluminum_refining", "refined_aluminum");
    private static final Map<String, List<String>> CHAIN_INPUTS = Map.of(
            "hydrogen_fluoride_production", List.of("fluorite", "sulfuric_acid"),
            "caustic_soda_production", List.of("rock_salt", "water"),
            "bayer_alumina_refining", List.of("bauxite", "caustic_soda"),
            "cryolite_synthesis", List.of("alumina", "caustic_soda", "hydrogen_fluoride"),
            "aluminum_refining", List.of("alumina", "carbon_anodes", "cryolite"));

    private void recordChainDay(GameState state, IndustrialFacility facility, IndustryAccount account) {
        var hub = state.commercialHubs().stream().filter(item -> item.entityId().equals(facility.planetId()))
                .findFirst().orElse(null);
        String output = CHAIN_OUTPUTS.get(facility.applicationId());
        var order = hub == null ? null : hub.activeOrders().get(output);
        String marketInputs = CHAIN_INPUTS.getOrDefault(facility.applicationId(), List.of()).stream()
                .map(material -> marketInputState(hub, material)).collect(Collectors.joining("; "));
        var decision = state.businessLedger().operatingDecisions().get(facility.id());
        var grid = state.powerGrids().stream().filter(item -> item.entityId().equals(facility.planetId()))
                .findFirst().orElse(null);
        double ownerCash = ownerCash(state, facility);
        var marketAccount = state.marketAccounts().stream()
                .filter(item -> hub != null && item.hubId().equals(hub.id())).findFirst().orElse(null);
        double localCash = state.planetaryBalanceSheets().stream()
                .filter(sheet -> facility.planetId().equals(sheet.planetId()))
                .mapToDouble(com.spaceconquest.engine.economy.PlanetaryBalanceSheet::uncollectedLocalCredits)
                .findFirst().orElse(0.0);
        double targetCash = com.spaceconquest.engine.industry.FacilityOperatingReadiness
                .inspect(state, facility.ownerEntityId(), facility.id()).targetCashCredits();
        double workingCapitalTransfer = state.financialDebtLedger().journal().stream()
                .filter(batch -> batch.turn() == state.turn()
                        && "PUBLIC_FACILITY_WORKING_CAPITAL".equals(batch.eventType())
                        && batch.referenceId().startsWith(facility.id() + ":"))
                .flatMap(batch -> batch.postings().stream())
                .filter(posting -> "INDUSTRY_ACCOUNT".equals(posting.accountType())
                        && facility.id().equals(posting.accountId())
                        && "OPERATING_CASH".equals(posting.accountClass()))
                .mapToDouble(com.spaceconquest.engine.economy.FinancialPosting::debitCredits).sum();
        String constraints = decision == null ? "" : decision.constraints().stream()
                .map(value -> value.kind() + "/" + value.resource() + " "
                        + Math.round(value.available()) + "/" + Math.round(value.required()))
                .collect(Collectors.joining("; "));
        String inputs = account.inputStockKg().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + "=" + Math.round(entry.getValue()))
                .collect(Collectors.joining("; "));
        chainDays.add(new ChainDay(state.turn(), facility.applicationId(), facility.ownershipType(), facility.allocatedWorkers(),
                decision == null ? 0 : decision.requestedWorkers(), account.paidWorkers(),
                account.producedKg().getOrDefault(output, 0.0), account.soldKg().getOrDefault(output, 0.0),
                account.operatingCashCredits(), ownerCash, localCash, targetCash, workingCapitalTransfer,
                marketAccount == null ? 0 : marketAccount.unsettledSalesCredits(),
                marketAccount == null ? 0 : marketAccount.demandBackedCreditDebtCredits(),
                account.salesCredits(), account.inputCostsCredits(), account.wageCostsCredits(),
                account.powerCostsCredits(), inputs, marketInputs,
                decision == null ? "no decision" : decision.reason(),
                decision == null ? 0 : decision.expectedReceipts(), decision == null ? 0 : decision.requiredReceipts(),
                constraints, order == null ? 0 : order.supplyKg(), order == null ? 0 : order.demandKg(),
                order == null ? 0 : order.pricePerKg(), grid == null ? 0 : grid.totalGenerationKw(),
                grid == null ? 0 : grid.totalDemandKw(), grid == null ? 0 : grid.netBalanceKw(),
                grid != null && grid.isDeficitBrownoutActive()));
    }

    private double ownerCash(GameState state, IndustrialFacility facility) {
        if (IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType()))
            return state.empires().stream().filter(item -> item.id().equals(facility.ownerEntityId()))
                    .mapToDouble(com.spaceconquest.engine.Empire::treasuryCredits).findFirst().orElse(0);
        return state.corporations().stream().filter(item -> item.id().equals(facility.ownerEntityId()))
                .mapToDouble(com.spaceconquest.engine.Corporation::liquidCapitalReserves).findFirst().orElse(0);
    }

    private void recordZeroOutputReason(GameState state, IndustryAccount account, String application) {
        var decision = state.businessLedger().operatingDecisions().get(account.facilityId());
        zeroOutputFacilityDaysByApplication.merge(application, 1, Integer::sum);
        var counts = zeroOutputReasonsByApplication.computeIfAbsent(application, ignored -> new HashMap<>());
        counts.merge(decision == null ? "No recorded operating decision" : readableReason(decision.reason()), 1, Integer::sum);
        if (decision != null) decision.constraints().stream()
                .map(constraint -> "Constraint: " + constraint.kind() + " / " + constraint.resource())
                .distinct().limit(3).forEach(constraint -> counts.merge(constraint, 1, Integer::sum));
    }

    private void recordFoodDay(GameState state, IndustrialFacility facility, IndustryAccount account,
                               double outputKg) {
        String material = FOOD_OUTPUTS.get(facility.applicationId());
        var hub = state.commercialHubs().stream().filter(item -> item.entityId().equals(facility.planetId()))
                .findFirst().orElse(null);
        var order = hub == null ? null : hub.activeOrders().get(material);
        var decision = state.businessLedger().operatingDecisions().get(facility.id());
        String inputs = account.inputStockKg().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + "=" + Math.round(entry.getValue()))
                .collect(Collectors.joining("; "));
        String constraints = decision == null ? "" : decision.constraints().stream()
                .map(constraint -> constraint.kind() + "/" + constraint.resource())
                .collect(Collectors.joining("; "));
        foodDays.add(new FoodDay(state.turn(), facility.applicationId(), outputKg,
                account.soldKg().getOrDefault(material, 0.0), account.paidWorkers(), account.operatingCashCredits(),
                account.salesCredits(), account.inputCostsCredits(), account.wageCostsCredits(),
                account.powerCostsCredits(), inputs, decision == null ? "no decision" : decision.reason(),
                decision == null ? 0 : decision.expectedReceipts(), decision == null ? 0 : decision.requiredReceipts(),
                constraints, order == null ? 0 : order.supplyKg(), order == null ? 0 : order.demandKg(),
                order == null ? 0 : order.pricePerKg()));
    }

    private String readableReason(String reason) {
        return switch (reason) {
            case "ui.industry.operating.decision.no_order_backed_work" -> "No funded market-backed order";
            case "ui.industry.operating.decision.order_backed_capacity" -> "Order-backed plan; inspect constraints";
            case "ui.industry.operating.decision.retaining_staff_for_short_idle" -> "Short idle; staff retained";
            case "ui.industry.operating.decision.assigned_capacity" -> "Assigned-capacity plan; inspect constraints";
            case "ui.industry.operating.decision.no_assigned_capacity" -> "No assigned production capacity";
            default -> reason;
        };
    }

    void appendTo(StringBuilder report, int simulationDays) {
        report.append("\n## Production continuity and zero-output reasons\n\n")
                .append("Daily material output is summed across local facilities by application. Active days require positive recorded output; CV is the coefficient of variation across all days. Reason counts are zero-output facility-days. Power plants are excluded because their output is tracked in the grid audit.\n\n")
                .append("Applications with no recorded output on any sampled day:\n\n");
        outputKgByApplication.entrySet().stream()
                .filter(entry -> entry.getValue().stream().noneMatch(value -> value > OUTPUT_EPSILON_KG))
                .sorted(Map.Entry.comparingByKey()).forEach(entry -> appendIdleApplication(report, entry.getKey()));
        report.append("\nApplications with recorded output but uneven daily activity or quantity:\n\n")
                .append("| Application | Facilities | Output days | Active share | Mean kg/day | Mean kg on active days | Min positive kg/day | Max kg/day | CV | Zero-output facility-days and recorded reasons |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |\n");
        outputKgByApplication.entrySet().stream()
                .map(entry -> metrics(entry.getKey(), entry.getValue(), simulationDays))
                .filter(metrics -> metrics.activeDays() > 0
                        && (metrics.activeDays() < simulationDays || metrics.coefficientOfVariation() >= 0.5))
                .sorted(Comparator.comparingDouble(ProductionMetrics::meanKgPerDay).reversed()
                        .thenComparing(Comparator.comparingDouble(ProductionMetrics::activeShare)))
                .limit(100)
                .forEach(metrics -> appendMetrics(report, metrics));
        appendFoodDays(report);
        appendChainDays(report);
        report.append("\nThis table is limited to 100 applications and prioritizes the largest mean output among intermittent producers. Applications with continuous output and CV below 0.5 are omitted. Constraint entries are diagnostics and may overlap; they do not prove the cause of every zero-output day.\n");
    }

    private void appendChainDays(StringBuilder report) {
        report.append("\n### Daily aluminum-chain funding trace\n\n")
                .append("The decision constraints are full-capacity estimates and may overlap. Paid workers, account cash, per-day flows and grid balance are actual closing-tick values.\n\n")
                .append("| Day | Application | Ownership | Allocated workers | Requested workers | Paid workers | Output kg | Sold kg | Facility cash | Owner treasury / liquid capital | Local cash | Reserve target | Working capital transfer | Hub cash | Hub credit debt | Sales credits | Input cost | Wages | Power | Input stocks kg | Input market stock / demand / price | Decision | Expected / required receipts | Potential constraints (available / required) | Market stock kg | Market demand kg/day | Price | Grid gen / demand / net kW | Brownout |\n")
                .append("| ---: | --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- | --- | --- | ---: | --- | ---: | ---: | ---: | --- | --- |\n");
        chainDays.forEach(day -> appendChainDay(report, day));
    }

    private void appendChainDay(StringBuilder report, ChainDay day) {
        report.append(String.format(Locale.ROOT,
                "| %d | %s | %s | %d | %d | %d | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %s | %s | %s | %.0f / %.0f | %s | %.0f | %.0f | %.4f | %.0f / %.0f / %.0f | %s |%n",
                day.day(), day.application(), day.ownershipType(), day.allocatedWorkers(), day.requestedWorkers(), day.paidWorkers(),
                day.outputKg(), day.soldKg(), day.facilityCash(), day.ownerCash(), day.localCash(), day.targetCash(),
                day.workingCapitalTransfer(), day.hubCash(), day.hubDebt(), day.salesCredits(), day.inputCost(),
                day.wageCost(), day.powerCost(), day.inputStocks(), day.inputMarkets(),
                day.decision(), day.expectedReceipts(), day.requiredReceipts(), day.constraints(), day.marketStock(),
                day.marketDemand(), day.marketPrice(), day.generationKw(), day.demandKw(), day.netKw(), day.brownout()));
    }

    private void appendFoodDays(StringBuilder report) {
        report.append("\n### Daily food producer diagnostics\n\n")
                .append("Facility ledgers and output market state show why food production paused or changed scale. Input stock is held inside the facility.\n\n")
                .append("| Day | Application | Output kg | Sold kg | Paid workers | Operating cash | Sales credits | Input cost | Wage cost | Power cost | Input stock kg | Operating decision | Expected / required credits | Constraints | Market stock kg | Market demand kg/day | Price credits/kg |\n")
                .append("| ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- | --- | ---: | --- | ---: | ---: | ---: |\n");
        foodDays.stream().sorted(Comparator.comparingLong(FoodDay::day).thenComparing(FoodDay::application))
                .forEach(day -> report.append(String.format(Locale.ROOT,
                        "| %d | %s | %.0f | %.0f | %d | %.0f | %.0f | %.0f | %.0f | %.0f | %s | %s | %.0f / %.0f | %s | %.0f | %.0f | %.4f |%n",
                        day.day(), day.application(), day.outputKg(), day.soldKg(), day.paidWorkers(),
                        day.operatingCash(), day.salesCredits(), day.inputCost(), day.wageCost(), day.powerCost(),
                        day.inputStock(), day.reason(), day.expectedReceipts(), day.requiredReceipts(),
                        day.constraints(), day.marketStock(), day.marketDemand(), day.marketPrice())));
    }

    private String marketInputState(com.spaceconquest.engine.CommercialHub hub, String materialId) {
        var order = hub == null ? null : hub.activeOrders().get(materialId);
        if (order == null) return materialId + "=no-order";
        return materialId + "=" + Math.round(order.supplyKg()) + "/"
                + Math.round(order.demandKg()) + "/"
                + String.format(Locale.ROOT, "%.4f", order.pricePerKg());
    }

    private void appendIdleApplication(StringBuilder report, String application) {
        String reasons = zeroOutputReasonsByApplication.getOrDefault(application, Map.of()).entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(3)
                .map(entry -> entry.getKey() + "=" + entry.getValue()).collect(Collectors.joining("; "));
        report.append("- `").append(application).append("` (")
                .append(facilitiesByApplication.getOrDefault(application, Set.of()).size())
                .append(" facilities): ").append(reasons.isBlank() ? "no recorded operating reason" : reasons).append('\n');
    }

    private ProductionMetrics metrics(String application, List<Double> samples, int simulationDays) {
        int days = Math.min(simulationDays, samples.size());
        var valid = samples.subList(0, days);
        double total = valid.stream().mapToDouble(Double::doubleValue).sum();
        var positive = valid.stream().filter(value -> value > OUTPUT_EPSILON_KG).toList();
        double mean = days == 0 ? 0 : total / days;
        double variance = days == 0 ? 0 : valid.stream().mapToDouble(value -> (value - mean) * (value - mean)).sum() / days;
        double cv = mean <= OUTPUT_EPSILON_KG ? 0 : Math.sqrt(variance) / mean;
        int activeDays = positive.size();
        int facilities = facilitiesByApplication.getOrDefault(application, Set.of()).size();
        int zeroFacilityDays = zeroOutputFacilityDaysByApplication.getOrDefault(application, 0);
        String reasons = zeroOutputReasonsByApplication.getOrDefault(application, Map.of()).entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(3)
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining("; "));
        return new ProductionMetrics(application, facilities, activeDays,
                days == 0 ? 0 : (double) activeDays / days, mean,
                activeDays == 0 ? 0 : total / activeDays,
                positive.stream().mapToDouble(Double::doubleValue).min().orElse(0),
                valid.stream().mapToDouble(Double::doubleValue).max().orElse(0), cv,
                zeroFacilityDays, reasons.isBlank() ? "none recorded" : reasons);
    }

    private void appendMetrics(StringBuilder report, ProductionMetrics metrics) {
        report.append(String.format(Locale.ROOT,
                "| %s | %d | %d | %.1f%% | %.2f | %.2f | %.2f | %.2f | %.3f | %d: %s |%n",
                metrics.application(), metrics.facilities(), metrics.activeDays(), metrics.activeShare() * 100,
                metrics.meanKgPerDay(), metrics.meanActiveKgPerDay(), metrics.minimumPositiveKgPerDay(),
                metrics.maximumKgPerDay(), metrics.coefficientOfVariation(), metrics.zeroOutputFacilityDays(),
                metrics.zeroOutputReasons()));
    }

    private record ProductionMetrics(String application, int facilities, int activeDays, double activeShare,
                                     double meanKgPerDay, double meanActiveKgPerDay,
                                     double minimumPositiveKgPerDay, double maximumKgPerDay,
                                     double coefficientOfVariation, int zeroOutputFacilityDays,
                                     String zeroOutputReasons) {}

    private record FoodDay(long day, String application, double outputKg, double soldKg,
                           int paidWorkers, double operatingCash, double salesCredits, double inputCost,
                           double wageCost, double powerCost, String inputStock, String reason,
                           double expectedReceipts, double requiredReceipts, String constraints,
                           double marketStock, double marketDemand, double marketPrice) {}

    private record ChainDay(long day, String application, String ownershipType,
                            int allocatedWorkers, int requestedWorkers,
                            int paidWorkers, double outputKg, double soldKg, double facilityCash,
                            double ownerCash, double localCash, double targetCash, double workingCapitalTransfer,
                            double hubCash, double hubDebt, double salesCredits,
                            double inputCost, double wageCost, double powerCost, String inputStocks,
                            String inputMarkets,
                            String decision, double expectedReceipts, double requiredReceipts,
                            String constraints, double marketStock, double marketDemand, double marketPrice,
                            double generationKw, double demandKw, double netKw, boolean brownout) {}
}
