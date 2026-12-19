package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.OperatingReservePolicy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Remits state-factory working cash above its declared operating reserve to its owner. */
public final class PublicFacilityProfitDistribution {
    public record Result(GameState state, Map<String, Double> taxCollectedByBody,
                         Map<String, Double> systemProceedsByBody) {}

    private PublicFacilityProfitDistribution() {}

    public static Result settle(GameState state) {
        var postedTariffs = com.spaceconquest.engine.industry.GridSupplyPricing.postedTariffs(state);
        var readiness = com.spaceconquest.engine.industry.FacilityOperatingReadiness.snapshot(state);
        var facilities = state.industrialFacilities().stream()
                .filter(facility -> IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType()))
                .collect(java.util.stream.Collectors.toMap(IndustrialFacility::id, facility -> facility));
        var governments = governmentsBySystem(state);
        var empires = new HashMap<String, Empire>();
        state.empires().forEach(empire -> empires.put(empire.id(), empire));
        var taxes = new HashMap<String, Double>();
        var systemProceeds = new HashMap<String, Double>();
        var activeTaxReceipts = new HashMap<String, Double>();
        var assessedByFacility = new HashMap<String, Double>();
        var paidByFacility = new HashMap<String, Double>();
        var unpaidTax = new HashMap<>(state.businessLedger().unpaidPublicProfitTaxByFacility());
        var taxOwners = new HashMap<>(state.businessLedger().publicProfitTaxOwnerByFacility());
        var taxBodies = new HashMap<>(state.businessLedger().publicProfitTaxBodyByFacility());
        var accounts = new ArrayList<IndustryAccount>();
        var presentAccountFacilities = new java.util.HashSet<String>();
        var ledger = state.financialDebtLedger();
        var remittanceTransfers = new ArrayList<FinancialDebtLedger.CashTransfer>();
        for (IndustryAccount account : state.industryAccounts()) {
            presentAccountFacilities.add(account.facilityId());
            IndustrialFacility facility = facilities.get(account.facilityId());
            if (facility == null) {
                accounts.add(account);
                continue;
            }
            Empire owner = empires.get(facility.ownerEntityId());
            if (owner == null) {
                accounts.add(account);
                continue;
            }
            double profit = Math.max(0.0, account.realizedResultCredits());
            double priorTaxDue = unpaidTax.getOrDefault(account.facilityId(), 0.0);
            if (profit <= 0.0 && priorTaxDue <= 0.0) {
                accounts.add(account);
                continue;
            }
            double reserve = operatingReserve(state, readiness, facility, account,
                    postedTariffs.getOrDefault(facility.planetId(), 0.0));
            double availableSurplus = Math.max(0.0, account.operatingCashCredits() - reserve);
            String systemId = com.spaceconquest.engine.industry.ConstructionMaterials
                    .systemForBody(state, facility.planetId());
            Empire government = governments.get(systemId);
            double taxRate = government == null ? 0.0 : Math.clamp(government.corporateTaxRate(), 0.0, 1.0);
            double assessed = profit * taxRate;
            double priorTaxPaid = Math.min(availableSurplus, priorTaxDue);
            double remainingSurplus = availableSurplus - priorTaxPaid;
            double currentTaxPaid = Math.min(remainingSurplus, assessed);
            double taxPaid = priorTaxPaid + currentTaxPaid;
            double ownerPayment = Math.min(Math.max(0.0, profit - currentTaxPaid),
                    Math.max(0.0, remainingSurplus - currentTaxPaid));
            if (assessed > 0.0) assessedByFacility.put(facility.id(), assessed);
            if (taxPaid > 0.0) paidByFacility.put(facility.id(), taxPaid);
            double closingTaxDue = Math.max(0.0, priorTaxDue - priorTaxPaid + assessed - currentTaxPaid);
            updateTaxLiability(facility.id(), facility.ownerEntityId(), facility.planetId(), closingTaxDue,
                    unpaidTax, taxOwners, taxBodies);
            accounts.add(account.withOperatingCash(account.operatingCashCredits() - taxPaid - ownerPayment));
            if (taxPaid > 0.0) {
                taxes.merge(facility.planetId(), taxPaid, Double::sum);
                activeTaxReceipts.merge(facility.planetId(), taxPaid, Double::sum);
            }
            if (ownerPayment > 0.0) {
                if (hasMunicipalBalanceSheet(state, facility.planetId())) {
                    systemProceeds.merge(facility.planetId(), ownerPayment, Double::sum);
                    remittanceTransfers.add(new FinancialDebtLedger.CashTransfer("INDUSTRY_ACCOUNT", facility.id(),
                            "OPERATING_CASH", "MUNICIPAL_BALANCE_SHEET", facility.planetId(), "CASH",
                            ownerPayment, state.turn(), "PUBLIC_FACILITY_SYSTEM_SURPLUS",
                            facility.id() + ":" + state.turn()));
                } else {
                    empires.put(owner.id(), withTreasury(owner, owner.treasuryCredits() + ownerPayment));
                    remittanceTransfers.add(new FinancialDebtLedger.CashTransfer("INDUSTRY_ACCOUNT", facility.id(),
                            "OPERATING_CASH", "EMPIRE", owner.id(), "CASH", ownerPayment, state.turn(),
                            "PUBLIC_FACILITY_PROFIT_REMITTANCE", facility.id() + ":" + state.turn()));
                }
            }
        }
        ledger = ledger.recordCashTransfers(remittanceTransfers);
        for (var entry : new HashMap<>(unpaidTax).entrySet()) {
            String facilityId = entry.getKey();
            if (facilities.containsKey(facilityId) && presentAccountFacilities.contains(facilityId)) continue;
            String ownerId = taxOwners.get(facilityId);
            String bodyId = taxBodies.get(facilityId);
            Empire owner = ownerId == null ? null : empires.get(ownerId);
            if (owner == null || bodyId == null) continue;
            double payment = Math.min(entry.getValue(), Math.max(0.0, owner.treasuryCredits()));
            if (payment <= 0.0) continue;
            empires.put(owner.id(), withTreasury(owner, owner.treasuryCredits() - payment));
            taxes.merge(bodyId, payment, Double::sum);
            ledger = ledger.recordOrphanPublicFacilityTaxPayment(facilityId, ownerId, bodyId, payment,
                    state.turn());
            updateTaxLiability(facilityId, ownerId, bodyId, entry.getValue() - payment,
                    unpaidTax, taxOwners, taxBodies);
        }
        GameState updated = state.toBuilder().industryAccounts(accounts)
                .businessLedger(state.businessLedger().withPublicProfitTaxState(unpaidTax, taxOwners, taxBodies))
                .empires(state.empires().stream().map(empire -> empires.get(empire.id())).toList())
                .financialDebtLedger(ledger.recordPublicFacilityTaxSettlement(assessedByFacility, paidByFacility,
                        activeTaxReceipts, state.turn())).build();
        return new Result(updated, Map.copyOf(taxes), Map.copyOf(systemProceeds));
    }

    private static void updateTaxLiability(String facilityId, String ownerId, String bodyId, double amount,
            Map<String, Double> taxes, Map<String, String> owners, Map<String, String> bodies) {
        if (amount > 1e-9) {
            taxes.put(facilityId, amount);
            owners.put(facilityId, ownerId);
            bodies.put(facilityId, bodyId);
        } else {
            taxes.remove(facilityId);
            owners.remove(facilityId);
            bodies.remove(facilityId);
        }
    }

    private static double operatingReserve(GameState state,
            com.spaceconquest.engine.industry.FacilityOperatingReadiness.Snapshot readiness,
            IndustrialFacility facility, IndustryAccount account, double postedTariff) {
        OperatingReservePolicy policy = OperatingReservePolicy.forFacilityApplication(facility.applicationId());
        double observedCost = account.inputCostsCredits() + account.wageCostsCredits()
                + account.tariffCredits() + account.powerCostsCredits() + account.maintenanceCostsCredits();
        double dailyCost = observedCost;
        if (dailyCost <= 0.0) dailyCost = readiness.inspectWithElectricityTariff(facility.ownerEntityId(),
                facility.id(), policy, postedTariff).dailyCostCredits();
        if (!Double.isFinite(dailyCost) || dailyCost <= 0.0) return account.operatingCashCredits();
        double capacity = OperatingReservePolicy.capacityUnits(facility);
        double dataCap = policy.maximumCashCredits() * capacity;
        return Math.min(account.operatingCashCredits(), Math.min(dataCap, dailyCost * policy.targetDays()));
    }

    private static Map<String, Empire> governmentsBySystem(GameState state) {
        var governments = new HashMap<String, Empire>();
        for (Empire empire : state.empires())
            for (String systemId : empire.controlledSystemIds()) governments.putIfAbsent(systemId, empire);
        return governments;
    }

    private static boolean hasMunicipalBalanceSheet(GameState state, String bodyId) {
        return state.planetaryBalanceSheets().stream().anyMatch(sheet -> bodyId.equals(sheet.planetId()));
    }

    private static Empire withTreasury(Empire empire, double treasury) {
        return new Empire(empire.id(), empire.name(), empire.raceId(), empire.societyStructure(), treasury,
                empire.corporateTaxRate(), empire.controlledSystemIds(), empire.ministries(),
                empire.systemGovernorAssignments(), empire.unlockedTechIds(), empire.activeShipDesignIds(),
                empire.corporateInterestExpenseDeductibility());
    }
}
