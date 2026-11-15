package com.spaceconquest.control.command;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SetEmpirePolicyCommandTest {
    @Test void validatesDataDefinedOptionsAndPersistsTheSelectedEmpirePolicy() {
        var empire = new Empire("owner", "Owner", "human", "Individualist", 100, 0,
                List.of(), List.of(), Map.of(), List.of(), List.of());
        var state = GameState.builder().empires(List.of(empire)).build();
        assertFalse(com.spaceconquest.engine.governance.EmpirePolicyCatalog.selectedEffect(
                state, "owner", "state_industry_operation", "require_funded_profitability"));
        var invalid = new SetEmpirePolicyCommand("owner", "state_industry_operation", "unknown");
        assertFalse(invalid.validate(state));

        var command = new SetEmpirePolicyCommand("owner", "state_industry_operation", "profitability_first");
        assertTrue(command.validate(state));
        var updated = command.apply(state);
        assertEquals("profitability_first", updated.empirePolicySettings().getFirst().optionId());
        assertTrue(com.spaceconquest.engine.governance.EmpirePolicyCatalog.selectedEffect(
                updated, "owner", "state_industry_operation", "require_funded_profitability"));
        var switched = new SetEmpirePolicyCommand("owner", "state_industry_operation", "follow_orders").apply(updated);
        assertEquals(1, switched.empirePolicySettings().size());
        assertEquals("follow_orders", switched.empirePolicySettings().getFirst().optionId());
    }
}
