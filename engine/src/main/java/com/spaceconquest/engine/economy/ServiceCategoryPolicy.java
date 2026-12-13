package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;

/** Data-defined demand, employment and operating profile for each general-service category. */
public record ServiceCategoryPolicy(Map<String, Category> categories,
                                    Map<String, ApplicationProfile> factoryApplications) {
    public record ApplicationProfile(Map<String, Double> unitsPerWorkerDay,
                                     Map<String, Double> efficiencyWeights) {
        public ApplicationProfile {
            unitsPerWorkerDay = unitsPerWorkerDay == null ? Map.of() : Map.copyOf(unitsPerWorkerDay);
            efficiencyWeights = efficiencyWeights == null ? Map.of() : Map.copyOf(efficiencyWeights);
            if (unitsPerWorkerDay.isEmpty() || efficiencyWeights.isEmpty()
                    || !java.util.Set.of("operational", "professional").containsAll(unitsPerWorkerDay.keySet())
                    || !java.util.Set.of("operational", "professional").containsAll(efficiencyWeights.keySet())
                    || unitsPerWorkerDay.values().stream().anyMatch(value -> !nonnegative(value))
                    || efficiencyWeights.values().stream().anyMatch(value -> !fraction(value)))
                throw new IllegalArgumentException("Invalid application service profile");
        }
    }
    public record Category(String workerProfessionId, double referenceDailyWageCredits, double unitsPerWorkerDay,
                           Map<String, Double> householdUnitsPerResidentDay,
                           double factoryUnitsPerWorkerDay, double publicUnitsPerWorkerDay,
                           double consumerGoodsOperatingCostShare, double factoryEfficiencyWeight) {
        public Category {
            if (workerProfessionId == null || workerProfessionId.isBlank()
                    || !positive(referenceDailyWageCredits) || !positive(unitsPerWorkerDay)
                    || !nonnegative(factoryUnitsPerWorkerDay) || !nonnegative(publicUnitsPerWorkerDay)
                    || !fraction(consumerGoodsOperatingCostShare) || consumerGoodsOperatingCostShare >= 1
                    || !fraction(factoryEfficiencyWeight)) {
                throw new IllegalArgumentException("Invalid service category definition");
            }
            householdUnitsPerResidentDay = householdUnitsPerResidentDay == null
                    ? Map.of() : Map.copyOf(householdUnitsPerResidentDay);
            if (!householdUnitsPerResidentDay.keySet().equals(java.util.Set.of("basic", "comfortable", "affluent"))
                    || householdUnitsPerResidentDay.values().stream().anyMatch(value -> !nonnegative(value))) {
                throw new IllegalArgumentException("Service category must define household demand for every stratum");
            }
        }

        public double residentUnits(long residents, String stratum) {
            if (residents < 0) throw new IllegalArgumentException("Negative resident count");
            return residents * householdUnitsPerResidentDay.getOrDefault(stratum, 0.0);
        }

        public double dailyUnitCostCredits() {
            return referenceDailyWageCredits / unitsPerWorkerDay
                    / (1.0 - consumerGoodsOperatingCostShare);
        }
    }

    /** Cost of category units using the wage and input assumptions for that service type. */
    public double requirementCredits(Map<String, Double> unitsByCategory) {
        if (unitsByCategory == null || unitsByCategory.values().stream().anyMatch(value -> !nonnegative(value)))
            throw new IllegalArgumentException("Invalid category service requirement");
        return unitsByCategory.entrySet().stream().mapToDouble(entry -> {
            Category category = categories.get(entry.getKey());
            if (category == null) throw new IllegalArgumentException("Unknown service category: " + entry.getKey());
            return entry.getValue() * category.dailyUnitCostCredits();
        }).sum();
    }

    public double operatingInputCostCredits(Map<String, Double> unitsByCategory) {
        if (unitsByCategory == null || unitsByCategory.values().stream().anyMatch(value -> !nonnegative(value)))
            throw new IllegalArgumentException("Invalid category service requirement");
        return unitsByCategory.entrySet().stream().mapToDouble(entry -> {
            Category category = categories.get(entry.getKey());
            if (category == null) throw new IllegalArgumentException("Unknown service category: " + entry.getKey());
            return entry.getValue() * category.dailyUnitCostCredits() * category.consumerGoodsOperatingCostShare();
        }).sum();
    }

    public double residentRequirementCredits(long residents, String stratum) {
        return requirementCredits(residentDemand(residents, stratum));
    }

    /** Category-value weights ensure more costly professional work gets its matching share of payer receipts. */
    public Map<String, Double> valueWeightedDemand(Map<String, Double> unitsByCategory) {
        if (unitsByCategory == null || unitsByCategory.values().stream().anyMatch(value -> !nonnegative(value)))
            throw new IllegalArgumentException("Invalid category service requirement");
        var weighted = new java.util.HashMap<String, Double>();
        unitsByCategory.forEach((categoryId, units) -> {
            Category category = categories.get(categoryId);
            if (category == null) throw new IllegalArgumentException("Unknown service category: " + categoryId);
            weighted.put(categoryId, units * category.dailyUnitCostCredits());
        });
        return Map.copyOf(weighted);
    }

    public ServiceCategoryPolicy {
        categories = categories == null ? Map.of() : Map.copyOf(categories);
        factoryApplications = factoryApplications == null ? Map.of() : Map.copyOf(factoryApplications);
        if (!categories.keySet().equals(java.util.Set.of("operational", "professional")))
            throw new IllegalArgumentException("Both operational and professional service categories are required");
    }

    public ServiceCategoryPolicy(Map<String, Category> categories) { this(categories, Map.of()); }

    public Category operational() { return categories.get("operational"); }
    public Category professional() { return categories.get("professional"); }
    public String categoryForProfession(String professionId) {
        return categories.entrySet().stream()
                .filter(entry -> entry.getValue().workerProfessionId().equals(professionId))
                .map(Map.Entry::getKey).findFirst().orElse(null);
    }

    public double totalResidentUnits(long residents, String stratum) {
        return operational().residentUnits(residents, stratum)
                + professional().residentUnits(residents, stratum);
    }

    public Map<String, Double> residentDemand(long residents, String stratum) {
        return Map.of("operational", operational().residentUnits(residents, stratum),
                "professional", professional().residentUnits(residents, stratum));
    }

    public double householdCoverage(String stratum, Map<String, ServiceCategoryResult> results,
                                    double fallbackCoverage) {
        Map<String, Double> demand = residentDemand(1, stratum);
        double total = demand.values().stream().mapToDouble(Double::doubleValue).sum();
        if (total <= 0) return fallbackCoverage;
        return demand.entrySet().stream().mapToDouble(entry -> entry.getValue()
                * (results.containsKey(entry.getKey()) ? results.get(entry.getKey()).deliveryRatio()
                : fallbackCoverage)).sum() / total;
    }

    public Map<String, Double> factoryDemand(double workerDays) {
        if (!Double.isFinite(workerDays) || workerDays < 0)
            throw new IllegalArgumentException("Invalid factory service worker-days");
        return Map.of("operational", workerDays * operational().factoryUnitsPerWorkerDay(),
                "professional", workerDays * professional().factoryUnitsPerWorkerDay());
    }

    public Map<String, Double> factoryDemand(double workerDays, String applicationId) {
        ApplicationProfile profile = applicationId == null ? null : factoryApplications.get(applicationId);
        if (profile == null) return factoryDemand(workerDays);
        var result = new java.util.HashMap<String, Double>();
        categories.forEach((category, definition) -> result.put(category, workerDays
                * profile.unitsPerWorkerDay().getOrDefault(category, definition.factoryUnitsPerWorkerDay())));
        return Map.copyOf(result);
    }

    public double weightedFactoryCoverage(ServiceSectorAccount account, String applicationId) {
        ApplicationProfile profile = applicationId == null ? null : factoryApplications.get(applicationId);
        double weighted = 0;
        double totalWeight = 0;
        for (var entry : categories.entrySet()) {
            double weight = profile == null ? entry.getValue().factoryEfficiencyWeight()
                    : profile.efficiencyWeights().getOrDefault(entry.getKey(),
                    entry.getValue().factoryEfficiencyWeight());
            weighted += weight * account.categoryCoverageRatio(entry.getKey());
            totalWeight += weight;
        }
        return totalWeight <= 0 ? account.coverageRatio() : weighted / totalWeight;
    }

    public Map<String, Double> splitPublicDemand(double totalUnits) {
        if (!Double.isFinite(totalUnits) || totalUnits < 0)
            throw new IllegalArgumentException("Invalid public service demand");
        double totalRate = operational().publicUnitsPerWorkerDay()
                + professional().publicUnitsPerWorkerDay();
        if (totalRate <= 0) return Map.of("operational", 0.0, "professional", 0.0);
        return Map.of("operational", totalUnits * operational().publicUnitsPerWorkerDay() / totalRate,
                "professional", totalUnits * professional().publicUnitsPerWorkerDay() / totalRate);
    }

    public Map<String, Long> fundedWorkers(Map<String, Double> requiredUnits, double availableCredits) {
        if (!Double.isFinite(availableCredits) || availableCredits < 0)
            throw new IllegalArgumentException("Invalid service workforce budget");
        var requiredWorkers = new java.util.HashMap<String, Long>();
        double totalCost = 0;
        for (var entry : categories.entrySet()) {
            double units = requiredUnits.getOrDefault(entry.getKey(), 0.0);
            if (!Double.isFinite(units) || units < 0) throw new IllegalArgumentException("Invalid category service need");
            long workers = (long) Math.ceil(units / entry.getValue().unitsPerWorkerDay());
            requiredWorkers.put(entry.getKey(), workers);
            totalCost += workers * entry.getValue().referenceDailyWageCredits()
                    + units * entry.getValue().dailyUnitCostCredits()
                    * entry.getValue().consumerGoodsOperatingCostShare();
        }
        double funding = totalCost <= 0 ? 1.0 : Math.min(1.0, availableCredits / totalCost);
        var funded = new java.util.HashMap<String, Long>();
        requiredWorkers.forEach((category, workers) -> funded.put(category,
                Math.min(workers, (long) Math.floor(workers * funding))));
        return Map.copyOf(funded);
    }

    public static ServiceCategoryPolicy load() { return Loaded.VALUE; }

    private static boolean positive(double value) { return Double.isFinite(value) && value > 0; }
    private static boolean nonnegative(double value) { return Double.isFinite(value) && value >= 0; }
    private static boolean fraction(double value) { return Double.isFinite(value) && value >= 0 && value <= 1; }

    private static final class Loaded {
        private static final ServiceCategoryPolicy VALUE = read();

        private static ServiceCategoryPolicy read() {
            try (var input = ServiceCategoryPolicy.class.getResourceAsStream("/service_category_policy.json")) {
                if (input == null) throw new IOException("Missing service category policy");
                ServiceCategoryPolicy policy = new ObjectMapper().readValue(input, ServiceCategoryPolicy.class);
                policy.categories().forEach((category, definition) -> {
                    double professionWage = com.spaceconquest.engine.Profession
                            .getBaseWageForProfession(definition.workerProfessionId());
                    if (Math.abs(professionWage - definition.referenceDailyWageCredits()) > 1e-9)
                        throw new IllegalStateException("Service category wage does not match profession "
                                + definition.workerProfessionId());
                });
                return policy;
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }
}
