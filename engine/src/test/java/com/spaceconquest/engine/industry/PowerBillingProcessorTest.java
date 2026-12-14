package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.HouseholdEmployment;
import com.spaceconquest.engine.economy.HouseholdWellbeing;
import com.spaceconquest.engine.economy.HouseholdWater;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PowerBillingProcessorTest {
    private final PowerBillingProcessor billing = new PowerBillingProcessor();

    @Test
    void householdDemandUsesTheContemporaryResidentialElectricityBenchmark() {
        var reference = ElectricityDemandReference.load();
        double demand = PowerBillingProcessor.householdDemandKwh(List.of("electricity", "industrial_production"),
                false, (long) reference.population());

        assertEquals(7_785_000_000_000.0 / 365.0, demand, 1_000_000.0);
        assertEquals(107.0, reference.residentialKwPerPerson() * 1_000, 1.0);
    }

    @Test
    void electricityReferenceScalesEveryEndUseSectorFromPopulation() {
        var reference = ElectricityDemandReference.load();
        double startingPopulation = 7_800_000_000.0;
        double populationScale = startingPopulation / reference.population();

        assertEquals(1_315.0, reference.averageSectorDemandGw("industry") * populationScale, 1.0);
        assertEquals(658.0, reference.averageSectorDemandGw("commercialAndPublicServices") * populationScale, 1.0);
        assertEquals(252.0, reference.averageSectorDemandGw("agricultureAndOther") * populationScale, 1.0);
        assertEquals(56.0, reference.averageSectorDemandGw("transport") * populationScale, 1.0);
        assertEquals(6_129.0, reference.netSectorConsumptionTwh("commercialAndPublicServices"), 2.0);
    }

    @Test
    void electricityReferenceKeepsGrossGenerationSeparateFromNetDeliveredUse() {
        var reference = ElectricityDemandReference.load();
        double sectorGrossTwh = reference.endUseShares().keySet().stream()
                .mapToDouble(reference::grossSectorGenerationTwh).sum();
        double sectorNetTwh = reference.endUseShares().keySet().stream()
                .mapToDouble(reference::netSectorConsumptionTwh).sum();

        assertEquals(reference.grossGenerationTwh(), sectorGrossTwh, 1e-9);
        assertEquals(reference.netDeliveredGenerationTwh(), sectorNetTwh, 1e-9);
        assertEquals(reference.grossGenerationTwh() * reference.gridAndPlantLossShare(),
                reference.annualGridAndPlantLossTwh(), 1e-9);
        assertEquals(29_048.4, sectorNetTwh, 0.1);
    }

    @Test
    void transportElectricitySettlementRecordsGridLimitedDelivery() {
        var population = new com.spaceconquest.engine.Population("human", Map.of(30, 100L));
        var planet = new com.spaceconquest.engine.Planet("earth", "Earth", "", 1, 1, 1, 0, 1,
                "terrestrial", "nitrogen_oxygen", true, 1, List.of(), List.of(), List.of(population));
        var system = new com.spaceconquest.engine.SolarSystem("sol", "Sol", "", 0, 0, 0,
                1, 1, "yellow", List.of(planet), List.of());
        var empire = new Empire("empire", "Empire", "human", "", 0, 0, List.of("sol"),
                List.of(), Map.of(), List.of("electricity", "industrial_production"), List.of());
        var service = com.spaceconquest.engine.economy.ServiceSectorAccount.empty("earth")
                .receivePayments(1_000, 0, 0, 1).withAdditionalTransportReserve(1_000);
        var grid = new PowerGridState("earth", 10, 0.25, 9.75, 0, 0, false);
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(empire))
                .businessLedger(com.spaceconquest.engine.economy.BusinessLedger.empty()
                        .withServiceSectorAccount("earth", service))
                .powerGrids(List.of(grid)).build();

        var result = billing.process(state, new PowerProcessor.DayResult(List.of(grid), Map.of()),
                List.of(), Map.of(), Map.of("earth", 0.02));
        var settled = result.businessLedger().serviceSectorAccount("earth");

        assertTrue(settled.transportElectricityRequestedKwh() > 6.0);
        assertEquals(6.0, settled.transportElectricityDeliveredKwh(), 1e-9);
        assertEquals(1_000 - 6.0 * 0.02, settled.cashCredits(), 1e-9);
        assertEquals(1_000 - 6.0 * 0.02, settled.transportReserveCredits(), 1e-9);
        assertEquals(0.25, result.grids().getFirst().totalDemandKw(), 1e-9);
    }

    @Test
    void billingDoesNotDispatchAnOrbitalBatteryTwiceAfterStationPowerPass() {
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station", "Station", "sol",
                "orbit", "empire", com.spaceconquest.engine.macrostructure.OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                4, List.of(), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 1, true);
        var stationGrid = new PowerGridState("station", 0, 10, -10, 100, 4, true);
        var state = GameState.builder().orbitalStations(List.of(station)).powerGrids(List.of(stationGrid)).build();
        var duplicateDispatch = new PowerGridState("station", 0, 10, -10, 100, 0, true);

        var result = billing.process(state, new PowerProcessor.DayResult(List.of(duplicateDispatch), Map.of()),
                List.of(), Map.of(), Map.of());

        assertEquals(4, result.grids().getFirst().currentStoredKwh(), 1e-9,
                "billing must start from the station's current stored energy, not a forecast grid");
        var finalGrids = ProductionWork.settleGrids(state, result.grids(), Map.of(), Map.of("station", 1_000.0));
        assertEquals(4, finalGrids.getFirst().currentStoredKwh(), 1e-9,
                "production settlement must not replay the station's daily battery accounting");
    }

    @Test
    void sanitationFailureIsMilderOnPlanetsAndSevereInEnclosedStations() {
        var exposedWater = new HouseholdWater(1, com.spaceconquest.engine.industry.OreInventory.empty(),
                Map.of(), 100, 100, 0, 0);
        var planetAccount = household("planet").withWater(exposedWater);
        var stationAccount = household("station").withWater(exposedWater);
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station", "Station", "sol",
                "orbit", "empire", com.spaceconquest.engine.macrostructure.OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                4, List.of(), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 1, true);
        var planetState = GameState.builder().householdAccounts(List.of(planetAccount)).build();
        var stationState = GameState.builder().householdAccounts(List.of(stationAccount))
                .orbitalStations(List.of(station)).build();
        var emptyPower = new PowerProcessor.DayResult(List.of(), Map.of());

        var planet = billing.process(planetState, emptyPower, List.of(), Map.of(), Map.of()).households().getFirst();
        var orbital = billing.process(stationState, emptyPower, List.of(), Map.of(), Map.of()).households().getFirst();

        assertEquals(0.0, planet.wellbeing().annualShortfallDays(), 1e-9);
        assertEquals(0.0, orbital.wellbeing().annualShortfallDays(), 1e-9);
        assertEquals(0.25 / 365, planet.wellbeing().sanitationBurden(), 1e-9);
        assertEquals(1.0 / 365, orbital.wellbeing().sanitationBurden(), 1e-9);
        assertTrue(orbital.wellbeing().wellbeingIndex() < planet.wellbeing().wellbeingIndex());
    }

    @Test
    void planetGridRetainsReferenceDemandAndBrownoutAfterBilling() {
        var prior = new PowerGridState("planet", 10.0, 20.0, -10.0, 0.0, 0.0, true);
        var state = GameState.builder().powerGrids(List.of(prior)).build();
        var requested = new PowerProcessor().balanceDay(state, Map.of("planet", 10.0), Map.of());

        var settled = billing.process(state, requested, List.of(), Map.of()).grids().getFirst();

        assertEquals(20.0, settled.totalDemandKw(), 1e-9,
                "non-billable reference-sector demand still consumes physical generation");
        assertEquals(-10.0, settled.netBalanceKw(), 1e-9);
        assertTrue(settled.isDeficitBrownoutActive());
    }

    @Test
    void planetGridSettlementPropagatesBrownoutCreatedByActualProcessEnergy() {
        var facility = new IndustrialFacility("factory", "planet", "alloy_steel", "empire",
                IndustrialFacility.PUBLIC_STATE, 1, 1, "industrial_worker", false, 0);
        var state = GameState.builder().industrialFacilities(List.of(facility)).powerGrids(List.of()).build();
        var requested = new PowerGridState("planet", 5.0, 5.0, 0.0, 0.0, 0.0, false);

        var settled = ProductionWork.settleGrids(state, List.of(requested),
                Map.of("factory", new ProductionWork.EnergyBudget(24.0, 24.0)), Map.of("planet", 48.0))
                .getFirst();

        assertEquals(6.0, settled.totalDemandKw(), 1e-9);
        assertEquals(-1.0, settled.netBalanceKw(), 1e-9);
        assertTrue(settled.isDeficitBrownoutActive(),
                "settlement must preserve a brownout caused by actual production energy");
    }

    @Test
    void planetGridReplacesAllocatedFactoryLoadWithActualEnergyUse() {
        var facility = new IndustrialFacility("factory", "planet", "alloy_steel", "empire",
                IndustrialFacility.PUBLIC_STATE, 1, 1, "industrial_worker", false, 0);
        var state = GameState.builder().industrialFacilities(List.of(facility)).powerGrids(List.of()).build();
        var requested = new PowerGridState("planet", 5.0, 5.0, 0.0, 0.0, 0.0, false);

        var settled = ProductionWork.settleGrids(state, List.of(requested),
                Map.of("factory", new ProductionWork.EnergyBudget(24.0, 24.0)), Map.of())
                .getFirst();

        assertEquals(4.0, settled.totalDemandKw(), 1e-9,
                "unused allocated factory electricity must not remain as actual grid consumption");
        assertFalse(settled.isDeficitBrownoutActive());
    }

    @Test
    void orbitalFactoryProcessEnergyIsSettledAgainstStationBattery() {
        var battery = new com.spaceconquest.engine.macrostructure.StationModule("battery", "Battery",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_POWER, 1, 100, 0, 0,
                100, Map.of(), "technician", 0, true, 0, 0, 0, 0, 0, 0, 0,
                null, null, null, null, 0, null, 1, 1);
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station", "Station", "sol",
                "orbit", "empire", com.spaceconquest.engine.macrostructure.OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                4, List.of(battery), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 1, true);
        var facility = new IndustrialFacility("orbital-factory", station.id(), "alloy_steel", "empire",
                IndustrialFacility.PUBLIC_STATE, 1, 1, "industrial_worker", false, 0);
        var prior = new PowerGridState(station.id(), 0, 0, 0, 100, 100, false);
        var state = GameState.builder().orbitalStations(List.of(station)).industrialFacilities(List.of(facility))
                .powerGrids(List.of(prior)).build();
        var day = new PowerProcessor.DayResult(List.of(prior), Map.of(), Map.of(facility.id(), 12.0));

        var result = billing.process(state, day, List.of(), Map.of(), Map.of());

        assertEquals(88, result.grids().getFirst().currentStoredKwh(), 1e-9,
                "actual orbital factory process energy must reduce station stored power");
    }

    @Test
    void generatorRevenueUsesEachPlantsShareOfLocalProduction() {
        GameState base = state(1_000.0, 10.0);
        IndustrialFacility second = new IndustrialFacility("second_plant", "earth",
                "wind_power", "empire", IndustrialFacility.PUBLIC_STATE, 1, 100,
                "technician", false, 0.0);
        GameState state = base.toBuilder()
                .industrialFacilities(List.of(base.industrialFacilities().getFirst(),
                        base.industrialFacilities().get(1), second))
                .industryAccounts(List.of(base.industryAccounts().getFirst(),
                        IndustryAccount.empty(second.id()))).build();
        var requested = new PowerProcessor().balanceDay(state, Map.of("earth", 100.0), Map.of());
        IndustryAccount quarter = generation(25.0);
        IndustryAccount threeQuarters = new IndustryAccount(second.id(), Map.of(), Map.of(),
                Map.of(), 0, 0, 0, 0, 75.0, 0);
        var result = billing.process(state, requested,
                List.of(quarter, threeQuarters), Map.of(), Map.of("earth", .02));
        assertEquals(2.0, result.households().getFirst().electricitySpendingCredits(), 0.001);
        assertEquals(0.5, result.plantSales().get("plant"), 0.001);
        assertEquals(1.5, result.plantSales().get("second_plant"), 0.001);
    }

    @Test
    void householdBillingUsesCurrentDemandWhenPriorShortfallIsZero() {
        GameState base = state(1_000.0, 1_000.0);
        Empire empire = base.empires().getFirst();
        double demand = PowerBillingProcessor.householdDemandKwh(empire, 100);
        double tariff = 0.02;
        var grid = new PowerGridState("earth", demand / 24.0, demand / 24.0, 0.0,
                0.0, 0.0, false);
        GameState state = base.toBuilder().powerGrids(List.of(grid)).build();

        var result = billing.process(state, new PowerProcessor.DayResult(List.of(grid), Map.of()),
                List.of(generation(demand)), Map.of(), Map.of("earth", tariff));

        assertEquals(0.0, result.households().getFirst().unmetBasicElectricityKwh(), 0.001);
        assertEquals(demand * tariff, result.households().getFirst().electricitySpendingCredits(), 0.001);
        assertEquals(1_000.0 - demand * tariff, result.households().getFirst().savingsCredits(), 0.001);
    }

    @Test
    void industrialShiftsPayPlantAndStopWhenOwnerCannotAffordElectricity() {
        GameState state = state(1.0, 10.0);
        var requested = new PowerProcessor().balanceDay(state, Map.of("earth", 6_000.0),
                Map.of("farm", 100));
        var result = billing.process(state, requested, List.of(generation(144_000.0)),
                Map.of("farm", 100), Map.of("earth", .02));

        assertEquals(100, result.poweredWorkers().get("farm"));
        assertTrue(result.facilityPowerCosts().isEmpty(), "Typed work is charged on actual production");
        assertEquals(105, result.productionEnergy().get("farm").availableKwh(), 0.001,
                "household electricity is served before the farm's available production allocation");
        var funded = state.toBuilder().empires(result.empires()).corporations(result.corporations())
                .industryAccounts(List.of(
                        result.industryAccounts().stream().filter(account -> "plant".equals(account.facilityId()))
                                .findFirst().orElseThrow().withDailyTransactions(generation(144_000.0)),
                        IndustryAccount.empty("farm").withInputStockKg(Map.of("harvested_crops", 1_000.0))))
                .marketAccounts(List.of()).build();
        var production = new IndustryMarketProcessor().process(funded, result.poweredWorkers(), Map.of(), Map.of("farm", 100), result.productionEnergy());
        var account = production.industryAccounts().stream().filter(a -> a.facilityId().equals("farm")).findFirst().orElseThrow();
        assertEquals(1, account.powerCostsCredits(), .001, account.toString());
        assertEquals(800.0 / 3, account.producedKg().get("food_matrix"), .001);
        assertEquals(0, production.corporations().getFirst().liquidCapitalReserves(), .001);
        assertEquals(1, production.productionPlantSales().get("plant"), .001);
        assertEquals(2.0, result.households().getFirst().electricitySpendingCredits(), 0.001);
        assertEquals(0.0, result.households().getFirst().unmetBasicElectricityKwh(), 0.001);
        assertEquals(8.0, result.households().getFirst().savingsCredits(), 0.001);
        assertEquals(2.0, result.plantSales().get("plant"), 0.001);
        assertEquals(1_000.0, result.empires().getFirst().treasuryCredits(), 0.001);
        assertEquals(1_002.0, result.industryAccounts().getFirst().operatingCashCredits(), 0.001);
        assertTrue(result.imperialReceipts().isEmpty());
    }

    @Test
    void unmetHouseholdElectricityDoesNotCreateRevenueOrNegativeSavings() {
        GameState state = state(100.0, 1.0);
        var requested = new PowerProcessor().balanceDay(state, Map.of("earth", 0.0), Map.of());
        var result = billing.process(state, requested, List.of(generation(0.0)), Map.of());

        assertEquals(100.0, result.households().getFirst().unmetBasicElectricityKwh(), 0.001);
        assertEquals(0.0, result.households().getFirst().electricitySpendingCredits(), 0.001);
        assertEquals(1.0, result.households().getFirst().savingsCredits(), 0.001);
        assertTrue(result.plantSales().isEmpty());
    }

    @Test
    void batteriesCanSupplyAlreadyStoredPowerWithoutInventingPlantRevenue() {
        GameState state = state(100.0, 1.0).toBuilder()
                .powerGrids(List.of(new PowerGridState("earth", 0.0, 100.0 / 24.0,
                        -100.0 / 24.0, 100.0, 100.0, false))).build();
        var requested = new PowerProcessor().balanceDay(state, Map.of("earth", 0.0), Map.of());
        var result = billing.process(state, requested, List.of(generation(0.0)), Map.of());

        assertEquals(0.0, result.households().getFirst().unmetBasicElectricityKwh(), 0.001);
        assertEquals(0.0, result.households().getFirst().electricitySpendingCredits(), 0.001);
        assertEquals(0.0, result.grids().getFirst().currentStoredKwh(), 0.001);
        assertTrue(result.plantSales().isEmpty());
    }

    private GameState state(double corporateCash, double householdCash) {
        Empire empire = new Empire("empire", "Empire", "human", "Individualist", 1_000.0,
                0.2, List.of("sol"), List.of(), Map.of(),
                List.of("electricity", "industrial_production", "food_processing", "solar_power"), List.of());
        Corporation corporation = new Corporation("corp", "Farm", "empire", "earth",
                "AGRICULTURE", corporateCash, List.of("farm"), List.of(), List.of());
        IndustrialFacility plant = new IndustrialFacility("plant", "earth", "solar_power", "empire",
                IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0.0);
        IndustrialFacility farm = new IndustrialFacility("farm", "earth", "food_processing",
                "corp", IndustrialFacility.PRIVATE_CORPORATE, 1, 100, "industrial_worker", false, 0.0);
        HouseholdAccount household = new HouseholdAccount("earth", "sol", "empire", "human", "farmer",
                100, householdCash, 0.0, 0.0, 0.0, 0.0, Map.of(), 1.0, 1.0, 0.0, 100.0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none());
        return GameState.builder().empires(List.of(empire)).corporations(List.of(corporation))
                .commercialHubs(List.of(new com.spaceconquest.engine.CommercialHub("hub", "earth", 0, 10000, 1000, 10,
                        Map.of("harvested_crops", new com.spaceconquest.engine.MarketOrder("harvested_crops", 1000, 0, 0, 0)),
                        Map.of("food_matrix", new com.spaceconquest.engine.market.HubStockTarget(0, 800.0 / 3)))))
                .industrialFacilities(List.of(plant, farm).stream().map(com.spaceconquest.engine.scenario.ScenarioFactoryAssets::commission).toList()).householdAccounts(List.of(household))
                .industryAccounts(List.of(IndustryAccount.empty("plant").withOperatingCash(1_000.0)))
                .powerGrids(List.of(new PowerGridState("earth", 0.0, 100.0 / 24.0,
                        -100.0 / 24.0, 0.0, 0.0, false))).build();
    }

    private HouseholdAccount household(String bodyId) {
        return new HouseholdAccount(bodyId, "sol", "empire", "human", "farmer", 1,
                0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none());
    }

    private IndustryAccount generation(double kwh) {
        return new IndustryAccount("plant", Map.of(), Map.of(), Map.of(), 0.0, 0.0,
                0.0, 0.0, kwh, 0.0);
    }
}
