package com.spaceconquest.control;

import com.spaceconquest.control.command.StartCorporateResearchCommand;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import com.spaceconquest.engine.technology.ResearchEvent;
import com.spaceconquest.engine.technology.ResearchOwnerType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CorporateResearchCommandTest {
    @Test
    void independentCorporationCanStartResearchUsingResidentScientistsAndItsOwnFunds() {
        var state = state();
        var command = new StartCorporateResearchCommand("shared-id", "atmospheric_gas_capture", false, 5);

        assertTrue(command.validate(state));
        var updated = command.apply(state);

        assertEquals(ResearchOwnerType.CORPORATION, updated.researchProjects().getFirst().ownerType());
        assertEquals(ResearchEvent.Kind.STARTED, updated.researchHistory().getFirst().kind());
        assertEquals(ResearchOwnerType.CORPORATION, updated.researchHistory().getFirst().ownerType());
    }

    @Test
    void researchCannotUseAnEmpireReserveOrAnAffiliatedCorporationsScientists() {
        var state = state().toBuilder().corporations(List.of(new Corporation("shared-id", "Subsidiary", "parent",
                "home", "INDUSTRY", 1_000_000, List.of(), List.of(), List.of(), List.of("home-system"))))
                .build();
        var command = new StartCorporateResearchCommand("shared-id", "atmospheric_gas_capture", false, 5);

        assertFalse(command.validate(state));
    }

    private static GameState state() {
        var empire = new Empire("shared-id", "Empire", "human", "Individualist", 10_000_000,
                0, List.of(), List.of(), Map.of(), List.of(), List.of());
        var corporation = new Corporation("shared-id", "Independent", null, "home", "INDUSTRY",
                1_000, List.of(), List.of(), List.of(), List.of("home-system"));
        var planet = new Planet("home", "Home", "", 5.9e24, 1, 0, 0, 12_700,
                "terrestrial", "nitrogen_oxygen", true, 1, List.of(), List.of(),
                List.of(new Population("human", Map.of(30, 100_000L))));
        var system = new SolarSystem("home-system", "Home system", "", 0, 0, 0, 1.989e30,
                1_392_700, "yellow", List.of(planet), List.of());
        var knowledge = DevelopmentKnowledge.empty().learn("shared-id", "electricity", 1)
                .learn("shared-id", "industrial_production", 1);
        return GameState.builder().empires(List.of(empire)).corporations(List.of(corporation))
                .solarSystems(List.of(system)).developmentKnowledge(knowledge).build();
    }
}
