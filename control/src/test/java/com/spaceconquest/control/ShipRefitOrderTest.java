package com.spaceconquest.control;

import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.ship.*;
import com.spaceconquest.engine.combat.TacticalCombatProcessor;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ShipRefitOrderTest {
    @TempDir Path directory;
    private GameState world() throws Exception { return new ShipRefitQuoteTest().world(); }
    private ShipInstance ship(GameState state) { return FleetOrganization.find(state, "fleet").ships().getFirst(); }
    private ShipDesign design(GameState state, String id) {
        return state.shipDesigns().stream().filter(item -> id.equals(item.id())).findFirst().orElseThrow();
    }
    private String queuedRefitDesignId(GameState state, String shipId) {
        return state.shipConstructionOrders().stream().filter(order -> order.refit() != null
                && shipId.equals(order.refit().shipId())).map(ShipConstructionOrder::designId).findFirst().orElseThrow();
    }
    private GameState finish(GameState state) {
        for (int day = 1; day < 100 && !state.shipConstructionOrders().isEmpty(); day++) state = new ShipConstructionProcessor().process(state.withTurn(day));
        assertTrue(state.shipConstructionOrders().isEmpty()); return state;
    }
    @Test void tickRevalidatesAndCompletesTheSameShipWithoutFreeStoresOrRepairs() throws Exception {
        var state = world(); var original = ship(state); double cash = state.empires().getFirst().treasuryCredits();
        var quote = ShipRefitQuote.inspect(state, "owner", "ship", "laser"); var command = new QueueShipRefitCommand("owner", "ship", "laser");
        var queue = new CommandQueue(); var receipt = queue.submitTracked(command);
        assertTrue(state.shipConstructionOrders().isEmpty()); assertFalse(receipt.isDone());
        var ordered = queue.drainAndExecute(state); assertEquals(CommandOutcome.EXECUTED, receipt.join());
        assertEquals(original, ship(ordered)); assertEquals(cash, ordered.empires().getFirst().treasuryCredits());
        assertFalse(command.validate(ordered)); assertSame(ordered, command.apply(ordered));
        String realizedTargetId = queuedRefitDesignId(ordered, "ship");
        var finished = finish(ordered); var upgraded = ship(finished);
        assertEquals(1, finished.fleets().size()); assertEquals("ship", upgraded.id()); assertEquals(realizedTargetId, upgraded.designId());
        assertEquals(quote.resolvedTargetDesign().equippedModuleIds(), design(finished, upgraded.designId()).equippedModuleIds());
        assertEquals(original.currentHullHealth(), upgraded.currentHullHealth()); assertEquals(original.currentShieldHealth(), upgraded.currentShieldHealth());
        assertEquals(original.currentFuelKg(), upgraded.currentFuelKg()); assertEquals(original.storedCargoKg(), upgraded.storedCargoKg());
        assertEquals(original.powerState(), upgraded.powerState()); assertEquals(original.supplyState(), upgraded.supplyState());
        assertEquals(quote.retainedDamage(), upgraded.moduleDamage());
        assertEquals(quote.materialCostCredits(), cash - finished.empires().getFirst().treasuryCredits(), 1e-6);
        var materialReceipt = finished.shipyardLedger().materialReceipts().get(upgraded.id());
        assertNotNull(materialReceipt);
        assertEquals(finished.shipDesigns().stream().filter(item -> item.id().equals(upgraded.designId())).findFirst().orElseThrow()
                .assembly().installations().size(), materialReceipt.componentMaterialsKg().size());
        assertTrue(finished.shipyardLedger().history().stream().anyMatch(row -> row.status().equals("Refit completed")));
    }
    @Test void independentShipCanQueueAndCompletePaidYardRefitWithoutJoiningFleet() throws Exception {
        var initial = world();
        var sourceFleet = initial.fleets().getFirst();
        var independent = new IndependentShip(sourceFleet.ships().getFirst(), sourceFleet.currentSystemId(),
                sourceFleet.coordinateX(), sourceFleet.coordinateY(), sourceFleet.location(), null);
        var state = initial.toBuilder().fleets(List.of()).independentShips(List.of(independent)).build();
        var quote = ShipRefitQuote.inspect(state, "owner", "ship", "laser");
        assertTrue(quote.ready(), quote.blockers().toString());
        var command = new QueueShipRefitCommand("owner", "ship", "laser");
        assertTrue(command.validate(state));
        state = command.apply(state);
        assertTrue(state.fleets().isEmpty());
        assertEquals(independent.ship().designId(), state.independentShips().getFirst().ship().designId());
        assertTrue(ShipRefitPlan.reserved(state, "ship"));
        String realizedTargetId = queuedRefitDesignId(state, "ship");

        for (int day = 1; day < 100 && !state.shipConstructionOrders().isEmpty(); day++)
            state = new ShipConstructionProcessor().process(state.withTurn(day));

        assertTrue(state.shipConstructionOrders().isEmpty());
        assertEquals(realizedTargetId, state.independentShips().getFirst().ship().designId());
        assertTrue(state.fleets().isEmpty());
        assertTrue(state.shipyardLedger().history().stream().anyMatch(row -> row.status().equals("Refit completed")));
    }
    @Test void independentDockedShipCanBuyAndLoadLocalCargo() throws Exception {
        var initial = world(); var fleet = initial.fleets().getFirst(); var ship = fleet.ships().getFirst();
        var independent = new IndependentShip(ship, fleet.currentSystemId(), fleet.coordinateX(), fleet.coordinateY(), fleet.location(), null);
        var state = initial.toBuilder().fleets(List.of()).independentShips(List.of(independent)).build();
        var command = new LoadDockedCargoCommand(ship.id(), "yard", "steel", 1);
        assertTrue(command.validate(state));

        var loaded = command.apply(state);

        assertTrue(loaded.fleets().isEmpty()); assertEquals(1, loaded.independentShips().size());
        assertEquals(1, loaded.independentShips().getFirst().ship().storedCargoKg().get("steel"));
        assertEquals(0, loaded.independentShips().getFirst().ship().oreInventory().massKg("steel"));
    }
    @Test void independentDockedCombatShipCanResupplyItsInstalledWeapon() throws Exception {
        var initial = world(); var fleet = initial.fleets().getFirst(); var ship = fleet.ships().getFirst();
        var independent = new IndependentShip(ship, fleet.currentSystemId(), fleet.coordinateX(), fleet.coordinateY(), fleet.location(), null);
        var state = initial.toBuilder().fleets(List.of()).independentShips(List.of(independent)).build();
        var installedDesign = state.shipDesigns().stream().filter(design -> ship.designId().equals(design.id()))
                .findFirst().orElseThrow();
        String installedWeapon = installedDesign.equippedModuleIds().stream()
                .filter(id -> CombatModuleCatalog.GUN.equals(ShipApplicationProduction.blueprintModuleId(id)))
                .findFirst().orElseThrow();
        assertNotEquals(CombatModuleCatalog.GUN, installedWeapon,
                "A constructed ship carries its manufactured weapon model ID");

        var quote = AmmunitionResupplyQuote.inspect(state, "owner", ship.id(), CombatModuleCatalog.GUN);

        assertTrue(quote.available(), quote.reason());
        var loaded = quote.command().apply(state);
        assertTrue(loaded.fleets().isEmpty());
        assertTrue(loaded.independentShips().getFirst().ship().storedCargoKg().containsKey(quote.ammunitionId()));
    }
    @Test void independentLandedShipCanBuyLocalSurfaceCargo() throws Exception {
        var initial = world(); var fleet = initial.fleets().getFirst(); var ship = fleet.ships().getFirst();
        var landed = fleet.withLocation(FleetLocation.at(FleetLocation.Site.surface("earth")));
        var independent = new IndependentShip(ship, fleet.currentSystemId(), fleet.coordinateX(), fleet.coordinateY(), landed.location(), null);
        var surfaceHub = new CommercialHub("earth-hub", "earth", 0, 1000000, 0, 10, initial.commercialHubs().getFirst().activeOrders());
        var state = initial.toBuilder().fleets(List.of()).independentShips(List.of(independent))
                .commercialHubs(List.of(initial.commercialHubs().getFirst(), surfaceHub)).build();
        var command = new LoadSurfaceCargoCommand(ship.id(), "earth", "steel", 1);
        assertTrue(command.validate(state));

        var loaded = command.apply(state);

        assertTrue(loaded.fleets().isEmpty());
        assertEquals(1, loaded.independentShips().getFirst().ship().storedCargoKg().get("steel"));
    }
    @Test void sharedYardPartialWorkAndReservationSurviveReload() throws Exception {
        var state = world(); double capacity = ShipyardWorkCapacity.forYard(state, "owner", "sol", "yard").workPerDay();
        assertTrue(capacity > 1);
        var preceding = new ShipConstructionOrder("preceding", "owner", state.shipDesigns().getFirst().id(), "sol", "yard", 0, capacity - 1, Map.of(), Map.of());
        state = state.withShipConstructionOrders(List.of(preceding));
        var ordered = new QueueShipRefitCommand("owner", "ship", "laser").apply(state);
        assertEquals(2, ordered.shipConstructionOrders().size());
        var partial = new ShipConstructionProcessor().process(ordered);
        var order = partial.shipConstructionOrders().stream().filter(item -> item.refit() != null).findFirst().orElseThrow();
        assertEquals(1, order.accumulatedWorkHours(), 1e-6); assertFalse(order.consumedMaterialsKg().isEmpty());
        assertEquals(state.shipDesigns().getFirst().id(), ship(partial).designId());
        var file = directory.resolve("refit.scsave").toFile(); var saves = new SaveGameManager(directory);
        saves.save(file, partial, 1, GameClock.START_TIME.toString());
        var restored = saves.load(file).toGameState(0, partial.status()); assertEquals(partial.shipConstructionOrders(), restored.shipConstructionOrders());
        assertTrue(ShipRefitPlan.reserved(restored, "ship"));
        var source = restored.shipDesigns().getFirst();
        int battery = moduleIndex(source, ShipComponentCatalog.BATTERY_ID);
        int weapon = moduleIndex(source, CombatModuleCatalog.GUN);
        restored = FleetReturnTravel.replace(restored, FleetOrganization.find(restored, "fleet").withShips(List.of(ship(restored)
                .withModuleDamage(new ShipModuleDamage(Map.of(battery, 80.0, weapon, 80.0))))));
        String realizedTargetId = queuedRefitDesignId(restored, "ship");
        var finished = finish(restored); assertEquals(realizedTargetId, ship(finished).designId()); assertEquals(2, finished.fleets().size());
        assertEquals(.2, ship(finished).moduleDamage().condition(battery), 1e-6);
        assertEquals(1, ship(finished).moduleDamage().condition(weapon), 1e-6);
    }
    @Test void shortagesPauseAndInvalidCommitmentsNeverPurchaseWork() throws Exception {
        var state = world(); var command = new QueueShipRefitCommand("owner", "ship", "laser");
        assertFalse(new QueueShipRefitCommand("other", "ship", "laser").validate(state));
        var ordered = command.apply(state); var empty = ordered.toBuilder().commercialHubs(List.of()).build();
        double cash = empty.empires().getFirst().treasuryCredits(); var paused = new ShipConstructionProcessor().process(empty);
        assertEquals(0, paused.shipConstructionOrders().getFirst().accumulatedWorkHours()); assertEquals(cash, paused.empires().getFirst().treasuryCredits());
        assertEquals(ship(state).designId(), ship(paused).designId()); assertTrue(ShipRefitPlan.reserved(paused, "ship"));
        String realizedTargetId = queuedRefitDesignId(ordered, "ship");
        var recovered = paused.toBuilder().commercialHubs(state.commercialHubs()).build();
        assertEquals(realizedTargetId, ship(finish(recovered)).designId());
        var owner = state.empires().getFirst();
        var poor = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), 0, owner.corporateTaxRate(),
                owner.controlledSystemIds(), owner.ministries(), owner.systemGovernorAssignments(), owner.unlockedTechIds(), owner.activeShipDesignIds())));
        assertFalse(command.validate(poor)); assertSame(poor, command.apply(poor));
    }
    @Test void refittingShipCannotMoveReceiveStoresJoinMissionsOrFire() throws Exception {
        var initial = world(); var old = ship(initial); var laser = initial.shipDesigns().getLast();
        var charged = new ShipInstance(old.id(), laser.id(), old.ownerEntityId(), old.currentHullHealth(), 0, 0, Map.of(),
                0, "", ShipInstance.MODE_CONSCIOUS, new ShipPowerState(Map.of(), "rp1", "uranium", laser.powerProfile(old).batteryKwh(), false, 1, 1, 0, 0, 0, 0, 0), old.supplyState(), old.moduleDamage());
        assertTrue(ShipCombatPower.fundedFirepower(charged, laser, TacticalCombatProcessor.SECONDS_PER_ROUND / 3600, true) > 0);
        var supplied = new ShipInstance(old.id(), laser.id(), old.ownerEntityId(), old.currentHullHealth(), 0, 0, Map.of(),
                0, "", ShipInstance.MODE_CONSCIOUS, ShipPowerState.empty(), old.supplyState(), old.moduleDamage());
        initial = FleetReturnTravel.replace(initial, initial.fleets().getFirst().withShips(List.of(supplied)));
        var original = initial.shipDesigns().getFirst();
        var oldBlueprint = ShipBlueprintFactory.evaluate(initial, new ShipDesignSpecification("old", "Old", "owner",
                original.role(), original.hullMaterialId(), original.equippedModuleIds(), original.armorMaterialId(),
                original.armorThicknessCm(), original.hullFrame().totalSlots(), original.assembly().identities()));
        assertTrue(oldBlueprint.valid(), oldBlueprint.errors().toString());
        initial = initial.withShipDesigns(java.util.stream.Stream.concat(initial.shipDesigns().stream(),
                java.util.stream.Stream.of(oldBlueprint.design())).toList());
        var quote = ShipRefitQuote.inspect(initial, "owner", "ship", "old");
        assertTrue(quote.ready(), quote.blockers().toString());
        var state = new QueueShipRefitCommand("owner", "ship", "old").apply(initial); var fleet = FleetOrganization.find(state, "fleet");
        assertTrue(ShipRefitPlan.reserved(state, "ship"));
        assertNull(LocalTravel.plan(state, fleet, FleetLocation.Site.deepSpace()));
        assertNull(InterstellarTravel.plan(state, fleet, "other"));
        assertNotNull(FleetOrganization.renameProblem(state, "owner", "fleet", "Renamed"));
        assertFalse(new LoadDockedCargoCommand("ship", "yard", "steel", 1).validate(state));
        assertSame(state, ShipPowerResupply.buy(state, "ship", "yard", "fuel", 1));
        assertFalse(FleetInterceptProcessor.militaryAvailable(state, fleet));
        var fighting = fleet.withShips(List.of(ship(state).withPowerState(charged.powerState())))
                .withStance("AGGRESSIVE_BRAWL");
        var enemy = new Fleet("enemy", "Enemy", "other", "sol", "", 0, 0, 0, false, "PASSIVE", List.of(new ShipInstance("enemy-ship", "old", "other", 1000, 0, 0, Map.of())), fleet.location());
        var result = new TacticalCombatProcessor(new Random(7)).forState(state).resolveFleetEngagement(fighting, enemy, state.shipDesigns());
        assertTrue(result.roundReports().stream().flatMap(round -> round.detailedActions().stream()).noneMatch(action -> action.sourceEntityId() != null && action.sourceEntityId().equals("ship") && action.paidShots() > 0));
        assertEquals(1000, result.survivingDefenderFleet().ships().getFirst().currentHullHealth());
    }
    private int moduleIndex(ShipDesign design, String familyId) {
        for (int index = 0; index < design.equippedModuleIds().size(); index++)
            if (familyId.equals(ShipApplicationProduction.blueprintModuleId(design.equippedModuleIds().get(index))))
                return index;
        return -1;
    }
    @Test void corporateRefitSettlesActualFeesWithoutAddingAnotherShip() throws Exception {
        var state = world(); var fixture = new ShipRefitQuoteTest();
        var client = new Corporation("corp", "Client", "owner", "yard", "TRANSPORT", 1000000, List.of(), List.of("ship"), List.of());
        var fleet = new Fleet("corporate", "Corporate", "corp", "sol", "", 0, 0, 0, false, "PASSIVE",
                List.of(new ShipInstance("ship", state.shipDesigns().getFirst().id(), "corp", 800, 0, 0, Map.of())
                        .withPowerState(ShipPowerState.empty())), state.fleets().getFirst().location());
        state = state.toBuilder().corporations(List.of(client)).shipDesigns(state.shipDesigns().stream().map(fixture::corporate).toList()).fleets(List.of(fleet)).build();
        double providerCash = state.empires().getFirst().treasuryCredits(); var quote = ShipRefitQuote.inspect(state, "corp", "ship", "laser");
        assertTrue(quote.ready(), quote.blockers().toString());
        var ordered = new QueueShipRefitCommand("corp", "ship", "laser").apply(state);
        var complete = finish(ordered);
        assertEquals(List.of("ship"), complete.corporations().getFirst().ownedShipIds());
        assertEquals(queuedRefitDesignId(ordered, "ship"), complete.fleets().getFirst().ships().getFirst().designId());
        assertEquals(quote.resolvedTargetDesign().equippedModuleIds(),
                design(complete, complete.fleets().getFirst().ships().getFirst().designId()).equippedModuleIds());
        assertEquals(quote.serviceFeeCredits(), complete.empires().getFirst().treasuryCredits() - providerCash, 1e-6);
        assertEquals(quote.materialCostCredits() + quote.serviceFeeCredits(), 1000000 - complete.corporations().getFirst().liquidCapitalReserves(), 1e-6);
    }
    @Test void financedRefitEscrowSurvivesSaveAndReturnsOnlyUnusedBalanceWhenCancelled() throws Exception {
        var state = world();
        var quote = ShipRefitQuote.inspect(state, "owner", "ship", "laser");
        assertTrue(quote.ready(), quote.blockers().toString());
        var command = new FinancedQueueShipRefitCommand("owner", "ship", "laser");
        assertTrue(command.validate(state));
        var queued = command.apply(state);
        var order = queued.shipConstructionOrders().getFirst();
        assertEquals(quote.materialCostCredits() + quote.serviceFeeCredits(), order.investmentEscrowCredits(), 1e-6);
        double queuedCash = queued.empires().getFirst().treasuryCredits();
        assertEquals(state.empires().getFirst().treasuryCredits() - order.investmentEscrowCredits(), queuedCash, 1e-6);

        var file = directory.resolve("refit-escrow.scsave").toFile();
        var saves = new SaveGameManager(directory);
        saves.save(file, queued, 1, GameClock.START_TIME.toString());
        var restored = saves.load(file).toGameState(0, queued.status());
        assertEquals(order.investmentEscrowCredits(), restored.shipConstructionOrders().getFirst().investmentEscrowCredits(), 1e-6);

        var progressed = new ShipConstructionProcessor().process(restored.withTurn(1));
        var partial = progressed.shipConstructionOrders().getFirst();
        assertTrue(partial.accumulatedWorkHours() > 0);
        assertTrue(partial.investmentEscrowCredits() < order.investmentEscrowCredits());
        double spentThroughProgress = order.investmentEscrowCredits() - partial.investmentEscrowCredits();
        var cancelled = new CancelShipYardWorkCommand("owner", partial.id()).apply(progressed);
        double returned = cancelled.empires().getFirst().treasuryCredits() - progressed.empires().getFirst().treasuryCredits();
        assertEquals(partial.investmentEscrowCredits(), returned, 1e-6);
        assertEquals(order.investmentEscrowCredits(), spentThroughProgress + returned, 1e-5);
        assertTrue(cancelled.shipConstructionOrders().isEmpty());
    }
    @Test void confirmedLoanCanFundRefitEscrowWithoutBorrowingTheOperatingCostEstimate() throws Exception {
        var state = world(); var owner = state.empires().getFirst();
        var lender = new Empire("lender", "Lender", owner.raceId(), owner.societyStructure(), 100000,
                owner.corporateTaxRate(), List.of(), List.of(), Map.of(), List.of(), List.of());
        var poorOwner = new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), 0,
                owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(),
                owner.systemGovernorAssignments(), owner.unlockedTechIds(), owner.activeShipDesignIds(),
                owner.corporateInterestExpenseDeductibility());
        state = state.withEmpires(List.of(poorOwner, lender));
        var purchase = new FinancedQueueShipRefitCommand("owner", "ship", "laser");
        double price = InvestmentOrderPurchaseQuote.totalCost(state, "EMPIRE", "owner", purchase).orElseThrow();
        var offers = InvestmentLoanOffers.forPurchase(state, "EMPIRE", "owner", "ship_refit_purchase", price, purchase);
        assertEquals(1, offers.size());
        var financed = offers.getFirst().command().apply(state);
        assertEquals(price, financed.shipConstructionOrders().getFirst().investmentEscrowCredits(), 1e-6);
        assertEquals(0, financed.empires().stream().filter(empire -> "owner".equals(empire.id()))
                .mapToDouble(Empire::treasuryCredits).findFirst().orElseThrow(), 1e-6);
        assertEquals(price, financed.financialDebtLedger().instruments().getFirst().principalCredits(), 1e-6);
        var completed = finish(financed);
        assertTrue(completed.shipConstructionOrders().isEmpty());
        assertEquals(0, completed.empires().stream().filter(empire -> "owner".equals(empire.id()))
                .mapToDouble(Empire::treasuryCredits).findFirst().orElseThrow(), 1e-5);
    }
    @Test void confirmedFleetRefitLoanIsQuotedOnceAndEscrowedPerShip() throws Exception {
        var state = world(); var originalFleet = state.fleets().getFirst();
        var originalShip = originalFleet.ships().getFirst();
        var secondShip = new ShipInstance("ship-2", originalShip.designId(), "owner",
                originalShip.currentHullHealth(), originalShip.currentShieldHealth(), originalShip.currentFuelKg(),
                originalShip.storedCargoKg()).withPowerState(originalShip.powerState());
        state = state.withFleets(List.of(originalFleet.withShips(List.of(originalShip, secondShip))));
        var owner = state.empires().getFirst();
        double oneShipCost = ShipRefitQuote.inspect(state, "owner", originalShip.id(), "laser")
                .materialCostCredits();
        var lender = new Empire("lender", "Lender", owner.raceId(), owner.societyStructure(), 100000,
                owner.corporateTaxRate(), List.of(), List.of(), Map.of(), List.of(), List.of());
        var poorOwner = new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), oneShipCost,
                owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(),
                owner.systemGovernorAssignments(), owner.unlockedTechIds(), owner.activeShipDesignIds(),
                owner.corporateInterestExpenseDeductibility());
        state = state.withEmpires(List.of(poorOwner, lender));
        var purchase = new FinancedQueueFleetRefitCommand("owner", originalFleet.id(), "laser");
        double price = InvestmentOrderPurchaseQuote.totalCost(state, "EMPIRE", "owner", purchase).orElseThrow();
        assertTrue(price > poorOwner.treasuryCredits(), "The owner can fund one refit but not the fleet total");
        double shortfall = price - poorOwner.treasuryCredits();
        var offers = InvestmentLoanOffers.forPurchase(state, "EMPIRE", "owner", "ship_refit_purchase", shortfall, purchase);
        assertEquals(1, offers.size());
        var financed = offers.getFirst().command().apply(state);
        assertEquals(2, financed.shipConstructionOrders().size());
        assertEquals(price, financed.shipConstructionOrders().stream()
                .mapToDouble(ShipConstructionOrder::investmentEscrowCredits).sum(), 1e-5);
        assertEquals(0, financed.empires().stream().filter(empire -> "owner".equals(empire.id()))
                .mapToDouble(Empire::treasuryCredits).findFirst().orElseThrow(), 1e-5);
        assertEquals(shortfall, financed.financialDebtLedger().instruments().getFirst().principalCredits(), 1e-5);
        var completed = finish(financed);
        assertTrue(completed.shipConstructionOrders().isEmpty());
        assertEquals(2, completed.fleets().getFirst().ships().stream()
                .filter(ship -> ship.designId().startsWith("built_equipment_refit_")).count());
    }
    @Test void structuralUpgradePaysItsCapturedBillAndPreservesHullCondition() throws Exception {
        var state = world(); var source = state.shipDesigns().getFirst();
        var evaluation = ShipBlueprintFactory.evaluate(state, new ShipDesignSpecification("larger", "Larger", "owner", source.role(), source.hullMaterialId(),
                source.equippedModuleIds(), source.armorMaterialId(), source.armorThicknessCm(), 45, source.assembly().identities()));
        assertTrue(evaluation.valid(), evaluation.errors().toString());
        var designs = new ArrayList<>(state.shipDesigns()); designs.add(evaluation.design()); state = state.withShipDesigns(designs);
        var quote = ShipRefitQuote.inspect(state, "owner", "ship", "larger"); assertTrue(quote.ready(), quote.blockers().toString());
        assertTrue(quote.comparison().structuralChange()); double initialCash = state.empires().getFirst().treasuryCredits();
        var ordered = new QueueShipRefitCommand("owner", "ship", "larger").apply(state);
        assertEquals(quote.comparison().total().materialsKg(), ordered.shipConstructionOrders().getFirst().requiredMaterialsKg());
        assertEquals(quote.comparison().total().workHours(), ordered.shipConstructionOrders().getFirst().requiredWorkHours());
        String realizedTargetId = queuedRefitDesignId(ordered, "ship");
        var complete = finish(ordered); assertEquals(realizedTargetId, ship(complete).designId()); assertEquals(800, ship(complete).currentHullHealth());
        assertEquals(quote.resolvedTargetDesign().equippedModuleIds(), design(complete, ship(complete).designId()).equippedModuleIds());
        assertEquals(quote.retainedDamage(), ship(complete).moduleDamage());
        assertEquals(quote.materialCostCredits(), initialCash - complete.empires().getFirst().treasuryCredits(), 1e-6);
    }
}
