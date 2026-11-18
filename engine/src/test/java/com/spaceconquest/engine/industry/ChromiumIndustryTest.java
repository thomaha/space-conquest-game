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

class ChromiumIndustryTest {
    private static final List<String> CHANGED = List.of("chromite_ore_mining", "chromite_beneficiation",
            "chromate_roasting_leaching", "chromate_acidification", "chromium_oxide_preparation",
            "chromium_refining", "chromium_metal_finishing", "chromium_scrap_remelting", "alloy_inconel", "inconel_remelting");
    private static final List<String> SHARED = List.of("ferrochromium_smelting", "stainless_steel_remelting", "austenitic_stainless_remelting");

    @Test void oxideAndPureMetalRoutesConserveElementsAndOwnScaledCapital() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : CHANGED) {
            var state = world(app); var recipe = recipe(app); var result = execute(state, app, 1);
            var account = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg,
                    account.producedKg().getOrDefault(id, 0.0), 1e-3, app + "/" + id));
            assertConserved(state, recipe, result);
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
        assertFalse(recipe("chromium_refining").inputsKg().containsKey("chromium_ore"));
        assertFalse(recipe("chromium_refining").outputsKg().containsKey("refined_iron"));
        assertEquals(105000 * 152.0 / 104, recipe("chromium_refining").inputsKg().get("chromium_oxide"));
        assertEquals(55000, recipe("chromium_refining").inputsKg().get("refined_aluminum"));
        assertEquals(105000 * 102.0 / 104, recipe("chromium_refining").outputsKg().get("chromium_alumina_slag"));
        assertEquals(100000, recipe("chromium_metal_finishing").outputsKg().get("refined_chromium"));
        assertEquals(5000, recipe("chromium_metal_finishing").outputsKg().get("chromium_scrap"));
        var policy = MunicipalMaterialPolicy.load();
        assertEquals("inconel_scrap", policy.recovery().get("inconel_alloy").materialId());
        var geology = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build());
        assertTrue(geology.geologicalDeposits().stream().anyMatch(d -> d.planetId().equals("earth")
                && d.materialId().equals("bulk_chromite_ore") && !d.isDiscovered() && d.remainingVolumeKg() > 0));
    }

    @Test void ferrochromeAndStainlessRetainAlloyIdentityAndActualChromiumUnits() throws Exception {
        for (String app : SHARED) {
            var state = world(app); var recipe = recipe(app); var result = execute(state, app, 1);
            var account = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), 1e-3, app));
            assertConserved(state, recipe, result);
            assertFalse(account.producedKg().containsKey("refined_chromium"));
        }
        assertEquals(65000, recipe("ferrochromium_smelting").outputsKg().get("ferrochromium") * .65);
        assertEquals(99000, OreAssay.standard("austenitic_stainless_scrap").elementsKg(550000).get("Cr"), 1e-6);
        double scrapNeeded = 100000 / (.18 * recipe("austenitic_stainless_remelting").outputsKg().get("austenitic_stainless_steel")
                / recipe("austenitic_stainless_remelting").inputsKg().get("austenitic_stainless_scrap"));
        assertEquals(566893.4240362812, scrapNeeded, 1e-6);
    }

    @Test void varyingOreAndScarceReagentsCannotCreateChromiumOrFreeRecovery() throws Exception {
        var bulkOre = DataModelLoader.loadMaterials().stream().filter(material -> material.id().equals("bulk_chromite_ore"))
                .findFirst().orElseThrow();
        var beneficiation = recipe("chromite_beneficiation");
        double chromiumRecovery = beneficiation.outputsKg().get("chromium_ore") * OreAssay.standard("chromium_ore").fraction("Cr")
                / (beneficiation.inputsKg().get("bulk_chromite_ore") * OreAssay.standard("bulk_chromite_ore").fraction("Cr"));
        for (var assay : bulkOre.depositAssays()) {
            var miningState = world("chromite_ore_mining");
            var deposit = miningState.geologicalDeposits().getFirst();
            miningState = miningState.withGeologicalDeposits(List.of(new GeologicalDeposit(deposit.id(), deposit.planetId(),
                    deposit.materialId(), deposit.initialVolumeKg(), deposit.remainingVolumeKg(), deposit.concentrationModifier(),
                    deposit.isDiscovered(), deposit.ownerEntityId(), assay)));
            var miningFacility = miningState.industrialFacilities().getFirst();
            var mineQuote = ProductionWork.quote(miningState, miningFacility, miningFacility.allocatedWorkers());
            assertTrue(mineQuote.batchesPerDay() > 0, mineQuote.blocker());
            var mined = execute(miningState, "chromite_ore_mining", 1);
            var minedAccount = mined.industryAccounts().getFirst();
            double minedKg = minedAccount.producedKg().getOrDefault("bulk_chromite_ore", 0.0);
            assertEquals(500000, minedKg, 1e-3);
            var depositAssay = miningState.geologicalDeposits().getFirst().assay();
            var minedAssay = depositAssay == null ? OreAssay.standard("bulk_chromite_ore") : depositAssay;
            assertTrue(assay.sameElementalComposition(minedAssay), "expected=" + assay + " actual=" + minedAssay
                    + " stock=" + minedAccount.unsoldStockKg());
            assertEquals(0, mined.deposits().getFirst().remainingVolumeKg(), 1e-6);

            var state = world("chromite_beneficiation"); var orders = orders(state); var ore = orders.get("bulk_chromite_ore");
            orders.put("bulk_chromite_ore", ore.withInventory(new OreInventory(List.of(new OreLot("bulk_chromite_ore",
                    "mined-chromite-sample", ore.supplyKg(), minedAssay)))));
            state = withOrders(state, orders); var result = execute(state, "chromite_beneficiation", 1);
            var account = result.industryAccounts().getFirst();
            assertConserved(state, beneficiation, result);
            double kg = account.producedKg().get("chromium_ore");
            var concentrateOrder = result.hubs().getFirst().activeOrders().get("chromium_ore");
            var concentrate = concentrateOrder.oreInventory().assay("chromium_ore", kg);
            assertEquals(beneficiation.inputsKg().get("bulk_chromite_ore") * assay.fraction("Cr") * chromiumRecovery,
                    concentrate.elementsKg(kg).get("Cr"), 1e-3);
            var roast = world("chromate_roasting_leaching"); var roastOrders = orders(roast); var stock = roastOrders.get("chromium_ore");
            roastOrders.put("chromium_ore", stock.withInventory(new OreInventory(List.of(new OreLot("chromium_ore",
                    "actual concentrate", stock.supplyKg(), concentrate)))));
            roast = withOrders(roast, roastOrders); var roasted = execute(roast, "chromate_roasting_leaching", 1);
            assertConserved(roast, recipe("chromate_roasting_leaching"), roasted);
        }
        for (String app : List.of("chromium_refining", "chromium_scrap_remelting", "inconel_remelting")) {
            var state = world(app);
            assertTrue(execute(withOrders(state, Map.of()), app, 1).industryAccounts().getFirst().producedKg().isEmpty());
            assertTrue(execute(state, app, 0).industryAccounts().getFirst().producedKg().isEmpty());
        }
        var state = world("chromium_refining"); var orders = orders(state); var aluminum = orders.get("refined_aluminum");
        orders.put("refined_aluminum", aluminum.withSupply(aluminum.supplyKg() * .25));
        assertEquals(26250, execute(withOrders(state, orders), "chromium_refining", 1)
                .industryAccounts().getFirst().producedKg().get("crude_chromium"), 1e-3);
        state = world("chromium_scrap_remelting"); orders = orders(state); var scrap = orders.get("chromium_scrap");
        orders.put("chromium_scrap", scrap.withInventory(new OreInventory(List.of(new OreLot("chromium_scrap", "alloy",
                scrap.supplyKg(), OreAssay.standard("stainless_steel_scrap"))))));
        assertTrue(execute(withOrders(state, orders), "chromium_scrap_remelting", 1).industryAccounts().getFirst().producedKg().isEmpty());
    }

    private void assertConserved(GameState state, IndustryRecipeCatalog.Recipe recipe,
            IndustryMarketProcessor.TurnResult result) {
        var account = result.industryAccounts().getFirst();
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        for (var source : recipe.inputSources()) {
            var order = state.commercialHubs().getFirst().activeOrders().get(source.materialId());
            var assay = source.source() != ProcessInput.Source.MARKET ? OreAssay.standard(source.materialId())
                    : order.oreInventory().assay(source.materialId(), order.supplyKg());
            assay.elementsKg(source.kgPerBatch()).forEach((e, kg) -> inputs.merge(e, kg, Double::sum));
        }
        var beforeHub = state.commercialHubs().getFirst();
        var afterHub = result.hubs().stream().filter(h -> h.id().equals(beforeHub.id())).findFirst().orElse(beforeHub);
        account.producedKg().forEach((id, kg) -> {
            double localKg = account.unsoldStockKg().getOrDefault(id, 0.0);
            account.oreInventory().elementsKg(id, localKg).forEach((e, amount) -> outputs.merge(e, amount, Double::sum));
            var before = beforeHub.activeOrders().get(id);
            var after = afterHub.activeOrders().get(id);
            double beforeKg = before == null ? 0 : before.supplyKg();
            double afterKg = after == null ? 0 : after.supplyKg();
            var newElements = after == null ? Map.<String, Double>of() : after.oreInventory().elementsKg(id, afterKg);
            var oldElements = before == null ? Map.<String, Double>of() : before.oreInventory().elementsKg(id, beforeKg);
            var allElements = new HashSet<>(newElements.keySet()); allElements.addAll(oldElements.keySet());
            allElements.forEach(e -> outputs.merge(e,
                    newElements.getOrDefault(e, 0.0) - oldElements.getOrDefault(e, 0.0), Double::sum));
        });
        if (account.refineryState().latestReceipt() != null) account.refineryState().latestReceipt().residue().elementsKg().forEach((e, amount) -> outputs.merge(e, amount, Double::sum)); var elements = new HashSet<>(inputs.keySet()); elements.addAll(outputs.keySet());
        elements.forEach(e -> assertEquals(inputs.getOrDefault(e, 0.0), outputs.getOrDefault(e, 0.0),
                1e-4, recipe.applicationId() + "/" + e + " inventory=" + account.oreInventory().lots()
                        + " stock=" + account.unsoldStockKg()));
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
        double hubCapacity = recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum()
                + recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .industrialFacilities(List.of(facility)).geologicalDeposits(deposits)
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e14,
                        hubCapacity, 10, orders)))
                .developmentKnowledge(DevelopmentKnowledge.empty().learn("owner", app, 1))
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
