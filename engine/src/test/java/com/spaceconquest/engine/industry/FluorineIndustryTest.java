package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FluorineIndustryTest {
    private static final List<String> APPS = List.of("hydrogen_fluoride_production", "cryolite_synthesis",
            "fluorosilicic_acid_recovery", "potassium_fluoride_preparation", "fluorine_gas_electrolysis",
            "fluorochemical_anhydrite_conditioning");

    @Test void paidRoutesConserveElementsRetainResidueAndUseSizeScaledApplicationCapital() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var state = world(app); var recipe = IndustryRecipeCatalog.find(app); var end = execute(state, 1);
            var account = end.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, account.producedKg().getOrDefault(id, 0.0), 1e-5, app + "/" + id));
            assertEquals(recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), account.inputCostsCredits(), 1e-5);
            assertEquals(recipe.work().energyKwhPerBatch(), end.productionEnergyKwh().get("earth"), 1e-5);
            assertConserved(state, end);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10), generation.size(10).materialsKg().get(id), 1e-3));
            assertFalse(generation.size(1).equipment().isEmpty());
            assertFalse(generation.researchRequirements().isEmpty());
        }
        assertEquals(100000, IndustryRecipeCatalog.find("hydrogen_fluoride_production").outputsKg().get("hydrogen_fluoride") * .95, 1e-6);
        assertEquals(100000.0 * 60 / 114, IndustryRecipeCatalog.find("fluorosilicic_acid_recovery").outputsKg().get("precipitated_silica"), 1e-6);
        assertEquals(400000, DevelopmentKnowledge.definition("fluorosilicic_acid_recovery").generation(1).size(1).materialsKg().get("sulfuric_acid"));
        assertEquals(2000, IndustryRecipeCatalog.find("fluorosilicic_acid_recovery").inputsKg().get("sulfuric_acid"));
        assertEquals(10000, DevelopmentKnowledge.definition("fluorine_gas_electrolysis").generation(1).size(1).materialsKg().get("potassium_fluoride"));
        assertEquals(200, IndustryRecipeCatalog.find("fluorine_gas_electrolysis").inputsKg().get("potassium_fluoride"));
    }

    @Test void lowGradeFluoriteCannotCreateReferenceFluorineAndMissingInputsResearchOrPowerStopWork() throws Exception {
        var state = world("hydrogen_fluoride_production"); var hub = state.commercialHubs().getFirst();
        var orders = new HashMap<>(hub.activeOrders()); var ore = orders.get("fluorite");
        orders.put("fluorite", ore.withInventory(new OreInventory(List.of(new OreLot("fluorite", "lean", ore.supplyKg(),
                new OreAssay(Map.of("Ca", 25.64102564102564, "F", 24.35897435897436, "Si", 25.0, "O", 25.0)))))));
        var lean = state.withCommercialHubs(List.of(hub.withInventory(0, hub.currentStoredWeightKg(), orders)));
        var recovered = execute(lean, 1);
        assertEquals(50000, recovered.industryAccounts().getFirst().producedKg().get("hydrogen_fluoride") * .95, 1e-5);
        assertConserved(lean, recovered);
        assertEquals(25000, execute(state, .25).industryAccounts().getFirst().producedKg().get("hydrogen_fluoride") * .95, 1e-5);
        assertTrue(execute(state, 0).industryAccounts().getFirst().producedKg().isEmpty());
        orders.remove("sulfuric_acid");
        assertTrue(execute(state.withCommercialHubs(List.of(hub.withInventory(0, ore.supplyKg(), orders))), 1)
                .industryAccounts().getFirst().producedKg().isEmpty());
        var owner = state.empires().getFirst();
        var locked = new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), owner.treasuryCredits(), 0,
                owner.controlledSystemIds(), owner.ministries(), owner.systemGovernorAssignments(), List.of("electricity", "industrial_production"), List.of());
        assertTrue(execute(state.withEmpires(List.of(locked)), 1).industryAccounts().getFirst().producedKg().isEmpty());
        var noCash = state.withIndustryAccounts(List.of(IndustryAccount.empty("factory")));
        assertTrue(execute(noCash, 1).industryAccounts().getFirst().producedKg().isEmpty());
        var noFsa = world("fluorosilicic_acid_recovery"); var fsaHub = noFsa.commercialHubs().getFirst();
        var missing = new HashMap<>(fsaHub.activeOrders()); missing.remove("fluorosilicic_acid");
        assertTrue(execute(noFsa.withCommercialHubs(List.of(fsaHub.withInventory(0, 34000, missing))), 1)
                .industryAccounts().getFirst().producedKg().isEmpty());
    }

    @Test void contemporaryCryoliteHasAnIndependentFiniteFluorsparChainWithoutElementalGasOrFsaGrants() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var local = state.industrialFacilities().stream().filter(f -> f.id().startsWith("opening:terran_confederation:")).toList();
        for (String app : List.of("fluorite_extraction", "hydrogen_fluoride_production", "cryolite_synthesis")) {
            var factory = local.stream().filter(f -> f.applicationId().equals(app)).findFirst().orElseThrow();
            assertTrue(DevelopedFactory.canOperate(state, factory), app);
            assertTrue(state.industryAccounts().stream().anyMatch(a -> a.facilityId().equals(factory.id()) && a.operatingCashCredits() > 0));
        }
        assertFalse(local.stream().anyMatch(f -> f.applicationId().equals("fluoride_recovery") || f.applicationId().equals("fluorine_gas_electrolysis")));
        var recipe = IndustryRecipeCatalog.find("cryolite_synthesis");
        assertEquals(Set.of("hydrogen_fluoride", "alumina", "caustic_soda"), recipe.inputsKg().keySet());
        assertTrue(state.geologicalDeposits().stream().anyMatch(d -> d.id().startsWith("opening:") && d.materialId().equals("fluorite") && d.remainingVolumeKg() > 0));
        var owner = state.empires().stream().filter(e -> e.id().equals("terran_confederation")).findFirst().orElseThrow();
        assertFalse(owner.unlockedTechIds().contains("fluorine_gas_electrolysis"));
        assertFalse(owner.unlockedTechIds().contains("fluorosilicic_acid_recovery"));
    }

    private GameState world(String app) throws Exception {
        var known = new ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(t -> { known.add(t.id()); t.applications().forEach(a -> known.add(a.id())); });
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var factory = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", app, "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 1000, "industrial_worker", false, 0));
        var recipe = IndustryRecipeCatalog.find(app); var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, 0, kg, 1, 0)));
        double stock = recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner)).industrialFacilities(List.of(factory))
                .industryAccounts(List.of(IndustryAccount.empty(factory.id()).withOperatingCash(1e12)))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e12, stock, 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 0))).build();
    }

    private IndustryMarketProcessor.TurnResult execute(GameState state, double energyFraction) {
        var recipe = IndustryRecipeCatalog.find(state.industrialFacilities().getFirst().applicationId());
        return new IndustryMarketProcessor().process(state, Map.of("factory", 1000), Map.of(), Map.of("factory", 1000),
                Map.of("factory", new ProductionWork.EnergyBudget(recipe.work().energyKwhPerBatch() * energyFraction, 0)));
    }

    private void assertConserved(GameState state, IndustryMarketProcessor.TurnResult end) {
        var input = new TreeMap<String, Double>(); var output = new TreeMap<String, Double>();
        var first = state.commercialHubs().getFirst(); var last = end.hubs().getFirst();
        first.activeOrders().forEach((id, order) -> {
            double used = order.supplyKg() - last.activeOrders().getOrDefault(id, order).supplyKg();
            if (used > 0) order.oreInventory().assay(id, order.supplyKg()).elementsKg(used).forEach((e, kg) -> input.merge(e, kg, Double::sum));
        });
        var account = end.industryAccounts().getFirst();
        account.producedKg().forEach((id, kg) -> {
            account.oreInventory().elementsKg(id, account.unsoldStockKg().getOrDefault(id, 0.0))
                    .forEach((e, mass) -> output.merge(e, mass, Double::sum));
            var sold = last.activeOrders().get(id);
            if (sold != null) sold.oreInventory().elementsKg(id, sold.supplyKg()).forEach((e, mass) -> output.merge(e, mass, Double::sum));
        });
        var elements = new HashSet<>(input.keySet()); elements.addAll(output.keySet());
        elements.forEach(e -> assertEquals(input.getOrDefault(e, 0.0), output.getOrDefault(e, 0.0), 1e-4, e));
    }
}
