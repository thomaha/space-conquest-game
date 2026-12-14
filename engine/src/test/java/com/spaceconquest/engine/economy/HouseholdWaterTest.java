package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class HouseholdWaterTest {
    @TempDir Path directory;

    @Test void zeroValueWasteTransfersWithoutInventingReceiptsAndKeepsFiniteMarketDiagnostics() {
        var water = HouseholdWater.empty().consumed(1, 100, stock("purified_water", 100));
        var hubs = new HashMap<String, CommercialHub>();
        hubs.put("hub", new CommercialHub("hub", "earth", 0, 1000, 0, 10,
                Map.of("household_wastewater", new MarketOrder("household_wastewater", 0, 5, 0, 0))));
        var cash = new HashMap<String, MarketAccount>(); cash.put("hub", new MarketAccount("hub", 0));
        var result = HouseholdWaterService.settle(2, "earth", water, 100, OreInventory.empty(), hubs, cash);
        assertEquals(0, result.credits()); assertEquals(75, result.water().wastewater().massKg("household_wastewater"), 1e-9);
        assertEquals(5, hubs.get("hub").activeOrders().get("household_wastewater").supplyKg(), 1e-9);
        var priced = new com.spaceconquest.engine.market.MarketProcessor().updateHub(hubs.get("hub"));
        assertEquals(0, priced.activeOrders().get("household_wastewater").pricePerKg());
        assertTrue(Double.isFinite(priced.activeOrders().get("household_wastewater").shortcomingScore()));
        assertEquals(0, cash.get("hub").unsettledSalesCredits());
    }

    @Test void speciesDemandIsExplicitAndIndependentOfBreathableAir() {
        var processor = new PopulationProcessor();
        var humanLikeOrganic = race("Organic", "Carbon");
        assertEquals(172, HouseholdWaterPolicy.load().requiredKg(1, humanLikeOrganic),
                "surface demand represents average municipal use per resident, not drinking water alone");
        assertEquals(17_200, processor.calculateDailyMarketRequirements(100, humanLikeOrganic, "BREATHABLE").get("purified_water"));
        assertEquals(17_200, processor.calculateDailyMarketRequirements(100, humanLikeOrganic, "NONE").get("purified_water"));
        assertEquals(260, processor.calculateDailyMarketRequirements(100, race("Organic", "Carbon"), "NONE", true)
                .get("purified_water"));
        for (String nutrient : List.of("Rock", "Metal", "Gas", "Electricity"))
            assertFalse(processor.calculateDailyMarketRequirements(100, race(nutrient, "Silicon"), "NONE").containsKey("purified_water"));
        assertFalse(processor.calculateDailyNutrientRequirements(100, race("Organic", "Carbon")).containsKey("purified_water"),
                "In-transit stores remain a separate future integration");
        var defaults = HouseholdWaterPolicy.load();
        var override = new HouseholdWaterPolicy(defaults.potableMaterialId(), defaults.wastewaterMaterialId(),
                defaults.nutrientKgPerPersonDay(), Map.of("test", .7), .8, 1.0, 2.6, 2, .1, .25);
        assertEquals(70, override.requiredKg(100, race("Metal", "Silicon")));
    }

    @Test void orbitalWaterPolicyCapturesTheFullClosedLoopInput() {
        var policy = HouseholdWaterPolicy.load();
        var orbitWater = HouseholdWater.empty().consumed(1, 10,
                stock("purified_water", 10), policy.orbitalWastewaterFraction());
        assertEquals(0.8, policy.wastewaterFraction(), 1e-9);
        assertEquals(1.0, policy.orbitalWastewaterFraction(), 1e-9);
        assertEquals(2.6, policy.requiredOrbitalKg(1, race("Organic", "Carbon")), 1e-9);
        assertEquals(10, orbitWater.wastewater().massKg(policy.wastewaterMaterialId()), 1e-9);
        assertEquals(0, orbitWater.releasedElementsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
    }

    @Test void orbitalSanitationBufferUsesOrbitalCaptureRate() {
        var wastewater = new HouseholdWater(1, stock("household_wastewater", 36), Map.of(), 20, 20, 0, 1);
        var stationHousehold = account("station", 100).withWater(wastewater);
        double planetRate = HouseholdWaterService.sanitation(List.of(stationHousehold))
                .getFirst().water().sanitationCoverage();
        double orbitalRate = HouseholdWaterService.sanitation(List.of(stationHousehold), Set.of("station"))
                .getFirst().water().sanitationCoverage();

        assertEquals(0.875, planetRate, 1e-9);
        assertEquals(1, orbitalRate, 1e-9);
    }

    @Test void sanitationBurdenAccumulatesAcrossDaysAndRecoversByFivePercentMonthly() {
        var state = HouseholdWellbeing.healthy();
        for (int day = 0; day < 30; day++) {
            state = state.settle(1, 1, 1, 0, 1, 0, 0.1, 0.25);
        }

        assertEquals(0, state.annualShortfallDays(), 1e-9);
        double expectedBurden = 1 - Math.pow(1 - 0.25 / 365, 30);
        assertEquals(expectedBurden, state.sanitationBurden(), 1e-9);
        var reset = state.resetAnnualShortfall();
        assertEquals(expectedBurden, reset.sanitationBurden(), 1e-9,
                "annual demographic bookkeeping must not erase accumulated sanitation effects");
        assertEquals(expectedBurden * 0.95, reset.recoverSanitationBurdenMonthly().sanitationBurden(), 1e-9);

        var heldWater = HouseholdWater.empty().withWastewater(stock("household_wastewater", 100));
        var planetaryHousehold = account("earth", 100).withWater(heldWater)
                .withMonthlySanitationCoping(false);
        assertEquals(95, planetaryHousehold.water().wastewater().massKg("household_wastewater"), 1e-9);
        assertEquals(5, planetaryHousehold.water().unmanagedWasteDisposedKg(), 1e-9);
        assertEquals(5, planetaryHousehold.water().releasedElementsKg().values().stream()
                .mapToDouble(Double::doubleValue).sum(), 1e-9);
        var followingMonth = planetaryHousehold.withMonthlySanitationCoping(false);
        assertEquals(90, followingMonth.water().wastewater().massKg("household_wastewater"), 1e-9);
        assertEquals(10, followingMonth.water().unmanagedWasteDisposedKg(), 1e-9);
        var stationHousehold = account("station", 100).withWater(heldWater)
                .withMonthlySanitationCoping(true);
        assertEquals(100, stationHousehold.water().wastewater().massKg("household_wastewater"), 1e-9,
                "enclosed habitats cannot use passive environmental disposal");
        assertEquals(0, stationHousehold.water().unmanagedWasteDisposedKg(), 1e-9);
    }

    @Test void onlyActualSupplyCreatesWastewaterAndReleasedElementsFollowTheAssay() {
        var actual = new OreInventory(List.of(new OreLot("purified_water", "actual", 100,
                new OreAssay(Map.of("H", 10.0, "O", 89.0, "Ca", 1.0)))));
        var water = HouseholdWater.empty().consumed(1, 200, actual);
        assertEquals(.5, water.fulfillment());
        assertEquals(80, water.wastewater().massKg("household_wastewater"), 1e-9);
        assertEquals(20, water.releasedElementsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        var combined = new TreeMap<>(water.releasedElementsKg());
        water.wastewater().elementsKg("household_wastewater", 80).forEach((e, kg) -> combined.merge(e, kg, Double::sum));
        actual.elementsKg("purified_water", 100).forEach((e, kg) ->
                assertEquals(kg, combined.get(e), 1.0, "elemental mass is tracked to the nearest kilogram"));
        var dry = HouseholdWater.empty().consumed(1, 20, OreInventory.empty());
        assertEquals(0, dry.fulfillment()); assertFalse(dry.hasCustody());
    }

    @Test void collectionUsesDemandBackedCreditAndStillRequiresLocalDemandAndStorage() {
        var water = HouseholdWater.empty().consumed(1, 100, stock("purified_water", 100));
        var hubs = new LinkedHashMap<String, CommercialHub>();
        hubs.put("local", new CommercialHub("local", "earth", 0, 10, 0, 10,
                Map.of("household_wastewater", new MarketOrder("household_wastewater", 0, 5, 1, 0))));
        hubs.put("remote", new CommercialHub("remote", "mars", 0, 1e6, 0, 10,
                Map.of("household_wastewater", new MarketOrder("household_wastewater", 0, 100, 1, 0))));
        var cash = new HashMap<String, MarketAccount>();
        cash.put("local", new MarketAccount("local", 1)); cash.put("remote", new MarketAccount("remote", 1e6));
        var sale = HouseholdWaterService.settle(2, "earth", water, 100, OreInventory.empty(), hubs, cash);
        assertEquals(4, sale.credits(), 1e-9, "posted demand can finance the resale beyond opening hub cash");
        double sold = hubs.get("local").activeOrders().get("household_wastewater").supplyKg();
        assertEquals(5, sold, 1e-9, "sales are capped by local posted demand");
        assertEquals(80, sold + sale.water().wastewater().massKg("household_wastewater"), 1e-9);
        assertEquals(0, cash.get("local").unsettledSalesCredits(), 1e-9);
        assertEquals(3, cash.get("local").demandBackedCreditDebtCredits(), 1e-9);
        assertEquals(0, hubs.get("remote").activeOrders().get("household_wastewater").supplyKg());
        hubs.put("local", new CommercialHub("local", "earth", 0, 1e6, 0, 10, Map.of()));
        assertEquals(0, HouseholdWaterService.settle(3, "earth", sale.water(), 100, OreInventory.empty(), hubs, cash).credits());
    }

    @Test void drinkingShortageCannotBeHiddenByFoodOrRemoteOrReclaimedWater() {
        var state = world(0); var remote = new CommercialHub("remote", "mars", 0, 1e6, 100, 10,
                Map.of("purified_water", new MarketOrder("purified_water", 100, 0, 1, 0)));
        var hub = state.commercialHubs().getFirst(); var orders = new TreeMap<>(hub.activeOrders());
        orders.put("reclaimed_household_water", new MarketOrder("reclaimed_household_water", 100, 0, 1, 0));
        state = state.withCommercialHubs(List.of(hub.withInventory(1, 200, orders), remote));
        var result = new HouseholdEconomyProcessor().process(state, List.of(race("Organic", "Carbon")));
        var account = result.householdAccounts().getFirst();
        assertEquals(0, account.water().fulfillment()); assertFalse(account.water().hasCustody());
        assertEquals(0, account.wellbeing().materialCoverage());
        assertEquals(1, account.wellbeing().subsistence().waterShortageDays());
        assertEquals(0, account.withElectricitySettlement(0, 0).wellbeing().annualShortfallDays(), 1e-9,
                "Subsistence now has daily mortality exposure rather than duplicate annual mortality stress");
        assertEquals(17_200, result.householdAccounts().stream()
                .mapToDouble(a -> a.unmetBasicKg().getOrDefault("purified_water", 0.0)).sum(), 1.0);
        assertEquals(100, result.commercialHubs().stream().filter(h -> h.id().equals("remote")).findFirst().orElseThrow()
                .activeOrders().get("purified_water").supplyKg());
        assertEquals(100, result.commercialHubs().getFirst().activeOrders().get("reclaimed_household_water").supplyKg());
    }

    @Test void backlogAffectsOnlyItsOwnBodyAndIncludesAbandonedHouseholdCustody() {
        var clean = account("earth", 100).withWater(HouseholdWater.empty().consumed(1, 20, stock("purified_water", 20)));
        assertEquals(1, HouseholdWaterService.sanitation(List.of(clean)).getFirst().water().sanitationCoverage());
        var estate = account("earth", 0).withWater(new HouseholdWater(1, stock("household_wastewater", 48), Map.of(), 0, 0, 0, 1));
        var remote = account("mars", 100).withWater(clean.water());
        var settled = HouseholdWaterService.sanitation(List.of(clean, estate, remote));
        var unhealthy = settled.getFirst().withElectricitySettlement(0, 0);
        assertEquals(0, unhealthy.water().sanitationCoverage());
        assertEquals(0, unhealthy.wellbeing().annualShortfallDays(), 1e-9);
        assertEquals(.25 / 365, unhealthy.wellbeing().sanitationBurden(), 1e-9);
        assertTrue(unhealthy.wellbeing().wellbeingIndex() < clean.withElectricitySettlement(0, 0).wellbeing().wellbeingIndex());
        assertEquals(1, settled.getLast().water().sanitationCoverage());
    }

    @Test void paidConsumptionSavesAndCopiesRetainBothWastewaterAndLosses() throws Exception {
        var state = world(100).withMarketAccounts(List.of(new MarketAccount("hub", 0, 10)));
        var result = new HouseholdEconomyProcessor().process(state, List.of(race("Organic", "Carbon")));
        var a = result.householdAccounts().getFirst();
        assertEquals(17_200, result.householdAccounts().stream()
                .mapToDouble(h -> h.water().requiredKg()).sum(), 1e-9,
                "all population cohorts together need the full municipal water allocation");
        assertTrue(a.water().fulfillment() > 0 && a.water().fulfillment() < 1,
                "the test market and household funds provide only partial water coverage");
        double capturedWastewater = result.householdAccounts().stream()
                .mapToDouble(h -> h.water().wastewater().massKg("household_wastewater")).sum();
        double roundedExpectedWastewater = result.householdAccounts().stream()
                .mapToDouble(h -> Math.round(h.water().purchasedKg() * HouseholdWaterPolicy.load().wastewaterFraction()))
                .sum();
        assertEquals(roundedExpectedWastewater, capturedWastewater, 1e-9);
        double totalMarketSpending = result.householdAccounts().stream()
                .mapToDouble(HouseholdAccount::marketSpendingCredits).sum();
        assertTrue(totalMarketSpending > 30,
                "water purchases are included in household spending");
        assertEquals(totalMarketSpending - 10, result.marketAccounts().getFirst().unsettledSalesCredits(), 1e-9,
                "household purchases repay demand-backed supplier credit before adding hub cash");
        assertEquals(0, result.marketAccounts().getFirst().demandBackedCreditDebtCredits(), 1e-9);
        assertEquals(a.water(), a.withDurables(HouseholdDurables.empty()).water());
        assertEquals(a.water(), a.withResetAnnualShortfall().water());
        assertEquals(a.water(), a.withElectricitySettlement(0, 0).water());
        var savedAccount = a.withMonthlySanitationCoping(false);
        assertTrue(savedAccount.water().unmanagedWasteDisposedKg() > 0);
        var savedAccounts = result.householdAccounts().stream()
                .map(account -> account.key().equals(a.key()) ? savedAccount : account).toList();
        state = state.withHouseholdAccounts(savedAccounts).withCommercialHubs(result.commercialHubs());
        var manager = new SaveGameManager(directory); var file = directory.resolve("water.scsave").toFile();
        manager.save(file, state, 1, "2027-01-01T08:00:00");
        var loadedAccounts = manager.load(file).toGameState(state.turn(), "RUNNING").householdAccounts();
        assertEquals(state.householdAccounts(), loadedAccounts);
        assertEquals(savedAccount.water().unmanagedWasteDisposedKg(), loadedAccounts.stream()
                .filter(account -> account.key().equals(a.key())).findFirst().orElseThrow()
                .water().unmanagedWasteDisposedKg());
        var abandoned = state.toBuilder().solarSystems(List.of()).build();
        var estate = new HouseholdEconomyProcessor().process(abandoned, List.of()).householdAccounts().stream()
                .filter(h -> h.key().equals(a.key())).findFirst().orElseThrow();
        assertEquals(0, estate.headcount()); assertEquals(savedAccount.water().wastewater(), estate.water().wastewater());
        assertEquals(savedAccount.water().releasedElementsKg(), estate.water().releasedElementsKg());
    }

    private HouseholdAccount account(String body, long people) {
        return new HouseholdAccount(body, "sol", "owner", "test", "farmer", people, 0, 0, 0, 0, 0,
                Map.of(), 1, 1, 0, 0, HouseholdWellbeing.healthy(), HouseholdEmployment.none());
    }
    private OreInventory stock(String material, double kg) {
        return new OreInventory(List.of(new OreLot(material, "finite:test", kg, OreAssay.standard(material))));
    }
    private Race race(String nutrient, String composition) {
        return new Race("test", "Test", "", 1, 1, "Individualist", 9.81, 288,
                composition, "Oxygen", 18, 50, nutrient, "Simple", 85);
    }
    private GameState world(double waterKg) {
        var planet = new Planet("earth", "Earth", "", 1, 9.81, 1, 0, 1, "TERRESTRIAL", "BREATHABLE", true, .7,
                List.of(), List.of(), List.of(new Population("test", Map.of(10, 100L))));
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "Yellow", List.of(planet), List.of());
        var owner = new Empire("owner", "Owner", "test", "Individualist", 1000, 0, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var hub = new CommercialHub("hub", "earth", 0, 1000, 100 + waterKg, 10, Map.of(
                "food_matrix", new MarketOrder("food_matrix", 100, 0, 1, 0),
                "purified_water", new MarketOrder("purified_water", waterKg, 0, 1, 0)))
                .withTransactionProfitMarginRate(0);
        return GameState.builder().turn(1).solarSystems(List.of(system)).empires(List.of(owner)).commercialHubs(List.of(hub)).build();
    }
}
