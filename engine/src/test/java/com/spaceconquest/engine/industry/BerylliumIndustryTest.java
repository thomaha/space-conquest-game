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

class BerylliumIndustryTest {
    private static final List<String> APPS = List.of("beryllium_ore_extraction", "bertrandite_acid_leaching",
            "beryllium_hydroxide_precipitation", "beryllium_process_water_recovery", "ammonium_bifluoride_synthesis",
            "beryllium_fluoride_conversion", "beryllium_fluoride_calcination", "ammonium_bifluoride_regeneration",
            "beryllium_refining", "graphite_press_tooling_manufacture", "beryllium_vacuum_casting", "beryllium_powder_milling",
            "beryllium_vacuum_hot_pressing", "beryllium_structural_manufacturing", "copper_beryllium_alloying",
            "beryllium_scrap_remelting", "copper_beryllium_remelting");

    @Test void applicationOwnedPrimaryAndSecondaryRoutesConserveElementsAndCapital() throws Exception {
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
        assertEquals(100000, recipe("beryllium_vacuum_hot_pressing").outputsKg().get("refined_beryllium"));
        assertFalse(recipe("beryllium_refining").inputsKg().containsKey("beryllium_ore"));
        assertFalse(recipe("beryllium_refining").outputsKg().containsKey("refined_aluminum"));
        assertFalse(recipe("beryllium_refining").outputsKg().containsKey("silicon"));
        assertEquals(50000, DevelopmentKnowledge.definition("beryllium_vacuum_hot_pressing").generation(1)
                .size(1).materialsKg().get("graphite_press_tooling"));
        assertEquals(2000, OreAssay.standard("copper_beryllium_alloy").elementsKg(100000).get("Be"), 1e-5);
        var policy = MunicipalMaterialPolicy.load();
        assertEquals("sorted_beryllium_scrap", policy.recovery().get("beryllium_structural_parts").materialId());
        assertEquals("copper_beryllium_scrap", policy.recovery().get("copper_beryllium_alloy").materialId());
    }

    @Test void actualLowGradeOreAndPaidChemistryBoundOutput() throws Exception {
        var state = world("bertrandite_acid_leaching"); var orders = orders(state); var ore = orders.get("beryllium_ore");
        var lean = DataModelLoader.loadMaterials().stream().filter(m -> m.id().equals("beryllium_ore"))
                .findFirst().orElseThrow().depositAssays().get(1);
        orders.put("beryllium_ore", ore.withInventory(new OreInventory(List.of(new OreLot("beryllium_ore", "lean", ore.supplyKg(), lean)))));
        state = withOrders(state, orders); var leached = execute(state, "bertrandite_acid_leaching", 1).industryAccounts().getFirst();
        assertConserved(state, recipe("bertrandite_acid_leaching"), leached);
        assertEquals(60000, elements(leached, "beryllium_sulfate").get("Be"), 1e-3);
        for (String app : List.of("bertrandite_acid_leaching", "beryllium_hydroxide_precipitation", "beryllium_fluoride_conversion",
                "beryllium_refining", "beryllium_vacuum_hot_pressing", "beryllium_scrap_remelting")) {
            var base = world(app);
            assertTrue(execute(withOrders(base, Map.of()), app, 1).industryAccounts().getFirst().producedKg().isEmpty(), app);
            assertTrue(execute(base, app, 0).industryAccounts().getFirst().producedKg().isEmpty(), app);
        }
        state = world("beryllium_refining"); orders = orders(state); var magnesium = orders.get("refined_magnesium");
        orders.put("refined_magnesium", magnesium.withSupply(magnesium.supplyKg() / 4));
        assertEquals(26250, execute(withOrders(state, orders), "beryllium_refining", 1)
                .industryAccounts().getFirst().producedKg().get("beryllium_pebbles"), 1e-3);
        state = world("beryllium_ore_extraction");
        var extracted = execute(state, "beryllium_ore_extraction", 1);
        var exhausted = state.toBuilder().geologicalDeposits(extracted.deposits()).build();
        assertTrue(execute(exhausted, "beryllium_ore_extraction", 1).industryAccounts().getFirst().producedKg().isEmpty());
        var geology = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build());
        assertTrue(geology.geologicalDeposits().stream().anyMatch(d -> d.planetId().equals("earth")
                && d.materialId().equals("beryllium_ore") && !d.isDiscovered() && d.remainingVolumeKg() > 0));
    }

    @Test void capturedFluorideRequiresFreshHydrogenFluorideAndCannotRegenerateEverything() throws Exception {
        var calcined = execute(world("beryllium_fluoride_calcination"), "beryllium_fluoride_calcination", 1).industryAccounts().getFirst();
        var state = fromReceipt("ammonium_bifluoride_regeneration", calcined);
        var regenerated = execute(state, "ammonium_bifluoride_regeneration", 1).industryAccounts().getFirst();
        assertConserved(state, recipe("ammonium_bifluoride_regeneration"), regenerated);
        double grossCharge = recipe("beryllium_fluoride_conversion").inputsKg().get("ammonium_bifluoride");
        double recovered = regenerated.producedKg().get("ammonium_bifluoride");
        assertEquals(902471.1111111111, calcined.producedKg().get("captured_ammonium_fluoride"), 1e-3);
        assertEquals(1362487.4666666668, recovered, 1e-3);
        assertTrue(recovered < grossCharge);
        assertEquals(56179.2, grossCharge - recovered, 1e-3);
        var orders = orders(state); orders.remove("hydrogen_fluoride");
        assertTrue(execute(withOrders(state, orders), "ammonium_bifluoride_regeneration", 1)
                .industryAccounts().getFirst().producedKg().isEmpty());
        var reduced = execute(world("beryllium_refining"), "beryllium_refining", 1).industryAccounts().getFirst();
        assertEquals(110000 * 62.0 / 9, reduced.producedKg().get("magnesium_fluoride_slag"), 1e-3);
        assertEquals(110000 * 24.0 / 9, elements(reduced, "magnesium_fluoride_slag").get("Mg"), 1e-3);
        assertEquals(300000 - 110000 * 24.0 / 9, reduced.producedKg().get("refined_magnesium"), 1e-3);
    }

    @Test void actualIntermediateLotsReachMetalAndSegregatedScrapKeepsItsAlloy() throws Exception {
        var receipt = execute(world("bertrandite_acid_leaching"), "bertrandite_acid_leaching", 1).industryAccounts().getFirst();
        for (String app : List.of("beryllium_hydroxide_precipitation", "beryllium_fluoride_conversion",
                "beryllium_fluoride_calcination", "beryllium_refining", "beryllium_vacuum_casting",
                "beryllium_powder_milling", "beryllium_vacuum_hot_pressing")) {
            var state = fromReceipt(app, receipt);
            receipt = execute(state, app, 1).industryAccounts().getFirst();
            assertConserved(state, recipe(app), receipt);
        }
        assertEquals(100000, receipt.producedKg().get("refined_beryllium"), 1e-3);
        var alloy = execute(world("copper_beryllium_remelting"), "copper_beryllium_remelting", 1).industryAccounts().getFirst();
        assertEquals(2000, elements(alloy, "copper_beryllium_alloy").get("Be"), 1e-3);
        assertFalse(alloy.producedKg().containsKey("refined_beryllium"));
        var state = world("beryllium_scrap_remelting"); var orders = orders(state); var scrap = orders.get("sorted_beryllium_scrap");
        orders.put("sorted_beryllium_scrap", scrap.withInventory(new OreInventory(List.of(new OreLot("sorted_beryllium_scrap",
                "mixed-copper-scrap", scrap.supplyKg(), OreAssay.standard("copper_beryllium_scrap"))))));
        assertTrue(execute(withOrders(state, orders), "beryllium_scrap_remelting", 1)
                .industryAccounts().getFirst().producedKg().isEmpty());
    }

    private Map<String, Double> elements(IndustryAccount account, String id) {
        double kg = account.producedKg().getOrDefault(id, 0.0);
        return account.oreInventory().assay(id, kg).elementsKg(kg);
    }
    private GameState fromReceipt(String app, IndustryAccount receipt) throws Exception {
        var state = world(app); var orders = orders(state);
        for (String id : recipe(app).inputsKg().keySet()) {
            // Transfer the chemical/metal intermediate; this fixture separately purchases each full gas charge.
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
