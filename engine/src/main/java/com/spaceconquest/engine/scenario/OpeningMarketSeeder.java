package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.IndustryMarketProcessor;
import com.spaceconquest.engine.market.MarketDemandProcessor;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.market.MarketStockpilePolicy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Sizes generated homeworld reserves against actual operating recipes. */
public final class OpeningMarketSeeder {
    public GameState align(GameState state, List<Race> races) {
        return capitalizeMarketAccounts(alignStocks(state, races));
    }

    public GameState alignStocks(GameState state, List<Race> races) {
        List<CommercialHub> hubs = new MarketDemandProcessor().refreshOpeningUse(state, races).stream()
                .map(hub -> hasOpeningUse(hub) ? alignHome(hub) : hub)
                .toList();
        return state.withCommercialHubs(hubs);
    }

    /** Propagate local costs through extraction, processing and finishing before the first payroll. */
    public GameState settleOpeningPrices(GameState state) {
        if (state.industrialFacilities().stream().noneMatch(f -> f.id().startsWith("opening:"))) return state;
        for (int stage = 0; stage < 3; stage++) {
            state = state.withCommercialHubs(com.spaceconquest.engine.market.SupplyMarketPricing.refresh(state));
        }
        return state;
    }

    private boolean hasOpeningUse(CommercialHub hub) {
        return hub.activeOrders().values().stream().anyMatch(order -> order.demandKg() > 0.0);
    }

    private GameState capitalizeMarketAccounts(GameState funded) {
        List<CommercialHub> hubs = funded.commercialHubs();
        List<MarketAccount> accounts = new java.util.ArrayList<>();
        List<com.spaceconquest.engine.Empire> empires = new java.util.ArrayList<>(funded.empires());
        List<com.spaceconquest.engine.Corporation> corporations = new java.util.ArrayList<>(funded.corporations());
        var financialLedger = funded.financialDebtLedger();
        double requested = MarketStockpilePolicy.initialHubAccountCredits();
        for (CommercialHub hub : hubs) {
            var owner = com.spaceconquest.engine.economy.MarketHubOwner.resolve(funded, hub).orElse(null);
            double fundedCredits = 0;
            if (owner != null && owner.corporation()) {
                for (int i = 0; i < corporations.size(); i++) {
                    var corporation = corporations.get(i);
                    if (!owner.entityId().equals(corporation.id())) continue;
                    fundedCredits = Math.min(requested, Math.max(0, corporation.liquidCapitalReserves()));
                    corporations.set(i, new com.spaceconquest.engine.Corporation(corporation.id(), corporation.name(),
                            corporation.empireId(), corporation.headquartersEntityId(), corporation.marketOrientation(),
                            corporation.liquidCapitalReserves() - fundedCredits, corporation.ownedFacilityIds(),
                            corporation.ownedShipIds(), corporation.claimedVeinIds(), corporation.controlledSystemIds()));
                    break;
                }
            } else if (owner != null) {
                for (int i = 0; i < empires.size(); i++) {
                    var empire = empires.get(i);
                    if (!owner.entityId().equals(empire.id())) continue;
                    fundedCredits = Math.min(requested, Math.max(0, empire.treasuryCredits()));
                    empires.set(i, new com.spaceconquest.engine.Empire(empire.id(), empire.name(), empire.raceId(),
                            empire.societyStructure(), empire.treasuryCredits() - fundedCredits,
                            empire.corporateTaxRate(), empire.controlledSystemIds(), empire.ministries(),
                            empire.systemGovernorAssignments(), empire.unlockedTechIds(), empire.activeShipDesignIds(),
                            empire.corporateInterestExpenseDeductibility()));
                    break;
                }
            }
            accounts.add(new MarketAccount(hub.id(), fundedCredits));
            if (owner != null && fundedCredits > 0.0)
                financialLedger = financialLedger.recordCashTransfer(
                        owner.corporation() ? "CORPORATION" : "EMPIRE", owner.entityId(),
                        "MARKET_HUB", hub.id(), fundedCredits, funded.turn(),
                        "OPENING_MARKET_CAPITAL", hub.id());
        }
        return funded.withEmpires(empires).withCorporations(corporations).withMarketAccounts(accounts)
                .toBuilder().financialDebtLedger(financialLedger).build();
    }

    private CommercialHub alignHome(CommercialHub hub) {
        Map<String, MarketOrder> orders = new HashMap<>(hub.activeOrders());
        for (var entry : hub.activeOrders().entrySet()) {
            orders.put(entry.getKey(), stableOpeningOrder(entry.getKey(), entry.getValue()));
        }
        double stored = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        return new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(),
                Math.max(hub.storageCapacityKg(), stored * 1.5), stored,
                hub.logisticsRangeUnits(), Map.copyOf(orders), hub.stockTargets(), hub.stockHistory(),
                hub.reservedTradeFuel(), hub.transactionProfitMarginRate());
    }

    private MarketOrder stableOpeningOrder(String materialId, MarketOrder order) {
        double dailyUse = Math.max(0.0, order.demandKg());
        double openingStock = openingStock(order, dailyUse);
        MarketOrder stocked = order.withSupply(openingStock);
        return new MarketOrder(materialId, openingStock, dailyUse,
                MarketProcessor.basePricePerKg(materialId), 0, stocked.oreInventory());
    }

    private double openingStock(MarketOrder order, double dailyUse) {
        double settledTarget = Math.max(MarketStockpilePolicy.baseTargetKg(order.resourceId()),
                dailyUse * MarketStockpilePolicy.refillHorizonDays());
        // Opening setup can replace or resize factories after an earlier market pass.
        // Seed from the final demand snapshot instead of preserving stock sized for
        // those temporary pre-replacement factories.
        return settledTarget;
    }

}
