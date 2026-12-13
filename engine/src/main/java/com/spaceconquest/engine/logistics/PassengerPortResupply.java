package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.habitation.PassengerTransitProcessor;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.FleetPositioning;
import com.spaceconquest.engine.ship.ShipCargoAvailability;
import com.spaceconquest.engine.ship.ShipInstance;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Buys only the passenger provisions missing for the carrier's planned leg. */
final class PassengerPortResupply {
    record Result(GameState state, boolean ready, String explanation, double acquiredKg) {}

    private PassengerPortResupply() {}

    static Result prepare(GameState state, Fleet fleet, CommercialHub port, double journeyDays) {
        if (fleet.ships().stream().noneMatch(ship -> ship.passengerCount() > 0))
            return new Result(state, true, "No passenger provisions are required.", 0);
        var site = port == null ? null : FleetPositioning.hubSite(state, port);
        boolean atPort = site != null && FleetPositioning.atHub(state, fleet, port);
        boolean orbitalPickup = site != null && site.kind() == FleetLocation.Kind.SURFACE
                && fleet.location().isAt(FleetLocation.Site.orbit(port.entityId()));
        if (!atPort && !orbitalPickup)
            return new Result(state, false, "Passenger provisions must be loaded at an accessible port.", 0);
        List<com.spaceconquest.engine.Race> races = races();
        GameState current = state;
        double acquiredTotal = 0;
        for (ShipInstance original : fleet.ships()) {
            if (original.passengerCount() <= 0) continue;
            Fleet currentFleet = find(current, fleet.id());
            ShipInstance ship = findShip(currentFleet, original.id());
            var required = PassengerTransitProcessor.requiredJourneySupplies(current, ship, races, journeyDays);
            if (required == null)
                return new Result(state, false, "Passenger manifest or life-support capacity is invalid.", 0);
            Map<String, Double> missing = missing(current, ship, required);
            double missingKg = missing.values().stream().mapToDouble(Double::doubleValue).sum();
            if (missingKg <= 1e-6) continue;
            var design = current.shipDesigns().stream().filter(item -> item.id().equals(ship.designId()))
                    .findFirst().orElse(null);
            if (!FreightCapacity.canAdd(design, ship, missingKg))
                return new Result(state, false, "Passenger provisions exceed the ship's remaining cargo capacity.", 0);
            var purchase = ConstructionMaterials.buyCompleteAtHub(current, port.id(), ship.ownerEntityId(),
                    missing, null);
            if (!purchase.covers(missing))
                return new Result(state, false, "The port lacks affordable stock for passenger provisions.", 0);
            current = purchase.state();
            current = addCargo(current, ship.id(), purchase.acquiredKg());
            acquiredTotal += purchase.totalKg();
        }
        if (orbitalPickup && acquiredTotal > 1e-6) {
            var launch = LaunchService.choose(current, port.entityId(), fleet.ownerEntityId(),
                    acquiredTotal, false, false, 0);
            if (launch == null) return new Result(state, false,
                    "Passenger provisions cannot be lifted from the surface hub.", 0);
            GameState settled = LaunchService.settle(current, fleet.ownerEntityId(), launch);
            if (settled == current) return new Result(state, false,
                    "The carrier cannot pay to lift passenger provisions into orbit.", 0);
            current = settled;
        }
        Fleet supplied = find(current, fleet.id());
        boolean ready = PassengerTransitProcessor.canSustainJourney(current, supplied, races, journeyDays);
        return ready ? new Result(current, true, "Passenger provisions are ready for the planned leg.", acquiredTotal)
                : new Result(state, false, "Available port stock cannot cover passenger provisions for the planned leg.", 0);
    }

    private static Map<String, Double> missing(GameState state, ShipInstance ship,
                                                Map<String, Double> required) {
        var result = new HashMap<String, Double>();
        required.forEach((material, amount) -> {
            double deficit = amount - ShipCargoAvailability.ownerCargoKg(state, ship, material);
            if (deficit > 1e-6) result.put(material, deficit);
        });
        return Map.copyOf(result);
    }

    private static GameState addCargo(GameState state, String shipId, Map<String, Double> addition) {
        List<Fleet> fleets = new ArrayList<>(state.fleets());
        for (int fleetIndex = 0; fleetIndex < fleets.size(); fleetIndex++) {
            Fleet fleet = fleets.get(fleetIndex);
            var ships = new ArrayList<>(fleet.ships());
            for (int shipIndex = 0; shipIndex < ships.size(); shipIndex++) {
                ShipInstance ship = ships.get(shipIndex);
                if (!ship.id().equals(shipId)) continue;
                var cargo = new HashMap<>(ship.storedCargoKg());
                addition.forEach((material, amount) -> cargo.merge(material, amount, Double::sum));
                ships.set(shipIndex, new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(),
                        ship.currentHullHealth(), ship.currentShieldHealth(), ship.currentFuelKg(), cargo,
                        ship.passengerCount(), ship.passengerRaceId(), ship.transitMode(), ship.powerState(),
                        ship.supplyState(), ship.moduleDamage()).withOreInventory(
                        ship.oreInventory().adjusted(ship.storedCargoKg(), cargo)));
                fleets.set(fleetIndex, fleet.withShips(ships));
                return state.withFleets(fleets);
            }
        }
        return state;
    }

    private static Fleet find(GameState state, String fleetId) {
        return state.fleets().stream().filter(item -> item.id().equals(fleetId)).findFirst().orElseThrow();
    }

    private static ShipInstance findShip(Fleet fleet, String shipId) {
        return fleet.ships().stream().filter(item -> item.id().equals(shipId)).findFirst().orElseThrow();
    }

    private static List<com.spaceconquest.engine.Race> races() {
        try {
            return DataModelLoader.loadRaces();
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
