package com.spaceconquest.control.command;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.SystemEconomy;
import com.spaceconquest.engine.economy.SystemEconomyPopulation;

import java.util.ArrayList;

/** Sets the share of a system's service requirement funded by households. */
public record SetSystemServiceFundingPolicyCommand(
        String empireId,
        String systemId,
        double householdServiceRequirementShare
) implements GameCommand {
    @Override
    public boolean validate(GameState state) {
        if (state == null || empireId == null || systemId == null
                || !Double.isFinite(householdServiceRequirementShare)
                || householdServiceRequirementShare < 0.0 || householdServiceRequirementShare > 1.0) {
            return false;
        }
        Empire empire = state.empires().stream().filter(value -> empireId.equals(value.id())).findFirst().orElse(null);
        return empire != null && empire.controlledSystemIds() != null
                && empire.controlledSystemIds().contains(systemId)
                && state.solarSystems().stream().anyMatch(system -> systemId.equals(system.id()));
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var economies = new ArrayList<>(state.systemEconomies());
        int index = -1;
        for (int i = 0; i < economies.size(); i++) {
            if (systemId.equals(economies.get(i).systemId())) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            economies.add(SystemEconomy.createDefault(systemId, empireId,
                            SystemEconomyPopulation.count(state, systemId))
                    .withHouseholdServiceRequirementShare(householdServiceRequirementShare));
        } else {
            economies.set(index, economies.get(index)
                    .withHouseholdServiceRequirementShare(householdServiceRequirementShare));
        }
        return state.withSystemEconomies(economies);
    }
}
