package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GalaxyGenerator;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.market.HubStockTarget;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RequestFactoryEquipmentStockCommandTest {
    @Test
    void requestsAProducedHigherGradeForFactoryEquipmentWhenItSatisfiesTheMinimum() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 1, GameStartScenario.PRE_SPACE_FLIGHT);
        var owner = state.empires().getFirst();
        var facility = state.industrialFacilities().stream().filter(item -> item.ownerEntityId().equals(owner.id())
                && item.applicationId().equals("machine_tool_manufacturing")).findFirst().orElseThrow();
        var recipe = IndustryRecipeCatalog.find(facility.applicationId());
        assertTrue(recipe.outputsKg().containsKey("metalworking_tools_l1"));
        var hub = state.commercialHubs().stream().filter(item -> item.entityId().equals(facility.planetId()))
                .findFirst().orElseThrow();
        var command = new RequestFactoryEquipmentStockCommand(owner.id(), facility.planetId(),
                "orbital_station_assembly", 1, 1, null);

        assertTrue(command.validate(state));
        var requested = command.apply(state).commercialHubs().stream()
                .filter(item -> item.id().equals(hub.id())).findFirst().orElseThrow();

        assertEquals(new HubStockTarget(500, 500), requested.stockTargets().get("metalworking_tools_l1"));
        assertFalse(requested.stockTargets().containsKey("metalworking_tools_l0"));
    }
}
