package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.galaxy.CommandLinkCoverage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Shares only immediately useful repair stock between disconnected autonomous ships at a shared site. */
final class AutonomousFleetRepairMaterialSharing {
    private record PlannedTransfer(String donorShipId, String receiverShipId, String materialId, double kg) {}
    private AutonomousFleetRepairMaterialSharing() {}

    static GameState advance(GameState state) {
        GameState result = state;
        List<String> receivers = state.fleets().stream().filter(fleet -> eligible(state, fleet))
                .map(Fleet::id).sorted().toList();
        for (String fleetId : receivers) result = supplyFleet(result, fleetId);
        return result;
    }

    private static GameState supplyFleet(GameState state, String fleetId) {
        Fleet receiver = fleet(state, fleetId);
        if (!eligible(state, receiver)) return state;
        GameState result = state;
        List<String> providers = FleetRepairStatus.inspect(state, receiver).providers().stream()
                .map(FleetRepairStatus.Provider::shipId).toList();
        for (String providerId : providers) {
            receiver = fleet(result, fleetId);
            var provider = FleetRepairStatus.inspect(result, receiver).providers().stream()
                    .filter(item -> item.shipId().equals(providerId)).findFirst().orElse(null);
            if (provider == null) continue;
            if (provider.availablePoints() <= 1e-9 || provider.firstRecipeShortages().isEmpty()) continue;
            ShipInstance workshop = ship(receiver, provider.shipId());
            List<PlannedTransfer> plan = plan(result, receiver, workshop, provider.firstRecipeShortages());
            GameState candidate = result;
            for (var transfer : plan) {
                GameState supplied = ShipSupplyTransfer.transfer(candidate, transfer.donorShipId(), transfer.receiverShipId(),
                        ShipSupplyTransfer.Source.CARGO, ShipSupplyTransfer.Destination.CARGO_HOLD,
                        transfer.materialId(), transfer.kg());
                if (supplied == candidate) { candidate = result; break; }
                candidate = supplied;
            }
            result = candidate;
            receiver = fleet(result, fleetId);
        }
        return result;
    }

    private static List<PlannedTransfer> plan(GameState state, Fleet receiver, ShipInstance workshop,
                                               Map<String, Double> shortages) {
        ShipDesign receiverDesign = FleetSupplySimulation.design(state, workshop);
        if (receiverDesign == null || !workshop.supplyState().orders().isEmpty()) return List.of();
        double freeMass = Math.max(0, receiverDesign.maxCargoMassKg() - mass(workshop.storedCargoKg()));
        var plans = new ArrayList<PlannedTransfer>();
        var plannedByDonor = new HashMap<String, Map<String, Double>>();
        double plannedMass = 0;
        for (var shortage : shortages.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            double remaining = shortage.getValue();
            for (Fleet donorFleet : nearby(state, receiver)) for (ShipInstance donor : donorFleet.ships().stream()
                    .sorted(java.util.Comparator.comparing(ShipInstance::id)).toList()) {
                if (donor.id().equals(workshop.id()) || !canDonate(state, donor)) continue;
                double reserved = repairReserve(state, donorFleet, donor).getOrDefault(shortage.getKey(), 0.0);
                double alreadyPlanned = plannedByDonor.getOrDefault(donor.id(), Map.of()).getOrDefault(shortage.getKey(), 0.0);
                double available = Math.max(0, donor.storedCargoKg().getOrDefault(shortage.getKey(), 0.0) - reserved - alreadyPlanned);
                double amount = Math.min(remaining, available);
                if (amount <= 1e-9) continue;
                plans.add(new PlannedTransfer(donor.id(), workshop.id(), shortage.getKey(), amount));
                plannedByDonor.computeIfAbsent(donor.id(), ignored -> new HashMap<>()).merge(shortage.getKey(), amount, Double::sum);
                remaining -= amount; plannedMass += amount;
                if (remaining <= 1e-9) break;
            }
            if (remaining > 1e-9) return List.of();
        }
        return plannedMass <= freeMass + 1e-9 ? List.copyOf(plans) : List.of();
    }

    private static Map<String, Double> repairReserve(GameState state, Fleet fleet, ShipInstance ship) {
        return FleetRepairStatus.firstRecipeRequirementKg(state, fleet, ship).entrySet().stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey,
                        entry -> Math.min(entry.getValue(), ship.storedCargoKg().getOrDefault(entry.getKey(), 0.0))));
    }

    private static List<Fleet> nearby(GameState state, Fleet receiver) {
        return state.fleets().stream().filter(fleet -> eligible(state, fleet)
                && fleet.ownerEntityId().equals(receiver.ownerEntityId())
                && fleet.currentSystemId().equals(receiver.currentSystemId())
                && fleet.location().current().equals(receiver.location().current()))
                .sorted(java.util.Comparator.comparing(Fleet::id)).toList();
    }

    private static boolean canDonate(GameState state, ShipInstance ship) {
        return ship.supplyState().orders().isEmpty() && !ShipMiningProcessor.committed(state, ship.id())
                && state.shipSalvageOrders().stream().noneMatch(order -> order.shipId().equals(ship.id()))
                && state.tradeRoutes().stream()
                .noneMatch(route -> route.assignedFreighterIds().contains(ship.id())
                        && (route.isActive() || route.onboardKg() > 1e-9));
    }

    private static boolean eligible(GameState state, Fleet fleet) {
        return fleet != null && !fleet.ships().isEmpty() && !fleet.hasInterstellarOrder()
                && !fleet.location().inTransit() && fleet.flightMotion() == null && !fleet.isInWarp()
                && fleet.interstellarElapsedDays() == 0
                && CommandLinkCoverage.requiresRemoteCommandLink(state, fleet)
                && !CommandLinkCoverage.canReceiveOrders(state, fleet);
    }

    private static double mass(Map<String, Double> stock) { return stock.values().stream().mapToDouble(Double::doubleValue).sum(); }
    private static Fleet fleet(GameState state, String id) {
        return state.fleets().stream().filter(item -> item.id().equals(id)).findFirst().orElse(null);
    }
    private static ShipInstance ship(Fleet fleet, String id) {
        return fleet.ships().stream().filter(item -> item.id().equals(id)).findFirst().orElseThrow();
    }
}
