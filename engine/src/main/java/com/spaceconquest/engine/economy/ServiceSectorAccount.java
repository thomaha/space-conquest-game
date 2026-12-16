package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.PhysicalUnitRounding;

/** Persistent body-local cash and settlement record for aggregate service providers, including transport energy costs. */
public record ServiceSectorAccount(String bodyId, double cashCredits,
                                   double householdReceiptsCredits, double publicReceiptsCredits,
                                   double factoryReceiptsCredits,
                                   double consumerGoodsInputCredits, double payrollCredits,
                                   long paidWorkers, double requiredServiceUnits,
                                   double baselineServiceUnits, double deliveredServiceUnits,
                                   double unmetServiceUnits, long lastSettledTurn, long lastReceiptTurn,
                                   java.util.Map<String, ServiceCategoryResult> categoryResults,
                                   java.util.Map<String, ServiceCategoryReceipt> categoryReceipts,
                                   double transportFuelInputCredits, double transportFuelCoverage,
                                   double transportReserveCredits,
                                   double privateTransportReceiptsCredits,
                                   double publicTransportReceiptsCredits,
                                   java.util.Map<String, Double> transportFuelPurchasedKg,
                                   java.util.Map<String, Double> transportFuelDemandKg,
                                   double transportElectricityRequestedKwh,
                                   double transportElectricityDeliveredKwh) {
    public ServiceSectorAccount {
        categoryResults = categoryResults == null ? java.util.Map.of() : java.util.Map.copyOf(categoryResults);
        categoryReceipts = categoryReceipts == null ? java.util.Map.of() : java.util.Map.copyOf(categoryReceipts);
        transportFuelPurchasedKg = PhysicalUnitRounding.kilograms(transportFuelPurchasedKg);
        transportFuelDemandKg = PhysicalUnitRounding.kilograms(transportFuelDemandKg);
        transportElectricityRequestedKwh = PhysicalUnitRounding.kilowattHours(transportElectricityRequestedKwh);
        transportElectricityDeliveredKwh = PhysicalUnitRounding.kilowattHours(transportElectricityDeliveredKwh);
        if (bodyId == null || bodyId.isBlank() || !nonnegative(cashCredits)
                || !nonnegative(householdReceiptsCredits) || !nonnegative(publicReceiptsCredits)
                || !nonnegative(factoryReceiptsCredits)
                || !nonnegative(consumerGoodsInputCredits) || !nonnegative(payrollCredits)
                || !nonnegative(transportFuelInputCredits) || !nonnegative(transportReserveCredits)
                || !nonnegative(privateTransportReceiptsCredits) || !nonnegative(publicTransportReceiptsCredits)
                || !nonnegative(transportElectricityRequestedKwh)
                || !nonnegative(transportElectricityDeliveredKwh)
                || exceedsWithTolerance(transportElectricityDeliveredKwh, transportElectricityRequestedKwh)
                || exceedsWithTolerance(transportReserveCredits, cashCredits)
                || !Double.isFinite(transportFuelCoverage)
                || transportFuelCoverage < 0 || transportFuelCoverage > 1
                || paidWorkers < 0 || !nonnegative(requiredServiceUnits)
                || !nonnegative(baselineServiceUnits) || exceedsWithTolerance(baselineServiceUnits, requiredServiceUnits)
                || !nonnegative(deliveredServiceUnits)
                || !nonnegative(unmetServiceUnits) || lastSettledTurn < -1 || lastReceiptTurn < -1) {
            throw new IllegalArgumentException("Invalid service-sector account");
        }
        if (transportFuelPurchasedKg.entrySet().stream().anyMatch(entry -> entry.getKey() == null
                || entry.getKey().isBlank() || !nonnegative(entry.getValue())))
            throw new IllegalArgumentException("Invalid purchased transport fuel quantities");
        if (transportFuelDemandKg.entrySet().stream().anyMatch(entry -> entry.getKey() == null
                || entry.getKey().isBlank() || !nonnegative(entry.getValue())))
            throw new IllegalArgumentException("Invalid requested transport fuel quantities");
        if (!matchesAccountingTotal(unmetServiceUnits,
                Math.max(0.0, requiredServiceUnits - deliveredServiceUnits))) {
            throw new IllegalArgumentException("Service shortfall does not match requirement and delivery");
        }
        double categoryRequired = categoryResults.values().stream().mapToDouble(ServiceCategoryResult::requestedUnits).sum();
        double categoryBaseline = categoryResults.values().stream().mapToDouble(ServiceCategoryResult::requiredUnits).sum();
        double categoryDelivered = categoryResults.values().stream().mapToDouble(ServiceCategoryResult::deliveredUnits).sum();
        if (!categoryResults.isEmpty() && (!matchesAccountingTotal(categoryRequired, requiredServiceUnits)
                || !matchesAccountingTotal(categoryBaseline, baselineServiceUnits)
                || !matchesAccountingTotal(categoryDelivered, deliveredServiceUnits)))
            throw new IllegalArgumentException("Service category totals do not match aggregate settlement");
        if (categoryReceipts.entrySet().stream().anyMatch(entry -> entry.getValue() == null
                || !java.util.Set.of("basic", "skilled", "professional").contains(entry.getKey())))
            throw new IllegalArgumentException("Unknown service receipt category");
    }

    public ServiceSectorAccount(String bodyId, double cashCredits, double householdReceiptsCredits,
            double publicReceiptsCredits, double factoryReceiptsCredits, double consumerGoodsInputCredits,
            double payrollCredits, long paidWorkers, double requiredServiceUnits, double baselineServiceUnits,
            double deliveredServiceUnits, double unmetServiceUnits, long lastSettledTurn, long lastReceiptTurn,
            java.util.Map<String, ServiceCategoryResult> categoryResults,
            java.util.Map<String, ServiceCategoryReceipt> categoryReceipts, double transportFuelInputCredits,
            double transportFuelCoverage, double transportReserveCredits, double privateTransportReceiptsCredits,
            double publicTransportReceiptsCredits, java.util.Map<String, Double> transportFuelPurchasedKg,
            java.util.Map<String, Double> transportFuelDemandKg) {
        this(bodyId, cashCredits, householdReceiptsCredits, publicReceiptsCredits, factoryReceiptsCredits,
                consumerGoodsInputCredits, payrollCredits, paidWorkers, requiredServiceUnits, baselineServiceUnits,
                deliveredServiceUnits, unmetServiceUnits, lastSettledTurn, lastReceiptTurn, categoryResults,
                categoryReceipts, transportFuelInputCredits, transportFuelCoverage, transportReserveCredits,
                privateTransportReceiptsCredits, publicTransportReceiptsCredits, transportFuelPurchasedKg,
                transportFuelDemandKg, 0, 0);
    }

    public ServiceSectorAccount(String bodyId, double cashCredits, double householdReceiptsCredits,
            double publicReceiptsCredits, double factoryReceiptsCredits, double consumerGoodsInputCredits,
            double payrollCredits, long paidWorkers, double requiredServiceUnits, double baselineServiceUnits,
            double deliveredServiceUnits, double unmetServiceUnits, long lastSettledTurn, long lastReceiptTurn,
            java.util.Map<String, ServiceCategoryResult> categoryResults,
            java.util.Map<String, ServiceCategoryReceipt> categoryReceipts, double transportFuelInputCredits,
            double transportFuelCoverage, double transportReserveCredits, double privateTransportReceiptsCredits,
            double publicTransportReceiptsCredits, java.util.Map<String, Double> transportFuelPurchasedKg) {
        this(bodyId, cashCredits, householdReceiptsCredits, publicReceiptsCredits, factoryReceiptsCredits,
                consumerGoodsInputCredits, payrollCredits, paidWorkers, requiredServiceUnits, baselineServiceUnits,
                deliveredServiceUnits, unmetServiceUnits, lastSettledTurn, lastReceiptTurn, categoryResults,
                categoryReceipts, transportFuelInputCredits, transportFuelCoverage, transportReserveCredits,
                privateTransportReceiptsCredits, publicTransportReceiptsCredits, transportFuelPurchasedKg,
                java.util.Map.of(), 0, 0);
    }

    public ServiceSectorAccount(String bodyId, double cashCredits,
            double householdReceiptsCredits, double publicReceiptsCredits, double factoryReceiptsCredits,
            double consumerGoodsInputCredits, double payrollCredits, long paidWorkers,
            double requiredServiceUnits, double baselineServiceUnits, double deliveredServiceUnits,
            double unmetServiceUnits, long lastSettledTurn, long lastReceiptTurn,
            java.util.Map<String, ServiceCategoryResult> categoryResults,
            java.util.Map<String, ServiceCategoryReceipt> categoryReceipts,
            double transportFuelInputCredits, double transportFuelCoverage, double transportReserveCredits,
            double privateTransportReceiptsCredits, double publicTransportReceiptsCredits) {
        this(bodyId, cashCredits, householdReceiptsCredits, publicReceiptsCredits, factoryReceiptsCredits,
                consumerGoodsInputCredits, payrollCredits, paidWorkers, requiredServiceUnits, baselineServiceUnits,
                deliveredServiceUnits, unmetServiceUnits, lastSettledTurn, lastReceiptTurn, categoryResults,
                categoryReceipts, transportFuelInputCredits, transportFuelCoverage, transportReserveCredits,
                privateTransportReceiptsCredits, publicTransportReceiptsCredits, java.util.Map.of());
    }

    public ServiceSectorAccount(String bodyId, double cashCredits,
                                double householdReceiptsCredits, double publicReceiptsCredits,
                                double factoryReceiptsCredits, double consumerGoodsInputCredits,
                                double payrollCredits, long paidWorkers, double requiredServiceUnits,
                                double baselineServiceUnits, double deliveredServiceUnits,
                                double unmetServiceUnits, long lastSettledTurn, long lastReceiptTurn,
                                java.util.Map<String, ServiceCategoryResult> categoryResults,
                                java.util.Map<String, ServiceCategoryReceipt> categoryReceipts,
                                double transportFuelInputCredits, double transportFuelCoverage) {
        this(bodyId, cashCredits, householdReceiptsCredits, publicReceiptsCredits, factoryReceiptsCredits,
                consumerGoodsInputCredits, payrollCredits, paidWorkers, requiredServiceUnits,
                baselineServiceUnits, deliveredServiceUnits, unmetServiceUnits, lastSettledTurn,
                lastReceiptTurn, categoryResults, categoryReceipts, transportFuelInputCredits,
                transportFuelCoverage, 0.0, 0.0, 0.0);
    }

    public ServiceSectorAccount(String bodyId, double cashCredits,
                                double householdReceiptsCredits, double publicReceiptsCredits,
                                double factoryReceiptsCredits, double consumerGoodsInputCredits,
                                double payrollCredits, long paidWorkers, double requiredServiceUnits,
                                double baselineServiceUnits, double deliveredServiceUnits,
                                double unmetServiceUnits, long lastSettledTurn, long lastReceiptTurn,
                                java.util.Map<String, ServiceCategoryResult> categoryResults,
                                java.util.Map<String, ServiceCategoryReceipt> categoryReceipts,
                                double transportFuelInputCredits, double transportFuelCoverage,
                                double transportReserveCredits) {
        this(bodyId, cashCredits, householdReceiptsCredits, publicReceiptsCredits, factoryReceiptsCredits,
                consumerGoodsInputCredits, payrollCredits, paidWorkers, requiredServiceUnits,
                baselineServiceUnits, deliveredServiceUnits, unmetServiceUnits, lastSettledTurn,
                lastReceiptTurn, categoryResults, categoryReceipts, transportFuelInputCredits,
                transportFuelCoverage, transportReserveCredits, 0.0, 0.0);
    }

    public ServiceSectorAccount(String bodyId, double cashCredits,
                                double householdReceiptsCredits, double publicReceiptsCredits,
                                double factoryReceiptsCredits, double consumerGoodsInputCredits,
                                double payrollCredits, long paidWorkers, double requiredServiceUnits,
                                double baselineServiceUnits, double deliveredServiceUnits,
                                double unmetServiceUnits, long lastSettledTurn, long lastReceiptTurn,
                                java.util.Map<String, ServiceCategoryResult> categoryResults,
                                java.util.Map<String, ServiceCategoryReceipt> categoryReceipts) {
        this(bodyId, cashCredits, householdReceiptsCredits, publicReceiptsCredits, factoryReceiptsCredits,
                consumerGoodsInputCredits, payrollCredits, paidWorkers, requiredServiceUnits,
                baselineServiceUnits, deliveredServiceUnits, unmetServiceUnits, lastSettledTurn,
                lastReceiptTurn, categoryResults, categoryReceipts, 0.0, 0.0);
    }

    public ServiceSectorAccount(String bodyId, double cashCredits,
                                double householdReceiptsCredits, double publicReceiptsCredits,
                                double factoryReceiptsCredits, double consumerGoodsInputCredits,
                                double payrollCredits, long paidWorkers, double requiredServiceUnits,
                                double baselineServiceUnits, double deliveredServiceUnits,
                                double unmetServiceUnits, long lastSettledTurn, long lastReceiptTurn,
                                java.util.Map<String, ServiceCategoryResult> categoryResults) {
        this(bodyId, cashCredits, householdReceiptsCredits, publicReceiptsCredits, factoryReceiptsCredits,
                consumerGoodsInputCredits, payrollCredits, paidWorkers, requiredServiceUnits,
                baselineServiceUnits, deliveredServiceUnits, unmetServiceUnits, lastSettledTurn,
                lastReceiptTurn, categoryResults, java.util.Map.of());
    }

    public ServiceSectorAccount(String bodyId, double cashCredits,
                                double householdReceiptsCredits, double publicReceiptsCredits,
                                double factoryReceiptsCredits, double consumerGoodsInputCredits,
                                double payrollCredits, long paidWorkers, double requiredServiceUnits,
                                double baselineServiceUnits, double deliveredServiceUnits,
                                double unmetServiceUnits, long lastSettledTurn, long lastReceiptTurn) {
        this(bodyId, cashCredits, householdReceiptsCredits, publicReceiptsCredits, factoryReceiptsCredits,
                consumerGoodsInputCredits, payrollCredits, paidWorkers, requiredServiceUnits,
                baselineServiceUnits, deliveredServiceUnits, unmetServiceUnits, lastSettledTurn,
                lastReceiptTurn, java.util.Map.of());
    }

    public ServiceSectorAccount(String bodyId, double cashCredits,
                                double householdReceiptsCredits, double publicReceiptsCredits,
                                double factoryReceiptsCredits, double consumerGoodsInputCredits,
                                double payrollCredits, long paidWorkers, double requiredServiceUnits,
                                double deliveredServiceUnits, double unmetServiceUnits, long lastSettledTurn) {
        this(bodyId, cashCredits, householdReceiptsCredits, publicReceiptsCredits, factoryReceiptsCredits,
                consumerGoodsInputCredits, payrollCredits, paidWorkers, requiredServiceUnits,
                requiredServiceUnits,
                deliveredServiceUnits, unmetServiceUnits, lastSettledTurn, -1);
    }

    public ServiceSectorAccount(String bodyId, double cashCredits,
                                double householdReceiptsCredits, double publicReceiptsCredits,
                                double consumerGoodsInputCredits, double payrollCredits,
                                long paidWorkers, double requiredServiceUnits, double deliveredServiceUnits,
                                double unmetServiceUnits, long lastSettledTurn) {
        this(bodyId, cashCredits, householdReceiptsCredits, publicReceiptsCredits, 0.0,
                consumerGoodsInputCredits, payrollCredits, paidWorkers, requiredServiceUnits,
                requiredServiceUnits,
                deliveredServiceUnits, unmetServiceUnits, lastSettledTurn, -1);
    }

    public ServiceSectorAccount(String bodyId, double cashCredits,
                                double householdReceiptsCredits, double publicReceiptsCredits,
                                double consumerGoodsInputCredits, double payrollCredits,
                                long paidWorkers, double deliveredServiceUnits,
                                double unmetServiceUnits, long lastSettledTurn) {
        this(bodyId, cashCredits, householdReceiptsCredits, publicReceiptsCredits,
                0.0, consumerGoodsInputCredits, payrollCredits, paidWorkers,
                deliveredServiceUnits + unmetServiceUnits, deliveredServiceUnits + unmetServiceUnits,
                deliveredServiceUnits,
                unmetServiceUnits, lastSettledTurn, -1);
    }

    public static ServiceSectorAccount empty(String bodyId) {
        return new ServiceSectorAccount(bodyId, 0, 0, 0, 0, 0, 0, 0L,
                0, 0, 0, 0, -1, -1);
    }

    /** Posts only funded receipts and costs, preserving any unspent opening or current cash. */
    public ServiceSectorAccount settle(double householdReceipts, double publicReceipts,
                                       double inputCosts, double payroll, long workers,
                                       double deliveredUnits, double unmetUnits, long turn) {
        return settleAgainstRequirement(householdReceipts, publicReceipts, 0.0, inputCosts, payroll,
                workers, deliveredUnits + unmetUnits, deliveredUnits + unmetUnits,
                deliveredUnits, turn);
    }

    public ServiceSectorAccount settle(double householdReceipts, double publicReceipts,
                                       double factoryReceipts, double inputCosts, double payroll,
                                       long workers, double deliveredUnits, double unmetUnits, long turn) {
        return settleAgainstRequirement(householdReceipts, publicReceipts, factoryReceipts,
                inputCosts, payroll, workers, deliveredUnits + unmetUnits,
                deliveredUnits + unmetUnits, deliveredUnits, turn);
    }

    /** Records output that may exceed the requirement, allowing a real surplus efficiency bonus. */
    public ServiceSectorAccount settleAgainstRequirement(double householdReceipts, double publicReceipts,
                                                         double inputCosts, double payroll, long workers,
                                                         double requiredUnits, double deliveredUnits, long turn) {
        return settleAgainstRequirement(householdReceipts, publicReceipts, 0.0,
                inputCosts, payroll, workers, requiredUnits, requiredUnits, deliveredUnits, turn);
    }

    public ServiceSectorAccount settleAgainstRequirement(double householdReceipts, double publicReceipts,
                                                         double factoryReceipts, double inputCosts,
                                                         double payroll, long workers, double requiredUnits,
                                                         double deliveredUnits, long turn) {
        return settleAgainstRequirement(householdReceipts, publicReceipts, factoryReceipts,
                inputCosts, payroll, workers, requiredUnits, requiredUnits, deliveredUnits, turn);
    }

    public ServiceSectorAccount settleAgainstRequirement(double householdReceipts, double publicReceipts,
                                                         double factoryReceipts, double inputCosts,
                                                         double payroll, long workers, double requiredUnits,
                                                         double baselineUnits, double deliveredUnits, long turn) {
        if (!nonnegative(householdReceipts) || !nonnegative(publicReceipts) || !nonnegative(factoryReceipts)
                || !nonnegative(inputCosts) || !nonnegative(payroll) || workers < 0
                || !nonnegative(requiredUnits) || !nonnegative(baselineUnits)
                || baselineUnits > requiredUnits + 1e-7 || !nonnegative(deliveredUnits) || turn < 0
                || turn <= lastSettledTurn) {
            throw new IllegalArgumentException("Invalid service-sector settlement");
        }
        double available = cashCredits + householdReceipts + publicReceipts + factoryReceipts;
        double costs = inputCosts + payroll;
        if (costs > available - transportReserveCredits + 1e-7) {
            throw new IllegalArgumentException("Service-sector costs exceed recorded funds");
        }
        double unmet = Math.max(0.0, requiredUnits - deliveredUnits);
        return new ServiceSectorAccount(bodyId, Math.max(0, available - costs),
                householdReceipts, publicReceipts, factoryReceipts, inputCosts, payroll, workers,
                requiredUnits, baselineUnits, deliveredUnits, unmet, turn, turn, java.util.Map.of(),
                java.util.Map.of(), transportFuelInputCredits, transportFuelCoverage,
                transportReserveCredits, privateTransportReceiptsCredits, publicTransportReceiptsCredits,
                transportFuelPurchasedKg, transportFuelDemandKg, transportElectricityRequestedKwh,
                transportElectricityDeliveredKwh);
    }

    public ServiceSectorAccount settleAgainstCategories(double householdReceipts, double publicReceipts,
                                                         double factoryReceipts, double inputCosts,
                                                         double payroll, long workers, double requiredUnits,
                                                         double baselineUnits, double deliveredUnits, long turn,
                                                         java.util.Map<String, Double> requiredByCategory) {
        return settleAgainstCategories(householdReceipts, publicReceipts, factoryReceipts,
                inputCosts, payroll, workers, requiredUnits, baselineUnits, deliveredUnits, turn,
                requiredByCategory, null);
    }

    public ServiceSectorAccount settleAgainstCategories(double householdReceipts, double publicReceipts,
                                                         double factoryReceipts, double inputCosts,
                                                         double payroll, long workers, double requiredUnits,
                                                         double baselineUnits, double deliveredUnits, long turn,
                                                         java.util.Map<String, Double> requiredByCategory,
                                                         java.util.Map<String, Double> deliveredByCategory) {
        var baselineByCategory = new java.util.HashMap<String, Double>();
        double requested = requiredByCategory == null ? 0.0
                : requiredByCategory.values().stream().mapToDouble(Double::doubleValue).sum();
        requiredByCategoryOrEmpty(requiredByCategory).forEach((category, units) -> baselineByCategory.put(category,
                requested <= 0 ? 0.0 : units * baselineUnits / requested));
        return settleAgainstCategories(householdReceipts, publicReceipts, factoryReceipts, inputCosts, payroll,
                workers, requiredUnits, baselineUnits, deliveredUnits, turn, requiredByCategory,
                baselineByCategory, deliveredByCategory);
    }

    public ServiceSectorAccount settleAgainstCategories(double householdReceipts, double publicReceipts,
                                                         double factoryReceipts, double inputCosts,
                                                         double payroll, long workers, double requiredUnits,
                                                         double baselineUnits, double deliveredUnits, long turn,
                                                         java.util.Map<String, Double> requiredByCategory,
                                                         java.util.Map<String, Double> baselineByCategory,
                                                         java.util.Map<String, Double> deliveredByCategory) {
        ServiceSectorAccount settled = settleAgainstRequirement(householdReceipts, publicReceipts,
                factoryReceipts, inputCosts, payroll, workers, requiredUnits, baselineUnits,
                deliveredUnits, turn);
        if (requiredByCategory == null || requiredByCategory.isEmpty()) return settled;
        if (baselineByCategory == null || baselineByCategory.isEmpty())
            throw new IllegalArgumentException("Category baseline requirements are required");
        double categoryRequired = requiredByCategory.values().stream().mapToDouble(Double::doubleValue).sum();
        double categoryBaseline = baselineByCategory.values().stream().mapToDouble(Double::doubleValue).sum();
        if (requiredByCategory.values().stream().anyMatch(value -> !nonnegative(value))
                || baselineByCategory.values().stream().anyMatch(value -> !nonnegative(value))
                || !matchesAccountingTotal(categoryRequired, requiredUnits)
                || !matchesAccountingTotal(categoryBaseline, baselineUnits)
                || baselineByCategory.entrySet().stream().anyMatch(entry -> exceedsWithTolerance(
                        entry.getValue(), requiredByCategory.getOrDefault(entry.getKey(), 0.0))))
            throw new IllegalArgumentException("Invalid category service requirements: required=" + requiredUnits
                    + ", baseline=" + baselineUnits + ", categoryRequired=" + categoryRequired
                    + ", categoryBaseline=" + categoryBaseline + ", requestedByCategory=" + requiredByCategory
                    + ", baselineByCategory=" + baselineByCategory);
        var results = new java.util.HashMap<String, ServiceCategoryResult>();
        double categoryDelivered = deliveredByCategory == null ? Double.NaN
                : deliveredByCategory.values().stream().mapToDouble(Double::doubleValue).sum();
        if (deliveredByCategory != null && (deliveredByCategory.values().stream().anyMatch(value -> !nonnegative(value))
                || !matchesAccountingTotal(categoryDelivered, deliveredUnits)))
            throw new IllegalArgumentException("Invalid category service deliveries");
        requiredByCategory.forEach((category, units) -> {
            double deliveredCategory = deliveredByCategory == null
                    ? requiredUnits <= 0 ? 0.0 : deliveredUnits * units / requiredUnits
                    : deliveredByCategory.getOrDefault(category, 0.0);
            results.put(category, new ServiceCategoryResult(baselineByCategory.getOrDefault(category, 0.0),
                    units, Math.min(units, deliveredCategory)));
        });
        return new ServiceSectorAccount(settled.bodyId(), settled.cashCredits(),
                settled.householdReceiptsCredits(), settled.publicReceiptsCredits(),
                settled.factoryReceiptsCredits(), settled.consumerGoodsInputCredits(), settled.payrollCredits(),
                settled.paidWorkers(), settled.requiredServiceUnits(), settled.baselineServiceUnits(),
                settled.deliveredServiceUnits(), settled.unmetServiceUnits(), settled.lastSettledTurn(),
                settled.lastReceiptTurn(), results, settled.categoryReceipts(), settled.transportFuelInputCredits(),
                settled.transportFuelCoverage(), settled.transportReserveCredits(),
                settled.privateTransportReceiptsCredits(), settled.publicTransportReceiptsCredits(),
                settled.transportFuelPurchasedKg(), settled.transportFuelDemandKg(),
                settled.transportElectricityRequestedKwh(), settled.transportElectricityDeliveredKwh());
    }

    /** Adds a factory's paid service bill to local provider cash without implying service delivery. */
    public ServiceSectorAccount receiveFactoryPayment(double credits, long turn) {
        return receivePayments(0, 0, credits, turn);
    }

    /** Starts a daily receipt window even when no payer sends funds this turn. */
    public ServiceSectorAccount beginReceiptTurn(long turn) {
        if (turn < 0) throw new IllegalArgumentException("Invalid receipt turn");
        if (turn <= lastReceiptTurn) return this;
        return new ServiceSectorAccount(bodyId, cashCredits, 0, 0, 0,
                consumerGoodsInputCredits, payrollCredits, paidWorkers, requiredServiceUnits,
                baselineServiceUnits,
                deliveredServiceUnits, unmetServiceUnits, lastSettledTurn, turn, categoryResults,
                java.util.Map.of(), transportFuelInputCredits, transportFuelCoverage, transportReserveCredits,
                0.0, 0.0, transportFuelPurchasedKg, transportFuelDemandKg,
                transportElectricityRequestedKwh, transportElectricityDeliveredKwh);
    }

    /** Pays the aggregate provider workforce from opening local service cash. */
    public ServiceSectorAccount settlePayroll(double payroll, long workers) {
        if (!nonnegative(payroll) || workers < 0 || payroll > cashCredits + 1e-7) {
            throw new IllegalArgumentException("Service payroll exceeds available provider cash");
        }
        return new ServiceSectorAccount(bodyId, Math.max(0, cashCredits - payroll),
                householdReceiptsCredits, publicReceiptsCredits, factoryReceiptsCredits,
                consumerGoodsInputCredits, payroll, workers, requiredServiceUnits,
                baselineServiceUnits,
                deliveredServiceUnits, unmetServiceUnits, lastSettledTurn, lastReceiptTurn, categoryResults,
                categoryReceipts, transportFuelInputCredits, transportFuelCoverage, transportReserveCredits,
                privateTransportReceiptsCredits, publicTransportReceiptsCredits, transportFuelPurchasedKg,
                transportFuelDemandKg, transportElectricityRequestedKwh, transportElectricityDeliveredKwh);
    }

    /** Adds scenario-funded opening working capital without recording it as a payer receipt. */
    public ServiceSectorAccount withOpeningCapital(double credits) {
        if (!nonnegative(credits)) throw new IllegalArgumentException("Invalid opening service capital");
        return new ServiceSectorAccount(bodyId, cashCredits + credits, householdReceiptsCredits,
                publicReceiptsCredits, factoryReceiptsCredits, consumerGoodsInputCredits, payrollCredits,
                paidWorkers, requiredServiceUnits, baselineServiceUnits, deliveredServiceUnits,
                unmetServiceUnits, lastSettledTurn, lastReceiptTurn, categoryResults, categoryReceipts,
                transportFuelInputCredits, transportFuelCoverage, transportReserveCredits,
                privateTransportReceiptsCredits, publicTransportReceiptsCredits, transportFuelPurchasedKg,
                transportFuelDemandKg, transportElectricityRequestedKwh, transportElectricityDeliveredKwh);
    }

    /** Adds actual payer receipts and resets the per-turn receipt totals at the day boundary. */
    public ServiceSectorAccount receivePayments(double household, double publicFunds,
                                                double factory, long turn) {
        return receivePayments(household, publicFunds, factory, java.util.Map.of(), turn);
    }

    public ServiceSectorAccount receivePayments(double household, double publicFunds, double factory,
                                                java.util.Map<String, ServiceCategoryReceipt> receiptsByCategory,
                                                long turn) {
        if (!nonnegative(household) || !nonnegative(publicFunds) || !nonnegative(factory)
                || turn < 0) {
            throw new IllegalArgumentException("Invalid service-sector receipt");
        }
        boolean sameTurn = turn <= lastReceiptTurn;
        var categorized = new java.util.HashMap<String, ServiceCategoryReceipt>(
                sameTurn ? categoryReceipts : java.util.Map.of());
        if (receiptsByCategory != null) receiptsByCategory.forEach((category, receipt) ->
                categorized.merge(category, java.util.Objects.requireNonNull(receipt), ServiceCategoryReceipt::plus));
        return new ServiceSectorAccount(bodyId, cashCredits + household + publicFunds + factory,
                (sameTurn ? householdReceiptsCredits : 0) + household,
                (sameTurn ? publicReceiptsCredits : 0) + publicFunds,
                (sameTurn ? factoryReceiptsCredits : 0) + factory,
                consumerGoodsInputCredits, payrollCredits, paidWorkers, requiredServiceUnits,
                baselineServiceUnits,
                deliveredServiceUnits, unmetServiceUnits, lastSettledTurn, Math.max(lastReceiptTurn, turn),
                categoryResults, categorized, transportFuelInputCredits, transportFuelCoverage, transportReserveCredits,
                privateTransportReceiptsCredits, publicTransportReceiptsCredits, transportFuelPurchasedKg,
                transportFuelDemandKg, transportElectricityRequestedKwh, transportElectricityDeliveredKwh);
    }

    public ServiceSectorAccount receiveFactoryPayment(double credits,
            java.util.Map<String, ServiceCategoryReceipt> receiptsByCategory, long turn) {
        return receivePayments(0, 0, credits, receiptsByCategory, turn);
    }

    /** Compatibility helper for callers without an explicit turn; new settlement code should pass it. */
    public ServiceSectorAccount receiveFactoryPayment(double credits) {
        if (!nonnegative(credits)) throw new IllegalArgumentException("Invalid factory service payment");
        return new ServiceSectorAccount(bodyId, cashCredits + credits, householdReceiptsCredits,
                publicReceiptsCredits, factoryReceiptsCredits + credits, consumerGoodsInputCredits,
                payrollCredits, paidWorkers, requiredServiceUnits, baselineServiceUnits, deliveredServiceUnits,
                unmetServiceUnits, lastSettledTurn, lastReceiptTurn, categoryResults, categoryReceipts,
                transportFuelInputCredits, transportFuelCoverage, transportReserveCredits,
                privateTransportReceiptsCredits, publicTransportReceiptsCredits, transportFuelPurchasedKg,
                transportFuelDemandKg, transportElectricityRequestedKwh, transportElectricityDeliveredKwh);
    }

    /** Settles real local fuel purchases for planetary transportation. */
    public ServiceSectorAccount withTransportFuelSettlement(double credits, double coverage) {
        return withTransportFuelSettlement(credits, coverage, transportFuelDemandKg, transportFuelPurchasedKg);
    }

    public ServiceSectorAccount withTransportFuelSettlement(double credits, double coverage,
            java.util.Map<String, Double> purchasedKg) {
        return withTransportFuelSettlement(credits, coverage, transportFuelDemandKg, purchasedKg);
    }

    public ServiceSectorAccount withTransportFuelSettlement(double credits, double coverage,
            java.util.Map<String, Double> requestedKg, java.util.Map<String, Double> purchasedKg) {
        if (!nonnegative(credits) || credits > transportReserveCredits + settlementTolerance(credits, transportReserveCredits)
                || credits > cashCredits + settlementTolerance(credits, cashCredits) || !Double.isFinite(coverage)
                || coverage < 0 || coverage > 1) throw new IllegalArgumentException("Invalid transport fuel settlement: credits="
                + credits + ", reserve=" + transportReserveCredits + ", cash=" + cashCredits + ", coverage=" + coverage);
        if (purchasedKg == null || purchasedKg.entrySet().stream().anyMatch(entry -> entry.getKey() == null
                || entry.getKey().isBlank() || !nonnegative(entry.getValue())))
            throw new IllegalArgumentException("Invalid purchased transport fuel quantities");
        if (requestedKg == null || requestedKg.entrySet().stream().anyMatch(entry -> entry.getKey() == null
                || entry.getKey().isBlank() || !nonnegative(entry.getValue())))
            throw new IllegalArgumentException("Invalid requested transport fuel quantities");
        double reserveUsed = Math.min(transportReserveCredits, credits);
        return new ServiceSectorAccount(bodyId, Math.max(0, cashCredits - credits), householdReceiptsCredits,
                publicReceiptsCredits, factoryReceiptsCredits, consumerGoodsInputCredits, payrollCredits,
                paidWorkers, requiredServiceUnits, baselineServiceUnits, deliveredServiceUnits, unmetServiceUnits,
                lastSettledTurn, lastReceiptTurn, categoryResults, categoryReceipts,
                transportFuelInputCredits + credits, coverage,
                transportReserveCredits - reserveUsed, privateTransportReceiptsCredits,
                publicTransportReceiptsCredits, purchasedKg, requestedKg,
                transportElectricityRequestedKwh, transportElectricityDeliveredKwh);
    }

    private static double settlementTolerance(double left, double right) {
        return Math.max(1e-7, Math.max(Math.abs(left), Math.abs(right)) * 1e-12);
    }

    public ServiceSectorAccount beginTransportEnergySettlement() {
        return new ServiceSectorAccount(bodyId, cashCredits, householdReceiptsCredits, publicReceiptsCredits,
                factoryReceiptsCredits, consumerGoodsInputCredits, payrollCredits, paidWorkers,
                requiredServiceUnits, baselineServiceUnits, deliveredServiceUnits, unmetServiceUnits,
                lastSettledTurn, lastReceiptTurn, categoryResults, categoryReceipts, 0.0,
                transportFuelCoverage, transportReserveCredits, privateTransportReceiptsCredits,
                publicTransportReceiptsCredits, transportFuelPurchasedKg, transportFuelDemandKg, 0, 0);
    }

    public ServiceSectorAccount withTransportElectricitySettlement(double credits) {
        return withTransportElectricitySettlement(credits, transportElectricityRequestedKwh,
                transportElectricityDeliveredKwh);
    }

    public ServiceSectorAccount withTransportElectricitySettlement(double credits, double requestedKwh,
            double deliveredKwh) {
        if (!nonnegative(credits) || credits > transportReserveCredits + 1e-7
                || credits > cashCredits + 1e-7 || !nonnegative(requestedKwh)
                || !nonnegative(deliveredKwh) || exceedsWithTolerance(deliveredKwh, requestedKwh))
            throw new IllegalArgumentException("Transport electricity exceeds reserved service cash");
        return new ServiceSectorAccount(bodyId, Math.max(0, cashCredits - credits), householdReceiptsCredits,
                publicReceiptsCredits, factoryReceiptsCredits, consumerGoodsInputCredits, payrollCredits,
                paidWorkers, requiredServiceUnits, baselineServiceUnits, deliveredServiceUnits, unmetServiceUnits,
                lastSettledTurn, lastReceiptTurn, categoryResults, categoryReceipts,
                transportFuelInputCredits + credits, transportFuelCoverage,
                transportReserveCredits - credits, privateTransportReceiptsCredits,
                publicTransportReceiptsCredits, transportFuelPurchasedKg, transportFuelDemandKg,
                requestedKwh, deliveredKwh);
    }

    public ServiceSectorAccount withAdditionalTransportReserve(double credits) {
        if (!nonnegative(credits) || transportReserveCredits + credits > cashCredits + 1e-7)
            throw new IllegalArgumentException("Transport reserve exceeds service-sector cash");
        return new ServiceSectorAccount(bodyId, cashCredits, householdReceiptsCredits, publicReceiptsCredits,
                factoryReceiptsCredits, consumerGoodsInputCredits, payrollCredits, paidWorkers,
                requiredServiceUnits, baselineServiceUnits, deliveredServiceUnits, unmetServiceUnits,
                lastSettledTurn, lastReceiptTurn, categoryResults, categoryReceipts, transportFuelInputCredits,
                transportFuelCoverage, transportReserveCredits + credits, privateTransportReceiptsCredits,
                publicTransportReceiptsCredits, transportFuelPurchasedKg, transportFuelDemandKg,
                transportElectricityRequestedKwh, transportElectricityDeliveredKwh);
    }

    /** Releases transport receipts not consumed by this day's fuel or electricity purchases. */
    public ServiceSectorAccount releaseUnusedTransportReserve() {
        if (transportReserveCredits <= 0) return this;
        return new ServiceSectorAccount(bodyId, cashCredits, householdReceiptsCredits, publicReceiptsCredits,
                factoryReceiptsCredits, consumerGoodsInputCredits, payrollCredits, paidWorkers,
                requiredServiceUnits, baselineServiceUnits, deliveredServiceUnits, unmetServiceUnits,
                lastSettledTurn, lastReceiptTurn, categoryResults, categoryReceipts,
                transportFuelInputCredits, transportFuelCoverage, 0, privateTransportReceiptsCredits,
                publicTransportReceiptsCredits, transportFuelPurchasedKg, transportFuelDemandKg,
                transportElectricityRequestedKwh, transportElectricityDeliveredKwh);
    }

    public ServiceSectorAccount withPrivateTransportReceipt(double credits) {
        return withTransportReceipt(credits, true);
    }

    public ServiceSectorAccount withPublicTransportReceipt(double credits) {
        return withTransportReceipt(credits, false);
    }

    private ServiceSectorAccount withTransportReceipt(double credits, boolean privatePayer) {
        if (!nonnegative(credits)) throw new IllegalArgumentException("Invalid transport receipt");
        return new ServiceSectorAccount(bodyId, cashCredits, householdReceiptsCredits, publicReceiptsCredits,
                factoryReceiptsCredits, consumerGoodsInputCredits, payrollCredits, paidWorkers,
                requiredServiceUnits, baselineServiceUnits, deliveredServiceUnits, unmetServiceUnits,
                lastSettledTurn, lastReceiptTurn, categoryResults, categoryReceipts, transportFuelInputCredits,
                transportFuelCoverage, transportReserveCredits,
                privateTransportReceiptsCredits + (privatePayer ? credits : 0),
                publicTransportReceiptsCredits + (privatePayer ? 0 : credits), transportFuelPurchasedKg,
                transportFuelDemandKg, transportElectricityRequestedKwh, transportElectricityDeliveredKwh);
    }

    /** Coverage against baseline resident, public and factory demand, excluding optional purchases. */
    public double coverage() {
        return Math.clamp(coverageRatio(), 0.0, 1.0);
    }

    public double coverageRatio() {
        if (baselineServiceUnits <= 0.0) return 1.0;
        double ratio = deliveredServiceUnits / baselineServiceUnits;
        return Double.isFinite(ratio) ? ratio : Double.MAX_VALUE;
    }

    public double categoryCoverageRatio(String categoryId) {
        ServiceCategoryResult result = categoryResults.get(categoryId);
        return result == null ? coverageRatio() : result.deliveryRatio();
    }

    private static java.util.Map<String, Double> requiredByCategoryOrEmpty(
            java.util.Map<String, Double> requiredByCategory) {
        return requiredByCategory == null ? java.util.Map.of() : requiredByCategory;
    }

    private static boolean matchesAccountingTotal(double actual, double expected) {
        return Math.abs(actual - expected) <= accountingTolerance(actual, expected);
    }

    private static boolean exceedsWithTolerance(double actual, double limit) {
        return actual - limit > accountingTolerance(actual, limit);
    }

    private static double accountingTolerance(double first, double second) {
        return Math.max(1e-7, Math.max(Math.abs(first), Math.abs(second)) * 1e-12);
    }

    private static boolean nonnegative(double value) {
        return Double.isFinite(value) && value >= 0.0;
    }
}
