package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.logistics.TradeRoute;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/** Pure fleet membership changes. Ship state and paid travel commitments remain intact. */
public final class FleetOrganization {
    private FleetOrganization() {}

    public static String transferProblem(GameState state, String owner, String sourceId, String targetId, List<String> ids) {
        String problem = selectionProblem(state, owner, sourceId, ids);
        if (problem != null) return problem;
        if (Objects.equals(sourceId, targetId)) return "Choose a different destination fleet.";
        Fleet source = find(state, sourceId), target = find(state, targetId);
        problem = fleetProblem(state, owner, target);
        if (problem != null) return problem;
        if (rescueCommitted(state, targetId)) return "Finish or interrupt the active rescue before changing its fleet membership.";
        if (!together(source, target)) return "Fleets must share a site, the same journey or velocity-matched coasting contact.";
        boolean selectedHasWork = source.ships().stream().filter(ship -> ids.contains(ship.id()))
                .anyMatch(ship -> hasAutomatedWork(state, ship.id()));
        boolean targetHasWork = hasFleetWork(state, target);
        if (selectedHasWork && targetHasWork)
            return "Cancel one fleet's conflicting automated work before combining them.";
        var joined = new ArrayList<>(target.ships());
        source.ships().stream().filter(ship -> ids.contains(ship.id())).forEach(joined::add);
        return routeProblem(state, joined);
    }

    public static String splitProblem(GameState state, String owner, String sourceId, List<String> ids, String newId, String name) {
        String problem = selectionProblem(state, owner, sourceId, ids);
        if (problem != null) return problem;
        if (!validName(name)) return "Enter a fleet name of 1 to 100 characters.";
        if (newId == null || newId.isBlank() || find(state, newId) != null) return "The new fleet ID must be unique.";
        if (ids.size() >= find(state, sourceId).ships().size()) return "Leave at least one ship in the original fleet; a single ship already travels alone.";
        return null;
    }

    public static GameState transfer(GameState state, String owner, String sourceId, String targetId, List<String> ids) {
        if (transferProblem(state, owner, sourceId, targetId, ids) != null) return state;
        Fleet source = find(state, sourceId), target = find(state, targetId);
        var moved = source.ships().stream().filter(ship -> ids.contains(ship.id())).toList();
        var remaining = source.ships().stream().filter(ship -> !ids.contains(ship.id())).toList();
        var joined = new ArrayList<>(target.ships());
        joined.addAll(moved);
        Map<String, Double> budget = new HashMap<>(target.interstellarFuelBudgetKg());
        moved.forEach(ship -> {
            if (source.interstellarFuelBudgetKg().containsKey(ship.id()))
                budget.put(ship.id(), source.interstellarFuelBudgetKg().get(ship.id()));
        });
        Map<String, JourneyPropulsion> propulsion = new HashMap<>(target.journeyPropulsion());
        moved.forEach(ship -> { if (source.journeyPropulsion().containsKey(ship.id())) propulsion.put(ship.id(), source.journeyPropulsion().get(ship.id())); });
        var fleets = new ArrayList<Fleet>();
        for (Fleet fleet : state.fleets()) {
            if (fleet.id().equals(sourceId)) {
                if (!remaining.isEmpty()) fleets.add(copy(source, source.id(), source.name(), remaining, source.interstellarFuelBudgetKg()));
            } else if (fleet.id().equals(targetId)) {
                var location = target.location();
                if (location.localFlight() != null) location = location.withFlight(location.localFlight().join(source.location().localFlight()));
                if (location.orbitalFlight() != null) location = location.withOrbitalFlight(location.orbitalFlight().join(source.location().orbitalFlight()));
                fleets.add(copy(target.withFuelPolicy(target.fuelPolicy().protectBoth(source.fuelPolicy())).withJourneyPropulsion(propulsion).withShips(joined).withLocation(location), target.id(), target.name(), joined, budget));
            }
            else fleets.add(fleet);
        }
        return state.withFleets(fleets);
    }

    public static GameState split(GameState state, String owner, String sourceId, List<String> ids, String newId, String name) {
        if (splitProblem(state, owner, sourceId, ids, newId, name) != null) return state;
        Fleet source = find(state, sourceId);
        var fleets = new ArrayList<>(state.fleets());
        fleets.set(fleets.indexOf(source), copy(source, source.id(), source.name(), source.ships().stream()
                .filter(ship -> !ids.contains(ship.id())).toList(), source.interstellarFuelBudgetKg()));
        fleets.add(copy(source, newId, name.strip(), source.ships().stream().filter(ship -> ids.contains(ship.id())).toList(),
                source.interstellarFuelBudgetKg()));
        return state.withFleets(fleets);
    }

    public static String detachIndependentProblem(GameState state, String owner, String sourceId, List<String> ids) {
        String problem = selectionProblem(state, owner, sourceId, ids);
        if (problem != null) return problem;
        Fleet source = find(state, sourceId);
        if (!idle(source) || source.guardOrder() != null || source.escortOrder() != null || source.interceptOrder() != null)
            return "Ships can detach only when the fleet is stationary and has no active fleet orders.";
        if (state.tradeRoutes().stream().filter(route -> route.isActive())
                .anyMatch(route -> route.assignedFreighterIds().stream().anyMatch(ids::contains)))
            return "Cancel the selected ships' active trade routes before detaching them.";
        if (ids.stream().anyMatch(state.shipMiningState().orders()::containsKey))
            return "Cancel the selected ships' active mining orders before detaching them.";
        if (state.auxiliaryForces().wings().stream().anyMatch(wing -> ids.contains(wing.carrierShipId())))
            return "Transfer or dismantle the selected ships' carrier wings before detaching them.";
        if (source.ships().stream().filter(ship -> ids.contains(ship.id())).anyMatch(ship -> ship.passengerCount() > 0))
            return "Disembark passengers before detaching their ship.";
        if (state.independentShips().stream().anyMatch(ship -> ids.contains(ship.id())))
            return "A selected ship is already operating independently.";
        return null;
    }

    public static GameState detachIndependent(GameState state, String owner, String sourceId, List<String> ids) {
        if (detachIndependentProblem(state, owner, sourceId, ids) != null) return state;
        Fleet source = find(state, sourceId);
        var updatedFleets = new ArrayList<Fleet>();
        for (Fleet fleet : state.fleets()) {
            if (!fleet.id().equals(sourceId)) updatedFleets.add(fleet);
            else {
                var remaining = fleet.ships().stream().filter(ship -> !ids.contains(ship.id())).toList();
                if (!remaining.isEmpty()) updatedFleets.add(copy(fleet, fleet.id(), fleet.name(), remaining, fleet.interstellarFuelBudgetKg()));
            }
        }
        var independent = new ArrayList<>(state.independentShips());
        source.ships().stream().filter(ship -> ids.contains(ship.id())).forEach(ship -> independent.add(
                new IndependentShip(ship, source.currentSystemId(), source.coordinateX(), source.coordinateY(),
                        source.location(), source.combatTargetSubsystem(), source.fuelPolicy())));
        return state.toBuilder().fleets(updatedFleets).independentShips(independent).build();
    }

    public static String attachIndependentProblem(GameState state, String owner, String shipId, String targetId) {
        if (state == null || owner == null || shipId == null || targetId == null)
            return "Choose a ship and destination fleet.";
        var ship = state.independentShips().stream().filter(item -> item.id().equals(shipId)).findFirst().orElse(null);
        Fleet target = find(state, targetId);
        String problem = fleetProblem(state, owner, target);
        if (problem != null) return problem;
        if (ship == null || !owner.equals(ship.ownerEntityId())) return "Choose an independent ship owned by you.";
        if (!idle(target) || target.guardOrder() != null || target.escortOrder() != null || target.interceptOrder() != null)
            return "Choose a stationary fleet without active fleet orders.";
        if (!Objects.equals(ship.systemId(), target.currentSystemId())
                || !ship.location().current().equals(target.location().current())
                || ship.location().inTransit() || !Objects.equals(ship.coordinateX(), target.coordinateX())
                || !Objects.equals(ship.coordinateY(), target.coordinateY()))
            return "The ship and destination fleet must share the same stationary site.";
        return routeProblem(state, java.util.stream.Stream.concat(target.ships().stream(), java.util.stream.Stream.of(ship.ship())).toList());
    }

    public static GameState attachIndependent(GameState state, String owner, String shipId, String targetId) {
        if (attachIndependentProblem(state, owner, shipId, targetId) != null) return state;
        var independent = state.independentShips().stream().filter(item -> item.id().equals(shipId)).findFirst().orElseThrow();
        List<Fleet> fleets = state.fleets().stream().map(fleet -> {
            if (!fleet.id().equals(targetId)) return fleet;
            var ships = new ArrayList<>(fleet.ships());
            ships.add(independent.ship());
            return fleet.withShips(ships);
        }).toList();
        return state.toBuilder().fleets(fleets).independentShips(state.independentShips().stream()
                .filter(item -> !item.id().equals(shipId)).toList()).build();
    }

    public static String renameProblem(GameState state, String owner, String fleetId, String name) {
        String problem = fleetProblem(state, owner, state == null ? null : find(state, fleetId));
        return problem != null ? problem : validName(name) ? null : "Enter a fleet name of 1 to 100 characters.";
    }
    public static GameState rename(GameState state, String owner, String fleetId, String name) {
        if (renameProblem(state, owner, fleetId, name) != null) return state;
        return state.withFleets(state.fleets().stream().map(fleet -> fleet.id().equals(fleetId)
                ? copy(fleet, fleet.id(), name.strip(), fleet.ships(), fleet.interstellarFuelBudgetKg()) : fleet).toList());
    }

    private static String selectionProblem(GameState state, String owner, String sourceId, List<String> ids) {
        String problem = fleetProblem(state, owner, state == null ? null : find(state, sourceId));
        if (problem != null) return problem;
        if (rescueCommitted(state, sourceId)) return "Finish or interrupt the active rescue before changing its fleet membership.";
        if (ids == null || ids.isEmpty() || ids.stream().anyMatch(Objects::isNull) || new HashSet<>(ids).size() != ids.size())
            return "Select distinct ships from the source fleet.";
        Fleet source = find(state, sourceId);
        if (ids.stream().anyMatch(id -> source.ships().stream().noneMatch(ship -> ship.id().equals(id))))
            return "A selected ship is no longer in the source fleet.";
        return null;
    }

    private static String fleetProblem(GameState state, String owner, Fleet fleet) {
        if (state == null || owner == null || fleet == null || !owner.equals(fleet.ownerEntityId()) || fleet.ships().isEmpty())
            return "Choose a nonempty fleet owned by you.";
        if (ShipRefitPlan.reserved(state, fleet)) return "Finish the ship refit before changing this fleet.";
        if (state.fleets().stream().filter(item -> item.id().equals(fleet.id())).count() != 1
                || fleet.ships().stream().anyMatch(ship -> !owner.equals(ship.ownerEntityId())
                || state.fleets().stream().flatMap(item -> item.ships().stream()).filter(item -> item.id().equals(ship.id())).count() != 1))
            return "Fleet ownership or ship membership is inconsistent.";
        return null;
    }

    private static String routeProblem(GameState state, List<ShipInstance> ships) {
        Set<String> ids = new HashSet<>();
        ships.forEach(ship -> ids.add(ship.id()));
        long routes = state.tradeRoutes().stream().filter(route -> route.isActive())
                .filter(route -> route.assignedFreighterIds().stream().anyMatch(ids::contains)).count();
        return routes > 1 ? "Cancel one of the active trade routes before combining their carriers into one fleet." : null;
    }

    private static boolean rescueCommitted(GameState state, String fleetId) {
        return state.fleets().stream().anyMatch(fleet -> fleet.flightMotion() != null && fleet.flightMotion().trajectory() != null
                && fleet.flightMotion().trajectory().rescueOrder() != null
                && (fleet.id().equals(fleetId) || fleet.flightMotion().trajectory().rescueOrder().targetFleetId().equals(fleetId)));
    }

    private static boolean hasAutomatedWork(GameState state, String shipId) {
        return ShipMiningProcessor.committed(state, shipId) || state.shipSalvageOrders().stream()
                .anyMatch(order -> order.shipId().equals(shipId))
                || state.tradeRoutes().stream().filter(TradeRoute::carrierCommitted)
                .flatMap(route -> route.assignedFreighterIds().stream()).anyMatch(shipId::equals)
                || ShipReplacementPlan.committed(state, shipId)
                || state.shipyardLedger().deployments().containsKey(shipId)
                || hasSupplyCommitment(state, shipId);
    }

    private static boolean hasFleetWork(GameState state, Fleet fleet) {
        return fleet.guardOrder() != null || fleet.escortOrder() != null || fleet.interceptOrder() != null
                || ShipRefitPlan.reserved(state, fleet)
                || fleet.ships().stream().anyMatch(ship -> hasAutomatedWork(state, ship.id()));
    }

    private static boolean hasSupplyCommitment(GameState state, String shipId) {
        return Stream.concat(state.fleets().stream().flatMap(fleet -> fleet.ships().stream()),
                        state.independentShips().stream().map(IndependentShip::ship))
                .filter(ship -> ship.id().equals(shipId))
                .anyMatch(ship -> !ship.supplyState().orders().isEmpty());
    }

    /** Membership may change in flight only when the two fleets have the exact same itinerary and progress. */
    public static boolean together(Fleet source, Fleet target) {
        if (!Objects.equals(source.ownerEntityId(), target.ownerEntityId())
                || !Objects.equals(source.currentSystemId(), target.currentSystemId())) return false;
        if (RescueRendezvous.contact(source, target)) return true;
        if (idle(source) && idle(target)) return source.location().current().equals(target.location().current());
        return Objects.equals(source.targetSystemId(), target.targetSystemId()) && source.location().together(target.location())
                && source.interstellarMode().equals(target.interstellarMode()) && source.isInWarp() == target.isInWarp()
                && source.transitProgress() == target.transitProgress() && Objects.equals(source.flightMotion(), target.flightMotion())
                && source.interstellarDistanceMeters() == target.interstellarDistanceMeters()
                && source.interstellarAccelerationMps2() == target.interstellarAccelerationMps2()
                && source.interstellarPeakSpeedMps() == target.interstellarPeakSpeedMps()
                && source.interstellarElapsedDays() == target.interstellarElapsedDays()
                && source.interstellarTravelDays() == target.interstellarTravelDays()
                && source.coordinateX() == target.coordinateX() && source.coordinateY() == target.coordinateY();
    }
    private static boolean idle(Fleet fleet) {
        return !fleet.hasInterstellarOrder() && !fleet.isInWarp() && !fleet.location().inTransit()
                && fleet.flightMotion() == null && fleet.transitProgress() == 0 && fleet.interstellarMode().isBlank();
    }
    private static boolean validName(String name) { return name != null && !name.isBlank() && name.strip().length() <= 100; }
    public static Fleet find(GameState state, String id) {
        return state.fleets().stream().filter(fleet -> Objects.equals(fleet.id(), id)).findFirst().orElse(null);
    }
    private static Fleet copy(Fleet fleet, String id, String name, List<ShipInstance> ships, Map<String, Double> budget) {
        Map<String, Double> retained = new HashMap<>();
        Map<String, JourneyPropulsion> propulsion = new HashMap<>();
        ships.forEach(ship -> { if (fleet.journeyPropulsion().containsKey(ship.id())) propulsion.put(ship.id(), fleet.journeyPropulsion().get(ship.id())); });
        ships.forEach(ship -> { if (budget.containsKey(ship.id())) retained.put(ship.id(), budget.get(ship.id())); });
        return new Fleet(id, name, fleet.ownerEntityId(), fleet.currentSystemId(), fleet.targetSystemId(),
                fleet.coordinateX(), fleet.coordinateY(), fleet.transitProgress(), fleet.isInWarp(), fleet.fleetStance(), ships,
                fleet.location(), fleet.interstellarMode(), fleet.interstellarTravelDays(), fleet.interstellarDistanceMeters(),
                fleet.interstellarAccelerationMps2(), fleet.interstellarElapsedDays(), fleet.interstellarPeakSpeedMps(), retained, fleet.flightMotion(), propulsion, fleet.fuelPolicy())
                .withShieldPolicy(fleet.shieldPolicy()).withEscortOrder(id.equals(fleet.id()) ? fleet.escortOrder() : null)
                .withInterceptOrder(fleet.interceptOrder() != null && fleet.interceptOrder().protection() != null ? fleet.interceptOrder() : null)
                .withCombatTargetSubsystem(fleet.combatTargetSubsystem());
    }
}
