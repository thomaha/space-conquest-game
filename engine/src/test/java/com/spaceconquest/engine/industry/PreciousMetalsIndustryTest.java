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

class PreciousMetalsIndustryTest {
    private static final List<String> APPS = List.of("sodium_cyanide_manufacturing", "activated_carbon_preparation",
            "precious_capture_carbon_regeneration", "gold_mining", "gold_primary_recovery", "gold_refining",
            "silver_ore_mining", "silver_base_metal_co_recovery", "silver_parkes_recovery", "silver_refining",
            "platinum_ore_mining", "pgm_concentration", "pgm_smelting", "zero_g_platinum", "precious_process_water_recovery",
            "precious_contact_manufacturing", "precious_contact_recycling", "pgm_catalyst_manufacturing", "pgm_catalyst_recycling");

    @Test void ownedBillsConserveElementsAndScaleCapitalAcrossEveryStage() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var state = world(app); var recipe = recipe(app); var result = execute(state, app, 1);
            var account = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), .001, app + "/" + id));
            assertConserved(state, recipe, account);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), .001, app);
            assertTrue(account.operatingCashCredits() < 1e12, app);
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

    @Test void actualGradesFiniteLocalDepositsAndPaidInputsBoundRecovery() throws Exception {
        var state = world("pgm_concentration"); var orders = orders(state); var feed = orders.get("platinum_ore");
        var lean = new TreeMap<>(OreAssay.standard("platinum_ore").massPercent());
        double removed = lean.get("Pt") / 2; lean.put("Pt", removed); lean.merge("O", removed, Double::sum);
        orders.put("platinum_ore", feed.withInventory(new OreInventory(List.of(new OreLot("platinum_ore", "lean-Pt", feed.supplyKg(), new OreAssay(lean))))));
        state = withOrders(state, orders); var concentrate = execute(state, "pgm_concentration", 1).industryAccounts().getFirst();
        assertConserved(state, recipe("pgm_concentration"), concentrate);
        assertEquals(54000, elements(concentrate, "pgm_concentrate").get("Pt"), .001);
        assertEquals(72000, elements(concentrate, "pgm_concentrate").get("Pd"), .001);
        state = world("gold_primary_recovery"); orders = orders(state); feed = orders.get("gold_ore");
        var pureHost = new TreeMap<>(OreAssay.standard("gold_ore").massPercent());
        removed = pureHost.remove("Au"); pureHost.merge("O", removed, Double::sum);
        orders.put("gold_ore", feed.withInventory(new OreInventory(List.of(new OreLot("gold_ore", "no-Au", feed.supplyKg(), new OreAssay(pureHost))))));
        state = withOrders(state, orders); var dore = execute(state, "gold_primary_recovery", 1).industryAccounts().getFirst();
        assertConserved(state, recipe("gold_primary_recovery"), dore);
        assertEquals(0, elements(dore, "gold_silver_dore").getOrDefault("Au", 0.0), .001);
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
            assertTrue(policy.sectors().get("infrastructure").basketKg().containsKey(id));
            assertEquals("spent_" + id, policy.recovery().get(id).materialId());
            assertEquals(.8, policy.recovery().get(id).fraction());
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
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        double scale = recipe.inputsKg().isEmpty() ? 1 : account.inputCostsCredits() / recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
        for (var source : recipe.inputSources()) {
            var order = state.commercialHubs().getFirst().activeOrders().get(source.materialId());
            var assay = source.source() != ProcessInput.Source.MARKET ? OreAssay.standard(source.materialId())
                    : order.oreInventory().assay(source.materialId(), order.supplyKg());
            assay.elementsKg(source.kgPerBatch() * scale).forEach((e, kg) -> inputs.merge(e, kg, Double::sum));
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
