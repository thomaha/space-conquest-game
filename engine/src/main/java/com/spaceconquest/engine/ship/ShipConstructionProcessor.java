package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionProgress;
import com.spaceconquest.engine.market.MarketPurchaseQueue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Completes ship orders only after daily work and the entire physical bill are settled. */
public final class ShipConstructionProcessor {
    public static final double COMMISSIONED_HULL_HEALTH = 1000;
    public GameState process(GameState state) {
        return process(state, null);
    }

    public GameState process(GameState state, Map<String, Integer> paidWorkersByFacility) {
        return process(state, paidWorkersByFacility, null);
    }

    public GameState process(GameState state, Map<String, Integer> paidWorkersByFacility,
                             MarketPurchaseQueue sharedPurchases) {
        GameState operation = withIndependentFleetProxies(state);
        GameState current = operation.toBuilder().shipyardLedger(operation.shipyardLedger().payroll(operation)).build();
        List<ShipConstructionOrder> remaining = new ArrayList<>();
        List<ShipConstructionOrder> completed = new ArrayList<>();
        List<Fleet> fleets = new ArrayList<>(operation.fleets());
        Map<String, Double> remainingDailyCapacity = new HashMap<>();
        for (ShipConstructionOrder order : state.shipConstructionOrders()) {
            current = current.withFleets(fleets);
            ShipDesign design = state.shipDesigns().stream()
                    .filter(item -> order.designId().equals(item.id())
                            && order.ownerEntityId().equals(item.ownerEntityId()))
                    .findFirst().orElse(null);
            if (design == null) {
                current = ShipyardAccounting.record(current, order, 0, 0, false, "Blueprint unavailable");
                remaining.add(order);
                continue;
            }
            String provider = ShipyardAccess.provider(order);
            boolean orbital = current.orbitalStations().stream()
                    .anyMatch(station -> order.yardBodyId().equals(station.id())
                            && order.systemId().equals(station.systemId()));
            if (orbital && current.orbitalStations().stream().filter(station -> order.yardBodyId().equals(station.id())
                    && order.systemId().equals(station.systemId())).noneMatch(StationDockingCapacity::hasDockingService)) {
                current = ShipyardAccounting.record(current, order, 0, 0, false,
                        "Orbital shipyard has no operational docking or hangar service");
                remaining.add(order);
                continue;
            }
            String refitProblem = order.retirement() != null ? order.retirement().problem(current, order, design)
                    : order.refit() == null ? null : order.refit().problem(current, order, design);
            if (refitProblem != null) {
                current = ShipyardAccounting.record(current, order, 0, 0, false, refitProblem);
                remaining.add(order);
                continue;
            }
            if (!ShipyardAccess.permitted(current, order.ownerEntityId(), provider, order.systemId(),
                    order.constructionType())
                    || ShipManufacturingCapacity.forYard(current, provider, order.systemId(), order.yardBodyId())
                    < ShipManufacturingCapacity.requiredComplexity(design)
                    && !(order.refit() != null && ShipyardTechnology.hasShipRefitHangar(current,
                    order.systemId(), order.yardBodyId()))) {
                current = ShipyardAccounting.record(current, order, 0, 0, false, "Yard access or manufacturing capacity unavailable");
                remaining.add(order);
                continue;
            }
            String yardKey = order.systemId() + "/" + order.yardBodyId();
            Double availableCapacity = remainingDailyCapacity.get(yardKey);
            if (availableCapacity == null) {
                availableCapacity = ShipyardWorkCapacity.forYard(current, provider,
                        order.systemId(), order.yardBodyId(), paidWorkersByFacility).workPerDay();
            }
            double dailyWork = availableCapacity;
            double cashBeforeEscrow = com.spaceconquest.engine.economy.EconomicOwnership.cash(
                    current, order.ownerEntityId());
            GameState constructionFunds = order.investmentEscrowCredits() > 0
                    ? ShipyardPayments.change(current, order.ownerEntityId(),
                    order.investmentEscrowCredits() - cashBeforeEscrow) : current;
            var progress = ContractShipConstruction.advance(constructionFunds, order, dailyWork, orbital, sharedPurchases);
            ConstructionProgress.Step step = progress.progress();
            double escrowRemaining = order.investmentEscrowCredits() > 0
                    ? com.spaceconquest.engine.economy.EconomicOwnership.cash(step.state(), order.ownerEntityId()) : 0;
            if (order.investmentEscrowCredits() > 0) {
                GameState restored = ShipyardPayments.change(step.state(), order.ownerEntityId(),
                        cashBeforeEscrow - escrowRemaining);
                step = new ConstructionProgress.Step(restored, step.workHours(), step.consumedKg(),
                        step.consumedSourcesKg(), step.complete(), step.remainingStagedKg());
                if (step.complete() && escrowRemaining > 0)
                    step = new ConstructionProgress.Step(ShipyardPayments.change(step.state(),
                            order.ownerEntityId(), escrowRemaining), step.workHours(), step.consumedKg(),
                            step.consumedSourcesKg(), true, step.remainingStagedKg());
            }
            double usedWork = Math.max(0.0, step.workHours() - order.accumulatedWorkHours());
            remainingDailyCapacity.put(yardKey, Math.max(0.0, dailyWork - usedWork));
            current = step.state();
            double fee = order.yardContract() == null ? 0 : usedWork * order.yardContract().feeCreditsPerWorkUnit();
            String reason = workStatus(order, step.complete(), usedWork, dailyWork);
            current = ShipyardAccounting.record(current, order, usedWork, fee, step.complete(), reason);
            fleets = new ArrayList<>(current.fleets());
            if (step.complete()) {
                if (order.retirement() != null) {
                    current = order.retirement().complete(current, order, design);
                    fleets = new ArrayList<>(current.fleets());
                }
                else if (order.refit() == null && order.replacement() != null && order.replacement().independentSource())
                    current = commissionIndependent(current, order, orbital, design);
                else if (order.refit() == null) commission(fleets, order, orbital, design);
                else {
                    GameState completionState = current;
                    fleets.replaceAll(fleet -> order.refit().complete(completionState, fleet, design));
                }
                if (order.deployment() != null) current = current.toBuilder().shipyardLedger(current.shipyardLedger()
                        .deployment(shipId(order), order.deployment().status("Awaiting paid deployment"))).build();
                if (order.replacement() != null) current = current.toBuilder().shipyardLedger(current.shipyardLedger()
                        .replacement(order.replacement().sourceShipId(), shipId(order))).build();
                current = current.withFleets(fleets);
                if (order.refit() != null)
                    current = recordRefitMaterials(current, order, design, step.consumedSourcesKg());
                if (order.refit() == null && order.retirement() == null) {
                    var receipt = ShipyardMaterialReceipt.capture(design, step.consumedSourcesKg());
                    current = current.toBuilder().shipyardLedger(current.shipyardLedger()
                            .materialReceipt(shipId(order), receipt)).build();
                }
                String sourceBodyId = order.yardBodyId();
                if (order.refit() == null && order.retirement() == null && sourceBodyId != null && PropulsionCatalog.mainDrive(
                        design.equippedModuleIds()) != null) {
                    var commissioned = current.fleets().stream().flatMap(fleet -> fleet.ships().stream())
                            .filter(ship -> shipId(order).equals(ship.id())).findFirst().orElse(null);
                    var source = current.commercialHubs().stream()
                            .filter(hub -> sourceBodyId.equals(hub.entityId())).findFirst().orElse(null);
                    if (commissioned != null && ShipFuelPurchasePolicy.normalPriceForFullTank(current, commissioned, source))
                        current = ShipFueling.refuelUpTo(current, shipId(order), sourceBodyId,
                                Double.MAX_VALUE, sharedPurchases);
                    else current = ShipFueling.refuel(current, shipId(order), sourceBodyId,
                            Math.min(100.0, design.fuelCapacityKg()), null, sharedPurchases);
                    fleets = new ArrayList<>(current.fleets());
                }
                completed.add(order);
            } else {
                remaining.add(order.withProgress(step.workHours(), step.consumedKg(), step.consumedSourcesKg(),
                        progress.contract(), order.priority() == null ? null
                                : usedWork > 0 ? order.priority().worked() : order.priority(), escrowRemaining));
            }
        }
        List<Corporation> corporations = current.corporations().stream().map(corporation -> {
            List<String> shipIds = new ArrayList<>(corporation.ownedShipIds());
            for (ShipConstructionOrder order : completed) {
                if (order.refit() == null && order.retirement() == null && corporation.id().equals(order.ownerEntityId())) shipIds.add(shipId(order));
            }
            return shipIds.size() == corporation.ownedShipIds().size() ? corporation
                    : new Corporation(corporation.id(), corporation.name(), corporation.empireId(),
                    corporation.headquartersEntityId(), corporation.marketOrientation(),
                    corporation.liquidCapitalReserves(), corporation.ownedFacilityIds(),
                    shipIds, corporation.claimedVeinIds(), corporation.controlledSystemIds());
        }).toList();
        GameState result = current.toBuilder().shipConstructionOrders(remaining).fleets(fleets)
                .corporations(corporations).build();
        return com.spaceconquest.engine.combat.AuxiliaryConstruction.advance(
                restoreIndependentShips(result), remainingDailyCapacity, paidWorkersByFacility, sharedPurchases);
    }

    private GameState recordRefitMaterials(GameState state, ShipConstructionOrder order, ShipDesign target,
            Map<String, Double> deliveredSourcesKg) {
        ShipDesign source = state.shipDesigns().stream()
                .filter(item -> order.refit().sourceDesignId().equals(item.id())).findFirst().orElse(null);
        if (source == null || source.assembly() == null || target.assembly() == null) return state;
        var previous = state.shipyardLedger().materialReceipts().get(order.refit().shipId());
        var changes = ShipModelComparison.compare(source, target);
        var receipt = ShipyardMaterialReceipt.afterRefit(previous, source, target, changes, deliveredSourcesKg);
        return state.toBuilder().shipyardLedger(state.shipyardLedger()
                .materialReceipt(order.refit().shipId(), receipt)).build();
    }

    private GameState withIndependentFleetProxies(GameState state) {
        if (state.independentShips().isEmpty()) return state;
        List<Fleet> fleets = new ArrayList<>(state.fleets());
        state.independentShips().stream().map(IndependentShip::asFleetProxy).forEach(fleets::add);
        return state.withFleets(fleets);
    }

    private GameState restoreIndependentShips(GameState state) {
        if (state.independentShips().isEmpty()) return state;
        var updated = state.independentShips().stream().map(independent -> state.fleets().stream()
                .filter(fleet -> (IndependentShip.FLEET_PROXY_PREFIX + independent.id()).equals(fleet.id()))
                .filter(fleet -> fleet.ships().size() == 1)
                .findFirst().map(independent::withFleetProxyState).orElse(independent)).toList();
        List<Fleet> fleets = state.fleets().stream()
                .filter(fleet -> !fleet.id().startsWith(IndependentShip.FLEET_PROXY_PREFIX)).toList();
        return state.toBuilder().fleets(fleets).independentShips(updated).build();
    }

    private String workStatus(ShipConstructionOrder order, boolean complete, double usedWork, double dailyWork) {
        if (usedWork <= 0) return dailyWork <= 0 ? "Queued or missing paid workforce" : "Waiting for materials or funds";
        if (order.retirement() != null) return complete ? "Retired and recovered materials sold" : "Paid dismantling";
        if (order.refit() != null) return complete ? "Refit completed" : "Paid refit";
        return complete ? "Commissioned" : "Paid construction";
    }
    private void commission(List<Fleet> fleets, ShipConstructionOrder order, boolean orbital, ShipDesign design) {
        ShipInstance ship = new ShipInstance(shipId(order), order.designId(),
                order.ownerEntityId(), COMMISSIONED_HULL_HEALTH, CombatModuleCatalog.shieldCapacity(design), 0.0, java.util.Map.of());
        if (design.powerProfile() != null) ship = ship.withPowerState(ShipPowerState.empty());
        FleetLocation.Site yard = orbital
                ? FleetLocation.Site.docked(order.yardBodyId())
                : FleetLocation.Site.surface(order.yardBodyId());
        fleets.add(new Fleet("fleet_" + UUID.randomUUID(), "Task Force " + order.systemId(),
                order.ownerEntityId(), order.systemId(), "", 0.0, 0.0, 0.0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(yard)));
    }

    private GameState commissionIndependent(GameState state, ShipConstructionOrder order, boolean orbital, ShipDesign design) {
        ShipInstance ship = new ShipInstance(shipId(order), order.designId(), order.ownerEntityId(), COMMISSIONED_HULL_HEALTH,
                CombatModuleCatalog.shieldCapacity(design), 0.0, java.util.Map.of());
        if (design.powerProfile() != null) ship = ship.withPowerState(ShipPowerState.empty());
        var site = orbital ? FleetLocation.Site.docked(order.yardBodyId()) : FleetLocation.Site.surface(order.yardBodyId());
        var source = state.independentShips().stream().filter(item -> order.replacement().sourceShipId().equals(item.id())).findFirst().orElse(null);
        var replacement = new IndependentShip(ship, order.systemId(), source == null ? 0 : source.coordinateX(),
                source == null ? 0 : source.coordinateY(), FleetLocation.at(site), source == null ? null : source.combatTargetSubsystem(),
                source == null ? FleetFuelPolicy.automatic() : source.fuelPolicy(), IndependentShipNavigation.stationary());
        var ships = new ArrayList<>(state.independentShips()); ships.add(replacement);
        return state.toBuilder().independentShips(ships).build();
    }

    private String shipId(ShipConstructionOrder order) {
        return "ship_" + order.id();
    }
}
