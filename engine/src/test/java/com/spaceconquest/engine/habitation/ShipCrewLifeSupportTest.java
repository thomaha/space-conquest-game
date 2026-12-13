package com.spaceconquest.engine.habitation;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.PopulationProcessor;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.IndependentFleetProjection;
import com.spaceconquest.engine.ship.IndependentShip;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipPowerState;
import com.spaceconquest.engine.ship.ShipRole;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShipCrewLifeSupportTest {
    @Test
    void independentShipCrewConsumeTheirPhysicalSuppliesEachDay() throws Exception {
        Race human = DataModelLoader.loadRaces().stream().filter(race -> race.id().equals("human"))
                .findFirst().orElseThrow();
        String designId = "independent_crewed_capsule_design";
        ShipDesign design = new ShipDesign(designId, "Independent capsule", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of("mod_crewed_command_capsule"), "steel", 0,
                3_000, 10_000, 0, 0, 1, 0, 0, true, false);
        Map<String, Double> cargo = provisions(human, 2);
        ShipInstance ship = new ShipInstance("independent-capsule", designId, "owner", 100, 0, 0,
                cargo, 2, human.id(), ShipInstance.MODE_CONSCIOUS, null, null);
        IndependentShip independent = new IndependentShip(ship, "sol", 0, 0,
                FleetLocation.at(FleetLocation.Site.surface("earth")), null);
        var manifest = new PassengerManifest(ship.id(), "earth", "mars", human.id(), Map.of(25, 2L));
        GameState opening = GameState.builder().solarSystems(List.of(system(planet())))
                .shipDesigns(List.of(design)).independentShips(List.of(independent))
                .passengerManifests(List.of(manifest)).build();

        GameState advanced = PassengerTransitProcessor.advanceDayWithLifeSupportRecoveryIncludingIndependentShips(
                opening, List.of(human));
        ShipInstance supplied = advanced.independentShips().getFirst().ship();
        assertTrue(advanced.fleets().isEmpty());
        assertEquals(2, supplied.passengerCount());
        assertTrue(supplied.storedCargoKg().get("purified_water") < cargo.get("purified_water"));
        assertTrue(supplied.storedCargoKg().getOrDefault("methane_gas", 0.0) > 0);
        assertEquals(1, advanced.passengerManifests().size());
    }

    @Test
    void journeySupplyForecastIncludesCabinAtmosphereLeakage() throws Exception {
        Race human = DataModelLoader.loadRaces().stream().filter(race -> race.id().equals("human"))
                .findFirst().orElseThrow();
        ShipDesign design = new ShipDesign("leak_test_design", "Crewed capsule", "owner",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_crewed_command_capsule"), "steel", 0,
                3_000, 10_000, 0, 0, 1, 0, 0, true, false);
        var targetAtmosphere = com.spaceconquest.engine.ship.CabinAtmospherePolicy
                .targetGasKg(design, human, 2);
        var leakage = com.spaceconquest.engine.ship.CabinAtmospherePolicy
                .dailyLeakageKg(design, human, 2);
        assertTrue(leakage.values().stream().mapToDouble(Double::doubleValue).sum() > 0);
        Map<String, Double> cargo = new HashMap<>(com.spaceconquest.engine.economy.HouseholdProvisionPolicy
                .dailyRequirements(2, human, true));
        com.spaceconquest.engine.RespirationPolicy.load().forRace(human).requiredKg(2)
                .forEach((material, amount) -> cargo.merge(material, amount, Double::sum));
        ShipInstance ship = new ShipInstance("leak_test_ship", design.id(), "owner", 100, 0, 0,
                cargo, 2, human.id(), ShipInstance.MODE_CONSCIOUS, null, null)
                .withSupplyState(com.spaceconquest.engine.ship.ShipSupplyState.empty()
                        .withCabinAtmosphere(new com.spaceconquest.engine.ship.CabinAtmosphereState(targetAtmosphere)));
        Fleet fleet = new Fleet("leak_test_fleet", "Crewed capsule", "owner", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(ship));
        var manifest = new PassengerManifest(ship.id(), "earth", "mars", human.id(), Map.of(25, 2L));
        GameState state = GameState.builder().shipDesigns(List.of(design)).fleets(List.of(fleet))
                .passengerManifests(List.of(manifest)).build();

        assertFalse(PassengerTransitProcessor.canSustainJourney(state, fleet, List.of(human), 1));
    }

    @Test
    void crewAreTakenFromPopulationStayAboardAndUseApolloCapsuleRecovery() throws Exception {
        Race human = DataModelLoader.loadRaces().stream().filter(race -> race.id().equals("human"))
                .findFirst().orElseThrow();
        Planet earth = planet();
        SolarSystem sol = system(earth);
        String designId = "crewed_capsule_design";
        ShipDesign design = new ShipDesign(designId, "Crewed capsule", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of("mod_crewed_command_capsule"), "steel", 0,
                3_000, 10_000, 0, 0, 1, 0, 0, true, false);
        Map<String, Double> cargo = provisions(human, 2);
        ShipInstance ship = new ShipInstance("capsule", designId, "owner", 100, 0, 0,
                cargo, 0, "", ShipInstance.MODE_CONSCIOUS, null, null);
        Fleet fleet = new Fleet("fleet", "Crewed capsule", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship)).withLocation(FleetLocation.at(FleetLocation.Site.surface("earth")));
        GameState opening = GameState.builder().solarSystems(List.of(sol)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).build();

        assertTrue(PassengerTransitProcessor.canAssignCrew(opening, "fleet", "capsule", human.id(), 2));
        GameState crewed = PassengerTransitProcessor.assignCrew(opening, "fleet", "capsule", human.id(), 2);
        assertEquals(2, population(crewed, "earth").totalCount());
        assertTrue(crewed.passengerManifests().getFirst().permanentCrew());
        assertEquals(5.0, crewed.fleets().getFirst().ships().getFirst().cabinAtmosphereMassKg(), 1e-9);
        ShipInstance crewedShip = crewed.fleets().getFirst().ships().getFirst();
        double availableWater = crewedShip.storedCargoKg().get("purified_water");
        var gasOutlook = com.spaceconquest.engine.ship.CabinAtmospherePolicy
                .resupplyStatus(design, crewedShip, human);
        var oxygenReserve = gasOutlook.stream().filter(item -> item.materialId().equals("oxygen_gas"))
                .findFirst().orElseThrow();
        double oxygenUse = com.spaceconquest.engine.RespirationPolicy.load().forRace(human)
                .requiredKg(crewedShip.passengerCount()).get("oxygen_gas")
                + com.spaceconquest.engine.ship.CabinAtmospherePolicy.dailyLeakageKg(
                design, human, crewedShip.passengerCount()).get("oxygen_gas");
        assertEquals(oxygenUse, oxygenReserve.dailyUseKg(), 1e-9);
        assertTrue(oxygenReserve.daysUntilMinimum() > 0);

        GameState oneDayLater = PassengerTransitProcessor.advanceDayWithLifeSupportRecovery(crewed, List.of(human));
        ShipInstance supplied = oneDayLater.fleets().getFirst().ships().getFirst();
        assertEquals(2, supplied.passengerCount());
        assertTrue(supplied.storedCargoKg().getOrDefault("methane_gas", 0.0) > 0);
        assertTrue(supplied.storedCargoKg().getOrDefault("household_wastewater_residue", 0.0) > 0);
        assertEquals(5.0, supplied.cabinAtmosphereMassKg(), 1e-6);
        assertTrue(oneDayLater.passengerManifests().getFirst().permanentCrew());

        GameState powerStarved = withEssentialPowerShortfall(crewed);
        GameState outageDay = PassengerTransitProcessor.advanceDayWithLifeSupportRecovery(powerStarved, List.of(human));
        ShipInstance outageShip = outageDay.fleets().getFirst().ships().getFirst();
        assertFalse(outageShip.storedCargoKg().containsKey("methane_gas"));
        assertTrue(outageShip.storedCargoKg().get("purified_water") < cargo.get("purified_water"));

        var waterShipment = new com.spaceconquest.engine.logistics.TradeRoute("water-route", "Water cargo", "owner",
                "earth", "mars", "purified_water", 1, 0, 1000, List.of("capsule"), 0, true)
                .withLoadedCargo(availableWater, availableWater);
        GameState carryingFreight = crewed.withTradeRoutes(List.of(waterShipment));
        assertFalse(PassengerTransitProcessor.canSustainJourney(carryingFreight,
                carryingFreight.fleets().getFirst(), List.of(human), 1));
        GameState freightProtectedDay = PassengerTransitProcessor.advanceDayWithLifeSupportRecovery(
                carryingFreight, List.of(human));
        assertEquals(availableWater, freightProtectedDay.fleets().getFirst().ships().getFirst()
                .storedCargoKg().get("purified_water"), 1e-9);

        GameState disembarked = PassengerTransitProcessor.disembarkCrew(oneDayLater, "fleet", "capsule");
        assertEquals(4, population(disembarked, "earth").totalCount());
        assertEquals(0, disembarked.fleets().getFirst().ships().getFirst().passengerCount());
        assertFalse(disembarked.passengerManifests().stream().anyMatch(PassengerManifest::permanentCrew));
    }

    @Test
    void committedAtmosphereFreightCannotBeUsedToBoardCrew() throws Exception {
        Race human = DataModelLoader.loadRaces().stream().filter(race -> race.id().equals("human"))
                .findFirst().orElseThrow();
        ShipDesign design = new ShipDesign("crewed_capsule_design", "Crewed capsule", "owner",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_crewed_command_capsule"), "steel", 0,
                3_000, 10_000, 0, 0, 1, 0, 0, true, false);
        Map<String, Double> cargo = provisions(human, 2);
        ShipInstance ship = new ShipInstance("capsule", design.id(), "owner", 100, 0, 0,
                cargo, 0, "", ShipInstance.MODE_CONSCIOUS, null, null);
        Fleet fleet = new Fleet("fleet", "Crewed capsule", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship)).withLocation(FleetLocation.at(FleetLocation.Site.surface("earth")));
        GameState opening = GameState.builder().solarSystems(List.of(system(planet())))
                .shipDesigns(List.of(design)).fleets(List.of(fleet)).build();
        String gas = com.spaceconquest.engine.ship.CabinAtmospherePolicy.targetGasKg(design, human, 2)
                .keySet().iterator().next();
        double committedKg = cargo.get(gas);
        var route = new com.spaceconquest.engine.logistics.TradeRoute("gas-route", "Committed gas", "owner",
                "earth", "mars", gas, 1, 0, 1_000, List.of(ship.id()), 0, true)
                .withLoadedCargo(committedKg, committedKg);
        GameState carryingFreight = opening.withTradeRoutes(List.of(route));

        assertFalse(PassengerTransitProcessor.canAssignCrew(carryingFreight, fleet.id(), ship.id(), human.id(), 2));
    }

    private GameState withEssentialPowerShortfall(GameState state) {
        var power = new ShipPowerState(Map.of(), "rp1", "uranium", 0, true, 1, 1,
                0, 0, 0, 10_000, 0, com.spaceconquest.engine.ship.CargoPreservationState.empty(), null, java.util.Set.of());
        var fleets = state.fleets().stream().map(fleet -> fleet.withShips(fleet.ships().stream()
                .map(ship -> ship.withPowerState(power)).toList())).toList();
        return state.toBuilder().fleets(fleets).build();
    }

    private Map<String, Double> provisions(Race race, int people) {
        var needs = new PopulationProcessor().calculateDailyMarketRequirements(people, race, "none");
        Map<String, Double> cargo = new HashMap<>();
        needs.forEach((material, kg) -> cargo.put(material, kg * 2));
        cargo.merge("purified_water", 100.0, Double::sum);
        cargo.merge("oxygen_gas", 100.0, Double::sum);
        return cargo;
    }

    private Planet planet() {
        return new Planet("earth", "Earth", "", 1, 4.9, 0, 0, 1,
                "terrestrial", "breathable", false, 0, List.of(), List.of(),
                List.of(new Population("human", Map.of(30, 4L))));
    }

    private SolarSystem system(Planet planet) {
        return new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1,
                "yellow", List.of(planet), List.of());
    }

    private Population population(GameState state, String bodyId) {
        return state.solarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.id().equals(bodyId)).flatMap(planet -> planet.populations().stream())
                .filter(group -> group.raceId().equals("human")).findFirst().orElseThrow();
    }
}
