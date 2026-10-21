package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.*;
import java.util.*;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ShipThoriumResearchTest {
    @TempDir Path directory;
    @Test void captureRequiresResearchedApplicationAndApplicableHardware() throws Exception {
        var modules = List.of(ShipComponentCatalog.module(ShipComponentCatalog.FISSION_REACTOR_ID), PropulsionCatalog.module("mod_fission_thruster"));
        assertFalse(ShipPowerProfile.capture(modules).fuels().containsKey("thorium"));
        assertFalse(ShipPowerProfile.capture(modules, owner(List.of("nuclear_fission"))).fuels().containsKey("thorium"));
        assertFalse(ShipPowerProfile.capture(modules, owner(List.of("ship_thorium_fuel_systems"))).fuels().containsKey("thorium"));
        var known = allResearch();
        assertTrue(ShipPowerProfile.capture(modules, owner(known)).fuels().containsKey("thorium"));
        assertFalse(ShipPowerProfile.capture(List.of(ShipComponentCatalog.module(ShipComponentCatalog.CHEMICAL_GENERATOR_ID)), owner(known))
                .fuels().containsKey("thorium"));
    }
    @Test void electricalAndPropulsionUseCapturedCompatibilityRatherThanBasicFissionResearch() throws Exception {
        var modules = List.of(ShipComponentCatalog.module(ShipComponentCatalog.FISSION_REACTOR_ID), PropulsionCatalog.module("mod_fission_thruster"));
        var basic = ShipPowerProfile.capture(modules, owner(List.of("nuclear_fission")));
        var researched = ShipPowerProfile.capture(modules, owner(allResearch()));
        var reserves = new ShipPowerState(Map.of("refined_thorium", 1.0), "rp1", "thorium", 0, false, 1, 1, 0, 0, 0, 0, 0);
        assertTrue(ShipPowerProcessor.interval(basic, reserves, 1, 0, 100, 0, 0).unmetEssentialKwh() > 0);
        assertEquals(0, ShipPowerProcessor.interval(researched, reserves, 1, 0, 100, 0, 0).unmetEssentialKwh(), 1e-6);
        var ship = new ShipInstance("ship", "design", "owner", 100, 0, 1000, Map.of("refined_thorium", 2.0), 0, "", "CONSCIOUS");
        var drive = PropulsionCatalog.drive("mod_fission_thruster");
        assertNull(PropulsionCatalog.availableReactorFuel(drive, ship, design(basic)));
        assertEquals("refined_thorium", PropulsionCatalog.availableReactorFuel(drive, ship, design(researched)).materialId());
        assertNull(PropulsionCatalog.reactorFuel(drive.moduleId(), "refined_thorium"));
        assertFalse(basic.fuels().containsKey("thorium"));
    }
    @Test void currentSaveRetainsResearchCapturedFuelCompatibility() throws Exception {
        var modules = List.of(ShipComponentCatalog.module(ShipComponentCatalog.FISSION_REACTOR_ID), PropulsionCatalog.module("mod_fission_thruster"));
        var captured = design(ShipPowerProfile.capture(modules, owner(allResearch())));
        var state = GameState.builder().shipDesigns(List.of(captured)).empires(List.of(owner(List.of("nuclear_fission")))).build();
        var manager = new SaveGameManager(directory); var file = directory.resolve("thorium.scsave").toFile();
        manager.save(file, state, 1, "2027-01-01T08:00:00");
        var loaded = manager.load(file).toGameState(0, "RUNNING");
        assertEquals(captured.powerProfile(), loaded.shipDesigns().getFirst().powerProfile());
        assertNotNull(PropulsionCatalog.reactorFuel("mod_fission_thruster", "refined_thorium", loaded.shipDesigns().getFirst()));
    }

    @Test void wiredLocalTravelRejectsBasicBlueprintAndBurnsTheCapturedThoriumFeed() throws Exception {
        var modules = List.of(ShipComponentCatalog.module(ShipComponentCatalog.FISSION_REACTOR_ID), PropulsionCatalog.module("mod_fission_thruster"));
        var ship = new ShipInstance("ship", "design", "owner", 100, 0, 1000, Map.of("refined_thorium", 2.0));
        var origin = FleetLocation.Site.orbit("earth"); var destination = FleetLocation.Site.deepSpace();
        var fleet = fleet(List.of(ship), origin);
        var basic = design(ShipPowerProfile.capture(modules, owner(List.of("nuclear_fission"))));
        var advanced = design(ShipPowerProfile.capture(modules, owner(allResearch())));
        assertNull(LocalTravel.plan(GameState.builder().shipDesigns(List.of(basic)).build(), fleet, destination));
        var plan = LocalTravel.plan(GameState.builder().shipDesigns(List.of(advanced)).build(), fleet, destination);
        assertNotNull(plan);
        assertEquals("refined_thorium", plan.reactorFuelKg().get("ship").materialId());
        assertEquals(plan.propellantKg().get("ship") * .0012, plan.reactorFuelKg().get("ship").quantityKg(), 1e-9);
        var departed = LocalTravel.depart(fleet, destination, plan).ships().getFirst();
        assertEquals(1000 - plan.propellantKg().get("ship"), departed.currentFuelKg(), 1e-9);
        assertEquals(2 - plan.reactorFuelKg().get("ship").quantityKg(), departed.storedCargoKg().get("refined_thorium"), 1e-9);
        var uranium = new ShipInstance("ship", "design", "owner", 100, 0, 1000, Map.of("refined_uranium", 2.0));
        assertNotNull(LocalTravel.plan(GameState.builder().shipDesigns(List.of(basic)).build(), fleet(List.of(uranium), origin), destination));
    }

    @Test void wiredRefuellingPurchasesLocalThoriumOnlyForCompatibleBlueprints() throws Exception {
        var modules = List.of(ShipComponentCatalog.module(ShipComponentCatalog.FISSION_REACTOR_ID), PropulsionCatalog.module("mod_fission_thruster"));
        var empty = new ShipInstance("ship", "design", "owner", 100, 0, 0, Map.of());
        var basic = fuelState(design(ShipPowerProfile.capture(modules, owner(List.of("nuclear_fission")))), List.of(empty));
        assertSame(basic, ShipFueling.refuel(basic, "ship", "earth", 100, "refined_thorium"));
        var ready = fuelState(design(ShipPowerProfile.capture(modules, owner(allResearch()))), List.of(empty));
        var fueled = ShipFueling.refuel(ready, "ship", "earth", 100, "refined_thorium");
        assertNotSame(ready, fueled);
        assertEquals(100, fueled.fleets().getFirst().ships().getFirst().currentFuelKg(), 1e-9);
        assertEquals(.12, fueled.fleets().getFirst().ships().getFirst().storedCargoKg().get("refined_thorium"), 1e-9);
        assertEquals(9.88, fueled.commercialHubs().getFirst().activeOrders().get("refined_thorium").supplyKg(), 1e-9);
        assertEquals(900, fueled.commercialHubs().getFirst().activeOrders().get("hydrogen_gas").supplyKg(), 1e-9);
        assertTrue(fueled.empires().getFirst().treasuryCredits() < ready.empires().getFirst().treasuryCredits());
    }

    @Test void wiredShipTransferChecksReceiverBlueprintAndConservesCargo() throws Exception {
        var modules = List.of(ShipComponentCatalog.module(ShipComponentCatalog.FISSION_REACTOR_ID), PropulsionCatalog.module("mod_fission_thruster"));
        var donor = new ShipInstance("donor", "design", "owner", 100, 0, 0, Map.of("refined_thorium", 2.0));
        var receiver = new ShipInstance("ship", "design", "owner", 100, 0, 0, Map.of());
        var basic = fuelState(design(ShipPowerProfile.capture(modules, owner(List.of("nuclear_fission")))), List.of(donor, receiver));
        assertSame(basic, ShipSupplyTransfer.transfer(basic, "donor", "ship", ShipSupplyTransfer.Source.CARGO,
                ShipSupplyTransfer.Destination.DRIVE_REACTOR, "refined_thorium", .5));
        var ready = fuelState(design(ShipPowerProfile.capture(modules, owner(allResearch()))), List.of(donor, receiver));
        var transferred = ShipSupplyTransfer.transfer(ready, "donor", "ship", ShipSupplyTransfer.Source.CARGO,
                ShipSupplyTransfer.Destination.DRIVE_REACTOR, "refined_thorium", .5);
        assertNotSame(ready, transferred);
        var ships = transferred.fleets().getFirst().ships();
        assertEquals(1.5, ships.getFirst().storedCargoKg().get("refined_thorium"), 1e-9);
        assertEquals(.5, ships.getLast().storedCargoKg().get("refined_thorium"), 1e-9);
        assertEquals(2, ships.stream().mapToDouble(s -> s.storedCargoKg().getOrDefault("refined_thorium", 0.0)).sum(), 1e-9);
    }

    private Fleet fleet(List<ShipInstance> ships, FleetLocation.Site site) {
        return new Fleet("fleet", "Fleet", "owner", "sol", "", 0, 0, 0, false, "PASSIVE", ships, FleetLocation.at(site));
    }
    private GameState fuelState(ShipDesign design, List<ShipInstance> ships) throws Exception {
        var orders = Map.of("hydrogen_gas", new MarketOrder("hydrogen_gas", 1000, 0, 1, 0),
                "refined_thorium", new MarketOrder("refined_thorium", 10, 0, 2, 0));
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner(allResearch())))
                .shipDesigns(List.of(design)).fleets(List.of(fleet(ships, FleetLocation.Site.surface("earth"))))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 100000, 1010, 10, orders)))
                .marketAccounts(List.of(new com.spaceconquest.engine.economy.MarketAccount("hub", 0))).build();
    }
    private ShipDesign design(ShipPowerProfile profile) {
        return new ShipDesign("design", "Design", "owner", "CARGO_TRANSPORT", "steel", List.of("mod_fission_thruster", "mod_fission_reactor"),
                "steel", 0, 10000, 100, 1000, 0, 1, 0, 850000, false, false, ShipManufacturingProfile.baseline(), profile);
    }
    private List<String> allResearch() throws Exception {
        var result = new ArrayList<String>();
        for (var t : DataModelLoader.loadTechnologies()) { result.add(t.id()); t.applications().forEach(a -> result.add(a.id())); }
        return result;
    }
    private Empire owner(List<String> known) {
        return new Empire("owner", "Owner", "human", "Individualist", 100000, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
    }
}
