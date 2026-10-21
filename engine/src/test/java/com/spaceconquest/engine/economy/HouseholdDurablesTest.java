package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class HouseholdDurablesTest {
    @TempDir Path directory;

    @Test void purchasesBecomeOwnedLotsInsteadOfVanishingAndNewPurchasesCannotImmediatelyRetire() throws Exception {
        var state = world(); var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
        orders.put("luxury_goods", orders.get("luxury_goods").withInventory(new OreInventory(List.of(
                new OreLot("luxury_goods", "actual:atypical", 10_000, new OreAssay(Map.of("Au", 1.0, "Cu", 99.0)))))));
        state = state.withCommercialHubs(List.of(hub.withInventory(1, hub.currentStoredWeightKg(), orders)));
        var before = durableElements(state);
        var result = new HouseholdEconomyProcessor().process(state, DataModelLoader.loadRaces());
        var account = result.householdAccounts().getFirst(); var goods = account.durables();
        assertTrue(goods.assets().massKg("consumer_goods") > 0);
        assertTrue(goods.assets().massKg("luxury_goods") > 0);
        assertTrue(goods.collected().lots().isEmpty());
        assertTrue(goods.wasteElementsKg().isEmpty());
        var after = state.withHouseholdAccounts(result.householdAccounts()).withCommercialHubs(result.commercialHubs());
        assertElements(before, durableElements(after));
        assertEquals(10_000, account.savingsCredits() + result.marketAccounts().stream()
                .mapToDouble(MarketAccount::unsettledSalesCredits).sum(), 1e-8);
        assertSame(goods, goods.retire(state.turn(), account.professionId()));
    }

    @Test void retirementIsFiniteConservesActualAssaysAndCannotRepeatInTheSameTurn() {
        var original = new HouseholdDurables(0, stock("luxury_goods", 1_095), null, Map.of(), Map.of(), 0);
        var retired = original.retire(1, "scientist");
        assertEquals(1, retired.retiredKg().get("luxury_goods"), 1e-9);
        assertEquals(.85, retired.collected().massKg("discarded_luxury_goods"), 1e-9);
        assertEquals(.15, retired.wasteElementsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertSame(retired, retired.retire(1, "scientist"));
        assertSame(retired, retired.retire(0, "scientist"));
        assertElements(elements(original), elements(retired));
        assertElements(elements(original), elements(retired.retire(2, "scientist")));
        assertTrue(retired.collected().assay("discarded_luxury_goods", .85).massPercent().containsKey("Au"));
        assertTrue(HouseholdDurables.empty().retire(1, "scientist").collected().lots().isEmpty());
    }

    @Test void replacementAndGrowthDemandUseOwnedAssetsAndShrinkageDoesNotDestroyPossessions() {
        var policy = HouseholdDemandPolicy.load();
        var owned = new HouseholdDurables(0, stock("consumer_goods", 7_300).plus(stock("luxury_goods", 3_285)),
                null, Map.of(), Map.of(), 0).retire(1, "scientist");
        var replacement = policy.purchases("scientist", 1_000, owned);
        assertEquals(10, replacement.consumerKg(), 1e-8);
        assertEquals(3, replacement.luxuryKg(), 1e-8);
        assertTrue(policy.purchases("scientist", 2_000, owned).consumerKg() > replacement.consumerKg());
        assertEquals(0, policy.purchases("scientist", 500, owned).consumerKg());
        assertEquals(0, policy.purchases("scientist", 500, owned).luxuryKg());
        assertEquals(7_290, owned.assets().massKg("consumer_goods"), 1e-8);
        assertTrue(policy.purchases("scientist", 1_000, HouseholdDurables.empty().retire(1, "scientist")).consumerKg() > replacement.consumerKg());
    }

    @Test void professionChangesAndExtinctGroupsPreserveAllPrivateCustody() {
        var farmer = account("farmer", 100).withDurables(new HouseholdDurables(0, stock("consumer_goods", 100), null, Map.of(), Map.of(), 0));
        var scientist = account("scientist", 100).withDurables(new HouseholdDurables(0, stock("luxury_goods", 100), null, Map.of(), Map.of(), 0));
        var previous = Map.of(farmer.key(), farmer, scientist.key(), scientist);
        var moved = HouseholdDurableCustody.allocate("earth", Map.of(farmer.key(), 60L, scientist.key(), 140L), previous);
        assertEquals(60, moved.get(farmer.key()).assets().massKg("consumer_goods"), 1e-9);
        assertEquals(40, moved.get(scientist.key()).assets().massKg("consumer_goods"), 1e-9);
        assertEquals(100, moved.get(scientist.key()).assets().massKg("luxury_goods"), 1e-9);
        var extinct = HouseholdDurableCustody.allocate("earth", Map.of(), previous);
        assertEquals(100, extinct.get(farmer.key()).assets().massKg("consumer_goods"), 1e-9);
        assertEquals(100, extinct.get(scientist.key()).assets().massKg("luxury_goods"), 1e-9);
        assertEquals(100, farmer.durables().assets().massKg("consumer_goods"), 1e-9);
        var abandoned = world().toBuilder().solarSystems(List.of()).householdAccounts(List.of(farmer)).build();
        var estate = new HouseholdEconomyProcessor().process(abandoned, List.of()).householdAccounts().getFirst();
        assertEquals(0, estate.headcount());
        assertTrue(estate.durables().assets().massKg("consumer_goods") > 0);
        assertElements(elements(farmer.durables()), elements(estate.durables()));
    }

    @Test void collectedGoodsSellOnlyAgainstRealLocalCashAndStorage() {
        var goods = new HouseholdDurables(1, null, stock("discarded_luxury_goods", 100), Map.of(), Map.of(), 0);
        var hubs = new LinkedHashMap<String, CommercialHub>();
        hubs.put("local", new CommercialHub("local", "earth", 0, 1_000, 0, 10, Map.of()));
        hubs.put("remote", new CommercialHub("remote", "another_body", 0, 1_000, 0, 10, Map.of()));
        var cash = new HashMap<String, MarketAccount>(); cash.put("local", new MarketAccount("local", 1));
        cash.put("remote", new MarketAccount("remote", 1_000_000));
        var sale = HouseholdGoodsMarket.sell(1, "earth", goods, hubs, cash);
        assertTrue(sale.credits() > 0 && sale.credits() <= 1);
        assertTrue(sale.goods().collected().massKg("discarded_luxury_goods") > 0);
        assertTrue(hubs.get("remote").activeOrders().isEmpty());
        assertEquals(1_000_000, cash.get("remote").unsettledSalesCredits());
        assertEquals(1, sale.credits() + cash.get("local").unsettledSalesCredits(), 1e-9);
        double sold = hubs.get("local").activeOrders().get("discarded_luxury_goods").supplyKg();
        assertEquals(100, sold + sale.goods().collected().massKg("discarded_luxury_goods"), 1e-8);
        var noMore = HouseholdGoodsMarket.sell(1, "earth", sale.goods(), hubs, cash);
        assertEquals(0, noMore.credits(), 1e-8);
    }

    @Test void currentSaveRetainsPossessionsScrapWasteAndReplacementForecast() throws Exception {
        var state = world(); var result = new HouseholdEconomyProcessor().process(state, DataModelLoader.loadRaces());
        state = state.withHouseholdAccounts(result.householdAccounts().stream()
                .map(a -> a.withDurables(a.durables().retire(2, a.professionId()))).toList()).withCommercialHubs(result.commercialHubs());
        var manager = new SaveGameManager(directory); var file = directory.resolve("durables.scsave").toFile();
        manager.save(file, state, 1, "2027-01-01T08:00:00");
        var loaded = manager.load(file).toGameState(state.turn(), "RUNNING");
        assertEquals(state.householdAccounts(), loaded.householdAccounts());
        assertElements(durableElements(state), durableElements(loaded));
        var policy = HouseholdDemandPolicy.load(); var people = state.solarSystems().getFirst().planets().getFirst().populations();
        assertEquals(policy.residents("earth", "sol", people, state.householdAccounts()),
                policy.residents("earth", "sol", people, loaded.householdAccounts()));
    }

    private HouseholdAccount account(String profession, long count) {
        return new HouseholdAccount("earth", "sol", "owner", "human", profession, count, 10_000, 0, 0, 0, 0,
                Map.of(), 1, 1, 0, 0, HouseholdWellbeing.healthy(), HouseholdEmployment.none());
    }
    private OreInventory stock(String material, double kg) {
        return new OreInventory(List.of(new OreLot(material, "finite:test:" + material, kg, OreAssay.standard(material))));
    }
    private Map<String, Double> elements(HouseholdDurables goods) {
        var result = new TreeMap<>(goods.wasteElementsKg());
        for (var inventory : List.of(goods.assets(), goods.collected())) for (var lot : inventory.lots())
            lot.assay().elementsKg(lot.massKg()).forEach((e, kg) -> result.merge(e, kg, Double::sum));
        return result;
    }
    private Map<String, Double> durableElements(GameState state) {
        var result = new TreeMap<String, Double>();
        state.householdAccounts().forEach(a -> elements(a.durables()).forEach((e, kg) -> result.merge(e, kg, Double::sum)));
        state.commercialHubs().forEach(h -> h.activeOrders().forEach((id, order) -> {
            if (id.equals("consumer_goods") || id.equals("luxury_goods") || id.startsWith("discarded_"))
                order.oreInventory().elementsKg(id, order.supplyKg()).forEach((e, kg) -> result.merge(e, kg, Double::sum));
        }));
        return result;
    }
    private void assertElements(Map<String, Double> before, Map<String, Double> after) {
        var elements = new HashSet<>(before.keySet()); elements.addAll(after.keySet());
        elements.forEach(e -> assertEquals(before.getOrDefault(e, 0.0), after.getOrDefault(e, 0.0), 1e-7, e));
    }
    private GameState world() {
        var people = List.of(new Population("human", Map.of(25, 1_000L)));
        var planet = new Planet("earth", "Earth", "", 1, 9.81, 1, 0, 1, "TERRESTRIAL", "BREATHABLE", true, .7, List.of(), List.of(), people);
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "Yellow", List.of(planet), List.of());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1_000, 0, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var hub = new CommercialHub("hub", "earth", 0, 100_000, 40_000, 10, Map.of(
                "food_matrix", new MarketOrder("food_matrix", 10_000, 0, 4, 0),
                "purified_water", new MarketOrder("purified_water", 10_000, 0, 1, 0),
                "consumer_goods", new MarketOrder("consumer_goods", 10_000, 0, 12, 0),
                "luxury_goods", new MarketOrder("luxury_goods", 10_000, 0, 24, 0)));
        return GameState.builder().turn(1).solarSystems(List.of(system)).empires(List.of(owner))
                .commercialHubs(List.of(hub)).householdAccounts(List.of(account("scientist", 1_000))).build();
    }
}
