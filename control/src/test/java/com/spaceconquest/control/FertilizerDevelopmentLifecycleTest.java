package com.spaceconquest.control;

import com.spaceconquest.control.ai.*;
import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.*;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class FertilizerDevelopmentLifecycleTest {
    private static final List<String> MINES = List.of("nitrates_mining", "phosphates_mining", "potash_mining");
    @TempDir Path directory;

    @Test void everySizeDeclaresPhysicalMachineryMaterialsWorkCapacityAndElectricity() throws Exception {
        var state = world();
        for (String app : MINES) {
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(Map.of("industrial_production", 1), generation.researchRequirements());
            for (int size = 1; size <= 10; size++) {
                double scale = FactorySizing.multiplier(size); var quote = build(app, size, null).quote(state);
                assertTrue(quote.valid(), quote.blocker()); assertEquals(200 * scale, quote.materialsKg().get("metalworking_tools_l0"), 1e-8);
                generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * scale, quote.materialsKg().get(id), 1e-8));
                assertEquals(500 * scale, quote.work(), 1e-8);
                var equipment = quote.equipment(); int workers = Math.toIntExact(equipment.referenceCrew());
                var facility = new IndustrialFacility("preview", "research-world", app, "owner", IndustrialFacility.PUBLIC_STATE,
                        1, workers, equipment.operatorProfession(), false, 0, equipment);
                var work = ProductionWork.quote(state, facility, workers);
                assertEquals(scale, work.batchesPerDay(), 1e-9, work.blocker()); assertEquals(50 * scale, work.energyKwh(), 1e-8);
                assertEquals(Math.ceil(100 * scale), workers);
            }
            assertFalse(build(app, 11, null).validate(state));
            assertFalse(new BuildDevelopedFactoryCommand("owner", "research-world", app, 2, 1, null).validate(state));
            assertFalse(build(app, 1, null).validate(stock(state, "metalworking_tools_l0", 0)));
            for (String missing : List.of(app, "industrial_production")) {
                var owner = state.empires().getFirst();
                var unknown = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), owner.treasuryCredits(),
                        0, owner.controlledSystemIds(), List.of(), Map.of(), owner.unlockedTechIds().stream().filter(id -> !id.equals(missing)).toList(), List.of())));
                assertFalse(build(app, 1, null).validate(unknown));
            }
        }
    }

    @Test void paidConstructionAndPausedExpansionRetainMachineryAndResumeAfterReload() throws Exception {
        for (String app : MINES) {
            var state = world(); double initialCash = state.empires().getFirst().treasuryCredits();
            state = complete(build(app, 1, null).apply(state)); var facility = mine(state, app);
            assertEquals(1e6 - 200, stock(state, "metalworking_tools_l0"), 1e-8);
            var expand = build(app, 2, facility.id()); var quote = expand.quote(state);
            assertTrue(quote.valid(), quote.blocker()); assertEquals(100, quote.work());
            assertEquals(100, quote.materialsKg().get("metalworking_tools_l0")); assertEquals(250, quote.materialsKg().get("refined_iron"));
            state = stock(expand.apply(state), "metalworking_tools_l0", 0);
            state = new IndustryProcessor().processIndustrialProduction(state); assertFalse(state.expansionProjects().isEmpty());
            assertEquals(1, DevelopedFactory.installation(mine(state, app)).size());
            state = complete(stock(reload(state), "metalworking_tools_l0", 100)); facility = mine(state, app);
            assertEquals(2, DevelopedFactory.installation(facility).size()); assertEquals(150, facility.allocatedWorkers());
            assertEquals(300, DevelopedFactory.installation(facility).machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum());
            assertEquals(0, stock(state, "metalworking_tools_l0")); assertTrue(state.empires().getFirst().treasuryCredits() < initialCash);
            assertEquals(state.industrialFacilities(), reload(state).industrialFacilities());
        }
    }

    @Test void extractionHonorsDiscoveredMatchingDepositsPowerAndExhaustionAcrossReload() throws Exception {
        for (String app : MINES) {
            var state = complete(build(app, 2, null).apply(world())); var facility = mine(state, app); String material = product(app);
            state = state.withGeologicalDeposits(List.of(deposit("live", material, 1250, true, "research-world"),
                    deposit("hidden", material, 10000, false, "research-world"), deposit("remote", material, 10000, true, "mars"),
                    deposit("other", "carbon", 10000, true, "research-world")));
            var limited = produce(state, facility, 25);
            assertEquals(500, account(limited.industryAccounts(), facility.id()).producedKg().get(material), 1e-8);
            assertEquals(25, limited.productionEnergyKwh().get("research-world"), 1e-8);
            state = settled(state, limited); var rest = produce(reload(state), facility, 1000);
            assertEquals(750, account(rest.industryAccounts(), facility.id()).producedKg().get(material), 1e-8);
            assertEquals(0, rest.deposits().stream().filter(d -> d.id().equals("live")).findFirst().orElseThrow().remainingVolumeKg());
            assertTrue(rest.deposits().stream().filter(d -> !d.id().equals("live")).allMatch(d -> d.remainingVolumeKg() == 10000));
            var stopped = produce(reload(settled(state, rest)), facility, 1000);
            assertTrue(account(stopped.industryAccounts(), facility.id()).producedKg().isEmpty()); assertTrue(stopped.productionEnergyKwh().isEmpty());
        }
    }

    @Test void publicAiQuotesRealMiningEquipmentAndRejectsMissingStockPowerAndExhaustedSources() throws Exception {
        for (String app : MINES) {
            var state = complete(build(app, 1, null).apply(world())); var facility = mine(state, app);
            state = state.withIndustryAccounts(state.industryAccounts().stream().map(a -> a.facilityId().equals(facility.id())
                    ? a.withOperatingCash(50000).withPaidWorkers(facility.allocatedWorkers()) : a).toList());
            state = demand(state, product(app), 1000000);
            var goal = new SupplyChainNeeds.Goal("research-world", app, product(app)); var owner = state.empires().getFirst();
            var assessment = SupplyExpansionQuote.assess(state, owner, goal); assertNotNull(assessment.quote(), assessment.reason());
            assertNull(SupplyExpansionQuote.assess(stock(state, "metalworking_tools_l0", 0), owner, goal).quote());
            assertNull(SupplyExpansionQuote.assess(state.withGeologicalDeposits(List.of()), owner, goal).quote());
            var noPower = state.withIndustrialFacilities(List.of(facility));
            assertTrue(SupplyExpansionQuote.assess(noPower, owner, goal).additionalPowerKw() > 0);
            var command = new RequestAISupplyExpansionCommand("owner", facility.id(), 2); assertTrue(command.validate(state));
            state = command.apply(state); assertFalse(command.validate(state));
            assertEquals(100, state.expansionProjects().getFirst().requiredMaterialsKg().get("metalworking_tools_l0"));
            state = complete(reload(state)); assertEquals(2, DevelopedFactory.installation(mine(state, app)).size());
        }
    }

    @Test void finitePaidFertilizerExtractionFeedsHarvestAndProcessedFoodWithMatchingCheckpointReplay() throws Exception {
        var state = world();
        for (String app : MINES) state = build(app, 2, null).apply(state);
        state = build("industrial_soil_cultivation", 2, null).apply(state); state = build("food_processing", 1, null).apply(state);
        state = complete(state);
        for (String material : List.of("nitrates", "phosphates", "potash", "food_matrix", "harvested_crops", "agricultural_biomass")) state = stock(state, material, 0);
        var hub = state.commercialHubs().getFirst(); var targets = new HashMap<String, HubStockTarget>();
        for (String material : List.of("nitrates", "phosphates", "potash", "food_matrix", "harvested_crops"))
            targets.put(material, new HubStockTarget(100000, 100000, true));
        state = state.withCommercialHubs(List.of(hub.withStockTargets(targets)));
        var engine = new SpaceConquestEngine(42); engine.applyGameState(state); SpaceConquestEngine resumed = null;
        var operations = new EmpireOperatingCapitalPlanner(); var resumedOperations = new EmpireOperatingCapitalPlanner();
        var contracted = new HashSet<String>(); var resumedContracts = new HashSet<String>(); var produced = new HashMap<String, Double>(); var sold = new HashSet<String>();
        for (int day = 0; day < 140; day++) {
            state = contracts(support(engine.getGameState(), operations), contracted); engine.applyGameState(state);
            engine.stepTurn(); state = engine.getGameState();
            for (var facility : state.industrialFacilities()) if (!facility.id().equals("solar")) {
                var receipt = account(state.industryAccounts(), facility.id());
                if (receipt.salesCredits() > 0) sold.add(facility.applicationId());
                if (receipt.producedKg().isEmpty()) continue;
                produced.merge(facility.applicationId(), receipt.producedKg().getOrDefault(product(facility.applicationId()), 0.0), Double::sum);
                assertTrue(receipt.wageCostsCredits() > 0 && receipt.powerCostsCredits() > 0);
                if (!MINES.contains(facility.applicationId())) assertTrue(receipt.inputCostsCredits() > 0);
                if (facility.applicationId().equals("industrial_soil_cultivation")) assertTrue(day + 1 >= 120);
            }
            if (resumed != null) {
                resumed.applyGameState(contracts(support(resumed.getGameState(), resumedOperations), resumedContracts));
                resumed.stepTurn(); var other = resumed.getGameState();
                assertEquals(state.industryAccounts(), other.industryAccounts()); assertEquals(state.geologicalDeposits(), other.geologicalDeposits());
                assertEquals(state.commercialHubs(), other.commercialHubs()); assertEquals(state.businessLedger(), other.businessLedger());
                assertEquals(state.marketAccounts(), other.marketAccounts()); assertEquals(state.empires(), other.empires());
                assertEquals(state.powerGrids(), other.powerGrids());
            }
            if (day == 44) { assertTrue(contracted.containsAll(MINES)); resumedContracts.addAll(contracted); resumed = new SpaceConquestEngine(42); resumed.applyGameState(reload(state)); }
        }
        var chain = new ArrayList<>(MINES); chain.addAll(List.of("industrial_soil_cultivation", "food_processing"));
        assertTrue(contracted.containsAll(chain), "Contracts: " + contracted + "; production: " + produced); assertTrue(sold.containsAll(chain), "Sales: " + sold);
        assertTrue(chain.stream().allMatch(app -> produced.getOrDefault(app, 0.0) > 0), "Production: " + produced);
        for (String app : MINES) { var source = state.geologicalDeposits().stream().filter(d -> d.id().equals(app)).findFirst().orElseThrow();
            assertEquals(6000 - source.remainingVolumeKg(), produced.get(app), 1e-6); assertEquals(0, source.remainingVolumeKg(), 1e-6); }
    }

    private GameState contracts(GameState state, Set<String> contracted) {
        for (var facility : state.industrialFacilities()) if (!facility.id().equals("solar") && !contracted.contains(facility.applicationId())) {
            String product = product(facility.applicationId()); var forecast = GridSupplyPricing.forecast(state);
            var offer = FacilitySupplyPricing.offers(state, state.commercialHubs().getFirst(), forecast.tariffs().getOrDefault("research-world", .02),
                    forecast.productionEnergyKwh(), facility.id(), product).stream().filter(o -> o.materialId().equals(product)).findFirst().orElse(null);
            if (offer == null) continue;
            var next = SupplyProcurement.accept(state, "contract-" + facility.applicationId(), facility.id(), "hub", product,
                    MINES.contains(facility.applicationId()) ? 6000 : 24000, offer.retailPricePerKg() * IndustryMarketProcessor.WHOLESALE_SHARE * 1.1, state.turn() + 200);
            if (next != state) { state = next; contracted.add(facility.applicationId()); }
        }
        return state;
    }
    private GameState support(GameState state, EmpireOperatingCapitalPlanner planner) { for (var command : planner.plan(state, state.empires().getFirst())) { assertTrue(command.validate(state)); state = command.apply(state); } return state; }
    private GameState world() throws Exception {
        var known = new ArrayList<>(MINES); known.addAll(List.of("industrial_soil_cultivation", "food_processing", "industrial_production", "electricity", "solar_power"));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var state = ResearchTestWorld.staffed(GameState.builder().empires(List.of(owner)).build());
        var planet = new Planet("research-world", "World", "", 5.97e24, 9.81, SolarRadiation.AU_KM, 0, 12742, "terrestrial", "nitrogen_oxygen", true, .3,
                List.of(), List.of(), state.solarSystems().getFirst().planets().getFirst().populations());
        var orders = new HashMap<String, MarketOrder>();
        for (var material : DataModelLoader.loadMaterials()) if (material.equipment() == null || material.id().equals("metalworking_tools_l0"))
            orders.put(material.id(), new MarketOrder(material.id(), 1e6, 0, 1, 0));
        var solar = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("solar", "research-world", "solar_power", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0));
        return state.toBuilder().solarSystems(List.of(new SolarSystem("sol", "Sol", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG, 1392700, "Yellow", List.of(planet), List.of())))
                .commercialHubs(List.of(new CommercialHub("hub", "research-world", 0, 1e12, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e9))).industrialFacilities(List.of(solar))
                .industryAccounts(List.of(IndustryAccount.empty("solar").withOperatingCash(50000).withPaidWorkers(100)))
                .geologicalDeposits(MINES.stream().map(app -> deposit(app, product(app), 6000, true, "research-world")).toList()).build();
    }
    private String product(String app) { return app.equals("industrial_soil_cultivation") ? "harvested_crops" : IndustryRecipeCatalog.find(app).outputsKg().keySet().stream().filter(id -> !IndustryRecipeCatalog.find(app).infrastructure().byproductMaterialIds().contains(id)).findFirst().orElseThrow(); }
    private BuildDevelopedFactoryCommand build(String app, int size, String id) { return new BuildDevelopedFactoryCommand("owner", "research-world", app, 1, size, id); }
    private IndustrialFacility mine(GameState state, String app) { return state.industrialFacilities().stream().filter(f -> f.applicationId().equals(app)).findFirst().orElseThrow(); }
    private IndustryAccount account(List<IndustryAccount> accounts, String id) { return accounts.stream().filter(a -> a.facilityId().equals(id)).findFirst().orElseThrow(); }
    private GeologicalDeposit deposit(String id, String material, double kg, boolean discovered, String body) { return new GeologicalDeposit(id, body, material, kg, kg, 1, discovered, "owner"); }
    private GameState complete(GameState state) { for (int day = 0; day < 20 && !state.expansionProjects().isEmpty(); day++) state = new IndustryProcessor().processIndustrialProduction(state); assertTrue(state.expansionProjects().isEmpty()); return state; }
    private IndustryMarketProcessor.TurnResult produce(GameState state, IndustrialFacility facility, double kwh) { var crew = Map.of(facility.id(), facility.allocatedWorkers()); return new IndustryMarketProcessor().process(state, crew, Map.of(), crew, Map.of(facility.id(), new ProductionWork.EnergyBudget(kwh, 0))); }
    private GameState settled(GameState state, IndustryMarketProcessor.TurnResult result) { return state.toBuilder().empires(result.empires()).commercialHubs(result.hubs()).marketAccounts(result.marketAccounts()).industryAccounts(result.industryAccounts()).geologicalDeposits(result.deposits()).businessLedger(result.businessLedger()).build(); }
    private double stock(GameState state, String material) { return state.commercialHubs().getFirst().activeOrders().get(material).supplyKg(); }
    private GameState stock(GameState state, String material, double kg) { var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders()); var old = orders.get(material); orders.put(material, new MarketOrder(material, kg, old.demandKg(), old.pricePerKg(), old.shortcomingScore())); return state.withCommercialHubs(List.of(hub.withInventory(state.turn(), orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders))); }
    private GameState demand(GameState state, String material, double kg) { var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders()); orders.put(material, new MarketOrder(material, 0, kg, 100, 10)); return state.withCommercialHubs(List.of(hub.withInventory(state.turn(), hub.currentStoredWeightKg(), orders))); }
    private GameState reload(GameState state) throws Exception { var saves = new SaveGameManager(directory); var file = saves.save("fertilizer", state, 1, GameClock.START_TIME.toString()); return saves.load(file.toFile()).toGameState(state.turn(), state.status()); }
}
