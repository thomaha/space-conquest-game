package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.economy.MunicipalMaterialPolicy;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BoronIndustryTest {
    private static final List<String> APPS = List.of("boron_ore_extraction", "boric_acid_refining", "borate_process_water_recovery",
            "borax_crystallization", "boric_acid_dehydration", "boron_magnesium_reduction", "boron_cake_acid_washing",
            "boron_powder_purification", "boron_magnesium_chloride_recovery", "magnet_boron_oxide_preparation",
            "boron_magnet_feed_preparation", "synthesis_boron_nitride", "borosilicate_glass_manufacturing",
            "borosilicate_cullet_remelting", "boron_carbide_synthesis", "borated_polyethylene_compounding", "magnet_boron_reduction");

    @Test void chemicalAndElementalGradesConserveElementsAndApplicationCapital() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var state = world(app); var recipe = recipe(app); var result = execute(state, app, 1);
            var account = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), 1e-3, app + "/" + id));
            assertConserved(state, recipe, account);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-3, app);
            assertTrue(account.operatingCashCredits() >= 0, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1); assertEquals(recipe, generation.recipe(), app);
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10),
                    generation.size(10).materialsKg().get(id), .01, app));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10),
                    generation.size(10).equipment().getFirst().quantityKg(), .01, app);
        }
        var acid = execute(world("boric_acid_refining"), "boric_acid_refining", 1).industryAccounts().getFirst();
        assertEquals(100000, elements(acid, "boric_acid").get("B"), 1e-3);
        assertEquals(563636.3636363636, acid.producedKg().get("boric_acid"), 1e-3);
        assertEquals(.98, OreAssay.standard("amorphous_boron_powder").fraction("B"), 1e-9);
        assertEquals(100000, recipe("boron_powder_purification").outputsKg().get("refined_boron"));
        assertFalse(recipe("synthesis_boron_nitride").inputsKg().containsKey("boron_ore"));
        assertEquals(.44, OreAssay.standard("crystalline_boron_nitride").fraction("B"), 1e-9);
        assertEquals(5000, OreAssay.standard("borated_polyethylene").elementsKg(100000).get("B"), 1e-5);
        assertTrue(recipe("boric_acid_refining").inputsKg().containsKey("nickel_process_steam"));
        assertTrue(recipe("magnet_boron_oxide_preparation").inputsKg().containsKey("boron_trioxide"));
        assertTrue(recipe("boron_magnet_feed_preparation").outputsKg().containsKey("magnet_grade_boron"));
    }

    @Test void leanOreFiniteDepositsAndPaidReagentsBoundOutput() throws Exception {
        var state = world("boric_acid_refining"); var orders = orders(state); var ore = orders.get("boron_ore");
        var lean = DataModelLoader.loadMaterials().stream().filter(m -> m.id().equals("boron_ore"))
                .findFirst().orElseThrow().depositAssays().get(1);
        orders.put("boron_ore", ore.withInventory(new OreInventory(List.of(new OreLot("boron_ore", "lean", ore.supplyKg(), lean)))));
        state = withOrders(state, orders); var acid = execute(state, "boric_acid_refining", 1).industryAccounts().getFirst();
        assertConserved(state, recipe("boric_acid_refining"), acid);
        assertEquals(50000, elements(acid, "boric_acid").get("B"), 1e-3);
        for (String app : List.of("boric_acid_refining", "boron_magnesium_reduction", "boron_cake_acid_washing",
                "boron_powder_purification", "borosilicate_cullet_remelting")) {
            var base = world(app);
            assertTrue(execute(withOrders(base, Map.of()), app, 1).industryAccounts().getFirst().producedKg().isEmpty(), app);
            assertTrue(execute(base, app, 0).industryAccounts().getFirst().producedKg().isEmpty(), app);
        }
        state = world("boron_cake_acid_washing"); orders = orders(state); var hcl = orders.get("hydrochloric_acid");
        orders.put("hydrochloric_acid", hcl.withSupply(hcl.supplyKg() / 4));
        assertEquals(26250, elements(execute(withOrders(state, orders), "boron_cake_acid_washing", 1)
                .industryAccounts().getFirst(), "amorphous_boron_powder").get("B"), 1e-3);
        state = world("boron_ore_extraction"); var extracted = execute(state, "boron_ore_extraction", 1);
        assertTrue(execute(state.toBuilder().geologicalDeposits(extracted.deposits()).build(), "boron_ore_extraction", 1)
                .industryAccounts().getFirst().producedKg().isEmpty());
        var geology = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build());
        assertTrue(geology.geologicalDeposits().stream().anyMatch(d -> d.planetId().equals("earth")
                && d.materialId().equals("boron_ore") && !d.isDiscovered() && d.remainingVolumeKg() > 0));
    }

    @Test void actualAcidOxideCakeAndPowderLotsReachElementalGradeWithLosses() throws Exception {
        var first = execute(world("boric_acid_refining"), "boric_acid_refining", 1).industryAccounts().getFirst();
        var second = execute(world("boric_acid_refining"), "boric_acid_refining", 1).industryAccounts().getFirst();
        var combined = new HashMap<>(first.producedKg()); second.producedKg().forEach((id, kg) -> combined.merge(id, kg, Double::sum));
        var receipt = new IndustryAccount("pooled", combined, combined, Map.of(), 0, 0, 0, 0, 0, 0)
                .withOreInventory(first.oreInventory().plus(second.oreInventory()));
        for (String app : List.of("boric_acid_dehydration", "boron_magnesium_reduction", "boron_cake_acid_washing",
                "boron_powder_purification")) {
            var state = fromReceipt(app, receipt);
            receipt = execute(state, app, 1).industryAccounts().getFirst();
            assertConserved(state, recipe(app), receipt);
        }
        assertEquals(100000, receipt.producedKg().get("refined_boron"), 1e-3);
        assertFalse(recipe("boron_magnesium_reduction").outputsKg().containsKey("refined_boron"));
        assertFalse(recipe("boron_cake_acid_washing").outputsKg().containsKey("refined_boron"));
        var washed = execute(world("boron_cake_acid_washing"), "boron_cake_acid_washing", 1).industryAccounts().getFirst();
        var recoveredState = fromReceipt("boron_magnesium_chloride_recovery", washed);
        var recovered = execute(recoveredState, "boron_magnesium_chloride_recovery", 1).industryAccounts().getFirst();
        assertConserved(recoveredState, recipe("boron_magnesium_chloride_recovery"), recovered);
        double feedMg = elements(washed, "boron_magnesium_chloride_liquor").get("Mg");
        assertEquals(feedMg * .98, elements(recovered, "anhydrous_magnesium_chloride").get("Mg"), 1e-3);
        assertFalse(recovered.producedKg().containsKey("refined_magnesium"));
        var metal = execute(fromReceipt("magnesium_chloride_electrolysis", recovered),
                "magnesium_chloride_electrolysis", 1).industryAccounts().getFirst();
        assertEquals(100000, metal.producedKg().get("refined_magnesium"), 1e-3);
        assertTrue(metal.producedKg().get("chlorine_gas") > 0);
    }

    @Test void finiteMatchingCulletRecyclesGlassWithoutGrantingElementalBoron() throws Exception {
        var state = world("borosilicate_cullet_remelting"); var orders = orders(state); var cullet = orders.get("sorted_borosilicate_cullet");
        orders.put("sorted_borosilicate_cullet", cullet.withSupply(cullet.supplyKg() / 2));
        var glass = execute(withOrders(state, orders), "borosilicate_cullet_remelting", 1).industryAccounts().getFirst();
        assertEquals(50000, glass.producedKg().get("borosilicate_glass"), 1e-3);
        assertEquals(50000 * .13 * 22 / 70, elements(glass, "borosilicate_glass").get("B"), 1e-3);
        assertFalse(glass.producedKg().containsKey("refined_boron"));
        orders.put("sorted_borosilicate_cullet", cullet.withInventory(new OreInventory(List.of(new OreLot("sorted_borosilicate_cullet",
                "wrong-glass", cullet.supplyKg(), OreAssay.standard("glass_cullet"))))));
        assertTrue(execute(withOrders(state, orders), "borosilicate_cullet_remelting", 1)
                .industryAccounts().getFirst().producedKg().isEmpty());
        var policy = MunicipalMaterialPolicy.load();
        assertEquals("sorted_borosilicate_cullet", policy.recovery().get("borosilicate_glass").materialId());
    }

    private Map<String, Double> elements(IndustryAccount account, String id) {
        double kg = account.producedKg().getOrDefault(id, 0.0);
        return account.oreInventory().assay(id, kg).elementsKg(kg);
    }
    private GameState fromReceipt(String app, IndustryAccount receipt) throws Exception {
        var state = world(app); var orders = orders(state);
        for (String id : recipe(app).inputsKg().keySet()) {
            if (id.equals("argon_gas") || !receipt.producedKg().containsKey(id)) continue;
            double kg = receipt.producedKg().get(id);
            orders.put(id, orders.get(id).withSupply(kg).withInventory(receipt.oreInventory().take(id, kg, kg)));
        }
        return withOrders(state, orders);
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
            assay.elementsKg(source.kgPerBatch()).forEach((e, kg) -> inputs.merge(e, kg, Double::sum));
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
