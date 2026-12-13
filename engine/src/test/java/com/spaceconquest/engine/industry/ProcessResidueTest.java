package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ProcessResidueTest {
    @TempDir Path directory;
    private static final String APPLICATION = "graphite_purification";

    @Test void applicationDefinedRecoveryRetainsEveryElementWithoutChangingProductYields() {
        var expected = Map.of("graphite_purification", 990.0,
                "graphene_fabrication", 990.0, "nanotube_fabrication", 990.0, "rp1_refining", 850.0);
        for (var entry : expected.entrySet()) {
            var recipe = IndustryRecipeCatalog.find(entry.getKey());
            var facility = new IndustrialFacility("factory", "body", entry.getKey(), "owner", IndustrialFacility.PUBLIC_STATE,
                    recipe.minTier(), recipe.workersPerBatch(), recipe.work().equipment().operatorProfession(), false, 0);
            var plan = RefineryProcess.plan(GameState.builder().build(), facility, RefineryState.empty());
            assertEquals(entry.getValue(), plan.recipe().outputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-8);
            var receipt = plan.complete(.5, 1).latestReceipt();
            assertConserved(receipt);
            assertEquals(plan.residuePerBatch().massKg() / 2, receipt.residue().massKg(), 1e-8);
        }
        var plan = RefineryProcess.plan(world(), facility(), RefineryState.empty());
        assertEquals(10, plan.residuePerBatch().massKg(), 1e-8);
        assertEquals(Map.of("carbon", 1000.0), plan.recipe().inputsKg());
    }

    @Test void paidPartialBatchesRetainResidueAndExhaustActualStockAcrossDiskReload() throws Exception {
        var state = world(); var first = produce(state, IndustryRecipeCatalog.find(APPLICATION).work().energyKwhPerBatch() / 2);
        String product = "isotopic_graphite";
        assertEquals(495, first.industryAccounts().getFirst().producedKg().get(product), 1e-8);
        assertEquals(500 * com.spaceconquest.engine.market.MarketHubPricing.buyerPrice(
                state.commercialHubs().getFirst(), 1), first.industryAccounts().getFirst().inputCostsCredits(), 1e-8);
        assertEquals(IndustryRecipeCatalog.find(APPLICATION).work().energyKwhPerBatch() / 2,
                first.productionEnergyKwh().get("body"), 1e-8);
        state = settled(state, first);
        assertEquals(5, RefineryProcess.inventory(state, "factory").storedKg(), 1e-8);
        assertConserved(RefineryProcess.inventory(state, "factory").latestReceipt());
        var saves = new SaveGameManager(directory); var file = saves.save("boron-residue", state, 1, GameClock.START_TIME.toString());
        var restored = saves.load(file.toFile()).toGameState(state.turn(), state.status());
        assertEquals(state.industryAccounts(), restored.industryAccounts());
        var second = produce(restored, IndustryRecipeCatalog.find(APPLICATION).work().energyKwhPerBatch()); state = settled(restored, second);
        assertEquals(495, second.industryAccounts().getFirst().producedKg().get(product), 1e-8);
        assertEquals(10, RefineryProcess.inventory(state, "factory").storedKg(), 1e-8);
        assertEquals(0, stock(state, "carbon"));
        assertEquals(990, stock(state, product));
        var recoveredTailings = produce(state, IndustryRecipeCatalog.find(APPLICATION).work().energyKwhPerBatch());
        assertEquals(4.95, recoveredTailings.industryAccounts().getFirst().producedKg().get(product), 1e-8);
        assertEquals(0, recoveredTailings.industryAccounts().getFirst().inputCostsCredits(), 1e-8);
        assertEquals(0, stock(state, "carbon"));
        assertTrue(RefineryProcess.inventory(settled(state, recoveredTailings), "factory").storedKg() < 10);
    }

    @Test void fullResidueStorageAndMissingNitrogenBlockProductionWithoutConsumingInputs() {
        var state = world();
        double capacity = IndustryRecipeCatalog.find(APPLICATION).refineryProcess().storageCapacityKg(facility());
        var full = new RefineryState(null, null,
                List.of(new RefineryLot("full", "stored residue", Map.of("Na", capacity))), null);
        var blocked = state.withIndustryAccounts(List.of(state.industryAccounts().getFirst().withRefineryState(full)));
        var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
        orders.remove("carbon");
        var noCarbon = state.withCommercialHubs(List.of(hub.withInventory(0, 2000, orders)));
        for (var unavailable : List.of(blocked, noCarbon)) {
            var result = produce(unavailable, IndustryRecipeCatalog.find(APPLICATION).work().energyKwhPerBatch());
            assertTrue(result.industryAccounts().getFirst().producedKg().isEmpty(),
                    (unavailable == blocked ? "full residue" : "missing carbon") + ": " + result.industryAccounts());
            assertEquals(0, result.industryAccounts().getFirst().inputCostsCredits());
            assertTrue(result.productionEnergyKwh().isEmpty()); assertEquals(unavailable.commercialHubs(), result.hubs());
        }
    }

    private IndustrialFacility facility() {
        return com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "factory", "body", APPLICATION, "owner", IndustrialFacility.PUBLIC_STATE,
                2, 100, "industrial_worker", false, 0));
    }
    private GameState world() {
        var recipe = IndustryRecipeCatalog.find(APPLICATION);
        var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, 0, 10000, 20, 1)));
        var knowledge = new ArrayList<String>();
        try { DataModelLoader.loadTechnologies().forEach(t -> { knowledge.add(t.id()); t.applications().forEach(a -> knowledge.add(a.id())); }); }
        catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e6, 0, List.of(), List.of(), Map.of(),
                knowledge, List.of());
        return GameState.builder().empires(List.of(owner)).industrialFacilities(List.of(facility()))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(100000)))
                .commercialHubs(List.of(new CommercialHub("hub", "body", 0, 1e9, 3000, 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e6)))
                .facilityMarketHubIds(Map.of("factory", "hub")).build();
    }
    private IndustryMarketProcessor.TurnResult produce(GameState state, double energy) {
        return new IndustryMarketProcessor().process(state, Map.of("factory", 100), Map.of(), Map.of("factory", 100),
                Map.of("factory", new ProductionWork.EnergyBudget(energy, 0)));
    }
    private GameState settled(GameState state, IndustryMarketProcessor.TurnResult result) {
        return state.toBuilder().empires(result.empires()).commercialHubs(result.hubs()).industryAccounts(result.industryAccounts())
                .marketAccounts(result.marketAccounts()).businessLedger(result.businessLedger()).build();
    }
    private double stock(GameState state, String id) { return state.commercialHubs().getFirst().activeOrders().get(id).supplyKg(); }
    private void assertConserved(RefineryState.Receipt receipt) {
        var materials = new HashMap<String, Material>();
        try { DataModelLoader.loadMaterials().forEach(m -> materials.put(m.id(), m)); }
        catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
        var output = new TreeMap<>(receipt.residue().elementsKg());
        receipt.productsKg().forEach((id, kg) -> materials.get(id).composition().forEach((element, fraction) -> output.merge(element, kg * fraction / 100, Double::sum)));
        receipt.intake().elementsKg().forEach((element, kg) -> assertEquals(kg, output.getOrDefault(element, 0.0), 1e-8, element));
        assertEquals(receipt.intake().massKg(), output.values().stream().mapToDouble(Double::doubleValue).sum(), 1e-8);
    }
}
