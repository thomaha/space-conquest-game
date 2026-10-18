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
    private static final String APPLICATION = "synthesis_boron_nitride";

    @Test void applicationDefinedRecoveryRetainsEveryElementWithoutChangingProductYields() {
        var expected = Map.of(APPLICATION, 1000.0, "graphite_purification", 990.0,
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
        assertEquals(Map.of("B", 25.0, "Na", 300.0, "O", 1375.0, "H", 300.0, "N", 0.0), plan.residuePerBatch().elementsKg());
        assertEquals(2000, plan.residuePerBatch().massKg());
        assertEquals(Map.of("boron_ore", 2500.0, "nitrogen_gas", 500.0), plan.recipe().inputsKg());
    }

    @Test void paidPartialBatchesRetainResidueAndExhaustActualStockAcrossDiskReload() throws Exception {
        var state = world(); var first = produce(state, 168000);
        assertEquals(500, first.industryAccounts().getFirst().producedKg().get("crystalline_boron_nitride"), 1e-8);
        assertEquals(1500, first.industryAccounts().getFirst().inputCostsCredits(), 1e-8);
        assertEquals(168000, first.productionEnergyKwh().get("body"), 1e-8);
        state = settled(state, first);
        assertEquals(1000, RefineryProcess.inventory(state, "factory").storedKg(), 1e-8);
        assertConserved(RefineryProcess.inventory(state, "factory").latestReceipt());
        var saves = new SaveGameManager(directory); var file = saves.save("boron-residue", state, 1, GameClock.START_TIME.toString());
        var restored = saves.load(file.toFile()).toGameState(state.turn(), state.status());
        assertEquals(state.industryAccounts(), restored.industryAccounts());
        var second = produce(restored, 336000); state = settled(restored, second);
        assertEquals(500, second.industryAccounts().getFirst().producedKg().get("crystalline_boron_nitride"), 1e-8);
        assertEquals(2000, RefineryProcess.inventory(state, "factory").storedKg(), 1e-8);
        assertEquals(0, stock(state, "boron_ore")); assertEquals(0, stock(state, "nitrogen_gas"));
        assertEquals(1000, stock(state, "crystalline_boron_nitride"));
        var exhausted = produce(state, 336000);
        assertTrue(exhausted.industryAccounts().getFirst().producedKg().isEmpty());
        assertTrue(exhausted.productionEnergyKwh().isEmpty());
        assertEquals(state.commercialHubs(), exhausted.hubs());
        assertEquals(RefineryProcess.inventory(state, "factory"), exhausted.industryAccounts().getFirst().refineryState());
    }

    @Test void fullResidueStorageAndMissingNitrogenBlockProductionWithoutConsumingInputs() {
        var state = world();
        var full = new RefineryState(null, null, List.of(new RefineryLot("full", "stored residue", Map.of("Na", 100000.0))), null);
        var blocked = state.withIndustryAccounts(List.of(state.industryAccounts().getFirst().withRefineryState(full)));
        var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
        orders.put("nitrogen_gas", new MarketOrder("nitrogen_gas", 0, 0, 1, 0));
        var noNitrogen = state.withCommercialHubs(List.of(hub.withInventory(0, 2500, orders)));
        for (var unavailable : List.of(blocked, noNitrogen)) {
            var result = produce(unavailable, 336000);
            assertTrue(result.industryAccounts().getFirst().producedKg().isEmpty());
            assertEquals(0, result.industryAccounts().getFirst().inputCostsCredits());
            assertTrue(result.productionEnergyKwh().isEmpty()); assertEquals(unavailable.commercialHubs(), result.hubs());
        }
    }

    private IndustrialFacility facility() {
        return new IndustrialFacility("factory", "body", APPLICATION, "owner", IndustrialFacility.PUBLIC_STATE,
                2, 100, "industrial_worker", false, 0);
    }
    private GameState world() {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e6, 0, List.of(), List.of(), Map.of(),
                List.of("industrial_production", "electricity", APPLICATION), List.of());
        var orders = Map.of("boron_ore", new MarketOrder("boron_ore", 2500, 0, 1, 0),
                "nitrogen_gas", new MarketOrder("nitrogen_gas", 500, 0, 1, 0),
                "crystalline_boron_nitride", new MarketOrder("crystalline_boron_nitride", 0, 10000, 20, 1));
        return GameState.builder().empires(List.of(owner)).industrialFacilities(List.of(facility()))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(100000)))
                .commercialHubs(List.of(new CommercialHub("hub", "body", 0, 1e9, 3000, 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e6))).build();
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
