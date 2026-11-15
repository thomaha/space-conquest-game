package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.ShipPowerProcessor;
import com.spaceconquest.engine.ship.ShipPowerResupply;
import com.spaceconquest.engine.ship.ShipPowerState;
import com.spaceconquest.engine.ship.ShipSolarEnvironment;
import com.spaceconquest.engine.ship.ShipMiningProcessor;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.ShipInstance;

/** Stages array changes without stopping a spacecraft; atmospheric maneuvers cannot deploy arrays. */
public record SetShipSolarArraysCommand(String shipId, boolean deployed) implements GameCommand {
    @Override public boolean validate(GameState state) {
        Fleet fleet = state == null ? null : ShipMiningProcessor.fleet(state, shipId);
        ShipInstance ship = fleet == null ? null : fleet.ships().stream()
                .filter(item -> item.id().equals(shipId)).findFirst().orElse(null);
        return ship != null && com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(state, fleet)
                && (!deployed || !fleet.location().inTransit()
                || !ShipSolarEnvironment.atmosphericTravel(state, fleet, fleet.location().destination()))
                && state.shipDesigns().stream().anyMatch(design -> design.id().equals(ship.designId())
                && design.powerProfile() != null && design.powerProfile().solarKw() > 0);
    }
    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var fleet = ShipMiningProcessor.fleet(state, shipId);
        var ship = fleet.ships().stream().filter(item -> item.id().equals(shipId)).findFirst().orElseThrow();
        var power = ShipPowerProcessor.reserves(ship);
        return ShipPowerResupply.replace(state, ship.withPowerState(new ShipPowerState(power.generatorMaterialsKg(),
                power.chemicalMixture(), power.reactorFuel(), power.batteryChargeKwh(), deployed, power.arrayCondition(),
                power.orientationFraction(), power.unmetEssentialHours(), power.unmetDriveKwh(), power.unmetCargoKwh(),
                power.lastUnmetEssentialKwh(), power.chargedInputKwhToday(), power.cargoPreservation(), power.rescueStatus(), power.shedServices())));
    }
}
