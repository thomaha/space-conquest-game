package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetPositioning;
import com.spaceconquest.engine.ship.IndependentShip;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipCapabilities;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import com.spaceconquest.engine.market.MarketPurchaseQueue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Buys physical construction inputs from one body's hub and settles the owner's payment. */
public final class ConstructionMaterials {
    private ConstructionMaterials() {}

    public record Purchase(GameState state, Map<String, Double> acquiredKg,
                           Map<String, Double> acquiredSourcesKg) {
        public Purchase(GameState state, Map<String, Double> acquiredKg) {
            this(state, acquiredKg, acquiredKg);
        }

        public Purchase {
            acquiredKg = acquiredKg == null ? Map.of() : Map.copyOf(acquiredKg);
            acquiredSourcesKg = acquiredSourcesKg == null ? Map.of() : Map.copyOf(acquiredSourcesKg);
        }

        public double totalKg() {
            return acquiredKg.values().stream().mapToDouble(Double::doubleValue).sum();
        }

        public boolean covers(Map<String, Double> bill) {
            return bill.entrySet().stream().allMatch(entry ->
                    acquiredKg.getOrDefault(entry.getKey(), 0.0) + 0.000001 >= entry.getValue());
        }
    }

    /** Resolves only a hub on the requested planet or moon. */
    public static String bodyForSystem(GameState state, String systemId, String preferredBodyId) {
        if (state == null || systemId == null || preferredBodyId == null) return null;
        SolarSystem system = state.solarSystems().stream()
                .filter(item -> item.id().equals(systemId)).findFirst().orElse(null);
        if (system == null) return null;
        List<String> bodies = new ArrayList<>();
        system.planets().forEach(planet -> {
            bodies.add(planet.id());
            planet.moons().forEach(moon -> bodies.add(moon.id()));
        });
        system.asteroidBelts().forEach(belt -> bodies.add(belt.id()));
        if (preferredBodyId != null && bodies.contains(preferredBodyId)
                && state.commercialHubs().stream().anyMatch(hub ->
                preferredBodyId.equals(hub.entityId()))) return preferredBodyId;
        return null;
    }

    /** Finds a hub on an orbital station at the specified site, never a surface hub. */
    public static String orbitalHubEntity(GameState state, String systemId, String siteId) {
        if (state == null || systemId == null) return null;
        return state.orbitalStations().stream()
                .filter(station -> systemId.equals(station.systemId())
                        && (siteId == null || siteId.equals(systemId)
                        || siteId.equals(station.id())
                        || siteId.equals(station.planetOrbitId())))
                .map(OrbitalStation::id)
                .filter(id -> state.commercialHubs().stream()
                        .anyMatch(hub -> id.equals(hub.entityId())))
                .findFirst().orElse(null);
    }

    /** Orbital projects can also consume already loaded cargo in an owner's local transport. */
    public static Purchase buyOrbitalUpTo(GameState state, String systemId, String siteId,
                                          String ownerId, Map<String, Double> requestedKg,
                                          double maxKg) {
        return buyOrbitalUpTo(state, systemId, siteId, ownerId, requestedKg, maxKg, null);
    }

    public static Purchase buyOrbitalUpTo(GameState state, String systemId, String siteId,
                                          String ownerId, Map<String, Double> requestedKg,
                                          double maxKg, MarketPurchaseQueue sharedPurchases) {
        if (state == null || systemId == null || ownerId == null || requestedKg == null)
            return new Purchase(state, Map.of());
        String hubEntity = orbitalHubEntity(state, systemId, siteId);
        Purchase fromHub = buyUpTo(state, hubEntity, ownerId, requestedKg, maxKg, sharedPurchases);
        GameState current = fromHub.state();
        Map<String, Double> acquired = new HashMap<>(fromHub.acquiredKg());
        Map<String, Double> sources = new HashMap<>(fromHub.acquiredSourcesKg());
        double remainingKg = Math.max(0.0, maxKg - fromHub.totalKg());
        if (remainingKg <= 0.000001) return fromHub;
        List<Fleet> fleets = new ArrayList<>(current.fleets());
        var catalog = MaterialGradePolicy.catalog();
        var requests = requestedKg.entrySet().stream()
                .sorted(java.util.Comparator.<Map.Entry<String, Double>>comparingInt(
                        entry -> MaterialGradePolicy.minimumGrade(entry.getKey(), catalog)).reversed()
                        .thenComparing(Map.Entry::getKey)).toList();
        for (int fleetIndex = 0; fleetIndex < fleets.size() && remainingKg > 0.000001; fleetIndex++) {
            Fleet fleet = fleets.get(fleetIndex);
            if (!ownerId.equals(fleet.ownerEntityId())
                    || !FleetPositioning.atSpaceConstructionSite(current, fleet, systemId, siteId)) continue;
            List<ShipInstance> ships = new ArrayList<>(fleet.ships());
            boolean changed = false;
            for (int shipIndex = 0; shipIndex < ships.size() && remainingKg > 0.000001; shipIndex++) {
                ShipInstance ship = ships.get(shipIndex);
                if (!eligibleConstructionTransport(current, ownerId, ship)) continue;
                var take = takeOrbitalCargo(current, ship, requests, catalog, acquired, sources, remainingKg);
                if (take.changed()) {
                    ships.set(shipIndex, take.ship());
                    changed = true;
                }
                remainingKg = take.remainingKg();
            }
            if (changed) fleets.set(fleetIndex, fleet.withShips(ships));
        }
        current = current.withFleets(fleets);
        List<IndependentShip> independentShips = new ArrayList<>(current.independentShips());
        for (int index = 0; index < independentShips.size() && remainingKg > 0.000001; index++) {
            IndependentShip independent = independentShips.get(index);
            ShipInstance ship = independent.ship();
            if (!ownerId.equals(ship.ownerEntityId())
                    || !FleetPositioning.atSpaceConstructionSite(current, independent.asFleetProxy(), systemId, siteId)
                    || !eligibleConstructionTransport(current, ownerId, ship)) continue;
            var take = takeOrbitalCargo(current, ship, requests, catalog, acquired, sources, remainingKg);
            if (take.changed()) independentShips.set(index, independent.withShip(take.ship()));
            remainingKg = take.remainingKg();
        }
        return new Purchase(current.withIndependentShips(independentShips), acquired, sources);
    }

    private record OrbitalCargoTake(ShipInstance ship, double remainingKg, boolean changed) {}

    private static boolean eligibleConstructionTransport(GameState state, String ownerId, ShipInstance ship) {
        return ownerId.equals(ship.ownerEntityId()) && isOrbitalTransport(state, ship)
                && !com.spaceconquest.engine.ship.ShipRefitPlan.reserved(state, ship.id())
                && !state.shipyardLedger().deployments().containsKey(ship.id())
                && ship.supplyState().orders().isEmpty()
                && state.tradeRoutes().stream().noneMatch(route -> route.carrierCommitted()
                && route.assignedFreighterIds().contains(ship.id()));
    }

    private static OrbitalCargoTake takeOrbitalCargo(GameState state, ShipInstance ship,
            List<Map.Entry<String, Double>> requests, List<com.spaceconquest.engine.Material> catalog,
            Map<String, Double> acquired, Map<String, Double> sources, double remainingKg) {
        Map<String, Double> cargo = new HashMap<>(ship.storedCargoKg());
        boolean changed = false;
        for (var request : requests) {
            double needed = request.getValue() - acquired.getOrDefault(request.getKey(), 0.0);
            for (String candidate : MaterialGradePolicy.qualifyingMaterialIds(request.getKey(), catalog)) {
                double quantity = Math.min(remainingKg,
                        Math.min(Math.max(0.0, needed), cargo.getOrDefault(candidate, 0.0)));
                if (quantity <= 0.000001) continue;
                cargo.put(candidate, cargo.get(candidate) - quantity);
                acquired.merge(request.getKey(), quantity, Double::sum);
                sources.merge(candidate, quantity, Double::sum);
                needed -= quantity;
                remainingKg -= quantity;
                changed = true;
                if (needed <= 0.000001 || remainingKg <= 0.000001) break;
            }
            if (remainingKg <= 0.000001) break;
        }
        ShipInstance updated = changed ? new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(),
                ship.currentHullHealth(), ship.currentShieldHealth(), ship.currentFuelKg(), Map.copyOf(cargo),
                ship.passengerCount(), ship.passengerRaceId(), ship.transitMode(), ship.powerState(),
                ship.supplyState(), ship.moduleDamage()).withOreInventory(
                ship.oreInventory().adjusted(ship.storedCargoKg(), Map.copyOf(cargo))) : ship;
        return new OrbitalCargoTake(updated, remainingKg, changed);
    }

    public static boolean isOrbitalTransport(GameState state, ShipInstance ship) {
        ShipDesign design = state.shipDesigns().stream()
                .filter(item -> item.id().equals(ship.designId())).findFirst().orElse(null);
        return ShipCapabilities.cargo(design);
    }

    public static String systemForBody(GameState state, String bodyId) {
        if (state == null || bodyId == null) return null;
        String stationSystem = state.orbitalStations().stream()
                .filter(station -> bodyId.equals(station.id()))
                .map(OrbitalStation::systemId).findFirst().orElse(null);
        if (stationSystem != null) return stationSystem;
        for (SolarSystem system : state.solarSystems()) {
            if (system.asteroidBelts().stream().anyMatch(belt -> bodyId.equals(belt.id())))
                return system.id();
            for (var planet : system.planets()) {
                if (bodyId.equals(planet.id()) || planet.moons().stream()
                        .anyMatch(moon -> bodyId.equals(moon.id()))) return system.id();
            }
        }
        return null;
    }

    public static Purchase buyUpTo(GameState state, String bodyId, String ownerId,
                                   Map<String, Double> requestedKg) {
        return buyUpTo(state, bodyId, ownerId, requestedKg, Double.POSITIVE_INFINITY);
    }

    public static Purchase buyUpTo(GameState state, String bodyId, String ownerId,
                                   Map<String, Double> requestedKg, double maxKg) {
        return buyUpTo(state, bodyId, ownerId, requestedKg, maxKg, null);
    }

    /** Purchases a complete multi-resource bill atomically from shared market stock. */
    public static Purchase buyComplete(GameState state, String bodyId, String ownerId,
                                       Map<String, Double> requestedKg,
                                       MarketPurchaseQueue sharedPurchases) {
        if (state == null || bodyId == null || ownerId == null || requestedKg == null)
            return new Purchase(state, Map.of(), Map.of());
        if (sharedPurchases == null) return buyUpTo(state, bodyId, ownerId, requestedKg);
        if (!canBuyComplete(state, bodyId, ownerId, requestedKg, sharedPurchases))
            return new Purchase(state, Map.of(), Map.of());
        return buyUpTo(state, bodyId, ownerId, requestedKg,
                Double.POSITIVE_INFINITY, sharedPurchases);
    }

    /** Purchases a complete bill from the selected hub rather than an arbitrary hub on its body. */
    public static Purchase buyCompleteAtHub(GameState state, String hubId, String ownerId,
                                            Map<String, Double> requestedKg,
                                            MarketPurchaseQueue sharedPurchases) {
        if (state == null || hubId == null || ownerId == null || requestedKg == null)
            return new Purchase(state, Map.of(), Map.of());
        CommercialHub hub = hubById(state, hubId);
        if (hub == null) return new Purchase(state, Map.of(), Map.of());
        if (sharedPurchases == null)
            return buyUpToAtHub(state, hubId, ownerId, requestedKg, Double.POSITIVE_INFINITY, null);
        if (!canBuyComplete(state, hub.entityId(), ownerId, requestedKg, sharedPurchases, hubId))
            return new Purchase(state, Map.of(), Map.of());
        return buyUpToAtHub(state, hubId, ownerId, requestedKg, Double.POSITIVE_INFINITY, sharedPurchases);
    }

    private static boolean canBuyComplete(GameState state, String bodyId, String ownerId,
                                          Map<String, Double> requestedKg,
                                          MarketPurchaseQueue purchases) {
        return canBuyComplete(state, bodyId, ownerId, requestedKg, purchases, null);
    }

    private static boolean canBuyComplete(GameState state, String bodyId, String ownerId,
                                          Map<String, Double> requestedKg,
                                          MarketPurchaseQueue purchases, String exactHubId) {
        var hub = exactHubId == null
                ? state.commercialHubs().stream().filter(item -> bodyId.equals(item.entityId())).findFirst().orElse(null)
                : hubById(state, exactHubId);
        if (hub == null) return false;
        boolean hive = state.corporations().stream().noneMatch(item -> ownerId.equals(item.id()))
                && state.empires().stream().filter(item -> ownerId.equals(item.id()))
                .anyMatch(empire -> empire.societyStructure() != null
                        && empire.societyStructure().toLowerCase().contains("hive"));
        double credits = hive ? Double.MAX_VALUE : purchases.availableBuyerCredits(
                MarketPurchaseQueue.entityBuyerId(state, ownerId));
        var stock = new HashMap<String, Double>();
        var catalog = MaterialGradePolicy.catalog();
        var requests = requestedKg.entrySet().stream()
                .sorted(java.util.Comparator.<Map.Entry<String, Double>>comparingInt(
                        entry -> MaterialGradePolicy.minimumGrade(entry.getKey(), catalog)).reversed()
                        .thenComparing(Map.Entry::getKey)).toList();
        for (var request : requests) {
            if (!Double.isFinite(request.getValue()) || request.getValue() < 0) return false;
            double needed = request.getValue();
            for (String candidate : MaterialGradePolicy.qualifyingMaterialIds(request.getKey(), catalog)) {
                if (needed <= 1e-6) break;
                var order = hub.activeOrders().get(candidate);
                if (order == null || !Double.isFinite(order.pricePerKg()) || order.pricePerKg() < 0) continue;
                var quote = com.spaceconquest.engine.market.MarketTariffPolicy.quote(
                        state, hub, ownerId, order.pricePerKg(), hive);
                double price = quote.totalPricePerKg();
                double available = stock.computeIfAbsent(candidate,
                        id -> purchases.availableStockKg(hub.id(), id));
                double affordable = hive || price <= 0 ? needed : credits / price;
                double amount = Math.min(needed, Math.min(available, affordable));
                stock.put(candidate, available - amount);
                needed -= amount;
                if (!hive) credits -= amount * price;
            }
            if (needed > 1e-6) return false;
        }
        return true;
    }

    public static Purchase buyUpTo(GameState state, String bodyId, String ownerId,
                                   Map<String, Double> requestedKg, double maxKg,
                                   MarketPurchaseQueue sharedPurchases) {
        return buyUpTo(state, bodyId, ownerId, requestedKg, maxKg, sharedPurchases, null);
    }

    public static Purchase buyUpToAtHub(GameState state, String hubId, String ownerId,
                                        Map<String, Double> requestedKg, double maxKg,
                                        MarketPurchaseQueue sharedPurchases) {
        return buyUpTo(state, hubId, ownerId, requestedKg, maxKg, sharedPurchases, hubId);
    }

    private static Purchase buyUpTo(GameState state, String bodyId, String ownerId,
                                    Map<String, Double> requestedKg, double maxKg,
                                    MarketPurchaseQueue sharedPurchases, String exactHubId) {
        if (state == null || bodyId == null || ownerId == null || requestedKg == null) {
            return new Purchase(state, Map.of());
        }
        Corporation corporation = state.corporations().stream()
                .filter(item -> ownerId.equals(item.id())).findFirst().orElse(null);
        Empire empire = state.empires().stream()
                .filter(item -> ownerId.equals(item.id())).findFirst().orElse(null);
        if (corporation == null && empire == null) return new Purchase(state, Map.of());
        boolean hive = corporation == null && empire.societyStructure() != null
                && empire.societyStructure().toLowerCase().contains("hive");
        double cash = corporation != null ? corporation.liquidCapitalReserves()
                : hive ? Double.POSITIVE_INFINITY : empire.treasuryCredits();
        CommercialHub hub = exactHubId == null
                ? state.commercialHubs().stream().filter(item -> bodyId.equals(item.entityId())).findFirst().orElse(null)
                : hubById(state, exactHubId);
        if (hub == null) return new Purchase(state, Map.of());
        Map<MarketPurchaseQueue.StockKey, Double> openingStock = new HashMap<>();
        hub.activeOrders().values().forEach(order -> openingStock.put(
                new MarketPurchaseQueue.StockKey(hub.id(), order.resourceId()), order.supplyKg()));
        var purchaseQueue = sharedPurchases == null
                ? new MarketPurchaseQueue(openingStock,
                Map.of(MarketPurchaseQueue.entityBuyerId(state, ownerId),
                        hive ? Double.MAX_VALUE : Math.max(0.0, cash))) : sharedPurchases;
        String buyerId = MarketPurchaseQueue.entityBuyerId(state, ownerId);
        if (sharedPurchases != null)
            purchaseQueue.reconcileBuyerCredits(buyerId, hive ? Double.MAX_VALUE : Math.max(0.0, cash));
        Map<String, MarketOrder> orders = new HashMap<>(hub.activeOrders());
        Map<String, Double> acquired = new HashMap<>();
        Map<String, Double> sources = new HashMap<>();
        Map<String, Double> tariffs = new HashMap<>();
        List<MarketPurchaseQueue.Receipt> directReceipts = new ArrayList<>();
        double spent = 0.0;
        double remainingKg = Math.max(0.0, maxKg);
        var catalog = MaterialGradePolicy.catalog();
        var requests = requestedKg.entrySet().stream()
                .sorted(java.util.Comparator.<Map.Entry<String, Double>>comparingInt(
                        entry -> MaterialGradePolicy.minimumGrade(entry.getKey(), catalog)).reversed()
                        .thenComparing(Map.Entry::getKey)).toList();
        for (var request : requests) {
            if (remainingKg <= 0.000001) break;
            double desired = request.getValue();
            if (!Double.isFinite(desired) || desired <= 0.0) continue;
            double needed = desired - acquired.getOrDefault(request.getKey(), 0.0);
            for (String candidate : MaterialGradePolicy.qualifyingMaterialIds(request.getKey(), catalog)) {
                if (needed <= 0.000001 || remainingKg <= 0.000001) break;
                MarketOrder order = orders.get(candidate);
                if (order == null || !Double.isFinite(order.supplyKg()) || order.supplyKg() <= 0.0
                        || !Double.isFinite(order.pricePerKg()) || order.pricePerKg() < 0.0) continue;
                var quote = com.spaceconquest.engine.market.MarketTariffPolicy.quote(
                        state, hub, ownerId, order.pricePerKg(), hive);
                double price = quote.totalPricePerKg();
                double affordable = hive || price == 0.0 ? needed : Math.max(0.0, cash - spent) / price;
                double quantity = Math.min(remainingKg, Math.min(needed,
                        Math.min(order.supplyKg(), affordable)));
                if (quantity <= 0.0) continue;
                purchaseQueue.reconcileStock(hub.id(), candidate, order.supplyKg());
                purchaseQueue.submit(buyerId, hub.id(), candidate, quantity, price, price,
                        quote.hubPricePerKg(), quote.governmentId());
                var receipt = purchaseQueue.settlePending().getFirst();
                quantity = receipt.purchasedKg();
                if (quantity <= 0.0) continue;
                if (sharedPurchases == null) directReceipts.add(receipt);
                acquired.merge(request.getKey(), quantity, Double::sum);
                sources.merge(candidate, quantity, Double::sum);
                spent += receipt.paymentCredits();
                if (receipt.tariffRecipientId() != null)
                    tariffs.merge(receipt.tariffRecipientId(), receipt.tariffCredits(), Double::sum);
                needed -= quantity;
                remainingKg -= quantity;
                double rest = Math.max(0.0, order.supplyKg() - quantity);
                orders.put(candidate, new MarketOrder(order.resourceId(), rest, order.demandKg(),
                        order.pricePerKg(), order.shortcomingScore(), order.withSupply(rest).oreInventory()));
            }
        }
        if (sharedPurchases == null) purchaseQueue.finish();
        if (acquired.isEmpty()) return new Purchase(state, Map.of(), Map.of());
        CommercialHub updatedHub = hub.withInventory(state.turn(), Math.max(0.0, hub.currentStoredWeightKg()
                        - acquired.values().stream().mapToDouble(Double::doubleValue).sum()),
                orders);
        List<CommercialHub> hubs = new ArrayList<>(state.commercialHubs());
        hubs.set(hubs.indexOf(hub), updatedHub);
        GameState.Builder builder = state.toBuilder().commercialHubs(hubs);
        if (!hive) {
            double settled = spent;
            List<MarketAccount> accounts = new ArrayList<>(state.marketAccounts());
            MarketAccount old = accounts.stream().filter(account -> hub.id().equals(account.hubId()))
                    .findFirst().orElse(null);
            if (old != null) accounts.remove(old);
            // Tariffs are paid to the controlling government and never become hub trading cash.
            double tariffCredits = tariffs.values().stream().mapToDouble(Double::doubleValue).sum();
            accounts.add((old == null ? new MarketAccount(hub.id(), 0.0) : old)
                    .receive(Math.max(0.0, settled - tariffCredits))
                    .spendCash(Math.max(0.0, tariffCredits - settled)));
            builder.marketAccounts(accounts);
            if (corporation != null) {
                List<Corporation> corporations = state.corporations().stream().map(item ->
                        item.id().equals(ownerId) ? new Corporation(item.id(), item.name(),
                                item.empireId(), item.headquartersEntityId(), item.marketOrientation(),
                                Math.max(0.0, item.liquidCapitalReserves() - settled),
                                item.ownedFacilityIds(), item.ownedShipIds(), item.claimedVeinIds(), item.controlledSystemIds())
                                : item).toList();
                builder.corporations(corporations);
            } else {
                List<Empire> empires = state.empires().stream().map(item ->
                        item.id().equals(ownerId) ? new Empire(item.id(), item.name(), item.raceId(),
                                item.societyStructure(), Math.max(0.0, item.treasuryCredits() - settled),
                                item.corporateTaxRate(), item.controlledSystemIds(), item.ministries(),
                                item.systemGovernorAssignments(), item.unlockedTechIds(),
                                item.activeShipDesignIds(), item.corporateInterestExpenseDeductibility()) : item).toList();
                builder.empires(empires);
            }
        }
        GameState result = builder.build();
        for (var tariff : tariffs.entrySet())
            result = com.spaceconquest.engine.market.MarketTariffPolicy.creditGovernment(
                    result, tariff.getKey(), tariff.getValue());
        if (sharedPurchases == null && !directReceipts.isEmpty())
            result = recordDirectMarketSettlement(state, result, hub.id(), directReceipts);
        return new Purchase(result, acquired, sources);
    }

    private static GameState recordDirectMarketSettlement(GameState opening, GameState closing,
            String hubId, List<MarketPurchaseQueue.Receipt> receipts) {
        double openingDebt = opening.marketAccounts().stream()
                .filter(account -> hubId.equals(account.hubId()))
                .mapToDouble(com.spaceconquest.engine.economy.MarketAccount::demandBackedCreditDebtCredits)
                .findFirst().orElse(0.0);
        var settlement = new MarketPurchaseQueue.Settlement(receipts, Map.of(), Map.of(),
                Map.of(hubId, openingDebt));
        var ledger = closing.financialDebtLedger().recordMarketSettlement(settlement,
                closing.marketAccounts(), opening.turn());
        return closing.toBuilder().financialDebtLedger(ledger).build();
    }

    private static CommercialHub hubById(GameState state, String hubId) {
        return state.commercialHubs().stream().filter(hub -> hubId.equals(hub.id())).findFirst().orElse(null);
    }
}
