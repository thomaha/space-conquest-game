package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.PowerGridState;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.LocalTravel;
import com.spaceconquest.engine.ship.ShipBatteryCharging;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipPowerForecast;
import com.spaceconquest.engine.ship.ShipPowerProcessor;
import com.spaceconquest.engine.ship.ShipPowerState;

/** Recharges a freighter from stored port power only when its next route needs it. */
final class OrbitalFreightBatteryCharging {
    record Result(GameState state, boolean waitingForCharge) {}

    private OrbitalFreightBatteryCharging() {}

    static Result prepare(GameState state, Fleet fleet, String portId, FleetLocation.Site destination) {
        return prepare(state, fleet, portId, destination, false);
    }

    static Result prepare(GameState state, Fleet fleet, String portId, FleetLocation.Site destination,
            boolean fillCapacity) {
        boolean docked = fleet.location().stationaryAt(FleetLocation.Site.docked(portId));
        boolean landed = fleet.location().stationaryAt(FleetLocation.Site.surface(portId));
        if (!docked && !landed)
            return new Result(state, false);
        LocalTravel.Plan plan = LocalTravel.plan(state, fleet, destination);
        boolean routeReady = plan != null
                && ShipPowerForecast.ready(ShipPowerForecast.departure(state, fleet, destination, plan, null));
        if (plan == null || routeReady && !fillCapacity)
            return new Result(state, false);
        ShipInstance ship = fleet.ships().getFirst();
        ShipDesign design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId()))
                .findFirst().orElse(null);
        if (design == null || design.powerProfile(ship) == null) return new Result(state, true);
        var profile = design.powerProfile(ship);
        ShipPowerState power = ShipPowerProcessor.reserves(ship);
        PowerGridState grid = state.powerGrids().stream().filter(item -> item.entityId().equals(portId))
                .findFirst().orElse(null);
        if (grid == null || grid.isDeficitBrownoutActive() || profile.chargeKw() <= 0
                || !Double.isFinite(grid.currentStoredKwh()) || grid.currentStoredKwh() <= 1e-6)
            return new Result(state, true);
        double remainingDailyInput = Math.max(0, profile.chargeKw() * 24 - power.chargedInputKwhToday());
        double gridEnergy = grid.currentStoredKwh() + Math.max(0, grid.netBalanceKw()) * 24;
        double inputLimit = Math.min(gridEnergy, remainingDailyInput);
        double low = power.batteryChargeKwh();
        double high = Math.min(profile.batteryKwh(), low
                + inputLimit * ShipPowerProcessor.CHARGING_EFFICIENCY);
        if (high <= low + 1e-6) return new Result(state, true);
        double target = fillCapacity ? high : readyAt(state, fleet, ship, destination, plan, high) ? minimumReadyCharge(
                state, fleet, ship, destination, plan, low, high) : high;
        double input = (target - low) / ShipPowerProcessor.CHARGING_EFFICIENCY;
        if (input <= 1e-6) return new Result(state, true);
        GameState charged = ShipBatteryCharging.charge(state, ship.id(), portId, input);
        return new Result(charged, charged == state);
    }

    private static double minimumReadyCharge(GameState state, Fleet fleet, ShipInstance ship,
            FleetLocation.Site destination, LocalTravel.Plan plan, double low, double high) {
        for (int attempt = 0; attempt < 18; attempt++) {
            double middle = (low + high) / 2;
            if (readyAt(state, fleet, ship, destination, plan, middle)) high = middle;
            else low = middle;
        }
        return high;
    }

    private static boolean readyAt(GameState state, Fleet fleet, ShipInstance ship,
            FleetLocation.Site destination, LocalTravel.Plan plan, double chargeKwh) {
        ShipPowerState old = ShipPowerProcessor.reserves(ship);
        ShipPowerState charged = new ShipPowerState(old.generatorMaterialsKg(), old.chemicalMixture(), old.reactorFuel(),
                chargeKwh, old.arraysDeployed(), old.arrayCondition(), old.orientationFraction(),
                old.unmetEssentialHours(), old.unmetDriveKwh(), old.unmetCargoKwh(), old.lastUnmetEssentialKwh(),
                old.chargedInputKwhToday(), old.cargoPreservation(), old.rescueStatus(), old.shedServices());
        Fleet projected = fleet.withShips(fleet.ships().stream()
                .map(item -> item.id().equals(ship.id()) ? item.withPowerState(charged) : item).toList());
        return ShipPowerForecast.ready(ShipPowerForecast.departure(state, projected, destination, plan, null));
    }
}
