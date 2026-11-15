package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.market.MarketDemandProcessor;
import com.spaceconquest.engine.scenario.StartingEconomySeeder;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class HouseholdDemandPolicyTest {
    @TempDir Path directory;

    @Test void differentStrataHaveDifferentPaidLocalDemandAtEqualHeadcount() throws Exception {
        double previousConsumer = 0, previousLuxury = -1;
        for (String profession : List.of("farmer", "technician", "scientist")) {
            var state = world(profession, 10_000, 1_000);
            var races = DataModelLoader.loadRaces();
            var forecast = new MarketDemandProcessor().refresh(state, races).getFirst();
            double consumer = forecast.activeOrders().get("consumer_goods").demandKg();
            var luxuryOrder = forecast.activeOrders().get("luxury_goods");
            double luxury = luxuryOrder == null ? 0 : luxuryOrder.demandKg();
            assertTrue(consumer > previousConsumer);
            assertTrue(luxury > previousLuxury);
            var result = new HouseholdEconomyProcessor().process(state, races);
            var hub = result.commercialHubs().getFirst();
            assertEquals(consumer, 10_000 - hub.activeOrders().get("consumer_goods").supplyKg(), 1e-9);
            assertEquals(luxury, 1_000 - hub.activeOrders().get("luxury_goods").supplyKg(), 1e-9);
            var household = result.householdAccounts().getFirst();
            assertTrue(household.secondaryNeedsMetFraction() > 0 && household.secondaryNeedsMetFraction() < 1);
            if (luxury == 0) assertEquals(1, household.luxuryNeedsMetFraction());
            else assertTrue(household.luxuryNeedsMetFraction() > 0 && household.luxuryNeedsMetFraction() < 1);
            assertEquals(0, household.welfareIncomeCredits());
            assertEquals(10_000 - household.savingsCredits(), household.marketSpendingCredits(), 1e-9);
            assertEquals(household.marketSpendingCredits(), result.marketAccounts().getFirst().unsettledSalesCredits(), 1e-9);
            previousConsumer = consumer; previousLuxury = luxury;
        }
    }

    @Test void absentLuxuryDoesNotPenalizeBasicStrataOrCreateAnUnfundedBasicNeed() throws Exception {
        var races = DataModelLoader.loadRaces();
        var basic = new HouseholdEconomyProcessor().process(world("farmer", 10_000, 0), races).householdAccounts().getFirst();
        var affluent = new HouseholdEconomyProcessor().process(world("scientist", 10_000, 0), races).householdAccounts().getFirst();
        assertEquals(1, basic.luxuryNeedsMetFraction());
        assertEquals(0, affluent.luxuryNeedsMetFraction());
        assertTrue(affluent.unmetBasicKg().isEmpty());
        assertEquals(0, affluent.welfareIncomeCredits());
        var settledBasic = basic.withElectricitySettlement(0, 0);
        var settledAffluent = affluent.withElectricitySettlement(0, 0);
        assertTrue(settledBasic.wellbeing().wellbeingIndex() > settledAffluent.wellbeing().wellbeingIndex());
    }

    @Test void welfareCoversBasicsWithoutFundingTheHigherStratumLuxuryExpectation() throws Exception {
        var state = world("scientist", 0, 1_000);
        var result = new HouseholdEconomyProcessor().process(state, DataModelLoader.loadRaces());
        var household = result.householdAccounts().getFirst();
        assertEquals(600, household.welfareIncomeCredits(), 1e-9);
        assertEquals(600, household.marketSpendingCredits(), 1e-9);
        assertEquals(0, household.savingsCredits());
        assertTrue(household.unmetBasicKg().isEmpty());
        assertEquals(0, household.secondaryNeedsMetFraction());
        assertEquals(0, household.luxuryNeedsMetFraction());
        assertEquals(1_000, result.commercialHubs().getFirst().activeOrders().get("luxury_goods").supplyKg());
    }

    @Test void remoteLuxuryStockDoesNotSatisfyLocalHouseholds() throws Exception {
        var state = world("scientist", 10_000, 0);
        var remote = new CommercialHub("remote", "another_body", 0, 10_000, 1_000, 10,
                Map.of("luxury_goods", new MarketOrder("luxury_goods", 1_000, 0, 24, 0)));
        state = state.withCommercialHubs(List.of(state.commercialHubs().getFirst(), remote));
        var result = new HouseholdEconomyProcessor().process(state, DataModelLoader.loadRaces());
        assertEquals(0, result.householdAccounts().getFirst().luxuryNeedsMetFraction());
        assertEquals(1_000, result.commercialHubs().stream().filter(h -> h.id().equals("remote"))
                .findFirst().orElseThrow().activeOrders().get("luxury_goods").supplyKg());
    }

    @Test void openingReservesUseTheSameFallbackPopulationBasket() throws Exception {
        var population = new Population("human", Map.of(25, 1_000L));
        var seeder = new StartingEconomySeeder(DataModelLoader.loadRaces());
        var hub = seeder.createOpeningHub("market", "earth", "BREATHABLE", List.of(population), 10)
                .withTransactionProfitMarginRate(0);
        var owner = world("farmer", 0, 0).empires().getFirst();
        var stockedOrders = new HashMap<>(hub.activeOrders());
        stockedOrders.put("consumer_goods", stockedOrders.get("consumer_goods").withSupply(10_000));
        var stockedHub = hub.withInventory(0, stockedOrders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), stockedOrders);
        var state = world("farmer", 0, 0).toBuilder().householdAccounts(List.of()).commercialHubs(List.of(stockedHub)).build();
        var households = seeder.createOpeningHouseholds(state.solarSystems(), List.of(owner));
        state = state.toBuilder().householdAccounts(households).build();
        var forecast = new MarketDemandProcessor().refresh(state, DataModelLoader.loadRaces()).getFirst();
        for (String material : List.of("consumer_goods", "luxury_goods")) {
            double desired = forecast.activeOrders().get(material).demandKg();
            assertEquals(desired, hub.activeOrders().get(material).demandKg(), 1e-9);
            assertEquals(desired * 7, hub.activeOrders().get(material).supplyKg(), 1e-9);
        }
        households.forEach(a -> { assertFalse(a.durables().assets().lots().isEmpty()); assertEquals(1, a.secondaryNeedsMetFraction()); });
        var policy = HouseholdDemandPolicy.load();
        var initialized = households.stream().map(a -> policy.purchases(a.professionId(), a.headcount(), a.durables().retire(0, a.professionId())))
                .reduce(new HouseholdDemandPolicy.Needs(0, 0), HouseholdDemandPolicy.Needs::plus);
        assertEquals(initialized.consumerKg(), hub.activeOrders().get("consumer_goods").demandKg(), 1e-9);
        assertEquals(initialized.luxuryKg(), hub.activeOrders().get("luxury_goods").demandKg(), 1e-9);
        var replacement = policy.replacementResidents("earth", List.of(population));
        assertEquals(replacement.consumerKg(), initialized.consumerKg(), 1e-9);
        assertEquals(replacement.luxuryKg(), initialized.luxuryKg(), 1e-9);
        var file = directory.resolve("opening-households.scsave").toFile();
        var manager = new SaveGameManager(directory);
        manager.save(file, state, 1, "2027-01-01T08:00:00");
        assertEquals(households, manager.load(file).toGameState(0, "RUNNING").householdAccounts());
    }

    @Test void startingPossessionsRespectStrataAndRemainFiniteAfterWear() {
        var endowment = com.spaceconquest.engine.scenario.StartingHouseholdEndowment.load();
        var policy = HouseholdDemandPolicy.load();
        for (String profession : List.of("farmer", "technician", "scientist")) {
            var goods = endowment.possessions(profession, 1000);
            var daily = policy.needs(profession, 1000);
            assertEquals(daily.consumerKg() * 730, goods.assets().massKg("consumer_goods"), 1e-9);
            assertEquals(daily.luxuryKg() * 1095, goods.assets().massKg("luxury_goods"), 1e-9);
            var worn = goods.retire(0, profession);
            var purchases = policy.purchases(profession, 1000, worn);
            assertEquals(policy.replacementNeeds(profession, 1000).consumerKg(), purchases.consumerKg(), 1e-9);
            assertEquals(policy.replacementNeeds(profession, 1000).luxuryKg(), purchases.luxuryKg(), 1e-9);
            double total = goods.assets().lots().stream().mapToDouble(l -> l.massKg()).sum();
            assertEquals(total, worn.assets().lots().stream().mapToDouble(l -> l.massKg()).sum()
                    + worn.collected().lots().stream().mapToDouble(l -> l.massKg()).sum()
                    + worn.wasteElementsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-8);
        }
        assertTrue(endowment.possessions("scientist", 0).assets().lots().isEmpty());
        var depleted = new com.spaceconquest.engine.scenario.StartingHouseholdEndowment(
                Map.of("consumer_goods", 0.5, "luxury_goods", 0.25));
        assertEquals(0.5, policy.fulfillment("consumer_goods", 10, depleted.possessions("scientist", 1000)), 1e-9);
    }

    @Test void currentFormatSavePreservesHouseholdDemandAndFulfillment() throws Exception {
        var state = world("scientist", 10_000, 0);
        var result = new HouseholdEconomyProcessor().process(state, DataModelLoader.loadRaces());
        state = state.toBuilder().householdAccounts(result.householdAccounts()).commercialHubs(result.commercialHubs())
                .marketAccounts(result.marketAccounts()).build();
        var manager = new SaveGameManager(directory);
        var file = directory.resolve("households.scsave").toFile();
        manager.save(file, state, 1, "2027-01-01T08:00:00");
        var loaded = manager.load(file).toGameState(0, "RUNNING");
        assertEquals(state.householdAccounts(), loaded.householdAccounts());
        assertEquals(new MarketDemandProcessor().refresh(state, DataModelLoader.loadRaces()),
                new MarketDemandProcessor().refresh(loaded, DataModelLoader.loadRaces()));
    }

    private GameState world(String profession, double savings, double luxuryStock) {
        var population = new Population("human", Map.of(25, 1_000L));
        var planet = new Planet("earth", "Earth", "", 1, 9.81, 0, 0, 1,
                "TERRESTRIAL", "BREATHABLE", true, 0.5, List.of(), List.of(), List.of(population));
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "Yellow", List.of(planet), List.of());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 10_000, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var account = new HouseholdAccount("earth", "sol", "owner", "human", profession, 1_000,
                savings, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0, HouseholdWellbeing.healthy(), HouseholdEmployment.none());
        var hub = new CommercialHub("market", "earth", 0, 100_000, 22_000 + luxuryStock, 10,
                Map.of("food_matrix", new MarketOrder("food_matrix", 10_000, 0, 4, 0),
                "purified_water", new MarketOrder("purified_water", 10_000, 0, 1, 0),
                        "fine_food", new MarketOrder("fine_food", 1_000, 0, 8, 0),
                        "exclusive_food", new MarketOrder("exclusive_food", 1_000, 0, 24, 0),
                        "consumer_goods", new MarketOrder("consumer_goods", 10_000, 0, 12, 0),
                        "luxury_goods", new MarketOrder("luxury_goods", luxuryStock, 0, 24, 0)))
                .withTransactionProfitMarginRate(0);
        return GameState.builder().solarSystems(List.of(system)).empires(List.of(owner))
                .householdAccounts(List.of(account)).commercialHubs(List.of(hub)).build();
    }
}
