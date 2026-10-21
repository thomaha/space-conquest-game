package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.OrePricing;
import java.util.*;

/** Paid sales of finite collected goods to local markets; unsold material stays privately owned. */
final class LocalMaterialSales {
    record Sale(OreInventory remaining, double credits) {}
    private LocalMaterialSales() {}
    static Sale sell(long turn, String body, OreInventory stock, Map<String, CommercialHub> hubs,
                     Map<String, MarketAccount> accounts) {
        return sell(turn, body, stock, hubs, accounts, false);
    }
    static Sale sell(long turn, String body, OreInventory stock, Map<String, CommercialHub> hubs,
                     Map<String, MarketAccount> accounts, boolean requireDemand) {
        double credits = 0;
        var materials = new TreeSet<String>(); stock.lots().forEach(l -> materials.add(l.materialId()));
        for (String material : materials) for (String id : List.copyOf(hubs.keySet())) {
            var hub = hubs.get(id); if (!body.equals(hub.entityId())) continue;
            double kg = stock.massKg(material); if (kg <= 0) break;
            var demand = hub.activeOrders().get(material);
            if (requireDemand) {
                kg = Math.min(kg, demand == null ? 0 : Math.max(0, demand.demandKg() - demand.supplyKg()));
                if (kg <= 0) continue;
            }
            var account = accounts.getOrDefault(id, new MarketAccount(id, 0));
            double price = OrePricing.bidPrice(hub, material, stock.assay(material, stock.massKg(material))) * IndustryMarketProcessor.WHOLESALE_SHARE;
            if (!Double.isFinite(price) || price < 0) continue;
            kg = Math.min(kg, Math.min(Math.max(0, hub.storageCapacityKg() - hub.currentStoredWeightKg()),
                    price == 0 ? Double.MAX_VALUE : account.unsettledSalesCredits() / price));
            if (kg <= 0) continue;
            var incoming = stock.take(material, kg, stock.massKg(material));
            stock = stock.remove(material, kg, stock.massKg(material));
            var orders = new TreeMap<>(hub.activeOrders());
            var old = orders.getOrDefault(material, new MarketOrder(material, 0, 0, price / IndustryMarketProcessor.WHOLESALE_SHARE, 0));
            var added = new MarketOrder(material, old.supplyKg() + kg, old.demandKg(), old.pricePerKg(), old.shortcomingScore(), old.oreInventory());
            orders.put(material, OrePricing.withIncoming(added, incoming, hub));
            hubs.put(id, hub.withInventory(turn, hub.currentStoredWeightKg() + kg, orders));
            accounts.put(id, new MarketAccount(id, Math.max(0, account.unsettledSalesCredits() - kg * price)));
            credits += kg * price;
        }
        return new Sale(stock, credits);
    }
}
