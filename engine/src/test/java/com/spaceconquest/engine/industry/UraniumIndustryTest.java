package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UraniumIndustryTest {
    private static final List<String> APPS = List.of("uranium_ore_mining", "uranium_groundwater_extraction",
            "uranium_refining", "uranium_in_situ_recovery", "uranium_process_water_treatment", "uranium_fuel_preparation");

    @Test void applicationBillsConserveElementsAndScaleCapital() throws Exception {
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
        assertEquals(.0025, OreAssay.standard("uranium_ore").fraction("U"), 1e-8);
        assertEquals(100000, OreAssay.standard("uranium_yellowcake").elementsKg(
                recipe("uranium_refining").outputsKg().get("uranium_yellowcake")).get("U"), 1e-3);
    }

    @Test void oreAssayAndLocalPaidInputsBoundRecovery() throws Exception {
        var state = world("uranium_refining"); var orders = orders(state); var ore = orders.get("uranium_ore");
        var lean = new OreAssay(Map.of("U", .125, "Th", .01, "Si", 46.5, "O", 53.365));
        orders.put("uranium_ore", ore.withInventory(new OreInventory(List.of(new OreLot("uranium_ore", "lean", ore.supplyKg(), lean)))));
        state = withOrders(state, orders); var recovered = execute(state, "uranium_refining", 1).industryAccounts().getFirst();
        assertConserved(state, recipe("uranium_refining"), recovered);
        assertEquals(50000, elements(recovered, "uranium_yellowcake").get("U"), 1e-3);
        assertTrue(elements(recovered, "uranium_refining_residue").get("Th") > 0);
        for (String app : List.of("uranium_refining", "uranium_in_situ_recovery", "uranium_fuel_preparation")) {
            var base = world(app);
            assertTrue(execute(withOrders(base, Map.of()), app, 1).industryAccounts().getFirst().producedKg().isEmpty(), app);
            assertTrue(execute(base, app, 0).industryAccounts().getFirst().producedKg().isEmpty(), app);
        }
        var base = world("uranium_refining"); orders = orders(base); orders.remove("sulfuric_acid");
        assertTrue(execute(withOrders(base, orders), "uranium_refining", 1).industryAccounts().getFirst().producedKg().isEmpty());
    }

    @Test void physicalYellowcakeFeedsAbstractFuelAndWaterRequiresTreatment() throws Exception {
        for (String app : List.of("uranium_refining", "uranium_in_situ_recovery")) {
            var recovered = execute(world(app), app, 1).industryAccounts().getFirst();
            assertFalse(recovered.producedKg().containsKey("refined_uranium"));
            assertFalse(recovered.producedKg().containsKey("purified_water"));
            assertEquals(25000, elements(recovered, app + "_residue").get("U"), 1e-3);
            var state = fromReceipt("uranium_fuel_preparation", recovered);
            var fuel = execute(state, "uranium_fuel_preparation", 1).industryAccounts().getFirst();
            assertConserved(state, recipe("uranium_fuel_preparation"), fuel);
            assertEquals(100000, fuel.producedKg().get("refined_uranium"), 1e-3);
        }
        var state = world("uranium_process_water_treatment");
        var treated = execute(state, "uranium_process_water_treatment", 1).industryAccounts().getFirst();
        assertConserved(state, recipe("uranium_process_water_treatment"), treated);
        assertEquals(9900000, treated.producedKg().get("purified_water"));
        assertEquals(120000, treated.producedKg().get("uranium_process_water_treatment_residue"), 1e-3);
        assertFalse(treated.producedKg().containsKey("uranium_bearing_groundwater"));
    }

    @Test void bothExtractionRoutesRequireFiniteLocalDiscoveredResources() throws Exception {
        for (String app : List.of("uranium_ore_mining", "uranium_groundwater_extraction")) {
            var state = world(app); var extracted = execute(state, app, 1);
            assertTrue(execute(state.toBuilder().geologicalDeposits(extracted.deposits()).build(), app, 1)
                    .industryAccounts().getFirst().producedKg().isEmpty(), app);
            assertTrue(execute(state.toBuilder().geologicalDeposits(List.of()).build(), app, 1)
                    .industryAccounts().getFirst().producedKg().isEmpty(), app);
        }
        var geology = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build());
        for (String id : List.of("uranium_ore", "uranium_bearing_groundwater"))
            assertTrue(geology.geologicalDeposits().stream().anyMatch(d -> d.planetId().equals("earth")
                    && d.materialId().equals(id) && !d.isDiscovered() && d.remainingVolumeKg() > 0), id);
    }
    private Map<String, Double> elements(IndustryAccount account, String id) {
        double kg = account.producedKg().getOrDefault(id, 0.0);
        return account.oreInventory().assay(id, kg).elementsKg(kg);
    }
    private GameState fromReceipt(String app, IndustryAccount receipt) throws Exception {
        var state = world(app); var orders = orders(state);
        for (String id : recipe(app).inputsKg().keySet()) {
            if (!receipt.producedKg().containsKey(id)) continue;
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
