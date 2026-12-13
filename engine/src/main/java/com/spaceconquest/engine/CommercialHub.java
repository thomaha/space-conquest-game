package com.spaceconquest.engine;

import java.util.Map;
import com.spaceconquest.engine.market.HubStockTarget;
import com.spaceconquest.engine.market.HubStockHistory;
import com.spaceconquest.engine.market.HubOrderBook;
import com.spaceconquest.engine.logistics.ReservedTradeFuel;

/**
 * Represents market service state associated with a planet, moon, or space station.
 * At an orbital station this state is provided by a commercial hub module installed
 * on the station; it does not represent a separate station or structure. Storage
 * capacity is backed by separate station storage modules, as the commerce module
 * contributes no physical inventory space.
 *
 * @param id                     unique identifier
 * @param entityId               astronomical or station entity hosting this hub
 * @param transactionTariffRate  tariff rate charged on transactions
 * @param transactionProfitMarginRate owner margin added to buyer prices and retained in this hub's account
 * @param storageCapacityKg      total storage capacity in kilograms
 * @param currentStoredWeightKg  currently stored inventory weight in kilograms
 * @param logisticsRangeUnits    effective logistics scanning and routing radius
 * @param activeOrders           mapping of resource ID to current market order data
 * @param stockTargets           optional proactive inventory settings per material
 * @param stockHistory           observed daily gross withdrawals, deliveries and stockout flags
 * @param reservedTradeFuel      paid private fuel keyed by ship ID, included in physical storage weight
 */
public record CommercialHub(
        String id,
        String entityId,
        double transactionTariffRate,
        double storageCapacityKg,
        double currentStoredWeightKg,
        double logisticsRangeUnits,
        Map<String, MarketOrder> activeOrders,
        Map<String, HubStockTarget> stockTargets,
        HubStockHistory stockHistory,
        Map<String, ReservedTradeFuel> reservedTradeFuel,
        double transactionProfitMarginRate
) {
    public CommercialHub(String id, String entityId, double transactionTariffRate,
                         double storageCapacityKg, double currentStoredWeightKg,
                         double logisticsRangeUnits, Map<String, MarketOrder> activeOrders,
                         Map<String, HubStockTarget> stockTargets, HubStockHistory stockHistory,
                         Map<String, ReservedTradeFuel> reservedTradeFuel) {
        this(id, entityId, transactionTariffRate, storageCapacityKg, currentStoredWeightKg,
                logisticsRangeUnits, activeOrders, stockTargets, stockHistory, reservedTradeFuel,
                com.spaceconquest.engine.market.MarketStockpilePolicy.defaultTransactionProfitMarginRate());
    }
    public CommercialHub(String id, String entityId, double transactionTariffRate,
                         double storageCapacityKg, double currentStoredWeightKg,
                         double logisticsRangeUnits, Map<String, MarketOrder> activeOrders,
                         Map<String, HubStockTarget> stockTargets, HubStockHistory stockHistory) {
        this(id, entityId, transactionTariffRate, storageCapacityKg, currentStoredWeightKg,
                logisticsRangeUnits, activeOrders, stockTargets, stockHistory, Map.of());
    }
    public CommercialHub(String id, String entityId, double transactionTariffRate,
                         double storageCapacityKg, double currentStoredWeightKg,
                         double logisticsRangeUnits, Map<String, MarketOrder> activeOrders,
                         Map<String, HubStockTarget> stockTargets) {
        this(id, entityId, transactionTariffRate, storageCapacityKg, currentStoredWeightKg,
                logisticsRangeUnits, activeOrders, stockTargets, HubStockHistory.empty());
    }
    public CommercialHub(String id, String entityId, double transactionTariffRate,
                         double storageCapacityKg, double currentStoredWeightKg,
                         double logisticsRangeUnits, Map<String, MarketOrder> activeOrders) {
        this(id, entityId, transactionTariffRate, storageCapacityKg, currentStoredWeightKg,
                logisticsRangeUnits, activeOrders, Map.of());
    }

    public CommercialHub {
        storageCapacityKg = PhysicalUnitRounding.kilograms(storageCapacityKg);
        currentStoredWeightKg = PhysicalUnitRounding.kilograms(currentStoredWeightKg);
        activeOrders = activeOrders == null ? Map.of()
                : activeOrders instanceof HubOrderBook ? activeOrders : Map.copyOf(activeOrders);
        stockTargets = stockTargets == null ? Map.of() : Map.copyOf(stockTargets);
        stockHistory = stockHistory == null ? HubStockHistory.empty() : stockHistory;
        reservedTradeFuel = reservedTradeFuel == null ? Map.of() : Map.copyOf(reservedTradeFuel);
        if (!Double.isFinite(transactionProfitMarginRate)
                || transactionProfitMarginRate < com.spaceconquest.engine.market.MarketStockpilePolicy.minimumTransactionProfitMarginRate()
                || transactionProfitMarginRate > com.spaceconquest.engine.market.MarketStockpilePolicy.maximumTransactionProfitMarginRate())
            throw new IllegalArgumentException("Hub profit margin is outside the configured range.");
    }

    public CommercialHub withStockTargets(Map<String, HubStockTarget> targets) {
        return new CommercialHub(id, entityId, transactionTariffRate, storageCapacityKg,
                currentStoredWeightKg, logisticsRangeUnits, activeOrders, targets, stockHistory, reservedTradeFuel,
                transactionProfitMarginRate);
    }

    public CommercialHub withTransactionProfitMarginRate(double marginRate) {
        return new CommercialHub(id, entityId, transactionTariffRate, storageCapacityKg,
                currentStoredWeightKg, logisticsRangeUnits, activeOrders, stockTargets, stockHistory,
                reservedTradeFuel, marginRate);
    }

    public CommercialHub observeDay(long turn) {
        return new CommercialHub(id, entityId, transactionTariffRate, storageCapacityKg,
                currentStoredWeightKg, logisticsRangeUnits, activeOrders, stockTargets,
                stockHistory.observe(turn, activeOrders), reservedTradeFuel, transactionProfitMarginRate);
    }

    public CommercialHub withInventory(long turn, double storedWeightKg, Map<String, MarketOrder> orders) {
        return new CommercialHub(id, entityId, transactionTariffRate, storageCapacityKg,
                storedWeightKg, logisticsRangeUnits, orders, stockTargets,
                stockHistory.change(turn, activeOrders, orders), reservedTradeFuel, transactionProfitMarginRate);
    }

    public CommercialHub withMaterialInventory(long turn, double storedWeightKg,
                                               String materialId, MarketOrder order) {
        var updatedOrders = HubOrderBook.withOrder(activeOrders, materialId, order);
        var updatedHistory = !stockHistory.days().isEmpty() && stockHistory.currentTurn() == turn
                ? stockHistory.changeMaterial(turn, materialId, activeOrders.get(materialId), order)
                : stockHistory.change(turn, activeOrders, updatedOrders);
        return new CommercialHub(id, entityId, transactionTariffRate, storageCapacityKg,
                storedWeightKg, logisticsRangeUnits, updatedOrders, stockTargets,
                updatedHistory, reservedTradeFuel, transactionProfitMarginRate);
    }

    public CommercialHub withReservedTradeFuel(double storedWeightKg, Map<String, ReservedTradeFuel> fuel) {
        return new CommercialHub(id, entityId, transactionTariffRate, storageCapacityKg,
                storedWeightKg, logisticsRangeUnits, activeOrders, stockTargets, stockHistory, fuel,
                transactionProfitMarginRate);
    }

    public CommercialHub withStorageCapacity(double capacityKg) {
        return new CommercialHub(id, entityId, transactionTariffRate, Math.max(capacityKg, currentStoredWeightKg),
                currentStoredWeightKg, logisticsRangeUnits, activeOrders, stockTargets, stockHistory,
                reservedTradeFuel, transactionProfitMarginRate);
    }
}
