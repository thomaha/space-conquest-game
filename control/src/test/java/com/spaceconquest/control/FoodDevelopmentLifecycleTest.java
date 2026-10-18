package com.spaceconquest.control;

import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.*;
import com.spaceconquest.engine.macrostructure.*;
import com.spaceconquest.engine.technology.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class FoodDevelopmentLifecycleTest {
    private static final List<String> APPLICATIONS = List.of("industrial_soil_cultivation", "industrial_biomass_cultivation",
            "hydroponic_growth_arrays", "automated_biosphere_macro_farms", "food_processing", "biomass_processing");
    @TempDir Path directory;

    @Test void everySizeScalesMachineryConstructionGrowingCapacityAndUtilitiesTogether() throws Exception {
        var state = world();
        for (String app : APPLICATIONS) {
            var generation = DevelopmentKnowledge.definition(app).generation(1); var recipe = generation.recipe();
            for (int size = 1; size <= 10; size++) {
                double scale = FactorySizing.multiplier(size); var quote = build(app, size, null).quote(state);
                assertTrue(quote.valid(), quote.blocker());
                generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * scale, quote.materialsKg().get(id), 1e-7));
                assertEquals(generation.equipment().getFirst().quantityKg() * scale, quote.materialsKg().get("metalworking_tools_l0"), 1e-7);
                assertEquals(generation.size(1).constructionWork() * scale, quote.work(), 1e-7);
                var farm = preview(app, quote.equipment()); var production = ProductionWork.quote(state, farm, farm.allocatedWorkers());
                double batches = recipe.farming() == null ? recipe.work().equipment().workUnitsPerDay() / recipe.work().workPerBatch()
                        : 1.0 / recipe.farming().growingDays();
                assertEquals(batches * scale, production.batchesPerDay(), 1e-9, production.blocker());
                assertEquals(batches * scale * recipe.work().energyKwhPerBatch(), production.energyKwh(), 1e-7);
                if (recipe.farming() != null) assertEquals(recipe.farming().hectaresPerLine() * scale, recipe.farming().requiredHectares(farm), 1e-7);
                if (recipe.farming() != null && recipe.farming().controlled() != null) {
                    var enclosure = recipe.farming().controlled();
                    assertEquals(enclosure.workingWaterKgPerLine() * scale, quote.materialsKg().get(enclosure.waterMaterialId()), 1e-7);
                    assertEquals(scale, CultivationSpace.scale(state, farm), 1e-9);
                }
            }
            assertFalse(build(app, 11, null).validate(state)); assertFalse(build(app, 1, null).validate(stock(state, "metalworking_tools_l0", 0)));
            var owner = state.empires().getFirst();
            for (String support : generation.constructionRequirements().keySet()) {
                var known = owner.unlockedTechIds().stream().filter(id -> !id.equals(support)).toList();
                var missing = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                        owner.treasuryCredits(), 0, owner.controlledSystemIds(), List.of(), Map.of(), known, List.of())));
                assertFalse(build(app, 1, null).validate(missing), app + " requires " + support);
            }
        }
    }

    @Test void paidSizeExpansionRetainsPhysicalMachineryAndActiveCropsBlockAlteration() throws Exception {
        for (String app : APPLICATIONS) {
            var state = complete(build(app, 1, null).apply(world())); var facility = state.industrialFacilities().getFirst();
            var expansion = build(app, 2, facility.id()); var quote = expansion.quote(state); assertTrue(quote.valid(), quote.blocker());
            double tools = DevelopmentKnowledge.definition(app).generation(1).equipment().getFirst().quantityKg();
            assertEquals(tools / 2, quote.materialsKg().get("metalworking_tools_l0"));
            state = stock(expansion.apply(state), "metalworking_tools_l0", 0);
            state = new IndustryProcessor().processIndustrialProduction(state); assertFalse(state.expansionProjects().isEmpty());
            state = complete(stock(reload(state), "metalworking_tools_l0", tools / 2)); facility = state.industrialFacilities().getFirst();
            assertEquals(2, DevelopedFactory.installation(facility).size());
            assertEquals(tools * 1.5, DevelopedFactory.installation(facility).machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum());
            assertEquals(state.industrialFacilities(), reload(state).industrialFacilities());
            if (IndustryRecipeCatalog.find(app).farming() != null) {
                state = stock(state, "metalworking_tools_l0", 1e6); assertTrue(build(app, 3, facility.id()).validate(state));
                var result = produce(state, facility, 1e6); state = state.withIndustryAccounts(result.industryAccounts());
                assertTrue(state.industryAccounts().getFirst().farmingState().cultivatedBatches() > 0);
                assertFalse(build(app, 3, facility.id()).validate(reload(state)));
                assertFalse(new ExpandFacilityCommand(facility.id(), 3, 0).validate(state));
            }
        }
    }

    @Test void targetSizeReservesFiniteLandAndStationSpaceBeforeConstructionCompletes() throws Exception {
        var state = world(); var p = state.solarSystems().getFirst().planets().getFirst();
        state = body(state, Math.sqrt(8 / (Math.PI * 100 * .2)), 0);
        assertTrue(build("industrial_soil_cultivation", 1, null).validate(state));
        assertFalse(build("industrial_soil_cultivation", 2, null).validate(state));
        state = build("industrial_soil_cultivation", 1, null).apply(state);
        assertFalse(build("industrial_soil_cultivation", 1, null).validate(reload(state)));
        state = world(); var hub = state.commercialHubs().getFirst();
        var module = new StationModule("module", "Cargo", StationModule.TYPE_STORAGE, 3, 100, 0, 0, Map.of(), "technician", 1, true);
        var station = new OrbitalStation("station", "Station", "sol", p.id(), "owner", IndustrialFacility.PUBLIC_STATE, 12,
                List.of(module), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 1, true);
        state = state.toBuilder().orbitalStations(List.of(station)).commercialHubs(List.of(new CommercialHub(hub.id(), "station", 0,
                hub.storageCapacityKg(), hub.currentStoredWeightKg(), 10, hub.activeOrders()))).build();
        var first = new BuildDevelopedFactoryCommand("corp", "station", "hydroponic_growth_arrays", 1, 1, null);
        state = complete(first.apply(state)); assertEquals(1, state.industrialFacilities().size());
        String id = state.industrialFacilities().getFirst().id();
        var expand = new BuildDevelopedFactoryCommand("corp", "station", first.applicationId(), 1, 2, id);
        assertTrue(expand.validate(state)); state = reload(expand.apply(state));
        assertEquals(6, CultivationSpace.farmSlots(state, "station", ""));
        assertFalse(first.validate(state), "Pending larger equipment must reserve six slots rather than four");
        assertFalse(new AddStationModuleCommand("station", "Extra", StationModule.TYPE_STORAGE, 4, 100, 0, 0, "technician", 1).validate(state));
        assertEquals(6, CultivationSpace.farmSlots(complete(state), "station", ""));
    }

    @Test void limitedNutrientsWaterAndElectricityLimitActualGrowingProgress() throws Exception {
        for (String app : APPLICATIONS) {
            var state = complete(build(app, 2, null).apply(world())); var facility = state.industrialFacilities().getFirst(); var recipe = IndustryRecipeCatalog.find(app);
            double daily = ProductionWork.quote(state, facility, facility.allocatedWorkers()).batchesPerDay();
            for (var need : recipe.inputsKg().entrySet()) {
                var result = produce(stock(state, need.getKey(), need.getValue() * daily / 2), facility, 1e6);
                var receipt = result.industryAccounts().getFirst();
                if (recipe.farming() != null) {
                    assertTrue(receipt.producedKg().isEmpty()); assertEquals(daily / 2, receipt.farmingState().cultivatedBatches(), 1e-9);
                } else recipe.outputsKg().forEach((id, kg) -> assertEquals(kg * daily / 2, receipt.producedKg().get(id), 1e-7));
                assertEquals(recipe.work().energyKwhPerBatch() * daily / 2, result.productionEnergyKwh().get("world"), 1e-7);
                assertTrue(produce(stock(state, need.getKey(), 0), facility, 1e6).industryAccounts().getFirst().producedKg().isEmpty());
            }
            var constrained = produce(state, facility, recipe.work().energyKwhPerBatch() * daily / 4).industryAccounts().getFirst();
            if (recipe.farming() != null) assertEquals(daily / 4, constrained.farmingState().cultivatedBatches(), 1e-9);
            else recipe.outputsKg().forEach((id, kg) -> assertEquals(kg * daily / 4, constrained.producedKg().get(id), 1e-7));
        }
    }

    @Test void normalPaidCultivationAndFoodProcessingReachHarvestAcrossIndependentReload() throws Exception {
        var state = world(); for (String app : APPLICATIONS) state = build(app, 2, null).apply(state);
        state = complete(state); var facilities = new ArrayList<>(state.industrialFacilities());
        facilities.add(com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("solar", "world", "solar_power", "owner", IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0)));
        state = state.toBuilder().industrialFacilities(facilities).industryAccounts(List.of(IndustryAccount.empty("solar").withOperatingCash(50000))).build();
        for (String id : List.of("food_matrix", "harvested_crops", "agricultural_biomass", "bio_polymers", "biomass_processing_residue")) state = stock(state, id, 0);
        var hub = state.commercialHubs().getFirst(); var targets = new HashMap<String, HubStockTarget>();
        for (String id : List.of("food_matrix", "harvested_crops", "agricultural_biomass", "bio_polymers")) targets.put(id, new HubStockTarget(1e6, 1e6, true));
        state = state.withCommercialHubs(List.of(hub.withStockTargets(targets)));
        var engine = new SpaceConquestEngine(42); engine.applyGameState(state); SpaceConquestEngine resumed = null;
        var contracted = new HashSet<String>(); var produced = new HashSet<String>(); var sold = new HashSet<String>();
        for (int day = 0; day < 135; day++) {
            state = engine.getGameState(); state = contracts(state, contracted); engine.applyGameState(state); engine.stepTurn(); state = engine.getGameState();
            for (var facility : state.industrialFacilities()) if (APPLICATIONS.contains(facility.applicationId())) {
                var account = account(state, facility.id()); var recipe = IndustryRecipeCatalog.find(facility.applicationId());
                if (account.salesCredits() > 0) sold.add(facility.applicationId());
                if (account.producedKg().isEmpty()) continue;
                produced.add(facility.applicationId());
                assertTrue(account.wageCostsCredits() > 0 && account.inputCostsCredits() > 0 && account.powerCostsCredits() > 0);
                if (recipe.farming() != null) assertTrue(day + 1 >= recipe.farming().growingDays());
            }
            if (resumed != null) {
                resumed.stepTurn(); var restored = resumed.getGameState();
                assertEquals(state.industryAccounts(), restored.industryAccounts()); assertEquals(state.commercialHubs(), restored.commercialHubs());
                assertEquals(state.businessLedger(), restored.businessLedger()); assertEquals(state.marketAccounts(), restored.marketAccounts());
                assertEquals(state.corporations(), restored.corporations()); assertEquals(state.powerGrids(), restored.powerGrids());
            }
            if (day == 44) {
                assertTrue(contracted.containsAll(APPLICATIONS), contracted.toString());
                resumed = new SpaceConquestEngine(42); resumed.applyGameState(reload(state));
            }
        }
        assertTrue(produced.containsAll(APPLICATIONS), produced.toString()); assertTrue(sold.containsAll(APPLICATIONS), sold.toString());
    }

    private GameState contracts(GameState state, Set<String> contracted) {
        for (var facility : state.industrialFacilities()) if (APPLICATIONS.contains(facility.applicationId()) && !contracted.contains(facility.applicationId())) {
            var recipe = IndustryRecipeCatalog.find(facility.applicationId());
            String product = recipe.outputsKg().keySet().stream().filter(id -> !recipe.infrastructure().byproductMaterialIds().contains(id)).findFirst().orElseThrow();
            var forecast = GridSupplyPricing.forecast(state);
            var offer = FacilitySupplyPricing.offers(state, state.commercialHubs().getFirst(), forecast.tariffs().getOrDefault("world", .02),
                    forecast.productionEnergyKwh(), facility.id(), product).stream().filter(o -> o.materialId().equals(product)).findFirst().orElse(null);
            if (offer == null) continue;
            var ordered = SupplyProcurement.accept(state, "contract-" + facility.applicationId(), facility.id(), "hub", product,
                    recipe.outputsKg().get(product) * 1.5, offer.retailPricePerKg() * IndustryMarketProcessor.WHOLESALE_SHARE * 1.1, state.turn() + 200);
            if (ordered != state) { contracted.add(facility.applicationId()); state = ordered; }
        }
        return state;
    }

    @Test void corporateInvestmentReservesElectricityForThePendingLargerFarm() throws Exception {
        var state = complete(build("hydroponic_growth_arrays", 1, null).apply(world()));
        state = stock(state, "food_matrix", 0); var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
        orders.put("food_matrix", new MarketOrder("food_matrix", 0, 1e6, 100, 1));
        state = state.withCommercialHubs(List.of(hub.withInventory(0, hub.currentStoredWeightKg(), orders)))
                .withPowerGrids(List.of(new PowerGridState("world", 100, 0, 100, 0, 0, false)));
        var investments = new CorporateInvestmentProcessor();
        assertTrue(investments.canInvest(state, "corp", "world", "INFRASTRUCTURE", 8000));
        state = build("hydroponic_growth_arrays", 2, state.industrialFacilities().getFirst().id()).apply(state);
        assertFalse(investments.canInvest(state, "corp", "world", "INFRASTRUCTURE", 8000), "The target farm requires 131.25 kW before adding another supplier");
    }
    private GameState world() throws Exception {
        var state = new AIPowerInvestmentTest().world("industrial_soil_cultivation", "nitrogen_oxygen", true); var old = state.empires().getFirst();
        var known = new ArrayList<>(old.unlockedTechIds()); known.addAll(APPLICATIONS); known.addAll(List.of("computers", "robotics", "solar_power", "space_stations"));
        state = state.withEmpires(List.of(new Empire(old.id(), old.name(), old.raceId(), old.societyStructure(), 1e8, 0, old.controlledSystemIds(), List.of(), Map.of(), known, List.of())))
                .withCorporations(List.of(new Corporation("corp", "Grower", "owner", "world", "AGRICULTURE", 1e9, List.of(), List.of(), List.of())))
                .withMarketAccounts(List.of(new MarketAccount("hub", 1e9)));
        state = body(state, 12742, .3); var orders = new HashMap<String, MarketOrder>();
        for (var material : DataModelLoader.loadMaterials()) if (material.equipment() == null || material.id().equals("metalworking_tools_l0"))
            orders.put(material.id(), new MarketOrder(material.id(), 1e6, 1e6, 1, 0));
        return state.withCommercialHubs(List.of(new CommercialHub("hub", "world", 0, 1e12,
                orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders)));
    }
    private GameState body(GameState state, double diameter, double water) {
        var system = state.solarSystems().getFirst(); var p = system.planets().getFirst();
        var planet = new Planet(p.id(), p.name(), p.description(), p.mass(), p.gravity(), p.distance(), p.inclination(), diameter, p.type(), p.atmosphere(), true, water, p.resources(), p.moons(), p.populations());
        return state.withSolarSystems(List.of(new SolarSystem(system.id(), system.name(), system.description(), system.x(), system.y(), system.z(), system.sunMass(), system.sunDiameter(), system.sunColor(), List.of(planet), system.asteroidBelts())));
    }
    private IndustrialFacility preview(String app, ProductionEquipment equipment) { return new IndustrialFacility("preview", "world", app, "corp", IndustrialFacility.PRIVATE_CORPORATE, 1, Math.toIntExact(equipment.referenceCrew()), equipment.operatorProfession(), false, 0, equipment); }
    private BuildDevelopedFactoryCommand build(String app, int size, String id) { return new BuildDevelopedFactoryCommand("corp", "world", app, 1, size, id); }
    private GameState complete(GameState state) { for (int day = 0; day < 1000 && !state.expansionProjects().isEmpty(); day++) state = new IndustryProcessor().processIndustrialProduction(state); assertTrue(state.expansionProjects().isEmpty()); return state; }
    private IndustryAccount account(GameState state, String id) { return state.industryAccounts().stream().filter(a -> a.facilityId().equals(id)).findFirst().orElseThrow(); }
    private IndustryMarketProcessor.TurnResult produce(GameState state, IndustrialFacility facility, double energy) { var crew = Map.of(facility.id(), facility.allocatedWorkers()); return new IndustryMarketProcessor().process(state, crew, Map.of(), crew, Map.of(facility.id(), new ProductionWork.EnergyBudget(energy, 0))); }
    private GameState stock(GameState state, String id, double kg) { var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders()); var old = orders.get(id); orders.put(id, new MarketOrder(id, kg, old.demandKg(), old.pricePerKg(), old.shortcomingScore())); return state.withCommercialHubs(List.of(hub.withInventory(state.turn(), orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders))); }
    private GameState reload(GameState state) throws Exception { var saves = new SaveGameManager(directory); var file = directory.resolve("food.scsave").toFile(); saves.save(file, state, 1, GameClock.START_TIME.toString()); return saves.load(file).toGameState(state.turn(), state.status()); }
}
