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
        orders.put("consumer_goods", orders.get("consumer_goods").withInventory(new OreInventory(List.of(
                new OreLot("consumer_goods", "actual:standard", 10_000, OreAssay.standard("consumer_goods"))))));
        orders.put("luxury_goods", orders.get("luxury_goods").withInventory(new OreInventory(List.of(
                new OreLot("luxury_goods", "actual:atypical", 10_000, new OreAssay(Map.of("Au", 1.0, "Cu", 99.0)))))));
        state = state.withCommercialHubs(List.of(hub.withInventory(1, hub.currentStoredWeightKg(), orders)));
        var beforeLuxuryGoods = materialElements(state, "luxury_goods");
        var result = new HouseholdEconomyProcessor().process(state, DataModelLoader.loadRaces());
        var accounts = result.householdAccounts();
        assertTrue(accounts.stream().mapToDouble(a -> a.durables().assets().massKg("consumer_goods")).sum() > 0);
        assertTrue(accounts.stream().mapToDouble(a -> a.durables().assets().massKg("luxury_goods")).sum() > 0);
        assertTrue(accounts.stream().allMatch(a -> a.durables().collected().lots().isEmpty()));
        assertTrue(accounts.stream().allMatch(a -> a.durables().wasteElementsKg().isEmpty()));
        var after = state.withHouseholdAccounts(result.householdAccounts()).withCommercialHubs(result.commercialHubs());
        assertElements(beforeLuxuryGoods, materialElements(after, "luxury_goods"));
        long turn = state.turn();
        accounts.forEach(a -> assertSame(a.durables(), a.durables().retire(turn, a.professionId())));
    }

    @Test void retirementIsFiniteConservesActualAssaysAndCannotRepeatInTheSameTurn() {
        var policy = HouseholdDemandPolicy.load();
        assertEquals(.22, policy.durables().get("luxury_goods").collectionFraction(), 1e-9);
        assertEquals(.04, policy.durables().get("luxury_goods").embeddedComponents()
                .get("ndfeb_magnets").collectionFraction(), 1e-9);
        assertEquals(.04, policy.durables().get("luxury_goods").embeddedComponents()
                .get("ndfeb_magnets").collectionFractionPerLevel(), 1e-9);
        var original = new HouseholdDurables(0, stock("luxury_goods", 43_800_000), null, Map.of(), Map.of(), 0);
        assertEquals(0, original.retire(1, "scientist").collected()
                .massKg("discarded_ndfeb_magnet_assemblies"), 1e-9);
        assertEquals(4, original.retire(1, "scientist", Map.of("household_ndfeb_magnet_preparation", 2))
                .collected().massKg("discarded_ndfeb_magnet_assemblies"), 1e-9);
        var retired = original.retire(1, "scientist", Map.of("household_ndfeb_magnet_preparation", 1));
        assertEquals(40_000, retired.retiredKg().get("luxury_goods"), 1e-9);
        assertEquals(8_789, retired.collected().massKg("discarded_luxury_goods"), 1e-9);
        assertEquals(2, retired.collected().massKg("discarded_ndfeb_magnet_assemblies"), 1e-9);
        assertEquals(31_209, retired.wasteElementsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertSame(retired, retired.retire(1, "scientist"));
        assertSame(retired, retired.retire(0, "scientist"));
        assertElementsRounded(elements(original), elements(retired));
        assertElementsRounded(elements(original), elements(retired.retire(2, "scientist",
                Map.of("household_ndfeb_magnet_preparation", 1))));
        assertTrue(retired.collected().assay("discarded_luxury_goods", 8_789).massPercent().containsKey("Au"));
        assertTrue(retired.collected().assay("discarded_luxury_goods", 8_789).massPercent().containsKey("La"));
        assertFalse(retired.collected().assay("discarded_luxury_goods", 8_789).massPercent().containsKey("Nd"));
        assertEquals(Map.of("B", 1.0, "Dy", 2.0, "Fe", 68.0, "Nd", 25.0, "Pr", 4.0),
                retired.collected().assay("discarded_ndfeb_magnet_assemblies", 2).massPercent());
        assertTrue(HouseholdDurables.empty().retire(1, "scientist").collected().lots().isEmpty());
    }

    @Test void consumerGoodsRetirementSeparatesAluminumMagnesiumScrapAtResearchScaledCollectionRate() {
        var policy = HouseholdDemandPolicy.load();
        var component = policy.durables().get("consumer_goods").embeddedComponents().get("aluminum_magnesium_alloy");
        assertEquals(0.025, component.kgPerKg(), 1e-9);
        assertEquals("aluminum_magnesium_scrap", component.discardedMaterialId());
        assertEquals(0.22, component.collectionFraction(), 1e-9);
        assertEquals(0.02, component.collectionFractionPerLevel(), 1e-9);

        double stockKg = policy.serviceLifeDays("consumer_goods", "scientist") * 100_000;
        var original = new HouseholdDurables(0, stock("consumer_goods", stockKg), null, Map.of(), Map.of(), 0);
        assertEquals(0, original.retire(1, "scientist").collected().massKg("aluminum_magnesium_scrap"));
        var baseline = original.retire(1, "scientist", Map.of("consumer_goods_scrap_sorting", 1));
        var improved = original.retire(1, "scientist", Map.of("consumer_goods_scrap_sorting", 2));
        double retiredKg = baseline.retiredKg().get("consumer_goods");
        assertEquals(retiredKg * 0.025 * 0.22,
                baseline.collected().massKg("aluminum_magnesium_scrap"), 1e-6);
        assertEquals(retiredKg * 0.025 * 0.24,
                improved.collected().massKg("aluminum_magnesium_scrap"), 1e-6);
        assertEquals(Map.of("Al", 95.0, "Mg", 5.0), baseline.collected()
                .assay("aluminum_magnesium_scrap", baseline.collected().massKg("aluminum_magnesium_scrap"))
                .massPercent());
        assertElementsRounded(elements(original), elements(baseline));
    }

    @Test void replacementAndGrowthDemandUseOwnedAssetsAndShrinkageDoesNotDestroyPossessions() {
        var policy = HouseholdDemandPolicy.load();
        double consumerTarget = policy.stockTargetKg("consumer_goods", policy.needs("scientist", 1_000).consumerKg());
        double luxuryTarget = policy.stockTargetKg("luxury_goods", policy.needs("scientist", 1_000).luxuryKg());
        var owned = new HouseholdDurables(0, stock("consumer_goods", consumerTarget).plus(stock("luxury_goods", luxuryTarget)),
                null, Map.of(), Map.of(), 0).retire(1, "scientist");
        var replacement = policy.purchases("scientist", 1_000, owned);
        double consumerReplacement = PhysicalUnitRounding.kilograms(consumerTarget
                / policy.serviceLifeDays("consumer_goods", "scientist"));
        double luxuryReplacement = PhysicalUnitRounding.kilograms(luxuryTarget
                / policy.serviceLifeDays("luxury_goods", "scientist"));
        assertEquals(consumerReplacement, replacement.consumerKg(), 1e-8);
        assertEquals(luxuryReplacement, replacement.luxuryKg(), 1e-8);
        assertTrue(policy.purchases("scientist", 2_000, owned).consumerKg() > replacement.consumerKg());
        assertEquals(0, policy.purchases("scientist", 500, owned).consumerKg());
        assertEquals(0, policy.purchases("scientist", 500, owned).luxuryKg());
        assertEquals(consumerTarget - consumerReplacement, owned.assets().massKg("consumer_goods"), 1e-8);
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
        return new HouseholdAccount("earth", "sol", "owner", "human", profession, count, 100_000_000, 0, 0, 0, 0,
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
    private Map<String, Double> materialElements(GameState state, String materialId) {
        var result = new TreeMap<String, Double>();
        state.householdAccounts().forEach(account -> account.durables().assets().lots().stream()
                .filter(lot -> materialId.equals(lot.materialId()))
                .forEach(lot -> lot.assay().elementsKg(lot.massKg())
                        .forEach((element, kg) -> result.merge(element, kg, Double::sum))));
        state.commercialHubs().forEach(hub -> {
            var order = hub.activeOrders().get(materialId);
            if (order != null) order.oreInventory().elementsKg(materialId, order.supplyKg())
                    .forEach((element, kg) -> result.merge(element, kg, Double::sum));
        });
        return result;
    }
    private void assertElements(Map<String, Double> before, Map<String, Double> after) {
        var elements = new HashSet<>(before.keySet()); elements.addAll(after.keySet());
        elements.forEach(e -> assertEquals(before.getOrDefault(e, 0.0), after.getOrDefault(e, 0.0), 1e-7, e));
    }
    private void assertElementsRounded(Map<String, Double> before, Map<String, Double> after) {
        var elements = new HashSet<>(before.keySet()); elements.addAll(after.keySet());
        elements.forEach(e -> assertEquals(before.getOrDefault(e, 0.0), after.getOrDefault(e, 0.0), 1.0, e));
    }
    private GameState world() {
        var people = List.of(new Population("human", Map.of(25, 1_000L)));
        var planet = new Planet("earth", "Earth", "", 1, 9.81, 1, 0, 1, "TERRESTRIAL", "BREATHABLE", true, .7, List.of(), List.of(), people);
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "Yellow", List.of(planet), List.of());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1_000, 0, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var hub = new CommercialHub("hub", "earth", 0, 100_000, 40_000, 10, Map.of(
                "food_matrix", new MarketOrder("food_matrix", 10_000, 0, 4, 0),
                "purified_water", new MarketOrder("purified_water", 250_000, 0, 1, 0),
                "consumer_goods", new MarketOrder("consumer_goods", 10_000, 0, 12, 0),
                "luxury_goods", new MarketOrder("luxury_goods", 10_000, 0, 24, 0)));
        return GameState.builder().turn(1).solarSystems(List.of(system)).empires(List.of(owner))
                .commercialHubs(List.of(hub)).householdAccounts(List.of(account("scientist", 1_000))).build();
    }
}
