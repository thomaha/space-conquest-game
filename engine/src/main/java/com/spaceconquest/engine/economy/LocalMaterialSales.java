package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.OrePricing;
import com.spaceconquest.engine.market.MarketCreditPolicy;
import java.util.*;

/** Paid sales of finite collected goods to local markets; unsold material stays privately owned. */
public final class LocalMaterialSales {
    public record HubPayment(String hubId, double cashPaid, double supplierCreditIssued) {}
    public record Sale(OreInventory remaining, double credits, java.util.List<HubPayment> hubPayments) {
        public Sale(OreInventory remaining, double credits) { this(remaining, credits, java.util.List.of()); }
        public Sale { hubPayments = hubPayments == null ? java.util.List.of() : java.util.List.copyOf(hubPayments); }
    }
    private LocalMaterialSales() {}
    public static Sale sell(long turn, String body, OreInventory stock, Map<String, CommercialHub> hubs,
                     Map<String, MarketAccount> accounts) {
        return sell(null, turn, body, stock, hubs, accounts, false);
    }
    public static Sale sell(GameState state, long turn, String body, OreInventory stock,
                            Map<String, CommercialHub> hubs, Map<String, MarketAccount> accounts) {
        return sell(state, turn, body, stock, hubs, accounts, false);
    }
    static Sale sell(long turn, String body, OreInventory stock, Map<String, CommercialHub> hubs,
                     Map<String, MarketAccount> accounts, boolean requireDemand) {
        return sell(null, turn, body, stock, hubs, accounts, requireDemand);
    }
    static Sale sell(GameState state, long turn, String body, OreInventory stock,
                     Map<String, CommercialHub> hubs, Map<String, MarketAccount> accounts, boolean requireDemand) {
        return sell(state, turn, body, stock, hubs, accounts, requireDemand, new HashMap<>());
    }
    static Sale sell(GameState state, long turn, String body, OreInventory stock,
                     Map<String, CommercialHub> hubs, Map<String, MarketAccount> accounts,
                     boolean requireDemand, Map<String, Double> demandBasketByHub) {
        Map<String, MarketAccount> openingAccounts = new TreeMap<>();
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
            double demandBasket = demandBasketByHub.computeIfAbsent(id,
                    ignored -> MarketCreditPolicy.availableDemandBasketCredit(hub, account));
            double supplierCredit = MarketCreditPolicy.availableSupplierCredit(
                    hub, account, material, price, demandBasket);
            double room = state == null ? Math.max(0, hub.storageCapacityKg() - hub.currentStoredWeightKg())
                    : com.spaceconquest.engine.market.MarketStoragePolicy.availableKg(state, hub);
            kg = Math.min(kg, Math.min(room,
                    price == 0 ? Double.MAX_VALUE : (account.unsettledSalesCredits() + supplierCredit) / price));
            if (kg <= 0) continue;
            var incoming = stock.take(material, kg, stock.massKg(material));
            stock = stock.remove(material, kg, stock.massKg(material));
            var old = hub.activeOrders().getOrDefault(material, new MarketOrder(material, 0, 0, price / IndustryMarketProcessor.WHOLESALE_SHARE, 0));
            var added = new MarketOrder(material, old.supplyKg() + kg, old.demandKg(), old.pricePerKg(), old.shortcomingScore(), old.oreInventory());
            var updated = OrePricing.withIncoming(added, incoming, hub);
            hubs.put(id, hub.withMaterialInventory(turn, hub.currentStoredWeightKg() + kg, material, updated));
            double nextBasket = demandBasket + MarketCreditPolicy.demandBasketContribution(updated)
                    - MarketCreditPolicy.demandBasketContribution(old);
            demandBasketByHub.put(id, Math.max(0.0, nextBasket));
            double payment = kg * price;
            openingAccounts.putIfAbsent(id, account);
            double cashPayment = Math.min(payment, account.unsettledSalesCredits());
            accounts.put(id, account.spendCash(cashPayment).borrowForDemand(payment - cashPayment));
            credits += kg * price;
        }
        return new Sale(stock, credits, hubPayments(openingAccounts, accounts));
    }

    private static java.util.List<HubPayment> hubPayments(Map<String, MarketAccount> opening,
            Map<String, MarketAccount> closing) {
        var payments = new java.util.ArrayList<HubPayment>(opening.size());
        for (var entry : opening.entrySet()) {
            String hubId = entry.getKey();
            MarketAccount before = entry.getValue();
            MarketAccount after = closing.getOrDefault(hubId, before);
            double cashPaid = Math.max(0.0, before.unsettledSalesCredits() - after.unsettledSalesCredits());
            double creditIssued = Math.max(0.0, after.demandBackedCreditDebtCredits()
                    - before.demandBackedCreditDebtCredits());
            if (cashPaid > 1e-9 || creditIssued > 1e-9)
                payments.add(new HubPayment(hubId, cashPaid, creditIssued));
        }
        return java.util.List.copyOf(payments);
    }
}
