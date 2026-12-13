package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.market.MarketPurchaseQueue;
import com.spaceconquest.engine.macrostructure.*;
import com.spaceconquest.engine.industry.PowerGridState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class BaseRepairProcessorTest {
    @TempDir Path directory;
    private Empire empire(String owner, double cash) {
        return new Empire(owner, owner, "human", "Individualist", cash, 0, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
    }
    private ShipDesign design(String owner) {
        return new ShipDesign("design", "Design", owner, ShipRole.COMBAT_SHIP, "steel",
                List.of(CombatModuleCatalog.GUN, CombatModuleCatalog.SHIELD, ShipRepairModuleCatalog.WORKSHOP), "steel", 0,
                1000, 1000, 1000, 100, 1, 0, 1000, true, false);
    }
    private ShipInstance ship(String id, String owner, double hull, Map<Integer, Double> damage) {
        return new ShipInstance(id, "design", owner, hull, 0, 100, Map.of("steel", 20.0))
                .withModuleDamage(new ShipModuleDamage(damage));
    }
    private Fleet fleet(String id, ShipInstance... ships) {
        return new Fleet(id, id, ships[0].ownerEntityId(), "sol", "", 0, 0, 0, false, "PASSIVE", List.of(ships),
                FleetLocation.at(FleetLocation.Site.docked("port")));
    }
    private OrbitalStation station(int workers, boolean online, double generation) {
        var workshop = BaseRepairCatalog.module();
        workshop = new StationModule(workshop.id(), workshop.name(), workshop.type(), workshop.slotSize(), workshop.dryMassKg(),
                workshop.powerDrawKw(), 0, Map.of(), workshop.workforceProfessionId(), workshop.requiredWorkers(), online).withPayroll(workers, 0);
        var ports = java.util.stream.IntStream.range(0, 10).mapToObj(index -> new StationModule(
                "repair-port-" + index, "Docking port", StationModule.TYPE_DOCKING_PORT,
                1, 100, 0, 0, Map.of(), "", 0, true, 0, 0, 0, 0, 0)).toList();
        var modules = new ArrayList<>(ports);
        modules.add(workshop);
        return new OrbitalStation("port", "Port", "sol", "earth", "owner", "PUBLIC_STATE", 30, modules,
                Map.of(), generation, 50, 0, 0, 100, 100, "steel", 0, true);
    }
    private GameState world(Fleet... fleets) {
        var orders = new HashMap<String, MarketOrder>();
        for (String id : List.of("steel", "refined_titanium", "superconducting_cuprates", "refined_copper", "silicon"))
            orders.put(id, new MarketOrder(id, 10_000, 0, 1, 0));
        var moduleIds = new HashSet<>(ShipApplicationProduction.technologyModuleIds());
        moduleIds.addAll(CombatModuleCatalog.IDS);
        moduleIds.addAll(SensorModuleCatalog.IDS);
        moduleIds.add(ShipComponentCatalog.FISSION_REACTOR_ID);
        moduleIds.stream().map(ShipComponentCatalog::module).filter(Objects::nonNull)
                .flatMap(module -> module.materialCostsKg().keySet().stream())
                .forEach(id -> orders.putIfAbsent(id, new MarketOrder(id, 10_000, 0, 0.01, 0)));
        return GameState.builder().empires(List.of(empire("owner", 1000))).shipDesigns(List.of(design("owner")))
                .orbitalStations(List.of(station(2, true, 100))).fleets(List.of(fleets))
                .commercialHubs(List.of(new CommercialHub("hub", "port", 0, 10000, 100_000, 10, orders))).build();
    }
    private ShipInstance find(GameState state, String id) {
        return state.fleets().stream().flatMap(fleet -> fleet.ships().stream()).filter(ship -> id.equals(ship.id())).findFirst().orElseThrow();
    }
    private ShipInstance findAny(GameState state, String id) {
        return state.fleets().stream().flatMap(fleet -> fleet.ships().stream()).filter(ship -> id.equals(ship.id())).findFirst()
                .orElseGet(() -> state.independentShips().stream().map(IndependentShip::ship)
                        .filter(ship -> id.equals(ship.id())).findFirst().orElseThrow());
    }
    private double sales(GameState state) { return state.marketAccounts().stream().mapToDouble(MarketAccount::unsettledSalesCredits).sum(); }
    private double stock(GameState state, String material) { return state.commercialHubs().getFirst().activeOrders().get(material).supplyKg(); }
    private Map<String, Double> materialsSpent(GameState before, ShipInstance original, ShipInstance repaired) {
        var design = before.shipDesigns().stream().filter(item -> item.id().equals(original.designId())).findFirst().orElseThrow();
        var spent = new HashMap<String, Double>();
        for (int mount = 0; mount < design.equippedModuleIds().size(); mount++) {
            double points = original.moduleDamage().damageByMount().getOrDefault(mount, 0.0)
                    - repaired.moduleDamage().damageByMount().getOrDefault(mount, 0.0);
            if (points <= 0) continue;
            var module = ShipModuleDamage.damageableModule(design, design.equippedModuleIds().get(mount));
            if (module != null) module.materialCostsKg().forEach((id, kg) -> spent.merge(id,
                    kg * points / ShipModuleDamage.DURABILITY, Double::sum));
        }
        double hullPoints = Math.max(0, repaired.currentHullHealth() - original.currentHullHealth());
        if (hullPoints > 0) spent.merge(design.hullMaterialId(), hullPoints, Double::sum);
        return Map.copyOf(spent);
    }
    private void assertMaterialsSpent(GameState before, GameState after, ShipInstance... originals) {
        var expected = new HashMap<String, Double>();
        for (var original : originals) expected.putAll(merge(expected,
                materialsSpent(before, original, findAny(after, original.id()))));
        for (var entry : before.commercialHubs().getFirst().activeOrders().entrySet()) {
            double actual = entry.getValue().supplyKg() - after.commercialHubs().getFirst().activeOrders()
                    .get(entry.getKey()).supplyKg();
            assertEquals(expected.getOrDefault(entry.getKey(), 0.0), actual, 1e-7, entry.getKey());
        }
    }
    private Map<String, Double> materialsDebited(GameState before, GameState after) {
        var result = new HashMap<String, Double>();
        before.commercialHubs().getFirst().activeOrders().forEach((id, order) -> {
            double amount = order.supplyKg() - after.commercialHubs().getFirst().activeOrders().get(id).supplyKg();
            if (amount > 1e-9) result.put(id, amount);
        });
        return Map.copyOf(result);
    }
    private Map<String, Double> merge(Map<String, Double> left, Map<String, Double> right) {
        var result = new HashMap<>(left); right.forEach((id, amount) -> result.merge(id, amount, Double::sum)); return result;
    }

    @Test void stationCapacityIsSharedAcrossFleetsAndEveryIncrementPaysForMaterialsAndLabor() {
        var first = ship("first", "owner", 1000, Map.of(0, 70.0)); var second = ship("second", "owner", 1000, Map.of(0, 30.0));
        var initial = world(fleet("first", first), fleet("second", second));
        assertTrue(StationDockingCapacity.shipHasStationBerth(initial, initial.fleets().getFirst(), "first", "port"));
        assertEquals(50, BaseRepairCatalog.capacity(initial, initial.orbitalStations().getFirst()));
        var after = BaseRepairProcessor.advanceDay(initial);
        assertEquals(20, find(after, "first").moduleDamage().damageByMount().get(0));
        assertEquals(second.moduleDamage(), find(after, "second").moduleDamage());
        assertMaterialsSpent(initial, after, first, second);
        assertEquals(1000 - sales(after), after.empires().getFirst().treasuryCredits(), 1e-7);
        assertEquals(100_000 - materialsSpent(initial, first, find(after, "first")).values().stream()
                .mapToDouble(Double::doubleValue).sum(), after.commercialHubs().getFirst().currentStoredWeightKg(), 1e-7);
        assertEquals(first.storedCargoKg(), find(after, "first").storedCargoKg()); assertEquals(100, find(after, "first").currentFuelKg());
        var finished = BaseRepairProcessor.advanceDay(after);
        assertEquals(ShipModuleDamage.empty(), find(finished, "first").moduleDamage());
        assertEquals(ShipModuleDamage.empty(), find(finished, "second").moduleDamage());
        assertMaterialsSpent(after, finished, find(after, "first"), find(after, "second"));
        assertEquals(1000 - sales(finished), finished.empires().getFirst().treasuryCredits(), 1e-7);
        assertEquals(initial.fleets().getFirst().ships().getFirst().moduleDamage(), first.moduleDamage());
    }

    @Test void workshopRepairsOnlyShipsWithAnAssignedStationBerth() {
        var target = ship("z-target", "owner", 990, Map.of());
        var other = ship("a-occupant", "owner", 1000, Map.of());
        var initial = world(fleet("target-fleet", target), fleet("occupant-fleet", other));
        var station = initial.orbitalStations().getFirst();
        var onePort = station.modules().stream().filter(module ->
                StationModule.TYPE_DOCKING_PORT.equalsIgnoreCase(module.type())).findFirst().orElseThrow();
        var workshop = station.modules().stream().filter(module ->
                StationModule.TYPE_REPAIR_WORKSHOP.equalsIgnoreCase(module.type())).findFirst().orElseThrow();
        var limitedStation = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), List.of(onePort, workshop));
        initial = initial.withOrbitalStations(List.of(limitedStation));

        assertFalse(StationDockingCapacity.shipHasStationBerth(initial, initial.fleets().getFirst(),
                target.id(), station.id()));
        var after = BaseRepairProcessor.advanceDay(initial);

        assertEquals(990, find(after, target.id()).currentHullHealth());
        assertEquals(initial.empires(), after.empires());
    }

    @Test void stationRepairsIndependentShipsAndRestoresTheirOriginalRepresentation() {
        var damaged = ship("solo", "owner", 1000, Map.of(2, 40.0));
        var parked = fleet("solo-fleet", damaged);
        var independent = new IndependentShip(damaged, parked.currentSystemId(), parked.coordinateX(), parked.coordinateY(),
                parked.location(), null);
        var initial = world(parked).toBuilder().fleets(List.of()).independentShips(List.of(independent)).build();
        assertEquals(50, BaseRepairCatalog.capacity(initial, initial.orbitalStations().getFirst()));

        var partial = BaseRepairProcessor.advanceDay(initial);
        assertTrue(partial.fleets().isEmpty());
        assertEquals(ShipModuleDamage.empty(), partial.independentShips().getFirst().ship().moduleDamage());
        assertMaterialsSpent(initial, partial, damaged);
        assertEquals(1000 - sales(partial), partial.empires().getFirst().treasuryCredits(), 1e-7);

        var complete = BaseRepairProcessor.advanceDay(partial);
        assertTrue(complete.fleets().isEmpty());
        assertEquals(ShipModuleDamage.empty(), complete.independentShips().getFirst().ship().moduleDamage());
        assertEquals(partial.empires(), complete.empires());
        assertEquals(partial.marketAccounts(), complete.marketAccounts());
    }

    @Test void baseUsesWorkshopPriorityAndPaysTheExactRecipeBeforeEarlierWeaponDamage() {
        var initial = world(fleet("fleet", ship("target", "owner", 1000, Map.of(0, 10.0, 2, 100.0))));
        var status = FleetRepairStatus.inspect(initial, initial.fleets().getFirst());
        assertEquals(50, status.base().quotedPoints());
        assertEquals(1000, initial.empires().getFirst().treasuryCredits());
        var after = BaseRepairProcessor.advanceDay(initial); var repaired = find(after, "target");
        assertEquals(10, repaired.moduleDamage().damageByMount().get(0));
        assertEquals(50, repaired.moduleDamage().damageByMount().get(2));
        assertEquals(status.base().quotedCredits(), 1000 - after.empires().getFirst().treasuryCredits(), 1e-7);
        assertEquals(status.base().quotedCredits(), sales(after), 1e-7);
        assertEquals(materialsSpent(initial, initial.fleets().getFirst().ships().getFirst(), repaired),
                materialsDebited(initial, after));
        assertEquals(0, repaired.currentShieldHealth());
    }

    @Test void statusExplainsMissingLocalStockAndFundsUsingTheSamePaymentQuote() {
        var initial = world(fleet("fleet", ship("target", "owner", 1000, Map.of(0, 10.0))));
        var poor = initial.withEmpires(List.of(empire("owner", 0)));
        var status = FleetRepairStatus.inspect(poor, poor.fleets().getFirst());
        assertEquals(0, status.base().quotedPoints());
        assertTrue(status.base().blockers().contains("Insufficient repair funds"));
        var hub = initial.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
        var design = initial.shipDesigns().getFirst();
        var recipe = ShipModuleDamage.damageableModule(design, design.equippedModuleIds().get(0)).materialCostsKg();
        String missingMaterial = recipe.keySet().iterator().next();
        var stock = orders.get(missingMaterial);
        orders.put(missingMaterial, new MarketOrder(missingMaterial, 0, stock.demandKg(), stock.pricePerKg(), stock.shortcomingScore()));
        var empty = initial.withCommercialHubs(List.of(hub.withInventory(0, hub.currentStoredWeightKg(), orders)));
        status = FleetRepairStatus.inspect(empty, empty.fleets().getFirst());
        assertEquals(0, status.base().quotedPoints());
        assertEquals(Map.of(missingMaterial, 10 * recipe.get(missingMaterial) / ShipModuleDamage.DURABILITY), status.base().shortages());
        assertTrue(status.base().blockers().getFirst().contains("Missing local material"));
        assertEquals(empty.fleets(), BaseRepairProcessor.advanceDay(empty).fleets());
    }

    @Test void materialsAndLaborMustBeJointlyAffordableAndTheScarcestIngredientBoundsWork() {
        var shielded = ship("shielded", "owner", 1000, Map.of(1, 10.0));
        var initial = world(fleet("fleet", shielded)).withEmpires(List.of(empire("owner", 7)));
        var cashQuote = FleetRepairStatus.inspect(initial, initial.fleets().getFirst()).base();
        var after = BaseRepairProcessor.advanceDay(initial);
        assertEquals(10 - cashQuote.quotedPoints(), find(after, "shielded").moduleDamage().damageByMount().get(1), 1e-7);
        assertEquals(0, after.empires().getFirst().treasuryCredits(), 1e-7);
        assertEquals(cashQuote.quotedCredits(), sales(after), 1e-7);
        assertMaterialsSpent(initial, after, shielded);
        assertEquals(0, find(after, "shielded").currentShieldHealth());
        assertEquals(after.fleets(), BaseRepairProcessor.advanceDay(after).fleets());
        var orders = new HashMap<>(initial.commercialHubs().getFirst().activeOrders());
        var shieldRecipe = ShipModuleDamage.damageableModule(initial.shipDesigns().getFirst(),
                initial.shipDesigns().getFirst().equippedModuleIds().get(1)).materialCostsKg();
        String scarceMaterial = shieldRecipe.keySet().iterator().next();
        var existing = orders.get(scarceMaterial);
        orders.put(scarceMaterial, new MarketOrder(scarceMaterial, .5, existing.demandKg(),
                existing.pricePerKg(), existing.shortcomingScore()));
        var scarceHub = initial.commercialHubs().getFirst();
        initial = world(fleet("fleet", shielded)).withCommercialHubs(List.of(scarceHub.withInventory(0,
                scarceHub.currentStoredWeightKg(), orders)));
        var stockQuote = FleetRepairStatus.inspect(initial, initial.fleets().getFirst()).base();
        after = BaseRepairProcessor.advanceDay(initial);
        assertEquals(10 - stockQuote.quotedPoints(), find(after, "shielded").moduleDamage().damageByMount().get(1), 1e-7);
        assertMaterialsSpent(initial, after, shielded);
        assertEquals(stockQuote.quotedCredits(), sales(after), 1e-7);
    }

    @Test void restoresHullAndDisabledWorkshopWithoutCreatingShieldChargeOrExtraWork() {
        var target = ship("target", "owner", 990, Map.of(0, 5.0, 2, 20.0));
        var initial = world(fleet("fleet", target));
        var after = BaseRepairProcessor.advanceDay(initial);
        assertEquals(1000, find(after, "target").currentHullHealth());
        assertEquals(ShipModuleDamage.empty(), find(after, "target").moduleDamage());
        assertMaterialsSpent(initial, after, target);
        assertEquals(1000 - sales(after), after.empires().getFirst().treasuryCredits(), 1e-7);
        assertEquals(0, find(after, "target").currentShieldHealth());
    }

    @Test void offlineUnstaffedUnpoweredAndMissingRecipeOrHubCannotChargeOrRepair() {
        var initial = world(fleet("fleet", ship("target", "owner", 1000, Map.of(1, 10.0))));
        var missing = new HashMap<>(initial.commercialHubs().getFirst().activeOrders());
        var design = initial.shipDesigns().getFirst();
        String missingMaterial = ShipModuleDamage.damageableModule(design, design.equippedModuleIds().get(1))
                .materialCostsKg().keySet().iterator().next();
        missing.remove(missingMaterial);
        for (var blocked : List.of(initial.withOrbitalStations(List.of(station(2, false, 100))),
                initial.withOrbitalStations(List.of(station(0, true, 100))), initial.withOrbitalStations(List.of(station(2, true, 0))),
                initial.withCommercialHubs(List.of()), initial.withCommercialHubs(List.of(initial.commercialHubs().getFirst().withInventory(0, 325, missing))))) {
            var after = BaseRepairProcessor.advanceDay(blocked);
            assertEquals(blocked.fleets(), after.fleets()); assertEquals(blocked.empires(), after.empires());
            assertEquals(blocked.commercialHubs(), after.commercialHubs()); assertEquals(blocked.marketAccounts(), after.marketAccounts());
        }
        var underInitial = world(fleet("fleet", ship("target", "owner", 1000, Map.of(0, 50.0))))
                .withOrbitalStations(List.of(station(1, true, 100)));
        var underQuote = FleetRepairStatus.inspect(underInitial, underInitial.fleets().getFirst()).base();
        var understaffed = BaseRepairProcessor.advanceDay(underInitial);
        assertEquals(50 - underQuote.quotedPoints(), find(understaffed, "target").moduleDamage().damageByMount().get(0), 1e-7);
    }

    @Test void partialStationPowerScalesRepairAndCombatIndustrySuspensionStopsIt() {
        var target = ship("target", "owner", 950, Map.of());
        var initial = world(fleet("fleet", target)).withOrbitalStations(List.of(station(2, true, 25)));
        var station = initial.orbitalStations().getFirst();
        assertEquals(25, BaseRepairCatalog.capacity(initial, station));
        var partial = BaseRepairProcessor.advanceDay(initial);
        assertEquals(975, find(partial, "target").currentHullHealth());

        var battery = ShipyardTechnology.stationModuleTemplate("orbital_power_storage").module();
        var batteryModules = new ArrayList<>(station.modules()); batteryModules.add(battery);
        var batteryStation = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), batteryModules);
        var batteryState = initial.withOrbitalStations(List.of(batteryStation)).withPowerGrids(List.of(
                new PowerGridState(station.id(), 25, 50, -25, 100, 100, true, 0)));
        double expectedBatteryCapacity = 50 * Math.clamp((25 + Math.min(battery.powerStorageDischargeKw(), 100.0 / 24)) / 50, 0, 1);
        assertEquals(expectedBatteryCapacity, BaseRepairCatalog.capacity(batteryState, batteryStation), 1e-9);

        var suspended = partial.withPowerGrids(List.of(new PowerGridState(station.id(), 25, 50, -25,
                0, 0, true, 0, true)));
        assertEquals(0, BaseRepairCatalog.capacity(suspended, station));
        assertEquals(partial.fleets(), BaseRepairProcessor.advanceDay(suspended).fleets());
    }

    @Test void requiresPhysicalDockingAuthorizedOwnershipAndALivingShipWithAKnownDesign() {
        var ship = ship("target", "owner", 1000, Map.of(0, 50.0)); var fleet = fleet("fleet", ship);
        var initial = world(fleet);
        var foreign = fleet("foreign", ship("target", "foreign", 1000, Map.of(0, 50.0)));
        for (var blocked : List.of(initial.withFleets(List.of(fleet.withLocation(FleetLocation.at(FleetLocation.Site.orbit("earth"))))),
                initial.withFleets(List.of(fleet.withLocation(fleet.location().depart(FleetLocation.Site.orbit("earth"), 2)))),
                initial.withFleets(List.of(fleet("dead", ship("target", "owner", 0, Map.of(0, 50.0))))),
                initial.withShipDesigns(List.of()), initial.withFleets(List.of(foreign)).withEmpires(List.of(empire("owner", 1000), empire("foreign", 1000))))) {
            var after = BaseRepairProcessor.advanceDay(blocked);
            assertEquals(blocked.fleets(), after.fleets()); assertEquals(blocked.empires(), after.empires()); assertEquals(0, sales(after));
        }
    }

    @Test void corporateShipsUseTheirOwnFundsAndEmpireAffiliationWithoutBlueprintSharing() {
        var initial = world(fleet("corp", ship("target", "corp", 1000, Map.of(0, 10.0))))
                .withShipDesigns(List.of(design("corp"))).withCorporations(List.of(new Corporation("corp", "Corp", "owner", "port", "GENERAL",
                        30, List.of(), List.of("target"), List.of())));
        var quote = FleetRepairStatus.inspect(initial, initial.fleets().getFirst()).base();
        var after = BaseRepairProcessor.advanceDay(initial);
        assertEquals(10 - quote.quotedPoints(), find(after, "target").moduleDamage().damageByMount().getOrDefault(0, 0.0), 1e-7);
        assertEquals(30 - quote.quotedCredits(), after.corporations().getFirst().liquidCapitalReserves(), 1e-7);
        assertEquals(1000, after.empires().getFirst().treasuryCredits()); assertEquals(quote.quotedCredits(), sales(after), 1e-7);
        assertMaterialsSpent(initial, after, initial.fleets().getFirst().ships().getFirst());
        assertEquals(initial.shipDesigns(), after.shipDesigns());
    }

    @Test void unfinishedRepairsResumeAfterReloadAndDepartureStopsFurtherCharges() throws Exception {
        var partial = BaseRepairProcessor.advanceDay(world(fleet("fleet", ship("target", "owner", 1000, Map.of(0, 70.0)))));
        var manager = new SaveGameManager(directory); var file = directory.resolve("base-repair.scsave").toFile();
        manager.save(file, partial, 1, "2027-01-01T08:00:00"); var restored = manager.load(file).toGameState(0, "RUNNING");
        var completed = BaseRepairProcessor.advanceDay(restored); var expected = BaseRepairProcessor.advanceDay(partial);
        assertEquals(expected.fleets(), completed.fleets()); assertEquals(expected.empires(), completed.empires());
        assertEquals(expected.commercialHubs(), completed.commercialHubs()); assertEquals(expected.marketAccounts(), completed.marketAccounts());
        var departed = restored.withFleets(List.of(restored.fleets().getFirst().withLocation(FleetLocation.at(FleetLocation.Site.orbit("earth")))));
        var after = BaseRepairProcessor.advanceDay(departed);
        assertEquals(departed.fleets(), after.fleets()); assertEquals(departed.empires(), after.empires()); assertEquals(departed.marketAccounts(), after.marketAccounts());
    }

    @Test void engineFleetPhaseRetainsBothRepairResultsAndPaidEconomyState() throws Exception {
        var initial = world(fleet("fleet", ship("target", "owner", 1000, Map.of(0, 10.0))));
        var quote = FleetRepairStatus.inspect(initial, initial.fleets().getFirst()).base();
        var engine = new SpaceConquestEngine(); engine.applyGameState(initial);
        // Exercise the real fleet phase without introducing unrelated economic fixture balancing.
        var phase = SpaceConquestEngine.class.getDeclaredMethod("updateFleets"); phase.setAccessible(true); phase.invoke(engine);
        var after = engine.getGameState();
        assertEquals(10 - quote.quotedPoints(), find(after, "target").moduleDamage().damageByMount().getOrDefault(0, 0.0), 1e-7);
        assertEquals(1000 - quote.quotedCredits(), after.empires().getFirst().treasuryCredits(), 1e-7);
        assertMaterialsSpent(initial, after, initial.fleets().getFirst().ships().getFirst());
    }

    @Test void sharedTurnQueueSettlesHullRepairMaterials() {
        var initial = world(fleet("fleet", ship("target", "owner", 999, Map.of())));
        var purchases = MarketPurchaseQueue.openFor(initial);

        var after = BaseRepairProcessor.advanceDay(initial, purchases);
        var settlement = purchases.finish();

        assertEquals(1000, find(after, "target").currentHullHealth());
        assertEquals(1, settlement.receipts().size());
        assertEquals("steel", settlement.receipts().getFirst().resourceId());
        assertEquals(1, settlement.receipts().getFirst().purchasedKg(), 1e-9);
        assertEquals(9_999, stock(after, "steel"), 1e-9);
    }
    @Test void paidBaseRestoresUsefulGenerationBeforeSensorsAndFallsThroughWhenReactorMaterialRunsOut() {
        var modules = List.of(CombatModuleCatalog.GUN, SensorModuleCatalog.BASIC, ShipComponentCatalog.FISSION_REACTOR_ID);
        var p = ShipPowerProfile.capture(modules.stream().map(ShipComponentCatalog::module).toList());
        var design = new ShipDesign("design", "Electrical", "owner", ShipRole.COMBAT_SHIP, "steel", modules,
                "steel", 0, 1000, 1000, 1000, 100, 1, 0, 1000, true, false, ShipManufacturingProfile.baseline(), p);
        var target = ship("target", "owner", 1000, Map.of(0, 10.0, 1, 50.0, 2, 100.0))
                .withPowerState(new ShipPowerState(Map.of("refined_uranium", 1.0), "rp1", "uranium", 0,
                        false, 1, 1, 0, 0, 0, 0, 0));
        var initial = world(fleet("fleet", target)).withShipDesigns(List.of(design));
        var originalStation = initial.orbitalStations().getFirst();
        var stationModules = new ArrayList<>(originalStation.modules());
        var workshop = BaseRepairCatalog.module();
        stationModules.add(new StationModule("repair_workshop_2", workshop.name(), workshop.type(), workshop.slotSize(),
                workshop.dryMassKg(), workshop.powerDrawKw(), workshop.powerOutputKw(), Map.of(),
                workshop.workforceProfessionId(), workshop.requiredWorkers(), workshop.isOnline()).withPayroll(2, 0));
        var expandedStation = new OrbitalStation(originalStation.id(), originalStation.name(), originalStation.systemId(),
                originalStation.planetOrbitId(), originalStation.ownerEntityId(), originalStation.ownershipType(),
                originalStation.totalSlots(), stationModules, originalStation.storedCargoKg(), 100, 100,
                originalStation.currentShieldHealth(), originalStation.maxShieldHealth(),
                originalStation.currentHullHealth(), originalStation.maxHullHealth(), originalStation.armorMaterialId(),
                originalStation.armorThicknessCm(), originalStation.isOperational());
        initial = initial.withOrbitalStations(List.of(expandedStation));
        var reactorRecipe = ShipComponentCatalog.module(ShipComponentCatalog.FISSION_REACTOR_ID).materialCostsKg();
        String scarceMaterial = reactorRecipe.entrySet().stream()
                .max(Map.Entry.comparingByValue()).orElseThrow().getKey();
        var hub = initial.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
        var order = orders.get(scarceMaterial);
        orders.put(scarceMaterial, new MarketOrder(scarceMaterial, 875, order.demandKg(),
                order.pricePerKg(), order.shortcomingScore()));
        initial = initial.withCommercialHubs(List.of(hub.withInventory(0, hub.currentStoredWeightKg(), orders)));
        var status = FleetRepairStatus.inspect(initial, initial.fleets().getFirst());
        assertEquals("Fission reactor tier 2", status.ships().getFirst().mounts().getFirst().name());
        assertEquals(875 * ShipModuleDamage.DURABILITY / reactorRecipe.get(scarceMaterial), status.base().quotedPoints(), 1e-9);
        var after = BaseRepairProcessor.advanceDay(initial); var repaired = find(after, "target");
        double reactorPoints = status.base().quotedPoints();
        assertEquals(100 - reactorPoints, repaired.moduleDamage().damageByMount().get(2), 1e-9);
        assertTrue(repaired.moduleDamage().damageByMount().getOrDefault(1, 0.0) < 50);
        assertTrue(repaired.moduleDamage().damageByMount().getOrDefault(0, 0.0) < 10);
        assertMaterialsSpent(initial, after, target);
        assertEquals(1000 - sales(after), after.empires().getFirst().treasuryCredits(), 1e-7);
        assertEquals(target.powerState(), repaired.powerState());
        assertEquals(100, target.moduleDamage().damageByMount().get(2));
    }
}
