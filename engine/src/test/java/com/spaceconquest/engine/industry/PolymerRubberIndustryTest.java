package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PolymerRubberIndustryTest {
    private static final List<String> APPS = List.of("petrochemical_naphtha_preparation", "petrochemical_steam_cracking",
            "styrene_synthesis", "polyethylene_polymerization", "polypropylene_polymerization", "sbr_polymerization",
            "thermal_carbon_black", "native_sulfur_extraction", "zinc_oxide_production", "industrial_rubber_compounding",
            "polyethylene_recycling", "polypropylene_recycling", "rubber_granulation", "hydrocarbons_mining");
    private static final Set<String> RECYCLERS = Set.of("polyethylene_recycling", "polypropylene_recycling", "rubber_granulation");

    @Test void polymerRubberRoutesConserveElementsDistinguishGradesAndRequireActualInputs() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var recipe = recipe(app); var state = world(app); var result = execute(state, app);
            var account = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), 1e-4, app + "/" + id));
            assertConserved(state, IndustryRecipeCatalog.forFacility(state, state.industrialFacilities().getFirst()), account);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-4, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(recipe, generation.recipe(), app);
            assertEquals(1000, recipe.work().equipment().referenceCrew());
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10), generation.size(10).materialsKg().get(id), 1e-3));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10), generation.size(10).equipment().getFirst().quantityKg(), 1e-3);
            if (recipe.extractsDeposit()) assertEquals(0, result.deposits().getFirst().remainingVolumeKg(), 1e-6);
        }
        assertEquals(500000, DevelopmentKnowledge.definition("petrochemical_steam_cracking").generation(1).size(1).materialsKg().get("purified_water"));
        assertEquals(10000, recipe("petrochemical_steam_cracking").inputsKg().get("purified_water"));
        assertEquals(250, DevelopmentKnowledge.definition("hydroponic_growth_arrays").generation(1).size(1).materialsKg().get("polyethylene"));
        assertEquals(10000, DevelopmentKnowledge.definition("industrial_glass_manufacturing").generation(1).size(1).materialsKg().get("industrial_rubber"));
        verifyPartialProductionAndScrap();
        var opening = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        for (String app : APPS) if (!RECYCLERS.contains(app)) {
            var facility = opening.industrialFacilities().stream().filter(f -> f.id().startsWith("opening:terran_confederation:") && f.applicationId().equals(app)).findFirst().orElseThrow();
            assertTrue(DevelopedFactory.canOperate(opening, facility), app);
            var hub = opening.commercialHubs().stream().filter(h -> h.entityId().equals(facility.planetId())).findFirst().orElseThrow();
            recipe(app).inputsKg().keySet().forEach(id -> assertTrue(hub.activeOrders().get(id).supplyKg() > 0, app + "/" + id));
        }
    }

    private void verifyPartialProductionAndScrap() throws Exception {
        var primary = world("polyethylene_polymerization"); var orders = orders(primary);
        var monomer = orders.get("ethylene"); orders.put("ethylene", monomer.withSupply(monomer.supplyKg() * .25));
        var partial = execute(withOrders(primary, orders), "polyethylene_polymerization");
        assertEquals(25000, partial.industryAccounts().getFirst().producedKg().get("polyethylene"), 1e-4);
        assertEquals(37500, partial.productionEnergyKwh().get("earth"), 1e-4);
        assertEquals(25500, partial.industryAccounts().getFirst().inputCostsCredits(), 1e-4);
        orders = orders(primary); orders.remove("ethylene"); orders.put("propylene", new MarketOrder("propylene", 102000, 0, 1, 0));
        assertTrue(execute(withOrders(primary, orders), "polyethylene_polymerization").industryAccounts().getFirst().producedKg().isEmpty());
        var compound = world("industrial_rubber_compounding"); orders = orders(compound); orders.remove("sulfur");
        assertTrue(execute(withOrders(compound, orders), "industrial_rubber_compounding").industryAccounts().getFirst().producedKg().isEmpty());
        for (String app : RECYCLERS) {
            var recycling = world(app); orders = orders(recycling); orders.clear();
            assertTrue(execute(withOrders(recycling, orders), app).industryAccounts().getFirst().producedKg().isEmpty(), app);
            orders = orders(recycling); var feed = recipe(app).refineryProcess().defaultFeedstock(); var stock = orders.get(feed);
            var composition = new TreeMap<String, Double>();
            OreAssay.standard(feed).massPercent().forEach((e, percent) -> composition.put(e, percent * .98)); composition.put("Fe", 2.0);
            orders.put(feed, stock.withInventory(new OreInventory(List.of(new OreLot(feed, "contaminated", stock.supplyKg(), new OreAssay(composition))))));
            var contaminated = withOrders(recycling, orders); var result = execute(contaminated, app).industryAccounts().getFirst();
            String product = app.equals("rubber_granulation") ? "rubber_granulate" : "recycled_" + feed.replace("_scrap", "");
            assertEquals(recipe(app).outputsKg().get(product) * .98, result.producedKg().get(product), 1e-4, app);
            assertEquals(2000, result.refineryState().latestReceipt().residue().elementsKg().get("Fe"), 1e-4, app);
            assertFalse(result.producedKg().containsKey("synthetic_rubber"));
            assertConserved(contaminated, IndustryRecipeCatalog.forFacility(contaminated, contaminated.industrialFacilities().getFirst()), result);
        }
    }

    private void assertConserved(GameState state, IndustryRecipeCatalog.Recipe recipe, IndustryAccount account) {
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        for (var source : recipe.inputSources()) {
            var order = state.commercialHubs().getFirst().activeOrders().get(source.materialId());
            var assay = source.source() == ProcessInput.Source.DEPOSIT ? OreAssay.standard(source.materialId())
                    : order.oreInventory().assay(source.materialId(), order.supplyKg());
            assay.elementsKg(source.kgPerBatch()).forEach((element, kg) -> inputs.merge(element, kg, Double::sum));
        }
        account.producedKg().forEach((id, kg) -> OreAssay.standard(id).elementsKg(kg).forEach((element, amount) -> outputs.merge(element, amount, Double::sum)));
        if (account.refineryState().latestReceipt() != null) account.refineryState().latestReceipt().residue().elementsKg()
                .forEach((element, kg) -> outputs.merge(element, kg, Double::sum));
        var elements = new HashSet<>(inputs.keySet()); elements.addAll(outputs.keySet());
        elements.forEach(e -> assertEquals(inputs.getOrDefault(e, 0.0), outputs.getOrDefault(e, 0.0), 1e-4, recipe.applicationId() + "/" + e));
    }

    private GameState world(String app) throws Exception {
        var recipe = recipe(app); var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        var known = new ArrayList<>(APPS); known.addAll(List.of("electricity", "industrial_production"));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", app, "owner", IndustrialFacility.PUBLIC_STATE,
                1, 1000, recipe.work().equipment().operatorProfession(), false, 0));
        var deposits = recipe.inputSources().stream().filter(i -> i.source() == ProcessInput.Source.DEPOSIT)
                .map(i -> new GeologicalDeposit(i.materialId(), "earth", i.materialId(), i.kgPerBatch(), i.kgPerBatch(), 1, true, "owner")).toList();
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner)).industrialFacilities(List.of(facility))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e14, recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 10, orders)))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e12))).geologicalDeposits(deposits)
                .marketAccounts(List.of(new MarketAccount("hub", 0))).build();
    }

    private Map<String, MarketOrder> orders(GameState state) { return new TreeMap<>(state.commercialHubs().getFirst().activeOrders()); }
    private GameState withOrders(GameState state, Map<String, MarketOrder> orders) {
        var hub = state.commercialHubs().getFirst();
        return state.withCommercialHubs(List.of(hub.withInventory(state.turn(), orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
    }
    private IndustryMarketProcessor.TurnResult execute(GameState state, String app) {
        return new IndustryMarketProcessor().process(state, Map.of("factory", 1000), Map.of(), Map.of("factory", 1000),
                Map.of("factory", new ProductionWork.EnergyBudget(recipe(app).work().energyKwhPerBatch(), 0)));
    }
    private IndustryRecipeCatalog.Recipe recipe(String app) { return IndustryRecipeCatalog.find(app); }
}
