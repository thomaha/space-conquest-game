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
import java.util.Set;

/** Sizes generated homeworld reserves against actual operating recipes. */
public final class OpeningMarketSeeder {
    public GameState align(GameState state, List<Race> races) {
        return capitalizeMarketAccounts(alignStocks(state, races));
    }

    public GameState alignStocks(GameState state, List<Race> races) {
        Set<String> producingBodies = state.industrialFacilities().stream()
                .filter(facility -> { var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(facility.applicationId());
                    return recipe != null && recipe.farming() != null; })
                .map(facility -> facility.planetId()).collect(java.util.stream.Collectors.toSet());
        List<CommercialHub> hubs = new MarketDemandProcessor().refresh(state, races).stream()
                .map(hub -> producingBodies.contains(hub.entityId()) ? alignHome(state, hub) : hub)
                .toList();
        return state.withCommercialHubs(hubs);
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

    private CommercialHub alignHome(GameState state, CommercialHub hub) {
        var setup = StartingEconomySetup.load();
        Map<String, MarketOrder> orders = new HashMap<>(hub.activeOrders());
        for (var entry : hub.activeOrders().entrySet()) {
            if (!setup.liveChainMaterials().contains(entry.getKey())) continue;
            MarketOrder old = entry.getValue();
            orders.put(entry.getKey(), stableOpeningOrder(state, hub, entry.getKey(), old, setup));
        }
        double stored = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        return new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(),
                Math.max(hub.storageCapacityKg(), stored * 1.5), stored,
                hub.logisticsRangeUnits(), Map.copyOf(orders), hub.stockTargets(), hub.stockHistory(),
                hub.reservedTradeFuel(), hub.transactionProfitMarginRate());
    }

    private MarketOrder stableOpeningOrder(GameState state, CommercialHub hub, String materialId,
                                           MarketOrder order, StartingEconomySetup setup) {
        double targetStock = MarketStockpilePolicy.targetStockKg(order);
        boolean replenishedAtOpening = !"purified_water".equals(materialId)
                || !com.spaceconquest.engine.market.MarketStoragePolicy
                .surfaceWaterOnDemand(state, hub.entityId());
        double dailyUse = replenishedAtOpening ? demandWithoutOpeningRefill(order, targetStock)
                : order.demandKg();
        double openingStock = openingStock(materialId, order, targetStock, dailyUse, setup);
        MarketOrder stocked = order.withSupply(openingStock);
        return new MarketOrder(materialId, openingStock, dailyUse,
                MarketProcessor.basePricePerKg(materialId), 0, stocked.oreInventory());
    }

    private double openingStock(String materialId, MarketOrder order, double targetStock,
                                double dailyUse, StartingEconomySetup setup) {
        Integer reserveDays = setup.materialReserveDays().get(materialId);
        if (reserveDays != null)
            return Math.max(order.supplyKg(), minimumReserve(dailyUse, reserveDays));
        double settledTarget = Math.max(MarketStockpilePolicy.baseTargetKg(materialId),
                dailyUse * MarketStockpilePolicy.refillHorizonDays());
        return Math.max(order.supplyKg(), Math.max(targetStock, settledTarget));
    }

    private double demandWithoutOpeningRefill(MarketOrder order, double targetStockKg) {
        double refill = Math.max(0, targetStockKg - order.supplyKg())
                / MarketStockpilePolicy.refillHorizonDays();
        return Math.max(0, order.demandKg() - refill);
    }

    private double minimumReserve(double dailyDemandKg, int days) {
        return Math.max(0, dailyDemandKg * days);
    }

}
