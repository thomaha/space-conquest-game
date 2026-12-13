package com.spaceconquest.control.command;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import java.util.HashMap;

/** Parent-empire authorization for a subsidiary to build military-designated ships. */
public record SetCorporateMilitaryShipbuildingLicenseCommand(
        String parentEmpireId,
        String corporationId,
        boolean licensed
) implements GameCommand {
    @Override
    public boolean validate(GameState state) {
        if (state == null || parentEmpireId == null || corporationId == null) return false;
        boolean parentExists = state.empires().stream().map(Empire::id).anyMatch(parentEmpireId::equals);
        return parentExists && state.corporations().stream().anyMatch(corporation ->
                corporationId.equals(corporation.id()) && parentEmpireId.equals(corporation.empireId()));
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var licenses = new HashMap<>(state.corporateMilitaryShipbuildingLicenses());
        if (licensed) licenses.put(corporationId, parentEmpireId);
        else licenses.remove(corporationId);
        return state.toBuilder().corporateMilitaryShipbuildingLicenses(licenses).build();
    }
}
