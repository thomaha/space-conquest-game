package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import java.util.*;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PublicOperatingCapitalTest {
    @TempDir Path directory;
    @Test void tenDayOperatingReserveIncludesFactoryServiceInvoice() throws Exception {
        var state = world(1);
        var facility = state.industrialFacilities().getFirst();
        var quote = FacilityOperatingReadiness.inspect(state, "owner", facility.id());
        double serviceCost = FactoryServicePurchasePolicy.baselineCostCredits(ServiceCategoryPolicy.load(),
                facility.applicationId(), quote.potentialWorkers());

        assertTrue(quote.potentialWorkers() > 0);
        assertTrue(quote.dailyCostCredits() >= serviceCost);
        assertTrue(quote.targetCashCredits() >= serviceCost * 10 - 1,
                "the operating reserve must cover ten days of baseline factory services");
    }

    @Test void followOrdersPolicyFundsPublicWorkEvenWithoutApplicationOptIn() throws Exception {
        var state = world(1);
        var facility = state.industrialFacilities().getFirst();
        var applicationPolicy = new OperatingReservePolicy(3, 1, 50_000, 0, 80, 0, false);
        assertTrue(PublicOperatingCapital.automaticallyFund(state, facility, applicationPolicy));
        var profitabilityFirst = state.withEmpirePolicySettings(List.of(new com.spaceconquest.engine.governance.EmpirePolicySetting(
                "owner", "state_industry_operation", "profitability_first")));
        assertFalse(PublicOperatingCapital.automaticallyFund(profitabilityFirst, facility, applicationPolicy));
        assertFalse(PublicOperatingCapital.automaticallyFund(state,
                new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(), facility.ownerEntityId(),
                        IndustrialFacility.PRIVATE_CORPORATE, facility.tier(), facility.allocatedWorkers(),
                        facility.workerProfessionId(), false, 0, facility.productionEquipment()), applicationPolicy));
    }

    @Test void optedInWorkingCashDebitsTreasuryExactlyOnceWithoutCreatingStock() throws Exception {
        var state = world(1); var factory = state.industrialFacilities().getFirst();
        var quote = FacilityOperatingReadiness.inspect(state, "owner", factory.id());
        assertEquals(FacilityOperatingReadiness.Status.CASH_LOW, quote.status());
        var funded = PublicOperatingCapital.prepare(state); var account = funded.industryAccounts().getFirst();
        assertEquals(quote.transferCredits(), account.operatingCashCredits(), 1e-7);
        assertEquals(0, account.subsidyCredits(), 1e-7,
                "Owner-treasury operating capital is not a municipal subsidy receipt");
        assertEquals(state.empires().getFirst().treasuryCredits(), funded.empires().getFirst().treasuryCredits() + account.operatingCashCredits(), 1e-7);
        assertEquals(state.commercialHubs(), funded.commercialHubs());
        assertEquals(state.businessLedger(), funded.businessLedger());
        assertSame(funded, PublicOperatingCapital.prepare(funded));
        assertFalse(account.publicSubsidyEnabled(), "Automatic working capital does not opt into municipal subsidies");
        var saves = new SaveGameManager(directory); var file = directory.resolve("working-capital.scsave").toFile();
        saves.save(file, funded, 1, GameClock.START_TIME.toString());
        var restored = saves.load(file).toGameState(funded.turn(), funded.status());
        assertEquals(funded.industryAccounts(), restored.industryAccounts());
        assertSame(restored, PublicOperatingCapital.prepare(restored));
    }

    @Test void localSystemReservesFundPublicWorkBeforeEmpireTreasury() throws Exception {
        var state = world(1);
        var facility = state.industrialFacilities().getFirst();
        var quote = FacilityOperatingReadiness.inspect(state, "owner", facility.id());
        var local = PlanetaryBalanceSheet.createEmpty("earth", "sol", "owner")
                .withUncollectedLocalCredits(quote.targetCashCredits() * 2);
        var funded = PublicOperatingCapital.prepare(state.toBuilder().planetaryBalanceSheets(List.of(local)).build());

        assertEquals(quote.targetCashCredits(), funded.industryAccounts().getFirst().operatingCashCredits(), 1e-7);
        assertEquals(local.uncollectedLocalCredits() - quote.targetCashCredits(),
                funded.planetaryBalanceSheets().getFirst().uncollectedLocalCredits(), 1e-7);
        assertEquals(state.empires().getFirst().treasuryCredits(), funded.empires().getFirst().treasuryCredits(), 1e-7);
        var posting = funded.financialDebtLedger().journal().stream()
                .filter(entry -> entry.eventType().equals("PUBLIC_FACILITY_WORKING_CAPITAL"))
                .flatMap(entry -> entry.postings().stream())
                .filter(value -> value.accountClass().equals("LOCAL_RESERVES")).findFirst().orElseThrow();
        assertEquals("MUNICIPAL_BALANCE_SHEET", posting.accountType());
        assertEquals("earth", posting.accountId());
        assertSame(funded, PublicOperatingCapital.prepare(funded));
    }

    @Test void limitedLocalReservesAreSharedAcrossEligibleFacilities() throws Exception {
        var state = world(1);
        var first = state.industrialFacilities().getFirst();
        var second = ScenarioFactoryAssets.commission(new IndustrialFacility("factory-second", first.planetId(),
                first.applicationId(), first.ownerEntityId(), first.ownershipType(), first.tier(),
                first.allocatedWorkers(), first.workerProfessionId(), false, 0, first.productionEquipment()));
        var owner = state.empires().getFirst();
        var noEmpireCash = new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), 0,
                owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(),
                owner.systemGovernorAssignments(), owner.unlockedTechIds(), owner.activeShipDesignIds(),
                owner.corporateInterestExpenseDeductibility());
        var facilities = List.of(first, second);
        var accounts = List.of(IndustryAccount.empty(first.id()), IndustryAccount.empty(second.id()));
        var limited = state.toBuilder().empires(List.of(noEmpireCash)).industrialFacilities(facilities)
                .industryAccounts(accounts).build();
        var firstQuote = FacilityOperatingReadiness.inspect(limited, owner.id(), first.id());
        var secondQuote = FacilityOperatingReadiness.inspect(limited, owner.id(), second.id());
        assertEquals(firstQuote.targetCashCredits(), secondQuote.targetCashCredits(), 1e-7);
        var local = PlanetaryBalanceSheet.createEmpty("earth", "sol", "owner")
                .withUncollectedLocalCredits(firstQuote.targetCashCredits());

        var funded = PublicOperatingCapital.prepare(limited.toBuilder().planetaryBalanceSheets(List.of(local)).build());

        assertEquals(firstQuote.targetCashCredits() / 2, funded.industryAccounts().stream()
                .filter(account -> account.facilityId().equals(first.id())).findFirst().orElseThrow()
                .operatingCashCredits(), 1e-7);
        assertEquals(secondQuote.targetCashCredits() / 2, funded.industryAccounts().stream()
                .filter(account -> account.facilityId().equals(second.id())).findFirst().orElseThrow()
                .operatingCashCredits(), 1e-7);
        assertEquals(0, funded.planetaryBalanceSheets().getFirst().uncollectedLocalCredits(), 1e-7);
    }

    @Test void partialLocalAndEmpireReservesStillFundPublicWork() throws Exception {
        var state = world(1); var facility = state.industrialFacilities().getFirst();
        var quote = FacilityOperatingReadiness.inspect(state, "owner", facility.id());
        double each = quote.transferCredits() / 4;
        var reserve = OperatingReservePolicy.forFacilityApplication(facility.applicationId());
        var owner = state.empires().getFirst();
        var limitedOwner = new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                each + reserve.treasuryReserveCredits(),
                owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(),
                owner.systemGovernorAssignments(), owner.unlockedTechIds(), owner.activeShipDesignIds(),
                owner.corporateInterestExpenseDeductibility());
        var local = PlanetaryBalanceSheet.createEmpty("earth", "sol", "owner")
                .withUncollectedLocalCredits(each);
        var limited = state.toBuilder().empires(List.of(limitedOwner)).planetaryBalanceSheets(List.of(local)).build();

        var funded = PublicOperatingCapital.prepare(limited);

        assertEquals(each * 2, funded.industryAccounts().getFirst().operatingCashCredits(), 1e-7);
        assertEquals(0, funded.planetaryBalanceSheets().getFirst().uncollectedLocalCredits(), 1e-7);
        assertEquals(reserve.treasuryReserveCredits(), funded.empires().getFirst().treasuryCredits(), 1e-7);
        assertEquals(2, funded.financialDebtLedger().journal().size());
    }

    @Test void refillUsesObservedDailyCostsWhenTodaysOrderQuoteIsBlocked() throws Exception {
        var state = world(1); var facility = state.industrialFacilities().getFirst();
        var hub = state.commercialHubs().getFirst(); var orders = new TreeMap<>(hub.activeOrders());
        orders.remove("cryolite");
        var blockedHub = hub.withInventory(0, hub.currentStoredWeightKg(), orders);
        var account = state.industryAccounts().getFirst().withDailyPayroll(10, 1000)
                .withPowerCost(500).withMaintenanceCost(200);
        var local = PlanetaryBalanceSheet.createEmpty("earth", "sol", "owner")
                .withUncollectedLocalCredits(100_000);
        var blocked = state.toBuilder().commercialHubs(List.of(blockedHub))
                .industryAccounts(List.of(account)).planetaryBalanceSheets(List.of(local)).build();

        assertEquals(FacilityOperatingReadiness.Status.NO_DEMAND,
                FacilityOperatingReadiness.inspect(blocked, "owner", facility.id()).status());
        var funded = PublicOperatingCapital.prepare(blocked);

        assertEquals(17_000, funded.industryAccounts().getFirst().operatingCashCredits(), 1e-7,
                "The preceding daily operating bill still defines a ten-day refill when today's demand quote is blocked");
        assertEquals(83_000, funded.planetaryBalanceSheets().getFirst().uncollectedLocalCredits(), 1e-7);
    }

    @Test void blockedOrStockedPlantsAndLowTreasuriesReceiveNoTransfer() throws Exception {
        var state = world(1); var hub = state.commercialHubs().getFirst(); var orders = new TreeMap<>(hub.activeOrders());
        orders.put("cryolite", new MarketOrder("cryolite", 60000, 2000, 1, 0));
        var stocked = state.withCommercialHubs(List.of(hub.withInventory(0, hub.currentStoredWeightKg() + 60000, orders)));
        assertSame(stocked, PublicOperatingCapital.prepare(stocked));
        orders = new TreeMap<>(hub.activeOrders()); orders.remove("hydrogen_fluoride");
        var absent = state.withCommercialHubs(List.of(hub.withInventory(0, 0, orders)));
        assertSame(absent, PublicOperatingCapital.prepare(absent));
        var owner = state.empires().getFirst();
        var poor = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), 1, 0,
                owner.controlledSystemIds(), owner.ministries(), owner.systemGovernorAssignments(), owner.unlockedTechIds(), List.of())));
        assertSame(poor, PublicOperatingCapital.prepare(poor));
        var locked = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), 1e9, 0,
                owner.controlledSystemIds(), owner.ministries(), owner.systemGovernorAssignments(), List.of(), List.of())));
        assertSame(locked, PublicOperatingCapital.prepare(locked));
    }

    @Test void installedScaleRaisesTheReserveLimitWhileCurrentReplenishmentBoundsActualFunding() throws Exception {
        var state = world(10); var factory = state.industrialFacilities().getFirst();
        assertEquals(FactorySizing.multiplier(10), OperatingReservePolicy.capacityUnits(factory), 1e-7);
        var quote = FacilityOperatingReadiness.inspect(state, "owner", factory.id());
        assertEquals(FacilityOperatingReadiness.Status.CASH_LOW, quote.status());
        assertEquals(10, OperatingReservePolicy.forApplication(factory.applicationId()).targetDays());
        assertTrue(quote.targetCashCredits() >= quote.dailyCostCredits() * 10 - 1);
    }

    @Test void coreSteelAndShipStructureChainsHaveDataDefinedAutomaticWorkingCapital() {
        for (String applicationId : List.of("pyro_iron_smelting", "alloy_steel", "steel_casting_rolling",
                "aluminum_copper_ship_alloying", "ship_structure_forming")) {
            var policy = OperatingReservePolicy.forFacilityApplication(applicationId);
            assertNotNull(policy, applicationId + " needs a working-capital policy");
            assertTrue(policy.automaticFunding(), applicationId + " must be funded from treasury against demand");
        }
        for (String applicationId : List.of("pyro_iron_smelting", "alloy_steel", "steel_casting_rolling"))
            assertTrue(OperatingReservePolicy.forFacilityApplication(applicationId).maximumCashCredits() >= 5_000_000,
                    applicationId + " must cover the size-one steelmaking input bill");
    }

    @Test void openingElectronicsAndOreProcessingSuppliersHaveAutomaticWorkingCapital() {
        for (String applicationId : List.of("electronics", "electronic_computers", "silicon_refining",
                "copper_flotation", "copper_scrap_refining", "trona_mining", "soda_ash_refining",
                "quartz_rock_mining", "glass_sand_preparation", "industrial_glass_manufacturing",
                "ceramic_synthesis")) {
            var policy = OperatingReservePolicy.forFacilityApplication(applicationId);
            assertNotNull(policy, applicationId + " needs a working-capital policy");
            assertTrue(policy.automaticFunding(), applicationId + " must receive demand-driven public working capital");
            if (!applicationId.equals("quartz_rock_mining"))
                assertTrue(policy.maximumCashCredits() >= 5_000_000,
                        applicationId + " needs enough reserve to cover its size-one input bill");
        }
    }

    @Test void publicFoodSupplyApplicationsOptIntoDemandCheckedTreasuryFunding() {
        for (String applicationId : List.of("industrial_soil_cultivation", "food_processing")) {
            var policy = OperatingReservePolicy.forFacilityApplication(applicationId);
            assertNotNull(policy, applicationId + " needs an operating reserve policy");
            assertTrue(policy.automaticFunding(), applicationId + " must refill working capital only from its owner's treasury");
            assertEquals(10, policy.targetDays(), applicationId + " should retain the configured ten-day operating buffer");
        }
    }

    @Test void syntheticRubberSupplierHasAdequateAutomaticallyFundedOperatingReserve() {
        var policy = OperatingReservePolicy.forFacilityApplication("sbr_polymerization");
        assertNotNull(policy);
        assertTrue(policy.automaticFunding(), "The opening synthetic rubber supplier must recover working capital automatically");
        assertTrue(policy.maximumCashCredits() >= 5_000_000,
                "The reserve cap must cover a meaningful multi-day input and power bill");
        assertEquals(10, policy.targetDays());
    }


    @Test void foodProcessorWorkingCapitalComesFromTreasuryAndSurvivesSaveLoad() throws Exception {
        var state = foodWorld();
        var factory = state.industrialFacilities().getFirst();
        var quote = FacilityOperatingReadiness.inspect(state, "owner", factory.id());
        assertEquals(FacilityOperatingReadiness.Status.CASH_LOW, quote.status(),
                "A staffed food processor with crops, power and a food order should qualify for working cash");

        var funded = PublicOperatingCapital.prepare(state);
        var fundedAccount = funded.industryAccounts().getFirst();
        assertEquals(quote.transferCredits(), fundedAccount.operatingCashCredits(), 1e-7);
        assertEquals(state.empires().getFirst().treasuryCredits(),
                funded.empires().getFirst().treasuryCredits() + fundedAccount.operatingCashCredits(), 1e-7);
        assertEquals(state.commercialHubs(), funded.commercialHubs(),
                "Working capital must not manufacture crop inventory or food stock");
        assertEquals(1, funded.financialDebtLedger().journal().size());

        var processor = new IndustryMarketProcessor();
        var restock = processor.replenishInputs(funded, Map.of(factory.id(), 10), null);
        var nextDay = funded.toBuilder().turn(funded.turn() + 1).empires(restock.empires())
                .corporations(restock.corporations()).commercialHubs(restock.hubs())
                .marketAccounts(restock.marketAccounts()).industryAccounts(restock.industryAccounts())
                .businessLedger(restock.businessLedger()).build();
        assertTrue(nextDay.industryAccounts().getFirst().inputStockKg().getOrDefault("harvested_crops", 0.0) > 0,
                "The funded facility can purchase next-day crop inputs through its operating account");
        var production = processor.process(nextDay, Map.of(factory.id(), 10), Map.of(factory.id(), 0.0),
                Map.of(factory.id(), 10), Map.of(factory.id(), new ProductionWork.EnergyBudget(150, 0, 0)), Map.of(), null);
        assertTrue(production.industryAccounts().getFirst().producedKg().getOrDefault("food_matrix", 0.0) > 0,
                "The funded, restocked food processor should resume production on the next daily step");
        var operated = nextDay.toBuilder().empires(production.empires()).corporations(production.corporations())
                .commercialHubs(production.hubs()).marketAccounts(production.marketAccounts())
                .industryAccounts(production.industryAccounts()).businessLedger(production.businessLedger()).build();

        var file = directory.resolve("food-working-capital.scsave").toFile();
        new SaveGameManager(directory).save(file, operated, 1, GameClock.START_TIME.toString());
        var restored = new SaveGameManager(directory).load(file).toGameState(operated.turn(), operated.status());
        assertEquals(operated.industryAccounts(), restored.industryAccounts());
        assertEquals(operated.financialDebtLedger(), restored.financialDebtLedger());
        assertSame(restored, PublicOperatingCapital.prepare(restored),
                "The saved reserve must not transfer a second time");
    }

    @Test void operatingReserveQuoteExcludesRecipeInputsAlreadyInTheFacilityBuffer() throws Exception {
        var state = foodWorld(); var factory = state.industrialFacilities().getFirst();
        var withoutStock = FacilityOperatingReadiness.inspect(state, "owner", factory.id());
        var stocked = state.withIndustryAccounts(List.of(IndustryAccount.empty(factory.id())
                .withInputStockKg(Map.of("harvested_crops", 1_000_000.0))));
        var withStock = FacilityOperatingReadiness.inspect(stocked, "owner", factory.id());

        assertTrue(withStock.dailyCostCredits() < withoutStock.dailyCostCredits());
        assertTrue(withStock.targetCashCredits() < withoutStock.targetCashCredits());
    }

    private GameState foodWorld() throws Exception {
        var knowledge = new ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(t -> {
            knowledge.add(t.id());
            t.applications().forEach(a -> knowledge.add(a.id()));
        });
        var planet = new Planet("earth", "Earth", "", 5.97e24, 9.81, SolarRadiation.AU_KM,
                0, 12742, "terrestrial", "nitrogen_oxygen", true, .3, List.of(), List.of(),
                List.of(new Population("human", Map.of(25, 1000L))));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0,
                List.of("sol"), List.of(), Map.of(), knowledge, List.of());
        var factory = ScenarioFactoryAssets.commission(new IndustrialFacility("food-processor", "earth",
                "food_processing", "owner", IndustrialFacility.PUBLIC_STATE, 1, 10,
                "industrial_worker", false, 0));
        var orders = new TreeMap<String, MarketOrder>();
        orders.put("harvested_crops", new MarketOrder("harvested_crops", 1000, 0, 1, 0));
        orders.put("food_matrix", new MarketOrder("food_matrix", 0, 10_000, 3, 0));
        orders.put("agricultural_biomass", new MarketOrder("agricultural_biomass", 0, 0,
                MarketProcessor.basePricePerKg("agricultural_biomass"), 0));
        var household = new HouseholdAccount("earth", "sol", "owner", "human", "industrial_worker",
                1000, 0, 0, 0, 0, 0, Map.of(), 0, 0, 0, 0, HouseholdWellbeing.healthy(),
                new HouseholdEmployment(1000, 0, 0, 0));
        return GameState.builder().empires(List.of(owner))
                .solarSystems(List.of(new SolarSystem("sol", "Sol", "", 0, 0, 0,
                        SolarRadiation.SOLAR_MASS_KG, 1392700, "yellow", List.of(planet), List.of())))
                .industrialFacilities(List.of(factory)).industryAccounts(List.of(IndustryAccount.empty(factory.id())))
                .householdAccounts(List.of(household))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e12, 1000, 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e9)))
                .powerGrids(List.of(new PowerGridState("earth", 0, 0, 0, 1e12, 1e12, false))).build();
    }

    private GameState world(int size) throws Exception {
        var known = new ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(t -> { known.add(t.id()); t.applications().forEach(a -> known.add(a.id())); });
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        int workers = (int) Math.ceil(1000 * FactorySizing.multiplier(size));
        var factory = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", "cryolite_synthesis", "owner",
                IndustrialFacility.PUBLIC_STATE, size, workers, "industrial_worker", false, 0));
        var orders = new TreeMap<String, MarketOrder>();
        IndustryRecipeCatalog.find(factory.applicationId()).inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg * FactorySizing.multiplier(size), 0, 1, 0)));
        orders.put("cryolite", new MarketOrder("cryolite", 0, 2000 * FactorySizing.multiplier(size), 1, 0));
        double stock = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        var workforce = new HouseholdAccount("earth", "sol", "owner", "human", "industrial_worker", 1000000, 0, 0, 0, 0, 0,
                Map.of(), 0, 0, 0, 0, HouseholdWellbeing.healthy(), new HouseholdEmployment(1000000, 0, 0, 0));
        return GameState.builder().empires(List.of(owner)).solarSystems(DataModelLoader.loadSolarSystems()).industrialFacilities(List.of(factory))
                .householdAccounts(List.of(workforce)).industryAccounts(List.of(IndustryAccount.empty("factory")))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e12, stock, 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e9)))
                .powerGrids(List.of(new PowerGridState("earth", 0, 0, 0, 1e12, 1e12, false))).build();
    }
}
