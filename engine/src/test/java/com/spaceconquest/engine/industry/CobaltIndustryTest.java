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

class CobaltIndustryTest {
    private static final List<String> APPS = List.of("copper_cobalt_mining", "copper_cobalt_concentration",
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
        assertTrue(policy.sectors().get("health").basketKg().containsKey("lco_electrode_assemblies"));
        assertEquals("spent_lco_electrodes", policy.recovery().get("lco_electrode_assemblies").materialId());
        var geology = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build());
        assertTrue(geology.geologicalDeposits().stream().anyMatch(d -> d.planetId().equals("earth")
                && d.materialId().equals("copper_cobalt_ore") && d.remainingVolumeKg() > 0 && !d.isDiscovered()));
    }

    @Test void variableOrePreservesCoProductsAndRecoveryRequiresPhysicalScrapChemicalsAndEnergy() throws Exception {
        for (double grade : List.of(.125, .375)) {
            var state = world("copper_cobalt_concentration"); var orders = orders(state); var feed = orders.get("copper_cobalt_ore");
            var fractions = new TreeMap<>(OreAssay.standard("copper_cobalt_ore").massPercent());
            fractions.put("Co", grade); fractions.put("O", fractions.get("O") + .25 - grade);
            orders.put("copper_cobalt_ore", feed.withInventory(new OreInventory(List.of(new OreLot("copper_cobalt_ore",
                    "actual", feed.supplyKg(), new OreAssay(fractions))))));
            state = withOrders(state, orders); var account = execute(state, "copper_cobalt_concentration", 1).industryAccounts().getFirst();
            assertConserved(state, recipe("copper_cobalt_concentration"), account);
            double kg = account.producedKg().get("copper_cobalt_concentrate");
            var assay = account.oreInventory().assay("copper_cobalt_concentrate", kg);
            // Routing keeps an actual concentrate assay rather than upgrading lean ore to the standard grade.
            assertTrue(assay.elementsKg(kg).get("Co") <= 50000000 * grade / 100);
            var leach = world("copper_cobalt_leaching"); var leachOrders = orders(leach); var concentrate = leachOrders.get("copper_cobalt_concentrate");
            leachOrders.put("copper_cobalt_concentrate", concentrate.withInventory(new OreInventory(List.of(new OreLot(
                    "copper_cobalt_concentrate", "actual", concentrate.supplyKg(), assay)))));
            leach = withOrders(leach, leachOrders); var recovered = execute(leach, "copper_cobalt_leaching", 1).industryAccounts().getFirst();
            assertConserved(leach, recipe("copper_cobalt_leaching"), recovered);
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
