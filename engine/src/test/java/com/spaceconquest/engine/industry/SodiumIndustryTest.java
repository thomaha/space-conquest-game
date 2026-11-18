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

class SodiumIndustryTest {
    private static final List<String> APPS = List.of("sodium_salt_preparation", "sodium_process_water_recovery",
            "nitrogen_blanket_gas_preparation", "sodium_separation", "downs_bath_salt_recovery", "chlorine_liquefaction",
            "sodium_cooling_unit_assembly", "sodium_cooling_unit_recovery", "rock_salt_mining", "calcium_chloride_preparation",
            "caustic_soda_production", "hydrogen_chloride_synthesis");

    @Test void applicationOwnedDownsRouteConservesElementsAndInstalledBathCapital() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var state = world(app); var recipe = recipe(app); var result = execute(state, app, 1);
            var account = result.industryAccounts().getFirst();
            var runtimeRecipe = IndustryRecipeCatalog.forFacility(state, state.industrialFacilities().getFirst());
            runtimeRecipe.outputsKg().forEach((id, kg) -> assertEquals(kg,
                    account.producedKg().getOrDefault(id, 0.0), 1e-3, app + "/" + id));
            assertConserved(state, recipe, account);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-3, app);
            assertTrue(account.operatingCashCredits() >= 0, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1); assertEquals(recipe, generation.recipe(), app);
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10),
                    generation.size(10).materialsKg().get(id), .01, app));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10),
                    generation.size(10).equipment().getFirst().quantityKg(), .01, app);
        }
        var recipe = recipe("sodium_separation");
        assertFalse(recipe.inputsKg().containsKey("nitrates"));
        assertFalse(recipe.inputsKg().containsKey("purified_water"));
        assertEquals(100000, recipe.outputsKg().get("liquid_sodium"));
        assertEquals(100000 * 35.5 / 23, recipe.outputsKg().get("chlorine_gas"), 1e-3);
        assertTrue(recipe.outputsKg().get("sodium_separation_residue") > 12000);
        var bill = DevelopmentKnowledge.definition("sodium_separation").generation(1).size(1).materialsKg();
        assertEquals(150000, bill.get("anhydrous_calcium_chloride"));
        assertEquals(100000, bill.get("downs_sodium_chloride"));
        assertEquals(1500, recipe.inputsKg().get("anhydrous_calcium_chloride"));
        assertEquals(24000, bill.get("graphite_electrodes"));
        assertEquals(1100000, recipe.work().energyKwhPerBatch());
    }

    @Test void actualSaltPurityBlanketGasAndPowerBoundSodium() throws Exception {
        var state = world("sodium_salt_preparation"); var orders = orders(state); var feed = orders.get("rock_salt");
        var mixed = new HashMap<String, Double>();
        OreAssay.standard("rock_salt").massPercent().forEach((e, percent) -> mixed.put(e, percent * .95));
        OreAssay.standard("anhydrite").massPercent().forEach((e, percent) -> mixed.merge(e, percent * .05, Double::sum));
        orders.put("rock_salt", feed.withInventory(new OreInventory(List.of(new OreLot("rock_salt", "impure", feed.supplyKg(), new OreAssay(mixed))))));
        state = withOrders(state, orders); var prepared = execute(state, "sodium_salt_preparation", 1).industryAccounts().getFirst();
        assertConserved(state, recipe("sodium_salt_preparation"), prepared);
        assertEquals(247000, prepared.producedKg().get("downs_sodium_chloride"), 1e-3);
        for (String id : List.of("downs_sodium_chloride", "anhydrous_calcium_chloride", "graphite_electrodes", "dry_nitrogen")) {
            var base = world("sodium_separation"); orders = orders(base); orders.remove(id);
            assertTrue(execute(withOrders(base, orders), "sodium_separation", 1).industryAccounts().getFirst().producedKg().isEmpty(), id);
        }
        state = world("sodium_separation"); orders = orders(state); orders.remove("dry_nitrogen");
        orders.put("nitrogen_gas", new MarketOrder("nitrogen_gas", 100000, 0, 1, 0));
        assertTrue(execute(withOrders(state, orders), "sodium_separation", 1).industryAccounts().getFirst().producedKg().isEmpty());
        assertTrue(execute(state, "sodium_separation", 0).industryAccounts().getFirst().producedKg().isEmpty());
        assertEquals(25000, execute(state, "sodium_separation", .25).industryAccounts().getFirst().producedKg().get("liquid_sodium"), 1e-3);
        var geology = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build());
        assertTrue(geology.geologicalDeposits().stream().anyMatch(d -> d.planetId().equals("earth")
                && d.materialId().equals("rock_salt") && !d.isDiscovered() && d.remainingVolumeKg() > 0));
    }

    @Test void spentBathAndChlorineAreRealPaidRecoverableCoProducts() throws Exception {
        var salt = execute(world("sodium_salt_preparation"), "sodium_salt_preparation", 1).industryAccounts().getFirst();
        var cellState = fromReceipt("sodium_separation", salt);
        var cell = execute(cellState, "sodium_separation", 1).industryAccounts().getFirst();
        assertConserved(cellState, recipe("sodium_separation"), cell);
        var recoveryState = fromReceipt("downs_bath_salt_recovery", cell);
        var recovered = execute(recoveryState, "downs_bath_salt_recovery", 1).industryAccounts().getFirst();
        assertConserved(recoveryState, recipe("downs_bath_salt_recovery"), recovered);
        assertEquals(5500, recovered.producedKg().get("downs_sodium_chloride"), 1e-3);
        assertEquals(1400, recovered.producedKg().get("anhydrous_calcium_chloride"), 1e-3);
        assertEquals(12000, elements(recovered, "downs_bath_salt_recovery_residue").get("C"), 1e-3);
        var chlorineState = fromReceipt("chlorine_liquefaction", cell);
        var liquid = execute(chlorineState, "chlorine_liquefaction", 1).industryAccounts().getFirst();
        assertConserved(chlorineState, recipe("chlorine_liquefaction"), liquid);
        assertEquals(cell.producedKg().get("chlorine_gas") * .99, liquid.producedKg().get("liquefied_chlorine"), 1e-3);
        assertFalse(recipe("caustic_soda_production").outputsKg().containsKey("liquid_sodium"));
        assertTrue(recipe("caustic_soda_production").inputsKg().containsKey("purified_water"));
        var acidState = fromReceipt("hydrogen_chloride_synthesis", cell);
        var acid = execute(acidState, "hydrogen_chloride_synthesis", 1).industryAccounts().getFirst();
        assertConserved(acidState, recipe("hydrogen_chloride_synthesis"), acid);
        assertEquals(1000, acid.producedKg().get("hydrochloric_acid"), 1e-3);
    }

    @Test void finiteCollectedCoolingEquipmentRecoversSodiumAndRejectsOtherFeed() throws Exception {
        var assembled = execute(world("sodium_cooling_unit_assembly"), "sodium_cooling_unit_assembly", 1).industryAccounts().getFirst();
        assertEquals(100000 + 1000 * OreAssay.standard("industrial_glass").fraction("Na"),
                elements(assembled, "sodium_cooling_units").get("Na"), 1e-3);
        var state = world("sodium_cooling_unit_recovery"); var orders = orders(state); var spent = orders.get("spent_sodium_cooling_units");
        orders.put("spent_sodium_cooling_units", spent.withSupply(spent.supplyKg() / 2));
        var result = execute(withOrders(state, orders), "sodium_cooling_unit_recovery", 1).industryAccounts().getFirst();
        assertEquals(47500, result.producedKg().get("liquid_sodium"), 1e-3);
        assertEquals(22500, result.producedKg().get("steel_scrap"), 1e-3);
        orders.remove("spent_sodium_cooling_units");
        assertTrue(execute(withOrders(state, orders), "sodium_cooling_unit_recovery", 1).industryAccounts().getFirst().producedKg().isEmpty());
        orders.put("spent_sodium_cooling_units", spent.withInventory(new OreInventory(List.of(new OreLot("spent_sodium_cooling_units",
                "wrong-feed", spent.supplyKg(), OreAssay.standard("rock_salt"))))));
        assertTrue(execute(withOrders(state, orders), "sodium_cooling_unit_recovery", 1).industryAccounts().getFirst().producedKg().isEmpty());
        var policy = MunicipalMaterialPolicy.load();
        assertEquals("spent_sodium_cooling_units", policy.recovery().get("sodium_cooling_units").materialId());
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
