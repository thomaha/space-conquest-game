package com.spaceconquest.control;

import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.*;
import com.spaceconquest.engine.market.CorporateInvestmentProcessor;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CorporateShipLifecycleTest {
    @TempDir Path directory;
    private GameState world() throws Exception {
        var state = new ShipRefitQuoteTest().world(); var hub = state.commercialHubs().getFirst();
        var corporation = new Corporation("corp", "Carrier", "owner", "yard", "TRANSPORT", 1000000, List.of(), List.of(), List.of());
        return state.toBuilder().fleets(List.of()).shipDesigns(List.of()).corporations(List.of(corporation))
                .commercialHubs(List.of(new CommercialHub(hub.id(), hub.entityId(), 0, 100000000, hub.currentStoredWeightKg(), hub.logisticsRangeUnits(), hub.activeOrders())))
                .marketAccounts(List.of(new MarketAccount(hub.id(), 2000000))).build();
    }
    private GameState reload(GameState state, String checkpoint) throws Exception {
        var file = directory.resolve(checkpoint + ".scsave").toFile(); var saves = new SaveGameManager(directory);
        saves.save(file, state, 1, GameClock.START_TIME.plusDays(state.turn()).toString());
        var loaded = saves.load(file).toGameState(state.turn(), state.status());
        assertEquals(state.shipDesigns(), loaded.shipDesigns()); assertEquals(state.shipConstructionOrders(), loaded.shipConstructionOrders());
        assertEquals(state.shipyardLedger(), loaded.shipyardLedger()); assertEquals(state.corporations(), loaded.corporations());
        return loaded;
    }
    private GameState finish(GameState state) {
        for (int day = 0; day < 30 && !state.shipConstructionOrders().isEmpty(); day++)
            state = new ShipConstructionProcessor().process(state.withTurn(state.turn() + 1));
        assertTrue(state.shipConstructionOrders().isEmpty(), state.shipyardLedger().history().toString()); return state;
    }
    private ShipDesign withDesignation(ShipDesign source, String id, ShipDesignDesignation designation) {
        return new ShipDesign(id, source.name(), source.ownerEntityId(), source.role(), source.hullMaterialId(),
                source.equippedModuleIds(), source.armorMaterialId(), source.armorThicknessCm(), source.totalDryMassKg(),
                source.maxCargoMassKg(), source.fuelCapacityKg(), source.powerBalanceKw(), source.calculatedStructuralIntegrity(),
                source.minLaunchThrustRequiredN(), source.totalThrustN(), source.isValidForLaunch(), source.isProprietaryCorporateDesign(),
                source.manufacturingProfile(), source.powerProfile(), source.sensorProfile(), source.combatModules(), source.hullFrame(),
                source.assembly(), source.missionProfile(), source.returnProtectionMaterialId(), source.hullGeometry(), designation);
    }
    @Test void freelySizedCorporateCandidatesRespectResearchReuseCapturedHardwareAndKeepPlayerCommandsRestricted() throws Exception {
        var state = world(); var small = CorporateShipDesigner.choose(state, "corp", ShipRole.CARGO_TRANSPORT, 1);
        var large = CorporateShipDesigner.choose(state, "corp", ShipRole.CARGO_TRANSPORT, 120000);
        assertNotNull(small); assertNotNull(large); assertNotNull(small.assembly()); assertTrue(small.isProprietaryCorporateDesign());
        assertTrue(large.hullFrame().totalSlots() > small.hullFrame().totalSlots());
        assertTrue(Collections.frequency(large.equippedModuleIds(), "mod_cargo_hold_large") > 1);
        assertTrue(large.hullFrame().totalSlots() <= HullTechnology.maximumCapacity(state, "corp"));
        assertEquals(large.equippedModuleIds().size(), large.assembly().identities().stream().distinct().count());
        assertSame(small, CorporateShipDesigner.choose(state.withShipDesigns(List.of(small)), "corp", ShipRole.CARGO_TRANSPORT, 1));
        var registered = state.withShipDesigns(List.of(small));
        assertFalse(new DesignShipCommand(ShipDesignSpecification.from(large)).validate(state));
        assertFalse(new UpdateShipDesignCommand(ShipDesignSpecification.from(small)).validate(registered));
        var owner = state.empires().getFirst();
        var excluded = new Empire(owner.id(), owner.name(), owner.raceId(), "Hive Mind", owner.treasuryCredits(), 0, owner.controlledSystemIds(),
                owner.ministries(), owner.systemGovernorAssignments(), owner.unlockedTechIds(), owner.activeShipDesignIds());
        assertNull(CorporateShipDesigner.choose(state.withEmpires(List.of(excluded)), "corp", ShipRole.CARGO_TRANSPORT, 1));
        var known = new ArrayList<>(owner.unlockedTechIds()); known.remove("large_hull_engineering");
        var limited = new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), owner.treasuryCredits(), 0, owner.controlledSystemIds(),
                owner.ministries(), owner.systemGovernorAssignments(), known, owner.activeShipDesignIds());
        var bounded = CorporateShipDesigner.choose(state.withEmpires(List.of(limited)), "corp", ShipRole.CARGO_TRANSPORT, 120000);
        assertNotNull(bounded); assertTrue(bounded.hullFrame().totalSlots() <= HullTechnology.maximumCapacity(state.withEmpires(List.of(limited)), "corp"));
        var request = ShipDesignSpecification.from(large);
        assertFalse(ShipBlueprintFactory.evaluate(state.withEmpires(List.of(limited)), request).valid());
        assertEquals(small, reload(registered, "captured").shipDesigns().getFirst());
    }
    @Test void companyFundsRealConstructionRefitReplacementAndRetirementAcrossReloads() throws Exception {
        var opening = world(); var investment = new CorporateInvestmentProcessor();
        assertFalse(investment.canInvest(opening, "corp", "missing", "FLEET", CorporateInvestmentProcessor.SHIP_PROCUREMENT_COST));
        assertTrue(investment.canInvest(opening, "corp", "yard", "FLEET", CorporateInvestmentProcessor.SHIP_PROCUREMENT_COST));
        var state = investment.invest(opening, "corp", "yard", "FLEET", CorporateInvestmentProcessor.SHIP_PROCUREMENT_COST);
        var design = state.shipDesigns().getFirst(); var originalOrder = state.shipConstructionOrders().getFirst();
        assertNotNull(design.assembly()); assertEquals(design.assembly().total().materialsKg(), originalOrder.requiredMaterialsKg());
        state = new ShipConstructionProcessor().process(state);
        assertFalse(state.shipConstructionOrders().isEmpty()); assertTrue(state.shipConstructionOrders().getFirst().accumulatedWorkHours() > 0);
        state = finish(reload(state, "partial-build")); String sourceId = state.fleets().getFirst().ships().getFirst().id();
        assertEquals(List.of(sourceId), state.corporations().getFirst().ownedShipIds());
        assertTrue(EconomicOwnership.cash(state, "corp") < EconomicOwnership.cash(opening, "corp") - CorporateInvestmentProcessor.SHIP_PROCUREMENT_COST);
        var modules = new ArrayList<>(design.equippedModuleIds()); modules.add("mod_cargo_hold_large");
        var evaluated = ShipBlueprintFactory.evaluate(state, new ShipDesignSpecification("corporate-upgrade", "More cargo", "corp", design.role(),
                design.hullMaterialId(), modules, design.armorMaterialId(), design.armorThicknessCm(), design.hullFrame().totalSlots() + 8,
                ShipBlueprintAssembly.identitiesFor(design, modules, "corporate-upgrade")));
        assertTrue(evaluated.valid(), evaluated.errors().toString()); var upgraded = evaluated.design();
        state = state.withShipDesigns(List.of(design, upgraded)); var quote = ShipRefitQuote.inspect(state, "corp", sourceId, upgraded.id());
        assertFalse(quote.ready()); assertTrue(quote.blockers().stream().anyMatch(reason -> reason.contains("Drain existing main propellant")));
        state = state.withFleets(state.fleets().stream().map(fleet -> fleet.withShips(fleet.ships().stream()
                .map(ship -> sourceId.equals(ship.id()) ? new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(),
                        ship.currentHullHealth(), ship.currentShieldHealth(), 0, ship.storedCargoKg(), ship.passengerCount(),
                        ship.passengerRaceId(), ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage(),
                        ship.oreInventory()) : ship).toList())).toList());
        quote = ShipRefitQuote.inspect(state, "corp", sourceId, upgraded.id());
        assertTrue(quote.ready(), quote.blockers().toString()); assertTrue(quote.comparison().structure().workHours() > 0);
        var refitOrderState = new QueueShipRefitCommand("corp", sourceId, upgraded.id()).apply(state);
        String refitEquipmentId = refitOrderState.shipConstructionOrders().getLast().designId();
        state = finish(reload(refitOrderState, "refit"));
        assertEquals(refitEquipmentId, ShipRetirementPlan.fleet(state, sourceId).ships().getFirst().designId());
        assertTrue(state.shipDesigns().stream().anyMatch(model -> refitEquipmentId.equals(model.id())
                && model.isRealizedEquipmentSnapshot()));
        assertEquals(List.of(sourceId), state.corporations().getFirst().ownedShipIds());
        var build = new QueueShipBuildCommand("corp", upgraded.id(), "sol"); assertTrue(build.validate(state)); state = build.apply(state);
        state = state.withShipConstructionOrders(state.shipConstructionOrders().stream().map(order -> order.withReplacement(new ShipReplacementPlan(sourceId))).toList());
        state = finish(reload(state, "replacement")); String replacementId = state.shipyardLedger().replacements().get(sourceId);
        assertNotNull(replacementId); assertEquals(2, state.corporations().getFirst().ownedShipIds().size());
        assertNotNull(ShipRetirementPlan.fleet(state, sourceId));
        var replacement = ShipRetirementPlan.fleet(state, replacementId).ships().getFirst();
        state = ShipPowerResupply.buy(state, replacementId, "yard", replacement.powerState().chemicalMixture(), 1000);
        if (upgraded.powerProfile().fissionKw() > 0) state = ShipPowerResupply.buy(state, replacementId, "yard", "uranium", 10);
        var retire = new QueueShipRetirementCommand("corp", sourceId); assertTrue(retire.validate(state), ShipRetirementQuote.inspect(state, "corp", sourceId).blockers().toString());
        double buyerCash = state.marketAccounts().getFirst().unsettledSalesCredits();
        state = finish(reload(retire.apply(state), "retirement")); assertNull(ShipRetirementPlan.fleet(state, sourceId));
        assertNotNull(ShipRetirementPlan.fleet(state, replacementId)); assertEquals(List.of(replacementId), state.corporations().getFirst().ownedShipIds());
        assertTrue(state.shipyardLedger().replacements().isEmpty()); assertTrue(state.marketAccounts().getFirst().unsettledSalesCredits() < buyerCash);
        assertEquals(state.fleets(), reload(state, "complete").fleets());
    }
    @Test void subsidiaryMilitaryDesignNeedsParentGrantAtQueueAndDuringBuild() throws Exception {
        var state = world();
        var civilian = CorporateShipDesigner.choose(state, "corp", ShipRole.CARGO_TRANSPORT, 1);
        assertNotNull(civilian);
        var military = withDesignation(civilian, "corp-military", ShipDesignDesignation.MILITARY);
        state = state.withShipDesigns(List.of(civilian, military));

        var civilianBuild = new QueueShipBuildCommand("corp", civilian.id(), "sol");
        var militaryBuild = new QueueShipBuildCommand("corp", military.id(), "sol");
        assertTrue(civilianBuild.validate(state), "The military-license rule must not block civilian builds");
        assertFalse(militaryBuild.validate(state), "The subsidiary must be blocked before its parent grants permission");

        var grant = new SetCorporateMilitaryShipbuildingLicenseCommand("owner", "corp", true);
        state = grant.apply(state);
        assertTrue(militaryBuild.validate(state));
        state = militaryBuild.apply(state);
        var order = state.shipConstructionOrders().getFirst();
        assertEquals(com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType.MILITARY,
                order.constructionType());

        state = new SetCorporateMilitaryShipbuildingLicenseCommand("owner", "corp", false).apply(state);
        var paused = reload(new ShipConstructionProcessor().process(state), "subsidiary-paused");
        assertEquals(List.of(order), paused.shipConstructionOrders());
        assertTrue(ShipConstructionReadiness.quote(paused, order).reason().contains("access unavailable"));

        state = grant.apply(paused);
        var completed = reload(finish(state), "subsidiary-complete");
        var commissioned = completed.fleets().getFirst();
        assertEquals("corp", commissioned.ownerEntityId());
        assertEquals(ShipDesignDesignation.MILITARY, completed.shipDesigns().stream()
                .filter(design -> design.id().equals(commissioned.ships().getFirst().designId()))
                .findFirst().orElseThrow().designation());
    }
    @Test void independentCorporationCanBuildMilitaryDesignInItsOwnSystem() throws Exception {
        var state = world();
        var candidate = CorporateShipDesigner.choose(state, "corp", ShipRole.CARGO_TRANSPORT, 1);
        assertNotNull(candidate);
        var military = withDesignation(candidate, "independent-military", ShipDesignDesignation.MILITARY);
        var parent = state.empires().getFirst();
        var sovereignEmpire = new Empire(parent.id(), parent.name(), parent.raceId(), parent.societyStructure(),
                parent.treasuryCredits(), parent.corporateTaxRate(), List.of(), parent.ministries(),
                parent.systemGovernorAssignments(), parent.unlockedTechIds(), parent.activeShipDesignIds());
        var parentResearch = state.developmentKnowledge().levelsByOwner().getOrDefault(parent.id(), Map.of());
        var independentResearch = new java.util.HashMap<>(parentResearch);
        parent.unlockedTechIds().forEach(id -> independentResearch.putIfAbsent(id, 1));
        var corporation = new Corporation("corp", "Independent carrier", null, "yard", "TRANSPORT", 1_000_000,
                List.of(), List.of(), List.of(), List.of("sol"));
        var station = state.orbitalStations().getFirst();
        var sovereignYard = new OrbitalStation(station.id(), station.name(), station.systemId(), station.planetOrbitId(),
                corporation.id(), OrbitalStation.OWNERSHIP_PRIVATE_CORPORATE, station.totalSlots(), station.modules(),
                station.storedCargoKg(), station.currentPowerGenerationKw(), station.currentPowerDemandKw(),
                station.currentShieldHealth(), station.maxShieldHealth(), station.currentHullHealth(), station.maxHullHealth(),
                station.armorMaterialId(), station.armorThicknessCm(), station.isOperational(), station.populations(),
                station.parkingAltitudeKm(), station.orbitalPhaseRadians(), station.storedOreInventory(), station.storedFuelKg(),
                station.fuelPreservation());
        state = state.toBuilder().empires(List.of(sovereignEmpire)).corporations(List.of(corporation))
                .developmentKnowledge(new com.spaceconquest.engine.technology.DevelopmentKnowledge(Map.of(corporation.id(), independentResearch)))
                .orbitalStations(List.of(sovereignYard)).shipDesigns(List.of(military)).build();

        var command = new QueueShipBuildCommand(corporation.id(), military.id(), "sol");
        assertTrue(command.validate(state), "Independent corporations must use their own research to authorize ship construction");
        var ordered = command.apply(state);
        assertEquals(com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType.MILITARY,
                ordered.shipConstructionOrders().getFirst().constructionType());
        var partial = new ShipConstructionProcessor().process(ordered);
        assertTrue(partial.shipConstructionOrders().getFirst().accumulatedWorkHours() > 0);
        var completed = reload(finish(reload(partial, "independent-partial")), "independent-complete");
        var commissioned = completed.fleets().getFirst();
        assertEquals(corporation.id(), commissioned.ownerEntityId());
        assertEquals(List.of(commissioned.ships().getFirst().id()),
                completed.corporations().getFirst().ownedShipIds());
        assertEquals(ShipDesignDesignation.MILITARY, completed.shipDesigns().stream()
                .filter(design -> design.id().equals(commissioned.ships().getFirst().designId()))
                .findFirst().orElseThrow().designation());
    }
}
