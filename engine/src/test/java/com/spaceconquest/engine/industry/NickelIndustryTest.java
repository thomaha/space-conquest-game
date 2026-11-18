package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NickelIndustryTest {
    private static final List<String> APPS = List.of("nickel_ore_mining", "nickel_limonite_mining",
            "ferronickel_rkef_smelting", "nickel_process_steam_generation", "nickel_hpal_leaching",
            "nickel_sulfate_refining", "nickel_refining", "nickel_scrap_refining",
            "austenitic_stainless_steelmaking", "austenitic_stainless_remelting", "industrial_surface_water_treatment");

    @Test void nickelRoutesUseActualContainedMetalFiniteInputsAndApplicationCapital() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var state = world(app); var recipe = recipe(app); var result = execute(state, app);
            var account = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), 1e-3, app + "/" + id));
            assertConserved(state, IndustryRecipeCatalog.forFacility(state, state.industrialFacilities().getFirst()), account);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-3, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(recipe, generation.recipe(), app);
            assertTrue(recipe.work().equipment().referenceCrew() > 0, app);
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10), generation.size(10).materialsKg().get(id), .01));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10), generation.size(10).equipment().getFirst().quantityKg(), .01);
            if (recipe.extractsDeposit()) assertEquals(0, result.deposits().getFirst().remainingVolumeKg(), 1e-6);
        }
        assertEquals(100000, recipe("ferronickel_rkef_smelting").outputsKg().get("ferronickel") * OreAssay.standard("ferronickel").fraction("Ni"), 1e-6);
        assertEquals(100000, recipe("nickel_hpal_leaching").outputsKg().get("nickel_mixed_hydroxide") * OreAssay.standard("nickel_mixed_hydroxide").fraction("Ni"), 1e-6);
        assertEquals(500000, DevelopmentKnowledge.definition("nickel_hpal_leaching").generation(1).size(1).materialsKg().get("refined_titanium"));
        assertEquals(20000000, DevelopmentKnowledge.definition("nickel_hpal_leaching").generation(1).size(1).materialsKg().get("purified_water"));
        verifyGradeAndShortages();
        var leanLimonite = new OreAssay(Map.of("Ni", .6, "Co", .1, "Fe", 35.0, "Si", 5.0, "Mg", 1.0, "O", 58.3));
        var richLimonite = new OreAssay(Map.of("Ni", 2.4, "Co", .1, "Fe", 35.0, "Si", 5.0, "Mg", 1.0, "O", 56.5));
        assertTrue(com.spaceconquest.engine.market.OrePricing.value("nickel_limonite_ore", leanLimonite, null) > 0);
        assertTrue(com.spaceconquest.engine.market.OrePricing.gradeFactor("nickel_limonite_ore", richLimonite, null)
                > com.spaceconquest.engine.market.OrePricing.gradeFactor("nickel_limonite_ore", leanLimonite, null));
        var opening = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        for (String app : List.of("nickel_ore_mining", "ferronickel_rkef_smelting",
                "austenitic_stainless_steelmaking", "industrial_surface_water_treatment")) {
            var facility = opening.industrialFacilities().stream().filter(f -> f.id().startsWith("opening:terran_confederation:") && f.applicationId().equals(app)).findFirst().orElseThrow();
            assertTrue(DevelopedFactory.canOperate(opening, facility), app);
            var hub = opening.commercialHubs().stream().filter(h -> h.entityId().equals(facility.planetId())).findFirst().orElseThrow();
            recipe(app).inputsKg().keySet().forEach(id -> assertTrue(hub.activeOrders().get(id).supplyKg() > 0, app + "/" + id));
        }
    }

    private void verifyGradeAndShortages() throws Exception {
        for (double grade : List.of(.75, 3.0)) {
            var state = world("ferronickel_rkef_smelting"); var orders = orders(state); var ore = orders.get("nickel_ore");
            orders.put("nickel_ore", ore.withInventory(new OreInventory(List.of(new OreLot("nickel_ore", "assayed", ore.supplyKg(),
                    new OreAssay(Map.of("Ni", grade, "Fe", 15.0, "Mg", 12.0, "Si", 20.0, "O", 53.0 - grade)))))));
            state = withOrders(state, orders); var account = execute(state, "ferronickel_rkef_smelting").industryAccounts().getFirst();
            assertEquals(500000 * grade / 1.5, account.producedKg().get("ferronickel"), 1e-3);
            assertConserved(state, IndustryRecipeCatalog.forFacility(state, state.industrialFacilities().getFirst()), account);
        }
        var state = world("nickel_hpal_leaching"); var orders = orders(state); var steam = orders.get("nickel_process_steam");
        orders.put("nickel_process_steam", steam.withSupply(steam.supplyKg() * .25));
        var result = execute(withOrders(state, orders), "nickel_hpal_leaching");
        assertEquals(62500, result.industryAccounts().getFirst().producedKg().get("nickel_mixed_hydroxide"), 1e-3);
        assertEquals(500000, result.productionEnergyKwh().get("earth"), 1e-3);
        orders.remove("nickel_process_steam");
        assertTrue(execute(withOrders(state, orders), "nickel_hpal_leaching").industryAccounts().getFirst().producedKg().isEmpty());
        state = world("nickel_refining"); orders = orders(state); orders.remove("nickel_sulfate");
        orders.put("nickel_ore", new MarketOrder("nickel_ore", 10000000, 0, 1, 0));
        assertTrue(execute(withOrders(state, orders), "nickel_refining").industryAccounts().getFirst().producedKg().isEmpty());
        state = world("nickel_scrap_refining"); orders = orders(state); orders.clear();
        orders.put("austenitic_stainless_scrap", new MarketOrder("austenitic_stainless_scrap", 103000, 0, 1, 0));
        assertTrue(execute(withOrders(state, orders), "nickel_scrap_refining").industryAccounts().getFirst().producedKg().isEmpty());
        state = world("austenitic_stainless_remelting");
        var account = execute(state, "austenitic_stainless_remelting").industryAccounts().getFirst();
        assertEquals(9800, account.producedKg().get("austenitic_stainless_steel") * OreAssay.standard("austenitic_stainless_steel").fraction("Ni"), 1e-6);
        assertFalse(account.producedKg().containsKey("nickel"));
    }

    @Test void measuredLateriteAssaysChangeNickelRecovery() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        assertMeasuredNickelRecovery("nickel_ore", "ferronickel_rkef_smelting", "ferronickel", 0.20);
        assertMeasuredNickelRecovery("nickel_limonite_ore", "nickel_hpal_leaching",
                "nickel_mixed_hydroxide", 0.40);
    }

    private void assertMeasuredNickelRecovery(String oreId, String application, String productId,
                                             double productNickelFraction) throws Exception {
        var material = DataModelLoader.loadMaterials().stream().filter(item -> item.id().equals(oreId))
                .findFirst().orElseThrow();
        assertEquals(1, material.depositAssays().size(), oreId);
        var recipe = recipe(application);
        var baseAssay = OreAssay.standard(oreId);
        for (var assay : List.of(baseAssay, material.depositAssays().getFirst())) {
            var state = world(application);
            var orders = orders(state);
            var feed = orders.get(oreId);
            orders.put(oreId, feed.withInventory(new OreInventory(List.of(
                    new OreLot(oreId, "measured:" + oreId, feed.supplyKg(), assay)))));
            state = withOrders(state, orders);
            var facility = state.industrialFacilities().getFirst();
            var plan = RefineryProcess.plan(state, facility, RefineryState.empty());
            double outputKg = plan.recipe().outputsKg().getOrDefault(productId, 0.0);
            var account = execute(state, application).industryAccounts().getFirst();
            assertEquals(outputKg, account.producedKg().getOrDefault(productId, 0.0), 1e-3, oreId);
            double productNickelKg = outputKg * OreAssay.standard(productId).fraction("Ni");
            double expectedNickelKg = recipe.outputsKg().get(productId) * productNickelFraction * assay.fraction("Ni")
                    / baseAssay.fraction("Ni");
            assertEquals(expectedNickelKg, productNickelKg, 1e-3, oreId + " plan=" + plan);
        }
    }

    private void assertConserved(GameState state, IndustryRecipeCatalog.Recipe recipe, IndustryAccount account) {
        if (recipe.assayProcess() != null) {
            AssayProductionTestAssertions.assertMatchesDeclaredPlan(state, recipe, account);
            return;
        }
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        for (var source : recipe.inputSources()) {
            var order = state.commercialHubs().getFirst().activeOrders().get(source.materialId());
            var assay = source.source() != ProcessInput.Source.MARKET ? OreAssay.standard(source.materialId())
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
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, existing) -> new MarketOrder(id,
                existing == null ? 0 : existing.supplyKg(), kg * 2 / 30 + 1, 1, 0,
                existing == null ? OreInventory.empty() : existing.oreInventory())));
        var known = new ArrayList<>(APPS); known.addAll(List.of("electricity", "industrial_production",
                "ferrochromium_smelting", "ferromanganese_smelting", "surface_water_treatment"));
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
