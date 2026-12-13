package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.ship.*;
import java.util.HashMap;
import java.util.Map;

/** Sells a mining ship's assayed cargo to a local commercial hub and credits its owner. */
public final class MiningMarketSettlement {
    private MiningMarketSettlement() {}

    public static GameState sell(GameState state, String ownerId, String shipId, String hubId) {
        var hub = state.commercialHubs().stream().filter(item -> hubId.equals(item.id())).findFirst().orElse(null);
        var fleet = ShipRetirementPlan.fleet(state, shipId);
        var ship = fleet == null ? null : fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
        if (hub == null || fleet == null || ship == null || !ownerId.equals(fleet.ownerEntityId())
                || !ownerId.equals(ship.ownerEntityId()) || !fleet.location().stationaryAt(serviceSite(state, hub))) return state;
        var hubs = new HashMap<String, CommercialHub>();
        hubs.put(hub.id(), hub);
        var accounts = new HashMap<String, MarketAccount>();
        state.marketAccounts().forEach(item -> accounts.put(item.hubId(), item));
        var sale = LocalMaterialSales.sell(state, state.turn(), hub.entityId(), ship.oreInventory(), hubs, accounts);
        OreInventory removed = subtract(ship.oreInventory(), sale.remaining());
        if (removed.lots().stream().mapToDouble(com.spaceconquest.engine.industry.OreLot::massKg).sum() <= 1e-9
                || sale.credits() <= 0) return state;
        var cargo = new HashMap<>(ship.storedCargoKg());
        removed.lots().forEach(lot -> cargo.compute(lot.materialId(), (id, value) -> value == null || value <= lot.massKg() + 1e-6
                ? null : value - lot.massKg()));
        var updatedShip = new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), ship.currentHullHealth(),
                ship.currentShieldHealth(), ship.currentFuelKg(), cargo, ship.passengerCount(), ship.passengerRaceId(),
                ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage())
                .withOreInventory(sale.remaining().aligned(cargo));
        var fleets = fleet.withShips(fleet.ships().stream().map(item -> shipId.equals(item.id()) ? updatedShip : item).toList());
        var changed = state.withFleets(state.fleets().stream().map(item -> fleet.id().equals(item.id()) ? fleets : item).toList())
                .withCommercialHubs(state.commercialHubs().stream().map(item -> item.id().equals(hub.id())
                        ? hubs.get(hub.id()) : item).toList())
                .withMarketAccounts(accounts.values().stream().toList());
        var openingAccount = state.marketAccounts().stream()
                .filter(item -> hub.id().equals(item.hubId())).findFirst()
                .orElse(new MarketAccount(hub.id(), 0.0));
        var closingAccount = accounts.getOrDefault(hub.id(), openingAccount);
        double cashPaid = Math.max(0.0, openingAccount.unsettledSalesCredits()
                - closingAccount.unsettledSalesCredits());
        double creditIssued = Math.max(0.0, closingAccount.demandBackedCreditDebtCredits()
                - openingAccount.demandBackedCreditDebtCredits());
        String ownerType = changed.corporations().stream().anyMatch(item -> ownerId.equals(item.id()))
                ? "CORPORATION" : "EMPIRE";
        var ledger = changed.financialDebtLedger().recordMiningSale(ownerType, ownerId, hub.id(),
                sale.credits(), cashPaid, creditIssued, changed.turn(), shipId);
        changed = changed.toBuilder().financialDebtLedger(ledger).build();
        changed = recordMiningSale(changed, ownerId, shipId, hub, removed, sale.credits());
        return creditOwner(changed, ownerId, sale.credits());
    }

    private static GameState recordMiningSale(GameState state, String ownerId, String shipId,
                                               com.spaceconquest.engine.CommercialHub hub,
                                               OreInventory sold, double saleCredits) {
        var order = state.shipMiningState().orders().get(shipId);
        if (order == null || !ownerId.equals(order.ownerId()) || !asteroidOrder(state, order)) return state;
        String beltId = asteroidBeltId(state, order);
        if (beltId == null) return state;
        var quantities = sold.lots().stream().collect(java.util.stream.Collectors.groupingBy(
                com.spaceconquest.engine.industry.OreLot::materialId,
                java.util.TreeMap::new,
                java.util.stream.Collectors.summingDouble(com.spaceconquest.engine.industry.OreLot::massKg)));
        var quote = order.selectedDecision();
        var values = quantities.entrySet().stream().collect(java.util.stream.Collectors.toMap(
                java.util.Map.Entry::getKey, entry -> entry.getValue() * salePricePerKg(hub, sold,
                        entry.getKey(), entry.getValue()), (left, right) -> left, java.util.TreeMap::new));
        double totalWeight = values.values().stream().mapToDouble(Double::doubleValue).sum();
        double totalKg = quantities.values().stream().mapToDouble(Double::doubleValue).sum();
        var economics = state.shipMiningState();
        for (var entry : quantities.entrySet()) {
            String material = entry.getKey();
            double share = totalWeight > 0 ? values.get(material) / totalWeight : entry.getValue() / totalKg;
            double materialRevenue = saleCredits * share;
            boolean hasCostQuote = quote != null && quote.saleCredits() > 0 && material.equals(quote.materialId());
            double fuelCost = hasCostQuote ? quote.minerFuelCostCredits() * materialRevenue / quote.saleCredits() : 0;
            economics = economics.withSale(ownerId, shipId, beltId, material, state.turn(),
                    entry.getValue(), materialRevenue, fuelCost, hasCostQuote);
        }
        return state.toBuilder().shipMiningState(economics).build();
    }

    private static double salePricePerKg(com.spaceconquest.engine.CommercialHub hub, OreInventory sold,
                                         String material, double quantityKg) {
        double bid = com.spaceconquest.engine.market.OrePricing.bidPrice(hub, material,
                sold.assay(material, quantityKg));
        return Math.max(0, bid * com.spaceconquest.engine.industry.IndustryMarketProcessor.WHOLESALE_SHARE);
    }

    private static boolean asteroidOrder(GameState state, ShipMiningOrder order) {
        return asteroidBeltId(state, order) != null;
    }

    private static String asteroidBeltId(GameState state, ShipMiningOrder order) {
        if (com.spaceconquest.engine.industry.AsteroidBeltFrontier.belt(state, order.depositId()) != null)
            return order.depositId();
        var target = state.geologicalDeposits().stream().filter(item -> order.depositId().equals(item.id()))
                .findFirst().orElse(null);
        return target == null || com.spaceconquest.engine.industry.AsteroidBeltFrontier.belt(state, target.planetId()) == null
                ? null : target.planetId();
    }

    private static OreInventory subtract(OreInventory before, OreInventory after) {
        var removed = new java.util.ArrayList<com.spaceconquest.engine.industry.OreLot>();
        for (var lot : before.lots()) {
            double quantity = lot.massKg() - after.lots().stream().filter(item -> item.materialId().equals(lot.materialId())
                    && item.originId().equals(lot.originId())).mapToDouble(com.spaceconquest.engine.industry.OreLot::massKg).sum();
            if (quantity > 1e-9) removed.add(lot.scale(quantity / lot.massKg()));
        }
        return new OreInventory(removed);
    }

    private static FleetLocation.Site serviceSite(GameState state, CommercialHub hub) {
        if (com.spaceconquest.engine.industry.AsteroidBeltFrontier.belt(state, hub.entityId()) != null)
            return FleetLocation.Site.deepSpace(hub.entityId());
        if (state.orbitalStations().stream().anyMatch(item -> hub.entityId().equals(item.id())))
            return FleetLocation.Site.docked(hub.entityId());
        return FleetLocation.Site.orbit(hub.entityId());
    }

    private static GameState creditOwner(GameState state, String ownerId, double credits) {
        var corporation = state.corporations().stream().filter(item -> ownerId.equals(item.id())).findFirst().orElse(null);
        if (corporation != null) return state.withCorporations(state.corporations().stream().map(item -> item.id().equals(ownerId)
                ? new Corporation(item.id(), item.name(), item.empireId(), item.headquartersEntityId(), item.marketOrientation(),
                item.liquidCapitalReserves() + credits, item.ownedFacilityIds(), item.ownedShipIds(), item.claimedVeinIds(), item.controlledSystemIds()) : item).toList());
        return state.withEmpires(state.empires().stream().map(item -> item.id().equals(ownerId)
                ? new Empire(item.id(), item.name(), item.raceId(), item.societyStructure(), item.treasuryCredits() + credits,
                item.corporateTaxRate(), item.controlledSystemIds(), item.ministries(), item.systemGovernorAssignments(),
                item.unlockedTechIds(), item.activeShipDesignIds(), item.corporateInterestExpenseDeductibility()) : item).toList());
    }
}
