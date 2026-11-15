package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.galaxy.CommandLinkCoverage;
import com.spaceconquest.engine.ship.FleetFuelSharing;
import java.util.List;

/** Executes only the reviewed allocation after rebuilding it against live tick state. */
public record ShareFleetFuelCommand(FleetFuelSharing.Request request,
                                   List<FleetFuelSharing.Transfer> approvedTransfers) implements GameCommand {
    public ShareFleetFuelCommand { approvedTransfers = approvedTransfers == null ? List.of() : List.copyOf(approvedTransfers); }
    @Override public boolean validate(GameState state) {
        return allShipsReachable(state) && FleetFuelSharing.apply(state, request, approvedTransfers) != state;
    }
    @Override public GameState apply(GameState state) {
        return validate(state) ? FleetFuelSharing.apply(state, request, approvedTransfers) : state;
    }

    private boolean allShipsReachable(GameState state) {
        if (state == null || request == null) return false;
        var participants = new java.util.HashSet<String>();
        participants.addAll(request.donorShipIds());
        participants.addAll(request.receiverShipIds());
        for (String shipId : participants) {
            var fleet = state.fleets().stream().filter(candidate -> candidate.ships().stream()
                    .anyMatch(ship -> shipId.equals(ship.id()))).findFirst().orElse(null);
            if (fleet == null || !CommandLinkCoverage.canReceiveOrders(state, fleet)) return false;
        }
        return true;
    }
}
