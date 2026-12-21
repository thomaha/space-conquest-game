package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GlassIndustryTest {
    private static final List<String> APPS = List.of("glass_sand_preparation", "dolomite_quarrying",
            "trona_mining", "soda_ash_refining", "industrial_glass_manufacturing", "glass_cullet_remelting");

    @Test void glassRoutesConserveAssaysRequireFiniteFeedAndSupplyGlazingConstruction() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var recipe = recipe(app); var state = world(app); var result = execute(state, app);
            var account = result.industryAccounts().getFirst();
            var quote = ProductionWork.quote(state, state.industrialFacilities().getFirst(), 1000);
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), 1e-4,
                    app + "/" + id + " batches=" + quote.batchesPerDay() + " blocker=" + quote.blocker()
                            + " account=" + account + " orders=" + result.hubs().getFirst().activeOrders()));
            assertConserved(state, IndustryRecipeCatalog.forFacility(state, state.industrialFacilities().getFirst()), account);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-4, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(recipe, generation.recipe(), app);
            assertEquals(recipe.workersPerBatch(), recipe.work().equipment().referenceCrew());
            assertEquals(recipe.workersPerBatch(), recipe.work().equipment().referenceWorkersByProfession()
                    .values().stream().mapToInt(Integer::intValue).sum());
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10), generation.size(10).materialsKg().get(id), 1e-3));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10),
                    generation.size(10).equipment().getFirst().quantityKg(), 1e-3);
            if (recipe.extractsDeposit()) assertEquals(0, result.deposits().getFirst().remainingVolumeKg(), 1e-6);
        }
        verifyPartialProductionAndContaminatedCullet();
        for (var entry : Map.of("hydroponic_growth_arrays", 2500.0, "automated_biosphere_macro_farms", 20000.0).entrySet()) {
            var generation = DevelopmentKnowledge.definition(entry.getKey()).generation(1);
            assertEquals(entry.getValue(), generation.size(1).materialsKg().get("industrial_glass"));
            assertEquals(entry.getValue() * FactorySizing.multiplier(10), generation.size(10).materialsKg().get("industrial_glass"), 1e-6);
            assertEquals(generation.size(1).materialsKg(), recipe(entry.getKey()).infrastructure().constructionMaterialsKg());
        }
        var opening = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        for (String app : APPS.subList(0, 5)) {
            var facility = opening.industrialFacilities().stream().filter(f -> f.id().startsWith("opening:terran_confederation:") && f.applicationId().equals(app)).findFirst().orElseThrow();
            assertTrue(DevelopedFactory.canOperate(opening, facility), app);
            var hub = opening.commercialHubs().stream().filter(h -> h.entityId().equals(facility.planetId())).findFirst().orElseThrow();
            recipe(app).inputsKg().keySet().forEach(id -> assertTrue(hub.activeOrders().get(id).supplyKg() > 0, app + "/" + id));
        }
    }

    private void verifyPartialProductionAndContaminatedCullet() throws Exception {
        var primary = world("industrial_glass_manufacturing"); var orders = orders(primary);
        var soda = orders.get("soda_ash"); orders.put("soda_ash", soda.withSupply(soda.supplyKg() * .25));
        var partial = execute(withOrders(primary, orders), "industrial_glass_manufacturing");
        assertEquals(150000, partial.industryAccounts().getFirst().producedKg().get("industrial_glass"), 1e-4);
        assertEquals(5000, partial.industryAccounts().getFirst().producedKg().get("glass_cullet"), 1e-4);
        assertEquals(recipe("industrial_glass_manufacturing").work().energyKwhPerBatch() * .25, partial.productionEnergyKwh().get("earth"), 1e-4);
        assertTrue(partial.industryAccounts().getFirst().inputCostsCredits() > 0);
        orders = orders(primary); orders.remove("glass_sand"); orders.put("quartz_rock", new MarketOrder("quartz_rock", 1000000, 0, 1, 0));
        assertTrue(execute(withOrders(primary, orders), "industrial_glass_manufacturing").industryAccounts().getFirst().producedKg().isEmpty());
        var recycling = world("glass_cullet_remelting"); orders = orders(recycling); orders.clear();
        assertTrue(execute(withOrders(recycling, orders), "glass_cullet_remelting").industryAccounts().getFirst().producedKg().isEmpty());
        orders = orders(recycling); var cullet = orders.get("glass_cullet"); var composition = new TreeMap<String, Double>();
        OreAssay.standard("glass_cullet").massPercent().forEach((e, percent) -> composition.put(e, percent * .98));
        composition.put("Fe", 2.0);
        orders.put("glass_cullet", cullet.withInventory(new OreInventory(List.of(new OreLot("glass_cullet", "contaminated", cullet.supplyKg(), new OreAssay(composition))))));
        var contaminated = withOrders(recycling, orders); var recovered = execute(contaminated, "glass_cullet_remelting").industryAccounts().getFirst();
        assertEquals(490000, recovered.producedKg().get("industrial_glass"), 1e-4);
        assertEquals(10200, recovered.refineryState().latestReceipt().residue().elementsKg().get("Fe"), 1e-4);
        assertConserved(contaminated, IndustryRecipeCatalog.forFacility(contaminated, contaminated.industrialFacilities().getFirst()), recovered);
    }

    private void assertConserved(GameState state, IndustryRecipeCatalog.Recipe recipe, IndustryAccount account) {
        if (recipe.assayProcess() != null) {
            AssayProductionTestAssertions.assertMatchesDeclaredPlan(state, recipe, account);
            return;
        }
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
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        recipe.outputsKg().forEach((id, kg) -> orders.putIfAbsent(id, new MarketOrder(id, 0, kg, 1, 0)));
        var known = new ArrayList<>(APPS); known.addAll(List.of("electricity", "industrial_production"));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", app, "owner", IndustrialFacility.PUBLIC_STATE,
                1, 1000, recipe.work().equipment().operatorProfession(), false, 0));
        var deposits = recipe.inputSources().stream().filter(i -> i.source() == ProcessInput.Source.DEPOSIT)
                .map(i -> new GeologicalDeposit(i.materialId(), "earth", i.materialId(), i.kgPerBatch(), i.kgPerBatch(), 1, true, "owner")).toList();
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner)).industrialFacilities(List.of(facility))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e14, recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 10, orders)))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e12))).geologicalDeposits(deposits)
                .marketAccounts(List.of(new MarketAccount("hub", 1e14))).build();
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
