package com.spaceconquest.control;

import com.spaceconquest.control.ai.SupplyChainNeeds;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RareEarthDemandTest {
    private static final List<String> APPLICATIONS = List.of("consumer_goods_mfg", "radiation_hardened_semiconductor_fabrication",
            "plasmonic_alloy_synthesis", "synthesis_quantum_spin_glass");
    @TempDir Path directory;

    @Test void comparableProductMassRequiresIncreasingRareEarthsWithConservedElements() throws Exception {
        var materials = new HashMap<String, Material>(); DataModelLoader.loadMaterials().forEach(m -> materials.put(m.id(), m));
        double previous = 0; int previousComplexity = 0;
        for (String app : APPLICATIONS) {
            var recipe = IndustryRecipeCatalog.find(app); double total = recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
            double rare = recipe.inputsKg().get("refined_rare_earths");
            double fraction = rare / total; assertTrue(fraction > previous); previous = fraction;
            var product = materials.get(recipe.outputsKg().keySet().iterator().next());
            assertTrue(product.complexity() > previousComplexity); previousComplexity = product.complexity();
            assertEquals(1000, total); assertEquals(1000, recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum());
            assertEquals(rare, recipe.inputSources().stream().filter(i -> i.materialId().equals("refined_rare_earths"))
                    .mapToDouble(ProcessInput::kgPerBatch).sum());
            var inputElements = new HashMap<String, Double>(); var outputElements = new HashMap<String, Double>();
            recipe.inputsKg().forEach((id, kg) -> materials.get(id).composition().forEach((element, percent) -> inputElements.merge(element, kg * percent / 100, Double::sum)));
            recipe.outputsKg().forEach((id, kg) -> materials.get(id).composition().forEach((element, percent) -> outputElements.merge(element, kg * percent / 100, Double::sum)));
            assertEquals(inputElements.keySet(), outputElements.keySet());
            inputElements.forEach((element, kg) -> assertEquals(kg, outputElements.get(element), 1e-8, app + ": " + element));
        }
        assertEquals(250, IndustryRecipeCatalog.find("superconducting_cuprates").inputsKg().get("refined_yttrium"));
        var weapon = DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream())
                .filter(a -> a.combatModule() != null && a.combatModule().id().equals("mod_ship_particle_beam")).findFirst().orElseThrow();
        double chips = weapon.combatModule().materialCostsKg().get("radiation_hardened_semiconductors");
        assertEquals(.5, chips * IndustryRecipeCatalog.find("radiation_hardened_semiconductor_fabrication").inputsKg().get("refined_rare_earths") / 1000, 1e-9);
    }

    @Test void finiteRareEarthStockLimitsPaidOutputAndElectricityAcrossReload() throws Exception {
        for (String app : APPLICATIONS.subList(1, APPLICATIONS.size())) {
            var state = world(app); var recipe = IndustryRecipeCatalog.find(app); String output = recipe.outputsKg().keySet().iterator().next();
            double energy = recipe.work().energyKwhPerBatch(); double rare = recipe.inputsKg().get("refined_rare_earths");
            var initial = state; var first = produce(state, energy / 2);
            var receipt = first.industryAccounts().getFirst(); assertEquals(500, receipt.producedKg().get(output), 1e-7);
            assertEquals(500, receipt.soldKg().get(output), 1e-7); assertTrue(receipt.inputCostsCredits() > 0 && receipt.salesCredits() > 0);
            assertEquals(energy / 2, first.productionEnergyKwh().get("research-world"), 1e-7);
            state = settled(state, first); assertEquals(rare * .75, stock(state, "refined_rare_earths"), 1e-8);
            var restored = reload(state); var next = produce(state, energy * 2); var resumed = produce(restored, energy * 2);
            assertEquals(next.industryAccounts(), resumed.industryAccounts()); assertEquals(next.hubs(), resumed.hubs());
            assertEquals(next.corporations(), resumed.corporations()); assertEquals(next.marketAccounts(), resumed.marketAccounts());
            assertEquals(750, next.industryAccounts().getFirst().producedKg().get(output), 1e-7);
            assertEquals(energy * .75, next.productionEnergyKwh().get("research-world"), 1e-7);
            state = settled(state, next); assertEquals(0, stock(state, "refined_rare_earths"), 1e-8);
            var remaining = state;
            recipe.inputsKg().forEach((id, kg) -> assertEquals(kg * 1.25, stock(initial, id) - stock(remaining, id), 1e-7));
            var stopped = produce(reload(state), energy * 2);
            assertTrue(stopped.industryAccounts().getFirst().producedKg().isEmpty()); assertTrue(stopped.productionEnergyKwh().isEmpty());
        }
    }

    @Test void fundedElectronicsShortageDiscoversRareEarthSeparationThroughRecipeInputs() throws Exception {
        for (String app : APPLICATIONS.subList(1, APPLICATIONS.size())) {
            var state = world(app); var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
            orders.put("refined_rare_earths", new MarketOrder("refined_rare_earths", 0, 0, 10, 0));
            orders.put("rare_earth_fluorides", new MarketOrder("rare_earth_fluorides", 10000, 0, 1, 0));
            orders.put("purified_water", new MarketOrder("purified_water", 10000, 0, 1, 0));
            orders.put("carbon", new MarketOrder("carbon", 10000, 0, 1, 0));
            state = state.withCommercialHubs(List.of(hub.withInventory(0, 0, orders)));
            var goals = SupplyChainNeeds.goals(state, state.empires().getFirst());
            assertTrue(goals.stream().anyMatch(g -> g.applicationId().equals("rare_earth_refining")), goals.toString());
            assertTrue(produce(state, 1e9).industryAccounts().getFirst().producedKg().isEmpty());
        }
    }

    private GameState world(String application) throws Exception {
        var state = new AISupplyChainCampaignTest().world(true); var recipe = IndustryRecipeCatalog.find(application);
        var equipment = recipe.work().equipment();
        var facility = new IndustrialFacility("factory", "research-world", application, "corp", IndustrialFacility.PRIVATE_CORPORATE,
                recipe.minTier(), equipment.referenceOperators(), equipment.operatorProfession(), false, 0, equipment);
        var orders = new HashMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg * (id.equals("refined_rare_earths") ? 1.25 : 10), 0, 10, 0)));
        recipe.outputsKg().keySet().forEach(id -> orders.put(id, new MarketOrder(id, 0, 1000000, 100, 10)));
        return state.toBuilder().industrialFacilities(List.of(facility)).corporations(List.of(new Corporation("corp", "Components", "owner",
                "research-world", "CONSUMER", 1e9, List.of(facility.id()), List.of(), List.of())))
                .industryAccounts(List.of()).marketAccounts(List.of(new MarketAccount("hub", 1e9)))
                .commercialHubs(List.of(new CommercialHub("hub", "research-world", 0, 1e9, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders))).build();
    }
    private IndustryMarketProcessor.TurnResult produce(GameState state, double energy) { var facility = state.industrialFacilities().getFirst(); var crew = Map.of(facility.id(), facility.allocatedWorkers()); return new IndustryMarketProcessor().process(state, crew, Map.of(), crew, Map.of(facility.id(), new ProductionWork.EnergyBudget(energy, 0))); }
    private GameState settled(GameState state, IndustryMarketProcessor.TurnResult result) { return state.toBuilder().empires(result.empires()).corporations(result.corporations()).commercialHubs(result.hubs()).marketAccounts(result.marketAccounts()).industryAccounts(result.industryAccounts()).businessLedger(result.businessLedger()).build(); }
    private double stock(GameState state, String material) { return state.commercialHubs().getFirst().activeOrders().get(material).supplyKg(); }
    private GameState reload(GameState state) throws Exception { var saves = new SaveGameManager(directory); var file = saves.save("rare-earth", state, 1, GameClock.START_TIME.toString()); return saves.load(file.toFile()).toGameState(state.turn(), state.status()); }
}
