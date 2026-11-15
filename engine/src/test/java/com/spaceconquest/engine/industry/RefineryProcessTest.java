package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RefineryProcessTest {
    @TempDir Path directory;

    @Test void currentRefineryRecipeConservesFeedAssayAcrossProductsAndRetainedTailings() throws Exception {
        var state = world();
        var plan = plan(state);
        assertEquals(90000, plan.recipe().outputsKg().get("recycled_polyethylene"), 1e-8);
        assertEquals(2000, plan.recipe().outputsKg().get("kiln_water_vapor"), 1e-8);

        var completed = plan.complete(1, state.turn());
        assertEquals(102000, completed.latestReceipt().intake().massKg(), 1e-8);
        assertEquals(10000, completed.storedKg(), 1e-8);
        assertConserved(completed.latestReceipt());
        assertThrows(UnsupportedOperationException.class, () -> completed.tailings().clear());
        assertThrows(UnsupportedOperationException.class,
                () -> completed.tailings().getFirst().elementsKg().put("Fe", 999.0));
    }

    @Test void contaminatedFeedReducesRecycledOutputAndRetainsContaminantsInTailings() throws Exception {
        var state = world();
        var hub = state.commercialHubs().getFirst();
        var orders = new TreeMap<>(hub.activeOrders());
        var feed = orders.get("polyethylene_scrap");
        assertEquals(100000, feed.supplyKg(), 1e-8);
        var composition = new TreeMap<String, Double>();
        OreAssay.standard("polyethylene_scrap").massPercent()
                .forEach((element, percent) -> composition.put(element, percent * .98));
        composition.put("Fe", 2.0);
        orders.put("polyethylene_scrap", feed.withInventory(new OreInventory(List.of(
                new OreLot("polyethylene_scrap", "contaminated-feed", feed.supplyKg(), new OreAssay(composition))))));
        var contaminated = state.withCommercialHubs(List.of(hub.withInventory(state.turn(), hub.currentStoredWeightKg(), orders)));

        var plan = plan(contaminated);
        assertEquals(88200, plan.recipe().outputsKg().get("recycled_polyethylene"), 1e-6);
        var receipt = plan.complete(1, state.turn()).latestReceipt();
        assertEquals(2000, receipt.residue().elementsKg().get("Fe"), 1e-6);
        assertConserved(receipt);
    }

    @Test void paidProductionAndCurrentFormatSavePreserveTheActualTailingsAssay() throws Exception {
        var result = execute(world());
        var account = account(result);
        assertEquals(90000, account.producedKg().get("recycled_polyethylene"), 1e-6);
        assertEquals(50000, result.productionEnergyKwh().get("earth"), 1e-6);
        assertEquals(10000, account.refineryState().storedKg(), 1e-6);
        assertConserved(account.refineryState().latestReceipt());

        var state = apply(world(), result);
        var manager = new SaveGameManager(directory);
        var file = manager.save("refinery-tailings", state, 1, GameClock.START_TIME.toString());
        var restored = manager.load(file.toFile()).toGameState(state.turn(), state.status());
        var saved = RefineryProcess.inventory(restored, "factory");
        assertEquals(account.refineryState().tailings(), saved.tailings());
        assertEquals(account.refineryState().latestReceipt(), saved.latestReceipt());
        assertConserved(saved.latestReceipt());
    }

    private RefineryProcess.Plan plan(GameState state) {
        var facility = state.industrialFacilities().getFirst();
        return RefineryProcess.plan(state, facility, RefineryProcess.inventory(state, facility.id()));
    }

    private void assertConserved(RefineryState.Receipt receipt) throws Exception {
        var actual = new TreeMap<>(receipt.residue().elementsKg());
        for (var product : receipt.productsKg().entrySet()) {
            var material = DataModelLoader.loadMaterials().stream()
                    .filter(m -> m.id().equals(product.getKey())).findFirst().orElseThrow();
            material.composition().forEach((element, fraction) ->
                    actual.merge(element, product.getValue() * fraction / 100, Double::sum));
        }
        assertEquals(receipt.intake().elementsKg().keySet(), actual.keySet());
        receipt.intake().elementsKg().forEach((element, mass) ->
                assertEquals(mass, actual.get(element), 1e-6, element));
        assertEquals(receipt.intake().massKg(), receipt.residue().massKg()
                + receipt.productsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
    }

    private IndustryMarketProcessor.TurnResult execute(GameState state) {
        return new IndustryMarketProcessor().process(state, Map.of("factory", 1000), Map.of(), Map.of("factory", 1000),
                Map.of("factory", new ProductionWork.EnergyBudget(50000, 50000)));
    }

    private IndustryAccount account(IndustryMarketProcessor.TurnResult result) {
        return result.industryAccounts().stream().filter(a -> a.facilityId().equals("factory")).findFirst().orElseThrow();
    }

    private GameState apply(GameState state, IndustryMarketProcessor.TurnResult result) {
        return state.toBuilder().empires(result.empires()).corporations(result.corporations())
                .industryAccounts(result.industryAccounts()).commercialHubs(result.hubs())
                .marketAccounts(result.marketAccounts()).build();
    }

    private GameState world() throws Exception {
        var application = "polyethylene_recycling";
        var known = List.of("electricity", "industrial_production", "polyethylene_polymerization", application);
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0,
                List.of("sol"), List.of(), Map.of(), known, List.of());
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", application,
                "owner", IndustrialFacility.PUBLIC_STATE, 1, 1000, "industrial_worker", false, 0));
        var inputs = Map.of("polyethylene_scrap", new MarketOrder("polyethylene_scrap", 100000, 1e9,
                        MarketProcessor.basePricePerKg("polyethylene_scrap"), 0),
                "purified_water", new MarketOrder("purified_water", 2000, 1e9,
                        MarketProcessor.basePricePerKg("purified_water"), 0),
                "recycled_polyethylene", new MarketOrder("recycled_polyethylene", 0, 1e9,
                        MarketProcessor.basePricePerKg("recycled_polyethylene"), 0),
                "kiln_water_vapor", new MarketOrder("kiln_water_vapor", 0, 1e9,
                        MarketProcessor.basePricePerKg("kiln_water_vapor"), 0));
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .industrialFacilities(List.of(facility))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e12, 102000, 10, inputs)))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e9)))
                .marketAccounts(List.of(new MarketAccount("hub", 0))).build();
    }
}
