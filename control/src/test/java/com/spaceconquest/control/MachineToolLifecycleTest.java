package com.spaceconquest.control;

import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class MachineToolLifecycleTest {
    private static final String APP = "machine_tool_manufacturing", HOME = "research-world", OWNER = "owner";
    @TempDir Path directory;

    @Test void bootstrapResearchBuildAndActualToolProductionSurvivePartialConstructionReload() throws Exception {
        var state = world(List.of());
        var bootstrap = build(0, 1, null);
        assertTrue(bootstrap.validate(state));
        assertFalse(build(1, 1, null).validate(state));
        state = bootstrap.apply(state);
        String workshop = state.industrialFacilities().getFirst().id();
        assertTrue(DevelopedFactory.installation(state.industrialFacilities().getFirst()).machinery().isEmpty());
        state = reload(new IndustryProcessor().processIndustrialProduction(state));
        assertFalse(state.expansionProjects().isEmpty());
        state = complete(state);
        assertEquals(0, DevelopedFactory.installation(facility(state, workshop)).sophistication());
        state = produce(state, workshop, 10, 24);
        assertEquals(100, stock(state, HOME, "metalworking_tools_l0"), 1e-6);
        assertEquals(0, state.developmentKnowledge().level(state, OWNER, APP));
        assertFalse(build(1, 1, null).validate(state), "Physical tools do not grant research");
        state = knowledge(state, List.of("industrial_production", "electricity", "computers", "electronic_computers"));
        state = research(state, new ResearchGeneration(1, false));
        assertEquals(1, state.developmentKnowledge().level(state, OWNER, APP));
        var command = build(1, 1, null);
        assertTrue(command.validate(state), command.quote(state).blocker());
        state = command.apply(state);
        String factory = state.industrialFacilities().getLast().id();
        state = reload(new IndustryProcessor().processIndustrialProduction(state));
        state = complete(state);
        assertEquals(0, stock(state, HOME, "metalworking_tools_l0"), 1e-6);
        var installation = DevelopedFactory.installation(facility(state, factory));
        assertEquals(100, installation.machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum());
        assertEquals(1, installation.sophistication());
        state = produce(state, factory, 10, 240);
        assertEquals(100, stock(state, HOME, "metalworking_tools_l1"), 1e-6);
        assertEquals(0, stock(state, HOME, "metalworking_tools_l0"), 1e-6, "Installed tools are not consumed each batch or released");
        var saved = reload(state);
        assertEquals(state.industrialFacilities(), saved.industrialFacilities());
        assertEquals(state.developmentKnowledge(), saved.developmentKnowledge());
    }

    @Test void directOffworldConstructionUsesDeliveredToolsWithoutLocalToolIndustry() throws Exception {
        var state = world(List.of("industrial_production", "electricity", "computers", "electronic_computers", APP));
        state = state.toBuilder().developmentKnowledge(state.developmentKnowledge().learn(OWNER, APP, 2)).build();
        state = stock(state, "colony", "metalworking_tools_l1", 200);
        var command = new BuildDevelopedFactoryCommand(OWNER, "colony", APP, 2, 2, null);
        assertTrue(command.validate(state), command.quote(state).blocker());
        assertTrue(state.industrialFacilities().isEmpty());
        var queued = command.apply(state);
        assertTrue(DevelopedFactory.installation(queued.industrialFacilities().getFirst()).machinery().isEmpty());
        var changedStock = stock(state, "colony", "metalworking_tools_l1", 0);
        assertSame(changedStock, command.apply(changedStock), "Commands recheck equipment at the tick");
        state = complete(reload(queued));
        var facility = state.industrialFacilities().getFirst();
        assertEquals(1, facility.tier(), "Legacy capacity tier is not sophistication");
        assertEquals(2, DevelopedFactory.installation(facility).sophistication());
        assertEquals(2, DevelopedFactory.installation(facility).size());
        assertEquals(150, DevelopedFactory.installation(facility).machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum());
        assertEquals(50, stock(state, "colony", "metalworking_tools_l1"));
        state = produce(state, facility.id(), 20, 960);
        assertEquals(150, stock(state, "colony", "metalworking_tools_l2"), 1e-6);
    }

    @Test void sizeExpansionRetainsSophisticationAndUpgradeReplacesAndRetainsOldMachinery() throws Exception {
        var state = world(List.of("industrial_production", "electricity", "computers", "electronic_computers", APP));
        state = stock(state, HOME, "metalworking_tools_l0", 200);
        state = complete(build(1, 1, null).apply(state));
        String id = state.industrialFacilities().getFirst().id();
        assertEquals(100, stock(state, HOME, "metalworking_tools_l0"));
        state = complete(build(1, 2, id).apply(state));
        var expanded = DevelopedFactory.installation(facility(state, id));
        assertEquals(1, expanded.sophistication()); assertEquals(2, expanded.size());
        assertEquals(150, expanded.machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum());
        assertEquals(50, stock(state, HOME, "metalworking_tools_l0"));
        assertFalse(build(2, 2, id).validate(state), "Size and tools cannot grant a new researched generation");
        state = research(state, new ResearchGeneration(2, false));
        assertEquals(2, state.developmentKnowledge().level(state, OWNER, APP));
        assertFalse(build(2, 2, id).validate(state), "Level zero tools cannot qualify for level two construction");
        state = produce(state, id, 20, 480);
        assertEquals(150, stock(state, HOME, "metalworking_tools_l1"));
        state = complete(reload(build(2, 2, id).apply(state)));
        var upgraded = DevelopedFactory.installation(facility(state, id));
        assertEquals(2, upgraded.sophistication()); assertEquals(2, upgraded.size());
        assertEquals(150, upgraded.machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum());
        assertEquals(150, upgraded.retiredMachinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum());
        assertEquals(0, stock(state, HOME, "metalworking_tools_l1"));
        assertEquals(50, stock(state, HOME, "metalworking_tools_l0"), "Retired machinery is not free market stock");
        assertFalse(new SetFacilityRecipeCommand(id, "alloy_steel").validate(state));
    }

    @Test void researchSupportsShortagesPausingAndRefinementWithinTheQuotedGeneration() throws Exception {
        var state = world(List.of("industrial_production", "electricity", "computers", "electronic_computers", APP));
        var start = new StartResearchCommand(OWNER, APP, true, 10, null, new ResearchGeneration(2, false));
        assertTrue(start.validate(state)); state = start.apply(state);
        assertEquals(1000, state.researchProjects().getFirst().requiredPoints());
        var paused = new StartResearchCommand(OWNER, APP, true, 0).apply(state);
        assertEquals(new ResearchGeneration(2, false), paused.researchProjects().getFirst().generation());
        var processor = new ResearchTickProcessor();
        var result = processor.process(paused, List.of(), new ResearchProcessor(new Random(1)));
        assertEquals(0, result.projects().getFirst().accumulatedPoints());
        var unfunded = state.toBuilder().householdAccounts(List.of()).build();
        assertEquals(0, processor.process(unfunded, List.of(), new ResearchProcessor()).projects().getFirst().accumulatedPoints());
        state = state.withResearchProjects(List.of());
        state = research(state, new ResearchGeneration(1, true));
        assertEquals(1, state.developmentKnowledge().level(state, OWNER, APP));
        var developed = ApplicationRefinement.find(state.applicationOptimizations(), OWNER, APP, 1);
        assertNotNull(developed.pendingOutcome());
        state = new ResolveApplicationResearchCommand(OWNER, APP, true).apply(state);
        assertEquals(1, state.applicationOptimizations().getFirst().generationLevel());
        state = research(state, new ResearchGeneration(2, false));
        assertEquals(2, state.developmentKnowledge().level(state, OWNER, APP));
        assertEquals(1, ApplicationRefinement.find(state.applicationOptimizations(), OWNER, APP, 1).completedRefinements());
        assertEquals(0, ApplicationRefinement.find(state.applicationOptimizations(), OWNER, APP, 2).completedRefinements());
        assertEquals(1, ApplicationProduction.modifiers(state, OWNER, APP, 2).effectMultiplier());
        assertNotEquals(1, ApplicationProduction.modifiers(state, OWNER, APP, 1).effectMultiplier());
    }

    @Test void missingToolsAfterQueuePauseConstructionAndProductionRequiresPaidWorkersAndEnergy() throws Exception {
        var state = world(List.of("industrial_production", APP));
        state = stock(state, HOME, "metalworking_tools_l0", 100);
        state = build(1, 1, null).apply(state);
        String id = state.industrialFacilities().getFirst().id();
        state = stock(state, HOME, "metalworking_tools_l0", 0);
        state = reload(new IndustryProcessor().processIndustrialProduction(state));
        assertFalse(state.expansionProjects().isEmpty());
        assertTrue(DevelopedFactory.installation(facility(state, id)).machinery().isEmpty());
        assertEquals(0, stock(state, HOME, "metalworking_tools_l0"));
        state = complete(stock(state, HOME, "metalworking_tools_l0", 100));
        var noWorkers = produce(state, id, 0, 240);
        assertEquals(0, stock(noWorkers, HOME, "metalworking_tools_l1"));
        var noPower = produce(state, id, 10, 0);
        assertEquals(0, stock(noPower, HOME, "metalworking_tools_l1"));
        var repeated = new IndustryProcessor().processIndustrialProduction(reload(state));
        assertEquals(state.industrialFacilities(), repeated.industrialFacilities(), "Completed projects do not install machinery twice");
    }

    @Test void coordinatedEngineTickPublishesAndRestoresGenerationCompletionWithoutLeakingIntoANewWorld() throws Exception {
        var initial = new GalaxyGenerator().generateGameState(1, 0, GameStartScenario.values()[0]);
        var engine = new SpaceConquestEngine(42); engine.applyGameState(initial); engine.stepTurn();
        var before = engine.getGameState(); String owner = before.empires().getFirst().id();
        var command = new StartResearchCommand(owner, APP, true, 1, null, new ResearchGeneration(1, false));
        assertTrue(command.validate(before)); var queued = command.apply(before); var project = queued.researchProjects().getFirst();
        // Put the paid project at its completion boundary; the actual coordinated payroll must fund the final work.
        queued = queued.withResearchProjects(List.of(new ResearchProject(project.id(), owner, APP, true,
                project.requiredPoints() - .001, project.requiredPoints(), 1, 1, project.decision(), project.generation())));
        engine.applyGameState(queued); engine.stepTurn();
        var completed = engine.getGameState();
        assertEquals(1, completed.developmentKnowledge().level(completed, owner, APP));
        assertTrue(completed.researchProjects().isEmpty());
        engine.applyGameState(reload(completed));
        assertEquals(completed.developmentKnowledge(), engine.getGameState().developmentKnowledge());
        engine.reset(initial);
        assertTrue(engine.getGameState().developmentKnowledge().levelsByEmpire().isEmpty());
    }

    @Test void corporateConstructionUsesAffiliatedKnowledgeAndPaysForTheSameInstalledEquipment() throws Exception {
        var state = stock(world(List.of("industrial_production", APP)), HOME, "metalworking_tools_l0", 100);
        state = state.withCorporations(List.of(new Corporation("corp", "Tools", OWNER, HOME, "METALLURGY", 1e6, List.of(), List.of(), List.of())));
        double treasury = state.empires().getFirst().treasuryCredits();
        var command = new BuildDevelopedFactoryCommand("corp", HOME, APP, 1, 1, null);
        assertTrue(command.validate(state)); state = command.apply(state);
        String id = state.industrialFacilities().getFirst().id();
        assertEquals(List.of(id), state.corporations().getFirst().ownedFacilityIds());
        state = complete(reload(state));
        assertEquals(IndustrialFacility.PRIVATE_CORPORATE, facility(state, id).ownershipType());
        assertEquals(0, stock(state, HOME, "metalworking_tools_l0"));
        assertTrue(state.corporations().getFirst().liquidCapitalReserves() < 1e6);
        assertEquals(treasury, state.empires().getFirst().treasuryCredits());
        assertEquals(100, DevelopedFactory.installation(facility(state, id)).machinery().getFirst().kg());
    }

    @Test void explicitEquipmentDemandListsANewGoodAndBuysOnlyRealOutputWithBuyerFunds() throws Exception {
        var state = world(List.of());
        long turn = state.turn();
        state = state.withCommercialHubs(state.commercialHubs().stream().map(h -> {
            var orders = new HashMap<>(h.activeOrders()); orders.keySet().removeIf(id -> id.startsWith("metalworking_tools_"));
            return h.withInventory(turn, h.currentStoredWeightKg(), orders);
        }).toList());
        state = complete(build(0, 1, null).apply(state)); String id = state.industrialFacilities().getFirst().id();
        state = produce(state, id, 10, 24);
        assertEquals(100, state.industryAccounts().getFirst().unsoldStockKg().get("metalworking_tools_l0"));
        var request = new RequestFactoryEquipmentStockCommand(OWNER, HOME, APP, 1, 1, null);
        assertTrue(request.validate(state)); state = request.apply(state);
        assertEquals(0, stock(state, HOME, "metalworking_tools_l0"), "A buyer request does not create stock");
        state = state.withCommercialHubs(new com.spaceconquest.engine.market.MarketDemandProcessor().refresh(state, List.of()));
        var poor = state.toBuilder().marketAccounts(state.marketAccounts().stream()
                .map(a -> a.hubId().equals("hub-" + HOME) ? new MarketAccount(a.hubId(), 0) : a).toList()).build();
        poor = produce(poor, id, 0, 0);
        assertEquals(0, stock(poor, HOME, "metalworking_tools_l0"));
        state = produce(state, id, 0, 0);
        assertEquals(100, stock(state, HOME, "metalworking_tools_l0"), 1e-6);
        assertTrue(state.industryAccounts().getFirst().unsoldStockKg().isEmpty());
        assertTrue(state.marketAccounts().stream().filter(a -> a.hubId().equals("hub-" + HOME)).findFirst().orElseThrow().unsettledSalesCredits() < 1e8);
        assertEquals(100, reload(state).commercialHubs().stream().filter(h -> h.entityId().equals(HOME)).findFirst().orElseThrow()
                .stockTargets().get("metalworking_tools_l0").targetStockKg());
    }

    @Test void machineryRequestsUseSharedSizeScalingAndExpansionOnlyRequestsTheDifference() throws Exception {
        var state = world(List.of("industrial_production", APP));
        var request = new RequestFactoryEquipmentStockCommand(OWNER, HOME, APP, 1, 10, null);
        assertTrue(request.validate(state));
        var requested = request.apply(state);
        assertEquals(100 * Math.pow(1.5, 9), requested.commercialHubs().stream().filter(h -> h.entityId().equals(HOME))
                .findFirst().orElseThrow().stockTargets().get("metalworking_tools_l0").targetStockKg(), 1e-8);
        state = complete(build(0, 1, null).apply(state));
        String id = state.industrialFacilities().getFirst().id();
        assertFalse(new RequestFactoryEquipmentStockCommand(OWNER, HOME, APP, 1, 11, null).validate(state));
        state = stock(state, HOME, "metalworking_tools_l0", 100);
        state = complete(build(1, 1, id).apply(state));
        var expanded = new RequestFactoryEquipmentStockCommand(OWNER, HOME, APP, 1, 3, id).apply(state);
        assertEquals(125, expanded.commercialHubs().stream().filter(h -> h.entityId().equals(HOME))
                .findFirst().orElseThrow().stockTargets().get("metalworking_tools_l0").targetStockKg(), 1e-8);
    }

    private GameState world(List<String> known) throws Exception {
        var owner = new Empire(OWNER, "Owner", "human", "Individualist", 1e8, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var state = ResearchTestWorld.staffed(GameState.builder().empires(List.of(owner)).build());
        var system = state.solarSystems().getFirst(); var planets = new ArrayList<>(system.planets());
        planets.add(new Planet("colony", "Colony", "", 2, 3.7, 1, 0, 6000, "terrestrial", "none", false, 1, List.of(), List.of(), List.of()));
        var hubs = new ArrayList<CommercialHub>();
        for (String body : List.of(HOME, "colony")) {
            var orders = new HashMap<String, MarketOrder>();
            for (String id : List.of("steel", "refined_copper", "silicon")) orders.put(id, new MarketOrder(id, 100000, 0, 1, 0));
            for (int n = 0; n < 3; n++) { String id = "metalworking_tools_l" + n; orders.put(id, new MarketOrder(id, 0, 10000, 5, 0)); }
            hubs.add(new CommercialHub("hub-" + body, body, 0, 1e9, 300000, 10, orders));
        }
        return state.toBuilder().solarSystems(List.of(new SolarSystem(system.id(), system.name(), system.description(), system.x(), system.y(),
                system.z(), system.sunMass(), system.sunDiameter(), system.sunColor(), planets, system.asteroidBelts())))
                .commercialHubs(hubs).marketAccounts(hubs.stream().map(h -> new MarketAccount(h.id(), 1e8)).toList()).build();
    }
    private GameState research(GameState state, ResearchGeneration generation) {
        var command = new StartResearchCommand(OWNER, APP, true, 10, null, generation);
        assertTrue(command.validate(state)); state = command.apply(state);
        for (int day = 0; !state.researchProjects().isEmpty() && day < 200; day++) {
            var result = new ResearchTickProcessor().process(state, List.of(), new ResearchProcessor(new Random() {
                @Override public double nextDouble() { return .6; }
            }));
            state = state.toBuilder().turn(state.turn() + 1).empires(result.empires()).researchProjects(result.projects())
                    .applicationOptimizations(result.optimizations()).researchHistory(result.history()).developmentKnowledge(result.knowledge()).build();
        }
        assertTrue(state.researchProjects().isEmpty()); return state;
    }
    private GameState produce(GameState state, String id, int workers, double kwh) {
        var result = new IndustryMarketProcessor().process(state, Map.of(id, workers), Map.of(), Map.of(id, workers),
                Map.of(id, new ProductionWork.EnergyBudget(kwh, 0)));
        return state.toBuilder().commercialHubs(result.hubs()).empires(result.empires()).corporations(result.corporations())
                .marketAccounts(result.marketAccounts()).industryAccounts(result.industryAccounts()).build();
    }
    private GameState complete(GameState state) {
        for (int day = 0; !state.expansionProjects().isEmpty() && day < 20; day++) state = new IndustryProcessor().processIndustrialProduction(state);
        assertTrue(state.expansionProjects().isEmpty()); return state;
    }
    private GameState knowledge(GameState state, List<String> ids) {
        var old = state.empires().getFirst();
        return state.withEmpires(List.of(new Empire(old.id(), old.name(), old.raceId(), old.societyStructure(), old.treasuryCredits(), 0,
                old.controlledSystemIds(), old.ministries(), old.systemGovernorAssignments(), ids, old.activeShipDesignIds())));
    }
    private GameState stock(GameState state, String body, String material, double kg) {
        return state.withCommercialHubs(state.commercialHubs().stream().map(h -> {
            if (!h.entityId().equals(body)) return h;
            var orders = new HashMap<>(h.activeOrders()); var previous = orders.get(material);
            orders.put(material, new MarketOrder(material, kg, previous.demandKg(), previous.pricePerKg(), 0));
            return h.withInventory(state.turn(), h.currentStoredWeightKg() + kg - previous.supplyKg(), orders);
        }).toList());
    }
    private double stock(GameState state, String body, String material) { return state.commercialHubs().stream().filter(h -> h.entityId().equals(body)).findFirst().orElseThrow().activeOrders().get(material).supplyKg(); }
    private IndustrialFacility facility(GameState state, String id) { return state.industrialFacilities().stream().filter(f -> f.id().equals(id)).findFirst().orElseThrow(); }
    private BuildDevelopedFactoryCommand build(int level, int size, String id) { return new BuildDevelopedFactoryCommand(OWNER, HOME, APP, level, size, id); }
    private GameState reload(GameState state) throws Exception {
        var manager = new SaveGameManager(directory); var file = manager.save("tools", state, 1, GameClock.START_TIME.toString());
        return manager.load(file.toFile()).toGameState(state.turn(), state.status());
    }
}
