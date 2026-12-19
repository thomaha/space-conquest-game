package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.*;
import com.fasterxml.jackson.annotation.JsonAlias;
import java.io.*;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.*;

/** Immutable researched generations. A discovered legacy catalog ID supplies level one only. */
public record DevelopmentKnowledge(@JsonAlias("levelsByEmpire") Map<String, Map<String, Integer>> levelsByOwner) {
    private static final Map<String, DevelopmentDefinition> DEFINITIONS = loadDefinitions();
    private static final ReferenceQueue<GameState> EXPIRED_RESEARCH_INDEXES = new ReferenceQueue<>();
    private static final Map<GameStateReference, ResearchIndex> RESEARCH_INDEXES = new HashMap<>();

    private record CorporationResearch(String empireId, boolean independentNation) {}

    private static final class ResearchIndex {
        private final Map<String, CorporationResearch> corporationsById;
        private final Map<String, Set<String>> unlockedByEmpire;

        private ResearchIndex(GameState state) {
            var corporations = new HashMap<String, CorporationResearch>();
            for (var corporation : state.corporations()) corporations.putIfAbsent(corporation.id(),
                    new CorporationResearch(corporation.empireId(), corporation.isIndependentNation()));
            corporationsById = Map.copyOf(corporations);
            var unlocked = new HashMap<String, Set<String>>();
            for (var empire : state.empires()) unlocked.putIfAbsent(empire.id(), Set.copyOf(empire.unlockedTechIds()));
            unlockedByEmpire = Map.copyOf(unlocked);
        }
    }

    private static final class GameStateReference extends WeakReference<GameState> {
        private final int identityHash;

        private GameStateReference(GameState state, ReferenceQueue<GameState> queue) {
            super(state, queue);
            identityHash = System.identityHashCode(state);
        }

        @Override public int hashCode() { return identityHash; }

        @Override public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof GameStateReference reference)) return false;
            GameState state = get();
            return state != null && state == reference.get();
        }
    }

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
        ResearchIndex index = researchIndex(state);
        CorporationResearch corporation = index.corporationsById.get(owner);
        if (corporation != null && corporation.independentNation())
            return levelsByOwner.getOrDefault(owner, Map.of()).getOrDefault(id, 0);
        String empireId = corporation == null ? owner : corporation.empireId();
        if (empireId == null || empireId.isBlank()) return 0;
        int explicit = levelsByOwner.getOrDefault(empireId, Map.of()).getOrDefault(id, 0);
        boolean discovered = index.unlockedByEmpire.getOrDefault(empireId, Set.of()).contains(id);
        return Math.max(explicit, discovered ? 1 : 0);
    }

    private static ResearchIndex researchIndex(GameState state) {
        synchronized (RESEARCH_INDEXES) {
            GameStateReference expired;
            while ((expired = (GameStateReference) EXPIRED_RESEARCH_INDEXES.poll()) != null)
                RESEARCH_INDEXES.remove(expired);
            ResearchIndex cached = RESEARCH_INDEXES.get(new GameStateReference(state, null));
            if (cached != null) return cached;
            ResearchIndex created = new ResearchIndex(state);
            RESEARCH_INDEXES.put(new GameStateReference(state, EXPIRED_RESEARCH_INDEXES), created);
            return created;
        }
    }
    public boolean meets(GameState state, String owner, Map<String, Integer> requirements) {
        for (var entry : requirements.entrySet())
            if (level(state, owner, entry.getKey()) < entry.getValue()) return false;
        return true;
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
