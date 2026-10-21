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

class TitaniumIndustryTest {
    private static final List<String> APPS = List.of("titanium_ore_mining", "titanium_ore_beneficiation",
            "titanium_chlorination", "titanium_chloride_distillation", "argon_gas_extraction", "titanium_refining",
            "titanium_sponge_melting", "titanium_dioxide_oxidation", "titanium_scrap_preparation",
            "titanium_scrap_remelting", "alloy_titanium_aluminide", "titanium_aluminide_remelting",
            "titanium_parts_machining", "titanium_pigment_compounding", "titanium_pigmented_polymer_remelting");

    @Test void separateMetalAndPigmentRoutesConserveElementsAndScaleCapital() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var state = world(app); var recipe = recipe(app); var result = execute(state, app, 1);
            var account = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg,
                    account.producedKg().getOrDefault(id, 0.0), 1e-3, app + "/" + id));
            assertConserved(state, recipe, account);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-3, app);
            assertTrue(account.operatingCashCredits() < 1e12, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(recipe, generation.recipe(), app);
            assertEquals(1000, recipe.work().equipment().referenceCrew(), app);
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(
                    kg * FactorySizing.multiplier(10), generation.size(10).materialsKg().get(id), .01, app));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10),
                    generation.size(10).equipment().getFirst().quantityKg(), .01, app);
            if (recipe.extractsDeposit()) assertEquals(0, result.deposits().getFirst().remainingVolumeKg(), 1e-6);
        }
        assertTrue(recipe("titanium_refining").outputsKg().containsKey("titanium_sponge"));
        assertFalse(recipe("titanium_refining").inputsKg().containsKey("titanium_ore"));
        assertFalse(recipe("titanium_dioxide_oxidation").outputsKg().containsKey("refined_titanium"));
        assertFalse(recipe("titanium_dioxide_oxidation").inputsKg().containsKey("refined_magnesium"));
        assertEquals(100000, recipe("titanium_sponge_melting").outputsKg().get("refined_titanium"));
        assertEquals(100000 / .6, recipe("titanium_dioxide_oxidation").outputsKg().get("industrial_titanium_dioxide"));
        assertEquals(10000, recipe("titanium_parts_machining").outputsKg().get("titanium_scrap"));
        var policy = MunicipalMaterialPolicy.load();
        assertTrue(policy.sectors().get("infrastructure").basketKg().containsKey("titanium_pigmented_polypropylene"));
        assertEquals("titanium_scrap", policy.recovery().get("finished_titanium_parts").materialId());
        assertEquals("titanium_aluminide_scrap", policy.recovery().get("titanium_aluminide").materialId());
        var geology = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build());
        for (String material : List.of("titanium_ore", "argon_gas")) assertTrue(geology.geologicalDeposits().stream()
                .anyMatch(d -> d.planetId().equals("earth") && d.materialId().equals(material) && !d.isDiscovered()));
    }

    @Test void krollRegenerationIsPhysicalPaidAndRequiresMakeup() throws Exception {
        var reduction = execute(world("titanium_refining"), "titanium_refining", 1).industryAccounts().getFirst();
        double chloride = reduction.producedKg().get("anhydrous_magnesium_chloride");
        var state = world("magnesium_chloride_electrolysis"); var orders = orders(state);
        orders.put("anhydrous_magnesium_chloride", orders.get("anhydrous_magnesium_chloride").withSupply(chloride));
        var regeneration = execute(withOrders(state, orders), "magnesium_chloride_electrolysis", 1);
        var recovered = regeneration.industryAccounts().getFirst();
        assertEquals(96190.4761904762, recovered.producedKg().get("refined_magnesium"), 1e-5);
        assertEquals(298791.6666666667, recovered.producedKg().get("chlorine_gas"), 1e-5);
        assertEquals(4809.5238095238, 115000 - reduction.producedKg().get("refined_magnesium")
                - recovered.producedKg().get("refined_magnesium"), 1e-5);
        assertEquals(21208.3333333333, 320000 - recovered.producedKg().get("chlorine_gas"), 1e-5);
        double primaryEnergy = List.of("titanium_chlorination", "titanium_chloride_distillation", "titanium_refining",
                "titanium_sponge_melting").stream().mapToDouble(id -> recipe(id).work().energyKwhPerBatch()).sum()
                + regeneration.productionEnergyKwh().get("earth");
        assertEquals(2204285.714285714, primaryEnergy, .01);
        assertTrue(execute(withOrders(state, Map.of()), "magnesium_chloride_electrolysis", 1)
                .industryAccounts().getFirst().producedKg().isEmpty());
    }

    @Test void actualOreAndSortedScrapRespectGradeSupplyAndEnergy() throws Exception {
        for (double grade : List.of(15.0, 45.0)) {
            var state = world("titanium_ore_beneficiation"); var orders = orders(state); var feed = orders.get("titanium_ore");
            var assay = new OreAssay(Map.of("Ti", grade, "Fe", 35.0, "O", 65 - grade));
            orders.put("titanium_ore", feed.withInventory(new OreInventory(List.of(new OreLot(
                    "titanium_ore", "actual", feed.supplyKg(), assay)))));
            state = withOrders(state, orders); var account = execute(state, "titanium_ore_beneficiation", 1).industryAccounts().getFirst();
            assertConserved(state, recipe("titanium_ore_beneficiation"), account);
            double kg = account.producedKg().get("rutile_concentrate");
            assertEquals(102600 * grade / 30, account.oreInventory().assay("rutile_concentrate", kg).elementsKg(kg).get("Ti"), 1e-3);
        }
        for (String app : List.of("titanium_refining", "titanium_scrap_preparation", "titanium_scrap_remelting")) {
            var state = world(app);
            assertTrue(execute(withOrders(state, Map.of()), app, 1).industryAccounts().getFirst().producedKg().isEmpty());
            assertTrue(execute(state, app, 0).industryAccounts().getFirst().producedKg().isEmpty());
        }
        var state = world("titanium_scrap_preparation"); var orders = orders(state); var scrap = orders.get("titanium_scrap");
        orders.put("titanium_scrap", scrap.withInventory(new OreInventory(List.of(new OreLot("titanium_scrap",
                "mixed alloy", scrap.supplyKg(), OreAssay.standard("titanium_aluminide"))))));
        assertTrue(execute(withOrders(state, orders), "titanium_scrap_preparation", 1).industryAccounts().getFirst().producedKg().isEmpty());
        var alloy = execute(world("titanium_aluminide_remelting"), "titanium_aluminide_remelting", 1).industryAccounts().getFirst();
        assertFalse(alloy.producedKg().containsKey("refined_titanium"));
        assertFalse(execute(world("titanium_pigmented_polymer_remelting"), "titanium_pigmented_polymer_remelting", 1)
                .industryAccounts().getFirst().producedKg().containsKey("refined_titanium"));
        state = world("titanium_refining"); orders = orders(state); orders.remove("argon_gas");
        assertTrue(execute(withOrders(state, orders), "titanium_refining", 1).industryAccounts().getFirst().producedKg().isEmpty());
    }

    private void assertConserved(GameState state, IndustryRecipeCatalog.Recipe recipe, IndustryAccount account) {
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        for (var source : recipe.inputSources()) {
            var order = state.commercialHubs().getFirst().activeOrders().get(source.materialId());
            var assay = source.source() != ProcessInput.Source.MARKET ? OreAssay.standard(source.materialId())
                    : order.oreInventory().assay(source.materialId(), order.supplyKg());
            assay.elementsKg(source.kgPerBatch()).forEach((e, kg) -> inputs.merge(e, kg, Double::sum));
        }
        account.producedKg().forEach((id, kg) -> account.oreInventory().assay(id, kg).elementsKg(kg)
                .forEach((e, amount) -> outputs.merge(e, amount, Double::sum)));
        var elements = new HashSet<>(inputs.keySet()); elements.addAll(outputs.keySet());
        elements.forEach(e -> assertEquals(inputs.getOrDefault(e, 0.0), outputs.getOrDefault(e, 0.0),
                1e-4, recipe.applicationId() + "/" + e));
    }

    private GameState world(String app) throws Exception {
        var recipe = recipe(app); var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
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
