package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.economy.MunicipalMaterialPolicy;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CobaltIndustryTest {
    @TempDir Path tempDir;
    private static final List<String> APPS = List.of("copper_cobalt_mining", "copper_cobalt_concentration",
            "copper_cobalt_sulfide_mining", "copper_cobalt_sulfide_flotation", "copper_cobalt_sulfide_pressure_leaching",
            "sodium_hydrosulfide_production",
            "isopropanol_production", "carbon_disulfide_synthesis", "sodium_isopropyl_xanthate_synthesis",
            "ammonia_synthesis", "ethylamine_synthesis", "sodium_hypochlorite_preparation",
            "z200_collector_synthesis",
            "cellulose_pulp_preparation", "acetic_acid_synthesis", "monochloroacetic_acid_synthesis",
            "carboxymethyl_cellulose_manufacturing", "pine_oleoresin_fractionation", "pine_oil_hydration",
            "copper_cobalt_leaching", "copper_cobalt_electrowinning", "cobalt_hpal_leaching", "cobalt_mhp_separation",
            "nickel_mhp_cobalt_separation", "lco_cathode_manufacturing", "lco_electrode_assembly",
            "lco_electrode_shredding", "lco_black_mass_leaching", "cobalt_scrap_remelting");

    @Test void integratedRoutesConserveElementsAndOwnScaledCapital() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        assertNull(IndustryRecipeCatalog.find("cobalt_refining"));
        assertNull(IndustryRecipeCatalog.find("cobalt_ore_extraction"));
        assertNull(IndustryRecipeCatalog.find("cobalt_hydroxide_refining"));
        for (String app : APPS) {
            var state = world(app); var recipe = recipe(app); var result = execute(state, app, 1);
            var account = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg,
                    account.producedKg().getOrDefault(id, 0.0), 1e-3, app + "/" + id));
            assertConserved(state, recipe, result);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-3, app);
            boolean buysInputs = recipe.inputSources().stream().anyMatch(input -> input.source() == ProcessInput.Source.MARKET);
            assertEquals(buysInputs, account.inputCostsCredits() > 0, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(recipe, generation.recipe(), app);
            assertEquals(recipe.farming() == null ? 1000 : 10,
                    recipe.work().equipment().referenceCrew(), app);
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(
                    kg * FactorySizing.multiplier(10), generation.size(10).materialsKg().get(id), .01, app));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10),
                    generation.size(10).equipment().getFirst().quantityKg(), .01, app);
            if (recipe.extractsDeposit()) assertEquals(0, result.deposits().getFirst().remainingVolumeKg(), 1e-6);
        }
        assertEquals(100000, recipe("copper_cobalt_leaching").outputsKg().get("refined_cobalt"));
        assertEquals(2000000, recipe("copper_cobalt_electrowinning").outputsKg().get("refined_copper"));
        assertEquals(100000, recipe("cobalt_mhp_separation").outputsKg().get("refined_cobalt"));
        assertEquals(1000000, recipe("cobalt_mhp_separation").outputsKg().get("nickel"));
        assertEquals(2375, recipe("nickel_mhp_cobalt_separation").outputsKg().get("refined_cobalt"));
        assertEquals(recipe("nickel_sulfate_refining").outputsKg().get("nickel_sulfate"),
                recipe("nickel_mhp_cobalt_separation").outputsKg().get("nickel_sulfate"));
        assertEquals(900000, List.of("copper_cobalt_concentration", "copper_cobalt_leaching",
                "copper_cobalt_electrowinning").stream().mapToDouble(id -> recipe(id).work().energyKwhPerBatch()).sum());
        assertEquals(260000, recipe("lco_electrode_shredding").work().energyKwhPerBatch()
                + recipe("lco_black_mass_leaching").work().energyKwhPerBatch());
        assertEquals(110000, OreAssay.standard("lco_black_mass").elementsKg(400000).get("Co"), 1e-5);
        var policy = MunicipalMaterialPolicy.load();
        assertTrue(policy.recovery().containsKey("lco_electrode_assemblies"));
        assertEquals("spent_lco_electrodes", policy.recovery().get("lco_electrode_assemblies").materialId());
        var geology = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build());
        assertTrue(geology.geologicalDeposits().stream().anyMatch(d -> d.planetId().equals("earth")
                && d.materialId().equals("copper_cobalt_ore") && d.remainingVolumeKg() > 0 && !d.isDiscovered()));
    }

    @Test void pineResinFarmWaitsForMaturityThenHarvestsEveryDay() throws Exception {
        String app = "pine_resin_tapping";
        var recipe = recipe(app);
        var farm = recipe.farming();
        assertEquals(5475, farm.establishmentDays());
        assertEquals(840, DevelopmentKnowledge.definition(app).generation(1).size(1).materialsKg().get("pine_seedlings"));
        assertEquals(365, 32000 / recipe.outputsKg().get("pine_oleoresin"), 1e-9);
        var account = IndustryAccount.empty("factory").withFarmingState(
                FarmingState.empty().beginEstablishment(app, 0));
        var beforeMaturity = world(app).withTurn(5473).withIndustryAccounts(List.of(account));
        var saves = new SaveGameManager(tempDir);
        var file = saves.save("pine-stand", beforeMaturity, 1, GameClock.START_TIME.toString());
        beforeMaturity = saves.load(file.toFile()).toGameState(beforeMaturity.turn(), beforeMaturity.status());
        assertEquals(account.farmingState(), beforeMaturity.industryAccounts().getFirst().farmingState());
        var blocked = execute(beforeMaturity, app, 1);
        assertTrue(blocked.industryAccounts().getFirst().producedKg().isEmpty());
        assertEquals(0, blocked.productionEnergyKwh().getOrDefault("earth", 0.0));

        var matureState = beforeMaturity.withTurn(5474);
        var firstHarvest = execute(matureState, app, 1);
        var harvested = firstHarvest.industryAccounts().getFirst();
        recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, harvested.producedKg().get(id), 1e-6, id));
        assertConserved(matureState, recipe, firstHarvest);
        assertTrue(harvested.farmingState().established(5474, farm));

        var nextDay = execute(matureState.withTurn(5475).withIndustryAccounts(List.of(harvested)), app, 1);
        assertEquals(recipe.outputsKg().get("pine_oleoresin"),
                nextDay.industryAccounts().getFirst().producedKg().get("pine_oleoresin"), 1e-6);
    }

    @Test void pineNurseryGrowsAStandLoadOfSeedlingsFromLocalSeedsAndAtmosphere() throws Exception {
        String app = "pine_seedling_nursery";
        var recipe = recipe(app);
        var crop = new FarmingState(app, 0, 363, 364.0 / recipe.farming().growingDays());
        var state = world(app).withTurn(364).withIndustryAccounts(List.of(
                IndustryAccount.empty("factory").withOperatingCash(1e12).withFarmingState(crop)));
        var result = execute(state, app, 1);
        var account = result.industryAccounts().getFirst();
        recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), 1e-6, id));
        assertConserved(state, recipe, result);
        assertEquals(recipe.work().energyKwhPerBatch() / recipe.farming().growingDays(),
                result.productionEnergyKwh().get("earth"), 1e-6);
    }

    @Test void variableOrePreservesCoProductsAndRecoveryRequiresPhysicalScrapChemicalsAndEnergy() throws Exception {
        for (double grade : List.of(.125, .375)) {
            var state = world("copper_cobalt_concentration"); var orders = orders(state); var feed = orders.get("copper_cobalt_ore");
            var fractions = new TreeMap<>(OreAssay.standard("copper_cobalt_ore").massPercent());
            fractions.put("Co", grade); fractions.put("O", fractions.get("O") + .25 - grade);
            orders.put("copper_cobalt_ore", feed.withInventory(new OreInventory(List.of(new OreLot("copper_cobalt_ore",
                    "actual", feed.supplyKg(), new OreAssay(fractions))))));
            state = withOrders(state, orders); var result = execute(state, "copper_cobalt_concentration", 1);
            var account = result.industryAccounts().getFirst();
            assertConserved(state, recipe("copper_cobalt_concentration"), result);
            double kg = account.producedKg().get("copper_cobalt_concentrate");
            var assay = producedAssay(result, account, "copper_cobalt_concentrate", kg);
            // Routing keeps an actual concentrate assay rather than upgrading lean ore to the standard grade.
            assertTrue(assay.elementsKg(kg).get("Co") <= 50000000 * grade / 100);
            var leach = world("copper_cobalt_leaching"); var leachOrders = orders(leach); var concentrate = leachOrders.get("copper_cobalt_concentrate");
            leachOrders.put("copper_cobalt_concentrate", concentrate.withInventory(new OreInventory(List.of(new OreLot(
                    "copper_cobalt_concentrate", "actual", concentrate.supplyKg(), assay)))));
            leach = withOrders(leach, leachOrders); var leachResult = execute(leach, "copper_cobalt_leaching", 1);
            var recovered = leachResult.industryAccounts().getFirst();
            assertConserved(leach, recipe("copper_cobalt_leaching"), leachResult);
            assertTrue(recovered.producedKg().get("refined_cobalt") > 0);
            assertTrue(recovered.producedKg().get("copper_cobalt_cathode_feed") > 0);
        }
        for (String app : List.of("cobalt_hpal_leaching", "lco_electrode_shredding", "lco_black_mass_leaching", "cobalt_scrap_remelting")) {
            var state = world(app); var orders = orders(state); orders.clear();
            assertTrue(execute(withOrders(state, orders), app, 1).industryAccounts().getFirst().producedKg().isEmpty(), app);
            assertTrue(execute(state, app, 0).industryAccounts().getFirst().producedKg().isEmpty(), app);
        }
        var state = world("cobalt_hpal_leaching"); var orders = orders(state); var steam = orders.get("nickel_process_steam");
        orders.put("nickel_process_steam", steam.withSupply(steam.supplyKg() * .25));
        assertEquals(656250, execute(withOrders(state, orders), "cobalt_hpal_leaching", 1)
                .industryAccounts().getFirst().producedKg().get("cobalt_rich_mhp"), 1e-3);
        state = world("lco_black_mass_leaching"); orders = orders(state); orders.remove("hydrogen_gas");
        assertTrue(execute(withOrders(state, orders), "lco_black_mass_leaching", 1).industryAccounts().getFirst().producedKg().isEmpty());
    }

    @Test void publishedZebeshaAssayIsDefinedForGeologicalCopperCobaltOre() throws Exception {
        var material = DataModelLoader.loadMaterials().stream().filter(m -> m.id().equals("copper_cobalt_ore"))
                .findFirst().orElseThrow();
        assertEquals(2, material.depositAssays().size());
        var zebesha = material.depositAssays().get(1);
        assertEquals(3.69, zebesha.fraction("Cu") * 100, 1e-9);
        assertEquals(2.28, zebesha.fraction("Co") * 100, 1e-9);
        assertEquals(.199, zebesha.fraction("Ni") * 100, 1e-9);
        assertEquals(.138, zebesha.fraction("Mn") * 100, 1e-9);
        assertEquals(100, zebesha.massPercent().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);

        var mining = world("copper_cobalt_mining"); var deposit = mining.geologicalDeposits().getFirst();
        mining = mining.withGeologicalDeposits(List.of(new GeologicalDeposit(deposit.id(), deposit.planetId(),
                deposit.materialId(), deposit.initialVolumeKg(), deposit.remainingVolumeKg(), deposit.concentrationModifier(),
                deposit.isDiscovered(), deposit.ownerEntityId(), zebesha)));
        var miningResult = execute(mining, "copper_cobalt_mining", 1);
        var mined = miningResult.industryAccounts().getFirst();
        double minedKg = mined.producedKg().get("copper_cobalt_ore");
        var minedAssay = producedAssay(miningResult, mined, "copper_cobalt_ore", minedKg);
        assertTrue(zebesha.sameElementalComposition(minedAssay));

        var concentration = world("copper_cobalt_concentration"); var orders = orders(concentration);
        var feed = orders.get("copper_cobalt_ore");
        orders.put("copper_cobalt_ore", feed.withInventory(new OreInventory(List.of(new OreLot(
                "copper_cobalt_ore", "zebesha-sample", feed.supplyKg(), minedAssay)))));
        concentration = withOrders(concentration, orders);
        var concentrationResult = execute(concentration, "copper_cobalt_concentration", 1);
        var concentrated = concentrationResult.industryAccounts().getFirst();
        assertConserved(concentration, recipe("copper_cobalt_concentration"), concentrationResult);
        double residueKg = concentrated.producedKg().get("copper_cobalt_concentration_residue");
        var residue = producedAssay(concentrationResult, concentrated, "copper_cobalt_concentration_residue", residueKg);
        assertTrue(residue.elementsKg(residueKg).get("Ni") > 0);
        assertTrue(residue.elementsKg(residueKg).get("Mn") > 0);
    }

    @Test void sulfideOreKeepsItsAssayThroughFlotationLeachingAndElectrowinning() throws Exception {
        var ore = DataModelLoader.loadMaterials().stream().filter(m -> m.id().equals("copper_cobalt_sulfide_ore"))
                .findFirst().orElseThrow();
        var depositAssay = ore.depositAssays().getFirst();
        assertEquals(1.26, depositAssay.fraction("Cu") * 100, 1e-9);
        assertEquals(.58, depositAssay.fraction("Co") * 100, 1e-9);

        var mining = world("copper_cobalt_sulfide_mining");
        var deposit = mining.geologicalDeposits().getFirst();
        mining = mining.withGeologicalDeposits(List.of(new GeologicalDeposit(deposit.id(), deposit.planetId(),
                deposit.materialId(), deposit.initialVolumeKg(), deposit.remainingVolumeKg(), deposit.concentrationModifier(),
                deposit.isDiscovered(), deposit.ownerEntityId(), depositAssay)));
        var minedResult = execute(mining, "copper_cobalt_sulfide_mining", 1);
        var miner = minedResult.industryAccounts().getFirst();
        double minedKg = miner.producedKg().get("copper_cobalt_sulfide_ore");
        var minedAssay = producedAssay(minedResult, miner, "copper_cobalt_sulfide_ore", minedKg);
        assertTrue(depositAssay.sameElementalComposition(minedAssay));

        var flotation = world("copper_cobalt_sulfide_flotation");
        var orders = orders(flotation);
        var feed = orders.get("copper_cobalt_sulfide_ore");
        orders.put("copper_cobalt_sulfide_ore", feed.withInventory(new OreInventory(List.of(new OreLot(
                "copper_cobalt_sulfide_ore", "sulfide-deposit", feed.supplyKg(), minedAssay)))));
        flotation = withOrders(flotation, orders);
        var result = execute(flotation, "copper_cobalt_sulfide_flotation", 1);
        var account = result.industryAccounts().getFirst();
        assertConserved(flotation, recipe("copper_cobalt_sulfide_flotation"), result);
        String concentrateId = "copper_cobalt_sulfide_concentrate";
        double concentrateKg = account.producedKg().get(concentrateId);
        var concentrate = producedAssay(result, account, concentrateId, concentrateKg);
        assertTrue(concentrate.fraction("Cu") > depositAssay.fraction("Cu"));
        assertTrue(concentrate.fraction("Co") > depositAssay.fraction("Co"));

        String leachId = "copper_cobalt_sulfide_pressure_leaching";
        var leach = withAssayedFeed(leachId, concentrateId, concentrateKg, concentrate);
        var leached = execute(leach, leachId, 1);
        assertConserved(leach, recipe(leachId), leached);
        var products = leached.industryAccounts().getFirst();
        double consumedConcentrate = Math.min(concentrateKg, recipe(leachId).inputsKg().get(concentrateId));
        assertEquals(consumedConcentrate * concentrate.fraction("Co") * .93,
                products.producedKg().get("refined_cobalt"), 1e-4);

        String cathodeId = "copper_cobalt_cathode_feed";
        double cathodeKg = products.producedKg().get(cathodeId);
        assertEquals(consumedConcentrate * concentrate.fraction("Cu") * .94, cathodeKg, 1e-4);
        String electrowinningId = "copper_cobalt_electrowinning";
        var electrowinning = withAssayedFeed(electrowinningId, cathodeId, cathodeKg,
                producedAssay(leached, products, cathodeId, cathodeKg));
        var electrowon = execute(electrowinning, electrowinningId, 1);
        assertConserved(electrowinning, recipe(electrowinningId), electrowon);
        assertEquals(cathodeKg * 2 / 2.1, electrowon.industryAccounts().getFirst()
                .producedKg().get("refined_copper"), 1e-4);
    }

    private GameState withAssayedFeed(String app, String material, double suppliedKg, OreAssay assay) throws Exception {
        var state = world(app);
        var orders = orders(state);
        var lot = new OreLot(material, "sulfide-deposit", suppliedKg, assay);
        orders.put(material, orders.get(material).withSupply(suppliedKg).withInventory(new OreInventory(List.of(lot))));
        return withOrders(state, orders);
    }

    private void assertConserved(GameState state, IndustryRecipeCatalog.Recipe recipe,
                                 IndustryMarketProcessor.TurnResult result) {
        var account = result.industryAccounts().getFirst();
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        double referenceOutputKg = recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
        double producedKg = account.producedKg().values().stream().mapToDouble(Double::doubleValue).sum();
        double batches = referenceOutputKg <= 0 ? 0 : producedKg / referenceOutputKg;
        for (var source : recipe.inputSources()) {
            var order = state.commercialHubs().getFirst().activeOrders().get(source.materialId());
            var assay = source.source() != ProcessInput.Source.MARKET ? OreAssay.standard(source.materialId())
                    : order.oreInventory().assay(source.materialId(), order.supplyKg());
            assay.elementsKg(source.kgPerBatch() * batches).forEach((e, kg) -> inputs.merge(e, kg, Double::sum));
        }
        var hub = result.hubs().stream().filter(candidate -> candidate.entityId().equals("earth")).findFirst().orElseThrow();
        account.producedKg().forEach((id, kg) -> {
            double sold = account.soldKg().getOrDefault(id, 0.0);
            var order = hub.activeOrders().get(id);
            if (sold > 0 && order != null) order.oreInventory().elementsKg(id, sold)
                    .forEach((e, amount) -> outputs.merge(e, amount, Double::sum));
            double retained = Math.max(0, kg - sold);
            account.oreInventory().elementsKg(id, retained)
                    .forEach((e, amount) -> outputs.merge(e, amount, Double::sum));
        });
        var elements = new HashSet<>(inputs.keySet()); elements.addAll(outputs.keySet());
        elements.forEach(e -> assertEquals(inputs.getOrDefault(e, 0.0), outputs.getOrDefault(e, 0.0),
                1e-4, recipe.applicationId() + "/" + e));
    }

    private OreAssay producedAssay(IndustryMarketProcessor.TurnResult result, IndustryAccount account,
                                   String material, double producedKg) {
        double soldKg = account.soldKg().getOrDefault(material, 0.0);
        double retainedKg = Math.max(0, producedKg - soldKg);
        var retained = account.oreInventory().assay(material, retainedKg);
        if (soldKg <= 0) return retained;
        var hub = result.hubs().stream().filter(candidate -> candidate.entityId().equals("earth")).findFirst().orElseThrow();
        var sold = hub.activeOrders().get(material).oreInventory().assay(material, soldKg);
        return retained.blend(retainedKg, sold, soldKg);
    }

    private GameState world(String app) throws Exception {
        var recipe = recipe(app); var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, existing) -> new MarketOrder(id,
                existing == null ? 0 : existing.supplyKg(), kg * 2 / 30 + 1, 1, 0,
                existing == null ? OreInventory.empty() : existing.oreInventory())));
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
