package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConstructionMineralsTest {
    private static final List<String> APPS = List.of("cement_clay_quarrying", "gypsum_quarrying",
            "construction_aggregate_quarrying", "cement_clinker_production", "cement_grinding",
            "precast_concrete_manufacturing", "gypsum_calcination", "gypsum_casting");

    @Test void thermalCoalMiningUsesItsOwnFiniteLocalDeposit() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        var state = world("thermal_coal_mining");
        var source = recipe("thermal_coal_mining").inputSources().getFirst();
        assertEquals("thermal_coal", source.materialId());
        assertEquals(1, ProcessInput.maximumBatches(state, "earth", List.of(source), state.geologicalDeposits()), 1e-6);
        assertEquals(0, ProcessInput.maximumBatches(state, "moon", List.of(source), state.geologicalDeposits()), 1e-6);
        assertTrue(recipe("cement_clinker_production").inputsKg().containsKey("thermal_coal"));
        assertTrue(recipe("magnesium_refining").inputsKg().containsKey("thermal_coal"));
        assertTrue(recipe("nickel_process_steam_generation").inputsKg().containsKey("thermal_coal"));
        assertTrue(recipe("coke_production").inputsKg().containsKey("metallurgical_coal"));
        assertTrue(recipe("coal_direct_reduced_iron").inputsKg().containsKey("metallurgical_coal"));
    }

    @Test void constructionMineralsConserveMassAndRequirePhysicalGradesFuelAndBinder() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var recipe = recipe(app); var state = world(app); var result = execute(state, app);
            var account = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), 1e-4, app + "/" + id));
            assertConserved(state, IndustryRecipeCatalog.forFacility(state, state.industrialFacilities().getFirst()), account);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-4, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(recipe.workersPerBatch(), generation.recipe().work().equipment().referenceCrew(), app);
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10), generation.size(10).materialsKg().get(id), 1e-3));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10),
                    generation.size(10).equipment().getFirst().quantityKg(), 1e-3);
            assertFalse(recipe.factory().permitsGravity(0), app);
            if (recipe.extractsDeposit()) assertEquals(0, result.deposits().getFirst().remainingVolumeKg(), 1e-6);
        }
        assertEquals(20000000, DevelopmentKnowledge.definition("cement_clinker_production").generation(1).size(1).materialsKg().get("precast_concrete"));
        assertFalse(DevelopmentKnowledge.definition("precast_concrete_manufacturing").generation(1).size(1).materialsKg().containsKey("precast_concrete"));
        verifyShortagesAndAssays();
        var opening = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        for (String app : APPS) {
            var facility = opening.industrialFacilities().stream().filter(f -> f.id().startsWith("opening:terran_confederation:") && f.applicationId().equals(app)).findFirst().orElseThrow();
            assertTrue(DevelopedFactory.canOperate(opening, facility), app);
            var hub = opening.commercialHubs().stream().filter(h -> h.entityId().equals(facility.planetId())).findFirst().orElseThrow();
            recipe(app).inputsKg().keySet().forEach(id -> assertTrue(hub.activeOrders().get(id).supplyKg() > 0, app + "/" + id));
        }
    }

    private void verifyShortagesAndAssays() throws Exception {
        var kiln = world("cement_clinker_production"); var orders = orders(kiln);
        var fuel = orders.get("thermal_coal"); orders.put(fuel.resourceId(), fuel.withSupply(fuel.supplyKg() * .25));
        var limited = execute(withOrders(kiln, orders), "cement_clinker_production");
        assertEquals(250000, limited.industryAccounts().getFirst().producedKg().get("cement_clinker"), 1e-4);
        assertEquals(15000, limited.productionEnergyKwh().get("earth"), 1e-4);
        double expectedInputBill = recipe("cement_clinker_production").inputsKg().entrySet().stream()
                .mapToDouble(input -> input.getValue() * .25
                        * com.spaceconquest.engine.market.MarketHubPricing.buyerPrice(
                                kiln.commercialHubs().getFirst(), kiln.commercialHubs().getFirst().activeOrders()
                                        .get(input.getKey()).pricePerKg()))
                .sum();
        assertEquals(expectedInputBill, limited.industryAccounts().getFirst().inputCostsCredits(), 1e-4);
        orders = orders(kiln); orders.remove("oxygen_gas");
        var atmosphericOxygen = execute(withOrders(kiln, orders), "cement_clinker_production").industryAccounts().getFirst();
        assertEquals(1000000, atmosphericOxygen.producedKg().get("cement_clinker"), 1e-4,
                "The kiln draws combustion oxygen from the breathable atmosphere, not market stock.");
        orders = orders(kiln); var limestone = orders.get("limestone");
        orders.put("limestone", limestone.withInventory(new OreInventory(List.of(new OreLot("limestone", "impure", limestone.supplyKg(),
                new OreAssay(Map.of("Ca", 30.0, "C", 9.0, "O", 36.0, "Si", 25.0)))))));
        var impure = withOrders(kiln, orders); var recovered = execute(impure, "cement_clinker_production").industryAccounts().getFirst();
        assertEquals(750000, recovered.producedKg().get("cement_clinker"), 1e-4);
        assertTrue(recovered.refineryState().latestReceipt().residue().elementsKg().get("Si") > 100000);
        assertConserved(impure, IndustryRecipeCatalog.forFacility(impure, impure.industrialFacilities().getFirst()), recovered);
        var concrete = world("precast_concrete_manufacturing"); orders = orders(concrete); orders.remove("cement");
        orders.put("limestone", new MarketOrder("limestone", 1000000, 0, 1, 0));
        assertTrue(execute(withOrders(concrete, orders), "precast_concrete_manufacturing").industryAccounts().getFirst().producedKg().isEmpty());
    }

    private void assertConserved(GameState state, IndustryRecipeCatalog.Recipe recipe, IndustryAccount account) {
        if (recipe.assayProcess() != null) {
            AssayProductionTestAssertions.assertMatchesDeclaredPlan(state, recipe, account);
            return;
        }
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        for (var source : recipe.inputSources()) {
            var order = state.commercialHubs().getFirst().activeOrders().get(source.materialId());
            var assay = source.source() == ProcessInput.Source.MARKET
                    ? order.oreInventory().assay(source.materialId(), order.supplyKg())
                    : OreAssay.standard(source.materialId());
            assay.elementsKg(source.kgPerBatch()).forEach((element, kg) -> inputs.merge(element, kg, Double::sum));
        }
        account.producedKg().forEach((id, kg) -> OreAssay.standard(id).elementsKg(kg).forEach((element, amount) -> outputs.merge(element, amount, Double::sum)));
        if (account.refineryState().latestReceipt() != null) account.refineryState().latestReceipt().residue().elementsKg()
                .forEach((element, kg) -> outputs.merge(element, kg, Double::sum));
        var elements = new HashSet<>(inputs.keySet()); elements.addAll(outputs.keySet());
        elements.forEach(e -> assertEquals(inputs.getOrDefault(e, 0.0), outputs.getOrDefault(e, 0.0), 1e-4, recipe.applicationId() + "/" + e));
    }

    private GameState world(String app) throws Exception {
        var recipe = recipe(app); var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        recipe.inputSources().stream().filter(source -> source.source() == ProcessInput.Source.MARKET)
                .forEach(source -> orders.putIfAbsent(source.materialId(),
                        new MarketOrder(source.materialId(), source.kgPerBatch(), 0, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        var known = new ArrayList<>(APPS); known.addAll(List.of(app, "electricity", "industrial_production"));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", app, "owner", IndustrialFacility.PUBLIC_STATE,
                1, 1000, recipe.work().equipment().operatorProfession(), false, 0));
        var deposits = recipe.inputSources().stream().filter(i -> i.source() == ProcessInput.Source.DEPOSIT)
                .map(i -> new GeologicalDeposit(i.materialId(), "earth", i.materialId(), i.kgPerBatch(), i.kgPerBatch(), 1, true, "owner")).toList();
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner)).industrialFacilities(List.of(facility))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e14, recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 10, orders)))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e12))).geologicalDeposits(deposits)
                .businessLedger(com.spaceconquest.engine.economy.BusinessLedger.empty().withServiceDeliveryRecord("earth",
                        com.spaceconquest.engine.economy.ServiceDeliveryRecord.empty("earth")
                                .settle(0, 0, 0, 0, 1, 1, 0, 1)))
                .marketAccounts(List.of(new MarketAccount("hub", 0))).build();
    }

    private Map<String, MarketOrder> orders(GameState state) { return new TreeMap<>(state.commercialHubs().getFirst().activeOrders()); }
    private GameState withOrders(GameState state, Map<String, MarketOrder> orders) {
        var hub = state.commercialHubs().getFirst();
        return state.withCommercialHubs(List.of(hub.withInventory(state.turn(), orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
    }
    private IndustryMarketProcessor.TurnResult execute(GameState state, String app) {
        return new IndustryMarketProcessor().process(state, Map.of("factory", 1000), Map.of(), Map.of("factory", 1000),
                Map.of("factory", new ProductionWork.EnergyBudget(recipe(app).work().energyKwhPerBatch(), 0)));
    }
    private IndustryRecipeCatalog.Recipe recipe(String app) { return IndustryRecipeCatalog.find(app); }
}
