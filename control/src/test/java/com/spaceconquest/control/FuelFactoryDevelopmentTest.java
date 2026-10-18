package com.spaceconquest.control;

import com.spaceconquest.control.ai.*;
import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.*;
import com.spaceconquest.engine.ship.*;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class FuelFactoryDevelopmentTest {
    private static final String MINE = "hydrocarbons_mining";
    private static final List<String> APPLICATIONS = List.of(MINE, "rp1_refining", "hydrogen_liquefaction", "oxygen_liquefaction");
    @TempDir Path directory;

    @Test void everySizeScalesApplicationMachineryConstructionWorkAndPowerWithItsResearchGates() throws Exception {
        var state = world(3);
        for (String app : APPLICATIONS) {
            var generation = DevelopmentKnowledge.definition(app).generation(1); double tools = app.equals(MINE) ? 200 : 100;
            for (int size = 1; size <= 10; size++) {
                double scale = FactorySizing.multiplier(size); var quote = build("owner", app, size, null).quote(state);
                assertTrue(quote.valid(), quote.blocker()); assertEquals(tools * scale, quote.materialsKg().get("metalworking_tools_l0"), 1e-8);
                generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * scale, quote.materialsKg().get(id), 1e-8));
                assertEquals(500 * scale, quote.work(), 1e-8);
                var facility = new IndustrialFacility("preview", "research-world", app, "owner", IndustrialFacility.PUBLIC_STATE, 1,
                        Math.toIntExact(quote.equipment().referenceCrew()), quote.equipment().operatorProfession(), false, 0, quote.equipment());
                var work = ProductionWork.quote(state, facility, facility.allocatedWorkers());
                assertEquals(scale, work.batchesPerDay(), 1e-8, work.blocker());
                assertEquals(generation.recipe().work().energyKwhPerBatch() * scale, work.energyKwh(), 1e-7);
            }
            assertFalse(build("owner", app, 11, null).validate(state));
            assertFalse(build("owner", app, 1, null).validate(stock(state, "metalworking_tools_l0", 0)));
            var missingIds = new ArrayList<>(generation.constructionRequirements().keySet()); missingIds.add(app);
            for (String missing : missingIds) {
                var owner = state.empires().getFirst(); var unknown = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                        owner.treasuryCredits(), 0, owner.controlledSystemIds(), List.of(), Map.of(), owner.unlockedTechIds().stream().filter(id -> !id.equals(missing)).toList(), List.of())));
                assertFalse(build("owner", app, 1, null).validate(unknown), app + " requires " + missing);
            }
        }
    }

    @Test void corporateBuildsAndPausedExpansionsPayForActualInstalledMachineryAcrossReload() throws Exception {
        for (String app : APPLICATIONS) {
            var state = world(3); double treasury = state.empires().getFirst().treasuryCredits();
            state = complete(build("company", app, 1, null).apply(state)); var facility = facility(state, app);
            double tools = app.equals(MINE) ? 200 : 100; assertEquals(1e6 - tools, stock(state, "metalworking_tools_l0"));
            var expansion = build("company", app, 2, facility.id()); var quote = expansion.quote(state); assertTrue(quote.valid(), quote.blocker());
            assertEquals(tools / 2, quote.materialsKg().get("metalworking_tools_l0")); assertEquals(100, quote.work());
            assertEquals(250, quote.materialsKg().get("refined_iron"));
            state = new IndustryProcessor().processIndustrialProduction(stock(expansion.apply(state), "metalworking_tools_l0", 0));
            assertFalse(state.expansionProjects().isEmpty()); assertEquals(1, DevelopedFactory.installation(facility(state, app)).size());
            state = complete(stock(reload(state), "metalworking_tools_l0", tools / 2)); facility = facility(state, app);
            assertEquals(2, DevelopedFactory.installation(facility).size());
            assertEquals(tools * 1.5, DevelopedFactory.installation(facility).machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum());
            assertEquals(0, stock(state, "metalworking_tools_l0")); assertEquals(treasury, state.empires().getFirst().treasuryCredits());
            assertTrue(state.corporations().getFirst().liquidCapitalReserves() < 1e9);
            assertEquals(state.industrialFacilities(), reload(state).industrialFacilities());
        }
    }

    @Test void expandedExtractionAndProcessingStopAtFiniteSourceIngredientAndPowerLimits() throws Exception {
        for (String app : APPLICATIONS) {
            var state = complete(build("owner", app, 2, null).apply(world(3))); var facility = facility(state, app); var recipe = IndustryRecipeCatalog.find(app);
            double energy = recipe.work().energyKwhPerBatch();
            if (app.equals(MINE)) state = state.withGeologicalDeposits(List.of(deposit("live", 1250, true, "research-world"), deposit("hidden", 10000, false, "research-world"), deposit("remote", 10000, true, "mars")));
            else state = stock(state, recipe.inputsKg().keySet().iterator().next(), 1250);
            var first = produce(state, facility, energy / 2); assertEquals(recipe.outputsKg().get(product(app)) / 2, account(first.industryAccounts(), facility.id()).producedKg().get(product(app)), 1e-7);
            state = settled(state, first); var rest = produce(reload(state), facility, energy * 2);
            assertEquals(recipe.outputsKg().get(product(app)) * .75, account(rest.industryAccounts(), facility.id()).producedKg().get(product(app)), 1e-7);
            assertEquals(energy * .75, rest.productionEnergyKwh().get("research-world"), 1e-7);
            state = settled(state, rest);
            if (app.equals(MINE)) { assertEquals(0, state.geologicalDeposits().getFirst().remainingVolumeKg()); assertTrue(state.geologicalDeposits().stream().skip(1).allMatch(d -> d.remainingVolumeKg() == 10000)); }
            var stopped = produce(reload(state), facility, energy * 2); assertTrue(account(stopped.industryAccounts(), facility.id()).producedKg().isEmpty());
            assertTrue(stopped.productionEnergyKwh().isEmpty());
        }
    }

    @Test void publicAiExpandsEachFuelSupplierAndRejectsMissingMachineryAndPower() throws Exception {
        for (String app : APPLICATIONS) {
            var state = complete(build("owner", app, 1, null).apply(world(3))); var facility = facility(state, app);
            state = state.withIndustryAccounts(state.industryAccounts().stream().map(a -> a.facilityId().equals(facility.id()) ? a.withPaidWorkers(facility.allocatedWorkers()).withOperatingCash(50000) : a).toList());
            var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders()); orders.put(product(app), new MarketOrder(product(app), 0, 1e6, 100, 10));
            state = state.withCommercialHubs(List.of(hub.withInventory(0, 0, orders)));
            var goal = new SupplyChainNeeds.Goal("research-world", app, product(app)); var owner = state.empires().getFirst();
            var assessment = SupplyExpansionQuote.assess(state, owner, goal); assertNotNull(assessment.quote(), app + ": " + assessment.reason());
            assertNull(SupplyExpansionQuote.assess(stock(state, "metalworking_tools_l0", 0), owner, goal).quote());
            assertTrue(SupplyExpansionQuote.assess(state.withIndustrialFacilities(List.of(facility)), owner, goal).additionalPowerKw() > 0);
            var command = new RequestAISupplyExpansionCommand("owner", facility.id(), 2); assertTrue(command.validate(state)); state = command.apply(state);
            assertFalse(command.validate(state)); state = complete(reload(state)); assertEquals(2, DevelopedFactory.installation(facility(state, app)).size());
        }
    }

    @Test void paidExtractedHydrocarbonsSupplyAnOperatingCombustionGenerator() throws Exception {
        var state = complete(build("owner", MINE, 1, null).apply(world(3))); var mine = facility(state, MINE);
        state = stock(state, "hydrocarbons", 0); var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
        orders.put("hydrocarbons", new MarketOrder("hydrocarbons", 0, 100000, 10, 10)); state = state.withCommercialHubs(List.of(hub.withInventory(0, 0, orders)));
        var result = produce(state, mine, 50); state = settled(state, result);
        assertEquals(1000, stock(state, "hydrocarbons")); assertTrue(account(result.industryAccounts(), mine.id()).salesCredits() > 0);
        var plant = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("combustion", "research-world", "combustion_power", "owner", IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0));
        var accounts = new ArrayList<>(state.industryAccounts()); accounts.add(IndustryAccount.empty(plant.id()).withOperatingCash(50000).withPaidWorkers(100));
        state = state.toBuilder().industrialFacilities(List.of(mine, plant)).industryAccounts(accounts).build();
        var generated = new PowerGenerationProcessor().process(state, Map.of(plant.id(), 100), Map.of(), false);
        assertTrue(generated.generationKw().get("research-world") > 0);
        assertEquals(1000 - PowerPlantCatalog.forFacility(plant).fuelKgPerTierDay(), generated.hubs().getFirst().activeOrders().get("hydrocarbons").supplyKg(), 1e-8);
        assertTrue(account(generated.accounts(), plant.id()).inputCostsCredits() > 0);
    }

    @Test void paidExtractionWaterAndElectrolysisSupplyRocketMixturesAndRealVoyagesAcrossReload() throws Exception {
        var state = world(10); var chain = new ArrayList<>(APPLICATIONS); chain.addAll(List.of("surface_water_treatment", "water_electrolysis"));
        for (String app : chain) state = build("owner", app, 2, null).apply(state);
        state = complete(state);
        for (String material : List.of("hydrocarbons", "purified_water", "hydrogen_gas", "oxygen_gas", "rp1_kerosene", "liquid_hydrogen", "liquid_oxygen")) state = stock(state, material, 0);
        var targets = new HashMap<String, HubStockTarget>(); for (String app : chain) targets.put(product(app), new HubStockTarget(100000, 100000, true));
        var hub = state.commercialHubs().getFirst(); state = state.withCommercialHubs(List.of(hub.withStockTargets(targets)));
        var engine = new SpaceConquestEngine(42); engine.applyGameState(state); SpaceConquestEngine resumed = null;
        var operations = new EmpireOperatingCapitalPlanner(); var restoredOperations = new EmpireOperatingCapitalPlanner();
        var contracted = new HashSet<String>(); var restoredContracts = new HashSet<String>(); var sold = new HashSet<String>(); var produced = new HashMap<String, Double>();
        for (int day = 0; day < 30; day++) {
            engine.applyGameState(prepare(engine.getGameState(), operations, contracted)); engine.stepTurn(); state = engine.getGameState();
            for (var facility : state.industrialFacilities()) if (chain.contains(facility.applicationId())) {
                var receipt = account(state.industryAccounts(), facility.id()); if (receipt.salesCredits() > 0) sold.add(facility.applicationId());
                if (receipt.producedKg().isEmpty()) continue;
                produced.merge(facility.applicationId(), receipt.producedKg().getOrDefault(product(facility.applicationId()), 0.0), Double::sum);
                assertTrue(receipt.wageCostsCredits() > 0 && receipt.powerCostsCredits() > 0);
                if (!IndustryRecipeCatalog.find(facility.applicationId()).inputsKg().isEmpty()) assertTrue(receipt.inputCostsCredits() > 0);
            }
            if (resumed != null) { resumed.applyGameState(prepare(resumed.getGameState(), restoredOperations, restoredContracts)); resumed.stepTurn(); assertReplay(state, resumed.getGameState()); }
            if (day == 9) { restoredContracts.addAll(contracted); resumed = new SpaceConquestEngine(42); resumed.applyGameState(reload(state)); }
        }
        assertTrue(chain.stream().allMatch(app -> produced.getOrDefault(app, 0.0) > 0), "Production: " + produced);
        assertTrue(sold.containsAll(chain), "Sales: " + sold); assertTrue(contracted.containsAll(chain), "Contracts: " + contracted);
        assertEquals(50000 - state.geologicalDeposits().getFirst().remainingVolumeKg(), produced.get(MINE), 1e-7);
        for (String drive : List.of("mod_chemical_rocket", "mod_hydrolox_rocket")) flyWithProducedFuel(state, drive);
    }

    private void flyWithProducedFuel(GameState state, String driveId) throws Exception {
        var evaluation = ShipBlueprintFactory.evaluate(state, new ShipDesignSpecification("rocket", "Fuel test rocket", "owner", ShipRole.EXPLORER, "steel",
                ShipComponentCatalog.workbenchModules(driveId, false, ShipComponentCatalog.CHEMICAL_GENERATOR_ID), "steel", 0));
        assertTrue(evaluation.valid(), evaluation.errors().toString()); var design = evaluation.design();
        var ship = new ShipInstance("ship", design.id(), "owner", 100, 0, 0, Map.of());
        var fleet = new Fleet("fleet", "Fuel test", "owner", "sol", "", 0, 0, 0, false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.orbit("research-world")));
        state = state.toBuilder().shipDesigns(List.of(design)).fleets(List.of(fleet)).build();
        double amount = design.fuelCapacityKg(), generatorKg = 3000;
        var drive = PropulsionCatalog.drive(driveId); var refuel = new RefuelShipCommand("ship", "research-world", amount);
        assertFalse(refuel.validate(stock(state, "liquid_oxygen", 0))); assertTrue(refuel.validate(state), driveId + ": terminal "
                + account(state.industryAccounts(), "terminal") + "; fuel " + stock(state, drive.propellantId()) + "; oxygen " + stock(state, "liquid_oxygen"));
        double fuelBefore = stock(state, drive.propellantId()), oxygenBefore = stock(state, "liquid_oxygen"), cash = state.empires().getFirst().treasuryCredits();
        state = refuel.apply(state); assertEquals(amount, state.fleets().getFirst().ships().getFirst().currentFuelKg());
        assertTrue(fuelBefore - stock(state, drive.propellantId()) >= amount * drive.fuelFraction() - 1e-7);
        assertTrue(oxygenBefore - stock(state, "liquid_oxygen") >= amount * (1 - drive.fuelFraction()) - 1e-7);
        assertTrue(state.empires().getFirst().treasuryCredits() < cash); assertFalse(state.launchActivities().isEmpty());
        var power = new ResupplyShipPowerCommand("ship", "research-world", "rp1", generatorKg); assertTrue(power.validate(state)); state = power.apply(state);
        assertEquals(amount, state.fleets().getFirst().ships().getFirst().currentFuelKg());
        assertEquals(generatorKg, state.fleets().getFirst().ships().getFirst().generatorFuelMassKg(), 1e-7);
        var move = new MoveFleetLocalCommand("fleet", FleetLocation.Kind.ORBIT, "research-world", false, 1000.0);
        var planned = LocalTravel.plan(state, state.fleets().getFirst(), FleetLocation.Site.orbit("research-world", 1000));
        assertNotNull(planned); assertTrue(planned.propellantKg().getOrDefault("ship", 0.0) > 0);
        assertTrue(move.validate(state), driveId + ": " + planned);
        state = move.apply(state); var engine = new SpaceConquestEngine(42); engine.applyGameState(state); var restored = new SpaceConquestEngine(42); restored.applyGameState(reload(state));
        for (int day = 0; day < 20 && engine.getGameState().fleets().getFirst().location().inTransit(); day++) { engine.stepTurn(); restored.stepTurn(); assertEquals(engine.getGameState().fleets(), restored.getGameState().fleets()); }
        var arrival = engine.getGameState().fleets().getFirst(); assertTrue(arrival.location().isAt(FleetLocation.Site.orbit("research-world", 1000)));
        assertTrue(arrival.ships().getFirst().currentFuelKg() < amount); assertTrue(arrival.ships().getFirst().generatorFuelMassKg() < generatorKg);
    }
    private GameState prepare(GameState state, EmpireOperatingCapitalPlanner planner, Set<String> contracted) {
        for (var command : planner.plan(state, state.empires().getFirst())) { assertTrue(command.validate(state)); state = command.apply(state); }
        for (var facility : state.industrialFacilities()) if (IndustryRecipeCatalog.find(facility.applicationId()) != null && !contracted.contains(facility.applicationId())) {
            String product = product(facility.applicationId()); var forecast = GridSupplyPricing.forecast(state);
            var offer = FacilitySupplyPricing.offers(state, state.commercialHubs().getFirst(), forecast.tariffs().getOrDefault("research-world", .02),
                    forecast.productionEnergyKwh(), facility.id(), product).stream().filter(o -> o.materialId().equals(product)).findFirst().orElse(null);
            if (offer == null) continue;
            var ordered = SupplyProcurement.accept(state, "contract-" + facility.applicationId(), facility.id(), "hub", product, 1000,
                    offer.retailPricePerKg() * IndustryMarketProcessor.WHOLESALE_SHARE * 1.1, state.turn() + 100);
            if (ordered != state) { state = ordered; contracted.add(facility.applicationId()); }
        }
        return state;
    }
    private void assertReplay(GameState state, GameState other) {
        for (var a : state.industryAccounts()) {
            var b = account(other.industryAccounts(), a.facilityId());
            assertEquals(a.withRefineryState(RefineryState.empty()), b.withRefineryState(RefineryState.empty()));
            assertEquals(elements(a.refineryState()), elements(b.refineryState()));
            var receipt = a.refineryState().latestReceipt(); var restored = b.refineryState().latestReceipt();
            if (receipt == null) assertNull(restored);
            else { assertEquals(receipt.productsKg(), restored.productsKg()); assertEquals(receipt.purchasedInputsKg(), restored.purchasedInputsKg());
                assertEquals(receipt.intake().elementsKg(), restored.intake().elementsKg()); assertEquals(receipt.residue().elementsKg(), restored.residue().elementsKg()); }
        }
        assertEquals(state.commercialHubs(), other.commercialHubs()); assertEquals(state.marketAccounts(), other.marketAccounts());
        assertEquals(state.empires(), other.empires()); assertEquals(state.householdAccounts(), other.householdAccounts());
        assertEquals(state.powerGrids(), other.powerGrids()); assertEquals(state.businessLedger(), other.businessLedger());
    }
    private Map<String, Double> elements(RefineryState refinery) {
        var result = new TreeMap<String, Double>(); refinery.tailings().forEach(lot -> lot.elementsKg().forEach((id, kg) -> result.merge(id, kg, Double::sum))); return result;
    }
    private GameState world(int solarLines) throws Exception {
        var known = new ArrayList<>(APPLICATIONS); known.addAll(List.of("industrial_production", "electricity", "solar_power", "combustion_power", "rocketry", "hydrolox_propulsion", "surface_water_treatment", "water_electrolysis", "space_stations", "cargo_terminal"));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var state = ResearchTestWorld.staffed(GameState.builder().empires(List.of(owner)).corporations(List.of(new Corporation("company", "Company", "owner", "research-world", "INDUSTRY", 1e9, List.of(), List.of(), List.of()))).build());
        var planet = new Planet("research-world", "Fuel world", "", 1.5e21, .1, SolarRadiation.AU_KM, 0, 2000, "terrestrial", "breathable", true, .3, List.of(), List.of(), state.solarSystems().getFirst().planets().getFirst().populations());
        var orders = new HashMap<String, MarketOrder>(); for (var material : DataModelLoader.loadMaterials()) if (material.equipment() == null || material.id().equals("metalworking_tools_l0")) orders.put(material.id(), new MarketOrder(material.id(), 1e6, 0, 1, 0));
        var base = DevelopmentKnowledge.definition("solar_power").generation(1).equipmentTemplate("solar_power");
        var pool = new ProductionEquipment(base.id(), base.processType(), base.workUnitsPerDay(), base.referenceOperators(), base.operatorProfession(), base.autonomousFraction(), base.operatorSkill(), solarLines);
        var solar = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("solar", "research-world", "solar_power", "owner", IndustrialFacility.PUBLIC_STATE, 1, 100 * solarLines, "technician", false, 0, pool));
        var terminal = new IndustrialFacility("terminal", "research-world", "cargo_terminal", "owner", IndustrialFacility.PUBLIC_STATE, 1, 50, "technician", false, 0);
        return state.toBuilder().solarSystems(List.of(new SolarSystem("sol", "Sol", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG, 1392700, "Yellow", List.of(planet), List.of())))
                .industrialFacilities(List.of(solar, terminal)).industryAccounts(List.of(IndustryAccount.empty("solar").withOperatingCash(5e6).withPaidWorkers(solar.allocatedWorkers()), IndustryAccount.empty("terminal").withOperatingCash(50000).withPaidWorkers(50)))
                .commercialHubs(List.of(new CommercialHub("hub", "research-world", 0, 1e12, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e9))).geologicalDeposits(List.of(deposit("source", 50000, true, "research-world"))).build();
    }
    private BuildDevelopedFactoryCommand build(String owner, String app, int size, String id) { return new BuildDevelopedFactoryCommand(owner, "research-world", app, 1, size, id); }
    private IndustrialFacility facility(GameState state, String app) { return state.industrialFacilities().stream().filter(f -> f.applicationId().equals(app)).findFirst().orElseThrow(); }
    private String product(String app) { return IndustryRecipeCatalog.find(app).outputsKg().keySet().stream().filter(id -> !IndustryRecipeCatalog.find(app).infrastructure().byproductMaterialIds().contains(id)).findFirst().orElseThrow(); }
    private IndustryAccount account(List<IndustryAccount> accounts, String id) { return accounts.stream().filter(a -> a.facilityId().equals(id)).findFirst().orElseThrow(); }
    private GeologicalDeposit deposit(String id, double kg, boolean discovered, String body) { return new GeologicalDeposit(id, body, "hydrocarbons", kg, kg, 1, discovered, "owner"); }
    private GameState complete(GameState state) { for (int day = 0; day < 30 && !state.expansionProjects().isEmpty(); day++) state = new IndustryProcessor().processIndustrialProduction(state); assertTrue(state.expansionProjects().isEmpty()); return state; }
    private IndustryMarketProcessor.TurnResult produce(GameState state, IndustrialFacility facility, double kwh) { var crew = Map.of(facility.id(), facility.allocatedWorkers()); return new IndustryMarketProcessor().process(state, crew, Map.of(), crew, Map.of(facility.id(), new ProductionWork.EnergyBudget(kwh, 0))); }
    private GameState settled(GameState state, IndustryMarketProcessor.TurnResult result) { return state.toBuilder().empires(result.empires()).corporations(result.corporations()).commercialHubs(result.hubs()).marketAccounts(result.marketAccounts()).industryAccounts(result.industryAccounts()).geologicalDeposits(result.deposits()).businessLedger(result.businessLedger()).build(); }
    private double stock(GameState state, String material) { return state.commercialHubs().getFirst().activeOrders().get(material).supplyKg(); }
    private GameState stock(GameState state, String material, double kg) { var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders()); var old = orders.get(material); orders.put(material, new MarketOrder(material, kg, old.demandKg(), old.pricePerKg(), old.shortcomingScore())); return state.withCommercialHubs(List.of(hub.withInventory(state.turn(), orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders))); }
    private GameState reload(GameState state) throws Exception { var saves = new SaveGameManager(directory); var file = saves.save("fuel-chain", state, 1, GameClock.START_TIME.toString()); return saves.load(file.toFile()).toGameState(state.turn(), state.status()); }
}
