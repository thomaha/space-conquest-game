package com.spaceconquest.engine;

import com.spaceconquest.engine.economy.*;
import com.spaceconquest.engine.market.MarketDemandProcessor;
import com.spaceconquest.engine.scenario.StartingEconomySeeder;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RespirationPolicyTest {
    @Test void eachCatalogSpeciesHasACompatibleNativeAtmosphereAndExplicitSealedRequirements() throws Exception {
        var policy = RespirationPolicy.load(); var processor = new PopulationProcessor();
        for (var race : DataModelLoader.loadRaces()) {
            var profile = policy.forRace(race);
            assertTrue(profile.suppliedBy(profile.nativeAtmosphere()), race.id());
            var ambient = processor.calculateDailyMarketRequirements(1000, race, profile.nativeAtmosphere());
            var sealed = processor.calculateDailyNutrientRequirements(1000, race);
            profile.requiredKg(1000).forEach((id, kg) -> {
                assertFalse(ambient.containsKey(id), race.id());
                assertEquals(kg, sealed.get(id), 1e-9, race.id());
            });
        }
        var human = race("human"); var ammonia = race("ammonia_entity");
        assertEquals(840, processor.calculateDailyMarketRequirements(1000, human, "nitrogen_methane").get("oxygen_gas"));
        assertEquals(50, processor.calculateDailyMarketRequirements(1000, ammonia, "nitrogen_oxygen").get("nitrogen_gas"));
        assertEquals(840, processor.calculateDailyMarketRequirements(1000, human, "trace_oxygen").get("oxygen_gas"));
        assertEquals(100, processor.calculateDailyMarketRequirements(1000, ammonia, "nitrogen_methane").get("methane_ice"));
    }

    @Test void nitrogenBreathersUseAmbientGasInPurchasesForecastsAndOpeningStocks() throws Exception {
        var race = race("ammonia_entity"); var nativeState = world(race, "nitrogen_methane"); var sealed = world(race, "none");
        var households = new HouseholdEconomyProcessor();
        var nativeResult = households.process(nativeState, List.of(race)); var sealedResult = households.process(sealed, List.of(race));
        assertEquals(1000, nativeResult.commercialHubs().getFirst().activeOrders().get("nitrogen_gas").supplyKg(), 1e-8);
        assertEquals(950, sealedResult.commercialHubs().getFirst().activeOrders().get("nitrogen_gas").supplyKg(), 1e-8);
        var forecast = new MarketDemandProcessor();
        assertEquals(0, forecast.refresh(nativeState, List.of(race)).getFirst().activeOrders().get("nitrogen_gas").demandKg(), 1e-8);
        assertEquals(50, forecast.refresh(sealed, List.of(race)).getFirst().activeOrders().get("nitrogen_gas").demandKg(), 1e-8);
        var seeder = new StartingEconomySeeder(List.of(race)); var population = List.of(new Population(race.id(), Map.of(25, 1000L)));
        var nativeHub = seeder.createOpeningHub("native", "world", "nitrogen_methane", population, 10, List.of());
        var sealedHub = seeder.createOpeningHub("sealed", "world", "none", population, 10, List.of());
        assertFalse(nativeHub.activeOrders().containsKey("nitrogen_gas"));
        assertEquals(3000, sealedHub.activeOrders().get("nitrogen_gas").supplyKg(), 1e-8);
    }

    @Test void passengersKeepGasDemandAndIncompatibleAtmospheresRestoreSurfaceDemand() throws Exception {
        var race = race("ammonia_entity"); var processor = new PopulationProcessor();
        var ship = new ShipInstance("ship", "design", "owner", 100, 0, 0,
                Map.of("methane_ice", 100.0, "nitrogen_gas", 50.0), 1000, race.id(), ShipInstance.MODE_CONSCIOUS, null, null, null);
        var supplied = processor.processPassengerLifeSupport(ship, race, ship.storedCargoKg());
        assertFalse(supplied.lifeSupportDeficit());
        assertEquals(50, supplied.consumedSupplies().get("nitrogen_gas"), 1e-8);
        var missing = processor.processPassengerLifeSupport(ship, race, Map.of("methane_ice", 100.0));
        assertTrue(missing.lifeSupportDeficit());
        assertTrue(processor.calculateDailyMarketRequirements(1000, race, "nitrogen_methane").get("nitrogen_gas") == null);
        assertEquals(50, processor.calculateDailyMarketRequirements(1000, race, "toxic").get("nitrogen_gas"), 1e-8);
    }

    @Test void orbitalLifeSupportCapturesOnlySuppliedRespirationAndRespectsModuleCapacity() throws Exception {
        var human = race("human");
        var stationTemplate = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_life_support").module();
        var recovery = stationTemplate.withPayroll(6, 0);
        var storage = new com.spaceconquest.engine.macrostructure.StationModule("cargo", "Cargo storage",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_STORAGE, 1, 100, 0, 0,
                Map.of(), "industrial_worker", 0, true, 0, 0, 2_000, 0, 0, 0, 0);
        var station = new OrbitalStation("station", "Habitat", "system", "", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, List.of(recovery, storage), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 1, true,
                List.of(new Population(human.id(), Map.of(25, 1_000L))));
        var supplied = household("station", human.id(), 1_000, Map.of());
        var captured = capture(station, supplied, human);
        assertEquals(600, captured.storedCargoKg().get("carbon_dioxide_gas"), 1e-8);
        var market = new CommercialHub("station-market", "station", 0, 2_000, 0, 10, Map.of());
        var stored = new com.spaceconquest.engine.macrostructure.OrbitalStationCargoStorageProcessor()
                .storeCargo(GameState.builder().orbitalStations(List.of(captured)).commercialHubs(List.of(market)).build());
        assertEquals(600, stored.commercialHubs().getFirst().activeOrders()
                .get("carbon_dioxide_gas").supplyKg(), 1e-8);

        var shortfall = household("station", human.id(), 1_000, Map.of("oxygen_gas", 420.0));
        assertEquals(500, capture(station, shortfall, human).storedCargoKg().get("carbon_dioxide_gas"), 1e-8);
        var noOxygen = household("station", human.id(), 1_000, Map.of("oxygen_gas", 840.0));
        assertFalse(capture(station, noOxygen, human).storedCargoKg().containsKey("carbon_dioxide_gas"));
    }

    private OrbitalStation capture(OrbitalStation station, HouseholdAccount household, Race race) {
        var state = GameState.builder().orbitalStations(List.of(station)).householdAccounts(List.of(household)).build();
        return new com.spaceconquest.engine.macrostructure.OrbitalRespirationGasCaptureProcessor()
                .process(state, List.of(race)).orbitalStations().getFirst();
    }

    private HouseholdAccount household(String body, String raceId, long headcount, Map<String, Double> unmet) {
        return new HouseholdAccount(body, "system", "owner", raceId, "laborer", headcount,
                0, 0, 0, 0, 0, unmet, 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none());
    }

    private Race race(String id) throws Exception { return DataModelLoader.loadRaces().stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow(); }
    @Test void orbitalResidentsCannotUseTheirPlanetaryHostsAtmosphere() throws Exception {
        var race = race("ammonia_entity"); var state = world(race, "nitrogen_methane");
        var station = new OrbitalStation("station", "Orbital home", "system", "world", "owner", OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                40, List.of(), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 1, true,
                List.of(new Population(race.id(), Map.of(25, 1000L))));
        var hub = new CommercialHub("orbital", "station", 0, 1e6, 2000, 10, state.commercialHubs().getFirst().activeOrders());
        state = state.toBuilder().orbitalStations(List.of(station)).commercialHubs(List.of(state.commercialHubs().getFirst(), hub)).build();
        var forecast = new MarketDemandProcessor().refresh(state, List.of(race));
        assertEquals(50, forecast.stream().filter(h -> h.id().equals("orbital")).findFirst().orElseThrow().activeOrders().get("nitrogen_gas").demandKg(), 1e-8);
        assertEquals(0, forecast.stream().filter(h -> h.id().equals("hub")).findFirst().orElseThrow().activeOrders().get("nitrogen_gas").demandKg(), 1e-8);
    }

    private GameState world(Race race, String atmosphere) {
        var planet = new Planet("world", "World", "", 1, 4.9, 0, 0, 1, "terrestrial", atmosphere, false, 0,
                List.of(), List.of(), List.of(new Population(race.id(), Map.of(25, 1000L))));
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1, 1, "yellow", List.of(planet), List.of());
        var owner = new Empire("owner", "Owner", race.id(), "Individualist", 100000, 0, List.of("system"), List.of(), Map.of(), List.of(), List.of());
        var orders = Map.of("nitrogen_gas", new MarketOrder("nitrogen_gas", 1000, 0, 1, 0),
                "methane_ice", new MarketOrder("methane_ice", 1000, 0, 1, 0));
        var account = new HouseholdAccount("world", "system", "owner", race.id(), "laborer", 1000, 10000, 0, 0, 0, 0,
                Map.of(), 0, 1, 0, 0, HouseholdWellbeing.healthy(), HouseholdEmployment.none());
        return GameState.builder().solarSystems(List.of(system)).empires(List.of(owner)).householdAccounts(List.of(account))
                .commercialHubs(List.of(new CommercialHub("hub", "world", 0, 1e6, 2000, 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 0))).build();
    }
}
