package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.HouseholdEmployment;
import com.spaceconquest.engine.economy.HouseholdWellbeing;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CorporateResearchWorkforceTest {
    @Test
    void countsResidentScientistsOnlyInTheCorporationsSovereignTerritory() {
        var corporation = corporation("independent", List.of("owned", "invalid"));
        var state = GameState.builder()
                .solarSystems(List.of(system("owned"), system("foreign")))
                .corporations(List.of(corporation))
                .householdAccounts(List.of(
                        household("owned", "scientist", 120, 80),
                        household("owned", "miner", 500, 400),
                        household("foreign", "scientist", 300, 200)))
                .build();

        assertEquals(80, ResearchWorkforce.capacity(state, corporation));
        var workforce = ResearchWorkforce.available(state, corporation);
        assertEquals(1, workforce.size());
        assertEquals("human", workforce.getFirst().raceId());
        assertEquals(80, workforce.getFirst().count());
    }

    @Test
    void subsidiariesContinueToUseParentEmpireWorkforcePath() {
        var subsidiary = corporation("subsidiary", List.of("owned"), "parent");
        var state = GameState.builder().solarSystems(List.of(system("owned")))
                .corporations(List.of(subsidiary))
                .householdAccounts(List.of(household("owned", "scientist", 100, 70))).build();

        assertTrue(ResearchWorkforce.available(state, subsidiary).isEmpty());
    }

    @Test
    void populationCohortsSupplyScientistsWhenAnIndependentTerritoryHasNoHouseholdPayroll() {
        var corporation = corporation("independent", List.of("owned"));
        var planet = new Planet("body-owned", "Home", "", 5.9e24, 1, 0, 0, 12_700,
                "terrestrial", "nitrogen_oxygen", true, 1, List.of(), List.of(),
                List.of(new Population("human", Map.of(30, 100_000L))));
        var system = new SolarSystem("owned", "Owned", "", 0, 0, 0, 1.989e30,
                1_392_700, "yellow", List.of(planet), List.of());
        var state = GameState.builder().solarSystems(List.of(system)).corporations(List.of(corporation)).build();

        assertEquals(3_000, ResearchWorkforce.capacity(state, corporation));
    }

    private static Corporation corporation(String id, List<String> systems) {
        return corporation(id, systems, null);
    }

    private static Corporation corporation(String id, List<String> systems, String parentId) {
        return new Corporation(id, id, parentId, "home", "INDUSTRY", 1_000_000,
                List.of(), List.of(), List.of(), systems);
    }

    private static HouseholdAccount household(String systemId, String profession, long count, long workingAge) {
        return new HouseholdAccount("body-" + systemId, systemId, "previous-owner", "human", profession,
                count, 0, 100, 0, 0, 0, Map.of(), 1.0, 1.0, 0, 0,
                HouseholdWellbeing.healthy(), new HouseholdEmployment(workingAge, 0, 0, 0));
    }

    private static SolarSystem system(String id) {
        return new SolarSystem(id, id, "", 0, 0, 0, 1.989e30, 1_392_700, "yellow", List.of(), List.of());
    }
}
