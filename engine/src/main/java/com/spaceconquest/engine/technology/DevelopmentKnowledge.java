package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.*;
import java.io.*;
import java.util.*;

/** Immutable researched generations. A discovered legacy catalog ID supplies level one only. */
public record DevelopmentKnowledge(Map<String, Map<String, Integer>> levelsByEmpire) {
    public DevelopmentKnowledge {
        var copy = new HashMap<String, Map<String, Integer>>();
        if (levelsByEmpire != null) levelsByEmpire.forEach((owner, levels) -> {
            if (levels.values().stream().anyMatch(n -> n < 1)) throw new IllegalArgumentException("Invalid known generation");
            copy.put(owner, Map.copyOf(levels));
        });
        levelsByEmpire = Map.copyOf(copy);
    }
    public static DevelopmentKnowledge empty() { return new DevelopmentKnowledge(Map.of()); }
    public int level(GameState state, String owner, String id) {
        String empireId = state.corporations().stream().filter(c -> c.id().equals(owner)).map(Corporation::empireId).findFirst().orElse(owner);
        int explicit = levelsByEmpire.getOrDefault(empireId, Map.of()).getOrDefault(id, 0);
        boolean discovered = state.empires().stream().anyMatch(e -> e.id().equals(empireId) && e.unlockedTechIds().contains(id));
        return Math.max(explicit, discovered ? 1 : 0);
    }
    public boolean meets(GameState state, String owner, Map<String, Integer> requirements) {
        return requirements.entrySet().stream().allMatch(e -> level(state, owner, e.getKey()) >= e.getValue());
    }
    public DevelopmentKnowledge learn(String empire, String target, int level) {
        var all = new HashMap<>(levelsByEmpire);
        var known = new HashMap<>(all.getOrDefault(empire, Map.of()));
        known.merge(target, level, Math::max); all.put(empire, Map.copyOf(known));
        return new DevelopmentKnowledge(all);
    }
    public static DevelopmentDefinition definition(String target) {
        try {
            for (var technology : DataModelLoader.loadTechnologies()) {
                if (technology.id().equals(target)) return technology.development();
                for (var app : technology.applications()) if (app.id().equals(target)) return app.development();
            }
            return null;
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
}
