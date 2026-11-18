package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.PopulationProcessor;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.galaxy.CommandLinkCoverage;
import com.spaceconquest.engine.habitation.PassengerManifest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Shares only complete next-day life-support shortages among disconnected autonomous ships at a shared site. */
final class AutonomousFleetLifeSupportSharing {
    private record PlannedTransfer(String donorShipId, String receiverShipId, String materialId, double kg) {}
    private AutonomousFleetLifeSupportSharing() {}

    static GameState advance(GameState state, List<Race> races) {
        if (races.isEmpty()) return state;
        List<String> receivers = state.fleets().stream().filter(fleet -> eligible(state, fleet))
                .map(Fleet::id).sorted().toList();
        GameState result = state;
        for (String id : receivers) result = supplyFleet(result, id, races);
        return result;
    }

    private static GameState supplyFleet(GameState state, String fleetId, List<Race> races) {
        Fleet receiver = fleet(state, fleetId);
        if (!eligible(state, receiver)) return state;
        GameState result = state;
        for (ShipInstance original : receiver.ships().stream().sorted(java.util.Comparator.comparing(ShipInstance::id)).toList()) {
            receiver = fleet(result, fleetId);
            ShipInstance ship = ship(receiver, original.id());
            Map<String, Double> need = nextDayNeed(result, ship, races);
            if (need.isEmpty() || !ship.supplyState().orders().isEmpty()) continue;
            var shortages = new HashMap<String, Double>();
            need.forEach((id, kg) -> {
                double missing = kg - ship.storedCargoKg().getOrDefault(id, 0.0);
                if (missing > 1e-9) shortages.put(id, missing);
            });
            if (shortages.isEmpty()) continue;
            List<PlannedTransfer> plan = plan(result, receiver, ship, shortages, races);
            GameState candidate = result;
            for (var transfer : plan) {
                GameState supplied = ShipSupplyTransfer.transfer(candidate, transfer.donorShipId(), transfer.receiverShipId(),
                        ShipSupplyTransfer.Source.CARGO, ShipSupplyTransfer.Destination.CARGO_HOLD,
                        transfer.materialId(), transfer.kg());
                if (supplied == candidate) { candidate = result; break; }
                candidate = supplied;
            }
            result = candidate;
        }
        return result;
    }

    private static Map<String, Double> nextDayNeed(GameState state, ShipInstance ship, List<Race> races) {
        if (ship.passengerCount() <= 0 || ShipInstance.MODE_CRYOGENIC_STASIS.equalsIgnoreCase(ship.transitMode())) return Map.of();
        PassengerManifest manifest = state.passengerManifests().stream()
                .filter(item -> ship.id().equals(item.shipId()) && item.headcount() > 0).findFirst().orElse(null);
        Race race = manifest == null ? null : races.stream().filter(item -> item.id().equals(manifest.raceId())).findFirst().orElse(null);
        if (race == null) return Map.of();
        var needs = new HashMap<>(new PopulationProcessor()
                .calculateDailyMarketRequirements(ship.passengerCount(), race, "none", true));
        ShipDesign design = FleetSupplySimulation.design(state, ship);
        Map<String, Double> target = CabinAtmospherePolicy.targetGasKg(design, race, ship.passengerCount());
        double poweredFraction = CabinAtmospherePolicy.lifeSupportPoweredFraction(ship, design);
        if (!target.isEmpty() && poweredFraction > 1e-9) {
            var cabin = ship.supplyState().cabinAtmosphere();
            Map<String, Double> afterLeak = cabin.gasKg().isEmpty() ? Map.of()
                    : cabin.leak(CabinAtmospherePolicy.dailyLeakageKg(design, race, ship.passengerCount()))
                    .remainingAtmosphere().gasKg();
            target.forEach((gas, kg) -> {
                double deficit = Math.max(0, kg - afterLeak.getOrDefault(gas, 0.0)) / poweredFraction;
                if (deficit > 1e-9) needs.merge(gas, deficit, Double::sum);
            });
        }
        return Map.copyOf(needs);
    }

    private static List<PlannedTransfer> plan(GameState state, Fleet receiver, ShipInstance ship,
                                               Map<String, Double> shortages, List<Race> races) {
        ShipDesign design = FleetSupplySimulation.design(state, ship);
        if (design == null) return List.of();
        double plannedMass = 0;
        double freeMass = Math.max(0, design.maxCargoMassKg() - mass(ship.storedCargoKg()));
        var plans = new ArrayList<PlannedTransfer>();
        var plannedByDonor = new HashMap<String, Map<String, Double>>();
        for (var shortage : shortages.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            double remaining = shortage.getValue();
            for (Fleet donorFleet : nearby(state, receiver)) for (ShipInstance donor : donorFleet.ships().stream()
                    .sorted(java.util.Comparator.comparing(ShipInstance::id)).toList()) {
                if (donor.id().equals(ship.id()) || !canDonate(state, donor)) continue;
                double reserve = donorReserve(state, donor, races).getOrDefault(shortage.getKey(), 0.0);
                double allocated = plannedByDonor.getOrDefault(donor.id(), Map.of())
                        .getOrDefault(shortage.getKey(), 0.0);
                double available = Math.max(0, donor.storedCargoKg().getOrDefault(shortage.getKey(), 0.0) - reserve - allocated);
                double amount = Math.min(remaining, available);
                if (amount <= 1e-9) continue;
                plans.add(new PlannedTransfer(donor.id(), ship.id(), shortage.getKey(), amount));
                plannedByDonor.computeIfAbsent(donor.id(), ignored -> new HashMap<>()).merge(shortage.getKey(), amount, Double::sum);
                remaining -= amount;
                plannedMass += amount;
                if (remaining <= 1e-9) break;
            }
            if (remaining > 1e-9) return List.of();
        }
        return plannedMass <= freeMass + 1e-9 ? List.copyOf(plans) : List.of();
    }

    private static Map<String, Double> donorReserve(GameState state, ShipInstance ship, List<Race> races) {
        return nextDayNeed(state, ship, races).entrySet().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                Map.Entry::getKey, entry -> Math.min(entry.getValue(), ship.storedCargoKg().getOrDefault(entry.getKey(), 0.0))));
    }

    private static boolean canDonate(GameState state, ShipInstance ship) {
        return ship.supplyState().orders().isEmpty() && !ShipMiningProcessor.committed(state, ship.id())
                && state.shipSalvageOrders().stream().noneMatch(order -> order.shipId().equals(ship.id()))
                && state.tradeRoutes().stream().noneMatch(route -> route.assignedFreighterIds().contains(ship.id())
                && (route.isActive() || route.onboardKg() > 1e-9));
    }

    private static List<Fleet> nearby(GameState state, Fleet receiver) {
        return state.fleets().stream().filter(fleet -> eligible(state, fleet)
                && fleet.ownerEntityId().equals(receiver.ownerEntityId())
                && fleet.currentSystemId().equals(receiver.currentSystemId())
                && fleet.location().current().equals(receiver.location().current()))
                .sorted(java.util.Comparator.comparing(Fleet::id)).toList();
    }

    private static boolean eligible(GameState state, Fleet fleet) {
        return fleet != null && !fleet.ships().isEmpty() && !fleet.hasInterstellarOrder()
                && !fleet.location().inTransit() && fleet.flightMotion() == null && !fleet.isInWarp()
                && fleet.interstellarElapsedDays() == 0
                && CommandLinkCoverage.requiresRemoteCommandLink(state, fleet)
                && !CommandLinkCoverage.canReceiveOrders(state, fleet);
    }

    private static double mass(Map<String, Double> stock) { return stock.values().stream().mapToDouble(Double::doubleValue).sum(); }
    private static Fleet fleet(GameState state, String id) { return state.fleets().stream().filter(item -> item.id().equals(id)).findFirst().orElse(null); }
    private static ShipInstance ship(Fleet fleet, String id) { return fleet.ships().stream().filter(item -> item.id().equals(id)).findFirst().orElseThrow(); }
}
