package com.spaceconquest.engine.combat;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Race;

import java.util.List;
import java.util.function.Supplier;

/** Selects daily resolution or one round per minute for campaign encounters. */
public final class CombatEncounterSchedule {
    private final FleetEncounterResolver dailyResolver;
    private final FleetEncounterResolver minuteResolver;
    private boolean minuteMode;

    public CombatEncounterSchedule(TacticalCombatProcessor processor, Supplier<List<Race>> races) {
        dailyResolver = new TacticalFleetEncounterResolver(processor, races);
        minuteResolver = new TacticalFleetEncounterResolver(processor, races, 1);
    }

    public void setMinuteMode(boolean enabled) {
        minuteMode = enabled;
    }

    public boolean minuteMode() {
        return minuteMode;
    }

    public boolean stationCombatActive(String stationId) {
        FleetEncounterResolver resolver = minuteMode ? minuteResolver : dailyResolver;
        return resolver instanceof TacticalFleetEncounterResolver tactical
                && tactical.stationCombatActive(stationId);
    }

    public GameState resolveDaily(GameState state) {
        return minuteMode ? state : dailyResolver.resolveEncounters(state);
    }

    public GameState resolveMinute(GameState state) {
        return minuteMode ? minuteResolver.resolveEncounters(state) : state;
    }
}
