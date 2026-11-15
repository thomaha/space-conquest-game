package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.governance.EmpirePolicyCatalog;
import com.spaceconquest.engine.governance.EmpirePolicySetting;
import java.util.ArrayList;

/** Changes one empire policy after validating its data-defined option. */
public record SetEmpirePolicyCommand(String empireId, String policyId, String optionId) implements GameCommand {
    @Override public boolean validate(GameState state) {
        return state != null && empireId != null && state.empires().stream().anyMatch(empire -> empireId.equals(empire.id()))
                && EmpirePolicyCatalog.isValid(policyId, optionId);
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var settings = new ArrayList<>(state.empirePolicySettings());
        settings.removeIf(setting -> setting.empireId().equals(empireId) && setting.policyId().equals(policyId));
        settings.add(new EmpirePolicySetting(empireId, policyId, optionId));
        return state.withEmpirePolicySettings(settings);
    }
}
