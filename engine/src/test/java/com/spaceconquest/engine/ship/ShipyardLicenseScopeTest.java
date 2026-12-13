package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.governance.DiplomaticParticipant;
import com.spaceconquest.engine.governance.DiplomaticPact;
import com.spaceconquest.engine.governance.DiplomaticProposal;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShipyardLicenseScopeTest {
    @Test
    void affiliatedCorporationsNeedParentMilitaryShipbuildingLicense() throws Exception {
        var parent = empire("parent", List.of("home"));
        var foreign = empire("foreign-owner", List.of("foreign"));
        var subsidiary = new Corporation("subsidiary", "Subsidiary", parent.id(), "home", "INDUSTRY", 1e6,
                List.of(), List.of(), List.of());
        var home = new SolarSystem("home", "Home", "", 0, 0, 0, 1.989e30, 1_392_700,
                "yellow", List.of(), List.of());
        var abroad = new SolarSystem("foreign", "Foreign", "", 0, 0, 0, 1.989e30, 1_392_700,
                "yellow", List.of(), List.of());
        var state = GameState.builder().solarSystems(List.of(home, abroad))
                .empires(List.of(parent, foreign)).corporations(List.of(subsidiary)).build();
        var civilian = com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType.CIVILIAN;
        var military = com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType.MILITARY;

        assertTrue(ShipyardAccess.permitted(state, subsidiary.id(), subsidiary.id(), "home", civilian));
        assertFalse(ShipyardAccess.permitted(state, subsidiary.id(), subsidiary.id(), "home", military));

        var licensed = state.toBuilder().corporateMilitaryShipbuildingLicenses(Map.of(subsidiary.id(), parent.id())).build();
        assertTrue(ShipyardAccess.permitted(licensed, subsidiary.id(), subsidiary.id(), "home", military));
        assertFalse(com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy
                .canConstruct(licensed, subsidiary.id(), "foreign", military),
                "The parent shipbuilding license must not grant territorial construction access.");

        var save = com.spaceconquest.engine.SaveGame.fromGameState(licensed, "now", 1, "now");
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var serialized = mapper.writeValueAsBytes(save);
        var loadedSave = mapper.readValue(serialized, com.spaceconquest.engine.SaveGame.class);
        var loaded = loadedSave.toGameState(licensed.turn(), licensed.status());
        assertEquals(parent.id(), loaded.corporateMilitaryShipbuildingLicenses().get(subsidiary.id()));
    }

    @Test
    void independentCorporationCanBuildMilitaryShipsWithoutParentLicense() {
        var independent = new Corporation("independent", "Independent", null, "home", "INDUSTRY", 1e6,
                List.of(), List.of(), List.of());
        var system = new SolarSystem("home", "Home", "", 0, 0, 0, 1.989e30, 1_392_700,
                "yellow", List.of(), List.of());
        var state = GameState.builder().solarSystems(List.of(system)).corporations(List.of(independent)).build();

        assertTrue(ShipyardAccess.permitted(state, independent.id(), independent.id(), "home",
                com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType.CIVILIAN));
        assertTrue(ShipyardAccess.permitted(state, independent.id(), independent.id(), "home",
                com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType.MILITARY));
    }

    @Test
    void militaryDesignationSurvivesBlueprintSpecificationConversion() {
        var military = new ShipDesign("military", "Military vessel", "owner", "general",
                "steel", List.of(), "steel", 0, 1_000, 0, 0, 0, 100, 0, 0,
                true, false, null, null, null, Map.of(), null, null,
                ShipMissionProfile.GENERAL_PURPOSE, null, null, ShipDesignDesignation.MILITARY);

        var specification = ShipDesignSpecification.from(military);
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var loaded = readDesign(mapper, military);

        assertTrue(specification.designation() == ShipDesignDesignation.MILITARY);
        assertTrue(loaded.designation() == ShipDesignDesignation.MILITARY);
        assertTrue(military.constructionType()
                == com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType.MILITARY);
    }

    private static ShipDesign readDesign(com.fasterxml.jackson.databind.ObjectMapper mapper, ShipDesign design) {
        try {
            return mapper.readValue(mapper.writeValueAsBytes(design), ShipDesign.class);
        } catch (java.io.IOException failure) {
            throw new AssertionError(failure);
        }
    }

    @Test
    void orderRetainsItsChosenDesignationAsProgressIsSaved() throws Exception {
        var order = new ShipConstructionOrder("order", "owner", "design", "system", "yard",
                0, 100, Map.of(), Map.of(), null, null, null, null, null, null, Map.of(),
                com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType.MILITARY);

        var advanced = order.withProgress(25, Map.of(), Map.of(), null, null);

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var loaded = mapper.readValue(mapper.writeValueAsBytes(advanced), ShipConstructionOrder.class);

        assertTrue(loaded.constructionType()
                == com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType.MILITARY);
    }

    @Test
    void blueprintDesignationControlsLicenseScopeRegardlessOfDefensiveFit() {
        var builder = empire("builder", List.of("home"));
        var sovereign = empire("sovereign", List.of("foreign"));
        var builderParty = DiplomaticParticipant.empire(builder.id());
        var sovereignParty = DiplomaticParticipant.empire(sovereign.id());
        var system = new SolarSystem("foreign", "Foreign", "", 0, 0, 0, 1.989e30, 1_392_700,
                "yellow", List.of(), List.of());
        var armedCivilian = new ShipDesign("armed-civilian", "Armed civilian vessel", builder.id(),
                "civilian", "steel", List.of("mod_ship_guided_missile_launcher"), "steel", 0,
                1_000, 0, 0, 0, 100, 0, 0, true, false);
        var civilianPermit = acceptedPermit(builderParty, sovereignParty,
                DiplomaticPact.CIVILIAN_CONSTRUCTION_LICENSE);
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(builder, sovereign))
                .shipDesigns(List.of(armedCivilian))
                .diplomaticProposals(List.of(civilianPermit)).build();

        assertTrue(ShipyardAccess.permitted(state, builder.id(), builder.id(), "foreign",
                com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType.CIVILIAN));
        assertFalse(ShipyardAccess.permitted(state, builder.id(), builder.id(), "foreign",
                com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType.MILITARY));

        var militaryLicense = acceptedPermit(builderParty, sovereignParty,
                DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE);
        var militaryState = state.toBuilder().diplomaticProposals(List.of(militaryLicense)).build();
        assertTrue(ShipyardAccess.permitted(militaryState, builder.id(), builder.id(), "foreign",
                com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType.CIVILIAN));
        assertTrue(ShipyardAccess.permitted(militaryState, builder.id(), builder.id(), "foreign",
                com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType.MILITARY));
    }

    private static DiplomaticProposal acceptedPermit(DiplomaticParticipant sender,
            DiplomaticParticipant receiver, String pact) {
        return new DiplomaticProposal("permit", sender, receiver, pact, Long.MAX_VALUE,
                DiplomaticProposal.STATUS_ACCEPTED);
    }

    private static Empire empire(String id, List<String> systems) {
        return new Empire(id, id, "human", "Individualist", 1_000_000, 0, systems,
                List.of(), Map.of(), List.of(), List.of());
    }
}
