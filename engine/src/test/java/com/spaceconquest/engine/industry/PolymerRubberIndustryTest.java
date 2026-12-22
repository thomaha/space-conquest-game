package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PolymerRubberIndustryTest {
    private static final List<String> APPS = List.of("petrochemical_naphtha_preparation", "petrochemical_steam_cracking",
            "styrene_synthesis", "polyethylene_polymerization", "polypropylene_polymerization", "sbr_polymerization",
            "thermal_carbon_black", "native_sulfur_extraction", "zinc_oxide_production", "industrial_rubber_compounding",
            "polyethylene_recycling", "polypropylene_recycling", "rubber_granulation", "hydrocarbons_mining");
    private static final Set<String> RECYCLERS = Set.of("polyethylene_recycling", "polypropylene_recycling", "rubber_granulation");

    @Test void polymerAndRubberReferencePricesCoverTheirRawMaterialBills() {
        assertEquals(1.85, MarketProcessor.basePricePerKg("synthetic_rubber"), 1e-9);
        assertEquals(1.25, MarketProcessor.basePricePerKg("carbon_black"), 1e-9);
        assertEquals(3.25, MarketProcessor.basePricePerKg("zinc_oxide"), 1e-9);
        assertEquals(1.94, MarketProcessor.basePricePerKg("industrial_rubber"), 1e-9);
        assertEquals(200000, recipe("sbr_polymerization").work().energyKwhPerBatch(), 1e-9);
        assertEquals(8333, recipe("sbr_polymerization").powerDrawKw(), 1e-9);

        for (String app : List.of("sbr_polymerization", "industrial_rubber_compounding", "zinc_oxide_production")) {
            var recipe = recipe(app);
            double inputs = recipe.inputsKg().entrySet().stream()
                    .mapToDouble(entry -> entry.getValue() * MarketProcessor.basePricePerKg(entry.getKey())).sum();
            double outputs = recipe.outputsKg().entrySet().stream()
                    .mapToDouble(entry -> entry.getValue() * MarketProcessor.basePricePerKg(entry.getKey())).sum();
            assertTrue(outputs > inputs, app + " reference output should exceed its purchased input bill");
        }
    }

    @Test void polypropylenePlannerUsesBufferedFeedstockBeforeFallingBackToSmallTailings() throws Exception {
        var state = world("polypropylene_polymerization");
        var facility = state.industrialFacilities().getFirst();
        var tailings = RefineryProcess.plan(state, facility, RefineryState.empty()).complete(1, state.turn());
        var hub = state.commercialHubs().getFirst();
        var orders = new TreeMap<>(hub.activeOrders());
        orders.put("propylene", orders.get("propylene").withSupply(0));
        var bufferedHub = hub.withInventory(state.turn(), orders.values().stream()
                .mapToDouble(com.spaceconquest.engine.MarketOrder::supplyKg).sum(), orders);
        var account = IndustryAccount.empty(facility.id()).withOperatingCash(1e12)
                .withInputStockKg(Map.of("propylene", 515000.0)).withRefineryState(tailings);
        var bufferedState = state.toBuilder().commercialHubs(List.of(bufferedHub))
                .industryAccounts(List.of(account)).build();

        var plan = IndustryRecipeCatalog.planForFacility(bufferedState, facility, account.inputStockKg());

        assertEquals(515000, plan.recipe().inputsKg().get("propylene"), 1e-8);
        assertEquals(500000, plan.recipe().outputsKg().get("polypropylene"), 1e-8);
        assertTrue(plan.refining().maximumBatches() >= 1, "buffered feedstock should support a full batch");
    }

    @Test void polymerRubberRoutesConserveElementsDistinguishGradesAndRequireActualInputs() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var recipe = recipe(app); var state = world(app); var result = execute(state, app);
            var account = result.industryAccounts().getFirst();
            var quote = ProductionWork.quote(state, state.industrialFacilities().getFirst(), 1000);
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg * quote.batchesPerDay(), account.producedKg().getOrDefault(id, 0.0), 1.0,
                    app + "/" + id + " batches=" + quote.batchesPerDay() + " blocker=" + quote.blocker()
                            + " account=" + account + " orders=" + result.hubs().getFirst().activeOrders()));
            assertConserved(state, IndustryRecipeCatalog.forFacility(state, state.industrialFacilities().getFirst()), account);
            assertEquals(recipe.work().energyKwhPerBatch() * quote.batchesPerDay(), result.productionEnergyKwh().get("earth"), 1.0, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(recipe, generation.recipe(), app);
            assertEquals(recipe.workersPerBatch(), recipe.work().equipment().referenceCrew());
            assertEquals(recipe.workersPerBatch(), recipe.work().equipment().referenceWorkersByProfession()
                    .values().stream().mapToInt(Integer::intValue).sum());
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10), generation.size(10).materialsKg().get(id), 1.0));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10), generation.size(10).equipment().getFirst().quantityKg(), 1.0);
            if (recipe.extractsDeposit()) {
                double extractedKg = recipe.inputSources().stream()
                        .filter(source -> source.source() == ProcessInput.Source.DEPOSIT)
                        .mapToDouble(source -> source.kgPerBatch() * quote.batchesPerDay()).sum();
                assertEquals(state.geologicalDeposits().getFirst().remainingVolumeKg() - extractedKg,
                        result.deposits().getFirst().remainingVolumeKg(), 1.0);
            }
            if (app.equals("petrochemical_naphtha_preparation")) {
                var order = result.hubs().getFirst().activeOrders().get("petrochemical_naphtha");
                var sourceAssay = OreAssay.standard("hydrocarbons");
                var cutFamilies = sourceAssay.familyVolumesInBoilingRangeC(32, 193);
                double cutVolume = cutFamilies.values().stream().mapToDouble(Double::doubleValue).sum();
                var expectedFamilies = new TreeMap<String, Double>();
                cutFamilies.forEach((family, volume) -> expectedFamilies.put(family, volume / cutVolume * 100));
                var productAssay = order.oreInventory().assay("petrochemical_naphtha", order.supplyKg());
                expectedFamilies.forEach((family, percent) -> assertEquals(percent,
                        productAssay.hydrocarbonFamilyVolumePercent().get(family), 1e-8));
                assertEquals(productAssay.distillationVolumePercentByBoilingPointC().keySet(),
                        productAssay.distillationFamilyVolumePercentByBoilingPointC().keySet());
            }
        }
        assertEquals(500000, DevelopmentKnowledge.definition("petrochemical_steam_cracking").generation(1).size(1).materialsKg().get("purified_water"));
        assertEquals(800000, recipe("petrochemical_steam_cracking").inputsKg().get("purified_water"));
        assertEquals(250, DevelopmentKnowledge.definition("hydroponic_growth_arrays").generation(1).size(1).materialsKg().get("polyethylene"));
        assertEquals(10000, DevelopmentKnowledge.definition("industrial_glass_manufacturing").generation(1).size(1).materialsKg().get("industrial_rubber"));
        verifyNaphthaPreparationPreservesInputFamilies();
        verifyNaphthaRecoveryTracksTheFeedCut();
        verifyNaphthaAssayChangesReformateYield();
        verifySteamCrackingRespondsToNaphthaFamilies();
        verifyPartialProductionAndScrap();
        var opening = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        for (String app : APPS) if (!RECYCLERS.contains(app)) {
            var facility = opening.industrialFacilities().stream().filter(f -> f.id().startsWith("opening:terran_confederation:") && f.applicationId().equals(app)).findFirst().orElseThrow();
            assertTrue(DevelopedFactory.canOperate(opening, facility), app);
            var hub = opening.commercialHubs().stream().filter(h -> h.entityId().equals(facility.planetId())).findFirst().orElseThrow();
            var account = opening.industryAccounts().stream().filter(value -> value.facilityId().equals(facility.id()))
                    .findFirst().orElseThrow();
            recipe(app).inputsKg().keySet().forEach(id -> assertTrue(
                    hub.activeOrders().get(id).supplyKg() + account.inputStockKg().getOrDefault(id, 0.0) > 0,
                    app + "/" + id));
        }
    }

    @Test void steamCrackerOperatingSeverityIsSeparateFromFeedFamilyResponses() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        var profile = recipe("petrochemical_steam_cracking").refineryProcess().profiles().getFirst();
        assertEquals(850, profile.operatingConditions().get("coil_outlet_temperature_c"));
        assertEquals(800000.0 / 2150000.0,
                profile.operatingConditions().get("steam_dilution_kg_per_kg_feed"));
        assertEquals(1, profile.operatingMultiplier("ethylene"), 1e-9);
        assertEquals(27.26 / 30.85, profile.operatingYieldResponses().get("ethylene").multiplier(820), 1e-6);
        assertTrue(profile.operatingYieldResponses().get("ethylene").multiplier(865) > 1);
        assertTrue(profile.operatingYieldResponses().get("propylene").multiplier(820) > 1);
        assertTrue(profile.operatingYieldResponses().get("benzene").multiplier(865) > 1);
        assertEquals(1, profile.operatingMultiplier("benzene"), 1e-9);
        assertTrue(profile.familyYieldResponses().containsKey("ethylene"));
        assertTrue(profile.operatingYieldResponses().containsKey("ethylene"));
    }

    private void verifyPartialProductionAndScrap() throws Exception {
        var primary = world("polyethylene_polymerization"); var orders = orders(primary);
        var monomer = orders.get("ethylene"); orders.put("ethylene", monomer.withSupply(monomer.supplyKg() * .25));
        var partial = execute(withOrders(primary, orders), "polyethylene_polymerization");
        assertEquals(125000, partial.industryAccounts().getFirst().producedKg().get("polyethylene"), 1e-4);
        assertEquals(3000, partial.industryAccounts().getFirst().producedKg().get("polyethylene_scrap"), 1e-4);
        assertEquals(156250, partial.productionEnergyKwh().get("earth"), 1e-4);
        assertEquals(0, partial.industryAccounts().getFirst().inputStockKg().getOrDefault("ethylene", 0.0), 1.0);
        orders = orders(primary); orders.remove("ethylene"); orders.put("propylene", new MarketOrder("propylene", 515000, 0, 1, 0));
        var mismatchedFeed = execute(withOrders(primary, orders), "polyethylene_polymerization").industryAccounts().getFirst();
        assertNoProduction(mismatchedFeed);
        var compound = world("industrial_rubber_compounding"); orders = orders(compound); orders.remove("sulfur");
        assertNoProduction(execute(withOrders(compound, orders), "industrial_rubber_compounding").industryAccounts().getFirst());
        for (String app : RECYCLERS) {
            var recycling = world(app); orders = orders(recycling); orders.clear();
            assertNoProduction(execute(withOrders(recycling, orders), app).industryAccounts().getFirst());
            orders = orders(recycling); var feed = recipe(app).refineryProcess().defaultFeedstock(); var stock = orders.get(feed);
            var composition = new TreeMap<String, Double>();
            OreAssay.standard(feed).massPercent().forEach((e, percent) -> composition.put(e, percent * .98)); composition.put("Fe", 2.0);
            orders.put(feed, stock.withInventory(new OreInventory(List.of(new OreLot(feed, "contaminated", stock.supplyKg(), new OreAssay(composition))))));
            var contaminated = withOrders(recycling, orders); var result = execute(contaminated, app).industryAccounts().getFirst();
            String product = app.equals("rubber_granulation") ? "rubber_granulate" : "recycled_" + feed.replace("_scrap", "");
            double batches = ProductionWork.quote(contaminated, contaminated.industrialFacilities().getFirst(), 1000).batchesPerDay();
            assertEquals(recipe(app).outputsKg().get(product) * .98 * batches,
                    result.producedKg().get(product), 1.0, app);
            assertEquals(stock.supplyKg() * .02 * batches,
                    result.refineryState().latestReceipt().residue().elementsKg().get("Fe"), 1.0, app);
            assertFalse(result.producedKg().containsKey("synthetic_rubber"));
            assertConserved(contaminated, IndustryRecipeCatalog.forFacility(contaminated, contaminated.industrialFacilities().getFirst()), result);
        }
    }

    private void verifyNaphthaPreparationPreservesInputFamilies() throws Exception {
        var state = world("petrochemical_naphtha_preparation");
        var orders = orders(state);
        var feed = orders.get("hydrocarbons");
        var familyAssay = new OreAssay(Map.of("C", 85.0, "H", 15.0),
                Map.of("n_paraffins", 50.0, "iso_paraffins", 20.0, "olefins", 0.0, "naphthenes", 20.0, "aromatics", 10.0));
        orders.put("hydrocarbons", feed.withInventory(new OreInventory(List.of(
                new OreLot("hydrocarbons", "measured-feed", feed.supplyKg(), familyAssay)))));
        var result = execute(withOrders(state, orders), "petrochemical_naphtha_preparation");
        var naphtha = result.hubs().getFirst().activeOrders().get("petrochemical_naphtha");
        assertEquals(familyAssay.hydrocarbonFamilyVolumePercent(), naphtha.oreInventory()
                .assay("petrochemical_naphtha", naphtha.supplyKg()).hydrocarbonFamilyVolumePercent());
    }

    private void verifyNaphthaRecoveryTracksTheFeedCut() throws Exception {
        var state = world("petrochemical_naphtha_preparation");
        var orders = orders(state);
        var feed = orders.get("hydrocarbons");
        var heavyFeed = new OreAssay(Map.of("C", 85.0, "H", 15.0),
                Map.of("n_paraffins", 22.0, "iso_paraffins", 13.0, "olefins", 0.0, "naphthenes", 40.0, "aromatics", 25.0),
                Map.of(20.0, 0.0, 32.0, 8.0, 88.0, 26.0, 193.0, 70.0, 271.0, 86.0, 321.0, 94.0, 425.0, 100.0), .92,
                Map.of(20.0, Map.of("C", 0.0, "H", 0.0), 32.0, Map.of("C", 5.0, "H", 1.0),
                        88.0, Map.of("C", 17.48, "H", 3.2), 193.0, Map.of("C", 47.96195652, "H", 8.58152174),
                        271.0, Map.of("C", 68.0, "H", 12.0), 321.0, Map.of("C", 81.0, "H", 14.0),
                        425.0, Map.of("C", 85.0, "H", 15.0)));
        orders.put("hydrocarbons", feed.withInventory(new OreInventory(List.of(
                new OreLot("hydrocarbons", "heavy-feed", feed.supplyKg(), heavyFeed)))));
        var assayedState = withOrders(state, orders);
        var result = execute(assayedState, "petrochemical_naphtha_preparation");
        var account = result.industryAccounts().getFirst();
        double batches = ProductionWork.quote(assayedState, assayedState.industrialFacilities().getFirst(), 1000).batchesPerDay();
        double feedKg = recipe("petrochemical_naphtha_preparation").inputsKg().get("hydrocarbons");
        double expectedNaphthaKg = feedKg * .62 / .92 * .75 * batches;
        assertEquals(expectedNaphthaKg, account.producedKg().get("petrochemical_naphtha"), 1.0);
        assertEquals(feedKg * batches - expectedNaphthaKg, account.refineryState().latestReceipt().residue().massKg(), 1.0);
        assertConserved(assayedState, IndustryRecipeCatalog.forFacility(assayedState,
                assayedState.industrialFacilities().getFirst()), account);
        var naphtha = result.hubs().getFirst().activeOrders().get("petrochemical_naphtha");
        assertEquals(100, naphtha.oreInventory().assay("petrochemical_naphtha", naphtha.supplyKg())
                .fractionInBoilingRangeC(32, 193) * 100, 1e-12);
        var outputAssay = naphtha.oreInventory().assay("petrochemical_naphtha", naphtha.supplyKg());
        assertEquals(.75, outputAssay.densityKgPerL(), 1e-12);
        assertEquals(OreAssay.standard("petrochemical_naphtha").massPercent(),
                outputAssay.distillationElementMassPercentByBoilingPointC().get(193.0));
    }

    private void verifyNaphthaAssayChangesReformateYield() throws Exception {
        var profiles = DataModelLoader.loadMaterials().stream().filter(material -> material.id().equals("hydrocarbons"))
                .findFirst().orElseThrow().depositAssays();
        double lightYield = reformateYieldFor(prepareNaphtha(profiles.getFirst()));
        double referenceYield = reformateYieldFor(prepareNaphtha(OreAssay.standard("hydrocarbons")));
        double heavyYield = reformateYieldFor(prepareNaphtha(profiles.getLast()));
        assertTrue(lightYield < referenceYield, "light=" + lightYield + ", reference=" + referenceYield);
        assertTrue(heavyYield > referenceYield, "heavy=" + heavyYield + ", reference=" + referenceYield);
    }

    private OreAssay prepareNaphtha(OreAssay hydrocarbonAssay) throws Exception {
        var state = world("petrochemical_naphtha_preparation"); var orders = orders(state);
        var feed = orders.get("hydrocarbons");
        orders.put("hydrocarbons", feed.withInventory(new OreInventory(List.of(
                new OreLot("hydrocarbons", "assayed-feed", feed.supplyKg(), hydrocarbonAssay)))));
        var result = execute(withOrders(state, orders), "petrochemical_naphtha_preparation");
        var order = result.hubs().getFirst().activeOrders().get("petrochemical_naphtha");
        return order.oreInventory().assay("petrochemical_naphtha", order.supplyKg());
    }

    private double reformateYieldFor(OreAssay assay) throws Exception {
        var state = world("catalytic_naphtha_reforming");
        var orders = orders(state);
        var feed = orders.get("petrochemical_naphtha");
        orders.put("petrochemical_naphtha", feed.withInventory(new OreInventory(List.of(
                new OreLot("petrochemical_naphtha", "measured-naphtha", feed.supplyKg(), assay)))));
        var hub = state.commercialHubs().getFirst().withInventory(state.turn(),
                orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders);
        return AssayProcess.plan(recipe("catalytic_naphtha_reforming"), hub).recipe()
                .outputsKg().get("catalytic_reformate");
    }

    private void verifySteamCrackingRespondsToNaphthaFamilies() throws Exception {
        var profiles = DataModelLoader.loadMaterials().stream().filter(material -> material.id().equals("hydrocarbons"))
                .findFirst().orElseThrow().depositAssays();
        var lightNaphtha = prepareNaphtha(profiles.getFirst());
        var heavyNaphtha = prepareNaphtha(profiles.getLast());
        double lightEthylene = steamCrackingYield(lightNaphtha, "ethylene");
        double heavyEthylene = steamCrackingYield(heavyNaphtha, "ethylene");
        double lightPropylene = steamCrackingYield(lightNaphtha, "propylene");
        double heavyPropylene = steamCrackingYield(heavyNaphtha, "propylene");
        double lightButadiene = steamCrackingYield(lightNaphtha, "butadiene");
        double heavyButadiene = steamCrackingYield(heavyNaphtha, "butadiene");
        assertTrue(lightEthylene > heavyEthylene,
                "light ethylene=" + lightEthylene + ", heavy ethylene=" + heavyEthylene);
        assertTrue(heavyPropylene > lightPropylene,
                "heavy propylene=" + heavyPropylene + ", light propylene=" + lightPropylene);
        assertTrue(heavyButadiene > lightButadiene,
                "heavy butadiene=" + heavyButadiene + ", light butadiene=" + lightButadiene);
    }

    private double steamCrackingYield(OreAssay naphthaAssay, String product) throws Exception {
        var state = world("petrochemical_steam_cracking"); var orders = orders(state);
        var feed = orders.get("petrochemical_naphtha");
        orders.put("petrochemical_naphtha", feed.withInventory(new OreInventory(List.of(
                new OreLot("petrochemical_naphtha", "assayed-naphtha", feed.supplyKg(), naphthaAssay)))));
        return execute(withOrders(state, orders), "petrochemical_steam_cracking")
                .industryAccounts().getFirst().producedKg().get(product);
    }

    private void assertConserved(GameState state, IndustryRecipeCatalog.Recipe recipe, IndustryAccount account) {
        if (recipe.assayProcess() != null) {
            AssayProductionTestAssertions.assertMatchesDeclaredPlan(state, recipe, account);
            return;
        }
        if (recipe.refineryProcess() != null && account.refineryState().latestReceipt() != null) {
            assertRefineryReceiptConserved(recipe, account);
            return;
        }
        double batches = recipe.outputsKg().entrySet().stream().filter(entry -> entry.getValue() > 0)
                .mapToDouble(entry -> account.producedKg().getOrDefault(entry.getKey(), 0.0) / entry.getValue())
                .filter(value -> value > 0).findFirst().orElse(0.0);
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        for (var source : recipe.inputSources()) {
            var order = state.commercialHubs().getFirst().activeOrders().get(source.materialId());
            var assay = source.source() == ProcessInput.Source.DEPOSIT ? OreAssay.standard(source.materialId())
                    : order.oreInventory().assay(source.materialId(), order.supplyKg());
            assay.elementsKg(source.kgPerBatch() * batches)
                    .forEach((element, kg) -> inputs.merge(element, kg, Double::sum));
        }
        account.producedKg().forEach((id, kg) -> OreAssay.standard(id).elementsKg(kg).forEach((element, amount) -> outputs.merge(element, amount, Double::sum)));
        if (account.refineryState().latestReceipt() != null) account.refineryState().latestReceipt().residue().elementsKg()
                .forEach((element, kg) -> outputs.merge(element, kg, Double::sum));
        var elements = new HashSet<>(inputs.keySet()); elements.addAll(outputs.keySet());
        elements.forEach(e -> assertTrue(Math.abs(Math.round(inputs.getOrDefault(e, 0.0))
                - Math.round(outputs.getOrDefault(e, 0.0))) <= 1,
                recipe.applicationId() + "/" + e + " input=" + inputs.getOrDefault(e, 0.0)
                        + " output=" + outputs.getOrDefault(e, 0.0)));
    }

    private void assertRefineryReceiptConserved(IndustryRecipeCatalog.Recipe recipe, IndustryAccount account) {
        var receipt = account.refineryState().latestReceipt();
        var inputs = new TreeMap<String, Double>(receipt.intake().elementsKg());
        var outputs = new TreeMap<String, Double>();
        account.producedKg().forEach((id, kg) -> OreAssay.standard(id).elementsKg(kg)
                .forEach((element, amount) -> outputs.merge(element, amount, Double::sum)));
        receipt.residue().elementsKg().forEach((element, amount) -> outputs.merge(element, amount, Double::sum));
        var elements = new HashSet<>(inputs.keySet()); elements.addAll(outputs.keySet());
        elements.forEach(element -> assertTrue(Math.abs(Math.round(inputs.getOrDefault(element, 0.0))
                - Math.round(outputs.getOrDefault(element, 0.0))) <= 1,
                recipe.applicationId() + "/" + element + " input=" + inputs.getOrDefault(element, 0.0)
                        + " output=" + outputs.getOrDefault(element, 0.0) + " receipt=" + receipt
                        + " produced=" + account.producedKg()));
    }

    private void assertNoProduction(IndustryAccount account) {
        account.producedKg().values().forEach(kg -> assertEquals(0, kg, 1e-4));
    }

    private GameState world(String app) throws Exception {
        var recipe = recipe(app); var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        recipe.outputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, 0, kg, 1, 0)));
        var known = new ArrayList<>(APPS); known.addAll(List.of("electricity", "industrial_production"));
        if (!known.contains(app)) known.add(app);
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", app, "owner", IndustrialFacility.PUBLIC_STATE,
                1, 1000, recipe.work().equipment().operatorProfession(), false, 0));
        var deposits = recipe.inputSources().stream().filter(i -> i.source() == ProcessInput.Source.DEPOSIT)
                .map(i -> new GeologicalDeposit(i.materialId(), "earth", i.materialId(), i.kgPerBatch(), i.kgPerBatch(), 1, true, "owner")).toList();
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner)).industrialFacilities(List.of(facility))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e14, recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 10, orders)))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e12))).geologicalDeposits(deposits)
                .marketAccounts(List.of(new MarketAccount("hub", 1e14))).build();
    }

    private Map<String, MarketOrder> orders(GameState state) { return new TreeMap<>(state.commercialHubs().getFirst().activeOrders()); }
    private GameState withOrders(GameState state, Map<String, MarketOrder> orders) {
        var hub = state.commercialHubs().getFirst();
        return state.withCommercialHubs(List.of(hub.withInventory(state.turn(), orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
    }
    private IndustryMarketProcessor.TurnResult execute(GameState state, String app) {
        var stocked = new TreeMap<String, Double>();
        var assays = OreInventory.empty();
        var hub = state.commercialHubs().getFirst();
        for (var input : recipe(app).inputsKg().entrySet()) {
            var order = hub.activeOrders().get(input.getKey());
            double available = order == null ? 0 : Math.min(input.getValue(), order.supplyKg());
            if (available <= 0) continue;
            stocked.put(input.getKey(), available);
            assays = assays.plus(order.oreInventory().take(input.getKey(), available, order.supplyKg()));
        }
        var account = IndustryAccount.empty("factory").withOperatingCash(1e12)
                .withInputStockKg(stocked).withInputAssayInventory(assays);
        GameState buffered = state.toBuilder().industryAccounts(List.of(account)).build();
        return new IndustryMarketProcessor().process(buffered, Map.of("factory", 1000), Map.of(), Map.of("factory", 1000),
                Map.of("factory", new ProductionWork.EnergyBudget(recipe(app).work().energyKwhPerBatch(), 0)));
    }
    private IndustryRecipeCatalog.Recipe recipe(String app) { return IndustryRecipeCatalog.find(app); }
}
