package com.spaceconquest.engine.industry;

import java.util.Map;

/** Persistent reusable assets and the latest tick's local construction capacity receipt. */
public record ConstructionTeam(String id, String owner, String body, String ownership, String profession, int workers,
                               Map<String, Double> equipmentKg, long lastWorkedTurn, int paidWorkers,
                               double allocatedWork, String blocker) {
    public ConstructionTeam {
        equipmentKg = Map.copyOf(equipmentKg);
        if (id == null || owner == null || body == null || ownership == null || profession == null || workers <= 0
                || lastWorkedTurn < -1 || paidWorkers < 0 || !Double.isFinite(allocatedWork) || allocatedWork < 0 || blocker == null
                || equipmentKg.values().stream().anyMatch(kg -> !Double.isFinite(kg) || kg <= 0))
            throw new IllegalArgumentException("Invalid construction team");
    }
}
