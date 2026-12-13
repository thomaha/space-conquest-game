package com.spaceconquest.control;

import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.ship.*;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ShipRefitQuoteTest {
    @TempDir Path directory;
    GameState world() throws Exception {
        var known = new ArrayList<String>();
        for (var technology : DataModelLoader.loadTechnologies()) {
            known.add(technology.id());
            technology.applications().forEach(app -> known.add(app.id()));
        }
        var knowledge = com.spaceconquest.engine.technology.DevelopmentKnowledge.empty();
        for (String id : known) knowledge = knowledge.learn("owner", id, 10);
        var state = new SensorModuleTest().world(known).toBuilder().developmentKnowledge(knowledge).build();
        var sourceBlueprint = design(state, "old", modules(), 30, List.of());
        var sourceEvaluation = ShipBlueprintFactory.resolveForConstruction(state, sourceBlueprint, "built_equipment_old");
        assertTrue(sourceEvaluation.valid(), sourceEvaluation.errors().toString());
        var source = sourceEvaluation.design();
        assertEquals(0, source.powerProfile().serviceLoadsKw().getOrDefault(ShipServicePower.SENSORS, 0.0));
        var types = new ArrayList<>(sourceBlueprint.equippedModuleIds()); types.set(types.indexOf(CombatModuleCatalog.GUN), CombatModuleCatalog.LASER);
        var target = design(state, "laser", types, 30, sourceBlueprint.assembly().identities());
        var yard = state.orbitalStations().getFirst();
        var yardModules = new ArrayList<StationModule>();
        for (var module : yard.modules()) yardModules.add(ShipyardTechnology.yard(module.type()) == null ? module
                : module.withPayroll(ShipyardWorkCapacity.requiredWorkers(module), 300));
        yardModules.add(ShipyardTechnology.stationModuleTemplate("small_cargo_hangar").module().withPayroll(2, 300));
        yard = new OrbitalStation(yard.id(), yard.name(), yard.systemId(), yard.planetOrbitId(), yard.ownerEntityId(), yard.ownershipType(), yard.totalSlots(), yardModules,
                Map.of(), 100, 0, 0, 0, 100, 100, "steel", 0, true);
        var stock = new HashMap<String, MarketOrder>(); DataModelLoader.loadMaterials().forEach(material -> stock.put(material.id(), new MarketOrder(material.id(), 1000000, 0, 1, 0)));
        var ship = new ShipInstance("ship", source.id(), "owner", 800, 0, 0, Map.of()).withPowerState(ShipPowerState.empty())
                .withModuleDamage(new ShipModuleDamage(Map.of(batteryIndex(source), 50.0)));
        return state.toBuilder().orbitalStations(List.of(yard)).shipDesigns(List.of(source, target)).commercialHubs(List.of(new CommercialHub("hub", "yard", 0, 10000000, 10000000, 10, stock)))
                .fleets(List.of(new Fleet("fleet", "Fleet", "owner", "sol", "", 0, 0, 0, false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.docked("yard"))))).build();
    }
    private List<String> modules() { var result = new ArrayList<>(ShipComponentCatalog.workbenchModules("mod_chemical_rocket", false)); result.add(CombatModuleCatalog.GUN); return result; }
    private int batteryIndex(ShipDesign design) {
        for (int index = 0; index < design.equippedModuleIds().size(); index++)
            if (ShipApplicationProduction.blueprintModuleId(design.equippedModuleIds().get(index))
                    .equals(ShipComponentCatalog.BATTERY_ID)) return index;
        return -1;
    }
    private int moduleIndex(ShipDesign design, String blueprintId) {
        for (int index = 0; index < design.equippedModuleIds().size(); index++)
            if (Objects.equals(ShipApplicationProduction.blueprintModuleId(design.equippedModuleIds().get(index)), blueprintId)) return index;
        return -1;
    }
    @Test void remoteWaitChoiceQueuesAtTheYardAfterArrival() throws Exception {
        var state = world(); var home = state.empires().getFirst();
        var systems = new ArrayList<>(state.solarSystems());
        systems.add(new SolarSystem("remote-system", "Remote system", "", .001, 0, 0, 1, 1, "Yellow", List.of(), List.of()));
        var empire = new Empire(home.id(), home.name(), home.raceId(), home.societyStructure(), home.treasuryCredits(), home.corporateTaxRate(),
                java.util.stream.Stream.concat(home.controlledSystemIds().stream(), java.util.stream.Stream.of("remote-system")).distinct().toList(),
                home.ministries(), home.systemGovernorAssignments(), home.unlockedTechIds(), home.activeShipDesignIds());
        var localYard = state.orbitalStations().getFirst();
        var remoteYard = new OrbitalStation("remote-yard", "Remote yard", "remote-system", "", "owner", "PUBLIC_STATE",
                localYard.totalSlots(), localYard.modules(), Map.of(), 100, 0, 0, 0, 100, 100, "steel", 0, true);
        var fleet = state.fleets().getFirst(); var ships = new ArrayList<>(fleet.ships());
        ships.add(new ShipInstance("ship-two", ships.getFirst().designId(), "owner", 800, 0, 0, Map.of()).withPowerState(ShipPowerState.empty()));
        var atYard = new Fleet(fleet.id(), fleet.name(), fleet.ownerEntityId(), "remote-system", "", 0, 0, 0,
                false, "PASSIVE", ships, FleetLocation.at(FleetLocation.Site.docked("remote-yard")));
        var emptyStock = state.commercialHubs().getFirst().activeOrders().entrySet().stream().collect(
                java.util.stream.Collectors.toMap(Map.Entry::getKey, entry -> new MarketOrder(entry.getKey(), 0, 0,
                        entry.getValue().pricePerKg(), 0)));
        var remoteHub = new CommercialHub("remote-hub", "remote-yard", 0, 10000000, 0, 10, emptyStock);
        var intent = new ShipyardTravelIntent("owner", "fleet", "remote-system", FleetLocation.Kind.DOCKED,
                "remote-yard", "ship", "laser", true, ShipyardTravelIntent.RefitPolicy.WAIT_FOR_REQUESTED);
        state = state.toBuilder().empires(List.of(empire)).solarSystems(systems).orbitalStations(List.of(localYard, remoteYard))
                .fleets(List.of(atYard)).commercialHubs(List.of(state.commercialHubs().getFirst(), remoteHub))
                .shipyardLedger(state.shipyardLedger().travelIntent("fleet", intent)).build();
        var quote = ShipRefitQuote.inspectRequested(state, "owner", "ship", "laser");
        assertTrue(quote.canWaitForStock(), quote.blockers().toString());

        var file = directory.resolve("remote-refit.scsave").toFile(); var saves = new SaveGameManager(directory);
        saves.save(file, state, 1, GameClock.START_TIME.plusDays(state.turn()).toString());
        state = saves.load(file).toGameState(state.turn(), state.status());
        assertEquals(intent, state.shipyardLedger().travelIntents().get("fleet"));

        var resumed = new ResumeShipyardTravelCommand("fleet").apply(state);
        assertFalse(resumed.shipyardLedger().travelIntents().containsKey("fleet"));
        assertEquals(2, resumed.shipConstructionOrders().size());
        assertEquals("remote-yard", resumed.shipConstructionOrders().getFirst().yardBodyId());
        assertNotNull(resumed.shipConstructionOrders().getFirst().refit());
    }
    @Test void completedRemoteYardApproachClearsItsSavedTravelIntent() throws Exception {
        var state = world();
        var intent = new ShipyardTravelIntent("owner", "fleet", "sol", FleetLocation.Kind.DOCKED, "yard");
        state = state.toBuilder().shipyardLedger(state.shipyardLedger().travelIntent("fleet", intent)).build();
        var resume = new ResumeShipyardTravelCommand("fleet");

        assertTrue(resume.validate(state));
        assertFalse(resume.apply(state).shipyardLedger().travelIntents().containsKey("fleet"));
    }
    @Test void destroyedRemoteYardClearsItsSavedTravelIntentAfterArrival() throws Exception {
        var state = world(); var fleet = state.fleets().getFirst();
        var arrived = new Fleet(fleet.id(), fleet.name(), fleet.ownerEntityId(), fleet.currentSystemId(), "", 0, 0, 0,
                false, fleet.fleetStance(), fleet.ships(), FleetLocation.at(FleetLocation.Site.deepSpace()));
        var intent = new ShipyardTravelIntent("owner", "fleet", fleet.currentSystemId(),
                FleetLocation.Kind.DOCKED, "destroyed-yard");
        state = state.toBuilder().fleets(List.of(arrived)).orbitalStations(List.of())
                .shipyardLedger(state.shipyardLedger().travelIntent("fleet", intent)).build();
        var resume = new ResumeShipyardTravelCommand("fleet");

        assertTrue(resume.validate(state));
        var resumed = resume.apply(state);
        assertFalse(resumed.shipyardLedger().travelIntents().containsKey("fleet"));
        assertEquals(FleetLocation.Site.deepSpace(), resumed.fleets().getFirst().location().current());
    }
    @Test void destroyedIndividualRefitTargetClearsIntentWithoutStoppingItsSurvivingFleet() throws Exception {
        var state = world(); var original = state.fleets().getFirst();
        var destroyed = new ShipInstance("destroyed-ship", "design", "owner", 0, 0, 0, Map.of());
        var survivor = new ShipInstance("survivor", "design", "owner", 100, 0, 0, Map.of());
        var fleet = new Fleet(original.id(), original.name(), original.ownerEntityId(), original.currentSystemId(), "",
                0, 0, 0, false, original.fleetStance(), List.of(destroyed, survivor),
                FleetLocation.at(FleetLocation.Site.docked("yard")));
        var intent = new ShipyardTravelIntent("owner", fleet.id(), fleet.currentSystemId(),
                FleetLocation.Kind.DOCKED, "yard", destroyed.id(), "laser", false,
                ShipyardTravelIntent.RefitPolicy.BEST_AVAILABLE);
        state = state.toBuilder().fleets(List.of(fleet))
                .shipyardLedger(state.shipyardLedger().travelIntent(fleet.id(), intent)).build();
        var resume = new ResumeShipyardTravelCommand(fleet.id());

        assertTrue(resume.validate(state));
        var resumed = resume.apply(state);
        assertFalse(resumed.shipyardLedger().travelIntents().containsKey(fleet.id()));
        assertEquals(fleet, resumed.fleets().getFirst());
        assertTrue(resumed.shipConstructionOrders().isEmpty());
    }
    @Test void capturedFleetClearsItsFormerOwnersSavedRefitInstruction() throws Exception {
        var state = world(); var original = state.fleets().getFirst();
        var captured = new Fleet(original.id(), original.name(), "captor", original.currentSystemId(), "",
                original.coordinateX(), original.coordinateY(), 0, false, original.fleetStance(), original.ships(),
                FleetLocation.at(FleetLocation.Site.docked("yard")));
        var intent = new ShipyardTravelIntent("owner", captured.id(), captured.currentSystemId(),
                FleetLocation.Kind.DOCKED, "yard", captured.ships().getFirst().id(), "laser", false,
                ShipyardTravelIntent.RefitPolicy.BEST_AVAILABLE);
        state = state.toBuilder().fleets(List.of(captured))
                .shipyardLedger(state.shipyardLedger().travelIntent(captured.id(), intent)).build();
        var resume = new ResumeShipyardTravelCommand(captured.id());

        assertTrue(resume.validate(state));
        var resumed = resume.apply(state);
        assertFalse(resumed.shipyardLedger().travelIntents().containsKey(captured.id()));
        assertEquals(captured, resumed.fleets().getFirst());
        assertTrue(resumed.shipConstructionOrders().isEmpty());
    }
    @Test void ownerCanCancelSavedRefitPlanWithoutChangingFleetTravelState() throws Exception {
        var state = world(); var fleet = state.fleets().getFirst();
        var intent = new ShipyardTravelIntent("owner", fleet.id(), fleet.currentSystemId(),
                FleetLocation.Kind.DOCKED, "yard", fleet.ships().getFirst().id(), "laser", false,
                ShipyardTravelIntent.RefitPolicy.WAIT_FOR_REQUESTED);
        state = state.toBuilder().shipyardLedger(state.shipyardLedger().travelIntent(fleet.id(), intent)).build();
        var cancel = new CancelShipyardTravelIntentCommand("owner", fleet.id());

        assertTrue(cancel.validate(state));
        assertFalse(new CancelShipyardTravelIntentCommand("other-owner", fleet.id()).validate(state));
        var cancelled = cancel.apply(state);
        assertFalse(cancelled.shipyardLedger().travelIntents().containsKey(fleet.id()));
        assertEquals(fleet, cancelled.fleets().getFirst());
    }
    @Test void independentShipClearsItsSavedTravelIntentAtTheDestinationYard() throws Exception {
        var state = world(); var fleet = state.fleets().getFirst();
        var independent = new IndependentShip(fleet.ships().getFirst(), fleet.currentSystemId(),
                fleet.coordinateX(), fleet.coordinateY(), fleet.location(), fleet.combatTargetSubsystem(), fleet.fuelPolicy());
        String proxyId = IndependentShip.FLEET_PROXY_PREFIX + independent.id();
        var intent = new ShipyardTravelIntent("owner", proxyId, "sol", FleetLocation.Kind.DOCKED, "yard");
        state = state.toBuilder().fleets(List.of()).independentShips(List.of(independent))
                .shipyardLedger(state.shipyardLedger().travelIntent(proxyId, intent)).build();
        var resume = new ResumeShipyardTravelCommand(proxyId);

        assertTrue(resume.validate(state));
        assertFalse(resume.apply(state).shipyardLedger().travelIntents().containsKey(proxyId));
    }
    private ShipDesign design(GameState state, String id, List<String> modules, int capacity, List<String> identities) {
        var result = ShipBlueprintFactory.evaluate(state, new ShipDesignSpecification(id, id, "owner", ShipRole.COMBAT_SHIP,
                HullTechnology.baselineStructuralMaterialId(), modules,
                com.spaceconquest.engine.ArmorRating.defaultMaterialId(), .5, capacity, identities));
        assertTrue(result.valid(), result.errors().toString()); return result.design();
    }
    private GameState add(GameState state, ShipDesign design) { var designs = new ArrayList<>(state.shipDesigns()); designs.add(design); return state.withShipDesigns(designs); }
    @Test void weaponReplacementBuysOnlyNewEquipmentAndKeepsDamageWithoutSpendingTheQuote() throws Exception {
        var state = world(); double cash = state.empires().getFirst().treasuryCredits(); var stock = state.commercialHubs().getFirst().activeOrders(); var ship = state.fleets().getFirst().ships().getFirst();
        var quote = ShipRefitQuote.inspect(state, "owner", "ship", "laser"); assertTrue(quote.ready(), quote.blockers().toString());
        var change = quote.comparison().components().stream().filter(item -> item.kind() == ShipModelComparison.Kind.REPLACED).findFirst().orElseThrow();
        assertEquals(change.target().production().materialsKg(), quote.comparison().total().materialsKg());
        assertEquals(0, quote.comparison().structure().workHours()); assertEquals(0, quote.comparison().armor().workHours());
        var hub = state.commercialHubs().getFirst();
        double expectedMaterialsCost = quote.comparison().total().materialsKg().entrySet().stream().mapToDouble(entry -> {
            var order = hub.activeOrders().get(entry.getKey());
            return entry.getValue() * com.spaceconquest.engine.market.MarketTariffPolicy.quote(
                    state, hub, "owner", order.pricePerKg()).totalPricePerKg();
        }).sum();
        assertEquals(expectedMaterialsCost, quote.materialCostCredits(), 1e-6);
        int battery = batteryIndex(state.shipDesigns().getLast()); assertEquals(.5, quote.retainedDamage().condition(battery));
        assertEquals(cash, state.empires().getFirst().treasuryCredits()); assertEquals(stock, state.commercialHubs().getFirst().activeOrders());
        assertEquals(ship, state.fleets().getFirst().ships().getFirst()); assertTrue(state.shipConstructionOrders().isEmpty());
    }
    @Test void refitSelectsTheHighestGradeCombinationStockedAtItsCurrentDock() throws Exception {
        var state = world();
        var base = design(state, "older-family", modules(), 30, List.of());
        var olderEquipment = ShipBlueprintFactory.resolveForRefit(state, base, "built_equipment_older", base.equippedModuleIds());
        assertTrue(olderEquipment.valid(), olderEquipment.errors().toString());
        var oldShip = state.fleets().getFirst().ships().getFirst();
        oldShip = new ShipInstance(oldShip.id(), olderEquipment.design().id(), oldShip.ownerEntityId(), oldShip.currentHullHealth(),
                oldShip.currentShieldHealth(), 0, oldShip.storedCargoKg(), oldShip.passengerCount(), oldShip.passengerRaceId(),
                oldShip.transitMode(), oldShip.powerState(), oldShip.supplyState(), oldShip.moduleDamage(), oldShip.oreInventory());
        var fleet = state.fleets().getFirst().withShips(List.of(oldShip));
        var hub = state.commercialHubs().getFirst();
        var materialGrades = DataModelLoader.loadMaterials().stream()
                .collect(java.util.stream.Collectors.toMap(Material::id, Material::grade));
        var gradeThreeStock = hub.activeOrders().entrySet().stream().filter(entry -> {
            int grade = materialGrades.getOrDefault(entry.getKey(), 0);
            return grade <= 1 || grade == 3;
        }).collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        var stockedHub = new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(), hub.storageCapacityKg(),
                hub.currentStoredWeightKg(), hub.logisticsRangeUnits(), gradeThreeStock, hub.stockTargets(), hub.stockHistory(),
                hub.reservedTradeFuel(), hub.transactionProfitMarginRate());
        state = state.withShipDesigns(List.of(olderEquipment.design(), state.shipDesigns().getLast()))
                .withFleets(List.of(fleet)).withCommercialHubs(List.of(stockedHub));

        var quote = ShipRefitQuote.inspect(state, "owner", "ship", "laser");
        assertTrue(quote.ready(), quote.blockers().toString());
        for (String moduleId : quote.resolvedTargetDesign().equippedModuleIds()) {
            var module = ShipApplicationProduction.technologyModule(moduleId);
            if (module != null && module.manufacturingGrade() > 1)
                assertEquals(3, module.manufacturingGrade(), moduleId + " should use the best grade stocked at the dock");
        }
        var command = new QueueShipRefitCommand("owner", "ship", "laser");
        assertTrue(command.validate(state));
        var queued = command.apply(state);
        var order = queued.shipConstructionOrders().getFirst();
        var captured = queued.shipDesigns().stream().filter(model -> order.designId().equals(model.id())).findFirst().orElseThrow();
        assertEquals(quote.resolvedTargetDesign().equippedModuleIds(), captured.equippedModuleIds());
        assertEquals(quote.comparison().total().materialsKg(), order.requiredMaterialsKg());

        var requested = ShipRefitQuote.inspectRequested(state, "owner", "ship", "laser");
        assertTrue(requested.canWaitForStock(), requested.blockers().toString());
        var waitForRequested = new QueueShipRefitCommand("owner", "ship", "laser",
                QueueShipRefitCommand.StockPolicy.WAIT_FOR_REQUESTED);
        assertTrue(waitForRequested.validate(state));
        var waiting = waitForRequested.apply(state);
        var waitingOrder = waiting.shipConstructionOrders().getFirst();
        var requestedDesign = waiting.shipDesigns().stream()
                .filter(model -> waitingOrder.designId().equals(model.id())).findFirst().orElseThrow();
        assertEquals(requested.resolvedTargetDesign().equippedModuleIds(), requestedDesign.equippedModuleIds());
    }
    @Test void savedRemoteBestAvailableChoiceUsesStockedEquipmentAtArrival() throws Exception {
        var state = world();
        var autonomousModules = new ArrayList<>(modules());
        autonomousModules.add("mod_uncrewed_control_module");
        var base = design(state, "older-remote-family", autonomousModules, 30, List.of());
        var older = ShipBlueprintFactory.resolveForRefit(state, base, "built_equipment_remote_older", base.equippedModuleIds());
        assertTrue(older.valid(), older.errors().toString());
        var targetModules = new ArrayList<>(base.equippedModuleIds());
        targetModules.set(targetModules.indexOf(CombatModuleCatalog.GUN), CombatModuleCatalog.LASER);
        var target = design(state, "laser-remote-family", targetModules, 30, older.design().assembly().identities());
        var oldShip = state.fleets().getFirst().ships().getFirst();
        oldShip = new ShipInstance(oldShip.id(), older.design().id(), oldShip.ownerEntityId(), oldShip.currentHullHealth(),
                oldShip.currentShieldHealth(), 0, oldShip.storedCargoKg(), oldShip.passengerCount(), oldShip.passengerRaceId(),
                oldShip.transitMode(), oldShip.powerState(), oldShip.supplyState(), oldShip.moduleDamage(), oldShip.oreInventory());
        var localYard = state.orbitalStations().getFirst();
        var remoteYard = new OrbitalStation("remote-yard", "Remote yard", "remote-system", "", "owner", "PUBLIC_STATE",
                localYard.totalSlots(), localYard.modules(), Map.of(), 100, 0, 0, 0, 100, 100, "steel", 0, true);
        var fleet = state.fleets().getFirst();
        var remoteFleet = new Fleet(fleet.id(), fleet.name(), fleet.ownerEntityId(), "remote-system", "", 0, 0, 0,
                false, "PASSIVE", List.of(oldShip), FleetLocation.at(FleetLocation.Site.docked("remote-yard")));
        var hub = state.commercialHubs().getFirst();
        var grades = DataModelLoader.loadMaterials().stream().collect(java.util.stream.Collectors.toMap(Material::id, Material::grade));
        var available = hub.activeOrders().entrySet().stream().filter(entry -> grades.getOrDefault(entry.getKey(), 0) <= 1
                || grades.getOrDefault(entry.getKey(), 0) == 3)
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        var remoteHub = new CommercialHub("remote-hub", "remote-yard", hub.transactionTariffRate(), hub.storageCapacityKg(),
                hub.currentStoredWeightKg(), hub.logisticsRangeUnits(), available, hub.stockTargets(), hub.stockHistory(),
                hub.reservedTradeFuel(), hub.transactionProfitMarginRate());
        var empire = state.empires().getFirst();
        var expandedEmpire = new Empire(empire.id(), empire.name(), empire.raceId(), empire.societyStructure(), empire.treasuryCredits(),
                empire.corporateTaxRate(), java.util.stream.Stream.concat(empire.controlledSystemIds().stream(), java.util.stream.Stream.of("remote-system")).distinct().toList(),
                empire.ministries(), empire.systemGovernorAssignments(), empire.unlockedTechIds(), empire.activeShipDesignIds());
        var systems = new ArrayList<>(state.solarSystems());
        systems.add(new SolarSystem("remote-system", "Remote system", "", .001, 0, 0, 1, 1, "Yellow", List.of(), List.of()));
        var intent = new ShipyardTravelIntent("owner", "fleet", "remote-system", FleetLocation.Kind.DOCKED, "remote-yard",
                "ship", target.id(), false, ShipyardTravelIntent.RefitPolicy.BEST_AVAILABLE);
        state = state.toBuilder().empires(List.of(expandedEmpire)).solarSystems(systems).orbitalStations(List.of(localYard, remoteYard))
                .shipDesigns(List.of(older.design(), target)).fleets(List.of(remoteFleet))
                .commercialHubs(List.of(hub, remoteHub)).shipyardLedger(state.shipyardLedger().travelIntent("fleet", intent)).build();

        assertFalse(com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(state, remoteFleet));
        var expected = ShipRefitQuote.inspect(state, "owner", "ship", target.id());
        assertTrue(expected.ready(), expected.blockers().toString());
        var unavailable = remoteHub.activeOrders().entrySet().stream().collect(java.util.stream.Collectors.toMap(
                Map.Entry::getKey, entry -> new MarketOrder(entry.getKey(), 0, 0,
                        entry.getValue().pricePerKg(), 0)));
        var emptyRemoteHub = new CommercialHub("remote-hub", "remote-yard", remoteHub.transactionTariffRate(),
                remoteHub.storageCapacityKg(), 0, remoteHub.logisticsRangeUnits(), unavailable);
        var noStock = state.toBuilder().commercialHubs(List.of(hub, emptyRemoteHub)).build();
        var stillTravelling = new ResumeShipyardTravelCommand("fleet").apply(noStock);
        assertTrue(stillTravelling.shipyardLedger().travelIntents().containsKey("fleet"),
                "The selected best-available refit remains pending if no complete bill is stocked at arrival");
        assertTrue(stillTravelling.shipyardLedger().travelIntents().get("fleet").arrivalAttempted());
        var arrivalSave = directory.resolve("arrival-refit-pending.scsave").toFile();
        var saveManager = new SaveGameManager(directory);
        saveManager.save(arrivalSave, stillTravelling, 1,
                GameClock.START_TIME.plusDays(stillTravelling.turn()).toString());
        var reloaded = saveManager.load(arrivalSave).toGameState(stillTravelling.turn(), stillTravelling.status());
        assertTrue(reloaded.shipyardLedger().travelIntents().get("fleet").arrivalAttempted());
        var automaticRetry = new ResumeShipyardTravelCommand("fleet");
        assertFalse(automaticRetry.validate(reloaded), "A failed arrival quote should not run again each simulation tick after reload");
        var unavailableReview = new ResolveArrivedShipyardRefitCommand("owner", "fleet", "ship", target.id(), false,
                QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE);
        assertFalse(unavailableReview.validate(reloaded));
        assertTrue(unavailableReview.apply(reloaded).shipyardLedger().travelIntents().containsKey("fleet"));
        assertFalse(new ResolveArrivedShipyardRefitCommand("other-owner", "fleet", "ship", target.id(), false,
                QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE).validate(reloaded));
        assertFalse(new ResolveArrivedShipyardRefitCommand(null, "fleet", "ship", target.id(), false,
                QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE).validate(reloaded));

        var staffedCommand = new StationModule("command", "Command module", StationModule.TYPE_CONTROL,
                1, 100, 0, 0, Map.of(), "technician", 1, true).withPayroll(1, 0);
        var staffedYard = remoteYard.withCombatState(remoteYard.currentHullHealth(), remoteYard.currentShieldHealth(),
                remoteYard.storedCargoKg(), java.util.stream.Stream.concat(remoteYard.modules().stream(),
                        java.util.stream.Stream.of(staffedCommand)).toList())
                .withPopulations(List.of(new Population("human", Map.of(25, 2L))));
        var stockedAgain = reloaded.toBuilder().orbitalStations(List.of(localYard, staffedYard))
                .commercialHubs(List.of(hub, remoteHub)).build();
        assertTrue(com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(
                stockedAgain, stockedAgain.fleets().getFirst()));
        var reviewed = new ResolveArrivedShipyardRefitCommand("owner", "fleet", "ship", target.id(), false,
                QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE).apply(stockedAgain);
        assertFalse(reviewed.shipyardLedger().travelIntents().containsKey("fleet"),
                "A reviewed choice clears the stale saved destination when the new refit is accepted");
        assertEquals(1, reviewed.shipConstructionOrders().size());

        var arrivalResume = new ResumeShipyardTravelCommand("fleet");
        assertTrue(arrivalResume.validate(state), "The saved refit order remains executable without a live command link");
        var resumed = arrivalResume.apply(state);
        assertFalse(resumed.shipyardLedger().travelIntents().containsKey("fleet"));
        assertEquals(1, resumed.shipConstructionOrders().size());
        var order = resumed.shipConstructionOrders().getFirst();
        var captured = resumed.shipDesigns().stream().filter(model -> order.designId().equals(model.id())).findFirst().orElseThrow();
        assertEquals(expected.resolvedTargetDesign().equippedModuleIds(), captured.equippedModuleIds());
        for (String moduleId : captured.equippedModuleIds()) {
            var module = ShipApplicationProduction.technologyModule(moduleId);
            if (module != null && module.manufacturingGrade() > 1)
                assertEquals(3, module.manufacturingGrade(), moduleId + " should use the highest stocked remote grade");
        }
    }
    @Test void aShipCanBeRefittedInsideItsCivilianHangar() throws Exception {
        var state = world();
        var station = state.orbitalStations().getFirst();
        var hangar = ShipyardTechnology.stationModuleTemplate("small_cargo_hangar").module()
                .withPayroll(2, 0);
        var hangarStation = new OrbitalStation(station.id(), station.name(), station.systemId(), station.planetOrbitId(),
                station.ownerEntityId(), station.ownershipType(), station.totalSlots(), List.of(hangar), station.storedCargoKg(),
                station.currentPowerGenerationKw(), station.currentPowerDemandKw(), station.currentShieldHealth(),
                station.maxShieldHealth(), station.currentHullHealth(), station.maxHullHealth(), station.armorMaterialId(),
                station.armorThicknessCm(), station.isOperational(), station.populations(), station.parkingAltitudeKm(),
                station.orbitalPhaseRadians(), station.storedOreInventory(), station.storedFuelKg(), station.fuelPreservation());
        state = state.toBuilder().orbitalStations(List.of(hangarStation)).build();
        var quote = ShipRefitQuote.inspect(state, "owner", "ship", "laser");
        assertTrue(quote.ready(), quote.blockers().toString());
        assertTrue(quote.workDays() > 0);
        var queued = new QueueShipRefitCommand("owner", "ship", "laser").apply(state);
        assertEquals(1, queued.shipConstructionOrders().size());
    }
    @Test void disconnectedAutonomousShipCannotReceiveANewDirectRefitOrder() throws Exception {
        var state = world();
        var modules = new ArrayList<>(modules());
        modules.add("mod_uncrewed_control_module");
        var sourceBlueprint = design(state, "autonomous-source", modules, 30, List.of());
        var source = ShipBlueprintFactory.resolveForConstruction(state, sourceBlueprint, "built_autonomous_source");
        assertTrue(source.valid(), source.errors().toString());
        var targetModules = new ArrayList<>(modules);
        targetModules.set(targetModules.indexOf(CombatModuleCatalog.GUN), CombatModuleCatalog.LASER);
        var target = design(state, "autonomous-laser", targetModules, 30, sourceBlueprint.assembly().identities());
        var fleet = state.fleets().getFirst();
        var original = fleet.ships().getFirst();
        var autonomous = new ShipInstance(original.id(), source.design().id(), original.ownerEntityId(),
                original.currentHullHealth(), original.currentShieldHealth(), original.currentFuelKg(),
                original.storedCargoKg(), original.passengerCount(), original.passengerRaceId(), original.transitMode(),
                original.powerState(), original.supplyState(), original.moduleDamage(), original.oreInventory());
        state = state.toBuilder().shipDesigns(List.of(source.design(), target))
                .fleets(List.of(fleet.withShips(List.of(autonomous)))).build();
        assertFalse(com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(state,
                state.fleets().getFirst()));
        assertTrue(ShipRefitQuote.inspect(state, "owner", autonomous.id(), target.id()).ready());
        var command = new QueueShipRefitCommand("owner", autonomous.id(), target.id());
        var hub = state.commercialHubs().getFirst();
        var fundedHub = new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(),
                1_000_000_000_000.0, 0, hub.logisticsRangeUnits(), hub.activeOrders());
        state = state.withCommercialHubs(List.of(fundedHub))
                .withMarketAccounts(List.of(new com.spaceconquest.engine.economy.MarketAccount(hub.id(), 1_000_000_000_000.0)));
        assertTrue(ShipRetirementQuote.inspect(state, "owner", autonomous.id()).ready());
        var retirement = new QueueShipRetirementCommand("owner", autonomous.id());
        assertFalse(command.validate(state));
        assertEquals(state, command.apply(state));
        assertFalse(retirement.validate(state));
        assertEquals(state, retirement.apply(state));

        var secondShip = new ShipInstance("autonomous-two", source.design().id(), "owner", 800, 0, 0, Map.of())
                .withPowerState(ShipPowerState.empty());
        var multiShipFleet = state.fleets().getFirst().withShips(List.of(autonomous, secondShip));
        var fleetState = state.withFleets(List.of(multiShipFleet));
        var fleetRefit = new QueueFleetRefitCommand("owner", multiShipFleet.id(), target.id());
        assertFalse(fleetRefit.validate(fleetState));
        assertEquals(fleetState, fleetRefit.apply(fleetState));
    }
    @Test void fleetRefitQueuesEveryChangedShipAsSeparateYardWork() throws Exception {
        var state = world(); var fleet = state.fleets().getFirst(); var first = fleet.ships().getFirst();
        var second = new ShipInstance("ship-two", first.designId(), first.ownerEntityId(), first.currentHullHealth(),
                first.currentShieldHealth(), first.currentFuelKg(), first.storedCargoKg());
        state = state.withFleets(List.of(fleet.withShips(List.of(first, second))));
        var command = new QueueFleetRefitCommand("owner", fleet.id(), "laser");
        assertTrue(command.validate(state));
        var queued = command.apply(state);
        assertEquals(2, queued.shipConstructionOrders().size());
        assertEquals(Set.of("ship", "ship-two"), queued.shipConstructionOrders().stream()
                .map(order -> order.refit().shipId()).collect(java.util.stream.Collectors.toSet()));
        assertEquals(2, queued.shipConstructionOrders().stream().map(order -> order.designId()).distinct().count());
    }
    @Test void remoteBaseQueuesTheRefitAndStartsTravelTogether() throws Exception {
        var state = world(); var yard = state.orbitalStations().getFirst();
        var routeModules = new ArrayList<>(modules()); routeModules.add(ShipComponentCatalog.BATTERY_ID);
        var sourceBlueprint = design(state, "remote-old", routeModules, 30, List.of());
        var sourceEvaluation = ShipBlueprintFactory.resolveForConstruction(state, sourceBlueprint, "remote-built");
        assertTrue(sourceEvaluation.valid(), sourceEvaluation.errors().toString());
        var source = sourceEvaluation.design();
        var targetModules = new ArrayList<>(routeModules);
        targetModules.set(targetModules.indexOf(CombatModuleCatalog.GUN), CombatModuleCatalog.LASER);
        var target = design(state, "remote-laser", targetModules, 30, sourceBlueprint.assembly().identities());
        state = state.withShipDesigns(List.of(source, target));
        yard = new OrbitalStation(yard.id(), yard.name(), yard.systemId(), "", yard.ownerEntityId(), yard.ownershipType(),
                yard.totalSlots(), yard.modules(), yard.storedCargoKg(), yard.currentPowerGenerationKw(),
                yard.currentPowerDemandKw(), yard.currentShieldHealth(), yard.maxShieldHealth(), yard.currentHullHealth(),
                yard.maxHullHealth(), yard.armorMaterialId(), yard.armorThicknessCm(), yard.isOperational(),
                yard.populations(), yard.parkingAltitudeKm(), yard.orbitalPhaseRadians(), yard.storedOreInventory(),
                yard.storedFuelKg(), yard.fuelPreservation(), yard.structuralMaterialId(),
                yard.constructionMaterialSourcesKg(), yard.cabinAtmosphereByProfile());
        var secondYard = new OrbitalStation("yard2", "Second yard", yard.systemId(), "",
                yard.ownerEntityId(), yard.ownershipType(), yard.totalSlots(), yard.modules(), yard.storedCargoKg(),
                yard.currentPowerGenerationKw(), yard.currentPowerDemandKw(), yard.currentShieldHealth(),
                yard.maxShieldHealth(), yard.currentHullHealth(), yard.maxHullHealth(), yard.armorMaterialId(),
                yard.armorThicknessCm(), yard.isOperational(), yard.populations(), yard.parkingAltitudeKm(),
                yard.orbitalPhaseRadians() + .00001, yard.storedOreInventory(), yard.storedFuelKg(), yard.fuelPreservation(),
                yard.structuralMaterialId(), yard.constructionMaterialSourcesKg(), yard.cabinAtmosphereByProfile());
        var hub = state.commercialHubs().getFirst();
        var secondHub = new CommercialHub("hub2", "yard2", hub.transactionTariffRate(), hub.storageCapacityKg(),
                hub.currentStoredWeightKg(), hub.logisticsRangeUnits(), hub.activeOrders(), hub.stockTargets(),
                hub.stockHistory(), hub.reservedTradeFuel(), hub.transactionProfitMarginRate());
        double battery = source.powerProfile().batteryKwh();
        var travelingShip = new ShipInstance("ship", source.id(), "owner", 800, 0,
                source.fuelCapacityKg(), Map.of()).withPowerState(new ShipPowerState(Map.of(), "rp1", "uranium",
                battery, false, 1, 1, 0, 0, 0, 0, 0));
        var fleet = state.fleets().getFirst().withShips(List.of(travelingShip))
                .withFuelPolicy(new FleetFuelPolicy(0, 0, 0));
        state = state.withOrbitalStations(List.of(yard, secondYard)).withCommercialHubs(List.of(hub, secondHub))
                .withFleets(List.of(fleet));
        var command = new QueueAndRouteShipRefitCommand("owner", "fleet", "ship", "remote-laser",
                FleetLocation.Kind.DOCKED, "yard2", false, QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE);
        assertTrue(new MoveFleetLocalCommand("fleet", FleetLocation.Kind.DOCKED, "yard2").validate(state));
        var quote = ShipRefitQuote.inspectAtBase(state, "owner", "ship", "remote-laser",
                FleetLocation.Kind.DOCKED, "yard2", true);
        assertTrue(quote.ready(), quote.blockers().toString());
        assertTrue(command.validate(state));
        var routed = command.apply(state);
        assertEquals(FleetLocation.Site.docked("yard2"), routed.fleets().getFirst().location().destination());
        assertEquals("yard2", routed.shipConstructionOrders().getFirst().yardBodyId());
        assertEquals(source.id(), routed.fleets().getFirst().ships().getFirst().designId());

        var secondShip = new ShipInstance("ship-two", source.id(), "owner", 800, 0,
                source.fuelCapacityKg(), Map.of()).withPowerState(new ShipPowerState(Map.of(), "rp1", "uranium",
                battery, false, 1, 1, 0, 0, 0, 0, 0));
        var fleetState = state.withFleets(List.of(fleet.withShips(List.of(travelingShip, secondShip))));
        var fleetCommand = new QueueAndRouteShipRefitCommand("owner", "fleet", "ship", "remote-laser",
                FleetLocation.Kind.DOCKED, "yard2", true, QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE);
        assertTrue(fleetCommand.validate(fleetState));
        var fleetRouted = fleetCommand.apply(fleetState);
        assertEquals(2, fleetRouted.shipConstructionOrders().size());
        assertEquals(Set.of("ship", "ship-two"), fleetRouted.shipConstructionOrders().stream()
                .map(order -> order.refit().shipId()).collect(java.util.stream.Collectors.toSet()));
        assertEquals("yard2", fleetRouted.shipConstructionOrders().get(1).yardBodyId());

        var independent = new IndependentShip(travelingShip, "sol", fleet.coordinateX(), fleet.coordinateY(),
                fleet.location(), com.spaceconquest.engine.combat.TacticalCombatProcessor.TARGET_SUBSYSTEM_ALL,
                fleet.fuelPolicy());
        var independentState = state.toBuilder().fleets(List.of()).independentShips(List.of(independent)).build();
        var independentQuote = ShipRefitQuote.inspectAtBase(independentState, "owner", "ship", "remote-laser",
                FleetLocation.Kind.DOCKED, "yard2", true);
        assertTrue(independentQuote.ready(), independentQuote.blockers().toString());
        var independentCommand = new QueueAndRouteIndependentShipRefitCommand("owner", "ship", "remote-laser",
                FleetLocation.Kind.DOCKED, "yard2", QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE);
        assertTrue(independentCommand.validate(independentState));
        var independentRouted = independentCommand.apply(independentState);
        assertEquals(FleetLocation.Site.docked("yard2"), independentRouted.independentShips().getFirst().location().destination());
        assertEquals("yard2", independentRouted.shipConstructionOrders().getFirst().yardBodyId());

        var emptyDestinationHub = new CommercialHub("hub2", "yard2", hub.transactionTariffRate(),
                hub.storageCapacityKg(), 0, hub.logisticsRangeUnits(), Map.of());
        var waitingState = independentState.withCommercialHubs(List.of(hub, emptyDestinationHub));
        var waitQuote = ShipRefitQuote.inspectAtBase(waitingState, "owner", "ship", "remote-laser",
                FleetLocation.Kind.DOCKED, "yard2", false);
        assertTrue(waitQuote.canWaitForStock(), waitQuote.blockers().toString());
        var waitForStock = new QueueAndRouteIndependentShipRefitCommand("owner", "ship", "remote-laser",
                FleetLocation.Kind.DOCKED, "yard2", QueueShipRefitCommand.StockPolicy.WAIT_FOR_REQUESTED);
        assertTrue(waitForStock.validate(waitingState));
        var waiting = waitForStock.apply(waitingState);
        assertEquals(FleetLocation.Site.docked("yard2"), waiting.independentShips().getFirst().location().destination());
        assertEquals("yard2", waiting.shipConstructionOrders().getFirst().yardBodyId());
        assertFalse(waiting.shipConstructionOrders().getFirst().requiredMaterialsKg().isEmpty());
    }
    @Test void orbitalShipyardWithoutDockingServiceCannotRefitAStationedShip() throws Exception {
        var state = world(); var station = state.orbitalStations().getFirst();
        var withoutAccess = station.modules().stream().filter(module ->
                !module.type().equalsIgnoreCase(StationModule.TYPE_DOCKING_PORT)
                        && !module.type().equalsIgnoreCase(StationModule.TYPE_CIVILIAN_HANGAR)
                        && !module.type().equalsIgnoreCase(StationModule.TYPE_MILITARY_HANGAR)).toList();
        var inaccessible = new OrbitalStation(station.id(), station.name(), station.systemId(), station.planetOrbitId(),
                station.ownerEntityId(), station.ownershipType(), station.totalSlots(), withoutAccess, station.storedCargoKg(),
                station.currentPowerGenerationKw(), station.currentPowerDemandKw(), station.currentShieldHealth(),
                station.maxShieldHealth(), station.currentHullHealth(), station.maxHullHealth(), station.armorMaterialId(),
                station.armorThicknessCm(), station.isOperational(), station.populations(), station.parkingAltitudeKm(),
                station.orbitalPhaseRadians(), station.storedOreInventory(), station.storedFuelKg(), station.fuelPreservation());
        var quote = ShipRefitQuote.inspect(state.withOrbitalStations(List.of(inaccessible)), "owner", "ship", "laser");
        assertFalse(quote.ready());
    }
    @Test void enlargementCostsMoreStructuralWorkAsTheDegreeOfChangeIncreases() throws Exception {
        var state = world(); var old = state.shipDesigns().getFirst();
        var near = design(state, "near", old.equippedModuleIds(), 45, old.assembly().identities()); var far = design(state, "far", old.equippedModuleIds(), 61, old.assembly().identities());
        state = add(add(state, near), far); var smaller = ShipRefitQuote.inspect(state, "owner", "ship", "near"); var larger = ShipRefitQuote.inspect(state, "owner", "ship", "far");
        assertTrue(smaller.ready(), smaller.blockers().toString()); assertTrue(larger.ready(), larger.blockers().toString());
        assertTrue(larger.comparison().structuralChangeFraction() > smaller.comparison().structuralChangeFraction());
        assertTrue(larger.comparison().structure().workHours() > smaller.comparison().structure().workHours()); assertTrue(larger.workDays() > smaller.workDays());
        assertEquals(far.assembly().frame().materialsKg(), larger.comparison().structure().materialsKg());
        assertTrue(larger.comparison().components().stream().allMatch(item -> item.kind() == ShipModelComparison.Kind.RETAINED));
    }
    @Test void identicalHardwareAcrossIndependentlyNamedModelsIsRetainedAndCostsNoRefit() throws Exception {
        var state = world(); var old = state.shipDesigns().getFirst(); var renamed = design(state, "renamed", old.equippedModuleIds(), 30, List.of());
        var quote = ShipRefitQuote.inspect(add(state, renamed), "owner", "ship", "renamed"); assertTrue(quote.comparison().noChange());
        assertEquals(0, quote.comparison().total().workHours()); assertTrue(quote.comparison().total().materialsKg().isEmpty());
        int battery = batteryIndex(renamed); assertEquals(.5, quote.retainedDamage().condition(battery));
        assertFalse(quote.ready());
    }
    @Test void unavailableFundsStockResearchOrOwnershipRejectFeasibilityWithoutChangingState() throws Exception {
        var state = world(); var owner = state.empires().getFirst();
        var poor = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), 1, owner.corporateTaxRate(), owner.controlledSystemIds(),
                owner.ministries(), owner.systemGovernorAssignments(), owner.unlockedTechIds(), owner.activeShipDesignIds())));
        var unfunded = ShipRefitQuote.inspect(poor, "owner", "ship", "laser"); assertFalse(unfunded.ready()); assertNull(unfunded.materialCostCredits()); assertEquals(1, poor.empires().getFirst().treasuryCredits());
        var noLocalStock = ShipRefitQuote.inspect(state.withCommercialHubs(List.of()), "owner", "ship", "laser");
        assertFalse(noLocalStock.ready());
        assertTrue(noLocalStock.blockers().stream().anyMatch(reason -> reason.contains("not available at this dock")));
        var waitQuote = ShipRefitQuote.inspectRequested(state.withCommercialHubs(List.of()), "owner", "ship", "laser");
        assertTrue(waitQuote.canWaitForStock(), waitQuote.blockers().toString());
        assertTrue(new QueueShipRefitCommand("owner", "ship", "laser",
                QueueShipRefitCommand.StockPolicy.WAIT_FOR_REQUESTED).validate(state.withCommercialHubs(List.of())));
        var known = new ArrayList<>(owner.unlockedTechIds()); known.remove(CombatModuleCatalog.application(CombatModuleCatalog.LASER).id());
        var lost = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), owner.treasuryCredits(), owner.corporateTaxRate(), owner.controlledSystemIds(),
                owner.ministries(), owner.systemGovernorAssignments(), known, owner.activeShipDesignIds())));
        assertTrue(ShipRefitQuote.inspect(lost, "owner", "ship", "laser").blockers().stream().anyMatch(reason -> reason.contains("research")));
        assertFalse(ShipRefitQuote.inspect(state, "other", "ship", "laser").ready());
    }
    @Test void cargoAndChargedBatteryRemovalRequireRealUnloadingOrDischarge() throws Exception {
        var state = world(); var old = state.shipDesigns().getFirst(); var types = old.equippedModuleIds().stream()
                .map(ShipApplicationProduction::blueprintModuleId).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        types.remove("mod_cargo_vault"); types.remove(ShipComponentCatalog.BATTERY_ID);
        var target = design(state, "stripped", types, 30, ShipBlueprintAssembly.identitiesFor(old, types, "stripped")); state = add(state, target);
        var ship = state.fleets().getFirst().ships().getFirst(); var power = new ShipPowerState(Map.of(), "rp1", "uranium", 100, false, 1, 1, 0, 0, 0, 0, 0);
        ship = new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), 800, 0, 0, Map.of("steel", 100.0)).withPowerState(power);
        state = state.withFleets(List.of(state.fleets().getFirst().withShips(List.of(ship)))); var quote = ShipRefitQuote.inspect(state, "owner", "ship", "stripped");
        assertFalse(quote.ready()); assertTrue(quote.blockers().stream().anyMatch(reason -> reason.contains("cargo"))); assertTrue(quote.blockers().stream().anyMatch(reason -> reason.contains("battery")));
        assertEquals(100, state.fleets().getFirst().ships().getFirst().powerState().batteryChargeKwh()); assertEquals(100, state.fleets().getFirst().ships().getFirst().storedCargoKg().get("steel"));
    }
    @Test void incompatibleDriveFuelAndPendingDeploymentBlockRefitAndYardWorkloadIsReported() throws Exception {
        var state = world(); var old = state.shipDesigns().getFirst(); var types = old.equippedModuleIds().stream()
                .map(ShipApplicationProduction::blueprintModuleId).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        types.set(types.indexOf("mod_chemical_rocket"), "mod_methalox_rocket");
        types.set(types.indexOf(PropulsionCatalog.tankModuleForDrive("mod_chemical_rocket")), PropulsionCatalog.tankModuleForDrive("mod_methalox_rocket"));
        var target = design(state, "methane", types, 30, ShipBlueprintAssembly.identitiesFor(old, types, "methane")); state = add(state, target);
        var ship = state.fleets().getFirst().ships().getFirst(); ship = new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), 800, 0, 100, Map.of()).withPowerState(ShipPowerState.empty());
        state = state.withFleets(List.of(state.fleets().getFirst().withShips(List.of(ship))));
        assertTrue(ShipRefitQuote.inspect(state, "owner", "ship", "methane").blockers().stream().anyMatch(reason -> reason.contains("propellant"))); assertEquals(100, ship.currentFuelKg());
        var pending = state.toBuilder().shipyardLedger(state.shipyardLedger().deployment("ship", new ShipDeploymentIntent("owner", ShipDeploymentIntent.Kind.DEFENSE, "yard", "", 0, "Pending"))).build();
        assertTrue(ShipRefitQuote.inspect(pending, "owner", "ship", "laser").blockers().stream().anyMatch(reason -> reason.contains("deployment")));
        var queued = state.withShipConstructionOrders(List.of(new ShipConstructionOrder("queued", "owner", "old", "sol", "yard", 100, 1000, Map.of(), Map.of())));
        assertTrue(ShipRefitQuote.inspect(queued, "owner", "ship", "laser").queuedDays() > 0);
    }
    @Test void duplicateExplicitIdentitiesAreReservedBeforeMatchingUnrelatedTargetIds() throws Exception {
        var state = world(); var types = modules(); types.add(ShipComponentCatalog.BATTERY_ID); var source = design(state, "two", types, 30, List.of());
        var ids = new ArrayList<>(source.assembly().identities()); int first = types.indexOf(ShipComponentCatalog.BATTERY_ID), last = types.lastIndexOf(ShipComponentCatalog.BATTERY_ID);
        ids.set(first, "new-model-battery"); var target = design(state, "target", types, 30, ids); var changes = ShipModelComparison.compare(source, target);
        assertEquals(source.assembly().identities().get(last), changes.retainedIdentities().get(target.assembly().identities().get(last)));
        assertEquals(source.assembly().identities().get(first), changes.retainedIdentities().get("new-model-battery"));
        assertThrows(IllegalArgumentException.class, () -> ShipModuleDamage.empty().remap(source, target, Map.of(ids.get(first), ids.get(last), ids.get(last), ids.get(last))));
    }
    @Test void compatibleCorporateClientQuotesPublicYardFeesWithItsOwnFunds() throws Exception {
        var state = world(); var models = state.shipDesigns().stream().map(model -> corporate(model)).toList();
        var client = new Corporation("corp", "Client", "owner", "yard", "TRANSPORT", 1000000, List.of(), List.of("ship"), List.of());
        var ship = new ShipInstance("ship", models.getFirst().id(), "corp", 800, 0, 0, Map.of()).withPowerState(ShipPowerState.empty());
        var fleet = new Fleet("corporate", "Corporate", "corp", "sol", "", 0, 0, 0, false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.docked("yard")));
        state = state.toBuilder().corporations(List.of(client)).shipDesigns(models).fleets(List.of(fleet)).build();
        var quote = ShipRefitQuote.inspect(state, "corp", "ship", "laser"); assertTrue(quote.ready(), quote.blockers().toString());
        assertEquals("owner", quote.providerId()); assertTrue(quote.serviceFeeCredits() > 0); assertEquals(0, quote.estimatedYardOperatingCredits());
        assertEquals(1000000, state.corporations().getFirst().liquidCapitalReserves());
        var owner = state.empires().getFirst(); var hive = new Empire(owner.id(), owner.name(), owner.raceId(), "Hive Mind", owner.treasuryCredits(), owner.corporateTaxRate(), owner.controlledSystemIds(),
                owner.ministries(), owner.systemGovernorAssignments(), owner.unlockedTechIds(), owner.activeShipDesignIds());
        assertFalse(ShipRefitQuote.inspect(state.withEmpires(List.of(hive)), "corp", "ship", "laser").ready());
    }
    ShipDesign corporate(ShipDesign model) {
        return new ShipDesign(model.id(), model.name(), "corp", model.role(), model.hullMaterialId(), model.equippedModuleIds(), model.armorMaterialId(), model.armorThicknessCm(),
                model.totalDryMassKg(), model.maxCargoMassKg(), model.fuelCapacityKg(), model.powerBalanceKw(), model.calculatedStructuralIntegrity(), model.minLaunchThrustRequiredN(), model.totalThrustN(),
                model.isValidForLaunch(), true, model.manufacturingProfile(), model.powerProfile(), model.sensorProfile(), model.combatModules(), model.hullFrame(), model.assembly());
    }
    @Test void applicationWorkCoefficientsChangeEffortWithoutChangingEquipmentMaterialBill() throws Exception {
        var state = world(); var old = state.shipDesigns().getFirst(); var larger = design(state, "larger", old.equippedModuleIds(), 61, old.assembly().identities());
        var policy = HullTechnology.refitTechnology(larger.hullFrame()); var original = ShipModelComparison.compare(old, larger, policy);
        var adjusted = new ShipRefitTechnology(policy.removalWorkFraction(), policy.installationWorkMultiplier(), policy.structuralWorkMultiplier() * 2,
                policy.structuralGrowthExponent(), policy.armorRemovalWorkFraction(), policy.systemsReconnectionMultiplier());
        var changed = ShipModelComparison.compare(old, larger, adjusted); assertTrue(changed.structure().workHours() > original.structure().workHours());
        assertEquals(original.total().materialsKg(), changed.total().materialsKg()); assertEquals(original.retainedIdentities(), changed.retainedIdentities());
    }
    @Test void materialsOnAReservedCarrierCannotFundAnotherRefit() throws Exception {
        var state = world(); var source = state.shipDesigns().getFirst();
        var cargo = design(state, "cargo", source.equippedModuleIds(), 30, List.of());
        cargo = new ShipDesign(cargo.id(), cargo.name(), cargo.ownerEntityId(), ShipRole.CARGO_TRANSPORT, cargo.hullMaterialId(), cargo.equippedModuleIds(), cargo.armorMaterialId(), cargo.armorThicknessCm(),
                cargo.totalDryMassKg(), cargo.maxCargoMassKg(), cargo.fuelCapacityKg(), cargo.powerBalanceKw(), cargo.calculatedStructuralIntegrity(), cargo.minLaunchThrustRequiredN(), cargo.totalThrustN(),
                cargo.isValidForLaunch(), false, cargo.manufacturingProfile(), cargo.powerProfile(), cargo.sensorProfile(), cargo.combatModules(), cargo.hullFrame(), cargo.assembly());
        var bill = ShipRefitQuote.inspect(state, "owner", "ship", "laser").comparison().total().materialsKg();
        var carrier = new Fleet("carrier", "Carrier", "owner", "sol", "", 0, 0, 0, false, "PASSIVE", List.of(new ShipInstance("cargo-ship", "cargo", "owner", 1000, 0, 0, bill)), FleetLocation.at(FleetLocation.Site.docked("yard")));
        state = add(state.withCommercialHubs(List.of()).withFleets(List.of(state.fleets().getFirst(), carrier)), cargo);
        var available = ShipRefitQuote.inspect(state, "owner", "ship", "laser"); assertTrue(available.ready(), available.blockers().toString()); assertEquals(0, available.materialCostCredits());
        var reserved = state.toBuilder().shipyardLedger(state.shipyardLedger().deployment("cargo-ship", new ShipDeploymentIntent("owner", ShipDeploymentIntent.Kind.TRADE, "", "", 0, "Pending service"))).build();
        assertFalse(ShipRefitQuote.inspect(reserved, "owner", "ship", "laser").ready());
        assertEquals(bill, reserved.fleets().getLast().ships().getFirst().storedCargoKg());
    }
}
