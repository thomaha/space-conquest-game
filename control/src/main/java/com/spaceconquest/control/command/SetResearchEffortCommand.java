package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.technology.ResearchWorkforce;

/** Saves an ongoing share of the funded scientific workforce at the simulation tick. */
public record SetResearchEffortCommand(String empireId, String targetTechOrAppId,
                                      boolean isApplication, int percent) implements GameCommand {
    private GameState normalized(GameState state) {
        var empire = state.empires().stream().filter(e -> e.id().equals(empireId)).findFirst().orElse(null);
        if (empire == null) return state;
        long capacity = ResearchWorkforce.capacity(state, empire);
        return state.withResearchProjects(state.researchProjects().stream().map(p ->
                p.ownerType() == com.spaceconquest.engine.technology.ResearchOwnerType.EMPIRE && p.empireId().equals(empireId)
                        ? p.withEffort(p.effortPercent(), p.requestedScientists(capacity)) : p).toList());
    }
    private StartResearchCommand assignment(GameState state) {
        var empire = state.empires().stream().filter(e -> e.id().equals(empireId)).findFirst().orElseThrow();
        int count = (int) Math.min(Integer.MAX_VALUE, Math.floor(ResearchWorkforce.capacity(state, empire) * percent / 100.0));
        return new StartResearchCommand(empireId, targetTechOrAppId, isApplication, count);
    }
    @Override public boolean validate(GameState state) {
        if (state == null || empireId == null || targetTechOrAppId == null || percent < 0 || percent > 100) return false;
        var empire = state.empires().stream().filter(e -> e.id().equals(empireId)).findFirst().orElse(null);
        if (empire == null) return false;
        long capacity = ResearchWorkforce.capacity(state, empire);
        double reserved = state.researchProjects().stream().filter(p -> p.ownerType() == com.spaceconquest.engine.technology.ResearchOwnerType.EMPIRE
                && p.empireId().equals(empireId)
                && !p.targetTechOrAppId().equals(targetTechOrAppId)).mapToDouble(p -> p.effortPercent() != null
                ? p.effortPercent() : capacity > 0 ? 100.0 * p.assignedScientists() / capacity : p.assignedScientists() > 0 ? 100 : 0).sum();
        var current = normalized(state);
        return (percent == 0 || reserved + percent <= 100.000001) && assignment(current).validate(current);
    }
    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var current = normalized(state);
        var updated = assignment(current).apply(current);
        return updated.withResearchProjects(updated.researchProjects().stream().map(p ->
                p.ownerType() == com.spaceconquest.engine.technology.ResearchOwnerType.EMPIRE
                        && p.empireId().equals(empireId) && p.targetTechOrAppId().equals(targetTechOrAppId)
                        && p.isApplication() == isApplication ? p.withEffort(percent, p.assignedScientists()) : p).toList());
    }
}
