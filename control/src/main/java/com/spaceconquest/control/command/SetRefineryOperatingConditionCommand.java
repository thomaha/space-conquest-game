package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.*;
import java.util.ArrayList;

/** Sets a data-defined refinery operating condition; production remains automatic. */
public record SetRefineryOperatingConditionCommand(String empireId, String facilityId,
                                                   String parameter, double value) implements GameCommand {
    @Override public boolean validate(GameState state) {
        if (state == null || empireId == null || facilityId == null || parameter == null
                || parameter.isBlank() || !Double.isFinite(value)) return false;
        var facility = state.industrialFacilities().stream().filter(f -> f.id().equals(facilityId)).findFirst().orElse(null);
        if (facility == null || facility.tier() <= 0 || facility.isUndergoingExpansion()) return false;
        String owner = state.corporations().stream().filter(c -> c.id().equals(facility.ownerEntityId()))
                .map(com.spaceconquest.engine.Corporation::empireId).findFirst().orElse(facility.ownerEntityId());
        if (!empireId.equals(owner) || !ProductionWork.supports(facility, facility.applicationId())) return false;
        var recipe = DevelopedFactory.recipe(facility);
        var empire = state.empires().stream().filter(e -> e.id().equals(owner)).findFirst().orElse(null);
        if (recipe == null || recipe.refineryProcess() == null
                || !IndustryRecipeCatalog.isUnlocked(recipe, empire)) return false;
        return recipe.refineryProcess().profile(state, facility.ownerEntityId()).operatingYieldResponses().values().stream()
                .filter(response -> response.parameter().equals(parameter))
                .anyMatch(response -> value >= response.yieldCurve().getFirst().signal()
                        && value <= response.yieldCurve().getLast().signal());
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var accounts = new ArrayList<>(state.industryAccounts());
        var account = accounts.stream().filter(a -> a.facilityId().equals(facilityId))
                .findFirst().orElse(IndustryAccount.empty(facilityId));
        accounts.removeIf(a -> a.facilityId().equals(facilityId));
        var refinery = account.refineryState().withOperatingCondition(parameter, value);
        accounts.add(account.withRefineryState(refinery));
        return state.toBuilder().industryAccounts(accounts).build();
    }
}
