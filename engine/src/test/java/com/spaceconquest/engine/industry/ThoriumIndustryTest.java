package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ThoriumIndustryTest {
    private static final List<String> APPS = List.of("thorium_ore_mining", "monazite_concentration",
            "monazite_acid_co_recovery", "monazite_alkali_co_recovery", "monazite_hydroxide_sulfation",
            "industrial_nitric_acid_synthesis", "thorium_refining", "thorium_rare_earth_sludge_recovery",
            "thorium_yttrium_sludge_recovery", "thorium_fuel_preparation");
    private static final List<String> REES = List.of("Ce", "La", "Nd", "Pr", "Dy", "Y");

    @Test void allApplicationsConserveElementsAndOwnScaledCapital() throws Exception {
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
        var bill = DevelopmentKnowledge.definition("thorium_refining").generation(1).size(1).materialsKg();
        assertEquals(120000, bill.get("organophosphorus_extractant"));
        assertEquals(300000, bill.get("hydrocarbons"));
        assertEquals(5000, recipe("thorium_refining").inputsKg().get("organophosphorus_extractant"));
    }

    @Test void bothCrackingRoutesRecoverRealRareEarthsAndRetainPhosphorus() throws Exception {
        for (String app : List.of("monazite_acid_co_recovery", "monazite_alkali_co_recovery")) {
            var state = world(app); var receipt = execute(state, app, 1).industryAccounts().getFirst();
            assertFalse(receipt.producedKg().containsKey("refined_thorium"));
            assertEquals(120000, elements(receipt, "crude_thorium_concentrate").get("Th"), 1e-3);
            if (app.equals("monazite_alkali_co_recovery")) {
                assertEquals(400000 * 31.0 / 164, elements(receipt, "trisodium_phosphate").get("P"), 1e-3);
                state = fromReceipt("monazite_hydroxide_sulfation", receipt);
                receipt = execute(state, "monazite_hydroxide_sulfation", 1).industryAccounts().getFirst();
                assertConserved(state, recipe("monazite_hydroxide_sulfation"), receipt);
            } else {
                assertEquals(168000 - 7350, elements(receipt, app + "_residue").get("P"), 1e-3);
            }
            var actual = elements(receipt, "mixed_rare_earth_sulfates");
            assertEquals(665000, REES.stream().mapToDouble(e -> actual.get(e)).sum(), 1e-3);
            state = fromReceipt("rare_earth_solvent_separation", receipt);
            var separated = execute(state, "rare_earth_solvent_separation", 1).industryAccounts().getFirst();
            assertConserved(state, recipe("rare_earth_solvent_separation"), separated);
            assertTrue(separated.producedKg().get("nd_rare_earth_oxide") > 0);
        }
        var cracked = execute(world("monazite_acid_co_recovery"), "monazite_acid_co_recovery", 1).industryAccounts().getFirst();
        var state = fromReceipt("thorium_refining", cracked);
        var oxide = execute(state, "thorium_refining", 1).industryAccounts().getFirst();
        assertConserved(state, recipe("thorium_refining"), oxide);
        assertEquals(100000, elements(oxide, "thorium_dioxide").get("Th"), 1e-3);
        assertFalse(elements(oxide, "thorium_dioxide").containsKey("U"));
        assertEquals(150, elements(oxide, "thorium_refining_residue").get("U"), 1e-3);
        state = fromReceipt("thorium_fuel_preparation", oxide);
        var fuel = execute(state, "thorium_fuel_preparation", 1).industryAccounts().getFirst();
        assertConserved(state, recipe("thorium_fuel_preparation"), fuel);
        assertEquals(100000, fuel.producedKg().get("refined_thorium"), 1e-3);
    }

    @Test void actualFeedGradePowerAndFiniteLocalMineralsBoundProduction() throws Exception {
        var state = world("monazite_acid_co_recovery"); var orders = orders(state); var feed = orders.get("monazite_concentrate");
        var mixed = new TreeMap<>(OreAssay.standard("monazite_concentrate").massPercent());
        double removed = mixed.get("Th") / 2; mixed.put("Th", removed); mixed.merge("O", removed, Double::sum);
        orders.put("monazite_concentrate", feed.withInventory(new OreInventory(List.of(new OreLot("monazite_concentrate",
                "lean", feed.supplyKg(), new OreAssay(mixed))))));
        state = withOrders(state, orders); var recovered = execute(state, "monazite_acid_co_recovery", 1).industryAccounts().getFirst();
        assertConserved(state, recipe("monazite_acid_co_recovery"), recovered);
        assertTrue(AssayProductionTestAssertions.plannedElementKg(state, recipe("monazite_acid_co_recovery"),
                recovered, "crude_thorium_concentrate", "Th") > 0);
        for (String app : List.of("monazite_acid_co_recovery", "monazite_alkali_co_recovery", "thorium_refining")) {
            var base = world(app);
            assertTrue(execute(withOrders(base, Map.of()), app, 1).industryAccounts().getFirst().producedKg().isEmpty(), app);
            assertTrue(execute(base, app, 0).industryAccounts().getFirst().producedKg().isEmpty(), app);
        }
        var cleanState = world("monazite_acid_co_recovery"); var cleanOrders = orders(cleanState);
        var cleanFeed = cleanOrders.get("monazite_concentrate");
        var cleanAssay = new TreeMap<>(OreAssay.standard("monazite_concentrate").massPercent());
        double uranium = cleanAssay.remove("U"); cleanAssay.merge("O", uranium, Double::sum);
        cleanOrders.put("monazite_concentrate", cleanFeed.withInventory(new OreInventory(List.of(new OreLot(
                "monazite_concentrate", "uranium-free", cleanFeed.supplyKg(), new OreAssay(cleanAssay))))));
        cleanState = withOrders(cleanState, cleanOrders);
        var cleanCake = execute(cleanState, "monazite_acid_co_recovery", 1).industryAccounts().getFirst();
        assertConserved(cleanState, recipe("monazite_acid_co_recovery"), cleanCake);
        assertTrue(AssayProductionTestAssertions.plannedElementKg(cleanState,
                recipe("monazite_acid_co_recovery"), cleanCake, "crude_thorium_concentrate", "Th") > 0);
        assertEquals(0, AssayProductionTestAssertions.plannedElementKg(cleanState,
                recipe("monazite_acid_co_recovery"), cleanCake, "crude_thorium_concentrate", "U"), 1e-6);
        state = world("thorium_ore_mining"); var extracted = execute(state, "thorium_ore_mining", 1);
        assertTrue(execute(state.toBuilder().geologicalDeposits(extracted.deposits()).build(), "thorium_ore_mining", 1)
                .industryAccounts().getFirst().producedKg().isEmpty());
        assertTrue(execute(state.toBuilder().geologicalDeposits(List.of()).build(), "thorium_ore_mining", 1)
                .industryAccounts().getFirst().producedKg().isEmpty());
        var geology = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build());
        assertTrue(geology.geologicalDeposits().stream().anyMatch(d -> d.planetId().equals("earth")
                && d.materialId().equals("thorium_ore") && !d.isDiscovered() && d.remainingVolumeKg() > 0));
    }

    @Test void existingRareEarthSludgeIsFiniteAndDoesNotYieldFreeThorium() throws Exception {
        var source = execute(world("rare_earth_acid_cracking"), "rare_earth_acid_cracking", 1).industryAccounts().getFirst();
        var state = fromReceipt("thorium_rare_earth_sludge_recovery", source);
        var recovered = execute(state, "thorium_rare_earth_sludge_recovery", 1).industryAccounts().getFirst();
        assertEquals(2400, elements(recovered, "crude_thorium_concentrate").get("Th"), 1e-3);
        for (String app : List.of("thorium_rare_earth_sludge_recovery", "thorium_yttrium_sludge_recovery")) {
            state = world(app); var orders = orders(state);
            String material = app.equals("thorium_rare_earth_sludge_recovery") ? "rare_earth_radioactive_sludge" : "yttrium_radioactive_sludge";
            orders.remove(material);
            assertTrue(execute(withOrders(state, orders), app, 1).industryAccounts().getFirst().producedKg().isEmpty());
            var feed = orders(state).get(material);
            orders.put(material, feed.withInventory(new OreInventory(List.of(new OreLot(material, "no-thorium",
                    feed.supplyKg(), OreAssay.standard("purified_water"))))));
            var noThorium = execute(withOrders(state, orders), app, 1).industryAccounts().getFirst();
            assertEquals(0, AssayProductionTestAssertions.plannedElementKg(withOrders(state, orders),
                    recipe(app), noThorium, "crude_thorium_concentrate", "Th"), 1e-6);
        }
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
