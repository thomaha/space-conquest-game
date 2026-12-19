package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** Returns hub cash above its persistent working-capital target to the owner at daily settlement. */
public final class MarketHubProfitDistributionProcessor {
    public record Result(GameState state, Map<String, Double> taxCollectedByBody,
                         Map<String, Double> systemProceedsByBody) {}

    private MarketHubProfitDistributionProcessor() {}

    public static Result settle(GameState state) {
        var accounts = new ArrayList<MarketAccount>();
        var empires = new HashMap<String, Empire>();
        state.empires().forEach(empire -> empires.put(empire.id(), empire));
        var hubs = new HashMap<String, CommercialHub>();
        state.commercialHubs().forEach(hub -> hubs.put(hub.id(), hub));
        var governments = new HashMap<String, Empire>();
        state.empires().forEach(empire -> empire.controlledSystemIds().forEach(
                systemId -> governments.putIfAbsent(systemId, empire)));
        var corporations = new HashMap<String, Corporation>();
        state.corporations().forEach(corporation -> corporations.put(corporation.id(), corporation));
        var taxes = new HashMap<String, Double>();
        var systemProceeds = new HashMap<String, Double>();
        var ledger = state.financialDebtLedger();
        var ownerTransfers = new ArrayList<FinancialDebtLedger.CashTransfer>();
        for (MarketAccount account : state.marketAccounts()) {
            CommercialHub hub = hubs.get(account.hubId());
            if (hub == null) {
                accounts.add(account);
                continue;
            }
            var owner = MarketHubOwner.resolve(state, hub).orElse(null);
            double surplus = Math.max(0.0, account.unsettledSalesCredits()
                    - account.targetOperatingCapitalCredits());
            if (owner == null || surplus <= 0.0) {
                accounts.add(account);
                continue;
            }
            String systemId = com.spaceconquest.engine.industry.ConstructionMaterials
                    .systemForBody(state, hub.entityId());
            Empire government = governments.get(systemId);
            double taxRate = government == null ? 0.0
                    : Math.clamp(government.corporateTaxRate(), 0.0, 1.0);
            double tax = surplus * taxRate;
            double ownerPayment = surplus - tax;
            accounts.add(account.withCashAndTarget(account.unsettledSalesCredits() - surplus,
                    account.targetOperatingCapitalCredits()));
            if (tax > 0.0) {
                if (hasMunicipalBalanceSheet(state, hub.entityId())) {
                    taxes.merge(hub.entityId(), tax, Double::sum);
                    ownerTransfers.add(new FinancialDebtLedger.CashTransfer("MARKET_HUB", hub.id(), "CASH",
                            "MUNICIPAL_BALANCE_SHEET", hub.entityId(), "CORPORATE_TAX", tax,
                            state.turn(), "MARKET_HUB_PROFIT_TAX", hub.id() + ":" + state.turn()));
                } else {
                    creditEmpire(government, tax, empires);
                    ownerTransfers.add(new FinancialDebtLedger.CashTransfer("MARKET_HUB", hub.id(), "CASH",
                            "EMPIRE", government.id(), "CORPORATE_TAX", tax,
                            state.turn(), "MARKET_HUB_PROFIT_TAX", hub.id() + ":" + state.turn()));
                }
            }
            if (ownerPayment > 0.0) {
                if (planetaryHub(state, hub)) {
                    systemProceeds.merge(hub.entityId(), ownerPayment, Double::sum);
                    ownerTransfers.add(new FinancialDebtLedger.CashTransfer("MARKET_HUB", hub.id(), "CASH",
                            "MUNICIPAL_BALANCE_SHEET", hub.entityId(), "CASH", ownerPayment,
                            state.turn(), "PLANET_HUB_SYSTEM_SURPLUS", hub.id() + ":" + state.turn()));
                } else {
                    creditOwner(owner, ownerPayment, empires, corporations);
                    ownerTransfers.add(new FinancialDebtLedger.CashTransfer("MARKET_HUB", hub.id(), "CASH",
                            owner.corporation() ? "CORPORATION" : "EMPIRE", owner.entityId(), "CASH",
                            ownerPayment, state.turn(), "MARKET_HUB_SURPLUS_TRANSFER",
                            hub.id() + ":" + state.turn()));
                }
            }
        }
        ledger = ledger.recordCashTransfers(ownerTransfers);
        GameState updated = state.toBuilder().marketAccounts(accounts)
                .empires(state.empires().stream().map(empire -> empires.get(empire.id())).toList())
                .corporations(state.corporations().stream().map(corporation -> corporations.get(corporation.id())).toList())
                .financialDebtLedger(ledger).build();
        return new Result(updated, Map.copyOf(taxes), Map.copyOf(systemProceeds));
    }

    private static boolean planetaryHub(GameState state, CommercialHub hub) {
        return state.orbitalStations().stream().noneMatch(station -> hub.entityId().equals(station.id()));
    }

    private static boolean hasMunicipalBalanceSheet(GameState state, String bodyId) {
        return state.planetaryBalanceSheets().stream().anyMatch(sheet -> bodyId.equals(sheet.planetId()));
    }

    private static void creditEmpire(Empire government, double credits, Map<String, Empire> empires) {
        if (government == null) return;
        Empire current = empires.getOrDefault(government.id(), government);
        empires.put(current.id(), new Empire(current.id(), current.name(), current.raceId(),
                current.societyStructure(), current.treasuryCredits() + credits,
                current.corporateTaxRate(), current.controlledSystemIds(), current.ministries(),
                current.systemGovernorAssignments(), current.unlockedTechIds(),
                current.activeShipDesignIds(), current.corporateInterestExpenseDeductibility()));
    }

    private static void creditOwner(MarketHubOwner.Owner owner, double credits,
                                    Map<String, Empire> empires, Map<String, Corporation> corporations) {
        if (owner.corporation()) {
            Corporation corporation = corporations.get(owner.entityId());
            if (corporation != null) corporations.put(owner.entityId(), new Corporation(corporation.id(),
                    corporation.name(), corporation.empireId(), corporation.headquartersEntityId(),
                    corporation.marketOrientation(), corporation.liquidCapitalReserves() + credits,
                    corporation.ownedFacilityIds(), corporation.ownedShipIds(), corporation.claimedVeinIds(),
                    corporation.controlledSystemIds()));
            return;
        }
        Empire empire = empires.get(owner.entityId());
        if (empire != null) empires.put(owner.entityId(), new Empire(empire.id(), empire.name(), empire.raceId(),
                empire.societyStructure(), empire.treasuryCredits() + credits, empire.corporateTaxRate(),
                empire.controlledSystemIds(), empire.ministries(), empire.systemGovernorAssignments(),
                empire.unlockedTechIds(), empire.activeShipDesignIds(), empire.corporateInterestExpenseDeductibility()));
    }
}
