package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;

import java.util.ArrayList;

/** Sets the empire's tax rate on realized business profit. */
public record SetEmpireCorporateTaxRateCommand(String empireId, double taxRate) implements GameCommand {
    @Override
    public boolean validate(GameState state) {
        return state != null && empireId != null && Double.isFinite(taxRate) && taxRate >= 0 && taxRate <= 0.50
                && state.empires().stream().anyMatch(empire -> empireId.equals(empire.id()));
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var empires = new ArrayList<>(state.empires());
        for (int index = 0; index < empires.size(); index++) {
            var empire = empires.get(index);
            if (empireId.equals(empire.id())) empires.set(index, empire.withCorporateTaxRate(taxRate));
        }
        return state.withEmpires(empires);
    }
}
