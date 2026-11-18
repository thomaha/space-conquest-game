package com.spaceconquest.control;

import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.economy.HouseholdEconomyProcessor;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.*;
import com.spaceconquest.engine.technology.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class WaterDevelopmentLifecycleTest {
    private static final List<String> APPLICATIONS = List.of("water_ice_mining", "surface_water_treatment", "ice_water_treatment", "water_electrolysis");
    @TempDir Path directory;

    @Test void allSizesScaleCapacityEnergyAndCompleteConstructionBillsTogether() {
        var state = stock(world(), "metalworking_tools_l0", 10_000_000);
        for (String app : APPLICATIONS) {
            var generation = DevelopmentKnowledge.definition(app).generation(1); var recipe = generation.recipe();
            for (int size = 1; size <= FactorySizing.MAX_SIZE; size++) {
                double scale = FactorySizing.multiplier(size); var quote = build(app, size, null).quote(state);
                assertTrue(quote.valid(), app + " size " + size + ": " + quote.blocker());
                assertEquals(generation.equipment().getFirst().quantityKg() * scale, quote.materialsKg().get("metalworking_tools_l0"), 1e-8);
                generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * scale, quote.materialsKg().get(id), 1e-8));
                assertEquals(500 * scale, quote.work(), 1e-8);
                var equipment = quote.equipment(); int crew = Math.toIntExact(equipment.referenceCrew());
                var factory = new IndustrialFacility("preview", "world", app, "corp", IndustrialFacility.PRIVATE_CORPORATE,
                        1, crew, equipment.operatorProfession(), false, 0, equipment);
                var production = ProductionWork.quote(state, factory, crew);
                assertEquals(scale, production.batchesPerDay(), 1e-8, production.blocker());
                assertEquals(recipe.work().energyKwhPerBatch() * scale, production.energyKwh(), 1e-8);
            }
            assertFalse(build(app, 11, null).validate(state));
            assertFalse(build(app, 1, null).validate(stock(state, "metalworking_tools_l0", 0)));
            var owner = state.empires().getFirst();
            var unknown = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                    owner.treasuryCredits(), 0, owner.controlledSystemIds(), List.of(), Map.of(), List.of("electricity", "industrial_production"), List.of())));
            assertFalse(build(app, 1, null).validate(unknown));
            for (String support : generation.constructionRequirements().keySet()) {
                var known = owner.unlockedTechIds().stream().filter(id -> !id.equals(support)).toList();
                var missing = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                        owner.treasuryCredits(), 0, owner.controlledSystemIds(), List.of(), Map.of(), known, List.of())));
                assertFalse(build(app, 1, null).validate(missing), app + " requires " + support);
            }
        }
    }

    @Test void purchasedMachineryAndPausedSizeExpansionSurviveDiskReload() throws Exception {
        for (String app : APPLICATIONS) {
            var state = complete(build(app, 1, null).apply(world()));
            var factory = state.industrialFacilities().getFirst(); double tools = DevelopedFactory.installation(factory).machinery().getFirst().kg();
            double expansionFraction = FactorySizing.multiplier(2) - FactorySizing.multiplier(1);
            double constructionTools = state.businessLedger().constructionTeams().values().stream()
                    .mapToDouble(team -> team.equipmentKg().getOrDefault("metalworking_tools_l0", 0.0)).sum();
            assertEquals(10000 - tools - constructionTools, stock(state, "metalworking_tools_l0"));
            var expand = build(app, 2, factory.id()); var quote = expand.quote(state);
            assertTrue(quote.valid(), quote.blocker()); assertEquals(tools * expansionFraction, quote.materialsKg().get("metalworking_tools_l0"), 1e-8);
            assertEquals(200 * expansionFraction, quote.work(), 1e-8); assertEquals(500 * expansionFraction, quote.materialsKg().get("refined_iron"), 1e-8);
            state = new IndustryProcessor().processIndustrialProduction(stock(expand.apply(state), "metalworking_tools_l0", 0));
            assertFalse(state.expansionProjects().isEmpty());
            assertEquals(1, DevelopedFactory.installation(state.industrialFacilities().getFirst()).size());
            var loaded = reload(state); assertEquals(state.expansionProjects(), loaded.expansionProjects());
            state = complete(stock(loaded, "metalworking_tools_l0", tools * expansionFraction)); factory = state.industrialFacilities().getFirst();
            assertEquals(2, DevelopedFactory.installation(factory).size()); assertEquals(0, stock(state, "metalworking_tools_l0"));
            assertEquals(tools * FactorySizing.multiplier(2), DevelopedFactory.installation(factory).machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum());
            assertEquals(state.industrialFacilities(), reload(state).industrialFacilities());
        }
    }

    @Test void largerInstallationsRespectFiniteIceFeedstockAndAvailableElectricity() throws Exception {
        for (String app : List.of("ice_water_treatment", "water_electrolysis")) {
            var state = complete(build(app, 2, null).apply(world())); var factory = state.industrialFacilities().getFirst();
            var recipe = IndustryRecipeCatalog.find(app); String input = recipe.inputsKg().keySet().iterator().next();
            state = stock(state, input, 500); double energy = recipe.work().energyKwhPerBatch();
            var result = produce(reload(state), factory, energy * 2);
            var receipt = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg / 2, receipt.producedKg().get(id), 1e-8));
            assertEquals(energy / 2, result.productionEnergyKwh().get("world"), 1e-8);
            double inputPrice = result.hubs().getFirst().activeOrders().get(input).pricePerKg();
            assertEquals(500 * inputPrice * 1.05, receipt.inputCostsCredits(), 1e-8);
            var limited = produce(stock(state, input, 2000), factory, energy / 4);
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg / 4, limited.industryAccounts().getFirst().producedKg().get(id), 1e-8));
            assertEquals(energy / 4, limited.productionEnergyKwh().get("world"), 1e-8);
            assertEquals(0, produce(state, factory, 0).industryAccounts().getFirst().producedKg().size());
        }
    }

    @Test void surfaceWaterAndDiscoveredIceRemainAuthoritativeAfterExpansionAndReload() throws Exception {
        var state = complete(build("surface_water_treatment", 2, null).apply(world())); var factory = state.industrialFacilities().getFirst();
        var wet = produce(state, factory, .6); assertEquals(1500.0, wet.industryAccounts().getFirst().producedKg().get("purified_water"), 1e-8);
        var planet = state.solarSystems().getFirst().planets().getFirst(); var system = state.solarSystems().getFirst();
        var dry = new Planet(planet.id(), planet.name(), planet.description(), planet.mass(), planet.gravity(), planet.distance(), planet.inclination(),
                planet.diameter(), planet.type(), planet.atmosphere(), false, 0, planet.resources(), planet.moons(), planet.populations());
        state = reload(state.withSolarSystems(List.of(new SolarSystem(system.id(), system.name(), system.description(), system.x(), system.y(), system.z(),
                system.sunMass(), system.sunDiameter(), system.sunColor(), List.of(dry), system.asteroidBelts()))));
        assertFalse(build("surface_water_treatment", 1, null).validate(state)); assertTrue(produce(state, factory, .6).industryAccounts().getFirst().producedKg().isEmpty());
        state = complete(build("water_ice_mining", 2, null).apply(world())); factory = state.industrialFacilities().getFirst();
        state = state.withGeologicalDeposits(List.of(deposit("live", "world", 1250, true), deposit("hidden", "world", 1e5, false), deposit("remote", "mars", 1e5, true)));
        var result = produce(reload(state), factory, 75);
        assertEquals(1250.0, result.industryAccounts().getFirst().producedKg().get("water_ice"), 1e-8);
        assertEquals(62.5, result.productionEnergyKwh().get("world"), 1e-8);
        assertEquals(0, result.deposits().stream().filter(d -> d.id().equals("live")).findFirst().orElseThrow().remainingVolumeKg());
        assertTrue(result.deposits().stream().filter(d -> !d.id().equals("live")).allMatch(d -> d.remainingVolumeKg() == 1e5));
        state = state.toBuilder().geologicalDeposits(result.deposits()).commercialHubs(result.hubs()).build();
        assertTrue(produce(reload(state), factory, 75).industryAccounts().getFirst().producedKg().isEmpty());
    }

    @Test void insufficientHubStorageRetainsProducedMassAtTheFacility() throws Exception {
        var state = complete(build("surface_water_treatment", 2, null).apply(world())); var factory = state.industrialFacilities().getFirst();
        var hub = state.commercialHubs().getFirst();
        state = state.withCommercialHubs(List.of(new CommercialHub(hub.id(), hub.entityId(), 0, hub.currentStoredWeightKg() + 250, hub.currentStoredWeightKg(), 10, hub.activeOrders())));
        var result = produce(state, factory, .6); var receipt = result.industryAccounts().getFirst();
        assertEquals(1500.0, receipt.producedKg().get("purified_water"), 1e-8);
        assertEquals(250.0, receipt.soldKg().get("purified_water"), 1e-8); assertEquals(1250.0, receipt.unsoldStockKg().get("purified_water"), 1e-8);
        assertTrue(result.hubs().getFirst().currentStoredWeightKg() <= result.hubs().getFirst().storageCapacityKg());
        receipt.producedKg().forEach((id, kg) -> assertEquals(kg, receipt.soldKg().getOrDefault(id, 0.0) + receipt.unsoldStockKg().getOrDefault(id, 0.0), 1e-8));
        state = reload(state.toBuilder().commercialHubs(result.hubs()).industryAccounts(result.industryAccounts()).build());
        var retained = produce(state, factory, 0).industryAccounts().getFirst();
        assertEquals(receipt.unsoldStockKg(), retained.unsoldStockKg()); assertTrue(retained.soldKg().isEmpty());
    }

    @Test void normalPaidWaterChainUsesFiniteIceAndSellsGasAcrossCheckpoint() throws Exception {
        var state = world();
        for (String app : APPLICATIONS) state = build(app, 2, null).apply(state);
        state = complete(state); var facilities = new ArrayList<>(state.industrialFacilities());
        facilities.add(com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("solar", "world", "solar_power", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0)));
        state = state.toBuilder().industrialFacilities(facilities).industryAccounts(List.of(IndustryAccount.empty("solar").withOperatingCash(50000)))
                .geologicalDeposits(List.of(deposit("ice", "world", 50000, true))).build();
        var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
        for (String material : List.of("food_matrix", "consumer_goods", "luxury_goods")) orders.put(material, new MarketOrder(material, 1e6, 0, 2, 0));
        var targets = new HashMap<String, HubStockTarget>();
        for (String material : List.of("water_ice", "purified_water", "oxygen_gas", "hydrogen_gas")) targets.put(material, new HubStockTarget(20000, 20000, true));
        state = state.withCommercialHubs(List.of(new CommercialHub(hub.id(), hub.entityId(), 0, 1e9, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders, targets)));
        var engine = new SpaceConquestEngine(42); engine.applyGameState(state); SpaceConquestEngine resumed = null;
        var contracted = new HashSet<String>(); var produced = new HashMap<String, Double>(); var sales = new HashMap<String, Double>();
        for (int day = 0; day < 25; day++) {
            state = engine.getGameState();
            for (var factory : state.industrialFacilities()) if (APPLICATIONS.contains(factory.applicationId()) && !contracted.contains(factory.applicationId())) {
                var recipe = IndustryRecipeCatalog.find(factory.applicationId());
                String product = recipe.outputsKg().keySet().stream().filter(id -> !recipe.factory().byproductMaterialIds().contains(id)).findFirst().orElseThrow();
                var forecast = GridSupplyPricing.forecast(state);
                var offer = FacilitySupplyPricing.offers(state, state.commercialHubs().getFirst(), forecast.tariffs().getOrDefault("world", .02),
                        forecast.productionEnergyKwh(), factory.id(), product).stream().filter(o -> o.materialId().equals(product)).findFirst().orElse(null);
                if (offer == null) continue;
                var ordered = SupplyProcurement.accept(state, "contract-" + factory.applicationId(), factory.id(), "hub", product, 1000,
                        offer.retailPricePerKg() * IndustryMarketProcessor.WHOLESALE_SHARE * 1.1, state.turn() + 40);
                if (ordered != state) { contracted.add(factory.applicationId()); state = ordered; }
            }
            engine.applyGameState(state); engine.stepTurn(); state = engine.getGameState();
            for (var factory : state.industrialFacilities()) if (APPLICATIONS.contains(factory.applicationId())) {
                var account = state.industryAccounts().stream().filter(a -> a.facilityId().equals(factory.id())).findFirst().orElseThrow();
                if (account.producedKg().isEmpty()) continue;
                produced.merge(factory.applicationId(), account.producedKg().values().stream().mapToDouble(Double::doubleValue).sum(), Double::sum);
                sales.merge(factory.applicationId(), account.salesCredits(), Double::sum);
                assertTrue(account.wageCostsCredits() > 0 && account.powerCostsCredits() > 0);
                if (!IndustryRecipeCatalog.find(factory.applicationId()).inputsKg().isEmpty()) assertTrue(account.inputCostsCredits() > 0);
            }
            if (resumed != null) {
                // No new contracts remain after the checkpoint; both paths use only their saved resources.
                resumed.stepTurn(); var restored = resumed.getGameState();
                assertEquals(state.commercialHubs(), restored.commercialHubs()); assertEquals(state.industryAccounts(), restored.industryAccounts());
                assertEquals(state.geologicalDeposits(), restored.geologicalDeposits()); assertEquals(state.corporations(), restored.corporations());
                assertEquals(state.businessLedger(), restored.businessLedger()); assertEquals(state.empires(), restored.empires());
                assertEquals(state.marketAccounts(), restored.marketAccounts()); assertEquals(state.powerGrids(), restored.powerGrids());
            }
            if (day == 9) { assertTrue(contracted.containsAll(APPLICATIONS), contracted.toString()); resumed = new SpaceConquestEngine(42); resumed.applyGameState(reload(state)); }
        }
        assertTrue(produced.keySet().containsAll(APPLICATIONS)); assertTrue(APPLICATIONS.stream().allMatch(app -> sales.getOrDefault(app, 0.0) > 0));
        assertEquals(produced.get("water_ice_mining"), 50000 - state.geologicalDeposits().getFirst().remainingVolumeKg(), 1e-7);
    }

    private GameState world() {
        var state = new AIPowerInvestmentTest().world("surface_water_treatment", "breathable", true); var owner = state.empires().getFirst();
        var known = new ArrayList<>(owner.unlockedTechIds()); known.addAll(APPLICATIONS); known.add("solar_power");
        state = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), owner.treasuryCredits(), 0,
                owner.controlledSystemIds(), owner.ministries(), owner.systemGovernorAssignments(), known, owner.activeShipDesignIds())))
                .withCorporations(List.of(new Corporation("corp", "Water", "owner", "world", "AGRICULTURE", 1e8, List.of(), List.of(), List.of())))
                .withMarketAccounts(List.of(new MarketAccount("hub", 1e8)));
        var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
        for (String id : List.of("water_ice", "purified_water", "oxygen_gas", "hydrogen_gas")) orders.put(id, new MarketOrder(id, 0, 10000, 1, 1));
        return state.withCommercialHubs(List.of(hub.withInventory(0, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
    }
    private BuildDevelopedFactoryCommand build(String app, int size, String facility) { return new BuildDevelopedFactoryCommand("corp", "world", app, 1, size, facility); }
    private GameState complete(GameState state) throws Exception {
        for (int day = 0; day < 60 && !state.expansionProjects().isEmpty(); day++) {
            var payroll = new HouseholdEconomyProcessor().process(state, DataModelLoader.loadRaces());
            state = state.toBuilder().empires(payroll.empires()).corporations(payroll.corporations())
                    .householdAccounts(payroll.householdAccounts()).commercialHubs(payroll.commercialHubs())
                    .marketAccounts(payroll.marketAccounts()).businessLedger(payroll.businessLedger())
                    .industryAccounts(payroll.industryAccounts().stream().map(account -> account.withPaidWorkers(
                            payroll.paidWorkersByFacility().getOrDefault(account.facilityId(), 0))).toList()).build();
            state = new IndustryProcessor().processIndustrialProduction(state, payroll.paidWorkersByFacility())
                    .withTurn(state.turn() + 1);
        }
        assertTrue(state.expansionProjects().isEmpty(), state.expansionProjects() + " teams=" + state.businessLedger().constructionTeams().values()); return state;
    }
    private IndustryMarketProcessor.TurnResult produce(GameState state, IndustrialFacility factory, double energy) {
        var crew = Map.of(factory.id(), factory.allocatedWorkers());
        return new IndustryMarketProcessor().process(state, crew, Map.of(), crew, Map.of(factory.id(), new ProductionWork.EnergyBudget(energy, 0)));
    }
    private GeologicalDeposit deposit(String id, String body, double kg, boolean discovered) { return new GeologicalDeposit(id, body, "water_ice", kg, kg, 1, discovered, "corp"); }
    private double stock(GameState state, String id) { return state.commercialHubs().getFirst().activeOrders().get(id).supplyKg(); }
    private GameState stock(GameState state, String id, double kg) {
        var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders()); var old = orders.get(id);
        orders.put(id, new MarketOrder(id, kg, old.demandKg(), old.pricePerKg(), old.shortcomingScore()));
        return state.withCommercialHubs(List.of(hub.withInventory(state.turn(), orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
    }
    private GameState reload(GameState state) throws Exception {
        var file = directory.resolve("water.scsave").toFile(); var saves = new SaveGameManager(directory);
        saves.save(file, state, 1, GameClock.START_TIME.toString()); return saves.load(file).toGameState(state.turn(), state.status());
    }
}
