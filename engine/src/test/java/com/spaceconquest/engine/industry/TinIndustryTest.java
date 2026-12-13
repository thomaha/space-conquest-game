package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.market.OrePricing;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TinIndustryTest {
    private static final List<String> APPS = List.of("tin_ore_extraction", "tin_ore_concentration",
            "tin_concentrate_smelting", "tin_refining", "tin_copper_solder_manufacturing", "tinplate_manufacturing",
            "tin_scrap_remelting", "tin_copper_solder_remelting", "tin_solder_refining", "tinplate_stripping",
            "consumer_goods_mfg", "luxury_goods_mfg");

    @Test void tinRoutesConserveActualOreCoatingsAndSolderWithFinitePaidRecovery() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var state = world(app); var recipe = recipe(app); var result = execute(state, app);
            var account = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), 1e-3, app + "/" + id));
            // These aggregate goods use illustrative compositions rather than complete elemental bills.
            if (!app.equals("consumer_goods_mfg") && !app.equals("luxury_goods_mfg"))
                assertConserved(state, IndustryRecipeCatalog.forFacility(state, state.industrialFacilities().getFirst()), account);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-3, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1); assertEquals(recipe, generation.recipe(), app);
            assertEquals(recipe.workersPerBatch(), recipe.work().equipment().referenceOperators(), app);
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10), generation.size(10).materialsKg().get(id), .01));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10), generation.size(10).equipment().getFirst().quantityKg(), .01);
            if (recipe.extractsDeposit()) assertEquals(0, result.deposits().getFirst().remainingVolumeKg(), 1e-6);
        }
        assertEquals(5000, OreAssay.standard("tinplate_scrap").elementsKg(1000000).get("Sn"), 1e-6);
        assertEquals(20000, DevelopmentKnowledge.definition("tinplate_manufacturing").generation(1).size(1).materialsKg().get("refined_tin"));
        assertEquals(10000, DevelopmentKnowledge.definition("tinplate_manufacturing").generation(1).size(1).materialsKg().get("caustic_soda"));
        assertEquals(.993, OreAssay.standard("consumer_goods").elementsKg(1000).get("Sn"), 1e-6);
        assertEquals(2.4825, OreAssay.standard("luxury_goods").elementsKg(800).get("Sn"), 1e-6);
        verifyAssaysAndShortages();
        var opening = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        for (String app : APPS.subList(0, 6)) {
            var facility = opening.industrialFacilities().stream().filter(f -> f.id().startsWith("opening:terran_confederation:") && f.applicationId().equals(app)).findFirst().orElseThrow();
            assertTrue(DevelopedFactory.canOperate(opening, facility), app);
            var hub = opening.commercialHubs().stream().filter(h -> h.entityId().equals(facility.planetId())).findFirst().orElseThrow();
            recipe(app).inputsKg().keySet().forEach(id -> assertTrue(hub.activeOrders().get(id).supplyKg() > 0, app + "/" + id));
        }
    }

    private void verifyAssaysAndShortages() throws Exception {
        double leanPrice = 0;
        for (double grade : List.of(.2, 2.4)) {
            var state = world("tin_ore_concentration"); var orders = orders(state); var order = orders.get("tin_ore");
            var fractions = new TreeMap<>(OreAssay.standard("tin_ore").massPercent());
            fractions.put("Sn", grade); fractions.put("O", fractions.get("O") + 1.2 - grade); var assay = new OreAssay(fractions);
            orders.put("tin_ore", order.withInventory(new OreInventory(List.of(new OreLot("tin_ore", "assayed", order.supplyKg(), assay)))));
            state = withOrders(state, orders); var account = execute(state, "tin_ore_concentration").industryAccounts().getFirst();
            double concentrate = account.producedKg().get("tin_concentrate"); var actual = account.oreInventory().assay("tin_concentrate", concentrate);
            assertTrue(AssayProductionTestAssertions.plannedElementKg(state,
                    IndustryRecipeCatalog.forFacility(state, state.industrialFacilities().getFirst()), account,
                    "tin_concentrate", "Sn") > 0);
            assertConserved(state, IndustryRecipeCatalog.forFacility(state, state.industrialFacilities().getFirst()), account);
            double value = OrePricing.gradeFactor("tin_ore", assay, null);
            if (grade == .2) { leanPrice = value; assertTrue(OrePricing.value("tin_ore", assay, null) > 0); } else assertTrue(value > leanPrice);
            var smelting = world("tin_concentrate_smelting"); var smeltOrders = orders(smelting); var feed = smeltOrders.get("tin_concentrate");
            smeltOrders.put("tin_concentrate", feed.withInventory(new OreInventory(List.of(new OreLot("tin_concentrate", "assayed", feed.supplyKg(), actual)))));
            smelting = withOrders(smelting, smeltOrders); var smelted = execute(smelting, "tin_concentrate_smelting").industryAccounts().getFirst();
            assertTrue(smelted.producedKg().get("crude_tin") > 0);
            assertConserved(smelting, IndustryRecipeCatalog.forFacility(smelting, smelting.industrialFacilities().getFirst()), smelted);
        }
        var state = world("tinplate_stripping"); var orders = orders(state); var caustic = orders.get("caustic_soda");
        orders.put("caustic_soda", caustic.withSupply(caustic.supplyKg() * .25));
        var result = execute(withOrders(state, orders), "tinplate_stripping");
        assertEquals(1187.5, result.industryAccounts().getFirst().producedKg().get("refined_tin"), 1e-3);
        assertEquals(20000, result.productionEnergyKwh().get("earth"), 1e-3);
        for (String app : APPS.subList(6, 10)) {
            state = world(app); orders = orders(state); orders.clear();
            assertTrue(execute(withOrders(state, orders), app).industryAccounts().getFirst().producedKg().isEmpty());
        }
        state = world("tin_refining"); orders = orders(state); orders.remove("crude_tin");
        orders.put("tin_ore", new MarketOrder("tin_ore", 10000000, 0, 1, 0));
        assertTrue(execute(withOrders(state, orders), "tin_refining").industryAccounts().getFirst().producedKg().isEmpty());
        for (String app : APPS.subList(10, 12)) {
            state = world(app); orders = orders(state); orders.remove("tin_copper_solder");
            assertTrue(execute(withOrders(state, orders), app).industryAccounts().getFirst().producedKg().isEmpty());
        }
        var alloy = execute(world("tin_copper_solder_remelting"), "tin_copper_solder_remelting").industryAccounts().getFirst();
        assertEquals(97314, alloy.producedKg().get("tin_copper_solder") * OreAssay.standard("tin_copper_solder").fraction("Sn"), 1e-6);
        assertFalse(alloy.producedKg().containsKey("refined_tin"));
        state = world("tin_solder_refining"); orders = orders(state); orders.clear();
        orders.put("consumer_goods", new MarketOrder("consumer_goods", 103000, 0, 1, 0));
        assertTrue(execute(withOrders(state, orders), "tin_solder_refining").industryAccounts().getFirst().producedKg().isEmpty());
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
        account.producedKg().forEach((id, kg) -> account.oreInventory().assay(id, kg).elementsKg(kg).forEach((element, amount) -> outputs.merge(element, amount, Double::sum)));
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
        var known = new ArrayList<>(APPS); known.addAll(List.of("electricity", "industrial_production",
                "ferrochromium_smelting", "ferromanganese_smelting", "surface_water_treatment"));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", app, "owner", IndustrialFacility.PUBLIC_STATE,
                1, 1000, recipe.work().equipment().operatorProfession(), false, 0));
        var fullService = new com.spaceconquest.engine.economy.ServiceSectorAccount(
                "earth", 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 0, 0, 0);
        var deposits = recipe.inputSources().stream().filter(i -> i.source() == ProcessInput.Source.DEPOSIT)
                .map(i -> new GeologicalDeposit(i.materialId(), "earth", i.materialId(), i.kgPerBatch(), i.kgPerBatch(), 1, true, "owner")).toList();
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner)).industrialFacilities(List.of(facility))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e14, recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 10, orders)))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e12))).geologicalDeposits(deposits)
                .businessLedger(com.spaceconquest.engine.economy.BusinessLedger.empty().withServiceSectorAccount("earth", fullService))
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
