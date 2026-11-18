package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AluminumSiliconIndustryTest {
    private static final List<String> APPS = List.of("aluminum_ore_mining", "bayer_alumina_refining", "aluminum_refining",
            "aluminum_scrap_refining", "rock_salt_mining", "caustic_soda_production", "anode_carbon_feedstocks",
            "carbon_anode_manufacturing", "fluoride_recovery", "cryolite_synthesis", "hydrogen_chloride_synthesis",
            "carbon_monoxide_methanol_synthesis",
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

    @Test void competingChipConsumersSettleAgainstOneSharedLocalStockpile() throws Exception {
        var silicon = recipe("silicon_refining");
        var pulp = recipe("cellulose_pulp_preparation");
        var technologies = DataModelLoader.loadTechnologies();
        var known = new ArrayList<String>();
        technologies.forEach(technology -> {
            known.add(technology.id());
            technology.applications().forEach(application -> known.add(application.id()));
        });
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0,
                List.of("sol"), List.of(), Map.of(), known, List.of());
        var siliconPlant = ScenarioFactoryAssets.commission(new IndustrialFacility("silicon", "earth",
                silicon.applicationId(), owner.id(), IndustrialFacility.PUBLIC_STATE, 1, 1_000,
                "industrial_worker", false, 0));
        var pulpPlant = ScenarioFactoryAssets.commission(new IndustrialFacility("pulp", "earth",
                pulp.applicationId(), owner.id(), IndustrialFacility.PUBLIC_STATE, 1, 1_000,
                "industrial_worker", false, 0));
        var orders = new TreeMap<String, MarketOrder>();
        for (var recipe : List.of(silicon, pulp)) {
            recipe.inputsKg().forEach((id, kg) -> orders.put(id,
                    new MarketOrder(id, id.equals("wood_chips") ? 40_000 : kg,
                            id.equals("wood_chips") ? 80_000 : 0, 1, 0)));
            recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                    ? new MarketOrder(id, 0, kg, 1, 0)
                    : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                            old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
            recipe.outputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, 0, kg, 1, 0)));
        }
        double stored = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        var hub = new CommercialHub("hub", "earth", 0, 1e9, stored, 10, orders);
        var state = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .industrialFacilities(List.of(siliconPlant, pulpPlant)).commercialHubs(List.of(hub))
                .industryAccounts(List.of(IndustryAccount.empty("silicon").withOperatingCash(1e12),
                        IndustryAccount.empty("pulp").withOperatingCash(1e12)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e12))).build();
        var result = new IndustryMarketProcessor().process(state, Map.of("silicon", 1_000, "pulp", 1_000),
                Map.of(), Map.of("silicon", 1_000, "pulp", 1_000),
                Map.of("silicon", new ProductionWork.EnergyBudget(silicon.work().energyKwhPerBatch(), 0),
                        "pulp", new ProductionWork.EnergyBudget(pulp.work().energyKwhPerBatch(), 0)));

        var siliconAccount = result.industryAccounts().stream().filter(account -> account.facilityId().equals("silicon"))
                .findFirst().orElseThrow();
        var pulpAccount = result.industryAccounts().stream().filter(account -> account.facilityId().equals("pulp"))
                .findFirst().orElseThrow();
        assertTrue(siliconAccount.producedKg().getOrDefault("metallurgical_silicon", 0.0) > 0);
        assertTrue(pulpAccount.producedKg().isEmpty(), "Pulp processing must not reuse chips already purchased by silicon refining");
        assertEquals(0, result.hubs().getFirst().activeOrders().get("wood_chips").supplyKg(), 1e-6);
        assertEquals(1, result.hubs().getFirst().activeOrders().get("wood_chips").pricePerKg(), 1e-9,
                "The posted price should not change during same-day settlement");

        var reversedState = state.toBuilder().industrialFacilities(List.of(pulpPlant, siliconPlant)).build();
        var reversed = new IndustryMarketProcessor().process(reversedState, Map.of("silicon", 1_000, "pulp", 1_000),
                Map.of(), Map.of("silicon", 1_000, "pulp", 1_000),
                Map.of("silicon", new ProductionWork.EnergyBudget(silicon.work().energyKwhPerBatch(), 0),
                        "pulp", new ProductionWork.EnergyBudget(pulp.work().energyKwhPerBatch(), 0)));
        var reversedSilicon = reversed.industryAccounts().stream()
                .filter(account -> account.facilityId().equals("silicon")).findFirst().orElseThrow();
        var reversedPulp = reversed.industryAccounts().stream()
                .filter(account -> account.facilityId().equals("pulp")).findFirst().orElseThrow();
        assertTrue(reversedPulp.producedKg().getOrDefault("cellulose_pulp", 0.0) > 0);
        assertTrue(reversedSilicon.producedKg().isEmpty(), "The later purchase request cannot reuse stock already sold");
        assertEquals(1, reversed.hubs().getFirst().activeOrders().get("wood_chips").pricePerKg(), 1e-9,
                "The posted price remains fixed for the full daily clearing pass");

        var dayTwoHub = new MarketProcessor().updateHub(result.hubs().getFirst());
        var dayTwoChips = dayTwoHub.activeOrders().get("wood_chips");
        double target = new MarketProcessor().calculateSpotPrice(
                MarketProcessor.basePricePerKg("wood_chips"), 0, 80_000);
        double onceAdjustedPrice = com.spaceconquest.engine.market.SupplyPricingPolicy.current()
                .adjustMarketPrice(1, target);
        assertEquals(0, dayTwoChips.supplyKg(), 1e-6);
        assertEquals(80_000, dayTwoChips.demandKg(), 1e-6);
        assertEquals(onceAdjustedPrice, dayTwoChips.pricePerKg(), 1e-9,
                "The next day's update should adjust the posted price exactly once against the remaining shortage");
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
        assertTrue(partial.industryAccounts().getFirst().inputCostsCredits() > 0);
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
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        recipe.outputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, 0, kg, 1, 0)));
        var known = new ArrayList<>(APPS); known.addAll(List.of("electricity", "industrial_production", "pyro_iron_smelting", "hydrogen_fluoride_production",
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
