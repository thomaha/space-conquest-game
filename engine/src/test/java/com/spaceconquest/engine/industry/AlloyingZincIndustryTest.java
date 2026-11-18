package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AlloyingZincIndustryTest {
    private static final List<String> APPS = List.of("manganese_ore_mining", "ferromanganese_smelting",
            "ferrochromium_smelting", "manganese_steel_alloying", "ferritic_stainless_steelmaking", "zinc_ore_roasting",
            "sulfuric_acid_production", "galvanizing_flux_synthesis", "hot_dip_galvanizing", "stainless_steel_remelting",
            "manganese_steel_remelting", "galvanized_steel_recovery", "chromium_ore_mining", "zinc_ore_extraction", "zinc_refining");
    private static final Set<String> RECYCLERS = Set.of("stainless_steel_remelting", "manganese_steel_remelting", "galvanized_steel_recovery");

    @Test void alloyAndZincRoutesConserveElementsUseActualGradesAndRetainCapitalRequirements() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var recipe = recipe(app); var state = world(app); var facility = state.industrialFacilities().getFirst();
            var quote = ProductionWork.quote(state, facility, facility.allocatedWorkers());
            assertTrue(quote.batchesPerDay() > 0, app + ": " + quote.blocker());
            var runtimeRecipe = IndustryRecipeCatalog.forFacility(state, facility);
            var result = execute(state, app); var account = result.industryAccounts().getFirst();
            runtimeRecipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), 1e-4, app + "/" + id));
            assertConserved(state, runtimeRecipe, account);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-4, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1); assertEquals(recipe, generation.recipe(), app);
            assertEquals(1000, recipe.work().equipment().referenceCrew());
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10), generation.size(10).materialsKg().get(id), 1e-3));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10), generation.size(10).equipment().getFirst().quantityKg(), 1e-3);
            if (recipe.extractsDeposit()) assertEquals(0, result.deposits().getFirst().remainingVolumeKg(), 1e-6);
        }
        var galvanized = DevelopmentKnowledge.definition("hot_dip_galvanizing").generation(1);
        assertEquals(50000, galvanized.size(1).materialsKg().get("refined_zinc"));
        assertEquals(3000, recipe("hot_dip_galvanizing").inputsKg().get("refined_zinc"));
        assertEquals(20000, DevelopmentKnowledge.definition("zinc_refining").generation(1).size(1).materialsKg().get("sulfuric_acid"));
        assertEquals(1000, recipe("zinc_refining").inputsKg().get("sulfuric_acid"));
        assertEquals(20000, galvanized.size(1).materialsKg().get("polyethylene"));
        assertEquals(1000000, DevelopmentKnowledge.definition("petrochemical_steam_cracking").generation(1).size(1).materialsKg().get("stainless_steel"));
        verifyShortagesAndAssays();
        var opening = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        for (String app : APPS) if (!RECYCLERS.contains(app)) {
            var facility = opening.industrialFacilities().stream().filter(f -> f.id().startsWith("opening:terran_confederation:") && f.applicationId().equals(app)).findFirst().orElseThrow();
            assertTrue(DevelopedFactory.canOperate(opening, facility), app);
            var hub = opening.commercialHubs().stream().filter(h -> h.entityId().equals(facility.planetId())).findFirst().orElseThrow();
            recipe(app).inputsKg().keySet().forEach(id -> assertTrue(hub.activeOrders().get(id).supplyKg() > 0, app + "/" + id));
        }
    }

    private void verifyShortagesAndAssays() throws Exception {
        var galvanizing = world("hot_dip_galvanizing"); var orders = orders(galvanizing); var zinc = orders.get("refined_zinc");
        orders.put("refined_zinc", zinc.withSupply(zinc.supplyKg() * .25));
        var result = execute(withOrders(galvanizing, orders), "hot_dip_galvanizing");
        assertEquals(25000, result.industryAccounts().getFirst().producedKg().get("galvanized_steel"), 1e-4);
        assertEquals(7500, result.productionEnergyKwh().get("earth"), 1e-4);
        assertTrue(result.industryAccounts().getFirst().inputCostsCredits() > 0);
        var refining = world("zinc_refining"); orders = orders(refining); orders.remove("zinc_calcine");
        orders.put("zinc_ore", new MarketOrder("zinc_ore", 1000000, 0, 1, 0));
        assertTrue(execute(withOrders(refining, orders), "zinc_refining").industryAccounts().getFirst().producedKg().isEmpty());
        var stainless = world("ferritic_stainless_steelmaking"); orders = orders(stainless); orders.remove("oxygen_gas");
        var stainlessRun = execute(withOrders(stainless, orders), "ferritic_stainless_steelmaking").industryAccounts().getFirst();
        assertTrue(stainlessRun.producedKg().values().stream().mapToDouble(Double::doubleValue).sum() < 1e-4,
                stainlessRun.producedKg().toString());
        var ferro = world("ferrochromium_smelting"); orders = orders(ferro); var ore = orders.get("chromium_ore");
        orders.put("chromium_ore", ore.withInventory(new OreInventory(List.of(new OreLot("chromium_ore", "lower-grade", ore.supplyKg(),
                new OreAssay(Map.of("Cr", 23.0, "Fe", 25.0, "O", 29.0, "Si", 23.0)))))));
        var lean = withOrders(ferro, orders); var recovered = execute(lean, "ferrochromium_smelting").industryAccounts().getFirst();
        assertTrue(recovered.producedKg().get("ferrochromium") < 100000);
        assertConserved(lean, IndustryRecipeCatalog.forFacility(lean, lean.industrialFacilities().getFirst()), recovered);
        for (String app : RECYCLERS) {
            var recycling = world(app); orders = orders(recycling); orders.clear();
            assertTrue(execute(withOrders(recycling, orders), app).industryAccounts().getFirst().producedKg().isEmpty(), app);
        }
        assertEquals(3000, recipe("galvanized_steel_recovery").inputsKg().get("galvanized_steel_scrap") * OreAssay.standard("galvanized_steel_scrap").fraction("Zn"));
        assertEquals(2700, recipe("galvanized_steel_recovery").outputsKg().get("refined_zinc"));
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
        recipe.outputsKg().forEach((id, kg) -> {
            var existing = orders.get(id);
            orders.put(id, new MarketOrder(id, existing == null ? 0 : existing.supplyKg(),
                    Math.max(kg, existing == null ? 0 : existing.demandKg()), 1,
                    existing == null ? 0 : existing.shortcomingScore(), existing == null ? null : existing.oreInventory()));
        });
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
