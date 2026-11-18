package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.OrePricing;
import com.spaceconquest.engine.market.MarketCreditPolicy;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.market.MarketPurchaseQueue;
import java.util.*;

/** Converts a funded part of the already-charged public budget into physical local assets. */
public final class MunicipalMaterialProcessor {
    public record Result(List<PlanetaryBalanceSheet> balanceSheets, List<CommercialHub> commercialHubs,
                         List<MarketAccount> marketAccounts) {}

    public Result process(GameState state) {
        return process(state, null);
    }

    public Result process(GameState state, MarketPurchaseQueue sharedPurchases) {
        var hubs = new TreeMap<String, CommercialHub>(); state.commercialHubs().forEach(h -> hubs.put(h.id(), h));
        var accounts = new TreeMap<String, MarketAccount>(); state.marketAccounts().forEach(a -> accounts.put(a.hubId(), a));
        var economiesBySystem = new HashMap<String, Map<String, SystemEconomy>>();
        state.systemEconomies().forEach(economy -> economiesBySystem
                .computeIfAbsent(economy.systemId(), ignored -> new HashMap<>())
                .putIfAbsent(economy.empireId(), economy));
        var empiresById = new HashMap<String, Empire>();
        state.empires().forEach(empire -> empiresById.put(empire.id(), empire));
        var sheets = new ArrayList<PlanetaryBalanceSheet>();
        var activeBodies = new HashSet<String>();
        for (var system : state.solarSystems()) {
            for (var planet : system.planets()) {
                if (planet.populations().stream().anyMatch(p -> p.totalCount() > 0)) activeBodies.add(planet.id());
                for (var moon : planet.moons())
                    if (moon.populations().stream().anyMatch(p -> p.totalCount() > 0)) activeBodies.add(moon.id());
            }
            for (var belt : system.asteroidBelts())
                if (belt.populations().stream().anyMatch(p -> p.totalCount() > 0)) activeBodies.add(belt.id());
        }
        for (var station : state.orbitalStations())
            if (station.populations().stream().anyMatch(p -> p.totalCount() > 0)) activeBodies.add(station.id());
        var subsidiesByBody = new HashMap<String, Map<String, Double>>();
        var facilities = new HashMap<String, IndustrialFacility>(); state.industrialFacilities().forEach(f -> facilities.put(f.id(), f));
        state.industryAccounts().forEach(a -> {
            var f = facilities.get(a.facilityId());
            if (f != null && IndustrialFacility.PUBLIC_STATE.equals(f.ownershipType()))
                subsidiesByBody.computeIfAbsent(f.planetId(), ignored -> new HashMap<>())
                        .merge(f.ownerEntityId(), a.subsidyCredits(), Double::sum);
        });
        for (var sheet : state.planetaryBalanceSheets()) {
            var economy = economiesBySystem.getOrDefault(sheet.systemId(), Map.of()).get(sheet.empireId());
            var owner = empiresById.get(sheet.empireId());
            if (economy == null || owner == null || !activeBodies.contains(sheet.planetId()) || owner.societyStructure() != null
                    && owner.societyStructure().toLowerCase(Locale.ROOT).contains("hive")
                    || sheet.municipalMaterials().lastProcessedTurn() >= state.turn()) { sheets.add(sheet); continue; }
            double subsidies = subsidiesByBody.getOrDefault(sheet.planetId(), Map.of())
                    .getOrDefault(sheet.empireId(), 0.0);
            // Debt is not spendable money. Industry grants already use part of this same allocation.
            double desired = Math.max(0, sheet.publicSectorFundingCredits() - subsidies);
            double funded = Math.max(0, desired - sheet.outstandingDebtCredits());
            var ledger = new Body(state, sheet, hubs, accounts, sharedPurchases, owner);
            ledger.retireAssets();
            ledger.sellRecovered();
            ledger.purchase(economy, desired, funded);
            sheets.add(sheet.withMunicipalMaterials(ledger.snapshot(), ledger.sales, Math.max(0, ledger.purchaseBudget - ledger.spent)));
        }
        return new Result(List.copyOf(sheets), List.copyOf(hubs.values()), List.copyOf(accounts.values()));
    }

    private static double allocation(SystemEconomy economy, String sector) {
        return Math.max(0, switch (sector) {
            case "education" -> economy.educationAllocation();
            case "law" -> economy.lawAndOrderAllocation();
            case "health" -> economy.healthAndWelfareAllocation();
            case "infrastructure" -> economy.infrastructureAllocation();
            case "militia" -> economy.planetaryMilitiasAllocation();
            default -> throw new IllegalArgumentException("Unknown municipal sector");
        });
    }

    private static final class Body {
        final long turn;
        final GameState state;
        final String empireId;
        final String body;
        final Map<String, CommercialHub> hubs;
        final List<String> localHubIds;
        final Map<String, MarketAccount> accounts;
        final List<String> unlockedTechnologies;
        final Set<String> installedMaterials;
        final MarketPurchaseQueue purchaseQueue;
        final boolean ownsPurchaseQueue;
        final MunicipalMaterialPolicy policy = MunicipalMaterialPolicy.load();
        final Map<String, OreInventory> assets = new TreeMap<>();
        final Map<String, Double> waste = new TreeMap<>(), purchases = new TreeMap<>(), recovered = new TreeMap<>();
        final Map<String, MunicipalMaterials.ServiceCoverage> coverage = new TreeMap<>();
        OreInventory scrap;
        double spent, sales, purchaseBudget;

        Body(GameState state, PlanetaryBalanceSheet sheet, Map<String, CommercialHub> hubs,
             Map<String, MarketAccount> accounts, MarketPurchaseQueue sharedPurchases, Empire owner) {
            this.state = state; turn = state.turn(); empireId = sheet.empireId();
            body = sheet.planetId(); this.hubs = hubs; this.accounts = accounts;
            unlockedTechnologies = owner.unlockedTechIds();
            installedMaterials = MunicipalMaterialPolicy.installedMaterials(state, empireId, body);
            localHubIds = hubs.values().stream().filter(hub -> body.equals(hub.entityId()))
                    .map(CommercialHub::id).toList();
            ownsPurchaseQueue = sharedPurchases == null;
            if (ownsPurchaseQueue) {
                var openingStock = new HashMap<MarketPurchaseQueue.StockKey, Double>();
                for (var hub : hubs.values()) for (var order : hub.activeOrders().values())
                    openingStock.put(new MarketPurchaseQueue.StockKey(hub.id(), order.resourceId()), order.supplyKg());
                purchaseQueue = new MarketPurchaseQueue(openingStock, Map.of());
            } else purchaseQueue = sharedPurchases;
            assets.putAll(sheet.municipalMaterials().sectorAssets());
            waste.putAll(sheet.municipalMaterials().wasteElementsKg());
            scrap = sheet.municipalMaterials().recoveredStock();
        }

        void retireAssets() {
            for (String sector : List.copyOf(assets.keySet())) {
                var rule = policy.sectors().get(sector);
                if (rule == null) continue;
                var retained = new ArrayList<OreLot>();
                for (var lot : assets.get(sector).lots()) {
                    double wear = 1 / rule.serviceLifeDays(lot.materialId());
                    if (wear < 1) retained.add(lot.scale(1 - wear));
                    var recovery = policy.recovery().get(lot.materialId());
                    double fraction = recovery == null ? 0 : recovery.fraction();
                    if (fraction > 0) {
                        double kg = lot.massKg() * wear * fraction;
                        scrap = scrap.plus(new OreInventory(List.of(new OreLot(recovery.materialId(),
                                "municipal:" + body + ":" + recovery.materialId(), kg, lot.assay()))));
                        recovered.merge(recovery.materialId(), kg, Double::sum);
                    }
                    lot.assay().elementsKg(lot.massKg() * wear * (1 - fraction))
                            .forEach((element, kg) -> waste.merge(element, kg, Double::sum));
                }
                assets.put(sector, new OreInventory(retained));
            }
        }

        void sellRecovered() {
            var materials = new TreeSet<String>(); scrap.lots().forEach(l -> materials.add(l.materialId()));
            for (String material : materials) for (String id : localHubIds) {
                var hub = hubs.get(id);
                var account = accounts.getOrDefault(id, new MarketAccount(id, 0));
                double bulk = scrap.massKg(material); if (bulk <= 0) break;
                double price = OrePricing.bidPrice(hub, material, scrap.assay(material, bulk)) * IndustryMarketProcessor.WHOLESALE_SHARE;
                if (!Double.isFinite(price) || price <= 0) continue;
                double supplierCredit = MarketCreditPolicy.availableSupplierCredit(hub, account, material, price);
                double kg = Math.min(bulk, Math.min(com.spaceconquest.engine.market.MarketStoragePolicy.availableKg(state, hub),
                        (account.unsettledSalesCredits() + supplierCredit) / price));
                if (kg <= 0) continue;
                var incoming = scrap.take(material, kg, bulk); scrap = scrap.remove(material, kg, bulk);
                var previous = hub.activeOrders().getOrDefault(material, new MarketOrder(material, 0, 0, price / IndustryMarketProcessor.WHOLESALE_SHARE, 0));
                var added = new MarketOrder(material, previous.supplyKg() + kg, previous.demandKg(), previous.pricePerKg(),
                        previous.shortcomingScore(), previous.oreInventory());
                var updated = OrePricing.withIncoming(added, incoming, hub);
                hubs.put(id, hub.withMaterialInventory(turn, hub.currentStoredWeightKg() + kg, material, updated));
                double payment = kg * price;
                double cashPayment = Math.min(payment, account.unsettledSalesCredits());
                accounts.put(id, account.spendCash(cashPayment).borrowForDemand(payment - cashPayment));
                sales += kg * price;
            }
        }

        void purchase(SystemEconomy economy, double desiredFunding, double funding) {
            double totalAllocation = policy.sectors().keySet().stream().mapToDouble(s -> allocation(economy, s)).sum();
            if (totalAllocation <= 0) return;
            double fundedShare = desiredFunding <= 0 ? 0 : Math.clamp(funding / desiredFunding, 0, 1);
            for (String sector : new TreeSet<>(policy.sectors().keySet())) {
                var rule = policy.sectors().get(sector);
                double desired = desiredFunding * allocation(economy, sector) / totalAllocation * rule.materialShare();
                double budget = desired * fundedShare;
                purchaseBudget += budget;
                var basket = rule.basket(unlockedTechnologies, installedMaterials);
                double cost = basket.entrySet().stream().mapToDouble(e -> e.getValue() * price(e.getKey())).sum();
                double before = spent;
                if (cost > 0 && Double.isFinite(cost) && budget > 0)
                    for (var entry : new TreeMap<>(basket).entrySet())
                        buy(sector, entry.getKey(), entry.getValue() * budget / cost);
                coverage.put(sector, new MunicipalMaterials.ServiceCoverage(desired, Math.min(desired, Math.max(0, spent - before))));
            }
        }

        double price(String material) {
            return localHubIds.stream().map(hubs::get)
                    .mapToDouble(h -> {
                        var order = h.activeOrders().get(material);
                        return order == null ? Double.NaN
                                : com.spaceconquest.engine.market.MarketHubPricing.buyerPrice(h, order.pricePerKg());
                    })
                    .filter(price -> Double.isFinite(price) && price > 0)
                    .min().orElseGet(() -> MarketProcessor.basePricePerKg(material));
        }

        void buy(String sector, String material, double requested) {
            if (!Double.isFinite(requested) || requested <= 0) return;
            double budget = requested * price(material), remaining = requested;
            var local = localHubIds.stream().map(hubs::get).sorted(Comparator
                    .comparingDouble((CommercialHub h) -> h.activeOrders().containsKey(material)
                            ? com.spaceconquest.engine.market.MarketHubPricing.buyerPrice(h,
                            h.activeOrders().get(material).pricePerKg()) : Double.POSITIVE_INFINITY)
                    .thenComparing(CommercialHub::id)).map(CommercialHub::id).toList();
            for (String id : local) {
                var hub = hubs.get(id); var order = hub.activeOrders().get(material);
                double postedPrice = order == null ? MarketProcessor.basePricePerKg(material) : order.pricePerKg();
                double buyerPrice = com.spaceconquest.engine.market.MarketHubPricing.buyerPrice(hub, postedPrice);
                if (!Double.isFinite(buyerPrice) || buyerPrice <= 0) continue;
                if (order == null) order = new MarketOrder(material, 0, 0, postedPrice, 0);
                double kg = Math.min(remaining, Math.min(Math.max(0, order.supplyKg()), budget / buyerPrice));
                MarketPurchaseQueue.Receipt receipt = null;
                if (kg > 0) {
                    String buyerId = "municipal:" + body + ":" + sector;
                    purchaseQueue.reconcileStock(id, material, order.supplyKg());
                    purchaseQueue.reconcileBuyerCredits(buyerId, budget);
                    purchaseQueue.submit(buyerId, id, material, kg, buyerPrice, buyerPrice);
                    receipt = purchaseQueue.settlePending().getFirst();
                    kg = receipt.purchasedKg();
                }
                var updated = new MarketOrder(material, Math.max(0, order.supplyKg() - kg), order.demandKg() + remaining,
                        postedPrice, order.shortcomingScore(), order.withSupply(Math.max(0, order.supplyKg() - kg)).oreInventory());
                hubs.put(id, hub.withMaterialInventory(turn, Math.max(0, hub.currentStoredWeightKg() - kg), material, updated));
                if (kg > 0) {
                    var acquired = new OreLot(material, "municipal:" + body + ":" + sector + ":" + material, kg,
                            order.oreInventory().assay(material, order.supplyKg()));
                    assets.put(sector, assets.getOrDefault(sector, OreInventory.empty()).plus(new OreInventory(List.of(acquired))));
                    var cash = accounts.getOrDefault(id, new MarketAccount(id, 0));
                    if (receipt == null) throw new IllegalStateException("Purchased municipal materials require a market receipt");
                    accounts.put(id, cash.receive(receipt.paymentCredits()));
                    purchases.merge(material, kg, Double::sum); spent += receipt.paymentCredits(); budget = Math.max(0, budget - receipt.paymentCredits());
                    remaining = Math.max(0, remaining - kg);
                    purchaseQueue.reconcileStock(id, material, Math.max(0, order.supplyKg() - kg));
                }
                if (remaining <= 1e-9) break;
            }
        }

        MunicipalMaterials snapshot() {
            if (ownsPurchaseQueue) purchaseQueue.finish();
            return new MunicipalMaterials(turn, assets, scrap, waste, purchases, recovered, spent, sales, coverage);
        }
    }
}
