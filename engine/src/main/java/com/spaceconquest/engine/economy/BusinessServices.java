package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.*;
import java.util.*;

/** Settles facility service invoices locally and carries genuinely unfunded bills. */
public final class BusinessServices {
    public record Result(GameState state, Map<String, Double> paidByOwner) {}
    private BusinessServices() {}
    public static String ownerPrefix(String owner) { return owner.length() + ":" + owner + ":"; }
    public static String facilityBill(String owner, String asset) { return ownerPrefix(owner) + "facility:" + asset; }
    public static String factoryServiceBill(String owner, String asset) { return ownerPrefix(owner) + "factory-service:" + asset; }
    public static String factoryTransportBill(String owner, String asset) { return ownerPrefix(owner) + "factory-transport:" + asset; }
    public static String shipBill(String owner, String asset) { return ownerPrefix(owner) + "ship:" + asset; }
    public static Result settle(GameState state) {
        var due = new HashMap<>(state.businessLedger().unpaidExpenses());
        var dueCreditors = new HashMap<>(state.businessLedger().unpaidExpenseCreditors());
        var paidByOwner = new HashMap<String, Double>(); var transport = new HashMap<String, Double>();
        var cashServicePayments = new HashMap<String, Double>();
        var factoryServiceReceipts = new HashMap<String, Double>();
        var factoryTransportReceipts = new HashMap<String, Double>();
        var factoryCategoryReceipts = new HashMap<String, Map<String, ServiceCategoryReceipt>>();
        var activeBills = new HashSet<String>();
        var financialTransfers = new ArrayList<FinancialDebtLedger.CashTransfer>();
        var accounts = new LinkedHashMap<String, IndustryAccount>();
        state.industryAccounts().forEach(a -> accounts.put(a.facilityId(), a));
        var privateUtilityRevenueRequirements = new HashMap<String, Double>();
        var utilityPolicy = PrivateUtilitySubscriptionPolicy.load();
        Map<String, Double> inputCostsByBody = inputCostsByBody(state, accounts);
        Map<String, Double> freightRatesByBody = FactoryFreightPolicy.ratesByBody(state, inputCostsByBody);
        double clearing = state.businessLedger().serviceClearingCredits();
        var financialJournal = state.financialDebtLedger();
        for (var facility : state.industrialFacilities()) {
            if (IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()) || facility.tier() <= 0) continue;
            var account = accounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
            double alreadyPaid = account.maintenanceCostsCredits();
            double prepaidServiceMaintenance = Math.min(alreadyPaid,
                    OperatingReservePolicy.maintenance(facility));
            String bill = facilityBill(facility.ownerEntityId(), facility.id()); activeBills.add(bill);
            double invoice = due.getOrDefault(bill, 0.0)
                    + Math.max(0, FacilitySupplyPricing.declaredMaintenance(facility) - prepaidServiceMaintenance);
            boolean privateOwner = IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType());
            double available = privateOwner ? EconomicOwnership.cash(state, facility.ownerEntityId()) : Math.max(0, account.operatingCashCredits());
            double payment = Math.min(available, invoice);
            if (privateOwner) state = BusinessCash.change(state, facility.ownerEntityId(), -payment);
            else account = account.withOperatingCash(account.operatingCashCredits() - payment);
            double maintenancePayment = prepaidServiceMaintenance + payment;
            if (maintenancePayment > 0) {
                String payerType = privateOwner ? servicePayerType(state, facility.ownerEntityId()) : "INDUSTRY_ACCOUNT";
                String payerId = privateOwner ? facility.ownerEntityId() : facility.id();
                String payerCash = privateOwner ? "CASH" : "OPERATING_CASH";
                financialTransfers.add(new FinancialDebtLedger.CashTransfer(payerType, payerId, payerCash,
                        "SERVICE_WORKERS", facility.planetId(), "DIRECT_PAYMENT", maintenancePayment, state.turn(),
                        "FACILITY_MAINTENANCE_SERVICE_PAYMENT", facility.id()));
                factoryServiceReceipts.merge(facility.planetId(), maintenancePayment, Double::sum);
            }
            double requiredMaintenance = FacilitySupplyPricing.declaredMaintenance(facility);
            double paidMaintenanceFraction = requiredMaintenance <= 1e-9 ? 1.0
                    : Math.clamp(maintenancePayment / requiredMaintenance, 0, 1);
            accounts.put(facility.id(), account.withMaintenanceCost(payment)
                    .withMaintenanceCoverage(Math.min(account.maintenanceCoverageFraction(), paidMaintenanceFraction)));
            due.put(bill, Math.max(0, invoice - payment));
            dueCreditors.put(bill, new BusinessCreditor("SERVICE_WORKERS", facility.planetId()));
            paidByOwner.merge(facility.ownerEntityId(), maintenancePayment, Double::sum);

            String factoryBill = factoryServiceBill(facility.ownerEntityId(), facility.id());
            String factoryFreightBill = factoryTransportBill(facility.ownerEntityId(), facility.id());
            activeBills.add(factoryBill);
            activeBills.add(factoryFreightBill);
            var servicePolicy = ServiceSectorPolicy.load();
            var categoryPolicy = ServiceCategoryPolicy.load();
            var operatingDecision = state.businessLedger().operatingDecisions().get(facility.id());
            double optionalServiceUnits = FactoryServicePurchasePolicy.optionalUnits(servicePolicy,
                    categoryPolicy, facility.applicationId(), operatingDecision, account.paidWorkers());
            Map<String, Double> categoryDemand = new HashMap<>(
                    categoryPolicy.factoryDemand(account.paidWorkers(), facility.applicationId()));
            double requiredServiceUnits = categoryDemand.values().stream().mapToDouble(Double::doubleValue).sum();
            double serviceInvoice = due.getOrDefault(factoryBill, 0.0)
                    + categoryPolicy.requirementCredits(categoryDemand)
                    + optionalServiceUnits * categoryPolicy.requirementCredits(categoryDemand)
                    / Math.max(1e-9, requiredServiceUnits);
            double freightCost = due.getOrDefault(factoryFreightBill, 0.0)
                    + freightInvoice(facility, account, freightRatesByBody);
            double factoryAvailable = privateOwner ? Math.max(0, EconomicOwnership.cash(state, facility.ownerEntityId()))
                    : Math.max(0, account.operatingCashCredits());
            double servicePayment = Math.min(factoryAvailable, serviceInvoice);
            double freightPayment = Math.min(Math.max(0, factoryAvailable - servicePayment), freightCost);
            double factoryPayment = servicePayment + freightPayment;
            if (privateOwner) {
                state = BusinessCash.change(state, facility.ownerEntityId(), -factoryPayment);
                FinancialDebtLedger.CashTransfer transfer = factoryPaymentTransfer(state, facility, factoryPayment);
                if (transfer != null) financialTransfers.add(transfer);
            } else {
                account = account.withOperatingCash(account.operatingCashCredits() - factoryPayment);
                accounts.put(facility.id(), account);
                if (factoryPayment > 0) financialTransfers.add(new FinancialDebtLedger.CashTransfer(
                        "INDUSTRY_ACCOUNT", facility.id(), "OPERATING_CASH", "SERVICE_WORKERS",
                        facility.planetId(), "DIRECT_PAYMENT", factoryPayment, state.turn(),
                        "FACTORY_SERVICE_PAYMENT", facility.id()));
            }
            if (factoryPayment > 0) {
                if (servicePayment > 0) factoryServiceReceipts.merge(facility.planetId(), servicePayment, Double::sum);
                if (freightPayment > 0) factoryTransportReceipts.merge(facility.planetId(), freightPayment, Double::sum);
                if (optionalServiceUnits > 0 && requiredServiceUnits > 0) {
                    double optionalPerUnit = optionalServiceUnits / requiredServiceUnits;
                    categoryDemand.replaceAll((category, units) -> units * (1 + optionalPerUnit));
                }
                if (servicePayment > 0) factoryCategoryReceipts.merge(facility.planetId(),
                        ServiceReceiptAllocation.split(servicePayment,
                                categoryPolicy.valueWeightedDemand(categoryDemand),
                                ServiceReceiptAllocation.Payer.FACTORY), ServiceReceiptAllocation::plus);
                paidByOwner.merge(facility.ownerEntityId(), factoryPayment, Double::sum);
                transport.merge(facility.ownerEntityId(), factoryPayment, Double::sum);
            }
            due.put(factoryBill, Math.max(0, serviceInvoice - servicePayment));
            due.put(factoryFreightBill, Math.max(0, freightCost - freightPayment));
            BusinessCreditor serviceCreditor = new BusinessCreditor("SERVICE_WORKERS", facility.planetId());
            dueCreditors.put(factoryBill, serviceCreditor);
            dueCreditors.put(factoryFreightBill, serviceCreditor);
            if (privateOwner && utilityPolicy.isProvider(facility.applicationId())) {
                double maintenanceUnpaid = Math.max(0, invoice - payment);
                double operatingResult = accounts.getOrDefault(facility.id(), account).realizedResultCredits();
                double requiredRevenue = Math.max(0, serviceInvoice + freightCost + maintenanceUnpaid - operatingResult);
                if (requiredRevenue > 0) privateUtilityRevenueRequirements.put(facility.id(), requiredRevenue);
            }
        }
        var policy = SupplyPricingPolicy.current();
        for (var fleet : state.fleets()) {
            boolean working = fleet.location().inTransit() || fleet.hasInterstellarOrder() || state.tradeRoutes().stream()
                    .anyMatch(r -> r.carrierCommitted() && fleet.ships().stream().anyMatch(s -> r.assignedFreighterIds().contains(s.id())));
            for (var ship : fleet.ships()) {
                if (!BusinessAssets.carrier(state, ship)) continue;
                String bill = shipBill(fleet.ownerEntityId(), ship.id()); activeBills.add(bill);
                double invoice = due.getOrDefault(bill, 0.0) + BusinessAssets.shipValue(state, fleet, ship)
                        * policy.transportMaintenanceDailyFraction() + (working ? policy.transportOperatingCreditsPerDay() : 0);
                double payment = Math.min(Math.max(0, EconomicOwnership.cash(state, fleet.ownerEntityId())), invoice);
                state = BusinessCash.change(state, fleet.ownerEntityId(), -payment);
                String serviceWorkforceBodyId = localServiceWorkforceBodyId(state, fleet);
                if (payment > 0 && serviceWorkforceBodyId != null) {
                    financialTransfers.add(new FinancialDebtLedger.CashTransfer(
                            servicePayerType(state, fleet.ownerEntityId()), fleet.ownerEntityId(), "CASH",
                            "SERVICE_WORKERS", serviceWorkforceBodyId, "DIRECT_PAYMENT", payment, state.turn(),
                            "SHIP_OPERATING_SERVICE_PAYMENT", ship.id()));
                    factoryServiceReceipts.merge(serviceWorkforceBodyId, payment, Double::sum);
                } else {
                    cashServicePayments.merge(fleet.ownerEntityId(), payment, Double::sum);
                    clearing += payment;
                }
                due.put(bill, Math.max(0, invoice - payment));
                dueCreditors.put(bill, serviceWorkforceBodyId == null
                        ? new BusinessCreditor("SERVICE_CLEARING", "global")
                        : new BusinessCreditor("SERVICE_WORKERS", serviceWorkforceBodyId));
                paidByOwner.merge(fleet.ownerEntityId(), payment, Double::sum);
                transport.merge(fleet.ownerEntityId(), payment, Double::sum);
            }
        }
        if (!privateUtilityRevenueRequirements.isEmpty()) {
            GameState utilityInput = state.toBuilder().industryAccounts(List.copyOf(accounts.values())).build();
            var utility = PrivateUtilitySubscriptionSettlement.settle(utilityInput, accounts,
                    privateUtilityRevenueRequirements);
            state = utility.state();
            accounts.clear();
            accounts.putAll(utility.industryAccounts());
            utility.industryPaymentsByOwner().forEach((owner, amount) -> {
                paidByOwner.merge(owner, amount, Double::sum);
                transport.merge(owner, amount, Double::sum);
            });
            financialTransfers.addAll(utility.transfers());
        }
        due.entrySet().removeIf(e -> e.getValue() <= 1e-9);
        dueCreditors.keySet().retainAll(due.keySet());
        var books = new HashMap<>(state.businessLedger().accounts());
        var owners = new HashSet<>(books.keySet()); state.empires().forEach(e -> owners.add(e.id())); state.corporations().forEach(c -> owners.add(c.id()));
        // A sale or removal does not transfer the former owner's old invoices to the new owner.
        for (String owner : new TreeSet<>(owners)) for (String bill : new TreeSet<>(due.keySet())) {
            if (activeBills.contains(bill) || !bill.startsWith(ownerPrefix(owner))) continue;
            double payment = Math.min(Math.max(0, EconomicOwnership.cash(state, owner)), due.get(bill));
            state = BusinessCash.change(state, owner, -payment); clearing += payment;
            cashServicePayments.merge(owner, payment, Double::sum);
            due.put(bill, due.get(bill) - payment);
            paidByOwner.merge(owner, payment, Double::sum); transport.merge(owner, payment, Double::sum);
        }
        due.entrySet().removeIf(e -> e.getValue() <= 1e-9);
        dueCreditors.keySet().retainAll(due.keySet());
        for (String owner : owners) books.put(owner, books.getOrDefault(owner, BusinessAccount.empty())
                .withTransportPayment(transport.getOrDefault(owner, 0.0)));
        for (var payment : new TreeMap<>(cashServicePayments).entrySet()) {
            String payerType = servicePayerType(state, payment.getKey());
            financialTransfers.add(new FinancialDebtLedger.CashTransfer(payerType, payment.getKey(), "CASH",
                    "BUSINESS_LEDGER", "service_clearing", "CLEARING_CREDITS", payment.getValue(),
                    state.turn(), "BUSINESS_CLEARING_PAYMENT", payment.getKey()));
        }
        financialJournal = financialJournal.recordCashTransfers(financialTransfers);
        for (var receipt : factoryServiceReceipts.entrySet()) {
            var record = state.businessLedger().serviceDeliveryRecord(receipt.getKey())
                    .receiveFactoryPayment(receipt.getValue(),
                            factoryCategoryReceipts.getOrDefault(receipt.getKey(), Map.of()), state.turn());
            double transportReceipt = factoryTransportReceipts.getOrDefault(receipt.getKey(), 0.0);
            if (transportReceipt > 0) record = record.receiveFactoryPayment(transportReceipt, state.turn())
                    .withPrivateTransportReceipt(transportReceipt);
            state = state.toBuilder().businessLedger(state.businessLedger()
                    .withServiceDeliveryRecord(receipt.getKey(), record)).build();
        }
        for (var receipt : factoryTransportReceipts.entrySet()) {
            if (factoryServiceReceipts.containsKey(receipt.getKey())) continue;
            var record = state.businessLedger().serviceDeliveryRecord(receipt.getKey())
                    .receiveFactoryPayment(receipt.getValue(), state.turn())
                    .withPrivateTransportReceipt(receipt.getValue());
            state = state.toBuilder().businessLedger(state.businessLedger()
                    .withServiceDeliveryRecord(receipt.getKey(), record)).build();
        }
        return new Result(state.toBuilder().industryAccounts(List.copyOf(accounts.values())).businessLedger(new BusinessLedger(books, due,
                clearing, state.businessLedger().contracts(), state.businessLedger().lastClosedTurn(),
                state.businessLedger().operatingDecisions(), state.businessLedger().constructionTeams(),
                state.businessLedger().serviceDeliveryByBody(),
                state.businessLedger().unpaidPublicProfitTaxByFacility(),
                state.businessLedger().publicProfitTaxOwnerByFacility(),
                state.businessLedger().publicProfitTaxBodyByFacility(), dueCreditors))
                .financialDebtLedger(financialJournal).build(), Map.copyOf(paidByOwner));
    }

    private static Map<String, Double> inputCostsByBody(GameState state, Map<String, IndustryAccount> accounts) {
        var totals = new HashMap<String, Double>();
        for (IndustrialFacility facility : state.industrialFacilities()) {
            if (facility.tier() <= 0 || IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())) continue;
            double cost = accounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id())).inputCostsCredits();
            totals.merge(facility.planetId(), Math.max(0, cost), Double::sum);
        }
        return totals;
    }

    private static double freightInvoice(IndustrialFacility facility, IndustryAccount account,
                                         Map<String, Double> freightRatesByBody) {
        return Math.max(0, account.inputCostsCredits())
                * freightRatesByBody.getOrDefault(facility.planetId(), 0.0);
    }

    private static FinancialDebtLedger.CashTransfer factoryPaymentTransfer(GameState state,
            IndustrialFacility facility, double payment) {
        if (payment <= 0) return null;
        return new FinancialDebtLedger.CashTransfer(servicePayerType(state, facility.ownerEntityId()),
                facility.ownerEntityId(), "CASH", "SERVICE_WORKERS", facility.planetId(), "DIRECT_PAYMENT",
                payment, state.turn(), "FACTORY_SERVICE_PAYMENT", facility.id());
    }

    private static String servicePayerType(GameState state, String ownerId) {
        if (state.corporations().stream().anyMatch(corporation -> corporation.id().equals(ownerId)))
            return "CORPORATION";
        if (state.empires().stream().anyMatch(empire -> empire.id().equals(ownerId)) ) return "EMPIRE";
        return "ENTITY";
    }

    private static String localServiceWorkforceBodyId(GameState state, com.spaceconquest.engine.ship.Fleet fleet) {
        var site = fleet.location().current();
        return switch (site.kind()) {
            case SURFACE, ORBIT -> site.entityId();
            case DOCKED -> state.orbitalStations().stream().anyMatch(station -> station.id().equals(site.entityId()))
                    ? site.entityId() : null;
            case DEEP_SPACE -> null;
        };
    }
}
