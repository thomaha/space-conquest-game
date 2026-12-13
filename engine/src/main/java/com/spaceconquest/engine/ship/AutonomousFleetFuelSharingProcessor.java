package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.galaxy.CommandLinkCoverage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Coordinates autonomous fuel, repair and passenger resupply plus interstellar rescue rendezvous. */
public final class AutonomousFleetFuelSharingProcessor {
    private record RescueSupplyNeed(ShipSupplyTransfer.Source source, ShipSupplyTransfer.Destination destination,
                                    String fuelId, double maximumKg) {}
    private record PlannedRescue(RescueOrder order, FlightRecovery.Plan plan) {}
    private AutonomousFleetFuelSharingProcessor() {}

    public static GameState advance(GameState state) {
        return advance(state, List.of());
    }

    public static GameState advance(GameState state, List<Race> races) {
        if (state == null || state.fleets().isEmpty()) return state;
        var independentShips = state.independentShips();
        GameState result = independentShips.isEmpty() ? state : state.withIndependentShips(List.of());
        result = shareAtDisconnectedSites(result, races == null ? List.of() : races);
        List<String> fleetIds = state.fleets().stream().filter(fleet -> !fleet.ships().isEmpty())
                .map(Fleet::id).toList();
        for (String fleetId : fleetIds) if (needsFuelHelp(result, fleetId)) result = assist(result, fleetId);
        for (String fleetId : fleetIds) if (canResume(result, fleetId)) result = assist(result, fleetId);
        return result == state || result.fleets().equals(state.fleets()) ? state : result.withIndependentShips(independentShips);
    }

    private static GameState shareAtDisconnectedSites(GameState state, List<Race> races) {
        List<String> receivers = state.fleets().stream().filter(fleet -> locallyIdle(fleet)
                        && disconnectedAutonomous(state, fleet))
                .map(Fleet::id).sorted().toList();
        GameState result = state;
        for (String receiverId : receivers) {
            Fleet receiver = find(result, receiverId);
            if (receiver == null) continue;
            List<ShipInstance> candidates = receiver.ships().stream().sorted(java.util.Comparator.comparing(ShipInstance::id)).toList();
            for (ShipInstance ship : candidates) result = shareFuelToReserve(result, receiverId, ship.id());
        }
        result = AutonomousFleetRepairMaterialSharing.advance(result);
        return AutonomousFleetLifeSupportSharing.advance(result, races);
    }

    private static GameState shareFuelToReserve(GameState state, String receiverId, String receiverShipId) {
        GameState supplied = sharePropellantToReserve(state, receiverId, receiverShipId);
        supplied = shareElectricalFuelToReserve(supplied, receiverId, receiverShipId);
        return shareReactorFeedToReserve(supplied, receiverId, receiverShipId);
    }

    private static GameState sharePropellantToReserve(GameState state, String receiverId, String receiverShipId) {
        Fleet receiver = find(state, receiverId);
        ShipInstance receiverShip = receiver == null ? null : ship(receiver, receiverShipId);
        if (receiverShip == null || !disconnectedAutonomous(state, receiver)) return state;
        ShipDesign receiverDesign = FleetSupplySimulation.design(state, receiverShip);
        var drive = receiverDesign == null ? null : PropulsionCatalog.mainDrive(receiverDesign.equippedModuleIds());
        if (drive == null) return state;
        double targetFraction = receiver.fuelPolicy().fraction(state, receiver);
        if (receiverShip.currentFuelKg() >= receiverDesign.fuelCapacityKg() * targetFraction - 1e-6) return state;
        List<String> donors = nearbyDonors(state, receiver, receiverShipId, drive.moduleId());
        return transferToReserve(state, receiver, receiverShipId, donors, ShipSupplyTransfer.Source.TANK,
                ShipSupplyTransfer.Destination.PROPELLANT, drive.moduleId(), targetFraction);
    }

    private static GameState shareElectricalFuelToReserve(GameState state, String receiverId, String shipId) {
        Fleet receiver = find(state, receiverId);
        ShipInstance ship = receiver == null ? null : ship(receiver, shipId);
        ShipDesign design = ship == null ? null : FleetSupplySimulation.design(state, ship);
        var profile = design == null ? null : design.powerProfile();
        if (profile == null) return state;
        double fraction = receiver.fuelPolicy().fraction(state, receiver);
        GameState result = state;
        for (String fuelId : selectedElectricalFuels(result, ship(result, receiverId, shipId))) {
            Fleet liveReceiver = find(result, receiverId);
            ShipInstance liveShip = ship(liveReceiver, shipId);
            double capacity = electricalCapacity(profile, fuelId);
            if (capacity <= 0 || electricalCompartmentMass(profile, liveShip,
                    profile.fuels().get(fuelId).oxidizerId() == null) >= capacity * fraction - 1e-6) continue;
            List<String> donors = nearbyDonors(result, liveReceiver, shipId, null);
            for (ShipSupplyTransfer.Source source : List.of(ShipSupplyTransfer.Source.TANK,
                    ShipSupplyTransfer.Source.CARGO, ShipSupplyTransfer.Source.SUPPLY_TANK)) {
                result = transferToReserve(result, liveReceiver, shipId, donors, source,
                        ShipSupplyTransfer.Destination.ELECTRICAL_FUEL, fuelId, fraction);
                if (result != state && electricalCompartmentMass(profile, ship(result, receiverId, shipId),
                        profile.fuels().get(fuelId).oxidizerId() == null) >= capacity * fraction - 1e-6) break;
            }
        }
        return result;
    }

    private static GameState shareReactorFeedToReserve(GameState state, String receiverId, String shipId) {
        Fleet receiver = find(state, receiverId);
        ShipInstance ship = receiver == null ? null : ship(receiver, shipId);
        ShipDesign design = ship == null ? null : FleetSupplySimulation.design(state, ship);
        var drive = design == null ? null : PropulsionCatalog.mainDrive(design.equippedModuleIds());
        var feed = drive == null ? null : PropulsionCatalog.preferredReactorFuel(state, drive, ship, design);
        if (feed == null || feed.kgPerPropellantKg() <= 0) return state;
        double target = design.fuelCapacityKg() * feed.kgPerPropellantKg()
                * receiver.fuelPolicy().fraction(state, receiver);
        if (ShipCargoAvailability.ownerCargoKg(state, ship, feed.materialId()) >= target - 1e-6) return state;
        List<String> donors = nearbyDonors(state, receiver, shipId, null);
        GameState result = transferToReserve(state, receiver, shipId, donors, ShipSupplyTransfer.Source.CARGO,
                ShipSupplyTransfer.Destination.DRIVE_REACTOR, feed.materialId(),
                receiver.fuelPolicy().fraction(state, receiver));
        if (result == state) result = transferToReserve(state, receiver, shipId, donors,
                ShipSupplyTransfer.Source.SUPPLY_TANK, ShipSupplyTransfer.Destination.DRIVE_REACTOR,
                feed.materialId(), receiver.fuelPolicy().fraction(state, receiver));
        return result;
    }

    private static double electricalCapacity(ShipPowerProfile profile, String fuelId) {
        var fuel = profile.fuels().get(fuelId);
        if (fuel == null) return 0;
        return fuel.oxidizerId() == null ? profile.reactorTankKg() : profile.generatorTankKg();
    }

    private static List<String> nearbyDonors(GameState state, Fleet receiver, String receiverShipId,
                                             String requiredDriveId) {
        return state.fleets().stream().filter(fleet -> locallyIdle(fleet) && disconnectedAutonomous(state, fleet)
                        && fleet.ownerEntityId().equals(receiver.ownerEntityId())
                        && fleet.currentSystemId().equals(receiver.currentSystemId())
                        && fleet.location().current().equals(receiver.location().current()))
                .flatMap(fleet -> fleet.ships().stream()).filter(candidate -> !candidate.id().equals(receiverShipId))
                .filter(candidate -> requiredDriveId == null || compatibleDrive(state, candidate, requiredDriveId))
                .map(ShipInstance::id).sorted().toList();
    }

    private static GameState transferToReserve(GameState state, Fleet receiver, String receiverShipId,
                                                List<String> donors, ShipSupplyTransfer.Source source,
                                                ShipSupplyTransfer.Destination destination, String fuelId,
                                                double targetFraction) {
        if (donors.isEmpty()) return state;
        double donorReserve = state.fleets().stream().filter(fleet -> donors.stream()
                        .anyMatch(id -> fleet.ships().stream().anyMatch(candidate -> candidate.id().equals(id))))
                .mapToDouble(fleet -> fleet.fuelPolicy().fraction(state, fleet)).max().orElse(0);
        var request = new FleetFuelSharing.Request(receiver.ownerEntityId(), receiver.id(), donors,
                List.of(receiverShipId), source, destination, fuelId, targetFraction, donorReserve);
        var plan = FleetFuelSharing.preview(state, request);
        if (!plan.available() || plan.balances().stream().filter(balance -> !balance.supplier())
                .anyMatch(balance -> balance.shortfallKg() > 1e-6)) return state;
        return FleetFuelSharing.apply(state, request, plan.transfers());
    }

    private static boolean compatibleDrive(GameState state, ShipInstance ship, String driveId) {
        ShipDesign design = FleetSupplySimulation.design(state, ship);
        var drive = design == null ? null : PropulsionCatalog.mainDrive(design.equippedModuleIds());
        return drive != null && driveId.equals(drive.moduleId());
    }

    private static boolean disconnectedAutonomous(GameState state, Fleet fleet) {
        return fleet != null && CommandLinkCoverage.requiresRemoteCommandLink(state, fleet)
                && !CommandLinkCoverage.canReceiveOrders(state, fleet);
    }

    private static boolean locallyIdle(Fleet fleet) {
        return fleet != null && !fleet.ships().isEmpty() && !fleet.hasInterstellarOrder()
                && !fleet.location().inTransit() && fleet.flightMotion() == null && !fleet.isInWarp()
                && fleet.interstellarElapsedDays() == 0;
    }

    private static boolean needsFuelHelp(GameState state, String fleetId) {
        Fleet fleet = find(state, fleetId);
        return eligible(state, fleet) && !FlightRecoveryReadiness.check(state, fleet).ready();
    }

    private static boolean canResume(GameState state, String fleetId) {
        Fleet fleet = find(state, fleetId);
        return eligible(state, fleet) && FlightRecoveryReadiness.check(state, fleet).ready();
    }

    private static GameState assist(GameState state, String receiverId) {
        Fleet receiver = find(state, receiverId);
        if (!eligible(state, receiver)) return state;
        if (FlightRecoveryReadiness.check(state, receiver).ready()) return resume(state, receiver);
        List<Fleet> donors = state.fleets().stream().filter(donor -> !donor.id().equals(receiver.id())
                && eligible(state, donor) && RescueRendezvous.contact(donor, receiver)).toList();
        var eligibleDonors = new java.util.ArrayList<>(donors);
        if (eligible(state, receiver)) eligibleDonors.add(receiver);
        GameState supplied = minimumSuccessfulSupply(state, eligibleDonors, receiver);
        if (supplied != state) return resume(supplied, find(supplied, receiver.id()));
        return arrangeRendezvous(state, receiver);
    }

    private static GameState arrangeRendezvous(GameState state, Fleet receiver) {
        for (Fleet donor : state.fleets()) {
            if (donor.id().equals(receiver.id()) || !eligible(state, donor)
                    || RescueRendezvous.contact(donor, receiver)) continue;
            for (ShipInstance donorShip : donor.ships()) for (ShipInstance receiverShip : receiver.ships()) {
                PlannedRescue planned = planAutonomousRescue(state, donor, receiver, donorShip, receiverShip);
                if (planned == null) continue;
                Fleet departing = RescueRendezvous.depart(donor, receiver, planned.plan());
                GameState next = replaceFleet(state, departing);
                return RescueRendezvous.recordStatus(next, donor.id(), planned.order(),
                        RescueStatus.Phase.APPROACHING,
                        "Autonomous rescue approaching; the supply transfer will be revalidated at contact.");
            }
        }
        return state;
    }

    private static PlannedRescue planAutonomousRescue(GameState state, Fleet donor, Fleet receiver,
                                                       ShipInstance donorShip, ShipInstance receiverShip) {
        for (RescueSupplyNeed need : rescueNeeds(state, receiver, receiverShip)) {
            PlannedRescue planned = minimumViableRescue(state, donor, receiver, donorShip, receiverShip, need);
            if (planned != null) return planned;
        }
        return null;
    }

    private static List<RescueSupplyNeed> rescueNeeds(GameState state, Fleet receiver, ShipInstance ship) {
        ShipDesign design = FleetSupplySimulation.design(state, ship);
        var drive = design == null ? null : PropulsionCatalog.mainDrive(design.equippedModuleIds());
        if (drive == null) return List.of();
        var check = FlightRecoveryReadiness.check(state, receiver.withShips(List.of(ship)));
        List<RescueSupplyNeed> needs = new ArrayList<>();
        if (check.plan() == null) {
            if (PropulsionCatalog.availableReactorFuel(state, drive, ship, design) == null)
                for (var feed : PropulsionCatalog.reactorFuels(drive.moduleId(), design)) {
                    double missing = design.fuelCapacityKg() * feed.kgPerPropellantKg()
                            - ShipCargoAvailability.ownerCargoKg(state, ship, feed.materialId());
                    if (feed.kgPerPropellantKg() > 0 && missing > 0)
                        for (var source : List.of(ShipSupplyTransfer.Source.CARGO,
                                ShipSupplyTransfer.Source.SUPPLY_TANK))
                            needs.add(new RescueSupplyNeed(source, ShipSupplyTransfer.Destination.DRIVE_REACTOR,
                                    feed.materialId(), missing));
                }
            double missingPropellant = design.fuelCapacityKg() - ship.currentFuelKg();
            if (missingPropellant > 0) needs.add(new RescueSupplyNeed(ShipSupplyTransfer.Source.TANK,
                    ShipSupplyTransfer.Destination.PROPELLANT, drive.moduleId(), missingPropellant));
        } else if (!check.ready()) addElectricalNeeds(state, design, ship, needs);
        return List.copyOf(needs);
    }

    private static void addElectricalNeeds(GameState state, ShipDesign design, ShipInstance ship,
                                           List<RescueSupplyNeed> needs) {
        var profile = design.powerProfile();
        if (profile == null) return;
        for (String fuelId : selectedElectricalFuels(state, ship)) {
            var fuel = profile.fuels().get(fuelId);
            boolean reactor = fuel.oxidizerId() == null;
            double capacity = reactor ? profile.reactorTankKg() : profile.generatorTankKg();
            double missing = capacity - electricalCompartmentMass(profile, ship, reactor);
            if (missing > 0) needs.add(new RescueSupplyNeed(ShipSupplyTransfer.Source.TANK,
                    ShipSupplyTransfer.Destination.ELECTRICAL_FUEL, fuelId, missing));
        }
    }

    private static double electricalCompartmentMass(ShipPowerProfile profile, ShipInstance ship, boolean reactor) {
        var materials = ShipPowerProcessor.reserves(ship).generatorMaterialsKg();
        return materials.entrySet().stream().filter(entry -> profile.fuels().values().stream()
                .filter(fuel -> (fuel.oxidizerId() == null) == reactor)
                .anyMatch(fuel -> entry.getKey().equals(fuel.materialId()) || entry.getKey().equals(fuel.oxidizerId())))
                .mapToDouble(java.util.Map.Entry::getValue).sum();
    }

    private static PlannedRescue minimumViableRescue(GameState state, Fleet donor, Fleet receiver,
                                                      ShipInstance donorShip, ShipInstance receiverShip,
                                                      RescueSupplyNeed need) {
        if (!Double.isFinite(need.maximumKg()) || need.maximumKg() <= .001) return null;
        double low = 0, high = need.maximumKg();
        RescueOrder order = rescueOrder(receiver, donorShip, receiverShip, need, high);
        FlightRecovery.Plan plan = viableRescuePlan(state, donor, order);
        if (plan != null) return new PlannedRescue(order, plan);
        for (int attempt = 0; attempt < 14; attempt++) {
            double middle = (low + high) / 2;
            RescueOrder trial = rescueOrder(receiver, donorShip, receiverShip, need, middle);
            FlightRecovery.Plan trialPlan = viableRescuePlan(state, donor, trial);
            if (trialPlan == null) high = middle;
            else { low = middle; order = trial; plan = trialPlan; }
        }
        return plan == null || low <= .001 ? null : new PlannedRescue(order, plan);
    }

    private static RescueOrder rescueOrder(Fleet receiver, ShipInstance donor, ShipInstance target,
                                           RescueSupplyNeed need, double quantity) {
        return new RescueOrder(receiver.id(), donor.id(), target.id(), need.source(), need.destination(),
                need.fuelId(), quantity);
    }

    private static FlightRecovery.Plan viableRescuePlan(GameState state, Fleet donor, RescueOrder order) {
        FlightRecovery.Plan plan = RescueRendezvous.plan(state, donor.id(), order);
        if (plan == null) return null;
        GameState delivered = RescueRendezvous.previewDelivery(state, donor.id(), order);
        Fleet remainingDonor = find(delivered, donor.id());
        return remainingDonor != null && FlightRecoveryReadiness.check(delivered, remainingDonor).ready() ? plan : null;
    }


    private static GameState resume(GameState state, Fleet fleet) {
        var plan = FlightRecovery.plan(state, fleet);
        return plan == null || !FlightRecoveryReadiness.check(state, fleet).ready() ? state
                : replaceFleet(state, FlightRecovery.depart(fleet, plan));
    }

    private static GameState minimumSuccessfulSupply(GameState state, List<Fleet> donors, Fleet receiver) {
        GameState candidate = state;
        for (ShipInstance original : receiver.ships()) {
            Fleet liveReceiver = find(candidate, receiver.id());
            ShipInstance ship = ship(liveReceiver, original.id());
            if (recoverableShip(candidate, liveReceiver, ship)) continue;
            List<String> suppliers = compatibleSuppliers(candidate, donors, ship);
            candidate = reactorFeedMinimum(candidate, donors, liveReceiver, ship);
            liveReceiver = find(candidate, receiver.id());
            ship = ship(liveReceiver, original.id());
            GameState propellant = propellantMinimum(candidate, liveReceiver, ship, suppliers);
            if (propellant != candidate) candidate = propellant;
            liveReceiver = find(candidate, receiver.id());
            ship = ship(liveReceiver, original.id());
            if (recoverableShip(candidate, liveReceiver, ship)) continue;
            if (recoveryPlanAvailable(candidate, liveReceiver, ship))
                candidate = electricalFuelMinimum(candidate, donors, liveReceiver, ship);
            liveReceiver = find(candidate, receiver.id());
            ship = ship(liveReceiver, original.id());
            if (!recoverableShip(candidate, liveReceiver, ship))
                candidate = propellantReadinessMinimum(candidate, liveReceiver, ship, suppliers);
            liveReceiver = find(candidate, receiver.id());
            if (!recoverableShip(candidate, liveReceiver, ship(liveReceiver, original.id()))) return state;
        }
        return recoverable(candidate, receiver.id()) ? candidate : state;
    }

    private static List<String> compatibleSuppliers(GameState state, List<Fleet> donors, ShipInstance receiver) {
        ShipDesign design = FleetSupplySimulation.design(state, receiver);
        var drive = design == null ? null : PropulsionCatalog.mainDrive(design.equippedModuleIds());
        if (drive == null) return List.of();
        return donors.stream().flatMap(fleet -> fleet.ships().stream())
                .filter(ship -> !ship.id().equals(receiver.id()))
                .filter(ship -> {
                    ShipDesign supplier = FleetSupplySimulation.design(state, ship);
                    var supplierDrive = supplier == null ? null : PropulsionCatalog.mainDrive(supplier.equippedModuleIds());
                    return supplierDrive != null && supplierDrive.moduleId().equals(drive.moduleId());
                }).map(ShipInstance::id).toList();
    }

    private static GameState propellantMinimum(GameState state, Fleet receiver, ShipInstance ship, List<String> suppliers) {
        ShipDesign design = FleetSupplySimulation.design(state, ship);
        var drive = design == null ? null : PropulsionCatalog.mainDrive(design.equippedModuleIds());
        if (drive == null || suppliers.isEmpty()) return state;
        return minimumTransfer(state, suppliers, receiver, ship.id(), ShipSupplyTransfer.Source.TANK,
                ShipSupplyTransfer.Destination.PROPELLANT, drive.moduleId(),
                candidate -> recoveryPlanAvailable(candidate, find(candidate, receiver.id()), ship(candidate, receiver.id(), ship.id())));
    }

    private static GameState electricalFuelMinimum(GameState state, List<Fleet> donors, Fleet receiver, ShipInstance ship) {
        GameState candidate = state;
        List<String> suppliers = donors.stream().flatMap(fleet -> fleet.ships().stream())
                .map(ShipInstance::id).filter(id -> !id.equals(ship.id())).distinct().toList();
        for (String fuelId : selectedElectricalFuels(state, ship)) {
            Fleet liveReceiver = find(candidate, receiver.id());
            ShipInstance liveShip = ship(liveReceiver, ship.id());
            if (recoverableShip(candidate, liveReceiver, liveShip)) break;
            candidate = minimumTransfer(candidate, suppliers, liveReceiver, ship.id(),
                    ShipSupplyTransfer.Source.TANK, ShipSupplyTransfer.Destination.ELECTRICAL_FUEL,
                    fuelId, next -> recoverableShip(next, find(next, receiver.id()), ship(next, receiver.id(), ship.id())));
        }
        return candidate;
    }

    private static GameState propellantReadinessMinimum(GameState state, Fleet receiver, ShipInstance ship,
                                                        List<String> suppliers) {
        ShipDesign design = FleetSupplySimulation.design(state, ship);
        var drive = design == null ? null : PropulsionCatalog.mainDrive(design.equippedModuleIds());
        if (drive == null) return state;
        return minimumTransfer(state, suppliers, receiver, ship.id(), ShipSupplyTransfer.Source.TANK,
                ShipSupplyTransfer.Destination.PROPELLANT, drive.moduleId(),
                candidate -> recoverableShip(candidate, find(candidate, receiver.id()),
                        ship(candidate, receiver.id(), ship.id())));
    }

    private static GameState reactorFeedMinimum(GameState state, List<Fleet> donors, Fleet receiver,
                                                ShipInstance ship) {
        ShipDesign design = FleetSupplySimulation.design(state, ship);
        var drive = design == null ? null : PropulsionCatalog.mainDrive(design.equippedModuleIds());
        if (drive == null || PropulsionCatalog.reactorFuels(drive.moduleId(), design).isEmpty()
                || PropulsionCatalog.availableReactorFuel(state, drive, ship, design) != null) return state;
        List<String> suppliers = donors.stream().flatMap(fleet -> fleet.ships().stream())
                .map(ShipInstance::id).filter(id -> !id.equals(ship.id())).distinct().toList();
        var feeds = PropulsionCatalog.reactorFuels(drive.moduleId(), design).stream()
                .filter(feed -> feed.kgPerPropellantKg() > 0)
                .sorted(java.util.Comparator.comparingDouble(PropulsionCatalog.ReactorFuel::exhaustMultiplier).reversed())
                .toList();
        for (var feed : feeds) for (var source : List.of(ShipSupplyTransfer.Source.CARGO,
                ShipSupplyTransfer.Source.SUPPLY_TANK)) {
            GameState supplied = minimumTransfer(state, suppliers, receiver, ship.id(), source,
                    ShipSupplyTransfer.Destination.DRIVE_REACTOR, feed.materialId(),
                    candidate -> {
                        ShipInstance updated = ship(candidate, receiver.id(), ship.id());
                        ShipDesign updatedDesign = FleetSupplySimulation.design(candidate, updated);
                        var updatedDrive = updatedDesign == null ? null
                                : PropulsionCatalog.mainDrive(updatedDesign.equippedModuleIds());
                        return updatedDrive != null
                                && PropulsionCatalog.availableReactorFuel(candidate, updatedDrive, updated, updatedDesign) != null;
                    });
            if (supplied != state) return supplied;
        }
        return state;
    }

    private static List<String> selectedElectricalFuels(GameState state, ShipInstance ship) {
        ShipDesign design = FleetSupplySimulation.design(state, ship);
        var profile = design == null ? null : design.powerProfile();
        if (profile == null) return List.of();
        var reserves = ShipPowerProcessor.reserves(ship);
        List<String> fuelIds = new ArrayList<>();
        if (profile.chemicalKw() > 0 && profile.fuels().containsKey(reserves.chemicalMixture()))
            fuelIds.add(reserves.chemicalMixture());
        if (profile.fissionKw() > 0 && profile.fuels().containsKey(reserves.reactorFuel()))
            fuelIds.add(reserves.reactorFuel());
        return List.copyOf(fuelIds);
    }

    private static GameState minimumTransfer(GameState state, List<String> suppliers, Fleet receiver, String shipId,
                                             ShipSupplyTransfer.Source source, ShipSupplyTransfer.Destination destination,
                                             String fuelId, Predicate<GameState> success) {
        if (suppliers.isEmpty() || success.test(state)) return state;
        double low = 0, high = 1;
        GameState best = supplyAt(state, suppliers, receiver, shipId, source, destination, fuelId, high);
        if (best == state || !success.test(best)) return state;
        for (int attempt = 0; attempt < 14; attempt++) {
            double middle = (low + high) / 2;
            GameState candidate = supplyAt(state, suppliers, receiver, shipId, source, destination, fuelId, middle);
            if (candidate != state && success.test(candidate)) {
                best = candidate;
                high = middle;
            } else low = middle;
        }
        return best;
    }

    private static GameState supplyAt(GameState state, List<String> donors, Fleet receiver, String receiverShipId,
                                      ShipSupplyTransfer.Source source, ShipSupplyTransfer.Destination destination,
                                      String fuelId, double fraction) {
        var request = new FleetFuelSharing.Request(receiver.ownerEntityId(), receiver.id(),
                donors, List.of(receiverShipId), source, destination, fuelId, fraction, 0);
        var preview = FleetFuelSharing.preview(state, request);
        return FleetFuelSharing.apply(state, request, preview.transfers());
    }

    private static boolean eligible(GameState state, Fleet fleet) {
        return fleet != null && !fleet.ships().isEmpty() && RescueRendezvous.drifting(fleet)
                && CommandLinkCoverage.requiresRemoteCommandLink(state, fleet)
                && !CommandLinkCoverage.canReceiveOrders(state, fleet);
    }

    private static boolean recoverable(GameState state, String fleetId) {
        Fleet fleet = find(state, fleetId);
        return fleet != null && FlightRecoveryReadiness.check(state, fleet).ready();
    }

    private static boolean recoverableShip(GameState state, Fleet fleet, ShipInstance ship) {
        return FlightRecoveryReadiness.check(state, fleet.withShips(List.of(ship))).ready();
    }

    private static boolean recoveryPlanAvailable(GameState state, Fleet fleet, ShipInstance ship) {
        return FlightRecoveryReadiness.check(state, fleet.withShips(List.of(ship))).plan() != null;
    }

    private static ShipInstance ship(Fleet fleet, String shipId) {
        return fleet.ships().stream().filter(item -> item.id().equals(shipId)).findFirst().orElseThrow();
    }

    private static ShipInstance ship(GameState state, String fleetId, String shipId) {
        return ship(find(state, fleetId), shipId);
    }

    private static Fleet find(GameState state, String fleetId) {
        return state.fleets().stream().filter(fleet -> fleet.id().equals(fleetId)).findFirst().orElse(null);
    }

    private static GameState replaceFleet(GameState state, Fleet replacement) {
        return state.withFleets(state.fleets().stream()
                .map(fleet -> fleet.id().equals(replacement.id()) ? replacement : fleet).toList());
    }
}
