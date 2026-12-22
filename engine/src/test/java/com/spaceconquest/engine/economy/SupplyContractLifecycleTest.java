package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SupplyContractLifecycleTest {
    @TempDir Path directory;
    static GameState contractHarvest(GameState state) {
        var hub = state.commercialHubs().getFirst(); var forecast = GridSupplyPricing.forecast(state);
        var offers = FacilitySupplyPricing.offers(state, hub, forecast.tariffs().getOrDefault("site", .02), forecast.productionEnergyKwh(), "producer");
        assertFalse(offers.isEmpty());
        for (var offer : offers) {
            long days = Math.max(1, (long) Math.ceil(offer.deliveryDays()));
            var next = SupplyProcurement.accept(state, "harvest-" + state.turn() + "-" + offer.materialId(), "producer", "hub",
                    offer.materialId(), offer.quantityKg() * days,
                    offer.retailPricePerKg() * IndustryMarketProcessor.WHOLESALE_SHARE * 1.1,
                    state.turn() + days + 7);
            assertNotSame(state, next); state = next;
        }
        return state;
    }
    @Test void aSavedFundedContractPaysOnlyForAnActualPoweredHarvest() throws Exception {
        var initial = BusinessTestWorld.create("hydroponic_growth_arrays"); var state = contractHarvest(initial);
        assertEquals(initial.commercialHubs(), state.commercialHubs()); assertEquals(initial.corporations(), state.corporations());
        assertEquals(1e8, state.marketAccounts().getFirst().unsettledSalesCredits() + state.businessLedger().escrowCredits(), 1e-6);
        var engine = new SpaceConquestEngine(42); engine.applyGameState(state);
        for (int day = 0; day < 9; day++) engine.stepTurn();
        var growing = engine.getGameState();
        assertTrue(growing.businessLedger().contracts().stream().allMatch(c -> c.deliveredKg() == 0));
        var farm = growing.industryAccounts().stream().filter(a -> a.facilityId().equals("producer")).findFirst().orElseThrow();
        assertTrue(farm.farmingState().cultivatedBatches() > 0);
        var saves = new SaveGameManager(directory); var file = directory.resolve("growing.scsave").toFile();
        saves.save(file, growing, 1, GameClock.START_TIME.toString());
        var resumed = new SpaceConquestEngine(42); resumed.applyGameState(saves.load(file).toGameState(growing.turn(), growing.status()));
        double produced = 0;
        for (int day = 9; day < 35; day++) {
            engine.stepTurn(); resumed.stepTurn();
            produced += resumed.getGameState().industryAccounts().stream().filter(a -> a.facilityId().equals("producer"))
                    .mapToDouble(a -> a.producedKg().getOrDefault("food_matrix", 0.0)).sum();
        }
        var end = resumed.getGameState();
        assertTrue(produced > 0);
        var originalOrders = end.businessLedger().contracts().stream().filter(c -> c.id().startsWith("harvest-0-")).toList();
        assertEquals(state.businessLedger().contracts().size(), originalOrders.size());
        assertTrue(originalOrders.stream().allMatch(c -> c.deliveredKg() > 0), originalOrders.toString());
        assertTrue(originalOrders.stream().allMatch(c -> SupplyContract.OPEN.equals(c.status())), originalOrders.toString());
        assertTrue(originalOrders.stream().mapToDouble(SupplyContract::escrowCredits).sum() > 0);
        assertEquals(engine.getGameState().businessLedger(), end.businessLedger());
        assertEquals(engine.getGameState().corporations(), end.corporations());
        assertEquals(0, end.businessLedger().serviceClearingCredits(),
                "local facility upkeep is paid directly to local service workers");
    }
    @Test void expiryRefundsOnlyUnspentEscrowAndAnUnfundedRequestCreatesNothing() throws Exception {
        var initial = BusinessTestWorld.create("hydroponic_growth_arrays"); var state = contractHarvest(initial);
        var expired = SupplyProcurement.prepare(state.withTurn(100));
        assertEquals(1e8, expired.marketAccounts().getFirst().unsettledSalesCredits() + expired.businessLedger().escrowCredits(), 1e-6);
        assertEquals(initial.commercialHubs(), expired.commercialHubs()); assertEquals(initial.corporations(), expired.corporations());
        assertTrue(expired.businessLedger().contracts().stream().filter(c -> c.id().startsWith("harvest-0-"))
                .allMatch(c -> SupplyContract.EXPIRED.equals(c.status())));
        var poor = initial.toBuilder().marketAccounts(List.of(new MarketAccount("hub", 0))).build();
        assertSame(poor, SupplyProcurement.accept(poor, "unfunded", "producer", "hub", "food_matrix", 10, 1000, 40));
    }
    @Test void anUnprofitablePrivateFacilityPausesAndAFundedContractCanRestartIt() throws Exception {
        var initial = BusinessTestWorld.create("hydroponic_growth_arrays");
        var paused = BusinessOperatingPlan.prepare(initial);
        assertFalse(paused.businessLedger().operatingDecisions().get("producer").operate());
        var restart = BusinessOperatingPlan.prepare(contractHarvest(paused));
        assertTrue(restart.businessLedger().operatingDecisions().get("producer").operate());
        assertEquals(initial.industrialFacilities(), restart.industrialFacilities());
    }
    @Test void automaticLongLeadOrdersUseOnlyAffordableBuyerCashBeforeStocksRunOut() throws Exception {
        var state = BusinessTestWorld.create("hydroponic_growth_arrays");
        state = state.toBuilder().marketAccounts(List.of(new MarketAccount("hub", 10000))).build();
        var next = SupplyProcurement.prepare(state);
        assertTrue(next.businessLedger().escrowCredits() > 0);
        assertEquals(10000, next.businessLedger().escrowCredits()
                + next.marketAccounts().getFirst().unsettledSalesCredits(), 1e-8);
        assertEquals(state.commercialHubs(), next.commercialHubs());
        assertEquals(state.corporations(), next.corporations());
        assertTrue(BusinessOperatingPlan.prepare(next).businessLedger().operatingDecisions().get("producer").operate());
    }
    @Test void automaticContractsPayTheMarketBidWhenItExceedsTheCostFloor() throws Exception {
        var state = BusinessTestWorld.create("hydroponic_growth_arrays");
        var hub = state.commercialHubs().getFirst();
        var orders = new HashMap<>(hub.activeOrders());
        var crops = orders.get("harvested_crops");
        double marketBid = 200;
        orders.put("harvested_crops", new MarketOrder(crops.resourceId(), crops.supplyKg(),
                crops.demandKg(), marketBid, crops.shortcomingScore(), crops.oreInventory()));
        state = state.withCommercialHubs(List.of(hub.withInventory(state.turn(), hub.currentStoredWeightKg(), orders)));

        var bought = SupplyProcurement.prepare(state);

        var contract = bought.businessLedger().contracts().stream()
                .filter(item -> item.materialId().equals("harvested_crops"))
                .findFirst().orElseThrow();
        assertEquals(marketBid * IndustryMarketProcessor.WHOLESALE_SHARE, contract.pricePerKg(), 1e-8);
        assertTrue(contract.escrowCredits() > 0);
    }
    @Test void acceptedObligationsContinueWhenInputPricesRiseAfterAgreement() throws Exception {
        var state = contractHarvest(BusinessTestWorld.create("hydroponic_growth_arrays"));
        var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders()); var old = orders.get("carbon_dioxide_gas");
        orders.put(old.resourceId(), new MarketOrder(old.resourceId(), old.supplyKg(), old.demandKg(), old.pricePerKg() * 1000, 0));
        var changed = state.withCommercialHubs(List.of(hub.withInventory(0, hub.currentStoredWeightKg(), orders)));
        var plan = BusinessOperatingPlan.prepare(changed).businessLedger().operatingDecisions().get("producer");
        assertTrue(plan.operate()); assertTrue(plan.expectedReceipts() < plan.requiredReceipts());
        assertTrue(plan.reason().startsWith("Fulfilling funded contract"));
    }
    @Test void aFundedByproductBuyerCanSupportRealMixedOutputWithoutASpeculativePrimaryBuyer() throws Exception {
        var state = BusinessTestWorld.create("hydroponic_growth_arrays"); var original = state.industrialFacilities().getFirst();
        var smelter = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(original.id(), original.planetId(), "pyro_iron_smelting", original.ownerEntityId(), original.ownershipType(),
                1, 100, "industrial_worker", false, 0));
        var facilities = new ArrayList<>(state.industrialFacilities()); facilities.set(0, smelter);
        var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
        orders.put("iron_ore", new MarketOrder("iron_ore", 1e6, 0, 2, 0)); orders.put("carbon", new MarketOrder("carbon", 1e6, 0, 2, 0));
        orders.put("metallurgical_coke", new MarketOrder("metallurgical_coke", 1e6, 0, 2, 0));
        orders.put("limestone", new MarketOrder("limestone", 1e6, 0, 2, 0));
        state = state.toBuilder().industrialFacilities(facilities).commercialHubs(List.of(hub.withInventory(0,
                orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders))).build();
        state = BusinessTestWorld.stockMaintenanceMaterials(state);
        hub = state.commercialHubs().getFirst(); orders = new HashMap<>(hub.activeOrders());
        var withConsumer = new ArrayList<>(facilities);
        withConsumer.add(new IndustrialFacility("consumer", original.planetId(), original.applicationId(), original.ownerEntityId(), original.ownershipType(),
                original.tier(), original.allocatedWorkers(), original.workerProfessionId(), false, 0, original.productionEquipment()));
        var depletedOrders = new HashMap<>(orders); var existingGas = depletedOrders.get("carbon_dioxide_gas");
        depletedOrders.put("carbon_dioxide_gas", new MarketOrder("carbon_dioxide_gas", 0, existingGas.demandKg(), existingGas.pricePerKg(), 0));
        var autoStart = state.withIndustrialFacilities(withConsumer).withCommercialHubs(List.of(hub.withInventory(0,
                depletedOrders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), depletedOrders)));
        var automatic = SupplyProcurement.prepare(autoStart);
        assertTrue(automatic.businessLedger().contracts().stream().anyMatch(c -> c.facilityId().equals("producer")
                && c.materialId().equals("carbon_dioxide_gas") && c.escrowCredits() > 0));
        assertEquals(autoStart.commercialHubs(), automatic.commercialHubs());
        var engine = new SpaceConquestEngine(42); engine.applyGameState(automatic);
        double carbonProduced = 0, carbonSold = 0, pigIronProduced = 0, pigIronSold = 0;
        for (int day = 0; day < 20; day++) {
            engine.stepTurn();
            var daily = engine.getGameState().industryAccounts().stream()
                    .filter(account -> account.facilityId().equals("producer")).findFirst().orElseThrow();
            carbonProduced += daily.producedKg().getOrDefault("carbon_dioxide_gas", 0.0);
            carbonSold += daily.soldKg().getOrDefault("carbon_dioxide_gas", 0.0);
            pigIronProduced += daily.producedKg().getOrDefault("pig_iron", 0.0);
            pigIronSold += daily.soldKg().getOrDefault("pig_iron", 0.0);
        }
        var end = engine.getGameState();
        var receipt = end.industryAccounts().stream().filter(account -> account.facilityId().equals("producer")).findFirst().orElseThrow();
        var byproductOrder = end.businessLedger().contracts().stream()
                .filter(contract -> contract.facilityId().equals("producer")
                        && contract.materialId().equals("carbon_dioxide_gas"))
                .findFirst().orElseThrow();
        assertTrue(byproductOrder.deliveredKg() > 0);
        assertTrue(carbonProduced > 0);
        assertTrue(pigIronProduced > 0);
        assertTrue(carbonProduced >= carbonSold);
        assertTrue(byproductOrder.deliveredKg() <= carbonSold);
        assertEquals(pigIronProduced, pigIronSold + receipt.unsoldStockKg().getOrDefault("pig_iron", 0.0), 1e-6);
    }
}
