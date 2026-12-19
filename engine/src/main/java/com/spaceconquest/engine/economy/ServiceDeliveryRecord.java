package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.PhysicalUnitRounding;

/** Body-local service delivery statistics. Service workers are paid directly and this record holds no cash. */
public record ServiceDeliveryRecord(String bodyId, double householdReceiptsCredits, double publicReceiptsCredits,
                                   double factoryReceiptsCredits,
                                   double consumerGoodsInputCredits, double payrollCredits,
                                   long paidWorkers, double requiredServiceUnits,
                                   double baselineServiceUnits, double deliveredServiceUnits,
                                   double unmetServiceUnits, long lastSettledTurn, long lastReceiptTurn,
                                   java.util.Map<String, ServiceCategoryResult> categoryResults,
                                   java.util.Map<String, ServiceCategoryReceipt> categoryReceipts,
                                   double transportFuelInputCredits, double transportFuelCoverage,
                                   double privateTransportReceiptsCredits,
                                   double publicTransportReceiptsCredits,
                                   java.util.Map<String, Double> transportFuelPurchasedKg,
                                   java.util.Map<String, Double> transportFuelDemandKg,
                                   double transportElectricityRequestedKwh,
                                   double transportElectricityDeliveredKwh) {
    public ServiceDeliveryRecord {
        // This record reports deliveries and direct payments; it does not hold cash or reserves.
        categoryResults = categoryResults == null ? java.util.Map.of() : java.util.Map.copyOf(categoryResults);
        categoryReceipts = categoryReceipts == null ? java.util.Map.of() : java.util.Map.copyOf(categoryReceipts);
        transportFuelPurchasedKg = PhysicalUnitRounding.kilograms(transportFuelPurchasedKg);
        transportFuelDemandKg = PhysicalUnitRounding.kilograms(transportFuelDemandKg);
        transportElectricityRequestedKwh = PhysicalUnitRounding.kilowattHours(transportElectricityRequestedKwh);
        transportElectricityDeliveredKwh = PhysicalUnitRounding.kilowattHours(transportElectricityDeliveredKwh);
        if (bodyId == null || bodyId.isBlank()
                || !nonnegative(householdReceiptsCredits) || !nonnegative(publicReceiptsCredits)
                || !nonnegative(factoryReceiptsCredits)
                || !nonnegative(consumerGoodsInputCredits) || !nonnegative(payrollCredits)
                || !nonnegative(transportFuelInputCredits)
                || !nonnegative(privateTransportReceiptsCredits) || !nonnegative(publicTransportReceiptsCredits)
                || !nonnegative(transportElectricityRequestedKwh)
                || !nonnegative(transportElectricityDeliveredKwh)
                || exceedsWithTolerance(transportElectricityDeliveredKwh, transportElectricityRequestedKwh)
                || !Double.isFinite(transportFuelCoverage)
                || transportFuelCoverage < 0 || transportFuelCoverage > 1
                || paidWorkers < 0 || !nonnegative(requiredServiceUnits)
                || !nonnegative(baselineServiceUnits) || exceedsWithTolerance(baselineServiceUnits, requiredServiceUnits)
                || !nonnegative(deliveredServiceUnits)
                || !nonnegative(unmetServiceUnits) || lastSettledTurn < -1 || lastReceiptTurn < -1) {
            throw new IllegalArgumentException("Invalid service delivery record");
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

    public static ServiceDeliveryRecord empty(String bodyId) {
        return new ServiceDeliveryRecord(bodyId, 0, 0, 0, 0, 0, 0L,
                0, 0, 0, 0, -1, -1, java.util.Map.of(), java.util.Map.of(),
                0, 0, 0, 0, java.util.Map.of(), java.util.Map.of(), 0, 0);
    }

    /** Records service delivery; the receipts and costs are same-turn direct payments, never a cash balance. */
    public ServiceDeliveryRecord settle(double householdReceipts, double publicReceipts,
                                       double inputCosts, double payroll, long workers,
                                       double deliveredUnits, double unmetUnits, long turn) {
        return settleAgainstRequirement(householdReceipts, publicReceipts, 0.0, inputCosts, payroll,
                workers, deliveredUnits + unmetUnits, deliveredUnits + unmetUnits,
                deliveredUnits, turn);
    }

    public ServiceDeliveryRecord settle(double householdReceipts, double publicReceipts,
                                       double factoryReceipts, double inputCosts, double payroll,
                                       long workers, double deliveredUnits, double unmetUnits, long turn) {
        return settleAgainstRequirement(householdReceipts, publicReceipts, factoryReceipts,
                inputCosts, payroll, workers, deliveredUnits + unmetUnits,
                deliveredUnits + unmetUnits, deliveredUnits, turn);
    }

    /** Records output that may exceed the requirement, allowing a real surplus efficiency bonus. */
    public ServiceDeliveryRecord settleAgainstRequirement(double householdReceipts, double publicReceipts,
                                                         double inputCosts, double payroll, long workers,
                                                         double requiredUnits, double deliveredUnits, long turn) {
        return settleAgainstRequirement(householdReceipts, publicReceipts, 0.0,
                inputCosts, payroll, workers, requiredUnits, requiredUnits, deliveredUnits, turn);
    }

    public ServiceDeliveryRecord settleAgainstRequirement(double householdReceipts, double publicReceipts,
                                                         double factoryReceipts, double inputCosts,
                                                         double payroll, long workers, double requiredUnits,
                                                         double deliveredUnits, long turn) {
        return settleAgainstRequirement(householdReceipts, publicReceipts, factoryReceipts,
                inputCosts, payroll, workers, requiredUnits, requiredUnits, deliveredUnits, turn);
    }

    public ServiceDeliveryRecord settleAgainstRequirement(double householdReceipts, double publicReceipts,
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
        double unmet = Math.max(0.0, requiredUnits - deliveredUnits);
        return new ServiceDeliveryRecord(bodyId,
                householdReceipts, publicReceipts, factoryReceipts, inputCosts, payroll, workers,
                requiredUnits, baselineUnits, deliveredUnits, unmet, turn, turn, java.util.Map.of(),
                java.util.Map.of(), transportFuelInputCredits, transportFuelCoverage,
                privateTransportReceiptsCredits, publicTransportReceiptsCredits,
                transportFuelPurchasedKg, transportFuelDemandKg, transportElectricityRequestedKwh,
                transportElectricityDeliveredKwh);
    }

    public ServiceDeliveryRecord settleAgainstCategories(double householdReceipts, double publicReceipts,
                                                         double factoryReceipts, double inputCosts,
                                                         double payroll, long workers, double requiredUnits,
                                                         double baselineUnits, double deliveredUnits, long turn,
                                                         java.util.Map<String, Double> requiredByCategory) {
        return settleAgainstCategories(householdReceipts, publicReceipts, factoryReceipts,
                inputCosts, payroll, workers, requiredUnits, baselineUnits, deliveredUnits, turn,
                requiredByCategory, null);
    }

    public ServiceDeliveryRecord settleAgainstCategories(double householdReceipts, double publicReceipts,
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

    public ServiceDeliveryRecord settleAgainstCategories(double householdReceipts, double publicReceipts,
                                                         double factoryReceipts, double inputCosts,
                                                         double payroll, long workers, double requiredUnits,
                                                         double baselineUnits, double deliveredUnits, long turn,
                                                         java.util.Map<String, Double> requiredByCategory,
                                                         java.util.Map<String, Double> baselineByCategory,
                                                         java.util.Map<String, Double> deliveredByCategory) {
        ServiceDeliveryRecord settled = settleAgainstRequirement(householdReceipts, publicReceipts,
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
        return new ServiceDeliveryRecord(settled.bodyId(),
                settled.householdReceiptsCredits(), settled.publicReceiptsCredits(),
                settled.factoryReceiptsCredits(), settled.consumerGoodsInputCredits(), settled.payrollCredits(),
                settled.paidWorkers(), settled.requiredServiceUnits(), settled.baselineServiceUnits(),
                settled.deliveredServiceUnits(), settled.unmetServiceUnits(), settled.lastSettledTurn(),
                settled.lastReceiptTurn(), results, settled.categoryReceipts(), settled.transportFuelInputCredits(),
                settled.transportFuelCoverage(),
                settled.privateTransportReceiptsCredits(), settled.publicTransportReceiptsCredits(),
                settled.transportFuelPurchasedKg(), settled.transportFuelDemandKg(),
                settled.transportElectricityRequestedKwh(), settled.transportElectricityDeliveredKwh());
    }

    /** Records factory service receipts paid directly to service workers. */
    public ServiceDeliveryRecord receiveFactoryPayment(double credits, long turn) {
        return receivePayments(0, 0, credits, turn);
    }

    /** Direct service-sector receipts exclude passenger, public and freight transport charges. */
    public double directServiceReceiptsCredits() {
        return Math.max(0, householdReceiptsCredits + publicReceiptsCredits + factoryReceiptsCredits
                - privateTransportReceiptsCredits - publicTransportReceiptsCredits);
    }

    /** Starts a daily receipt window even when no payer sends funds this turn. */
    public ServiceDeliveryRecord beginReceiptTurn(long turn) {
        if (turn < 0) throw new IllegalArgumentException("Invalid receipt turn");
        if (turn <= lastReceiptTurn) return this;
        return new ServiceDeliveryRecord(bodyId, 0, 0, 0,
                consumerGoodsInputCredits, payrollCredits, paidWorkers, requiredServiceUnits,
                baselineServiceUnits,
                deliveredServiceUnits, unmetServiceUnits, lastSettledTurn, turn, categoryResults,
                java.util.Map.of(), transportFuelInputCredits, transportFuelCoverage,
                0.0, 0.0, transportFuelPurchasedKg, transportFuelDemandKg,
                transportElectricityRequestedKwh, transportElectricityDeliveredKwh);
    }

    /** Records direct service worker pay; no employer cash account is created. */
    public ServiceDeliveryRecord settlePayroll(double payroll, long workers) {
        if (!nonnegative(payroll) || workers < 0) {
            throw new IllegalArgumentException("Invalid direct service payroll");
        }
        return new ServiceDeliveryRecord(bodyId,
                householdReceiptsCredits, publicReceiptsCredits, factoryReceiptsCredits,
                consumerGoodsInputCredits, payroll, workers, requiredServiceUnits,
                baselineServiceUnits,
                deliveredServiceUnits, unmetServiceUnits, lastSettledTurn, lastReceiptTurn, categoryResults,
                categoryReceipts, transportFuelInputCredits, transportFuelCoverage,
                privateTransportReceiptsCredits, publicTransportReceiptsCredits, transportFuelPurchasedKg,
                transportFuelDemandKg, transportElectricityRequestedKwh, transportElectricityDeliveredKwh);
    }

    /** Adds actual payer receipts and resets the per-turn receipt totals at the day boundary. */
    public ServiceDeliveryRecord receivePayments(double household, double publicFunds,
                                                double factory, long turn) {
        return receivePayments(household, publicFunds, factory, java.util.Map.of(), turn);
    }

    public ServiceDeliveryRecord receivePayments(double household, double publicFunds, double factory,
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
        return new ServiceDeliveryRecord(bodyId,
                (sameTurn ? householdReceiptsCredits : 0) + household,
                (sameTurn ? publicReceiptsCredits : 0) + publicFunds,
                (sameTurn ? factoryReceiptsCredits : 0) + factory,
                consumerGoodsInputCredits, payrollCredits, paidWorkers, requiredServiceUnits,
                baselineServiceUnits,
                deliveredServiceUnits, unmetServiceUnits, lastSettledTurn, Math.max(lastReceiptTurn, turn),
                categoryResults, categorized, transportFuelInputCredits, transportFuelCoverage,
                privateTransportReceiptsCredits, publicTransportReceiptsCredits, transportFuelPurchasedKg,
                transportFuelDemandKg, transportElectricityRequestedKwh, transportElectricityDeliveredKwh);
    }

    public ServiceDeliveryRecord receiveFactoryPayment(double credits,
            java.util.Map<String, ServiceCategoryReceipt> receiptsByCategory, long turn) {
        return receivePayments(0, 0, credits, receiptsByCategory, turn);
    }

    /** Compatibility helper for callers without an explicit turn; new settlement code should pass it. */
    public ServiceDeliveryRecord receiveFactoryPayment(double credits) {
        if (!nonnegative(credits)) throw new IllegalArgumentException("Invalid factory service payment");
        return new ServiceDeliveryRecord(bodyId, householdReceiptsCredits,
                publicReceiptsCredits, factoryReceiptsCredits + credits, consumerGoodsInputCredits,
                payrollCredits, paidWorkers, requiredServiceUnits, baselineServiceUnits, deliveredServiceUnits,
                unmetServiceUnits, lastSettledTurn, lastReceiptTurn, categoryResults, categoryReceipts,
                transportFuelInputCredits, transportFuelCoverage,
                privateTransportReceiptsCredits, publicTransportReceiptsCredits, transportFuelPurchasedKg,
                transportFuelDemandKg, transportElectricityRequestedKwh, transportElectricityDeliveredKwh);
    }

    /** Settles real local fuel purchases for planetary transportation. */
    public ServiceDeliveryRecord withTransportFuelSettlement(double credits, double coverage) {
        return withTransportFuelSettlement(credits, coverage, transportFuelDemandKg, transportFuelPurchasedKg);
    }

    public ServiceDeliveryRecord withTransportFuelSettlement(double credits, double coverage,
            java.util.Map<String, Double> purchasedKg) {
        return withTransportFuelSettlement(credits, coverage, transportFuelDemandKg, purchasedKg);
    }

    public ServiceDeliveryRecord withTransportFuelSettlement(double credits, double coverage,
            java.util.Map<String, Double> requestedKg, java.util.Map<String, Double> purchasedKg) {
        if (!nonnegative(credits) || !Double.isFinite(coverage)
                || coverage < 0 || coverage > 1) throw new IllegalArgumentException("Invalid transport fuel settlement: credits="
                + credits + ", coverage=" + coverage);
        if (purchasedKg == null || purchasedKg.entrySet().stream().anyMatch(entry -> entry.getKey() == null
                || entry.getKey().isBlank() || !nonnegative(entry.getValue())))
            throw new IllegalArgumentException("Invalid purchased transport fuel quantities");
        if (requestedKg == null || requestedKg.entrySet().stream().anyMatch(entry -> entry.getKey() == null
                || entry.getKey().isBlank() || !nonnegative(entry.getValue())))
            throw new IllegalArgumentException("Invalid requested transport fuel quantities");
        return new ServiceDeliveryRecord(bodyId, householdReceiptsCredits,
                publicReceiptsCredits, factoryReceiptsCredits, consumerGoodsInputCredits, payrollCredits,
                paidWorkers, requiredServiceUnits, baselineServiceUnits, deliveredServiceUnits, unmetServiceUnits,
                lastSettledTurn, lastReceiptTurn, categoryResults, categoryReceipts,
                transportFuelInputCredits + credits, coverage,
                privateTransportReceiptsCredits,
                publicTransportReceiptsCredits, purchasedKg, requestedKg,
                transportElectricityRequestedKwh, transportElectricityDeliveredKwh);
    }

    private static double settlementTolerance(double left, double right) {
        return Math.max(1e-7, Math.max(Math.abs(left), Math.abs(right)) * 1e-12);
    }

    public ServiceDeliveryRecord beginTransportEnergySettlement() {
        return new ServiceDeliveryRecord(bodyId, householdReceiptsCredits, publicReceiptsCredits,
                factoryReceiptsCredits, consumerGoodsInputCredits, payrollCredits, paidWorkers,
                requiredServiceUnits, baselineServiceUnits, deliveredServiceUnits, unmetServiceUnits,
                lastSettledTurn, lastReceiptTurn, categoryResults, categoryReceipts, 0.0,
                transportFuelCoverage, privateTransportReceiptsCredits,
                publicTransportReceiptsCredits, transportFuelPurchasedKg, transportFuelDemandKg, 0, 0);
    }

    public ServiceDeliveryRecord withTransportElectricitySettlement(double credits) {
        return withTransportElectricitySettlement(credits, transportElectricityRequestedKwh,
                transportElectricityDeliveredKwh);
    }

    public ServiceDeliveryRecord withTransportElectricitySettlement(double credits, double requestedKwh,
            double deliveredKwh) {
        if (!nonnegative(credits) || !nonnegative(requestedKwh)
                || !nonnegative(deliveredKwh) || exceedsWithTolerance(deliveredKwh, requestedKwh))
            throw new IllegalArgumentException("Invalid direct transport electricity settlement");
        return new ServiceDeliveryRecord(bodyId, householdReceiptsCredits,
                publicReceiptsCredits, factoryReceiptsCredits, consumerGoodsInputCredits, payrollCredits,
                paidWorkers, requiredServiceUnits, baselineServiceUnits, deliveredServiceUnits, unmetServiceUnits,
                lastSettledTurn, lastReceiptTurn, categoryResults, categoryReceipts,
                transportFuelInputCredits + credits, transportFuelCoverage,
                privateTransportReceiptsCredits,
                publicTransportReceiptsCredits, transportFuelPurchasedKg, transportFuelDemandKg,
                requestedKwh, deliveredKwh);
    }

    public ServiceDeliveryRecord withPrivateTransportReceipt(double credits) {
        return withTransportReceipt(credits, true);
    }

    public ServiceDeliveryRecord withPublicTransportReceipt(double credits) {
        return withTransportReceipt(credits, false);
    }

    private ServiceDeliveryRecord withTransportReceipt(double credits, boolean privatePayer) {
        if (!nonnegative(credits)) throw new IllegalArgumentException("Invalid transport receipt");
        return new ServiceDeliveryRecord(bodyId, householdReceiptsCredits, publicReceiptsCredits,
                factoryReceiptsCredits, consumerGoodsInputCredits, payrollCredits, paidWorkers,
                requiredServiceUnits, baselineServiceUnits, deliveredServiceUnits, unmetServiceUnits,
                lastSettledTurn, lastReceiptTurn, categoryResults, categoryReceipts, transportFuelInputCredits,
                transportFuelCoverage,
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
