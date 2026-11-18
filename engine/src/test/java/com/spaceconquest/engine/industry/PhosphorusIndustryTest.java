package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PhosphorusIndustryTest {
    private static final List<String> APPS = List.of("phosphate_rock_mining", "wet_phosphoric_acid_production",
            "phosphate_process_water_recovery", "phosphoric_acid_purification", "phosphorus_refining",
            "white_phosphorus_finishing", "red_phosphorus_conversion", "thermal_phosphoric_acid_production",
            "phosphate_fertilizer_granulation", "ferrophosphorus_oxidative_recovery", "recovered_phosphate_acidulation",
            "steel_slag_phase_sorting", "steel_slag_selective_leaching", "steel_slag_selective_iron_reduction",
            "concentrated_slag_phosphate_leaching", "reduced_slag_phosphate_leaching", "steel_slag_phosphate_precipitation",
            "slag_iron_fraction_reduction", "thomas_slag_grinding", "slag_fertilizer_blending", "steel_slag_aggregate_aging");
    private static final Set<String> RICH_SLAG = Set.of("steel_slag_phase_sorting", "steel_slag_selective_leaching",
            "steel_slag_selective_iron_reduction");

    @Test void acidAndElementalRoutesConserveActualElementsAndApplicationCapital() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var state = reference(app); var recipe = recipe(app); var result = execute(state, app, 1);
            var receipt = result.industryAccounts().getFirst();
            if (app.equals("steel_slag_aggregate_aging")) {
                assertTrue(receipt.producedKg().isEmpty());
                var held = receipt.pendingProduction().getFirst();
                assertEquals(90, held.readyTurn());
                receipt = new IndustryAccount("held", held.outputsKg(), held.outputsKg(), Map.of(), 0, 0, 0, 0, 0, 0)
                        .withOreInventory(held.oreInventory());
            }
            var actual = receipt;
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, actual.producedKg().getOrDefault(id, 0.0), 1e-3, app + "/" + id));
            assertConserved(state, recipe, receipt, result);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-3, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(recipe, generation.recipe());
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10),
                    generation.size(10).materialsKg().get(id), .01, app));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10),
                    generation.size(10).equipment().getFirst().quantityKg(), .01, app);
        }
        var wet = execute(world("wet_phosphoric_acid_production"), "wet_phosphoric_acid_production", 1).industryAccounts().getFirst();
        assertEquals(100000, elements(wet, "wet_phosphoric_acid").get("P"), 1e-3);
        assertEquals(632258.064516129, wet.producedKg().get("wet_phosphoric_acid"), 1e-3);
        assertEquals(73.15, elements(wet, "phosphogypsum").get("U"), 1e-6);
        assertEquals(.0007623, elements(wet, "phosphogypsum").get("Ra"), 1e-9);
        assertFalse(wet.producedKg().containsKey("gypsum"));
        assertFalse(wet.producedKg().containsKey("refined_phosphorus"));
        var thermal = recipe("phosphorus_refining");
        assertEquals(100000, thermal.outputsKg().get("white_phosphorus"));
        assertEquals(40000, thermal.outputsKg().get("ferrophosphorus"));
        assertEquals(250000, DevelopmentKnowledge.definition("phosphorus_refining").generation(1).size(1).materialsKg().get("purified_water"));
        assertTrue(recipe("phosphate_fertilizer_granulation").outputsKg().containsKey("phosphates"));
        assertTrue(recipe("organophosphorus_extractant_synthesis").inputsKg().containsKey("refined_phosphorus"));
    }

    @Test void leanOreAndMissingReagentsLimitChemicalOutput() throws Exception {
        var state = world("wet_phosphoric_acid_production"); var orders = orders(state); var ore = orders.get("phosphate_rock_concentrate");
        var lean = DataModelLoader.loadMaterials().stream().filter(m -> m.id().equals("phosphate_rock_concentrate"))
                .findFirst().orElseThrow().depositAssays().get(1);
        orders.put("phosphate_rock_concentrate", ore.withInventory(new OreInventory(List.of(new OreLot(
                "phosphate_rock_concentrate", "lean", ore.supplyKg(), lean)))));
        state = withOrders(state, orders); var settlement = execute(state, "wet_phosphoric_acid_production", 1);
        var result = settlement.industryAccounts().getFirst();
        assertConserved(state, recipe("wet_phosphoric_acid_production"), result, settlement);
        assertEquals(50000, elements(result, "wet_phosphoric_acid").get("P"), 1e-3);
        for (String app : List.of("wet_phosphoric_acid_production", "phosphorus_refining", "steel_slag_selective_leaching",
                "steel_slag_phosphate_precipitation", "ferrophosphorus_oxidative_recovery")) {
            var base = reference(app);
            assertTrue(execute(withOrders(base, Map.of()), app, 1).industryAccounts().getFirst().producedKg().isEmpty(), app);
            assertTrue(execute(base, app, 0).industryAccounts().getFirst().producedKg().isEmpty(), app);
        }
        state = world("phosphorus_refining"); orders = orders(state); var coke = orders.get("metallurgical_coke");
        orders.put("metallurgical_coke", coke.withSupply(coke.supplyKg() / 4));
        assertEquals(25000, execute(withOrders(state, orders), "phosphorus_refining", 1)
                .industryAccounts().getFirst().producedKg().get("white_phosphorus"), 1e-3);
        var geology = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build());
        assertTrue(geology.geologicalDeposits().stream().anyMatch(d -> d.planetId().equals("earth")
                && d.materialId().equals("phosphate_rock_concentrate") && !d.isDiscovered() && d.remainingVolumeKg() > 0));
    }

    @Test void phosphorusFreeSlagCannotGrantPhosphateAndRecoveryPreservesIron() throws Exception {
        var state = world("steel_slag_selective_leaching");
        var settlement = execute(state, "steel_slag_selective_leaching", 1);
        var leached = settlement.industryAccounts().getFirst();
        assertConserved(state, recipe("steel_slag_selective_leaching"), leached, settlement);
        assertEquals(0, settledElements(settlement, "steel_slag_phosphate_leachate").getOrDefault("P", 0.0));
        state = fromSettlementReceipt("steel_slag_phosphate_precipitation", settlement);
        var empty = execute(state, "steel_slag_phosphate_precipitation", 1).industryAccounts().getFirst();
        assertEquals(0, empty.producedKg().getOrDefault("recovered_calcium_phosphate", 0.0));
        state = reference("steel_slag_selective_leaching");
        var richLeaching = execute(state, "steel_slag_selective_leaching", 1);
        leached = richLeaching.industryAccounts().getFirst();
        assertEquals(170000, settledElements(richLeaching, "steel_slag_selective_leaching_residue").get("Fe"), 1e-3);
        assertEquals(1000000 * .03 * 62 / 142 * .835,
                settledElements(richLeaching, "steel_slag_phosphate_leachate").get("P"), 1e-3);
        var precipitation = execute(fromSettlementReceipt("steel_slag_phosphate_precipitation", richLeaching),
                "steel_slag_phosphate_precipitation", 1);
        var precipitated = precipitation.industryAccounts().getFirst();
        assertEquals(1000000 * .03 * 62 / 142 * .835 * .95,
                settledElements(precipitation, "recovered_calcium_phosphate").get("P"), 1e-3);
        assertEquals(0, settledElements(precipitation, "recovered_calcium_phosphate").getOrDefault("Fe", 0.0));
        var sorting = execute(reference("steel_slag_phase_sorting"), "steel_slag_phase_sorting", 1);
        assertEquals(136000, settledElements(sorting, "slag_iron_rich_fraction").get("Fe"), 1e-3);
        assertEquals(1000000 * .03 * 62 / 142 * .95,
                settledElements(sorting, "phosphate_rich_slag_fraction").get("P"), 1e-3);
    }

    @Test void actualOrePhosphorusTravelsThroughHotMetalIntoFiniteRecoverableSlag() throws Exception {
        var state = world("pyro_iron_smelting"); var orders = orders(state); var ore = orders.get("iron_ore");
        var assay = DataModelLoader.loadMaterials().stream().filter(m -> m.id().equals("iron_ore"))
                .findFirst().orElseThrow().depositAssays().get(1);
        orders.put("iron_ore", ore.withInventory(new OreInventory(List.of(new OreLot("iron_ore", "phosphatic", ore.supplyKg(), assay)))));
        addOutputDemand("pyro_iron_smelting", orders);
        var ironmaking = execute(withOrders(state, orders), "pyro_iron_smelting", 1);
        var hotMetal = ironmaking.industryAccounts().getFirst();
        double inputP = ore.supplyKg() * .002;
        assertEquals(inputP * .95, settledElements(ironmaking, "pig_iron").get("P"), 1e-3);
        assertEquals(inputP * .05, settledElements(ironmaking, "ironmaking_slag").get("P"), 1e-3);
        var steelmakingOrders = orders(world("alloy_steel"));
        transferReceiptInputs("alloy_steel", ironmaking, steelmakingOrders);
        addOutputDemand("alloy_steel", steelmakingOrders);
        var steelmaking = execute(withOrders(world("alloy_steel"), steelmakingOrders), "alloy_steel", 1);
        assertEquals(inputP * .95, settledElements(steelmaking, "steelmaking_slag").get("P"), 1e-3);
        assertEquals(0, settledElements(steelmaking, "crude_steel").getOrDefault("P", 0.0));
        var leachingOrders = orders(world("steel_slag_selective_leaching"));
        transferReceiptInputs("steel_slag_selective_leaching", steelmaking, leachingOrders);
        addOutputDemand("steel_slag_selective_leaching", leachingOrders);
        var leaching = execute(withOrders(world("steel_slag_selective_leaching"), leachingOrders),
                "steel_slag_selective_leaching", 1);
        double recoveredP = settledElements(leaching, "steel_slag_phosphate_leachate").get("P");
        assertEquals(inputP * .95 * .835, recoveredP, 1e-3);
        assertTrue(recoveredP < inputP);
    }

    private void addOutputDemand(String applicationId, Map<String, MarketOrder> orders) {
        recipe(applicationId).outputsKg().forEach((id, kg) -> orders.putIfAbsent(id,
                new MarketOrder(id, 0, kg / 30, 1, 0)));
    }

    private void transferReceiptInputs(String applicationId, IndustryMarketProcessor.TurnResult settlement,
                                       Map<String, MarketOrder> destinationOrders) {
        var recipe = recipe(applicationId);
        for (String id : recipe.inputsKg().keySet()) {
            var account = settlement.industryAccounts().getFirst();
            double produced = account.producedKg().getOrDefault(id, 0.0);
            if (produced <= 0) continue;
            var inventory = settledInventory(settlement, id);
            var destination = destinationOrders.get(id);
            destinationOrders.put(id, destination.withSupply(produced).withInventory(inventory));
        }
    }

    private Map<String, Double> settledElements(IndustryMarketProcessor.TurnResult settlement, String materialId) {
        var account = settlement.industryAccounts().getFirst();
        double produced = account.producedKg().getOrDefault(materialId, 0.0);
        return settledInventory(settlement, materialId).assay(materialId, produced).elementsKg(produced);
    }

    private OreInventory settledInventory(IndustryMarketProcessor.TurnResult settlement, String materialId) {
        var account = settlement.industryAccounts().getFirst();
        return settledInventory(account, settlement.hubs().getFirst(), materialId);
    }

    private OreInventory settledInventory(IndustryAccount account, CommercialHub hub, String materialId) {
        double unsold = account.unsoldStockKg().getOrDefault(materialId, 0.0);
        double sold = account.soldKg().getOrDefault(materialId, 0.0);
        var inventory = unsold <= 0 ? OreInventory.empty()
                : account.oreInventory().take(materialId, unsold, unsold);
        var hubOrder = hub.activeOrders().get(materialId);
        return sold <= 0 || hubOrder == null ? inventory
                : inventory.plus(hubOrder.oreInventory().take(materialId, sold, hubOrder.supplyKg()));
    }

    private GameState reference(String app) throws Exception {
        var state = world(app);
        if (!RICH_SLAG.contains(app)) return state;
        var orders = orders(state); var slag = orders.get("steelmaking_slag"); double p = 3.0 * 62 / 142;
        orders.put("steelmaking_slag", slag.withInventory(new OreInventory(List.of(new OreLot("steelmaking_slag",
                "P-bearing-converter-slag", slag.supplyKg(), new OreAssay(Map.of("P", p, "Ca", 30.0,
                "Fe", 17.0, "Si", 10.0, "O", 43.0 - p)))))));
        return withOrders(state, orders);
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

    private GameState fromSettlementReceipt(String app, IndustryMarketProcessor.TurnResult settlement) throws Exception {
        var state = world(app); var destinationOrders = orders(state);
        transferReceiptInputs(app, settlement, destinationOrders);
        return withOrders(state, destinationOrders);
    }
    private void assertConserved(GameState state, IndustryRecipeCatalog.Recipe recipe, IndustryAccount account,
                                 IndustryMarketProcessor.TurnResult settlement) {
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        for (var source : recipe.inputSources()) {
            var order = state.commercialHubs().getFirst().activeOrders().get(source.materialId());
            var assay = source.source() != ProcessInput.Source.MARKET ? OreAssay.standard(source.materialId())
                    : order.oreInventory().assay(source.materialId(), order.supplyKg());
            assay.elementsKg(source.kgPerBatch()).forEach((e, kg) -> inputs.merge(e, kg, Double::sum));
        }
        account.producedKg().forEach((id, kg) -> settledInventory(account, settlement.hubs().getFirst(), id)
                .assay(id, kg).elementsKg(kg)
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
        recipe.outputsKg().forEach((id, kg) -> orders.putIfAbsent(id, new MarketOrder(id, 0, kg / 30, 1, 0)));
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
