package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.*;
import com.fasterxml.jackson.annotation.JsonAlias;
import java.io.*;
import java.util.*;

/** Immutable researched generations. A discovered legacy catalog ID supplies level one only. */
public record DevelopmentKnowledge(@JsonAlias("levelsByEmpire") Map<String, Map<String, Integer>> levelsByOwner) {
    private static final Map<String, DevelopmentDefinition> DEFINITIONS = loadDefinitions();

    public DevelopmentKnowledge {
        var copy = new HashMap<String, Map<String, Integer>>();
        if (levelsByOwner != null) levelsByOwner.forEach((owner, levels) -> {
            if (levels.values().stream().anyMatch(n -> n < 1)) throw new IllegalArgumentException("Invalid known generation");
            copy.put(owner, Map.copyOf(levels));
        });
        levelsByOwner = Map.copyOf(copy);
    }
    public static DevelopmentKnowledge empty() { return new DevelopmentKnowledge(Map.of()); }
    public int level(GameState state, String owner, String id) {
        if (state == null || owner == null || id == null) return 0;
        Corporation corporation = state.corporations().stream()
                .filter(value -> owner.equals(value.id())).findFirst().orElse(null);
        if (corporation != null && corporation.isIndependentNation())
            return levelsByOwner.getOrDefault(owner, Map.of()).getOrDefault(id, 0);
        String empireId = corporation == null ? owner : corporation.empireId();
        if (empireId == null || empireId.isBlank()) return 0;
        int explicit = levelsByOwner.getOrDefault(empireId, Map.of()).getOrDefault(id, 0);
        boolean discovered = state.empires().stream().anyMatch(e -> e.id().equals(empireId) && e.unlockedTechIds().contains(id));
        return Math.max(explicit, discovered ? 1 : 0);
    }
    public boolean meets(GameState state, String owner, Map<String, Integer> requirements) {
        return requirements.entrySet().stream().allMatch(e -> level(state, owner, e.getKey()) >= e.getValue());
    }
    /** All known identifiers usable for legacy catalog checks, resolved from the same owner scope as level(). */
    public Set<String> knownIds(GameState state, String owner) {
        if (state == null || owner == null) return Set.of();
        Corporation corporation = state.corporations().stream()
                .filter(value -> owner.equals(value.id())).findFirst().orElse(null);
        if (corporation != null && corporation.isIndependentNation())
            return levelsByOwner.getOrDefault(owner, Map.of()).keySet();
        String empireId = corporation == null ? owner : corporation.empireId();
        if (empireId == null || empireId.isBlank()) return Set.of();
        var known = new HashSet<>(levelsByOwner.getOrDefault(empireId, Map.of()).keySet());
        state.empires().stream().filter(value -> empireId.equals(value.id()))
                .findFirst().ifPresent(value -> known.addAll(value.unlockedTechIds()));
        return Set.copyOf(known);
    }
    public DevelopmentKnowledge learn(String empire, String target, int level) {
        var all = new HashMap<>(levelsByOwner);
        var known = new HashMap<>(all.getOrDefault(empire, Map.of()));
        known.merge(target, level, Math::max); all.put(empire, Map.copyOf(known));
        return new DevelopmentKnowledge(all);
    }
    public static DevelopmentDefinition definition(String target) {
        return DEFINITIONS.get(target);
    }

    private static Map<String, DevelopmentDefinition> loadDefinitions() {
        try {
            var definitions = new HashMap<String, DevelopmentDefinition>();
            for (var technology : DataModelLoader.loadTechnologies()) {
                if (technology.development() != null) definitions.put(technology.id(), technology.development());
                for (var app : technology.applications()) if (app.development() != null)
                    definitions.put(app.id(), app.development());
            }
            return Map.copyOf(definitions);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
}
