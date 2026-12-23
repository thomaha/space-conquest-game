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
                         List<MarketAccount> marketAccounts, List<PublicSale> publicSales) {
        public Result(List<PlanetaryBalanceSheet> balanceSheets, List<CommercialHub> commercialHubs,
                      List<MarketAccount> marketAccounts) {
            this(balanceSheets, commercialHubs, marketAccounts, List.of());
        }
        public Result { publicSales = publicSales == null ? List.of() : List.copyOf(publicSales); }
    }
    public record PublicSale(String bodyId, String hubId, double cashPaidCredits,
                             double supplierCreditIssuedCredits) {}

    public Result process(GameState state) {
        return process(state, null, Map.of());
    }

    public Result process(GameState state, MarketPurchaseQueue sharedPurchases) {
        return process(state, sharedPurchases, Map.of());
    }

    public Result process(GameState state, MarketPurchaseQueue sharedPurchases,
                          Map<String, Double> reservedPublicServiceCreditsByBody) {
        var hubs = new TreeMap<String, CommercialHub>(); state.commercialHubs().forEach(h -> hubs.put(h.id(), h));
        var accounts = new TreeMap<String, MarketAccount>(); state.marketAccounts().forEach(a -> accounts.put(a.hubId(), a));
        var economiesBySystem = new HashMap<String, Map<String, SystemEconomy>>();
        state.systemEconomies().forEach(economy -> economiesBySystem
                .computeIfAbsent(economy.systemId(), ignored -> new HashMap<>())
                .putIfAbsent(economy.empireId(), economy));
        var empiresById = new HashMap<String, Empire>();
        state.empires().forEach(empire -> empiresById.put(empire.id(), empire));
        var sheets = new ArrayList<PlanetaryBalanceSheet>();
        var publicSales = new ArrayList<PublicSale>();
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
        for (var sheet : state.planetaryBalanceSheets()) {
            var economy = economiesBySystem.getOrDefault(sheet.systemId(), Map.of()).get(sheet.empireId());
            var owner = empiresById.get(sheet.empireId());
            if (economy == null || owner == null || !activeBodies.contains(sheet.planetId()) || owner.societyStructure() != null
                    && owner.societyStructure().toLowerCase(Locale.ROOT).contains("hive")
                    || sheet.municipalMaterials().lastProcessedTurn() >= state.turn()) { sheets.add(sheet); continue; }
            double requestedServiceReservation = reservedPublicServiceCreditsByBody == null ? 0.0
                    : reservedPublicServiceCreditsByBody.getOrDefault(sheet.planetId(), 0.0);
            double serviceReservation = Double.isFinite(requestedServiceReservation)
                    ? Math.max(0.0, requestedServiceReservation) : 0.0;
            // Subsidies and service transfers share the already-charged non-payroll budget.
            double desired = Math.max(0, sheet.publicSectorFundingCredits()
                    - sheet.publicIndustrySubsidiesCredits() - serviceReservation);
            double funded = Math.max(0, desired - sheet.outstandingDebtCredits());
            var ledger = new Body(state, sheet, hubs, accounts, sharedPurchases);
            ledger.retireAssets();
            ledger.sellRecovered();
            publicSales.addAll(ledger.publicSales());
            ledger.purchase(economy, funded);
            // Return the part withheld by municipal debt as well as funded money that found no local supply.
            double unspentFunding = Math.max(0, desired - funded)
                    + Math.max(0, ledger.purchaseBudget - ledger.spent);
            sheets.add(sheet.withMunicipalMaterials(ledger.snapshot(), ledger.sales, unspentFunding));
        }
        return new Result(List.copyOf(sheets), List.copyOf(hubs.values()), List.copyOf(accounts.values()),
                List.copyOf(publicSales));
    }

    private static final class Body {
        final long turn;
        final GameState state;
        final String empireId;
        final String body;
        final Map<String, CommercialHub> hubs;
        final List<String> localHubIds;
        final Map<String, MarketAccount> accounts;
        final MarketPurchaseQueue purchaseQueue;
        final boolean ownsPurchaseQueue;
        final MunicipalMaterialPolicy policy = MunicipalMaterialPolicy.load();
        final Map<String, OreInventory> assets = new TreeMap<>();
        final Map<String, Map<String, Double>> replacementNeeds;
        final Map<String, Double> waste = new TreeMap<>(), purchases = new TreeMap<>(), recovered = new TreeMap<>();
        final Map<String, MunicipalMaterials.ServiceCoverage> coverage = new TreeMap<>();
        final Map<String, Double> saleCashPaid = new TreeMap<>(), saleCreditIssued = new TreeMap<>();
        OreInventory scrap;
        double spent, sales, purchaseBudget;

        Body(GameState state, PlanetaryBalanceSheet sheet, Map<String, CommercialHub> hubs,
             Map<String, MarketAccount> accounts, MarketPurchaseQueue sharedPurchases) {
            this.state = state; turn = state.turn(); empireId = sheet.empireId();
            body = sheet.planetId(); this.hubs = hubs; this.accounts = accounts;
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
            replacementNeeds = MunicipalAssetReplacementDemand.bySector(assets, turn);
            waste.putAll(sheet.municipalMaterials().wasteElementsKg());
            scrap = sheet.municipalMaterials().recoveredStock();
        }

        void retireAssets() {
            for (String sector : List.copyOf(assets.keySet())) {
                var rule = policy.sectors().get(sector);
                if (rule == null) continue;
                var due = replacementNeeds.getOrDefault(sector, Map.of());
                var retained = new ArrayList<OreLot>();
                var remaining = new HashMap<>(due);
                for (var lot : assets.get(sector).lots()) {
                    double requested = remaining.getOrDefault(lot.materialId(), 0.0);
                    double retired = Math.min(lot.massKg(), requested);
                    if (retired <= 0) {
                        retained.add(lot);
                        continue;
                    }
                    remaining.put(lot.materialId(), requested - retired);
                    if (retired < lot.massKg()) retained.add(new OreLot(lot.materialId(), lot.originId(),
                            lot.massKg() - retired, lot.assay()));
                    var recovery = policy.recovery().get(lot.materialId());
                    double fraction = recovery == null ? 0 : recovery.fraction();
                    double kg = PhysicalUnitRounding.kilograms(retired * fraction);
                    if (kg > 0) {
                        scrap = scrap.plus(new OreInventory(List.of(new OreLot(recovery.materialId(),
                                "municipal:" + body + ":" + recovery.materialId(), kg, lot.assay()))));
                        recovered.merge(recovery.materialId(), kg, Double::sum);
                    }
                    lot.assay().elementsKg(retired - kg)
                            .forEach((element, mass) -> waste.merge(element, mass, Double::sum));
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
                double kg = Math.floor(Math.min(bulk, Math.min(com.spaceconquest.engine.market.MarketStoragePolicy.availableKg(state, hub),
                        (account.unsettledSalesCredits() + supplierCredit) / price)));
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
                saleCashPaid.merge(id, cashPayment, Double::sum);
                saleCreditIssued.merge(id, payment - cashPayment, Double::sum);
                sales += kg * price;
            }
        }

        List<PublicSale> publicSales() {
            return saleCashPaid.keySet().stream().sorted()
                    .map(hubId -> new PublicSale(body, hubId, saleCashPaid.getOrDefault(hubId, 0.0),
                            saleCreditIssued.getOrDefault(hubId, 0.0))).toList();
        }

        void purchase(SystemEconomy economy, double funding) {
            double desiredMaterialFunding = 0;
            for (String sector : new TreeSet<>(policy.sectors().keySet())) {
                var replacement = replacementNeeds.getOrDefault(sector, Map.of());
                desiredMaterialFunding += MunicipalAssetReplacementDemand.cost(state, body, replacement)
                        * economy.allocationForSector(sector);
            }
            double fundedShare = desiredMaterialFunding <= 0 ? 0
                    : Math.clamp(funding / desiredMaterialFunding, 0, 1);
            for (String sector : new TreeSet<>(policy.sectors().keySet())) {
                var materials = replacementNeeds.getOrDefault(sector, Map.of());
                double fullReplacementNeed = MunicipalAssetReplacementDemand.cost(state, body, materials);
                double allocation = economy.allocationForSector(sector);
                double replacementBudget = fullReplacementNeed * allocation * fundedShare;
                double required = fullReplacementNeed * allocation;
                purchaseBudget += replacementBudget;
                double before = spent;
                if (fullReplacementNeed > 0 && Double.isFinite(fullReplacementNeed) && replacementBudget > 0)
                    for (var entry : new TreeMap<>(materials).entrySet()) buy(sector, entry.getKey(),
                            entry.getValue() * allocation * fundedShare);
                coverage.put(sector, new MunicipalMaterials.ServiceCoverage(required,
                        Math.min(required, Math.max(0, spent - before))));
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
                // The market forecast already includes municipal replacement. Do not post it twice.
                var updated = new MarketOrder(material, Math.max(0, order.supplyKg() - kg), Math.max(order.demandKg(), remaining),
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
