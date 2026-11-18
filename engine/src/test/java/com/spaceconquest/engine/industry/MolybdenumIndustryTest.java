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

class MolybdenumIndustryTest {
    private static final List<String> APPS = List.of("molybdenum_ore_mining", "flotation_frother_synthesis",
            "industrial_ammonia_synthesis", "molybdenite_flotation", "molybdenite_roasting", "molybdic_oxide_purification",
            "molybdenum_refining", "molybdenum_steelmaking", "molybdenum_scrap_remelting", "molybdenum_steel_remelting");

    @Test void copperAndMolybdenumRoutesConserveElementsAndOwnScaledCapital() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var state = world(app); var recipe = recipe(app);
            var facility = state.industrialFacilities().getFirst();
            var runtimeRecipe = IndustryRecipeCatalog.forFacility(state, facility);
            var result = execute(state, app, 1);
            var account = result.industryAccounts().getFirst();
            runtimeRecipe.outputsKg().forEach((id, kg) -> assertEquals(kg,
                    account.producedKg().getOrDefault(id, 0.0), 1e-3, app + "/" + id));
            assertConserved(state, recipe, account);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-3, app);
            assertTrue(account.operatingCashCredits() >= 0, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(recipe, generation.recipe(), app);
            assertEquals(1000, recipe.work().equipment().referenceCrew(), app);
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(
                    kg * FactorySizing.multiplier(10), generation.size(10).materialsKg().get(id), .01, app));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10),
                    generation.size(10).equipment().getFirst().quantityKg(), .01, app);
            if (recipe.extractsDeposit()) assertEquals(0, result.deposits().getFirst().remainingVolumeKg(), 1e-6);
        }
        assertFalse(recipe("molybdenum_refining").inputsKg().containsKey("molybdenum_ore"));
        assertFalse(recipe("molybdenum_refining").outputsKg().containsKey("sulfur"));
        assertEquals(100000, recipe("molybdenum_refining").outputsKg().get("refined_molybdenum"));
        assertEquals(143600, recipe("molybdenite_roasting").outputsKg().get("sulfur_dioxide_gas"));
        assertEquals(90, OreAssay.standard("rhenium_oxide_dust").elementsKg(
                recipe("molybdenite_roasting").outputsKg().get("rhenium_oxide_dust")).get("Re"), 1e-6);
        assertTrue(recipe("molybdenum_steelmaking").inputsKg().containsKey("technical_molybdic_oxide"));
        assertFalse(recipe("molybdenum_steelmaking").inputsKg().containsKey("refined_molybdenum"));
        assertEquals(1400000, recipe("molybdic_oxide_purification").work().energyKwhPerBatch()
                + recipe("molybdenum_refining").work().energyKwhPerBatch());
        var policy = MunicipalMaterialPolicy.load();
        assertEquals("molybdenum_steel_scrap", policy.recovery().get("molybdenum_alloy_steel").materialId());
        var geology = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build());
        assertTrue(geology.geologicalDeposits().stream().anyMatch(d -> d.planetId().equals("earth")
                && d.materialId().equals("molybdenum_ore") && !d.isDiscovered() && d.remainingVolumeKg() > 0));
        var ore = DataModelLoader.loadMaterials().stream().filter(m -> m.id().equals("molybdenum_ore")).findFirst().orElseThrow();
        assertTrue(ore.depositAssays().stream().anyMatch(a -> a.fraction("Cu") == 0 && a.fraction("Re") == 0));
        assertTrue(ore.depositAssays().stream().anyMatch(a -> a.fraction("Cu") > 0 && a.fraction("Re") > 0));
    }

    @Test void actualOreControlsCopperRheniumAndMolybdenumRecovery() throws Exception {
        for (double grade : List.of(.06, .18)) {
            var state = world("molybdenite_flotation"); var orders = orders(state); var feed = orders.get("molybdenum_ore");
            var fractions = new TreeMap<>(OreAssay.standard("molybdenum_ore").massPercent());
            fractions.put("Mo", grade); fractions.put("O", fractions.get("O") + .12 - grade);
            orders.put("molybdenum_ore", feed.withInventory(new OreInventory(List.of(new OreLot(
                    "molybdenum_ore", "actual", feed.supplyKg(), new OreAssay(fractions))))));
            state = withOrders(state, orders); var account = execute(state, "molybdenite_flotation", 1).industryAccounts().getFirst();
            assertConserved(state, recipe("molybdenite_flotation"), account);
            double kg = account.producedKg().get("molybdenite_concentrate");
            assertEquals(108000 * grade / .12, AssayProductionTestAssertions.plannedElementKg(state,
                    recipe("molybdenite_flotation"), account, "molybdenite_concentrate", "Mo"), 1e-3);
        }
        var state = world("molybdenite_flotation"); var orders = orders(state); var feed = orders.get("molybdenum_ore");
        var fractions = new TreeMap<>(OreAssay.standard("molybdenum_ore").massPercent());
        fractions.remove("Cu"); fractions.remove("Re"); fractions.put("O", fractions.get("O") + .8001);
        orders.put("molybdenum_ore", feed.withInventory(new OreInventory(List.of(new OreLot("molybdenum_ore",
                "primary molybdenite", feed.supplyKg(), new OreAssay(fractions))))));
        state = withOrders(state, orders); var primary = execute(state, "molybdenite_flotation", 1).industryAccounts().getFirst();
        assertConserved(state, recipe("molybdenite_flotation"), primary);
        assertFalse(primary.producedKg().containsKey("copper_concentrate"));
        double concentrateKg = primary.producedKg().get("molybdenite_concentrate");
        var assay = AssayProductionTestAssertions.plannedOutputAssay(state, "molybdenite_flotation",
                "molybdenite_concentrate");
        var roast = world("molybdenite_roasting"); var roastOrders = orders(roast); var stock = roastOrders.get("molybdenite_concentrate");
        roastOrders.put("molybdenite_concentrate", stock.withInventory(new OreInventory(List.of(new OreLot(
                "molybdenite_concentrate", "no rhenium", stock.supplyKg(), assay)))));
        roast = withOrders(roast, roastOrders); var roasted = execute(roast, "molybdenite_roasting", 1).industryAccounts().getFirst();
        assertConserved(roast, recipe("molybdenite_roasting"), roasted);
        assertFalse(roasted.producedKg().containsKey("rhenium_oxide_dust"));
    }

    @Test void acidCaptureAndMetalRecoveryRequirePaidPhysicalInputs() throws Exception {
        var acidState = world("sulfuric_acid_production");
        var acid = execute(acidState, "sulfuric_acid_production", 1).industryAccounts().getFirst();
        assertEquals(100000, acid.producedKg().get("sulfuric_acid"), 1e-5);
        assertConserved(acidState, recipe("sulfuric_acid_production"), acid);
        var acidOrders = orders(acidState); acidOrders.remove("oxygen_gas");
        assertTrue(execute(withOrders(acidState, acidOrders), "sulfuric_acid_production", 1)
                .industryAccounts().getFirst().producedKg().isEmpty());
        for (String app : List.of("molybdenum_refining", "molybdenum_scrap_remelting", "molybdenum_steel_remelting")) {
            var state = world(app);
            assertTrue(execute(withOrders(state, Map.of()), app, 1).industryAccounts().getFirst().producedKg().isEmpty());
            assertTrue(execute(state, app, 0).industryAccounts().getFirst().producedKg().isEmpty());
        }
        var state = world("molybdenum_refining"); var orders = orders(state); var hydrogen = orders.get("hydrogen_gas");
        orders.put("hydrogen_gas", hydrogen.withSupply(hydrogen.supplyKg() * .25));
        assertEquals(25000, execute(withOrders(state, orders), "molybdenum_refining", 1)
                .industryAccounts().getFirst().producedKg().get("refined_molybdenum"), 1e-3);
        state = world("molybdenum_scrap_remelting"); orders = orders(state); var scrap = orders.get("molybdenum_scrap");
        orders.put("molybdenum_scrap", scrap.withInventory(new OreInventory(List.of(new OreLot("molybdenum_scrap", "alloy",
                scrap.supplyKg(), OreAssay.standard("molybdenum_alloy_steel"))))));
        assertTrue(execute(withOrders(state, orders), "molybdenum_scrap_remelting", 1).industryAccounts().getFirst().producedKg().isEmpty());
        var alloy = execute(world("molybdenum_steel_remelting"), "molybdenum_steel_remelting", 1).industryAccounts().getFirst();
        assertFalse(alloy.producedKg().containsKey("refined_molybdenum"));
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
