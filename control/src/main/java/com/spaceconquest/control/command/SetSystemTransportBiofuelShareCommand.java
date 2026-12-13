package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.SystemEconomy;
import com.spaceconquest.engine.economy.SystemEconomyPopulation;

/** Sets the system's target biofuel share of transport fuel use. */
public record SetSystemTransportBiofuelShareCommand(String empireId, String systemId,
                                                    double biofuelShare) implements GameCommand {
    @Override
    public boolean validate(GameState state) {
        if (state == null || empireId == null || systemId == null || !Double.isFinite(biofuelShare)
                || biofuelShare < 0 || biofuelShare > 1) return false;
        var empire = state.empires().stream().filter(candidate -> candidate.id().equals(empireId))
                .findFirst().orElse(null);
        return empire != null && !"Hive Mind".equalsIgnoreCase(empire.societyStructure())
                && empire.controlledSystemIds() != null && empire.controlledSystemIds().contains(systemId)
                && state.solarSystems().stream().anyMatch(system -> system.id().equals(systemId));
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var economies = new java.util.ArrayList<>(state.systemEconomies());
        SystemEconomy economy = economies.stream().filter(value -> value.systemId().equals(systemId))
                .findFirst().orElseGet(() -> SystemEconomy.createDefault(systemId, empireId,
                        SystemEconomyPopulation.count(state, systemId)));
        var updated = economy.withTransportBiofuelShare(biofuelShare).withCurrentBudget(state);
        economies.removeIf(value -> value.systemId().equals(systemId));
        economies.add(updated);
        return state.withSystemEconomies(economies);
    }
}
