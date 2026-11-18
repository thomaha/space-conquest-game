package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GalliumIndustryTest {
    private static final List<String> APPS = List.of("gallium_capture_resin_manufacturing", "bayer_gallium_co_recovery",
            "gallium_bayer_adsorption", "bayer_return_liquor_reconditioning", "gallium_refining",
            "gallium_high_purity_refining", "gallium_clean_scrap_recovery", "zinc_gallium_co_recovery",
            "gallium_zinc_residue_recovery", "zinc_ore_roasting");

    @Test void applicationOwnedCoProductionConservesElementsAndCapital() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var state = world(app); var recipe = recipe(app); var result = execute(state, app, 1);
            var account = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), 1e-3, app + "/" + id));
            assertConserved(state, recipe, account);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-3, app);
            assertTrue(account.operatingCashCredits() >= 0, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(recipe, generation.recipe(), app);
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10),
                    generation.size(10).materialsKg().get(id), .01, app));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10),
                    generation.size(10).equipment().getFirst().quantityKg(), .01, app);
        }
        assertEquals(.00005, OreAssay.standard("aluminum_ore").fraction("Ga"), 1e-12);
        assertEquals(100000, DevelopmentKnowledge.definition("gallium_bayer_adsorption").generation(1)
                .size(1).materialsKg().get("gallium_capture_resin"));
        assertEquals(10200000, List.of("gallium_bayer_adsorption", "gallium_refining", "gallium_high_purity_refining")
                .stream().mapToDouble(a -> recipe(a).work().energyKwhPerBatch()).sum(), 1e-3);
        assertTrue(DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream())
                .noneMatch(a -> a.id().equals("gallium_bearing_ore_extraction")));
        assertTrue(DataModelLoader.loadMaterials().stream().noneMatch(m -> m.id().equals("gallium_bearing_ore")));
    }

    @Test void actualHostBatchFlowsThroughPaidGalliumStagesAndReturnLiquor() throws Exception {
        var hostState = world("bayer_gallium_co_recovery");
        var host = execute(hostState, "bayer_gallium_co_recovery", 1).industryAccounts().getFirst();
        assertEquals(200000, host.producedKg().get("alumina"), 1e-3);
        assertEquals(15.75, AssayProductionTestAssertions.plannedElementKg(hostState,
                recipe("bayer_gallium_co_recovery"), host, "bayer_gallium_liquor", "Ga"), 1e-6);
        assertEquals(6.75, AssayProductionTestAssertions.plannedElementKg(hostState,
                recipe("bayer_gallium_co_recovery"), host, "bayer_gallium_co_recovery_residue", "Ga"), 1e-6);
        var state = fromReceipt("gallium_bayer_adsorption", host, hostState, "bayer_gallium_co_recovery");
        var captured = execute(state, "gallium_bayer_adsorption", 1).industryAccounts().getFirst();
        assertConserved(state, recipe("gallium_bayer_adsorption"), captured);
        assertEquals(15, AssayProductionTestAssertions.plannedElementKg(state,
                recipe("gallium_bayer_adsorption"), captured, "gallium_sulfate", "Ga"), 1e-6);
        assertEquals(.75, AssayProductionTestAssertions.plannedElementKg(state,
                recipe("gallium_bayer_adsorption"), captured, "depleted_bayer_liquor", "Ga"), 1e-6);
        var adsorptionState = state;
        var receipt = captured;
        var sourceState = state;
        String sourceApp = "gallium_bayer_adsorption";
        for (String app : List.of("gallium_refining", "gallium_high_purity_refining")) {
            state = fromReceipt(app, receipt, sourceState, sourceApp);
            receipt = execute(state, app, 1).industryAccounts().getFirst();
            assertConserved(state, recipe(app), receipt);
            sourceState = state;
            sourceApp = app;
        }
        assertEquals(12.5, receipt.producedKg().get("refined_gallium"), 1e-6);
        state = fromReceipt("bayer_return_liquor_reconditioning", captured, adsorptionState,
                "gallium_bayer_adsorption");
        var returned = execute(state, "bayer_return_liquor_reconditioning", 1).industryAccounts().getFirst();
        assertConserved(state, recipe("bayer_return_liquor_reconditioning"), returned);
        assertTrue(returned.producedKg().get("caustic_soda") > 0);
        assertTrue(returned.producedKg().get("purified_water") > 0);
        assertFalse(returned.producedKg().containsKey("bayer_gallium_liquor"));
        assertTrue(elements(returned, "bayer_return_liquor_reconditioning_residue").get("Ga") > 0);
        var semiconductor = recipe("radiation_hardened_semiconductor_fabrication");
        assertTrue(semiconductor.inputsKg().containsKey("refined_gallium"));
    }

    @Test void zeroAndLeanGalliumFeedsDoNotCreateTraceMetal() throws Exception {
        for (double fraction : List.of(0.0, .5)) {
            var state = world("bayer_gallium_co_recovery"); var orders = orders(state); var feed = orders.get("aluminum_ore");
            var assay = new TreeMap<>(OreAssay.standard("aluminum_ore").massPercent());
            double original = assay.remove("Ga"); if (fraction > 0) assay.put("Ga", original * fraction);
            assay.merge("O", original * (1 - fraction), Double::sum);
            orders.put("aluminum_ore", feed.withInventory(new OreInventory(List.of(new OreLot("aluminum_ore", "assayed",
                    feed.supplyKg(), new OreAssay(assay))))));
            state = withOrders(state, orders); var host = execute(state, "bayer_gallium_co_recovery", 1).industryAccounts().getFirst();
            assertConserved(state, recipe("bayer_gallium_co_recovery"), host);
            assertEquals(200000, host.producedKg().get("alumina"), 1e-3);
            assertEquals(15.75 * fraction, AssayProductionTestAssertions.plannedElementKg(state,
                    recipe("bayer_gallium_co_recovery"), host, "bayer_gallium_liquor", "Ga"), 0.01);
            state = fromReceipt("gallium_bayer_adsorption", host, state, "bayer_gallium_co_recovery");
            var recovered = execute(state, "gallium_bayer_adsorption", 1).industryAccounts().getFirst();
            assertConserved(state, recipe("gallium_bayer_adsorption"), recovered);
            assertEquals(15 * fraction, AssayProductionTestAssertions.plannedElementKg(state,
                    recipe("gallium_bayer_adsorption"), recovered, "gallium_sulfate", "Ga"), 0.01);
        }
        for (String app : List.of("gallium_bayer_adsorption", "gallium_refining", "gallium_high_purity_refining")) {
            var base = world(app);
            assertTrue(execute(withOrders(base, Map.of()), app, 1).industryAccounts().getFirst().producedKg().isEmpty(), app);
            assertTrue(execute(base, app, 0).industryAccounts().getFirst().producedKg().isEmpty(), app);
        }
    }

    @Test void zincResidueAndCleanProcessScrapAreFiniteDistinctFeeds() throws Exception {
        var zincState = world("zinc_gallium_co_recovery");
        var host = execute(zincState, "zinc_gallium_co_recovery", 1).industryAccounts().getFirst();
        assertEquals(100000, host.producedKg().get("refined_zinc"), 1e-3);
        assertEquals(6.4, AssayProductionTestAssertions.plannedElementKg(zincState,
                recipe("zinc_gallium_co_recovery"), host, "gallium_bearing_zinc_residue", "Ga"), 1e-6);
        var state = fromReceipt("gallium_zinc_residue_recovery", host, zincState, "zinc_gallium_co_recovery");
        var recovered = execute(state, "gallium_zinc_residue_recovery", 1).industryAccounts().getFirst();
        assertConserved(state, recipe("gallium_zinc_residue_recovery"), recovered);
        assertEquals(5.12, AssayProductionTestAssertions.plannedElementKg(state,
                recipe("gallium_zinc_residue_recovery"), recovered, "gallium_sulfate", "Ga"), 1e-6);
        var finishedState = world("gallium_high_purity_refining");
        var finished = execute(finishedState, "gallium_high_purity_refining", 1).industryAccounts().getFirst();
        state = fromReceipt("gallium_clean_scrap_recovery", finished, finishedState, "gallium_high_purity_refining");
        var recycled = execute(state, "gallium_clean_scrap_recovery", 1).industryAccounts().getFirst();
        assertConserved(state, recipe("gallium_clean_scrap_recovery"), recycled);
        assertEquals(5000 * 100.0 / 105, recycled.producedKg().get("crude_gallium"), 1e-6);
        state = world("gallium_clean_scrap_recovery"); var orders = orders(state); orders.remove("clean_gallium_process_scrap");
        assertTrue(execute(withOrders(state, orders), "gallium_clean_scrap_recovery", 1).industryAccounts().getFirst().producedKg().isEmpty());
        assertFalse(recipe("gallium_clean_scrap_recovery").inputsKg().containsKey("electronic_components"));
    }
    private Map<String, Double> elements(IndustryAccount account, String id) {
        double kg = account.producedKg().getOrDefault(id, 0.0);
        return account.oreInventory().assay(id, kg).elementsKg(kg);
    }
    private GameState fromReceipt(String app, IndustryAccount receipt, GameState sourceState,
                                  String sourceApplication) throws Exception {
        var state = world(app); var orders = orders(state);
        for (String id : recipe(app).inputsKg().keySet()) {
            if (!receipt.producedKg().containsKey(id)) continue;
            double kg = receipt.producedKg().get(id);
            var assay = AssayProductionTestAssertions.plannedOutputAssay(sourceState, sourceApplication, id);
            orders.put(id, orders.get(id).withSupply(kg).withInventory(new OreInventory(List.of(
                    new OreLot(id, "planned:" + sourceApplication, kg, assay)))));
        }
        return withOrders(state, orders);
    }
    private void assertConserved(GameState state, IndustryRecipeCatalog.Recipe recipe, IndustryAccount account) {
        if (recipe.assayProcess() != null) {
            AssayProductionTestAssertions.assertMatchesDeclaredPlan(state, recipe, account);
            return;
        }
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        double scale = recipe.outputsKg().entrySet().stream().filter(entry -> entry.getValue() > 0)
                .mapToDouble(entry -> account.producedKg().getOrDefault(entry.getKey(), 0.0) / entry.getValue())
                .filter(value -> value > 0).findFirst().orElse(0.0);
        for (var source : recipe.inputSources()) {
            var order = state.commercialHubs().getFirst().activeOrders().get(source.materialId());
            var assay = source.source() != ProcessInput.Source.MARKET ? OreAssay.standard(source.materialId())
                    : order.oreInventory().assay(source.materialId(), order.supplyKg());
            assay.elementsKg(source.kgPerBatch() * scale).forEach((e, kg) -> inputs.merge(e, kg, Double::sum));
        }
        account.producedKg().forEach((id, kg) -> account.oreInventory().assay(id, kg).elementsKg(kg)
                .forEach((e, amount) -> outputs.merge(e, amount, Double::sum)));
        if (account.refineryState().latestReceipt() != null) account.refineryState().latestReceipt().residue().elementsKg().forEach((e, amount) -> outputs.merge(e, amount, Double::sum)); var elements = new HashSet<>(inputs.keySet()); elements.addAll(outputs.keySet());
        elements.forEach(e -> assertEquals(inputs.getOrDefault(e, 0.0), outputs.getOrDefault(e, 0.0),
                1e-4, recipe.applicationId() + "/" + e));
    }

    private GameState world(String app) throws Exception {
        var recipe = recipe(app); var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        var known = new ArrayList<String>();
        for (var technology : DataModelLoader.loadTechnologies()) {
            known.add(technology.id()); technology.applications().forEach(a -> known.add(a.id()));
        }
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0,
                List.of("sol"), List.of(), Map.of(), known, List.of());
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", app, "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 1000, recipe.work().equipment().operatorProfession(), false, 0));
        var deposits = recipe.inputSources().stream().filter(i -> i.source() == ProcessInput.Source.DEPOSIT)
                .map(i -> new GeologicalDeposit(i.materialId(), "earth", i.materialId(), i.kgPerBatch(),
                        i.kgPerBatch(), 1, true, "owner")).toList();
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .industrialFacilities(List.of(facility)).geologicalDeposits(deposits)
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e14,
                        recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 10, orders)))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e12)))
                .marketAccounts(List.of(new MarketAccount("hub", 0))).build();
    }

    private Map<String, MarketOrder> orders(GameState state) {
        return new TreeMap<>(state.commercialHubs().getFirst().activeOrders());
    }
    private GameState withOrders(GameState state, Map<String, MarketOrder> orders) {
        var hub = state.commercialHubs().getFirst();
        return state.withCommercialHubs(List.of(hub.withInventory(state.turn(),
                orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
    }
    private IndustryMarketProcessor.TurnResult execute(GameState state, String app, double energyFraction) {
        return new IndustryMarketProcessor().process(state, Map.of("factory", 1000), Map.of(), Map.of("factory", 1000),
                Map.of("factory", new ProductionWork.EnergyBudget(recipe(app).work().energyKwhPerBatch() * energyFraction, 0)));
    }
    private IndustryRecipeCatalog.Recipe recipe(String app) { return IndustryRecipeCatalog.find(app); }
}
