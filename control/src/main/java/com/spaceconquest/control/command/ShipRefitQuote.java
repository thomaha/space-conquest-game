package com.spaceconquest.control.command;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.EconomicOwnership;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.ship.*;
import com.spaceconquest.engine.macrostructure.StationModule;
import java.util.*;

/** Immutable discarded quote. Inspecting never purchases, reserves a ship or changes its model. */
public record ShipRefitQuote(String shipId, String sourceDesignId, String targetDesignId, String yardId, String providerId,
        ShipModelComparison comparison, ShipModuleDamage retainedDamage, Double materialCostCredits, double serviceFeeCredits,
        double estimatedYardOperatingCredits, double workDays, double queuedDays, List<String> blockers,
        ShipDesign resolvedTargetDesign) {
    public ShipRefitQuote { blockers = List.copyOf(blockers); }
    public ShipRefitQuote(String shipId, String sourceDesignId, String targetDesignId, String yardId, String providerId,
            ShipModelComparison comparison, ShipModuleDamage retainedDamage, Double materialCostCredits,
            double serviceFeeCredits, double estimatedYardOperatingCredits, double workDays, double queuedDays,
            List<String> blockers) {
        this(shipId, sourceDesignId, targetDesignId, yardId, providerId, comparison, retainedDamage,
                materialCostCredits, serviceFeeCredits, estimatedYardOperatingCredits, workDays, queuedDays, blockers, null);
    }
    public boolean ready() { return comparison != null && !comparison.noChange() && blockers.isEmpty(); }
    public boolean canWaitForStock() {
        return comparison != null && !comparison.noChange() && !blockers.isEmpty()
                && blockers.stream().allMatch(ShipRefitQuote::stockBlocker);
    }
    public boolean financingEligible() {
        return comparison != null && !comparison.noChange() && materialCostCredits != null
                && blockers.size() == 1 && blockers.getFirst().startsWith(
                "Current funds do not cover materials, service and the estimated ongoing yard operating cost.");
    }
    public Double estimatedCostCredits() { return materialCostCredits == null ? null : materialCostCredits + serviceFeeCredits + estimatedYardOperatingCredits; }
    public static ShipRefitQuote inspect(GameState state, String owner, String shipId, String targetId) {
        return inspect(state, owner, shipId, targetId, true);
    }
    public static ShipRefitQuote inspectRequested(GameState state, String owner, String shipId, String targetId) {
        return inspect(state, owner, shipId, targetId, false);
    }
    public static ShipRefitQuote inspectAtBase(GameState state, String owner, String shipId, String targetId,
            FleetLocation.Kind kind, String baseId, boolean bestAvailable) {
        var independent = state == null ? null : state.independentShips().stream()
                .filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
        if (independent != null && kind != null && baseId != null) {
            var projectedShip = new IndependentShip(independent.ship(), independent.systemId(),
                    independent.coordinateX(), independent.coordinateY(),
                    FleetLocation.at(new FleetLocation.Site(kind, baseId, null)),
                    independent.combatTargetSubsystem(), independent.fuelPolicy(), IndependentShipNavigation.stationary());
            var projectedState = state.withIndependentShips(state.independentShips().stream()
                    .map(item -> shipId.equals(item.id()) ? projectedShip : item).toList());
            return bestAvailable ? inspect(projectedState, owner, shipId, targetId, true)
                    : inspectRequested(projectedState, owner, shipId, targetId);
        }
        var fleet = ShipMiningProcessor.fleet(state, shipId);
        if (fleet == null || kind == null || baseId == null) return blocked(shipId, targetId, "Refit ship or destination base unavailable.");
        var arrived = fleet.withLocation(FleetLocation.at(new FleetLocation.Site(kind, baseId, null)));
        var projected = state.withFleets(state.fleets().stream()
                .map(item -> item.id().equals(fleet.id()) ? arrived : item).toList());
        return bestAvailable ? inspect(projected, owner, shipId, targetId)
                : inspectRequested(projected, owner, shipId, targetId);
    }
    private static ShipRefitQuote inspect(GameState state, String owner, String shipId, String targetId, boolean allowDowngrade) {
        if (state == null || owner == null || shipId == null || targetId == null) return blocked(shipId, targetId, "Choose an owned ship and target model.");
        var fleet = ShipMiningProcessor.fleet(state, shipId);
        var home = EconomicOwnership.empireFor(state, owner);
        if (fleet == null || !owner.equals(fleet.ownerEntityId()) || home == null
                || !owner.equals(home.id()) && !EconomicOwnership.corporationsAllowed(home))
            return blocked(shipId, targetId, "Ship ownership or society does not permit this refit.");
        var ship = fleet.ships().stream().filter(item -> shipId.equals(item.id()) && owner.equals(item.ownerEntityId())).findFirst().orElse(null);
        var source = ship == null ? null : FleetSupplySimulation.design(state, ship);
        var targetBlueprint = state.shipDesigns().stream().filter(model -> targetId.equals(model.id())
                && owner.equals(model.ownerEntityId()) && !model.isRealizedEquipmentSnapshot()).findFirst().orElse(null);
        if (source == null || targetBlueprint == null || source.assembly() == null || source.hullFrame() == null)
            return blocked(shipId, targetId, "Owned source and target models need captured assemblies and hulls.");
        var selection = ShipRefitEquipmentSelection.select(state, fleet, owner, shipId, source, targetBlueprint, allowDowngrade);
        if (selection == null) return blocked(shipId, targetId, "The target loadout is not buildable with researched equipment.");
        var target = selection.design();
        var changes = selection.comparison(); var mapped = ship.moduleDamage().remap(source, target, changes.retainedIdentities());
        var reasons = new ArrayList<String>(); String yard = fleet.location().current().entityId();
        if (fleet.ships().stream().anyMatch(member -> state.shipSalvageOrders().stream()
                .anyMatch(order -> order.shipId().equals(member.id()))))
            reasons.add("Cancel the fleet's automatic salvage order before refitting a ship in it.");
        if (ship.currentHullHealth() <= 0) reasons.add("Destroyed ships cannot be refitted.");
        if (ShipRefitPlan.reserved(state, shipId)) reasons.add("This ship already has a refit order.");
        if (fleet.guardOrder() != null || fleet.escortOrder() != null || fleet.interceptOrder() != null)
            reasons.add("Release the fleet's guard, escort, interception or repair mission before refitting.");
        if (ShipMiningProcessor.committed(state, shipId)) reasons.add("Cancel mining before refitting this ship.");
        if (!home.controlledSystemIds().contains(fleet.currentSystemId())) reasons.add("The ship is outside controlled territory.");
        if (!FleetReturnTravel.available(fleet) || fleet.isInWarp() || fleet.location().inTransit()) reasons.add("Finish current travel before refitting.");
        if (fleet.location().current().kind() != FleetLocation.Kind.DOCKED && fleet.location().current().kind() != FleetLocation.Kind.SURFACE) reasons.add("Dock or land at an accessible shipyard first.");
        if (fleet.location().current().kind() == FleetLocation.Kind.DOCKED && state.orbitalStations().stream()
                .filter(station -> yard.equals(station.id())).noneMatch(StationDockingCapacity::hasDockingService))
            reasons.add("Station has no operational docking or hangar service.");
        if (fleet.location().current().kind() == FleetLocation.Kind.DOCKED
                && !StationDockingCapacity.shipHasStationBerth(state, fleet, shipId, yard))
            reasons.add("The ship does not have an assigned station berth.");
        if (state.shipyardLedger().deployments().containsKey(shipId)) reasons.add("Finish the pending commissioning deployment before refitting.");
        if (!ship.supplyState().orders().isEmpty() || state.tradeRoutes().stream().anyMatch(route -> route.carrierCommitted() && route.assignedFreighterIds().contains(shipId))) reasons.add("Release the ship's committed supply or trade service before refitting.");
        if (!researched(state, owner, target, home)) reasons.add("Target model requires unavailable research or engineering capability.");
        reasons.addAll(com.spaceconquest.engine.ship.ShipRefitStores.blockers(state, ship, source, target, changes, mapped));
        if (changes.noChange()) return new ShipRefitQuote(shipId, source.id(), targetId, yard, "", changes, mapped, 0.0, 0, 0, 0, 0,
                List.of("No equipment or structural refit is required."), target);
        String provider = provider(state, owner, fleet.currentSystemId(), yard, target);
        if (provider == null) return new ShipRefitQuote(shipId, source.id(), targetId, yard, "", changes, mapped, null, 0, 0,
                Double.POSITIVE_INFINITY, 0, append(reasons, "No operational accessible yard at this site supports the target complexity."), target);
        var capacity = ShipyardWorkCapacity.forYard(state, provider, fleet.currentSystemId(), yard);
        double days = capacity.workPerDay() > 0 ? changes.total().workHours() / capacity.workPerDay() : Double.POSITIVE_INFINITY;
        double pending = state.shipConstructionOrders().stream().filter(order -> fleet.currentSystemId().equals(order.systemId()) && yard.equals(order.yardBodyId()))
                .mapToDouble(order -> Math.max(0, order.requiredWorkHours() - order.accumulatedWorkHours())).sum();
        double queue = capacity.workPerDay() > 0 ? pending / capacity.workPerDay() : Double.POSITIVE_INFINITY;
        if (!capacity.operational() || capacity.workPerDay() <= 0) reasons.add("Yard work is unavailable because of staffing, power or operating state.");
        if (!provider.equals(owner) && days + queue > ShipyardAccessPolicy.current().maximumQueuedWorkDays()) reasons.add("The service yard's admitted queue would be exceeded.");
        var contract = provider.equals(owner) ? null : new ShipyardContract(provider, ShipyardAccessPolicy.current().feeCreditsPerWorkUnit(), 0);
        double fee = contract == null ? 0 : changes.total().workHours() * contract.feeCreditsPerWorkUnit();
        var held = ShipyardPayments.pay(state, owner, contract, changes.total().workHours()); Double materialCost = null;
        ConstructionMaterials.Purchase materialPurchase = null;
        if (held == null) reasons.add("The quoted service fee is not funded.");
        else {
            materialPurchase = materialPreview(held, fleet, owner, shipId, changes.total().materialsKg());
            if (materialPurchase.covers(changes.total().materialsKg()))
                materialCost = EconomicOwnership.cash(held, owner) - EconomicOwnership.cash(materialPurchase.state(), owner);
        }
        double operations = provider.equals(owner) && Double.isFinite(days) ? Math.ceil(days) * operatingCost(state, provider, yard) : 0;
        if (materialCost != null && EconomicOwnership.cash(state, owner) < materialCost + fee + operations && !"Hive Mind".equalsIgnoreCase(home.societyStructure()))
            reasons.add("Current funds do not cover materials, service and the estimated ongoing yard operating cost.");
        if (materialPurchase != null && !materialPurchase.covers(changes.total().materialsKg()))
            reasons.add("The selected equipment and structural bill is not available at this dock; stock it here or move the ship to a supplied dock.");
        return new ShipRefitQuote(shipId, source.id(), targetId, yard, provider, changes, mapped, materialCost, fee, operations, days, queue, reasons, target);
    }
    private static boolean stockBlocker(String reason) {
        return reason.startsWith("The selected equipment and structural bill is not available at this dock;");
    }
    private static boolean researched(GameState state, String owner, ShipDesign target, Empire home) {
        var modules = target.equippedModuleIds(); var known = home.unlockedTechIds();
        return HullTechnology.canBuild(state, owner, target.hullFrame()) && CombatModuleCatalog.researched(modules, known)
                && ShipApplicationProduction.moduleRequirementsMet(state, owner, modules)
                && (target.hullFrame() == null || target.hullFrame().applicationId().isBlank()
                || ShipApplicationProduction.requirementsMet(state, owner, target.hullFrame().applicationId()))
                && PropulsionCatalog.researched(modules, known)
                && ShipComponentCatalog.powerResearched(modules, known) && SensorModuleCatalog.researched(modules, known)
                && ChemicalFreighterCatalog.researched(modules, known) && ShipRepairModuleCatalog.researched(modules, known) && ShipMiningModuleCatalog.researched(modules, known);
    }
    /** Discarded forecast excludes cargo whose carrier is reserved for another service. */
    static ConstructionMaterials.Purchase materialPreview(GameState state, Fleet fleet, String owner, String shipId, Map<String, Double> bill) {
        var reserved = new HashSet<>(state.shipyardLedger().deployments().keySet());
        reserved.add(shipId);
        state.shipConstructionOrders().stream().filter(order -> order.refit() != null).forEach(order -> reserved.add(order.refit().shipId()));
        state.tradeRoutes().stream().filter(route -> route.carrierCommitted()).forEach(route -> reserved.addAll(route.assignedFreighterIds()));
        state.fleets().stream().flatMap(item -> item.ships().stream()).filter(ship -> !ship.supplyState().orders().isEmpty()).forEach(ship -> reserved.add(ship.id()));
        var preview = state.withFleets(state.fleets().stream().map(item -> item.withShips(item.ships().stream().filter(ship -> !reserved.contains(ship.id())).toList())).toList());
        return fleet.location().current().kind() == FleetLocation.Kind.DOCKED
                ? ConstructionMaterials.buyOrbitalUpTo(preview, fleet.currentSystemId(), fleet.location().current().entityId(), owner, bill, Double.MAX_VALUE)
                : ConstructionMaterials.buyUpTo(preview, fleet.location().current().entityId(), owner, bill);
    }
    public static String provider(GameState state, String owner, String system, String yard, ShipDesign target) {
        var candidates = new TreeSet<String>();
        state.orbitalStations().stream().filter(station -> yard.equals(station.id()) && system.equals(station.systemId())
                && station.isOperational() && StationDockingCapacity.hasDockingService(station) && station.modules().stream().anyMatch(module ->
                ShipyardTechnology.shipRefitWorkPerDay(module) > 0
                        || ShipyardTechnology.yard(module.type()) != null
                        && ShipyardTechnology.yard(module.type()).buildsShips()))
                .forEach(station -> candidates.add(station.ownerEntityId()));
        state.industrialFacilities().stream().filter(facility -> yard.equals(facility.planetId()) && facility.tier() > 0
                && com.spaceconquest.engine.ship.ShipyardTechnology.isSurface(facility.applicationId())).forEach(facility -> candidates.add(facility.ownerEntityId()));
        boolean hangar = ShipyardTechnology.hasShipRefitHangar(state, system, yard);
        return candidates.stream().filter(provider -> ShipyardAccess.permitted(state, owner, provider, system)
                && (hangar || ShipManufacturingCapacity.forYard(state, provider, system, yard)
                >= ShipManufacturingCapacity.requiredComplexity(target)))
                .sorted(Comparator.comparingInt(provider -> provider.equals(owner) ? 0 : 1)).findFirst().orElse(null);
    }
    static double operatingCost(GameState state, String provider, String yard) {
        var station = state.orbitalStations().stream().filter(item -> yard.equals(item.id())).findFirst().orElse(null);
        if (station != null) return station.modules().stream().filter(ShipyardWorkCapacity::isYardWorkforceModule).mapToDouble(StationModule::dailyWageCostsCredits).sum();
        var facilities = state.industrialFacilities().stream().filter(item -> yard.equals(item.planetId()) && provider.equals(item.ownerEntityId())
                && com.spaceconquest.engine.ship.ShipyardTechnology.isSurface(item.applicationId())).map(IndustrialFacility::id).toList();
        return state.industryAccounts().stream().filter(account -> facilities.contains(account.facilityId()))
                .mapToDouble(account -> account.wageCostsCredits() + account.powerCostsCredits() + account.maintenanceCostsCredits()).sum();
    }
    private static List<String> append(List<String> reasons, String value) { var copy = new ArrayList<>(reasons); copy.add(value); return List.copyOf(copy); }
    private static ShipRefitQuote blocked(String ship, String target, String reason) {
        return new ShipRefitQuote(ship, "", target, "", "", null, ShipModuleDamage.empty(), null, 0, 0,
                Double.POSITIVE_INFINITY, 0, List.of(reason), null);
    }
}
