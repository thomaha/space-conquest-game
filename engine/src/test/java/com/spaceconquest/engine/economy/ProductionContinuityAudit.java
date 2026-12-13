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
    private final Map<String, List<Double>> outputKgByApplication = new TreeMap<>();
    private final Map<String, Set<String>> facilitiesByApplication = new HashMap<>();
    private final Map<String, Map<String, Integer>> zeroOutputReasonsByApplication = new HashMap<>();
    private final Map<String, Integer> zeroOutputFacilityDaysByApplication = new HashMap<>();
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

    private void recordZeroOutputReason(GameState state, IndustryAccount account, String application) {
        var decision = state.businessLedger().operatingDecisions().get(account.facilityId());
        zeroOutputFacilityDaysByApplication.merge(application, 1, Integer::sum);
        var counts = zeroOutputReasonsByApplication.computeIfAbsent(application, ignored -> new HashMap<>());
        counts.merge(decision == null ? "No recorded operating decision" : readableReason(decision.reason()), 1, Integer::sum);
        if (decision != null) decision.constraints().stream()
                .map(constraint -> "Constraint: " + constraint.kind() + " / " + constraint.resource())
                .distinct().limit(3).forEach(constraint -> counts.merge(constraint, 1, Integer::sum));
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
        report.append("\nThis table is limited to 100 applications and prioritizes the largest mean output among intermittent producers. Applications with continuous output and CV below 0.5 are omitted. Constraint entries are diagnostics and may overlap; they do not prove the cause of every zero-output day.\n");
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
}
