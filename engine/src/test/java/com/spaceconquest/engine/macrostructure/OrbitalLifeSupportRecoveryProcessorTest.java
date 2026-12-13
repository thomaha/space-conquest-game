package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.PopulationProcessor;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.RespirationPolicy;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.HouseholdEmployment;
import com.spaceconquest.engine.economy.HouseholdWater;
import com.spaceconquest.engine.economy.HouseholdWellbeing;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import com.spaceconquest.engine.habitation.PassengerManifest;
import com.spaceconquest.engine.habitation.PassengerTransitProcessor;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrbitalLifeSupportRecoveryProcessorTest {
    @Test
    void stationAtmosphereLeakageComesFromInstalledTechnologyAndDoesNotRequireStaffing() throws Exception {
        Race human = human();
        StationModule full = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_life_support").module().withPayroll(6, 0);
        StationModule unstaffed = full.withPayroll(0, 0);
        OrbitalStation fullyStaffed = station(full, Map.of(), 600);
        OrbitalStation withoutStaff = station(unstaffed, Map.of(), 600);

        var fullLoss = OrbitalAtmospherePolicy.dailyLeakageKg(fullyStaffed, human, 600);
        var unstaffedLoss = OrbitalAtmospherePolicy.dailyLeakageKg(withoutStaff, human, 600);

        assertEquals(9.48, fullLoss.get("nitrogen_gas"), 1e-8);
        assertEquals(2.52, fullLoss.get("oxygen_gas"), 1e-8);
        assertEquals(fullLoss, unstaffedLoss);
    }

    @Test
    void stationGasReserveOutlookUsesInstalledFillLeakageAndBreathingData() throws Exception {
        Race human = human();
        StationModule habitation = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_habitation_block").module();
        StationModule lifeSupport = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_life_support").module().withPayroll(6, 0);
        OrbitalStation station = new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, List.of(habitation, lifeSupport),
                Map.of("oxygen_gas", 3_000.0, "nitrogen_gas", 6_000.0),
                0, 0, 0, 0, 100, 100, "steel", 0, true,
                List.of(new Population("human", Map.of(25, 600L))))
                .withCabinAtmosphereByProfile(Map.of("oxygen", new com.spaceconquest.engine.ship.CabinAtmosphereState(
                        Map.of("oxygen_gas", 1_200.0, "nitrogen_gas", 3_000.0))));

        var reserves = OrbitalAtmospherePolicy.resupplyStatus(station, Map.of(human.id(), human));
        var oxygen = reserves.stream().filter(item -> item.materialId().equals("oxygen_gas")).findFirst().orElseThrow();
        double dailyUse = RespirationPolicy.load().forRace(human).requiredKg(600).get("oxygen_gas") + 2.52;
        assertEquals(1_200, oxygen.cabinKg(), 1e-9);
        assertEquals(3_000, oxygen.cargoKg(), 1e-9);
        assertEquals(dailyUse, oxygen.dailyUseKg(), 1e-9);
        assertEquals(1_920, oxygen.minimumCabinKg(), 1e-9);
        assertEquals((4_200 - 1_920) / dailyUse, oxygen.daysUntilMinimum(), 1e-9);
        assertEquals(0, oxygen.immediateShortfallKg(), 1e-9);

        OrbitalStation lowStock = station.withCargo(Map.of("oxygen_gas", 500.0));
        var lowOxygen = OrbitalAtmospherePolicy.resupplyStatus(lowStock, Map.of(human.id(), human)).stream()
                .filter(item -> item.materialId().equals("oxygen_gas")).findFirst().orElseThrow();
        assertEquals(220, lowOxygen.immediateShortfallKg(), 1e-9);
    }

    @Test
    void stationModuleRecyclesHouseholdWaterAndRespirationOxygenWithoutMarket() throws Exception {
        Race human = human();
        StationModule module = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_life_support").module().withPayroll(6, 0);
        OrbitalStation station = station(module, Map.of("purified_water", 200.0), 600);
        HouseholdAccount account = householdWithWastewater("station", human.id(), 600, 10);
        double forecastRecovery = OrbitalHouseholdWaterRecoveryProcessor.forecastPotableWaterRecoveryKgPerDay(
                station, "household_wastewater", 10, 0);
        GameState state = GameState.builder().orbitalStations(List.of(station))
                .householdAccounts(List.of(account)).build();

        state = new OrbitalHouseholdWaterRecoveryProcessor().process(state);
        OrbitalStation waterStation = state.orbitalStations().getFirst();
        assertEquals(200 + forecastRecovery, waterStation.storedCargoKg().get("purified_water"), 1e-8);
        assertEquals(9.8, forecastRecovery, 1e-8);
        assertEquals(0.2, waterStation.storedCargoKg().get("household_wastewater_residue"), 1e-8);
        assertTrue(state.householdAccounts().getFirst().water().wastewater().lots().isEmpty());

        state = new OrbitalRespirationGasCaptureProcessor().process(state, List.of(human));
        state = new OrbitalRespirationOxygenRecoveryProcessor().process(state, List.of(human));
        OrbitalStation recovered = state.orbitalStations().getFirst();
        double oxygenDemand = RespirationPolicy.load().forRace(human).requiredKg(600).get("oxygen_gas");
        assertEquals(oxygenDemand * 0.47, recovered.storedCargoKg().get("oxygen_gas"), 1e-8);
        assertEquals(oxygenDemand * 0.47 * 0.25, recovered.storedCargoKg().get("methane_gas"), 1e-8);
        assertTrue(recovered.storedCargoKg().getOrDefault("carbon_dioxide_gas", 0.0) < 600,
                "captured carbon dioxide should be consumed by the Sabatier recovery step");
    }

    @Test
    void breathingCo2RecoveryDoesNotFillOrbitalStorageOverTime() throws Exception {
        Race human = human();
        StationModule lifeSupport = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_life_support").module().withPayroll(6, 0);
        OrbitalStation orbital = station(lifeSupport, Map.of("purified_water", 1_000.0), 6);
        GameState state = GameState.builder().orbitalStations(List.of(orbital))
                .householdAccounts(List.of(householdWithWastewater("station", human.id(), 6, 1))).build();

        for (int day = 0; day < 365; day++) {
            state = new OrbitalRespirationGasCaptureProcessor().process(state, List.of(human));
            state = new OrbitalRespirationOxygenRecoveryProcessor().process(state, List.of(human));
        }

        OrbitalStation afterYear = state.orbitalStations().getFirst();
        assertTrue(afterYear.storedCargoKg().getOrDefault("carbon_dioxide_gas", 0.0) < 1e-6,
                "the life-support loop should capture only the CO2 its oxygen recovery can process");
        assertTrue(afterYear.storedCargoMassKg() < afterYear.cargoCapacityKg(),
                "breathing byproducts must not consume all provision storage and block resupply");
    }

    @Test
    void stationWaterReserveOutlookUsesStaffedReclamationAndNetLoss() throws Exception {
        Race human = human();
        StationModule template = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_life_support").module();
        StationModule staffed = template.withPayroll(6, 0);
        StationModule partlyStaffed = template.withPayroll(3, 0);
        StationModule unstaffed = template.withPayroll(0, 0);
        OrbitalStation staffedStation = station(staffed, Map.of("purified_water", 5_000.0), 1_000);
        OrbitalStation partlyStaffedStation = station(partlyStaffed, Map.of("purified_water", 5_000.0), 1_000);
        OrbitalStation unstaffedStation = station(unstaffed, Map.of("purified_water", 5_000.0), 1_000);
        OrbitalStation disabledStation = staffedStation.withCombatState(0, 0,
                staffedStation.storedCargoKg(), staffedStation.modules());
        OrbitalStation sixHundredResidents = station(staffed, Map.of("purified_water", 5_000.0), 600);
        var supportedReserve = OrbitalHouseholdSupplyPolicy.resupplyStatus(sixHundredResidents,
                Map.of(human.id(), human)).stream()
                .filter(item -> item.materialId().equals("purified_water")).findFirst().orElseThrow();

        var reserve = OrbitalHouseholdSupplyPolicy.resupplyStatus(staffedStation, Map.of(human.id(), human)).stream()
                .filter(item -> item.materialId().equals("purified_water")).findFirst().orElseThrow();
        OrbitalStation lowDemandStation = station(staffed, Map.of("purified_water", 3_000.0), 400);
        var lowDemandReserve = OrbitalHouseholdSupplyPolicy.resupplyStatus(lowDemandStation,
                Map.of(human.id(), human)).stream()
                .filter(item -> item.materialId().equals("purified_water")).findFirst().orElseThrow();
        assertEquals(lowDemandReserve.dailyUseKg()
                        * com.spaceconquest.engine.economy.HouseholdWaterPolicy.load().orbitalWastewaterFraction()
                        * staffed.resourceRecovery().waterRecoveryFraction(),
                lowDemandReserve.recoveredDailyKg(), 1e-9,
                "life-support throughput should cover the normal flow for its supported population");
        HouseholdAccount queuedWastewater = householdWithWastewater("station", human.id(), 400, 10);
        var reserveWithQueue = OrbitalHouseholdSupplyPolicy.resupplyStatus(lowDemandStation,
                Map.of(human.id(), human), List.of(queuedWastewater)).stream()
                .filter(item -> item.materialId().equals("purified_water")).findFirst().orElseThrow();
        var noRecovery = OrbitalHouseholdSupplyPolicy.resupplyStatus(unstaffedStation, Map.of(human.id(), human)).stream()
                .filter(item -> item.materialId().equals("purified_water")).findFirst().orElseThrow();
        var partialRecovery = OrbitalHouseholdSupplyPolicy.resupplyStatus(partlyStaffedStation, Map.of(human.id(), human)).stream()
                .filter(item -> item.materialId().equals("purified_water")).findFirst().orElseThrow();
        var disabledRecovery = OrbitalHouseholdSupplyPolicy.resupplyStatus(disabledStation, Map.of(human.id(), human)).stream()
                .filter(item -> item.materialId().equals("purified_water")).findFirst().orElseThrow();

        assertTrue(reserve.recoveredDailyKg() > 0);
        assertEquals(1_560, supportedReserve.dailyUseKg(), 1e-9);
        assertEquals(1_528.8, supportedReserve.recoveredDailyKg(), 1e-9);
        assertEquals(31.2, supportedReserve.netDailyLossKg(), 1e-9);
        assertTrue(supportedReserve.recoveredDailyKg() < supportedReserve.dailyUseKg(),
                "the unrecovered two percent remains a daily resupply loss");
        assertTrue(reserve.recoveredDailyKg() < reserve.dailyUseKg());
        assertEquals(reserve.dailyUseKg() - reserve.recoveredDailyKg(), reserve.netDailyLossKg(), 1e-9);
        assertTrue(reserve.daysRemaining() > noRecovery.daysRemaining());
        assertEquals(0, noRecovery.recoveredDailyKg(), 1e-9);
        assertEquals(reserve.recoveredDailyKg() * 0.5, partialRecovery.recoveredDailyKg(), 1e-9);
        assertEquals(0, disabledRecovery.recoveredDailyKg(), 1e-9);
        assertEquals(10, reserveWithQueue.wastewaterQueuedKg(), 1e-9);
        assertEquals(9.8, reserveWithQueue.queuedRecoveryKg(), 1e-9);
        assertTrue(reserveWithQueue.daysRemaining() > lowDemandReserve.daysRemaining());

        double foodDemand = com.spaceconquest.engine.economy.HouseholdProvisionPolicy
                .dailyRequirements(1_000, human).get("food_matrix");
        double storedFood = Math.min(90, foodDemand);
        OrbitalStation cargoLimited = station(staffed, Map.of("purified_water", 10.0,
                "food_matrix", storedFood, "other_cargo", 5_000 - storedFood - 10), 1_000);
        var limitedReserve = OrbitalHouseholdSupplyPolicy.resupplyStatus(cargoLimited, Map.of(human.id(), human)).stream()
                .filter(item -> item.materialId().equals("purified_water")).findFirst().orElseThrow();
        double wastewaterAvailable = limitedReserve.dailyUseKg()
                * com.spaceconquest.engine.economy.HouseholdWaterPolicy.load().orbitalWastewaterFraction();
        double provisionCargoFreed = 10 + Math.min(storedFood, foodDemand);
        assertEquals(Math.min(provisionCargoFreed, wastewaterAvailable)
                        * staffed.resourceRecovery().waterRecoveryFraction(),
                limitedReserve.recoveredDailyKg(), 1e-9);

        StationModule habitation = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_habitation_block").module();
        OrbitalStation atmosphereStock = new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, List.of(habitation, staffed),
                Map.of("purified_water", 10.0, "oxygen_gas", 1_200.0, "nitrogen_gas", 3_000.0,
                        "other_cargo", 790.0),
                0, 0, 0, 0, 100, 100, "steel", 0, true,
                List.of(new Population("human", Map.of(25, 600L))));
        var atmosphereReserve = OrbitalHouseholdSupplyPolicy.resupplyStatus(atmosphereStock,
                Map.of(human.id(), human)).stream()
                .filter(item -> item.materialId().equals("purified_water")).findFirst().orElseThrow();
        OrbitalStation noAtmosphereStock = station(staffed,
                Map.of("purified_water", 10.0, "other_cargo", 4_990.0), 600);
        var noAtmosphereReserve = OrbitalHouseholdSupplyPolicy.resupplyStatus(noAtmosphereStock,
                Map.of(human.id(), human)).stream()
                .filter(item -> item.materialId().equals("purified_water")).findFirst().orElseThrow();
        assertTrue(atmosphereReserve.recoveredDailyKg() > noAtmosphereReserve.recoveredDailyKg());
    }

    @Test
    void shipLifeSupportRecyclesWaterAndUsesCapturedBreathingGas() throws Exception {
        Race human = human();
        String designId = "life_support_test_design";
        ShipDesign design = new ShipDesign(designId, designId, "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of("mod_ship_life_support_oxygen"), "steel", 0,
                1_000, 100_000, 0, 0, 1, 0, 0, true, false);
        var needs = new PopulationProcessor().calculateDailyMarketRequirements(4, human, "none", true);
        Map<String, Double> cargo = new HashMap<>();
        needs.forEach((id, kg) -> cargo.put(id, kg * 2));
        cargo.merge("purified_water", 100.0, Double::sum);
        ShipInstance ship = new ShipInstance("ship", designId, "owner", 100, 0, 0,
                cargo, 4, human.id(), ShipInstance.MODE_CONSCIOUS, null, null);
        Fleet fleet = new Fleet("fleet", "Test ship", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship));
        PassengerManifest manifest = new PassengerManifest("ship", "earth", "mars", human.id(), Map.of(25, 4L));
        GameState state = GameState.builder().shipDesigns(List.of(design)).fleets(List.of(fleet))
                .passengerManifests(List.of(manifest)).build();

        GameState advanced = PassengerTransitProcessor.advanceDayWithLifeSupportRecovery(state, List.of(human));
        ShipInstance supplied = advanced.fleets().getFirst().ships().getFirst();
        double shipWaterRecovery = com.spaceconquest.engine.ship.CabinAtmospherePolicy
                .waterRecoveryFraction(design, ship, human);
        double orbitalWaterRecovery = com.spaceconquest.engine.economy.HouseholdWaterPolicy.load()
                .orbitalWastewaterFraction() * com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_life_support").module().resourceRecovery().waterRecoveryFraction();
        assertEquals(4, supplied.passengerCount());
        assertEquals(orbitalWaterRecovery, shipWaterRecovery, 1e-9,
                "ship and station life support should recover the same fraction at the opening technology level");
        assertEquals(needs.get("purified_water") * (1 - shipWaterRecovery),
                supplied.storedCargoKg().get("household_wastewater_residue"), 1e-8);
        assertTrue(supplied.storedCargoKg().getOrDefault("methane_gas", 0.0) > 0,
                "ship life support should store the Sabatier methane byproduct");
        assertTrue(supplied.storedCargoKg().getOrDefault("household_wastewater_residue", 0.0) > 0,
                "ship life support should retain the unrecovered water fraction as residue");
        assertTrue(supplied.storedCargoKg().getOrDefault("oxygen_gas", 0.0) > needs.get("oxygen_gas"),
                "recovered oxygen should be available to the ship on following days");
    }

    private Race human() throws Exception {
        return DataModelLoader.loadRaces().stream().filter(race -> race.id().equals("human")).findFirst().orElseThrow();
    }

    private OrbitalStation station(StationModule module, Map<String, Double> cargo, long population) {
        return new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, List.of(module), cargo,
                0, 0, 0, 0, 100, 100, "steel", 0, true,
                List.of(new Population("human", Map.of(25, population))));
    }

    private HouseholdAccount householdWithWastewater(String bodyId, String raceId, long count, double kilograms) {
        var wastewater = new OreInventory(List.of(new OreLot("household_wastewater", "test:crew",
                kilograms, OreAssay.standard("household_wastewater"))));
        var water = new HouseholdWater(-1, wastewater, Map.of(), 0, 0, 0, 1);
        return new HouseholdAccount(bodyId, "sol", "owner", raceId, "laborer", count,
                0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none()).withWater(water);
    }
}
