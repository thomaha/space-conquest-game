package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.economy.MunicipalMaterialPolicy;
import com.spaceconquest.engine.economy.ServiceDeliveryRecord;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TungstenIndustryTest {
    private static final List<String> APPS = List.of("tungsten_ore_extraction", "fatty_acid_collector_synthesis",
            "tungsten_beneficiation", "tungsten_process_water_recovery", "tungsten_alkaline_digestion", "apt_crystallization",
            "apt_calcination", "tungsten_refining", "tungsten_powder_compaction", "tungsten_powder_sintering",
            "tungsten_carbide_synthesis", "cemented_carbide_sintering", "cemented_carbide_zinc_recycling",
            "reclaimed_carbide_sintering", "tungsten_scrap_oxidation");

    @Test void tungstenPowderPartsAndCarbideRoutesConserveElementsAndScaleCapital() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var state = world(app); var recipe = recipe(app); var result = execute(state, app, 1);
            var account = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg,
                    account.producedKg().getOrDefault(id, 0.0), 1e-3, app + "/" + id));
            assertConserved(state, recipe, account);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-3, app);
            assertTrue(account.operatingCashCredits() >= 0, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(recipe, generation.recipe(), app);
            assertEquals(recipe.work().equipment().referenceCrew(), recipe.workersPerBatch(), app);
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(
                    kg * FactorySizing.multiplier(10), generation.size(10).materialsKg().get(id), .01, app));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10),
                    generation.size(10).equipment().getFirst().quantityKg(), .01, app);
            if (recipe.extractsDeposit()) assertEquals(0, result.deposits().getFirst().remainingVolumeKg(), 1e-6);
        }
        assertFalse(recipe("tungsten_refining").inputsKg().containsKey("tungsten_ore"));
        assertFalse(recipe("tungsten_refining").outputsKg().containsKey("refined_iron"));
        assertFalse(recipe("tungsten_refining").outputsKg().containsKey("refined_manganese"));
        assertEquals(100000, recipe("tungsten_refining").outputsKg().get("refined_tungsten"));
        assertEquals(97000, recipe("tungsten_powder_sintering").outputsKg().get("solid_tungsten_parts"));
        assertEquals(108000, OreAssay.standard("ammonium_paratungstate").elementsKg(
                recipe("apt_crystallization").outputsKg().get("ammonium_paratungstate")).get("W"), 1e-5);
        assertEquals(77327.5862068966, OreAssay.standard("tungsten_concentrate").elementsKg(150000).get("W"), 1e-5);
        assertEquals(1000000, List.of("tungsten_alkaline_digestion", "apt_crystallization", "apt_calcination", "tungsten_refining")
                .stream().mapToDouble(id -> recipe(id).work().energyKwhPerBatch()).sum());
        assertEquals(120000, recipe("tungsten_alkaline_digestion").inputsKg().get("caustic_soda"));
        assertFalse(recipe("tungsten_alkaline_digestion").inputsKg().containsKey("soda_ash"));
        var policy = MunicipalMaterialPolicy.load();
        assertEquals("cemented_carbide_scrap", policy.recovery().get("cemented_tungsten_carbide").materialId());
        var geology = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build());
        assertTrue(geology.geologicalDeposits().stream().anyMatch(d -> d.planetId().equals("earth")
                && d.materialId().equals("tungsten_ore") && !d.isDiscovered() && d.remainingVolumeKg() > 0));
    }

    @Test void actualOreAndRecycledWaterRemainPhysical() throws Exception {
        double reference = OreAssay.standard("tungsten_ore").massPercent().get("W");
        for (double factor : List.of(.5, 1.5)) {
            var state = world("tungsten_beneficiation"); var orders = orders(state); var ore = orders.get("tungsten_ore");
            var fractions = new TreeMap<>(OreAssay.standard("tungsten_ore").massPercent());
            fractions.put("W", reference * factor); fractions.put("O", fractions.get("O") + reference * (1 - factor));
            orders.put("tungsten_ore", ore.withInventory(new OreInventory(List.of(new OreLot("tungsten_ore",
                    "actual", ore.supplyKg(), new OreAssay(fractions))))));
            state = withOrders(state, orders); var account = execute(state, "tungsten_beneficiation", 1).industryAccounts().getFirst();
            assertConserved(state, recipe("tungsten_beneficiation"), account);
            assertTrue(AssayProductionTestAssertions.plannedElementKg(state, recipe("tungsten_beneficiation"),
                    account, "tungsten_concentrate", "W") > 0);
        }
        assertEquals(27000000, recipe("tungsten_beneficiation").outputsKg().get("tungsten_process_water"));
        assertFalse(recipe("tungsten_beneficiation").outputsKg().containsKey("purified_water"));
        assertEquals(26730000, recipe("tungsten_process_water_recovery").outputsKg().get("purified_water"));
        assertTrue(execute(withOrders(world("tungsten_process_water_recovery"), Map.of()), "tungsten_process_water_recovery", 1)
                .industryAccounts().getFirst().producedKg().isEmpty());
        var ore = DataModelLoader.loadMaterials().stream().filter(m -> m.id().equals("tungsten_ore")).findFirst().orElseThrow();
        assertEquals(2, ore.depositAssays().size());
    }

    @Test void carbideRecoveryKeepsBinderAndRequiresScrapZincAndEnergy() throws Exception {
        var recycling = execute(world("cemented_carbide_zinc_recycling"), "cemented_carbide_zinc_recycling", 1)
                .industryAccounts().getFirst();
        assertFalse(recycling.producedKg().containsKey("refined_tungsten"));
        assertFalse(recycling.producedKg().containsKey("refined_cobalt"));
        assertEquals(10000, OreAssay.standard("reclaimed_carbide_cobalt_powder").elementsKg(
                recycling.producedKg().get("reclaimed_carbide_cobalt_powder")).get("Co"), 1e-6);
        assertEquals(4900, recycling.producedKg().get("refined_zinc"));
        for (String app : List.of("tungsten_refining", "cemented_carbide_zinc_recycling", "reclaimed_carbide_sintering", "tungsten_scrap_oxidation")) {
            var state = world(app);
            assertTrue(execute(withOrders(state, Map.of()), app, 1).industryAccounts().getFirst().producedKg().isEmpty());
            assertTrue(execute(state, app, 0).industryAccounts().getFirst().producedKg().isEmpty());
        }
        var state = world("cemented_carbide_zinc_recycling"); var orders = orders(state); var zinc = orders.get("refined_zinc");
        orders.put("refined_zinc", zinc.withSupply(zinc.supplyKg() * .25));
        assertEquals(25000, execute(withOrders(state, orders), "cemented_carbide_zinc_recycling", 1)
                .industryAccounts().getFirst().producedKg().get("reclaimed_carbide_cobalt_powder"), 1e-3);
        state = world("tungsten_scrap_oxidation"); orders = orders(state); var scrap = orders.get("tungsten_powder_scrap");
        orders.put("tungsten_powder_scrap", scrap.withInventory(new OreInventory(List.of(new OreLot("tungsten_powder_scrap",
                "carbide", scrap.supplyKg(), OreAssay.standard("cemented_carbide_scrap"))))));
        assertTrue(execute(withOrders(state, orders), "tungsten_scrap_oxidation", 1).industryAccounts().getFirst().producedKg().isEmpty());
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
        var state = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .industrialFacilities(List.of(facility)).geologicalDeposits(deposits)
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e14,
                        recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 10, orders)))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e12)))
                .marketAccounts(List.of(new MarketAccount("hub", 0))).build();
        var neutralServices = ServiceDeliveryRecord.empty("earth")
                .settleAgainstRequirement(0, 0, 0, 0, 0, 1, 1, state.turn());
        return state.toBuilder().businessLedger(state.businessLedger()
                .withServiceDeliveryRecord("earth", neutralServices)).build();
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
