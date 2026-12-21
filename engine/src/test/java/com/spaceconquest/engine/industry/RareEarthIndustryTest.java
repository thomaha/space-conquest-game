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
            double batches = expectedBatches(state, app, 1);
            recipe.outputsKg().forEach((id, kg) ->
                    assertEquals(kg * batches, account.producedKg().getOrDefault(id, 0.0), 1.0, app + "/" + id));
            assertConserved(state, recipe, account);
            assertEquals(recipe.work().energyKwhPerBatch() * batches,
                    result.productionEnergyKwh().get("earth"), 1.0, app);
            assertTrue(account.operatingCashCredits() >= 0, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(catalogRecipe, generation.recipe(), app);
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(
                    Math.round(kg * FactorySizing.multiplier(10)),
                    Math.round(generation.size(10).materialsKg().get(id)), app + "/" + id));
            assertEquals(Math.round(generation.size(1).equipment().getFirst().quantityKg()
                            * FactorySizing.multiplier(10)),
                    Math.round(generation.size(10).equipment().getFirst().quantityKg()), app + "/equipment");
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
        assertEquals(88200 * expectedBatches(heavyState, "yttrium_ore_concentration", 1),
                elements(heavy, "yttrium_phosphate_concentrate").get("Y"), 1.0);
        var crackingState = world("rare_earth_acid_cracking");
        var cracked = execute(crackingState, "rare_earth_acid_cracking", 1).industryAccounts().getFirst();
        double crackingBatches = expectedBatches(crackingState, "rare_earth_acid_cracking", 1);
        assertEquals(2940 * crackingBatches, elements(cracked, "rare_earth_radioactive_sludge").get("Th"), 1.0);
        assertEquals(294 * crackingBatches, elements(cracked, "rare_earth_radioactive_sludge").get("U"), 1.0);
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

    @Test void rareEarthRefiningBlendsSeparatedRareEarthInputs() throws Exception {
        var state = world("rare_earth_refining");
        var recipe = recipe("rare_earth_refining");
        var turn = execute(state, "rare_earth_refining", 1);
        var account = turn.industryAccounts().getFirst();
        assertEquals(recipe.outputsKg().get("refined_rare_earths")
                        * expectedBatches(state, "rare_earth_refining", 1),
                account.producedKg().getOrDefault("refined_rare_earths", 0.0), 1.0, account.toString());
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
        var limitedYttrium = withOrders(state, orders);
        assertEquals(recipe("yttrium_refining").outputsKg().get("refined_yttrium")
                        * expectedBatches(limitedYttrium, "yttrium_refining", 1),
                execute(limitedYttrium, "yttrium_refining", 1).industryAccounts().getFirst()
                        .producedKg().get("refined_yttrium"), 1.0);
        state = world("ndfeb_hydrogen_recycling"); orders = orders(state); var scrap = orders.get("sorted_ndfeb_scrap");
        orders.put("sorted_ndfeb_scrap", scrap.withSupply(scrap.supplyKg() / 2));
        var recovered = execute(withOrders(state, orders), "ndfeb_hydrogen_recycling", 1).industryAccounts().getFirst();
        var limitedMagnets = withOrders(state, orders);
        recovered = execute(limitedMagnets, "ndfeb_hydrogen_recycling", 1).industryAccounts().getFirst();
        assertEquals(recipe("ndfeb_hydrogen_recycling").outputsKg().get("reclaimed_ndfeb_powder")
                        * expectedBatches(limitedMagnets, "ndfeb_hydrogen_recycling", 1),
                recovered.producedKg().get("reclaimed_ndfeb_powder"), 1.0);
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
            double batches = expectedBatches(separationState, separation, 1);
            assertEquals((heavy ? 73500 : 8400) * batches,
                    elements(separated, "y_rare_earth_oxide").get("Y"), 1.0);
            assertEquals((heavy ? 10500 : 26250) * batches,
                    elements(separated, "nd_rare_earth_oxide").get("Nd"), 1.0);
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
        if (account.refineryState().latestReceipt() != null) {
            var receipt = account.refineryState().latestReceipt();
            var inputs = new TreeMap<String, Double>(receipt.intake().elementsKg());
            var outputs = new TreeMap<String, Double>();
            account.producedKg().forEach((id, kg) -> account.oreInventory().assay(id, kg).elementsKg(kg)
                    .forEach((e, amount) -> outputs.merge(e, amount, Double::sum)));
            receipt.residue().elementsKg().forEach((e, amount) -> outputs.merge(e, amount, Double::sum));
            var elements = new HashSet<>(inputs.keySet()); elements.addAll(outputs.keySet());
            elements.forEach(e -> assertTrue(Math.abs(Math.round(inputs.getOrDefault(e, 0.0))
                            - Math.round(outputs.getOrDefault(e, 0.0))) <= 1,
                    recipe.applicationId() + "/" + e));
            return;
        }
        double batches = expectedBatches(state, recipe.applicationId(), 1);
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        for (var source : recipe.inputSources()) {
            var order = state.commercialHubs().getFirst().activeOrders().get(source.materialId());
            var assay = source.source() != ProcessInput.Source.MARKET ? OreAssay.standard(source.materialId())
                    : order.oreInventory().assay(source.materialId(), order.supplyKg());
            assay.elementsKg(source.kgPerBatch() * batches).forEach((e, kg) -> inputs.merge(e, kg, Double::sum));
        }
        account.producedKg().forEach((id, kg) -> account.oreInventory().assay(id, kg).elementsKg(kg)
                .forEach((e, amount) -> outputs.merge(e, amount, Double::sum)));
        if (account.refineryState().latestReceipt() != null) account.refineryState().latestReceipt().residue().elementsKg().forEach((e, amount) -> outputs.merge(e, amount, Double::sum)); var elements = new HashSet<>(inputs.keySet()); elements.addAll(outputs.keySet());
        elements.forEach(e -> assertTrue(Math.abs(Math.round(inputs.getOrDefault(e, 0.0))
                        - Math.round(outputs.getOrDefault(e, 0.0))) <= 1,
                recipe.applicationId() + "/" + e + " inputs=" + inputs + " outputs=" + outputs));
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
        var stocked = new HashMap<String, Double>(state.industryAccounts().getFirst().inputStockKg());
        var assays = state.industryAccounts().getFirst().inputOreInventory();
        var hub = state.commercialHubs().getFirst();
        for (var input : recipe(app).inputsKg().entrySet()) {
            var order = hub.activeOrders().get(input.getKey());
            if (order == null || order.supplyKg() <= 0) continue;
            double kg = Math.min(input.getValue(), order.supplyKg());
            stocked.merge(input.getKey(), kg, Double::sum);
            assays = assays.plus(order.oreInventory().take(input.getKey(), kg, order.supplyKg()));
        }
        var facility = state.industryAccounts().getFirst().withInputStockKg(stocked).withInputAssayInventory(assays);
        var buffered = state.withIndustryAccounts(List.of(facility));
        return new IndustryMarketProcessor().process(buffered, Map.of("factory", 1000), Map.of(), Map.of("factory", 1000),
                Map.of("factory", new ProductionWork.EnergyBudget(recipe(app).work().energyKwhPerBatch() * energyFraction, 0)));
    }

    private double expectedBatches(GameState state, String app, double energyFraction) {
        var facility = state.industrialFacilities().getFirst();
        var recipe = IndustryRecipeCatalog.forFacility(state, facility);
        double batches = Math.min(ProductionWork.quote(state, facility, 1000).batchesPerDay(), energyFraction);
        var account = state.industryAccounts().getFirst();
        var hub = state.commercialHubs().getFirst();
        for (var source : recipe.inputSources()) {
            double available;
            if (source.source() == ProcessInput.Source.MARKET) {
                var order = hub.activeOrders().get(source.materialId());
                available = account.inputStockKg().getOrDefault(source.materialId(), 0.0)
                        + Math.min(source.kgPerBatch(), order == null ? 0.0 : order.supplyKg());
            } else {
                available = state.geologicalDeposits().stream()
                        .filter(deposit -> deposit.planetId().equals(facility.planetId())
                                && deposit.materialId().equals(source.materialId()))
                        .mapToDouble(GeologicalDeposit::remainingVolumeKg).sum();
            }
            batches = Math.min(batches, available / source.kgPerBatch());
        }
        return Math.max(0.0, batches);
    }

    private IndustryRecipeCatalog.Recipe recipe(String app) { return IndustryRecipeCatalog.find(app); }
}
