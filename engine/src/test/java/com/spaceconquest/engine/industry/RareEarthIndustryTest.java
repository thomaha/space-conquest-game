package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.economy.MunicipalMaterialPolicy;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.market.HubStockTarget;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RareEarthIndustryTest {
    private static final List<String> APPS = List.of("neodymium_ore_extraction", "yttrium_ore_mining",
            "rare_earth_concentration", "yttrium_ore_concentration", "rare_earth_process_water_recovery",
            "rare_earth_acid_cracking", "yttrium_phosphate_cracking", "organophosphorus_extractant_synthesis",
            "rare_earth_solvent_separation", "yttrium_solvent_separation",
            "hydrogen_fluoride_production", "calcium_chloride_preparation", "calcium_metal_electrolysis",
            "lithium_fluoride_preparation", "neodymium_fluoride_preparation", "neodymium_separation",
            "light_rare_earth_electrolysis", "cerium_electrolysis", "praseodymium_electrolysis",
            "heavy_rare_earth_fluorination", "dysprosium_fluoride_preparation", "yttrium_refining",
            "dysprosium_calcium_reduction", "rare_earth_refining", "magnet_boron_oxide_preparation",
            "magnet_boron_reduction", "ndfeb_magnet_manufacturing", "ndfeb_hydrogen_recycling", "reclaimed_ndfeb_sintering");

    @Test void separateOxidesAndMetalsConserveElementsAndScaleInstalledCapital() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var state = world(app); var facility = state.industrialFacilities().getFirst();
            var catalogRecipe = recipe(app);
            var recipe = IndustryRecipeCatalog.forFacility(state, facility); var result = execute(state, app, 1);
            var account = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) ->
                    assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), 1e-3, app + "/" + id));
            assertConserved(state, recipe, account);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-3, app);
            assertTrue(account.operatingCashCredits() >= 0, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(catalogRecipe, generation.recipe(), app);
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10),
                    generation.size(10).materialsKg().get(id), .01, app));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10),
                    generation.size(10).equipment().getFirst().quantityKg(), .01, app);
        }
        assertEquals(6, recipe("rare_earth_solvent_separation").outputsKg().keySet().stream()
                .filter(id -> id.endsWith("_rare_earth_oxide")).count());
        assertFalse(recipe("rare_earth_solvent_separation").outputsKg().containsKey("refined_rare_earths"));
        assertEquals(25000, recipe("neodymium_separation").outputsKg().get("refined_neodymium"));
        assertEquals(8000, recipe("yttrium_refining").outputsKg().get("refined_yttrium"));
        assertEquals(2000, recipe("dysprosium_calcium_reduction").outputsKg().get("refined_dysprosium"));
        assertFalse(recipe("yttrium_refining").inputsKg().containsKey("yttrium_ore"));
        var solventBill = DevelopmentKnowledge.definition("rare_earth_solvent_separation").generation(1).size(1).materialsKg();
        assertEquals(150000, solventBill.get("organophosphorus_extractant"));
        assertEquals(300000, solventBill.get("hydrocarbons"));
        assertEquals(5000, recipe("rare_earth_solvent_separation").inputsKg().get("organophosphorus_extractant"));
        assertEquals(10000, DevelopmentKnowledge.definition("neodymium_separation").generation(1)
                .size(1).materialsKg().get("neodymium_fluoride"));
        var geology = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build());
        for (String id : List.of("neodymium_ore", "yttrium_ore")) assertTrue(geology.geologicalDeposits().stream()
                .anyMatch(d -> d.planetId().equals("earth") && d.materialId().equals(id) && !d.isDiscovered() && d.remainingVolumeKg() > 0));
    }

    @Test void actualOreControlsHeavyElementsAndRadioactiveResidues() throws Exception {
        String flotation = "rare_earth_concentration";
        var state = world(flotation); var orders = orders(state); var feed = orders.get("neodymium_ore");
        var assay = DataModelLoader.loadMaterials().stream().filter(m -> m.id().equals("neodymium_ore"))
                .findFirst().orElseThrow().depositAssays().get(1);
        orders.put("neodymium_ore", feed.withInventory(new OreInventory(List.of(new OreLot("neodymium_ore", "lean", feed.supplyKg(), assay)))));
        state = withOrders(state, orders); var lean = execute(state, flotation, 1).industryAccounts().getFirst();
        assertConserved(state, recipe(flotation), lean);
        assertTrue(AssayProductionTestAssertions.plannedElementKg(state, recipe(flotation), lean,
                "rare_earth_concentrate", "Nd") > 0);
        var heavyState = world("yttrium_ore_concentration");
        var heavy = execute(heavyState, "yttrium_ore_concentration", 1).industryAccounts().getFirst();
        assertConserved(heavyState, recipe("yttrium_ore_concentration"), heavy);
        assertEquals(88200, elements(heavy, "yttrium_phosphate_concentrate").get("Y"), 1e-3);
        var cracked = execute(world("rare_earth_acid_cracking"), "rare_earth_acid_cracking", 1).industryAccounts().getFirst();
        assertEquals(2940, elements(cracked, "rare_earth_radioactive_sludge").get("Th"), 1e-3);
        assertEquals(294, elements(cracked, "rare_earth_radioactive_sludge").get("U"), 1e-3);
        var cleanState = world("rare_earth_acid_cracking"); orders = orders(cleanState); feed = orders.get("rare_earth_concentrate");
        var clean = new HashMap<>(OreAssay.standard("rare_earth_concentrate").massPercent());
        double removed = clean.remove("Th") + clean.remove("U"); clean.merge("O", removed, Double::sum);
        orders.put("rare_earth_concentrate", feed.withInventory(new OreInventory(List.of(new OreLot(
                "rare_earth_concentrate", "low-radioactivity", feed.supplyKg(), new OreAssay(clean))))));
        cleanState = withOrders(cleanState, orders); var cleanOutput = execute(cleanState, "rare_earth_acid_cracking", 1).industryAccounts().getFirst();
        assertConserved(cleanState, recipe("rare_earth_acid_cracking"), cleanOutput);
        for (String id : cleanOutput.producedKg().keySet()) {
            assertEquals(0, AssayProductionTestAssertions.plannedElementKg(cleanState,
                    recipe("rare_earth_acid_cracking"), cleanOutput, id, "Th"));
            assertEquals(0, AssayProductionTestAssertions.plannedElementKg(cleanState,
                    recipe("rare_earth_acid_cracking"), cleanOutput, id, "U"));
        }
    }

    @Test void rareEarthRefiningAdjustsYieldAndResidueToTheMinedFeedAssay() throws Exception {
        var state = world("rare_earth_refining");
        var recipe = recipe("rare_earth_refining");
        var standard = AssayProcess.plan(recipe, state.commercialHubs().getFirst());
        var orders = orders(state);
        var fluorideFeed = orders.get("rare_earth_fluorides");
        var offGrade = new OreAssay(Map.of("La", 27.0, "Ce", 27.0, "Nd", 18.0, "F", 18.0, "Fe", 10.0));
        orders.put("rare_earth_fluorides", fluorideFeed.withInventory(new OreInventory(List.of(
                new OreLot("rare_earth_fluorides", "off-grade feed", fluorideFeed.supplyKg(), offGrade)))));
        state = withOrders(state, orders);
        state = state.withIndustryAccounts(List.of(state.industryAccounts().getFirst()
                .withInputStockKg(Map.of("rare_earth_fluorides", 100_000.0))));
        var actual = AssayProcess.plan(recipe, state.commercialHubs().getFirst());
        var turn = execute(state, "rare_earth_refining", 1);
        var account = turn.industryAccounts().getFirst();
        assertEquals(80_000, standard.recipe().outputsKg().get("refined_rare_earths"), 1e-3);
        assertEquals(20_000, standard.recipe().outputsKg().get("rare_earth_refining_residue"), 1e-3);
        assertEquals(72_000, actual.recipe().outputsKg().get("refined_rare_earths"), 1e-3);
        assertEquals(28_000, actual.recipe().outputsKg().get("rare_earth_refining_residue"), 1e-3);
        assertEquals(10_000, actual.outputsPerBatch().elementsKg("rare_earth_refining_residue", 28_000).get("Fe"), 1e-3);
        assertEquals(18_000, actual.outputsPerBatch().elementsKg("rare_earth_refining_residue", 28_000).get("F"), 1e-3);
        assertEquals(Map.of("La", 37.5, "Ce", 37.5, "Nd", 25.0),
                actual.outputsPerBatch().assay("refined_rare_earths", 72_000).massPercent());
        assertEquals(50_400, account.producedKg().getOrDefault("refined_rare_earths", 0.0), 1e-3, account.toString());
        assertEquals(19_600, account.producedKg().getOrDefault("rare_earth_refining_residue", 0.0), 1e-3, account.toString());
        assertConserved(state, recipe, account);
    }

    @Test void chemistryEnergyAndFiniteCompatibleScrapBoundOutput() throws Exception {
        for (String app : List.of("rare_earth_acid_cracking", "rare_earth_solvent_separation", "neodymium_separation",
                "yttrium_refining", "dysprosium_calcium_reduction", "ndfeb_hydrogen_recycling")) {
            var state = world(app);
            var missingInputs = execute(withOrders(state, Map.of()), app, 1).industryAccounts().getFirst();
            assertTrue(missingInputs.producedKg().isEmpty(), app + " produced " + missingInputs.producedKg());
            assertTrue(execute(state, app, 0).industryAccounts().getFirst().producedKg().isEmpty(), app);
        }
        var state = world("yttrium_refining"); var orders = orders(state); var calcium = orders.get("refined_calcium");
        orders.put("refined_calcium", calcium.withSupply(calcium.supplyKg() / 4));
        assertEquals(2000, execute(withOrders(state, orders), "yttrium_refining", 1)
                .industryAccounts().getFirst().producedKg().get("refined_yttrium"), 1e-3);
        state = world("ndfeb_hydrogen_recycling"); orders = orders(state); var scrap = orders.get("sorted_ndfeb_scrap");
        orders.put("sorted_ndfeb_scrap", scrap.withSupply(scrap.supplyKg() / 2));
        var recovered = execute(withOrders(state, orders), "ndfeb_hydrogen_recycling", 1).industryAccounts().getFirst();
        assertEquals(50000, recovered.producedKg().get("reclaimed_ndfeb_powder"), 1e-3);
        assertFalse(recovered.producedKg().containsKey("refined_neodymium"));
        assertFalse(recovered.producedKg().containsKey("refined_yttrium"));
        orders.put("sorted_ndfeb_scrap", scrap.withInventory(new OreInventory(List.of(new OreLot("sorted_ndfeb_scrap",
                "wrong-alloy", scrap.supplyKg(), new OreAssay(Map.of("Fe", 100.0)))))));
        assertTrue(execute(withOrders(state, orders), "ndfeb_hydrogen_recycling", 1)
                .industryAccounts().getFirst().producedKg().isEmpty());
        var policy = MunicipalMaterialPolicy.load();
        assertEquals("sorted_ndfeb_scrap", policy.recovery().get("ndfeb_magnets").materialId());
    }

    private Map<String, Double> elements(IndustryAccount account, String id) {
        double kg = account.producedKg().getOrDefault(id, 0.0);
        return account.oreInventory().assay(id, kg).elementsKg(kg);
    }

    @Test void bothPhosphateStreamsCarryActualLotsThroughIndividualOxideSeparation() throws Exception {
        for (boolean heavy : List.of(false, true)) {
            String flotation = heavy ? "yttrium_ore_concentration" : "rare_earth_concentration";
            String cracking = heavy ? "yttrium_phosphate_cracking" : "rare_earth_acid_cracking";
            String separation = heavy ? "yttrium_solvent_separation" : "rare_earth_solvent_separation";
            var concentrated = execute(world(flotation), flotation, 1).industryAccounts().getFirst();
            var leachState = fromReceipt(cracking, concentrated);
            var leached = execute(leachState, cracking, 1).industryAccounts().getFirst();
            assertConserved(leachState, recipe(cracking), leached);
            var separationState = fromReceipt(separation, leached);
            var separated = execute(separationState, separation, 1).industryAccounts().getFirst();
            assertConserved(separationState, recipe(separation), separated);
            assertEquals(heavy ? 73500 : 8400, elements(separated, "y_rare_earth_oxide").get("Y"), 1e-3);
            assertEquals(heavy ? 10500 : 26250, elements(separated, "nd_rare_earth_oxide").get("Nd"), 1e-3);
            for (String id : separated.producedKg().keySet()) {
                assertEquals(0, elements(separated, id).getOrDefault("Th", 0.0));
                assertEquals(0, elements(separated, id).getOrDefault("U", 0.0));
            }
        }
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
        var stockTargets = new HashMap<String, HubStockTarget>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0,
                app.equals("rare_earth_refining") && id.equals("rare_earth_fluorides") ? 50 : 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg,
                        app.equals("rare_earth_refining") && id.equals("refined_rare_earths") ? 250 : 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        app.equals("rare_earth_refining") && id.equals("refined_rare_earths")
                                ? 250 : old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        recipe.outputsKg().forEach((id, kg) -> {
            orders.putIfAbsent(id, new MarketOrder(id, 0, 0, MarketProcessor.basePricePerKg(id), 0));
            stockTargets.put(id, new HubStockTarget(0, kg * 30));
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
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .industrialFacilities(List.of(facility)).geologicalDeposits(deposits)
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e14,
                        recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 10, orders, stockTargets)))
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
