package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.economy.MunicipalMaterialPolicy;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PreciousMetalsIndustryTest {
    private static final List<String> APPS = List.of("sodium_cyanide_manufacturing", "activated_carbon_preparation",
            "precious_capture_carbon_regeneration", "gold_mining", "gold_primary_recovery", "gold_refining",
            "silver_ore_mining", "silver_base_metal_co_recovery", "silver_parkes_recovery", "silver_refining",
            "platinum_ore_mining", "pgm_concentration", "pgm_smelting", "zero_g_platinum", "precious_process_water_recovery",
            "precious_contact_manufacturing", "precious_contact_recycling", "pgm_catalyst_manufacturing", "pgm_catalyst_recycling",
            "copper_anode_slime_nickel_arsenic_recovery");

    @Test void vulcanUsesPlatinumGroupOreAsItsIridiumSource() throws Exception {
        var geology = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build());

        assertTrue(geology.geologicalDeposits().stream().anyMatch(deposit -> deposit.planetId().equals("vulcan")
                && deposit.materialId().equals("platinum_ore") && deposit.remainingVolumeKg() > 0));
        assertFalse(geology.geologicalDeposits().stream().anyMatch(deposit -> deposit.materialId().equals("iridium")));
    }

    @Test void ownedBillsConserveElementsAndScaleCapitalAcrossEveryStage() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var state = world(app); var recipe = recipe(app); var result = execute(state, app, 1);
            var account = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), .001, app + "/" + id));
            assertConserved(state, recipe, account);
            String body = app.equals("zero_g_platinum") ? "assay-orbital" : "earth";
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get(body), .001, app);
            assertTrue(account.operatingCashCredits() >= 0, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(recipe, generation.recipe(), app);
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10),
                    generation.size(10).materialsKg().get(id), .01, app));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10),
                    generation.size(10).equipment().getFirst().quantityKg(), .01, app);
        }
        assertEquals(.000003, OreAssay.standard("gold_ore").fraction("Au"), 1e-12);
        assertEquals(.0001, OreAssay.standard("silver_ore").fraction("Ag"), 1e-12);
        assertEquals(.000003, OreAssay.standard("platinum_ore").fraction("Pt"), 1e-12);
        assertEquals(600000, DevelopmentKnowledge.definition("gold_primary_recovery").generation(1).size(1)
                .materialsKg().get("activated_carbon"));
        assertEquals(150000, DevelopmentKnowledge.definition("silver_parkes_recovery").generation(1).size(1)
                .materialsKg().get("refined_zinc"));
    }

    @Test void physicalPrimaryReceiptsFlowToGoldSilverAndMultiplePgms() throws Exception {
        var receipt = execute(world("gold_mining"), "gold_mining", 1).industryAccounts().getFirst();
        for (String app : List.of("gold_primary_recovery", "gold_refining")) {
            var state = fromReceipt(app, receipt); receipt = execute(state, app, 1).industryAccounts().getFirst();
            assertConserved(state, recipe(app), receipt);
        }
        assertEquals(2000, receipt.producedKg().get("gold"), .001);
        assertEquals(360, receipt.producedKg().get("silver"), .001);
        receipt = execute(world("silver_base_metal_co_recovery"), "silver_base_metal_co_recovery", 1).industryAccounts().getFirst();
        assertEquals(30000000, receipt.producedKg().get("refined_zinc"), .001);
        assertEquals(5000000, receipt.producedKg().get("refined_copper"), .001);
        for (String app : List.of("silver_parkes_recovery", "silver_refining")) {
            var state = fromReceipt(app, receipt); receipt = execute(state, app, 1).industryAccounts().getFirst();
            assertConserved(state, recipe(app), receipt);
        }
        assertEquals(100000, receipt.producedKg().get("silver"), .001);
        receipt = execute(world("pgm_concentration"), "pgm_concentration", 1).industryAccounts().getFirst();
        for (String app : List.of("pgm_smelting", "zero_g_platinum")) {
            var state = fromReceipt(app, receipt); receipt = execute(state, app, 1).industryAccounts().getFirst();
            assertConserved(state, recipe(app), receipt);
        }
        assertEquals(100000, receipt.producedKg().get("refined_platinum"), .001);
        assertEquals(65000, receipt.producedKg().get("palladium"), .001);
        assertEquals(13000, receipt.producedKg().get("refined_rhodium"), .001);
    }

    @Test void copperAnodeSlimeKeepsFeedPgmAssayThroughRecovery() throws Exception {
        var feed = richAnodeSlimeInventory();
        var decopperTurn = runAnodeSlimeDecopperization(feed);
        assertDecopperizationStreams(feed, decopperTurn);
        var separationTurn = assertLeachValuesSeparation(decopperTurn);
        assertPgmRecovery(decopperTurn);
        assertTelluriumDioxideRecovery(separationTurn);
        assertNickelArsenicRecovery(separationTurn);
    }

    private OreInventory richAnodeSlimeInventory() {
        String feedId = "copper_anode_slime_pgm_bearing";
        var assay = new TreeMap<>(OreAssay.standard(feedId).massPercent());
        assay.put("Pt", assay.get("Pt") * 2);
        assay.put("Pd", assay.get("Pd") * 2);
        assay.put("Te", assay.get("Te") * 2);
        assay.put("As", assay.get("As") * 2);
        assay.merge("O", -5.007, Double::sum);
        return new OreInventory(List.of(new OreLot(feedId, "rich-anode-slime", 100000, new OreAssay(assay))));
    }

    private IndustryMarketProcessor.TurnResult runAnodeSlimeDecopperization(OreInventory feed) throws Exception {
        var state = world("copper_anode_slime_decopperization");
        var available = orders(state);
        available.put("copper_anode_slime_pgm_bearing", available.get("copper_anode_slime_pgm_bearing").withInventory(feed));
        state = withOrders(state, available);
        var facility = state.industrialFacilities().getFirst();
        assertTrue(DevelopedFactory.canOperate(state, facility), "Factory is not operable");
        var work = ProductionWork.quote(state, facility, 1000);
        assertTrue(work.batchesPerDay() > 0, "No work: " + work.blocker());
        return execute(state, "copper_anode_slime_decopperization", 1);
    }

    private void assertDecopperizationStreams(OreInventory feed, IndustryMarketProcessor.TurnResult turn) {
        String feedId = "copper_anode_slime_pgm_bearing";
        String decopperedId = "copper_anode_slime_decopperized";
        String leachId = "copper_anode_slime_leach_values";
        var sourceHub = new CommercialHub("slime-feed", "earth", 0, 1e14, 1e14, 10,
                Map.of(feedId, new MarketOrder(feedId, 100000, 0, 1, 0, feed)));
        var plan = AssayProcess.plan(recipe("copper_anode_slime_decopperization"), sourceHub);
        double decopperedMass = plan.outputsPerBatch().massKg(decopperedId);
        assertEquals(2, plan.outputsPerBatch().elementsKg(decopperedId, decopperedMass).get("Pt"), 1e-9);
        assertEquals(12, plan.outputsPerBatch().elementsKg(decopperedId, decopperedMass).get("Pd"), 1e-9);
        var account = turn.industryAccounts().getFirst();
        assertTrue(account.producedKg().containsKey(decopperedId), "No decopperization output");
        double batches = account.producedKg().get(decopperedId) / plan.recipe().outputsKg().get(decopperedId);
        assertDeliveredElements(turn, decopperedId, Map.of("Pt", 2.0, "Pd", 12.0), batches);
        double leachMass = plan.outputsPerBatch().massKg(leachId);
        double tellurium = plan.outputsPerBatch().elementsKg(leachId, leachMass).get("Te");
        assertDeliveredElements(turn, leachId, Map.of("Te", tellurium), batches);
    }

    private IndustryMarketProcessor.TurnResult assertLeachValuesSeparation(IndustryMarketProcessor.TurnResult decopperTurn)
            throws Exception {
        String feedId = "copper_anode_slime_leach_values";
        var state = world("copper_anode_slime_leach_values_separation");
        var available = orders(state);
        available.put(feedId, decopperTurn.hubs().getFirst().activeOrders().get(feedId));
        state = withOrders(state, available);
        var plan = AssayProcess.plan(recipe("copper_anode_slime_leach_values_separation"), state.commercialHubs().getFirst());
        var turn = execute(state, "copper_anode_slime_leach_values_separation", 1);
        var account = turn.industryAccounts().getFirst();
        assertTrue(account.producedKg().containsKey("refined_copper"), "No leach-values separation output");
        double batches = account.producedKg().get("refined_copper") / plan.recipe().outputsKg().get("refined_copper");
        for (String id : List.of("refined_copper", "copper_telluride", "copper_anode_slime_nickel_arsenic_values")) {
            double mass = plan.outputsPerBatch().massKg(id);
            var expected = plan.outputsPerBatch().elementsKg(id, mass);
            assertDeliveredElements(turn, id, expected, batches);
        }
        return turn;
    }

    private void assertTelluriumDioxideRecovery(IndustryMarketProcessor.TurnResult separationTurn) throws Exception {
        String feedId = "copper_telluride";
        var state = world("copper_telluride_oxidative_leaching");
        var available = orders(state);
        available.put(feedId, separationTurn.hubs().getFirst().activeOrders().get(feedId));
        state = withOrders(state, available);
        var plan = AssayProcess.plan(recipe("copper_telluride_oxidative_leaching"), state.commercialHubs().getFirst());
        var turn = execute(state, "copper_telluride_oxidative_leaching", 1);
        var account = turn.industryAccounts().getFirst();
        assertTrue(account.producedKg().containsKey("copper_oxide"), "No tellurium oxidative-leaching output");
        double batches = account.producedKg().get("copper_oxide") / plan.recipe().outputsKg().get("copper_oxide");
        for (String id : List.of("copper_oxide", "tellurium_dioxide", "copper_anode_slime_tellurium_refining_residue")) {
            double mass = plan.outputsPerBatch().massKg(id);
            assertDeliveredElements(turn, id, plan.outputsPerBatch().elementsKg(id, mass), batches);
        }
    }

    private void assertNickelArsenicRecovery(IndustryMarketProcessor.TurnResult separationTurn) throws Exception {
        String feedId = "copper_anode_slime_nickel_arsenic_values";
        var state = world("copper_anode_slime_nickel_arsenic_recovery");
        var available = orders(state);
        available.put(feedId, separationTurn.hubs().getFirst().activeOrders().get(feedId));
        state = withOrders(state, available);
        var plan = AssayProcess.plan(recipe("copper_anode_slime_nickel_arsenic_recovery"), state.commercialHubs().getFirst());
        var turn = execute(state, "copper_anode_slime_nickel_arsenic_recovery", 1);
        var account = turn.industryAccounts().getFirst();
        assertTrue(account.producedKg().containsKey("nickel"), "No nickel-and-arsenic recovery output");
        double batches = account.producedKg().get("nickel") / plan.recipe().outputsKg().get("nickel");
        for (String id : List.of("nickel", "scorodite", "nickel_arsenic_recovery_residue")) {
            double mass = plan.outputsPerBatch().massKg(id);
            assertDeliveredElements(turn, id, plan.outputsPerBatch().elementsKg(id, mass), batches);
        }
    }

    private void assertPgmRecovery(IndustryMarketProcessor.TurnResult decopperTurn) throws Exception {
        String feedId = "copper_anode_slime_pgm_bearing";
        String residueId = "copper_anode_slime_decopperized";
        var stock = decopperTurn.hubs().getFirst().activeOrders().get(residueId);
        var hub = new CommercialHub("recovery-plan", "earth", 0, 1e14, 1e14, 10, Map.of(residueId, stock));
        var plan = AssayProcess.plan(recipe("copper_anode_slime_recovery"), hub);
        var baselineDecopper = new CommercialHub("standard-decopper", "earth", 0, 1e14, 1e14, 10,
                Map.of(feedId, new MarketOrder(feedId, 100000, 0, 1, 0)));
        var baselineResidue = AssayProcess.plan(recipe("copper_anode_slime_decopperization"), baselineDecopper)
                .outputsPerBatch().take(residueId, 73869, 73869);
        var baselineHub = new CommercialHub("standard-recovery", "earth", 0, 1e14, 1e14, 10,
                Map.of(residueId, new MarketOrder(residueId, baselineResidue.massKg(residueId), 0, 1, 0, baselineResidue)));
        var baseline = AssayProcess.plan(recipe("copper_anode_slime_recovery"), baselineHub);
        assertRecoveredPgmLevels(plan, baseline);
        assertRecoveryMarketHandoff(stock, plan);
    }

    private void assertRecoveredPgmLevels(AssayProcess.Plan plan, AssayProcess.Plan baseline) {
        var output = plan.outputsPerBatch();
        var normal = baseline.outputsPerBatch();
        double platinum = output.elementsKg("refined_platinum", output.massKg("refined_platinum")).get("Pt");
        double palladium = output.elementsKg("palladium", output.massKg("palladium")).get("Pd");
        double standardPt = normal.elementsKg("refined_platinum", normal.massKg("refined_platinum")).get("Pt");
        double standardPd = normal.elementsKg("palladium", normal.massKg("palladium")).get("Pd");
        assertTrue(platinum > standardPt * 1.9);
        assertTrue(palladium > standardPd * 1.9);
    }

    private void assertRecoveryMarketHandoff(MarketOrder feed, AssayProcess.Plan plan) throws Exception {
        String id = "copper_anode_slime_decopperized";
        var state = world("copper_anode_slime_recovery");
        var available = orders(state);
        available.put(id, feed);
        state = withOrders(state, available);
        var turn = execute(state, "copper_anode_slime_recovery", 1);
        var account = turn.industryAccounts().getFirst();
        assertTrue(account.producedKg().containsKey("refined_platinum"), "No anode-slime recovery output");
        double batches = account.producedKg().get("refined_platinum") / plan.recipe().outputsKg().get("refined_platinum");
        for (var entry : Map.of("refined_platinum", "Pt", "palladium", "Pd",
                "copper_anode_slime_recovery_residue", "Pt").entrySet()) {
            var stock = turn.hubs().getFirst().activeOrders().get(entry.getKey());
            double expected = plan.outputsPerBatch().elementsKg(entry.getKey(), plan.outputsPerBatch().massKg(entry.getKey()))
                    .get(entry.getValue()) * batches;
            assertEquals(expected, stock.oreInventory().elementsKg(entry.getKey(), stock.supplyKg()).get(entry.getValue()), 1e-8);
        }
        var residue = turn.hubs().getFirst().activeOrders().get("copper_anode_slime_recovery_residue");
        double expectedPd = plan.outputsPerBatch().elementsKg("copper_anode_slime_recovery_residue",
                plan.outputsPerBatch().massKg("copper_anode_slime_recovery_residue")).get("Pd") * batches;
        assertEquals(expectedPd, residue.oreInventory().elementsKg("copper_anode_slime_recovery_residue", residue.supplyKg()).get("Pd"), 1e-8);
    }

    private void assertDeliveredElements(IndustryMarketProcessor.TurnResult turn, String material,
                                         Map<String, Double> expectedPerBatch, double batches) {
        var stock = turn.hubs().getFirst().activeOrders().get(material);
        var delivered = stock.oreInventory().elementsKg(material, stock.supplyKg());
        expectedPerBatch.forEach((element, kg) -> assertEquals(kg * batches, delivered.getOrDefault(element, 0.0), 1e-7,
                material + "/" + element));
    }

    @Test void actualGradesFiniteLocalDepositsAndPaidInputsBoundRecovery() throws Exception {
        var state = world("pgm_concentration"); var orders = orders(state); var feed = orders.get("platinum_ore");
        var lean = new TreeMap<>(OreAssay.standard("platinum_ore").massPercent());
        double removed = lean.get("Pt") / 2; lean.put("Pt", removed); lean.merge("O", removed, Double::sum);
        orders.put("platinum_ore", feed.withInventory(new OreInventory(List.of(new OreLot("platinum_ore", "lean-Pt", feed.supplyKg(), new OreAssay(lean))))));
        state = withOrders(state, orders); var concentration = execute(state, "pgm_concentration", 1);
        var concentrate = concentration.industryAccounts().getFirst();
        assertConserved(state, recipe("pgm_concentration"), concentrate);
        var concentrateOrder = concentration.hubs().getFirst().activeOrders().get("pgm_concentrate");
        var deliveredConcentrate = concentrateOrder.oreInventory().assay("pgm_concentrate", concentrateOrder.supplyKg())
                .elementsKg(concentrateOrder.supplyKg());
        assertEquals(54000, deliveredConcentrate.get("Pt"), .001);
        assertEquals(72000, deliveredConcentrate.get("Pd"), .001);
        state = world("gold_primary_recovery"); orders = orders(state); feed = orders.get("gold_ore");
        var pureHost = new TreeMap<>(OreAssay.standard("gold_ore").massPercent());
        removed = pureHost.remove("Au"); pureHost.merge("O", removed, Double::sum);
        orders.put("gold_ore", feed.withInventory(new OreInventory(List.of(new OreLot("gold_ore", "no-Au", feed.supplyKg(), new OreAssay(pureHost))))));
        for (var output : recipe("gold_primary_recovery").outputsKg().entrySet())
            orders.put(output.getKey(), new MarketOrder(output.getKey(), 0, output.getValue() / 60, 1, 0));
        state = withOrders(state, orders); var noGoldRecovery = execute(state, "gold_primary_recovery", 1);
        var dore = noGoldRecovery.industryAccounts().getFirst();
        assertConserved(state, recipe("gold_primary_recovery"), dore);
        var barrenDore = noGoldRecovery.hubs().getFirst().activeOrders().get("gold_silver_dore");
        assertEquals(0, barrenDore.oreInventory().assay("gold_silver_dore", barrenDore.supplyKg())
                .elementsKg(barrenDore.supplyKg()).getOrDefault("Au", 0.0), .001);
        for (String app : List.of("gold_primary_recovery", "silver_refining", "zero_g_platinum")) {
            var base = world(app);
            assertTrue(execute(withOrders(base, Map.of()), app, 1).industryAccounts().getFirst().producedKg().isEmpty(), app);
            assertTrue(execute(base, app, 0).industryAccounts().getFirst().producedKg().isEmpty(), app);
        }
        for (String app : List.of("gold_mining", "silver_ore_mining", "platinum_ore_mining")) {
            state = world(app); var mined = execute(state, app, 1);
            assertTrue(execute(state.toBuilder().geologicalDeposits(mined.deposits()).build(), app, 1)
                    .industryAccounts().getFirst().producedKg().isEmpty(), app);
        }
    }

    @Test void finiteCollectedContactsAndCatalystsRetainSeparatePreciousMetalContent() throws Exception {
        var policy = MunicipalMaterialPolicy.load();
        for (String id : List.of("precious_metal_contacts", "pgm_catalyst_units")) {
            assertNotNull(policy.recovery().get(id));
        }
        var state = world("precious_contact_recycling"); var orders = orders(state);
        var feed = orders.get("spent_precious_metal_contacts"); orders.put("spent_precious_metal_contacts", feed.withSupply(feed.supplyKg() / 2));
        var contacts = execute(withOrders(state, orders), "precious_contact_recycling", 1).industryAccounts().getFirst();
        assertEquals(475, contacts.producedKg().get("gold"), .001);
        assertEquals(4750, contacts.producedKg().get("silver"), .001);
        var catalysts = execute(world("pgm_catalyst_recycling"), "pgm_catalyst_recycling", 1).industryAccounts().getFirst();
        assertEquals(900, catalysts.producedKg().get("refined_platinum"), .001);
        assertEquals(900, catalysts.producedKg().get("palladium"), .001);
        orders.remove("spent_precious_metal_contacts");
        assertTrue(execute(withOrders(state, orders), "precious_contact_recycling", 1).industryAccounts().getFirst().producedKg().isEmpty());
        orders.put("spent_precious_metal_contacts", feed.withInventory(new OreInventory(List.of(new OreLot("spent_precious_metal_contacts",
                "no-precious-metals", feed.supplyKg(), OreAssay.standard("silicates"))))));
        var barren = execute(withOrders(state, orders), "precious_contact_recycling", 1).industryAccounts().getFirst();
        assertEquals(0, barren.producedKg().getOrDefault("gold", 0.0));
        assertEquals(0, barren.producedKg().getOrDefault("silver", 0.0));
        var geology = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build());
        for (String id : List.of("gold_ore", "silver_ore", "platinum_ore")) assertTrue(geology.geologicalDeposits().stream()
                .anyMatch(d -> d.planetId().equals("earth") && d.materialId().equals(id) && !d.isDiscovered() && d.remainingVolumeKg() > 0));
        assertTrue(geology.geologicalDeposits().stream().anyMatch(d -> d.planetId().equals("vulcan")
                && d.materialId().equals("platinum_ore") && d.remainingVolumeKg() > 0));
        assertFalse(geology.geologicalDeposits().stream().anyMatch(d -> d.materialId().equals("iridium")));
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
        var hub = state.commercialHubs().getFirst();
        var assayPlan = AssayProcess.plan(recipe, hub);
        var planned = assayPlan == null ? recipe : assayPlan.recipe();
        double batches = planned.outputsKg().entrySet().stream().filter(e -> e.getValue() > 0)
                .mapToDouble(e -> account.producedKg().getOrDefault(e.getKey(), 0.0) / e.getValue()).findFirst().orElse(0.0);
        for (var source : planned.inputSources()) {
            var order = state.commercialHubs().getFirst().activeOrders().get(source.materialId());
            var assay = source.source() != ProcessInput.Source.MARKET ? OreAssay.standard(source.materialId())
                    : order.oreInventory().assay(source.materialId(), order.supplyKg());
            assay.elementsKg(source.kgPerBatch() * batches).forEach((e, kg) -> inputs.merge(e, kg, Double::sum));
        }
        account.producedKg().forEach((id, kg) -> {
            var inventory = assayPlan == null ? account.oreInventory() : assayPlan.outputsPerBatch();
            var assay = inventory.assay(id, planned.outputsKg().getOrDefault(id, kg));
            assay.elementsKg(kg).forEach((e, amount) -> outputs.merge(e, amount, Double::sum));
        });
        if (account.refineryState().latestReceipt() != null) account.refineryState().latestReceipt().residue().elementsKg().forEach((e, amount) -> outputs.merge(e, amount, Double::sum)); var elements = new HashSet<>(inputs.keySet()); elements.addAll(outputs.keySet());
        elements.forEach(e -> assertEquals(inputs.getOrDefault(e, 0.0), outputs.getOrDefault(e, 0.0),
                0.1, recipe.applicationId() + "/" + e));
    }

    private GameState world(String app) throws Exception {
        String body = app.equals("zero_g_platinum") ? "assay-orbital" : "earth";
        var recipe = recipe(app); var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        // Demand lets the market settle metal output and carry its measured assay to buyers.
        recipe.outputsKg().forEach((id, kg) -> orders.putIfAbsent(id, new MarketOrder(id, 0, 1e12, 1, 0)));
        var known = new ArrayList<String>();
        for (var technology : DataModelLoader.loadTechnologies()) {
            known.add(technology.id()); technology.applications().forEach(a -> known.add(a.id()));
        }
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0,
                List.of("sol"), List.of(), Map.of(), known, List.of());
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", body, app, "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 1000, recipe.work().equipment().operatorProfession(), false, 0));
        var deposits = recipe.inputSources().stream().filter(i -> i.source() == ProcessInput.Source.DEPOSIT)
                .map(i -> new GeologicalDeposit(i.materialId(), body, i.materialId(), i.kgPerBatch(),
                        i.kgPerBatch(), 1, true, "owner")).toList();
        var stations = body.equals("earth") ? List.<OrbitalStation>of() : List.of(new OrbitalStation(body,
                "Assay orbital", "sol", "earth", "owner", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 4,
                List.of(), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 1, true));
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .industrialFacilities(List.of(facility)).geologicalDeposits(deposits).orbitalStations(stations)
                .commercialHubs(List.of(new CommercialHub("hub", body, 0, 1e14,
                        recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 10, orders)))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e12)))
                .marketAccounts(List.of(new MarketAccount("hub", 0)))
                .facilityMarketHubIds(Map.of("factory", "hub")).build();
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
