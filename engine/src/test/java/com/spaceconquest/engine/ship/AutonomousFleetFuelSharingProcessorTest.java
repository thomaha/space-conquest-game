package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.GameClock;
import com.spaceconquest.engine.SaveGameManager;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.SpaceConquestEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class AutonomousFleetFuelSharingProcessorTest {
    @TempDir Path directory;
    private static final double DISTANCE = 500_000_000;
    private static final double VELOCITY = 10;
    private static final double FUEL_CAPACITY = 1_000;
    private final ShipPowerProfile power = new ShipPowerProfile(0, 100, 0, 0, 0, 0, 15_000, 0,
            2, 20, 0, .65, Map.of("rp1", new ShipPowerProfile.Fuel("rp1_kerosene", "liquid_oxygen", .28, 1.008)));
    private final ShipDesign design = new ShipDesign("design", "Autonomous rocket", "owner", ShipRole.EXPLORER,
            "steel", List.of("mod_chemical_rocket", "mod_uncrewed_control_module"), "steel", 0,
            1_000, 0, FUEL_CAPACITY, 100, 1, 0, 2_000, false, false,
            new ShipManufacturingProfile(1, 1, 1), power);

    @Test void sharesOnlyEnoughFuelToResumeTheInterruptedDestinationAndProtectsTheDonor() {
        GameState initial = state(800, 0);
        Fleet receiver = find(initial, "receiver");
        Fleet donor = find(initial, "donor");
        assertTrue(com.spaceconquest.engine.galaxy.CommandLinkCoverage.requiresRemoteCommandLink(initial, receiver));
        assertFalse(com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(initial, receiver));
        assertTrue(RescueRendezvous.contact(donor, receiver));
        assertTrue(FlightRecoveryReadiness.check(initial, donor).ready(),
                FlightRecoveryReadiness.check(initial, donor).blockers().toString());
        assertFalse(FlightRecoveryReadiness.check(initial, receiver).ready());
        var request = new FleetFuelSharing.Request("owner", receiver.id(), List.of("donor-ship"),
                List.of("receiver-ship"), ShipSupplyTransfer.Source.TANK, ShipSupplyTransfer.Destination.PROPELLANT,
                "mod_chemical_rocket", 1, .2);
        var allocation = FleetFuelSharing.preview(initial, request);
        assertTrue(allocation.available(), allocation.explanations().toString());
        var fullySupplied = FleetFuelSharing.apply(initial, request, allocation.transfers());
        assertTrue(FlightRecoveryReadiness.check(fullySupplied, find(fullySupplied, "receiver")).ready(),
                FlightRecoveryReadiness.check(fullySupplied, find(fullySupplied, "receiver")).blockers().toString());

        GameState next = AutonomousFleetFuelSharingProcessor.advance(initial);
        Fleet resumed = find(next, "receiver");
        Fleet supplier = find(next, "donor");

        assertEquals(Fleet.MODE_RECOVERY, resumed.interstellarMode());
        assertEquals("b", resumed.targetSystemId());
        assertTrue(resumed.ships().getFirst().currentFuelKg() > 0);
        assertTrue(resumed.ships().getFirst().currentFuelKg() < FUEL_CAPACITY);
        assertTrue(supplier.ships().getFirst().currentFuelKg() >= supplier.fuelPolicy().reserveKg(next,
                supplier, supplier.ships().getFirst()));
        assertEquals(Fleet.MODE_RECOVERY, supplier.interstellarMode());
        assertEquals("b", supplier.targetSystemId());
    }

    @Test void doesNotTransferWhenNoCoLocatedAutonomousDonorCanPreserveItsOwnRecovery() {
        GameState initial = state(100, 0);
        GameState next = AutonomousFleetFuelSharingProcessor.advance(initial);
        assertEquals(0, find(next, "receiver").ships().getFirst().currentFuelKg());
        assertEquals(Fleet.MODE_POWER_INTERRUPTED, find(next, "receiver").interstellarMode());
        assertEquals(Fleet.MODE_POWER_INTERRUPTED, find(next, "donor").interstellarMode());
    }

    @Test void independentShipProxyRetainsItsAutonomousRecoveryAfterProjection() {
        GameState initial = state(800, 0);
        Fleet receiver = find(initial, "receiver");
        var independent = new IndependentShip(receiver.ships().getFirst(), receiver.currentSystemId(),
                receiver.coordinateX(), receiver.coordinateY(), receiver.location(), "ALL", receiver.fuelPolicy(),
                IndependentShipNavigation.fromFleet(receiver));
        initial = initial.withFleets(List.of(find(initial, "donor"))).withIndependentShips(List.of(independent));

        GameState progressed = AutonomousFleetFuelSharingProcessor.advance(IndependentFleetProjection.addProxies(initial));
        GameState restored = IndependentFleetProjection.restore(progressed);

        assertEquals(Fleet.MODE_RECOVERY, restored.independentShips().getFirst().navigation().interstellarMode());
        assertTrue(restored.fleets().stream().noneMatch(fleet -> fleet.id().startsWith(IndependentShip.FLEET_PROXY_PREFIX)));
    }

    @Test void multiShipFleetReceivesPerShipFuelBeforeResumingTogether() {
        GameState initial = state(800, 0);
        Fleet receiver = find(initial, "receiver");
        ShipInstance first = receiver.ships().getFirst();
        ShipInstance second = new ShipInstance("receiver-ship-2", first.designId(), first.ownerEntityId(),
                100, 0, 0, Map.of(), 0, "", ShipInstance.MODE_CONSCIOUS, first.powerState());
        Fleet group = receiver.withShips(List.of(first, second));
        initial = initial.withFleets(List.of(group, find(initial, "donor")));

        GameState next = AutonomousFleetFuelSharingProcessor.advance(initial);
        Fleet resumed = find(next, "receiver");

        assertEquals(Fleet.MODE_RECOVERY, resumed.interstellarMode());
        assertEquals(2, resumed.ships().size());
        assertTrue(resumed.ships().stream().allMatch(ship -> ship.currentFuelKg() > 0));
        assertEquals(2, resumed.journeyPropulsion().size());
    }

    @Test void dailyTickAndSaveLoadRetainMultiShipAutonomousRecovery() throws Exception {
        GameState initial = state(800, 0);
        Fleet receiver = find(initial, "receiver");
        ShipInstance first = receiver.ships().getFirst();
        ShipInstance second = new ShipInstance("receiver-ship-2", first.designId(), first.ownerEntityId(),
                100, 0, 0, Map.of(), 0, "", ShipInstance.MODE_CONSCIOUS, first.powerState());
        initial = initial.withFleets(List.of(receiver.withShips(List.of(first, second)), find(initial, "donor")));
        var engine = new SpaceConquestEngine(19);
        engine.applyGameState(initial);

        engine.stepTurn();
        GameState progressed = engine.getGameState();
        Fleet recovered = find(progressed, "receiver");
        assertEquals(Fleet.MODE_RECOVERY, recovered.interstellarMode());
        assertEquals("b", recovered.targetSystemId());
        assertEquals(2, recovered.journeyPropulsion().size());
        assertTrue(recovered.flightMotion().elapsedSeconds() > 0);

        var manager = new SaveGameManager(directory);
        var file = directory.resolve("autonomous-rescue.scsave").toFile();
        manager.save(file, progressed, 1, GameClock.START_TIME.plusDays(progressed.turn()).toString());
        GameState restored = manager.load(file).toGameState(progressed.turn(), "RUNNING");
        assertEquals(progressed.fleets(), restored.fleets());
        assertEquals(progressed.independentShips(), restored.independentShips());
    }

    @Test void mixedPropellantFleetUsesOnlyDonorsWithMatchingDriveTypes() {
        GameState initial = state(800, 0);
        Fleet receiver = find(initial, "receiver");
        ShipInstance first = receiver.ships().getFirst();
        ShipInstance second = new ShipInstance("methalox-receiver", "methalox-design", "owner",
                100, 0, 0, Map.of(), 0, "", ShipInstance.MODE_CONSCIOUS, first.powerState());
        Fleet group = receiver.withShips(List.of(first, second));
        Fleet methaloxDonor = fleet("methalox-donor", "methalox-donor-ship", 800, "methalox-design");
        initial = initial.withShipDesigns(List.of(design, methaloxDesign()))
                .withFleets(List.of(group, find(initial, "donor"), methaloxDonor));

        GameState next = AutonomousFleetFuelSharingProcessor.advance(initial);
        Fleet recovered = find(next, "receiver");

        assertEquals(Fleet.MODE_RECOVERY, recovered.interstellarMode());
        assertTrue(ship(recovered, "receiver-ship").currentFuelKg() > 0);
        assertTrue(ship(recovered, "methalox-receiver").currentFuelKg() > 0);
        assertTrue(find(next, "donor").ships().getFirst().currentFuelKg() < 800);
        assertTrue(find(next, "methalox-donor").ships().getFirst().currentFuelKg() < 800);
    }

    @Test void incompatibleNearbyDonorCannotSupplyTheReceiversDrive() {
        GameState initial = state(0, 0);
        Fleet receiver = find(initial, "receiver");
        initial = initial.withShipDesigns(List.of(design, methaloxDesign())).withFleets(List.of(receiver,
                fleet("methalox-donor", "methalox-donor-ship", 800, "methalox-design")));

        GameState next = AutonomousFleetFuelSharingProcessor.advance(initial);

        assertEquals(0, find(next, "receiver").ships().getFirst().currentFuelKg());
        assertEquals(Fleet.MODE_POWER_INTERRUPTED, find(next, "receiver").interstellarMode());
        assertEquals(800, find(next, "methalox-donor").ships().getFirst().currentFuelKg());
    }

    @Test void autonomousDonorSharesGeneratorFuelWhenMainPropellantIsAlreadySufficient() {
        GameState initial = state(800, 800);
        Fleet receiver = find(initial, "receiver");
        Fleet donor = find(initial, "donor");
        ShipInstance unpowered = receiver.ships().getFirst().withPowerState(ShipPowerState.empty());
        initial = initial.withFleets(List.of(receiver.withShips(List.of(unpowered)), donor));
        assertNotNull(FlightRecoveryReadiness.check(initial, find(initial, "receiver")).plan());
        assertFalse(FlightRecoveryReadiness.check(initial, find(initial, "receiver")).ready());

        GameState next = AutonomousFleetFuelSharingProcessor.advance(initial);
        Fleet recovered = find(next, "receiver");
        Fleet supplier = find(next, "donor");

        assertEquals(Fleet.MODE_RECOVERY, recovered.interstellarMode());
        assertTrue(recovered.ships().getFirst().generatorFuelMassKg() > 0);
        assertTrue(supplier.ships().getFirst().generatorFuelMassKg()
                < donor.ships().getFirst().generatorFuelMassKg());
        assertEquals(Fleet.MODE_RECOVERY, supplier.interstellarMode());
    }

    @Test void autonomousDonorSharesCompatibleDriveReactorFeedFromCargo() {
        GameState initial = state(800, 800);
        Fleet receiver = find(initial, "receiver");
        Fleet donor = find(initial, "donor");
        ShipDesign fission = new ShipDesign("fission-design", "Autonomous fission ship", "owner",
                ShipRole.EXPLORER, "steel", List.of("mod_fission_thruster", "mod_uncrewed_control_module"),
                "steel", 0, 1_000, 2_000, FUEL_CAPACITY, 100, 1, 0, 2_000, false, false,
                new ShipManufacturingProfile(1, 1, 1), power);
        ShipInstance originalReceiver = receiver.ships().getFirst();
        ShipInstance fissionReceiver = new ShipInstance(originalReceiver.id(), fission.id(), "owner", 100, 0,
                800, Map.of(), 0, "", ShipInstance.MODE_CONSCIOUS, originalReceiver.powerState());
        ShipInstance stockedDonor = donor.ships().getFirst().withCargo(Map.of("refined_uranium", 2.0));
        initial = initial.withShipDesigns(List.of(design, fission)).withFleets(List.of(
                receiver.withShips(List.of(fissionReceiver)), donor.withShips(List.of(stockedDonor))));
        assertEquals("refined_uranium", PropulsionCatalog.reactorFuels("mod_fission_thruster", fission).getFirst().materialId());
        assertNull(FlightRecoveryReadiness.check(initial, find(initial, "receiver")).plan());

        GameState next = AutonomousFleetFuelSharingProcessor.advance(initial);
        Fleet recovered = find(next, "receiver");
        Fleet supplier = find(next, "donor");

        assertEquals(Fleet.MODE_RECOVERY, recovered.interstellarMode(),
                recovered.ships().getFirst().storedCargoKg() + " / "
                        + FlightRecoveryReadiness.check(next, recovered).blockers());
        assertTrue(recovered.ships().getFirst().storedCargoKg().getOrDefault("refined_uranium", 0.0) > 0);
        assertTrue(supplier.ships().getFirst().storedCargoKg().get("refined_uranium") < 2.0);
        assertEquals(Fleet.MODE_RECOVERY, supplier.interstellarMode());
    }

    @Test void autonomousDonorStartsRendezvousWhenItIsBehindTheReceiver() {
        GameState initial = state(800, 0);
        Fleet receiver = atPosition(find(initial, "receiver"), 2_000);
        Fleet donor = atPosition(find(initial, "donor"), 0);
        initial = initial.withFleets(List.of(receiver, donor));
        assertFalse(RescueRendezvous.contact(donor, receiver));

        GameState next = AutonomousFleetFuelSharingProcessor.advance(initial);
        Fleet approaching = find(next, "donor");
        var trajectory = approaching.flightMotion().trajectory();

        assertEquals(Fleet.MODE_RECOVERY, approaching.interstellarMode());
        assertNotNull(trajectory);
        assertNotNull(trajectory.rescueOrder());
        assertEquals("receiver", trajectory.rescueOrder().targetFleetId());
        assertEquals(RescueStatus.Phase.APPROACHING,
                ShipPowerProcessor.reserves(approaching.ships().getFirst()).rescueStatus().phase());

        var engine = new SpaceConquestEngine(20);
        engine.applyGameState(next);
        engine.stepTurn();
        assertEquals(RescueStatus.Phase.DELIVERED,
                ShipPowerProcessor.reserves(find(engine.getGameState(), "donor").ships().getFirst()).rescueStatus().phase());
        engine.stepTurn();
        GameState recovered = engine.getGameState();
        assertEquals(Fleet.MODE_RECOVERY, find(recovered, "receiver").interstellarMode(),
                FlightRecoveryReadiness.check(recovered, find(recovered, "receiver")).blockers().toString());
        assertTrue(find(recovered, "receiver").ships().getFirst().currentFuelKg() > 0);
    }

    @Test void compatibleDonorsCombineStockAndUncommittedPartialTransfersAreDiscarded() {
        GameState singleDonor = heavyReceiverState(false);
        GameState withoutEnough = AutonomousFleetFuelSharingProcessor.advance(singleDonor);
        assertEquals(0, find(withoutEnough, "receiver").ships().getFirst().currentFuelKg());
        assertEquals(Fleet.MODE_POWER_INTERRUPTED, find(withoutEnough, "receiver").interstellarMode());

        GameState twoDonors = heavyReceiverState(true);
        GameState recovered = AutonomousFleetFuelSharingProcessor.advance(twoDonors);
        assertEquals(Fleet.MODE_RECOVERY, find(recovered, "receiver").interstellarMode());
        assertTrue(find(recovered, "receiver").ships().getFirst().currentFuelKg() > 0);
        assertTrue(find(recovered, "donor").ships().getFirst().currentFuelKg() < 200);
        assertTrue(find(recovered, "donor-2").ships().getFirst().currentFuelKg() < 200);
    }

    private GameState state(double donorFuel, double receiverFuel) {
        return GameState.builder().shipDesigns(List.of(design)).solarSystems(List.of(system("a"), system("b")))
                .fleets(List.of(fleet("receiver", "receiver-ship", receiverFuel),
                        fleet("donor", "donor-ship", donorFuel))).build();
    }

    private Fleet fleet(String fleetId, String shipId, double fuelKg) {
        return fleet(fleetId, shipId, fuelKg, design.id());
    }

    private Fleet fleet(String fleetId, String shipId, double fuelKg, String designId) {
        double fuel = Math.max(0, fuelKg);
        double energyFuelKg = 5_000 / 1.008;
        var stock = Map.of("rp1_kerosene", energyFuelKg * .28, "liquid_oxygen", energyFuelKg * .72);
        var reserves = new ShipPowerState(stock, "rp1", "uranium", 0, true, 1, 1, 0, 0, 0, 0, 0);
        var ship = new ShipInstance(shipId, designId, "owner", 100, 0, fuel, Map.of(), 0, "", "CONSCIOUS", reserves);
        var motion = new FlightMotion(1_000, VELOCITY, null, 0);
        return new Fleet(fleetId, fleetId, "owner", "a", "b", 0, 0, .000002, false, "PASSIVE",
                List.of(ship), FleetLocation.at(FleetLocation.Site.deepSpace()), Fleet.MODE_POWER_INTERRUPTED,
                1, DISTANCE, 1, 0, 1, Map.of(), motion);
    }

    private SolarSystem system(String id) {
        return new SolarSystem(id, id, "", id.equals("a") ? 0 : 1, 0, 0, 1, 1, "yellow", List.of(), List.of());
    }

    private Fleet find(GameState state, String id) {
        return state.fleets().stream().filter(fleet -> fleet.id().equals(id)).findFirst().orElseThrow();
    }

    private ShipInstance ship(Fleet fleet, String id) {
        return fleet.ships().stream().filter(ship -> ship.id().equals(id)).findFirst().orElseThrow();
    }

    private ShipDesign methaloxDesign() {
        return new ShipDesign("methalox-design", "Methalox autonomous rocket", "owner", ShipRole.EXPLORER,
                "steel", List.of("mod_methalox_rocket", "mod_uncrewed_control_module"), "steel", 0,
                1_000, 0, FUEL_CAPACITY, 100, 1, 0, 2_000, false, false,
                new ShipManufacturingProfile(1, 1, 1), power);
    }

    private GameState heavyReceiverState(boolean includeSecondDonor) {
        GameState initial = state(200, 0);
        ShipDesign heavy = new ShipDesign("heavy", "Heavy recovery ship", "owner", ShipRole.EXPLORER,
                "steel", design.equippedModuleIds(), "steel", 0, 40_000, 0, FUEL_CAPACITY,
                100, 1, 0, 2_000, false, false, new ShipManufacturingProfile(1, 1, 1), power);
        Fleet receiver = find(initial, "receiver");
        ShipInstance original = receiver.ships().getFirst();
        ShipInstance loaded = new ShipInstance(original.id(), heavy.id(), original.ownerEntityId(),
                100, 0, 0, Map.of(), 0, "", ShipInstance.MODE_CONSCIOUS, original.powerState());
        Fleet receiverRoute = corridor(receiver.withShips(List.of(loaded)), 10_000_000);
        Fleet donor = corridor(find(initial, "donor"), 10_000_000);
        var fleets = new java.util.ArrayList<>(List.of(receiverRoute, donor));
        if (includeSecondDonor) fleets.add(corridor(fleet("donor-2", "donor-2-ship", 200), 10_000_000));
        return initial.withShipDesigns(List.of(design, heavy)).withFleets(fleets);
    }

    private Fleet corridor(Fleet fleet, double distance) {
        return new Fleet(fleet.id(), fleet.name(), fleet.ownerEntityId(), "a", "b", 0, 0,
                1_000 / distance, false, "PASSIVE", fleet.ships(), FleetLocation.at(FleetLocation.Site.deepSpace()),
                Fleet.MODE_POWER_INTERRUPTED, 1, distance, 1, 0, 1, Map.of(),
                new FlightMotion(1_000, VELOCITY, null, 0)).withFuelPolicy(fleet.fuelPolicy());
    }

    private Fleet atPosition(Fleet fleet, double position) {
        return new Fleet(fleet.id(), fleet.name(), fleet.ownerEntityId(), fleet.currentSystemId(),
                fleet.targetSystemId(), fleet.coordinateX(), fleet.coordinateY(), position / DISTANCE,
                false, fleet.fleetStance(), fleet.ships(), fleet.location(), Fleet.MODE_POWER_INTERRUPTED,
                1, DISTANCE, 1, 0, 1, Map.of(), new FlightMotion(position, VELOCITY, null, 0))
                .withFuelPolicy(fleet.fuelPolicy());
    }
}
