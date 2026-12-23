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

class MagnesiumIndustryTest {
    private static final List<String> APPS = List.of("fluorite_extraction", "magnesium_brine_extraction",
            "ferrosilicon_75_blending", "magnesium_dolomite_calcination", "magnesium_refining",
            "magnesium_lime_calcination", "magnesium_brine_precipitation", "magnesium_chloride_preparation",
            "magnesium_chloride_electrolysis", "magnesium_magnesite_calcination", "magnesia_chlorination",
            "magnesium_scrap_remelting", "aluminum_magnesium_alloying", "aluminum_magnesium_remelting");

    @Test void paidRoutesConserveElementsAndScaleApplicationOwnedCapital() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var state = world(app); var recipe = recipe(app); var result = execute(state, app, 1);
            var account = result.industryAccounts().getFirst();
            double batches = productionBatches(state, recipe, account);
            assertTrue(batches > 0, app + " should produce some output");
            recipe.outputsKg().forEach((id, kg) -> assertTrue(Math.abs(Math.round(kg * batches)
                            - Math.round(account.producedKg().getOrDefault(id, 0.0))) <= 1,
                    app + "/" + id));
            assertConserved(state, recipe, account);
            assertTrue(Math.abs(Math.round(recipe.work().energyKwhPerBatch() * batches)
                    - Math.round(result.productionEnergyKwh().get("earth"))) <= 1, app);
            assertTrue(account.operatingCashCredits() >= 0, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(recipe, generation.recipe(), app);
            assertEquals(1000, recipe.work().equipment().referenceCrew(), app);
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(
                    Math.round(kg * FactorySizing.multiplier(10)),
                    Math.round(generation.size(10).materialsKg().get(id)), app));
            assertEquals(Math.round(generation.size(1).equipment().getFirst().quantityKg()
                            * FactorySizing.multiplier(10)),
                    Math.round(generation.size(10).equipment().getFirst().quantityKg()), app);
            if (recipe.extractsDeposit()) {
                String depositMaterial = recipe.inputSources().stream()
                        .filter(source -> source.source() == ProcessInput.Source.DEPOSIT)
                        .map(ProcessInput::materialId).findFirst().orElseThrow();
                var initialDeposit = state.geologicalDeposits().stream()
                        .filter(deposit -> deposit.materialId().equals(depositMaterial)).findFirst().orElseThrow();
                double remainingKg = result.deposits().stream()
                        .filter(deposit -> deposit.id().equals(initialDeposit.id()))
                        .mapToDouble(GeologicalDeposit::remainingVolumeKg).findFirst().orElse(0.0);
                assertTrue(remainingKg <= initialDeposit.remainingVolumeKg(), app);
            }
        }
        assertEquals(1400000, recipe("magnesium_dolomite_calcination").work().energyKwhPerBatch()
                + recipe("magnesium_refining").work().energyKwhPerBatch());
        double electrolyticEnergy = List.of("magnesium_brine_extraction", "magnesium_lime_calcination",
                "magnesium_brine_precipitation", "magnesium_chloride_preparation", "magnesium_chloride_electrolysis")
                .stream().mapToDouble(id -> recipe(id).work().energyKwhPerBatch()).sum();
        assertEquals(1600000, electrolyticEnergy);
        assertEquals(100000, recipe("magnesium_refining").outputsKg().get("refined_magnesium"));
        assertEquals(100000, recipe("magnesium_chloride_electrolysis").outputsKg().get("refined_magnesium"));
        assertEquals(310625, recipe("magnesium_chloride_electrolysis").outputsKg().get("chlorine_gas"));
        assertEquals(5000, recipe("magnesium_chloride_electrolysis").outputsKg()
                .get("magnesium_chloride_electrolysis_residue"));
        var policy = MunicipalMaterialPolicy.load();
        assertEquals("aluminum_magnesium_scrap", policy.recovery().get("aluminum_magnesium_alloy").materialId());
        var geology = GeologicalSurveySeeder.seed(GameState.builder()
                .solarSystems(DataModelLoader.loadSolarSystems()).build());
        for (String material : List.of("dolomite", "magnesium_ore", "fluorite", "magnesium_brine")) {
            var deposit = geology.geologicalDeposits().stream().filter(d -> d.planetId().equals("earth")
                    && d.materialId().equals(material)).findFirst().orElseThrow();
            assertTrue(deposit.remainingVolumeKg() > 0);
            assertFalse(deposit.isDiscovered());
        }
    }

    @Test void actualAssaysAndFiniteInputsBoundRecovery() throws Exception {
        for (double grade : List.of(10.0, 30.0)) {
            var state = world("magnesium_refining"); var orders = orders(state);
            var feed = orders.get("calcined_dolomite");
            var fractions = new TreeMap<>(OreAssay.standard("calcined_dolomite").massPercent());
            fractions.put("Mg", grade); fractions.put("Ca", fractions.get("Ca") + 25 - grade);
            orders.put("calcined_dolomite", feed.withInventory(new OreInventory(List.of(new OreLot(
                    "calcined_dolomite", "assayed", feed.supplyKg(), new OreAssay(fractions))))));
            state = withOrders(state, orders);
            if (grade == 10.0) {
                var standardOrder = new MarketOrder(feed.resourceId(), feed.supplyKg(), feed.demandKg(),
                        feed.pricePerKg(), feed.shortcomingScore());
                orders.put(feed.resourceId(), standardOrder);
                state = withHubOrders(state, orders);
            }
            var facility = state.industrialFacilities().getFirst();
            var account = execute(state, "magnesium_refining", 1).industryAccounts().getFirst();
            assertEquals(Math.round(100000 * grade / 25
                            * productionBatches(state, recipe("magnesium_refining"), account)),
                    Math.round(account.producedKg().getOrDefault("refined_magnesium", 0.0)),
                    "grade=" + grade + " produced=" + account.producedKg()
                            + " inputStock=" + account.inputStockKg());
            assertConserved(state, recipe("magnesium_refining"), account);
        }
        for (String app : List.of("magnesium_refining", "magnesium_chloride_preparation",
                "magnesium_scrap_remelting", "aluminum_magnesium_remelting")) {
            var state = world(app); var orders = orders(state);
            orders.clear();
            assertTrue(execute(withOrders(state, orders), app, 1).industryAccounts().getFirst().producedKg().isEmpty(), app);
            assertTrue(execute(state, app, 0).industryAccounts().getFirst().producedKg().isEmpty(), app);
        }
        var state = world("magnesium_refining"); var orders = orders(state); var coal = orders.get("thermal_coal");
        orders.put("thermal_coal", coal.withSupply(coal.supplyKg() * .25));
        var result = execute(withOrders(state, orders), "magnesium_refining", 1);
        assertEquals(25000, result.industryAccounts().getFirst().producedKg().get("refined_magnesium"), 1e-3);
        assertEquals(275000, result.productionEnergyKwh().get("earth"), 1e-3);
        var alloy = execute(world("aluminum_magnesium_remelting"), "aluminum_magnesium_remelting", 1)
                .industryAccounts().getFirst();
        assertFalse(alloy.producedKg().containsKey("refined_magnesium"));
        double alloyKg = alloy.producedKg().get("aluminum_magnesium_alloy");
        double magnesiumKg = OreAssay.standard("aluminum_magnesium_alloy").elementsKg(alloyKg).getOrDefault("Mg", 0.0);
        assertEquals(Math.round(alloyKg * .05), Math.round(magnesiumKg));
        var acidState = world("hydrogen_chloride_synthesis");
        var acid = execute(acidState, "hydrogen_chloride_synthesis", 1).industryAccounts().getFirst();
        assertEquals(Math.round(1000 * productionBatches(acidState,
                        recipe("hydrogen_chloride_synthesis"), acid)),
                Math.round(acid.producedKg().get("hydrochloric_acid")));
        assertConserved(acidState, recipe("hydrogen_chloride_synthesis"), acid);
        var acidOrders = orders(acidState); acidOrders.remove("hydrogen_gas");
        assertTrue(execute(withOrders(acidState, acidOrders), "hydrogen_chloride_synthesis", 1)
                .industryAccounts().getFirst().producedKg().isEmpty());
    }

    private void assertConserved(GameState state, IndustryRecipeCatalog.Recipe recipe, IndustryAccount account) {
        double batches = productionBatches(state, recipe, account);
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        AssayProcess.Plan plan = recipe.assayProcess() == null ? null
                : AssayProcess.plan(recipe, state.commercialHubs().getFirst(),
                state.industryAccounts().getFirst().inputOreInventory(),
                state.industryAccounts().getFirst().inputStockKg());
        var inputSources = plan == null ? recipe.inputSources() : plan.recipe().inputSources();
        for (var source : inputSources) {
            var assay = inputAssay(state, source);
            assay.elementsKg(source.kgPerBatch() * batches)
                    .forEach((e, kg) -> inputs.merge(e, kg, Double::sum));
        }
        account.producedKg().forEach((id, kg) -> {
            OreAssay assay = plan == null ? OreAssay.standard(id)
                    : plan.outputsPerBatch().assay(id, plan.recipe().outputsKg().getOrDefault(id, 0.0));
            assay.elementsKg(kg).forEach((element, amount) -> outputs.merge(element, amount, Double::sum));
        });
        var elements = new HashSet<>(inputs.keySet()); elements.addAll(outputs.keySet());
        elements.forEach(e -> assertTrue(Math.abs(Math.round(inputs.getOrDefault(e, 0.0))
                        - Math.round(outputs.getOrDefault(e, 0.0))) <= 1,
                recipe.applicationId() + "/" + e + " inputs=" + inputs + " outputs=" + outputs));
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
        return withOrders(state, orders);
    }

    private Map<String, MarketOrder> orders(GameState state) {
        return new TreeMap<>(state.commercialHubs().getFirst().activeOrders());
    }
    private GameState withOrders(GameState state, Map<String, MarketOrder> orders) {
        var facility = state.industrialFacilities().getFirst();
        var recipe = recipe(facility.applicationId());
        var inputStock = new TreeMap<String, Double>();
        var lots = new ArrayList<OreLot>();
        for (String input : recipe.inputsKg().keySet()) {
            var order = orders.get(input);
            if (order == null) continue;
            inputStock.put(input, order.supplyKg());
            lots.addAll(order.oreInventory().lots());
        }
        var account = state.industryAccounts().getFirst()
                .withInputRestock(Map.of(), 0, OreInventory.empty())
                .withInputRestock(inputStock, 0, new OreInventory(lots));
        return withHubOrders(state, orders).withIndustryAccounts(List.of(account));
    }

    private GameState withHubOrders(GameState state, Map<String, MarketOrder> orders) {
        var hub = state.commercialHubs().getFirst();
        return state.withCommercialHubs(List.of(hub.withInventory(state.turn(),
                orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
    }

    private double productionBatches(GameState state, IndustryRecipeCatalog.Recipe recipe, IndustryAccount output) {
        var input = recipe.assayProcess() == null ? null : recipe.assayProcess().feedstock();
        if (input == null) input = recipe.inputSources().stream()
                .filter(source -> source.source() == ProcessInput.Source.MARKET)
                .map(ProcessInput::materialId).findFirst().orElse(null);
        if (input != null) {
            String materialId = input;
            double perBatch = recipe.inputSources().stream().filter(source -> source.materialId().equals(materialId))
                    .mapToDouble(ProcessInput::kgPerBatch).findFirst().orElse(0);
            double starting = state.industryAccounts().getFirst().inputStockKg().getOrDefault(materialId, 0.0);
            double remaining = output.inputStockKg().getOrDefault(materialId, 0.0);
            if (perBatch > 0 && starting > remaining) return (starting - remaining) / perBatch;
        }
        return recipe.outputsKg().entrySet().stream().filter(entry -> entry.getValue() > 0)
                .mapToDouble(entry -> output.producedKg().getOrDefault(entry.getKey(), 0.0) / entry.getValue())
                .min().orElse(0.0);
    }

    private OreAssay inputAssay(GameState state, ProcessInput input) {
        if (input.source() == ProcessInput.Source.MARKET) {
            var account = state.industryAccounts().getFirst();
            double stock = account.inputStockKg().getOrDefault(input.materialId(), 0.0);
            if (stock > 0) return account.inputOreInventory().assay(input.materialId(), stock);
            var order = state.commercialHubs().getFirst().activeOrders().get(input.materialId());
            if (order != null) return order.oreInventory().assay(input.materialId(), order.supplyKg());
        } else {
            var deposit = state.geologicalDeposits().stream()
                    .filter(item -> item.materialId().equals(input.materialId())).findFirst().orElse(null);
            if (deposit != null) return deposit.effectiveAssay();
        }
        return OreAssay.standard(input.materialId());
    }
    private IndustryMarketProcessor.TurnResult execute(GameState state, String app, double energyFraction) {
        return new IndustryMarketProcessor().process(state, Map.of("factory", 1000), Map.of(), Map.of("factory", 1000),
                Map.of("factory", new ProductionWork.EnergyBudget(recipe(app).work().energyKwhPerBatch() * energyFraction, 0)));
    }
    private IndustryRecipeCatalog.Recipe recipe(String app) { return IndustryRecipeCatalog.find(app); }
}
