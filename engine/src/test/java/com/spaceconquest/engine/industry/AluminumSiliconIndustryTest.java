package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AluminumSiliconIndustryTest {
    private static final List<String> APPS = List.of("aluminum_ore_mining", "bayer_alumina_refining", "aluminum_refining",
            "aluminum_scrap_refining", "rock_salt_mining", "caustic_soda_production", "anode_carbon_feedstocks",
            "carbon_anode_manufacturing", "fluoride_recovery", "cryolite_synthesis", "hydrogen_chloride_synthesis",
            "quartz_rock_mining", "wood_chip_preparation", "silicon_refining", "polysilicon_refining");

    @Test void completeRoutesConserveElementsAndUseActualInputsEnergyGradesAndOpeningSupply() throws Exception {
        var materials = DataModelLoader.loadMaterials();
        com.spaceconquest.engine.technology.DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), materials);
        var results = new HashMap<String, IndustryAccount>();
        for (String app : APPS) {
            var recipe = recipe(app); var state = world(app); var executed = execute(state, app); var account = executed.industryAccounts().getFirst();
            results.put(app, account);
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), 1e-4, app + "/" + id));
            assertConserved(recipe, account);
            assertEquals(recipe.work().energyKwhPerBatch(), executed.productionEnergyKwh().get("earth"), 1e-4, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(1000, generation.recipe().work().equipment().referenceCrew());
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10), generation.size(10).materialsKg().get(id), 1e-3));
        }
        assertEquals(172000, results.get("bayer_alumina_refining").refineryState().storedKg(), 1e-3);
        assertEquals(17000, results.get("aluminum_refining").refineryState().storedKg(), 1e-3);
        assertEquals(8000, results.get("aluminum_scrap_refining").refineryState().storedKg(), 1e-3);
        assertEquals(21100, results.get("polysilicon_refining").refineryState().storedKg(), 1e-3);
        assertEquals(1450000, recipe("aluminum_refining").work().energyKwhPerBatch());
        assertEquals(7000000 + 1.2 * 1200000, recipe("polysilicon_refining").work().energyKwhPerBatch()
                + 1.2 * recipe("silicon_refining").work().energyKwhPerBatch());
        assertFalse(recipe("silicon_refining").outputsKg().containsKey("silicon"));
        assertEquals(200000, DevelopmentKnowledge.definition("polysilicon_refining").generation(1).size(1).materialsKg().get("hydrochloric_acid"));
        assertEquals(1000, recipe("polysilicon_refining").inputsKg().get("hydrochloric_acid"));
        verifyAssaysAndPartialProduction();
        var rules = DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream())
                .filter(a -> a.hullTechnology() != null && a.hullTechnology().baseline()).findFirst().orElseThrow().hullTechnology().retirementTechnology();
        assertEquals(Map.of("aluminum_scrap", 100000.0), rules.recoveredHardware(Map.of("refined_aluminum", 100000.0)));
        var opening = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        for (String app : List.of("bayer_alumina_refining", "aluminum_refining", "silicon_refining", "polysilicon_refining", "cryolite_synthesis")) {
            var facility = opening.industrialFacilities().stream().filter(f -> f.id().startsWith("opening:terran_confederation:") && f.applicationId().equals(app)).findFirst().orElseThrow();
            assertTrue(DevelopedFactory.canOperate(opening, facility), app);
            var hub = opening.commercialHubs().stream().filter(h -> h.entityId().equals(facility.planetId())).findFirst().orElseThrow();
            for (String id : recipe(app).inputsKg().keySet()) assertTrue(hub.activeOrders().get(id).supplyKg() > 0, app + "/" + id);
        }
    }

    private void verifyAssaysAndPartialProduction() throws Exception {
        var bayer = world("bayer_alumina_refining");
        var richer = new OreAssay(Map.of("Al", 30.0, "Fe", 8.0, "Si", 4.0, "H", 5.0, "O", 53.0));
        var order = bayer.commercialHubs().getFirst().activeOrders().get("aluminum_ore");
        var orders = new HashMap<>(bayer.commercialHubs().getFirst().activeOrders());
        orders.put("aluminum_ore", order.withInventory(new OreInventory(List.of(new OreLot("aluminum_ore", "richer", order.supplyKg(), richer)))));
        bayer = withOrders(bayer, orders);
        var planned = RefineryProcess.plan(bayer, bayer.industrialFacilities().getFirst(), RefineryState.empty());
        assertEquals(240000, planned.recipe().outputsKg().get("alumina"), 1e-5);
        var hall = world("aluminum_refining"); var hallOrders = new HashMap<>(hall.commercialHubs().getFirst().activeOrders());
        var anodes = hallOrders.get("carbon_anodes"); hallOrders.put("carbon_anodes", anodes.withSupply(anodes.supplyKg() * .25));
        hall = withOrders(hall, hallOrders); var partial = execute(hall, "aluminum_refining");
        assertEquals(25000, partial.industryAccounts().getFirst().producedKg().get("refined_aluminum"), 1e-5);
        assertEquals(1450000 * .25, partial.productionEnergyKwh().get("earth"), 1e-5);
        assertEquals(recipe("aluminum_refining").inputsKg().values().stream().mapToDouble(Double::doubleValue).sum() * .25,
                partial.industryAccounts().getFirst().inputCostsCredits(), 1e-5);
        var absent = new HashMap<>(hallOrders); absent.remove("alumina"); absent.put("aluminum_ore", new MarketOrder("aluminum_ore", 450000, 0, 1, 0));
        assertTrue(execute(withOrders(hall, absent), "aluminum_refining").industryAccounts().getFirst().producedKg().isEmpty());
        var poly = world("polysilicon_refining"); var polyOrders = new HashMap<>(poly.commercialHubs().getFirst().activeOrders());
        var mg = polyOrders.get("metallurgical_silicon");
        polyOrders.put(mg.resourceId(), mg.withInventory(new OreInventory(List.of(new OreLot(mg.resourceId(), "contaminated", mg.supplyKg(),
                new OreAssay(Map.of("Si", 99.0, "Fe", 1.0)))))));
        poly = withOrders(poly, polyOrders); var result = execute(poly, "polysilicon_refining").industryAccounts().getFirst();
        assertEquals(99000, result.producedKg().get("silicon"), 1e-5);
        assertEquals(1200, result.refineryState().latestReceipt().residue().elementsKg().get("Fe"), 1e-5);
    }

    private void assertConserved(IndustryRecipeCatalog.Recipe recipe, IndustryAccount account) {
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        for (var source : recipe.inputSources()) OreAssay.standard(source.materialId()).elementsKg(source.kgPerBatch())
                .forEach((element, kg) -> inputs.merge(element, kg, Double::sum));
        account.producedKg().forEach((id, kg) -> OreAssay.standard(id).elementsKg(kg).forEach((element, amount) -> outputs.merge(element, amount, Double::sum)));
        if (account.refineryState().latestReceipt() != null) account.refineryState().latestReceipt().residue().elementsKg()
                .forEach((element, kg) -> outputs.merge(element, kg, Double::sum));
        var elements = new HashSet<>(inputs.keySet()); elements.addAll(outputs.keySet());
        elements.forEach(e -> assertEquals(inputs.getOrDefault(e, 0.0), outputs.getOrDefault(e, 0.0), 1e-4, recipe.applicationId() + "/" + e));
    }
    private GameState world(String app) throws Exception {
        var recipe = recipe(app); var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, 0, kg, 1, 0)));
        var known = new ArrayList<>(APPS); known.addAll(List.of("electricity", "industrial_production", "hydrogen_fluoride_production",
                "fluorite_extraction", "sulfuric_acid_production"));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", app, "owner", IndustrialFacility.PUBLIC_STATE,
                1, 1000, recipe.work().equipment().operatorProfession(), false, 0));
        var deposits = recipe.inputSources().stream().filter(i -> i.source() == ProcessInput.Source.DEPOSIT)
                .map(i -> new GeologicalDeposit(i.materialId(), "earth", i.materialId(), i.kgPerBatch(), i.kgPerBatch(), 1, true, "owner")).toList();
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner)).industrialFacilities(List.of(facility))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e14, recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 10, orders)))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e12))).geologicalDeposits(deposits)
                .marketAccounts(List.of(new MarketAccount("hub", 0))).build();
    }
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
