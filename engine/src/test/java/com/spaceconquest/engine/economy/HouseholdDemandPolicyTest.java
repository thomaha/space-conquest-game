package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.market.MarketDemandProcessor;
import com.spaceconquest.engine.scenario.StartingEconomySeeder;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class HouseholdDemandPolicyTest {
    @TempDir Path directory;

    @Test void consumerGoodsUseTheHigherContemporaryReplacementAllowance() {
        var policy = HouseholdDemandPolicy.load();
        assertEquals(275, policy.needs("farmer", 1_000).consumerKg(), 1e-9);
        assertEquals(412.5, policy.needs("technician", 1_000).consumerKg(), 1e-9);
        assertEquals(550, policy.needs("scientist", 1_000).consumerKg(), 1e-9);
    }

    @Test void forecastWearMatchesActualDailyRetirementWithoutRecoveryBookkeeping() {
        var policy = HouseholdDemandPolicy.load();
        var assets = new OreInventory(List.of(
                new OreLot("consumer_goods", "household", 12_345,
                        com.spaceconquest.engine.industry.OreAssay.standard("consumer_goods")),
                new OreLot("luxury_goods", "household", 6_789,
                        com.spaceconquest.engine.industry.OreAssay.standard("luxury_goods"))));
        var goods = new HouseholdDurables(0, assets, OreInventory.empty(), Map.of(), Map.of(), 0);
        for (String profession : List.of("farmer", "technician", "scientist", "artisan")) {
            var actual = policy.purchases(profession, 10_000, goods.retire(1, profession));
            var forecast = policy.purchasesAfterDailyWear(profession, 10_000, goods);
            assertEquals(actual.consumerKg(), forecast.consumerKg(), 1e-9, profession);
            assertEquals(actual.luxuryKg(), forecast.luxuryKg(), 1e-9, profession);
        }
    }

    @Test void durableDemandForecastFollowsTheHouseholdsCurrentIncomeStratum() {
        var state = world("farmer", 1_000_000, 0);
        var population = state.solarSystems().getFirst().planets().getFirst().populations();
        var policy = HouseholdDemandPolicy.load();
        var basic = policy.residents("earth", "sol", population, state.householdAccounts());
        var affluentAccount = state.householdAccounts().getFirst().withIncomeStatus(
                new HouseholdIncomeStatus("affluent", List.of(), List.of(), -1));
        var affluent = policy.residents("earth", "sol", population, List.of(affluentAccount));

        assertTrue(affluent.consumerKg() > basic.consumerKg());
        assertTrue(affluent.luxuryKg() > basic.luxuryKg());
        var basicPurchase = policy.purchasesForProfessionAndStratum(
                "farmer", "basic", 1_000, HouseholdDurables.empty());
        var affluentPurchase = policy.purchasesForProfessionAndStratum(
                "farmer", "affluent", 1_000, HouseholdDurables.empty());
        assertTrue(affluentPurchase.consumerKg() > basicPurchase.consumerKg());
        assertTrue(policy.needsForProfessionAndStratum("artisan", "affluent", 1_000).consumerKg()
                < policy.needsForProfessionAndStratum("farmer", "affluent", 1_000).consumerKg());
        var assets = new OreInventory(List.of(new OreLot("consumer_goods", "household", 12_345,
                com.spaceconquest.engine.industry.OreAssay.standard("consumer_goods"))));
        var possessions = new HouseholdDurables(0, assets, OreInventory.empty(), Map.of(), Map.of(), 0);
        var actual = policy.purchasesForProfessionAndStratum("farmer", "affluent", 10_000,
                possessions.retireForStratum(1, "affluent", Map.of()));
        var forecast = policy.purchasesAfterDailyWearForProfessionAndStratum(
                "farmer", "affluent", 10_000, possessions);
        assertEquals(actual.consumerKg(), forecast.consumerKg(), 1e-9);
        assertEquals(actual.luxuryKg(), forecast.luxuryKg(), 1e-9);
    }

    @Test void globalStrataAnimalFoodDemandMatchesCombinedAnimalSourceOutputScale() {
        var policy = HouseholdNeedsPolicy.load();
        double annualKgPerResident = Map.of("basic", 0.57, "comfortable", 0.33, "affluent", 0.10)
                .entrySet().stream().mapToDouble(entry -> 365.0
                        * policy.preferenceForStratum(entry.getKey()).dailyEnergyKcal()
                        * policy.animalSourceFood().dailyEnergyShare().get(entry.getKey())
                        / policy.animalSourceFood().kilocaloriesPerKg() * entry.getValue()).sum();

        assertEquals(201.0, annualKgPerResident, 5.0,
                "The blended animal-source basket should reflect combined global milk, meat, egg and aquatic output");
    }

    @Test void differentStrataHaveDifferentForecastDemandAtEqualHeadcount() throws Exception {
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
            previousConsumer = consumer; previousLuxury = luxury;
        }
    }

    @Test void stapleForecastRemainsWhenPreferredFoodIsUnavailable() throws Exception {
        var races = DataModelLoader.loadRaces();
        var state = world("scientist", 10_000, 0);
        var hub = state.commercialHubs().getFirst();
        var emptyPreferredOrders = new HashMap<>(hub.activeOrders());
        emptyPreferredOrders.put("fine_food", emptyPreferredOrders.get("fine_food").withSupply(0));
        emptyPreferredOrders.put("exclusive_food", emptyPreferredOrders.get("exclusive_food").withSupply(0));
        var emptyPreferredHub = hub.withInventory(0, hub.currentStoredWeightKg()
                - hub.activeOrders().get("fine_food").supplyKg()
                - hub.activeOrders().get("exclusive_food").supplyKg(), emptyPreferredOrders);
        var noPreferredFood = state.withCommercialHubs(List.of(emptyPreferredHub));
        double fallbackDemand = new MarketDemandProcessor().refresh(noPreferredFood, races)
                .getFirst().activeOrders().get("food_matrix").demandKg();
        assertTrue(fallbackDemand > 0,
                "Households still need staple food when their preferred prepared foods are unavailable");
    }

    @Test void optionalConsumerGoodsPurchasesWaitUntilServicePaymentIsAttempted() throws Exception {
        var state = world("farmer", 100_000_000, 10_000);
        var hub = state.commercialHubs().getFirst();
        var orders = new HashMap<>(hub.activeOrders());
        orders.put("purified_water", orders.get("purified_water").withSupply(1_000_000));
        double stored = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        hub = hub.withInventory(0, stored, orders).withStorageCapacity(stored);
        state = state.withCommercialHubs(List.of(hub));
        var account = new HouseholdEconomyProcessor().process(state, DataModelLoader.loadRaces())
                .householdAccounts().getFirst();
        double serviceRequirement = ServiceCategoryPolicy.load().residentRequirementCredits(
                account.headcount(), account.incomeStratum()) * ServiceSectorPolicy.load().householdServiceRequirementShare();
        double privateTransport = account.headcount() * PlanetaryTransportPolicy.dailyTransportCostPerResident(
                PlanetaryTransportPolicy.PERSONNEL, "earth", state.commercialHubs(),
                PlanetaryTransportPolicy.biofuelShare(state, "earth"), 0)
                * PlanetaryTransportPolicy.privateTransportShare(state, "earth");
        double baselinePurchase = HouseholdDemandPolicy.load()
                .purchasesForProfessionAndStratum(account.professionId(), account.incomeStratum(),
                        account.headcount(), HouseholdDurables.empty()).consumerKg();

        assertEquals(serviceRequirement + privateTransport, account.serviceSpendingCredits(), 1e-6);
        assertTrue(account.durables().assets().massKg("consumer_goods") > baselinePurchase);
    }

    @Test void existingArtisansCraftFromTheirPopulationGroupsSharedInventory() throws Exception {
        var state = world("farmer", 10_000, 0);
        var original = state.householdAccounts().getFirst();
        var employment = new HouseholdEmployment(1_000, 0, 0, 0, 100, 0,
                Map.of("consumer_goods", 100L));
        var artisanGroup = new HouseholdAccount(original.bodyId(), original.systemId(), original.empireId(),
                original.raceId(), original.professionId(), original.headcount(), original.savingsCredits(),
                original.wageIncomeCredits(), original.welfareIncomeCredits(), original.incomeTaxPaidCredits(),
                original.marketSpendingCredits(), original.serviceSpendingCredits(), original.unmetBasicKg(),
                original.secondaryNeedsMetFraction(), original.luxuryNeedsMetFraction(),
                original.electricitySpendingCredits(), original.unmetBasicElectricityKwh(), original.wellbeing(),
                employment, original.durables(), original.water(), original.skills(), original.welfareClaimCredits(),
                original.transportSpendingCredits(), original.selfEmploymentIncomeCredits(), original.foodPantry(),
                new HouseholdArtisanInventory(Map.of("sawn_timber", 10.0)));
        state = state.withHouseholdAccounts(List.of(artisanGroup));

        var result = new HouseholdEconomyProcessor().process(state, DataModelLoader.loadRaces());
        double remainingTimberKg = result.householdAccounts().stream()
                .mapToDouble(account -> account.artisanInventory().stockKg().getOrDefault("sawn_timber", 0.0)).sum();
        assertTrue(remainingTimberKg > 0 && remainingTimberKg < 10);
        assertTrue(result.householdAccounts().stream()
                .mapToDouble(account -> account.durables().assets().massKg("consumer_goods")).sum() > 0);
        assertTrue(result.householdAccounts().stream()
                .mapToLong(account -> account.employment().artisanWorkers()).sum() > 0);
    }

    @Test void establishedArtisanFarmerStoresItsSeasonalHarvestForLaterProcessing() throws Exception {
        var initial = world("farmer", 10_000, 0);
        var original = initial.householdAccounts().getFirst();
        var farmerEmployment = new HouseholdEmployment(1_000, 0, 0, 0, 2, 0,
                Map.of("farming", 1L, "food_processing:food_matrix", 1L));
        var farmer = new HouseholdAccount(original.bodyId(), original.systemId(), original.empireId(),
                original.raceId(), original.professionId(), original.headcount(), original.savingsCredits(),
                original.wageIncomeCredits(), original.welfareIncomeCredits(), original.incomeTaxPaidCredits(),
                original.marketSpendingCredits(), original.serviceSpendingCredits(), original.unmetBasicKg(),
                original.secondaryNeedsMetFraction(), original.luxuryNeedsMetFraction(),
                original.electricitySpendingCredits(), original.unmetBasicElectricityKwh(), original.wellbeing(),
                farmerEmployment, original.durables(), original.water(), original.skills(),
                original.welfareClaimCredits(), original.transportSpendingCredits(),
                original.selfEmploymentIncomeCredits(), original.foodPantry(),
                new HouseholdArtisanInventory(Map.of(), 0.5));
        initial = initial.withHouseholdAccounts(List.of(farmer));
        var system = initial.solarSystems().getFirst();
        var body = system.planets().getFirst();
        var nitrogenOxygenWorld = new Planet(body.id(), body.name(), body.description(), body.mass(), body.gravity(),
                body.distance(), body.inclination(), body.diameter(), body.type(), "nitrogen_oxygen",
                body.hasLiquidWater(), body.waterLevel(), body.resources(), body.moons(), body.populations(),
                body.geothermalPotentialIndex());
        var farmingSystem = new SolarSystem(system.id(), system.name(), system.description(), system.x(), system.y(),
                system.z(), system.sunMass(), system.sunDiameter(), system.sunColor(), List.of(nitrogenOxygenWorld),
                system.asteroidBelts());
        var state = initial.toBuilder().solarSystems(List.of(farmingSystem)).turn(180).build();

        var settled = new HouseholdEconomyProcessor().process(state, DataModelLoader.loadRaces())
                .householdAccounts().getFirst();

        assertEquals(1, settled.employment().artisanWorkers());
        assertEquals(0.5, settled.artisanInventory().farmlandHectares(), 1e-9);
        assertEquals(20.0, settled.artisanInventory().stockKg().getOrDefault("harvested_crops", 0.0), 1e-9,
                "Freshly harvested crops remain stored when no full-day food-processing workers are assigned");
    }

    @Test void optionalConsumerGoodsDoNotPreemptUnmetEssentialNeeds() throws Exception {
        var state = world("farmer", 100_000, 10_000);
        var hub = state.commercialHubs().getFirst();
        var orders = new HashMap<>(hub.activeOrders());
        orders.put("food_matrix", new MarketOrder("food_matrix", 0, 0, 4, 0));
        var unavailableFoodHub = new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(),
                hub.storageCapacityKg(), hub.currentStoredWeightKg(), hub.logisticsRangeUnits(), orders)
                .withTransactionProfitMarginRate(0);
        state = state.withCommercialHubs(List.of(unavailableFoodHub));

        var account = new HouseholdEconomyProcessor().process(state, DataModelLoader.loadRaces())
                .householdAccounts().getFirst();

        assertTrue(account.unmetBasicKg().getOrDefault("food_matrix", 0.0) > 0);
        assertEquals(0, account.durables().assets().massKg("consumer_goods"));
    }

    @Test void absentLuxuryDoesNotPenalizeBasicStrataOrCreateAnUnfundedBasicNeed() throws Exception {
        var races = DataModelLoader.loadRaces();
        var basic = new HouseholdEconomyProcessor().process(world("farmer", 10_000, 0), races).householdAccounts().getFirst();
        var affluent = new HouseholdEconomyProcessor().process(world("scientist", 10_000, 0), races).householdAccounts().getFirst();
        assertEquals(1, basic.luxuryNeedsMetFraction());
        assertEquals(0, affluent.luxuryNeedsMetFraction());
        assertFalse(affluent.unmetBasicKg().containsKey("exclusive_food"));
        assertEquals(0, affluent.welfareIncomeCredits());
        assertTrue(basic.wellbeing().foodPreferenceHappinessModifier()
                > affluent.wellbeing().foodPreferenceHappinessModifier());
    }

    @Test void welfareDoesNotFundTheHigherStratumLuxuryExpectation() throws Exception {
        var state = world("scientist", 0, 1_000);
        var result = new HouseholdEconomyProcessor().process(state, DataModelLoader.loadRaces());
        var aboveWelfareThreshold = result.householdAccounts().stream()
                .filter(account -> account.incomeStatus().recentDailyPreWelfareIncomePerResidentCredits().stream()
                        .mapToDouble(Double::doubleValue).average().orElse(0) * 30
                        >= HouseholdWelfarePolicy.load().maximumMonthlyIncomeCreditsPerResident())
                .toList();
        assertFalse(aboveWelfareThreshold.isEmpty());
        assertEquals(0, aboveWelfareThreshold.stream().mapToDouble(HouseholdAccount::welfareIncomeCredits).sum(), 1e-9);
        assertEquals(1_000, result.commercialHubs().getFirst().activeOrders().get("luxury_goods").supplyKg());
    }

    @Test void welfareAllocationScalesPayoutsIndependentlyOfHealthFunding() throws Exception {
        var state = world("scientist", 0, 1_000);
        var system = state.solarSystems().getFirst();
        var planet = system.planets().getFirst();
        var retirees = new Population("human", Map.of(80, 1_000L));
        var retiredPlanet = new Planet(planet.id(), planet.name(), planet.description(), planet.mass(),
                planet.gravity(), planet.distance(), planet.inclination(), planet.diameter(), planet.type(),
                planet.atmosphere(), planet.hasLiquidWater(), planet.waterLevel(), planet.resources(),
                planet.moons(), List.of(retirees), planet.geothermalPotentialIndex());
        var retiredSystem = new SolarSystem(system.id(), system.name(), system.description(), system.x(),
                system.y(), system.z(), system.sunMass(), system.sunDiameter(), system.sunColor(),
                List.of(retiredPlanet), system.asteroidBelts());
        state = state.toBuilder().solarSystems(List.of(retiredSystem)).build();
        var base = SystemEconomy.createDefault("sol", "owner", 1_000);
        var fullState = state.withSystemEconomies(List.of(base));
        var halfWelfareState = state.withSystemEconomies(List.of(withHealthAndWelfareAllocations(base, 1, 0.5)));
        var halfHealthState = state.withSystemEconomies(List.of(withHealthAndWelfareAllocations(base, 0.5, 1)));
        var processor = new HouseholdEconomyProcessor();
        var fullAccount = processor.process(fullState, DataModelLoader.loadRaces()).householdAccounts().getFirst();
        var halfWelfareAccount = processor.process(halfWelfareState, DataModelLoader.loadRaces())
                .householdAccounts().getFirst();
        double fullPayout = fullAccount.welfareIncomeCredits();
        double halfPayout = halfWelfareAccount.welfareIncomeCredits();
        double healthOnlyPayout = processor.process(halfHealthState, DataModelLoader.loadRaces())
                .householdAccounts().getFirst().welfareIncomeCredits();

        assertEquals(fullPayout * 0.5, halfPayout, 1e-9);
        assertEquals(fullPayout, healthOnlyPayout, 1e-9);
        assertEquals(fullAccount.welfareClaimCredits(), halfWelfareAccount.welfareClaimCredits(), 1e-9);
    }

    @Test void welfareMeansTestUsesRecentIncomeAndDoesNotCountPriorWelfareAsIncome() throws Exception {
        var highIncome = HouseholdIncomeStatus.starting("scientist");
        var lowIncome = HouseholdIncomeStatus.starting("scientist");
        for (int day = 0; day < 30; day++) {
            highIncome = highIncome.record(day, 30, 0, 0, 20);
            lowIncome = lowIncome.record(day, 30, 0, 0, 0);
        }
        var welfarePolicy = HouseholdWelfarePolicy.load();
        assertEquals(600, highIncome.projectedMonthlyPreWelfareIncomeCredits(29, 0), 1e-9);
        assertEquals(0, lowIncome.projectedMonthlyPreWelfareIncomeCredits(29, 0), 1e-9);
        assertEquals(0, welfarePolicy.supportFactor(
                highIncome.projectedMonthlyPreWelfareIncomeCredits(29, 0), 0), 1e-9);
        assertEquals(1, welfarePolicy.supportFactor(
                lowIncome.projectedMonthlyPreWelfareIncomeCredits(29, 0), 0), 1e-9);
        assertEquals(1_000,
                HouseholdIncomeStratumPolicy.load().comfortableMaximumIncomeCreditsPerResidentMonth(), 1e-9);
        assertEquals(330,
                HouseholdIncomeStratumPolicy.load().basicMaximumIncomeCreditsPerResidentMonth(), 1e-9);
        assertEquals(360, welfarePolicy.maximumMonthlyIncomeCreditsPerResident(), 1e-9);
        assertEquals(1, welfarePolicy.supportFactor(0, 0), 1e-9);
        assertEquals(1, welfarePolicy.supportFactor(24, 0), 1e-9);
        assertEquals(1, welfarePolicy.supportFactor(36, 0), 1e-9);
        assertEquals(0.5, welfarePolicy.supportFactor(198, 0), 1e-9);
        assertEquals(0, welfarePolicy.supportFactor(360, 0), 1e-9);
        assertEquals(1, welfarePolicy.supportFactor(0, 1_080), 1e-9);
        assertEquals(0, welfarePolicy.supportFactor(0, 4_320), 1e-9);
    }

    @Test void globalMiddleIncomeLowerBandUsesElevenCreditsPerResidentDay() {
        var income = HouseholdIncomeStatus.starting("industrial_worker");
        for (int day = 1; day <= 30; day++) income = income.record(day, 11.0);
        assertEquals("comfortable", income.stratumId());
        assertEquals(330, income.observedThirtyDayIncomeRunRateCredits(), 1e-9);
    }

    @Test void householdSavingsSupportAndRetainHigherIncomeStrata() {
        var formerlyAffluent = new HouseholdIncomeStatus("affluent", List.of(), -1);
        for (int day = 1; day <= 30; day++)
            formerlyAffluent = formerlyAffluent.record(day, 5, 0, 0, 5, 2_500);
        assertEquals("affluent", formerlyAffluent.stratumId());

        var savedComfortably = HouseholdIncomeStatus.starting("industrial_worker");
        for (int day = 1; day <= 30; day++) savedComfortably = savedComfortably.record(day, 5, 0, 0, 5, 1_000);
        assertEquals("comfortable", savedComfortably.stratumId());

        var depleted = new HouseholdIncomeStatus("affluent", List.of(), -1);
        for (int day = 1; day <= 30; day++) depleted = depleted.record(day, 5, 0, 0, 5, 500);
        assertEquals("basic", depleted.stratumId());
    }

    private SystemEconomy withHealthAndWelfareAllocations(SystemEconomy source, double health, double welfare) {
        return new SystemEconomy(source.systemId(), source.empireId(), source.educationAllocation(),
                source.lawAndOrderAllocation(), health, source.infrastructureAllocation(),
                source.planetaryMilitiasAllocation(), source.totalBudgetCredits(),
                source.accumulatedMilitiaInvestment(), source.educationLevel(), source.lawAndOrderLevel(),
                source.healthAndWelfareLevel(), source.infrastructureLevel(), source.planetaryMilitiaLevel(),
                source.employedTeachers(), source.employedScientists(), source.employedPolice(),
                source.employedMedicalWorkers(), source.employedEngineers(), source.employedTechnicians(),
                source.employedSoldiers(), source.recruitableSoldiers(), source.taxRate(),
                source.empireContributionRate(), source.budgetCreditsPerResident(),
                source.householdServiceRequirementShare(), welfare);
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
            double openingDemand = hub.activeOrders().get(material).demandKg();
            double currentForecast = forecast.activeOrders().get(material).demandKg();
            assertTrue(currentForecast > 0);
            assertEquals(openingDemand * 7, hub.activeOrders().get(material).supplyKg(), 1e-9);
        }
        households.forEach(a -> { assertFalse(a.durables().assets().lots().isEmpty()); assertEquals(1, a.secondaryNeedsMetFraction()); });
        var policy = HouseholdDemandPolicy.load();
        var initialized = households.stream().map(a -> policy.purchases(a.professionId(), a.headcount(), a.durables().retire(0, a.professionId())))
                .reduce(new HouseholdDemandPolicy.Needs(0, 0), HouseholdDemandPolicy.Needs::plus);
        assertEquals(initialized.consumerKg(), hub.activeOrders().get("consumer_goods").demandKg(), 1e-9);
        assertEquals(initialized.luxuryKg(), hub.activeOrders().get("luxury_goods").demandKg(), 1e-9);
        var cohorts = new HouseholdJobMobility().populationCohorts("earth", "sol", List.of(population), Map.of());
        double replacementConsumerKg = cohorts.stream().mapToDouble(cohort ->
                com.spaceconquest.engine.PhysicalUnitRounding.kilograms(policy.replacementNeeds(
                        cohort.professionId(), cohort.headcount()).consumerKg())).sum();
        double replacementLuxuryKg = cohorts.stream().mapToDouble(cohort ->
                com.spaceconquest.engine.PhysicalUnitRounding.kilograms(policy.replacementNeeds(
                        cohort.professionId(), cohort.headcount()).luxuryKg())).sum();
        assertEquals(replacementConsumerKg, initialized.consumerKg(), 1e-9);
        assertEquals(replacementLuxuryKg, initialized.luxuryKg(), 1e-9);
        var file = directory.resolve("opening-households.scsave").toFile();
        var manager = new SaveGameManager(directory);
        manager.save(file, state, 1, "2027-01-01T08:00:00");
        assertEquals(households, manager.load(file).toGameState(0, "RUNNING").householdAccounts());
    }

    @Test void startingPossessionsRespectStrataAndRemainFiniteAfterWear() {
        var endowment = com.spaceconquest.engine.scenario.StartingHouseholdEndowment.load();
        var policy = HouseholdDemandPolicy.load();
        for (String profession : List.of("artisan", "farmer", "technician", "scientist")) {
            var goods = endowment.possessions(profession, 1000);
            var daily = policy.needs(profession, 1000);
            assertEquals(com.spaceconquest.engine.PhysicalUnitRounding.kilograms(daily.consumerKg() * 730),
                    goods.assets().massKg("consumer_goods"), 1e-9);
            assertEquals(com.spaceconquest.engine.PhysicalUnitRounding.kilograms(daily.luxuryKg() * 1095),
                    goods.assets().massKg("luxury_goods"), 1e-9);
            var worn = goods.retire(0, profession);
            var purchases = policy.purchases(profession, 1000, worn);
            assertEquals(com.spaceconquest.engine.PhysicalUnitRounding.kilograms(
                    policy.replacementNeeds(profession, 1000).consumerKg()), purchases.consumerKg(), 1e-9);
            assertEquals(com.spaceconquest.engine.PhysicalUnitRounding.kilograms(
                    policy.replacementNeeds(profession, 1000).luxuryKg()), purchases.luxuryKg(), 1e-9);
            double total = goods.assets().lots().stream().mapToDouble(l -> l.massKg()).sum();
            assertEquals(total, worn.assets().lots().stream().mapToDouble(l -> l.massKg()).sum()
                    + worn.collected().lots().stream().mapToDouble(l -> l.massKg()).sum()
                    + worn.wasteElementsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-8);
        }
        assertEquals(policy.needs("farmer", 1000).consumerKg() * 0.5,
                policy.needs("artisan", 1000).consumerKg(), 1e-9);
        assertEquals(policy.needs("farmer", 1000).luxuryKg(),
                policy.needs("artisan", 1000).luxuryKg(), 1e-9);
        assertTrue(endowment.possessions("scientist", 0).assets().lots().isEmpty());
        var depleted = new com.spaceconquest.engine.scenario.StartingHouseholdEndowment(
                Map.of("consumer_goods", 0.5, "luxury_goods", 0.25));
        double dailyConsumerGoods = policy.needs("scientist", 1000).consumerKg();
        assertEquals(0.5, policy.fulfillment("consumer_goods", dailyConsumerGoods,
                depleted.possessions("scientist", 1000)), 1e-9);
    }

    @Test void currentFormatSavePreservesHouseholdDemandAndFulfillment() throws Exception {
        var state = world("scientist", 10_000, 0);
        state = state.withHouseholdAccounts(state.householdAccounts().stream().map(account ->
                account.withArtisanInventory(new HouseholdArtisanInventory(Map.of("sawn_timber", 3.5))))
                .toList());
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
