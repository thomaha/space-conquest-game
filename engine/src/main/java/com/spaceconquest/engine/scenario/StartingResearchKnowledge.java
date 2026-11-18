package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Technology;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import com.spaceconquest.engine.technology.DevelopmentResearch;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.LinkedHashSet;
import java.util.List;

/** Grants declared discoveries and validates higher opening generations against their prerequisites. */
public final class StartingResearchKnowledge {
    private StartingResearchKnowledge() {}

    static List<String> expandDiscoveries(List<String> discoveries) {
        var known = new LinkedHashSet<>(discoveries);
        for (var technology : catalog())
            if (known.contains(technology.id())) known.addAll(technology.baselineApplications());
        return List.copyOf(known);
    }

    public static GameState seedGenerations(GameState state, GameStartScenario scenario) {
        var targets = StartingEconomySetup.load().scenarioStartingGenerations().getOrDefault(scenario, java.util.Map.of());
        if (targets.isEmpty()) return state;
        var knowledge = state.developmentKnowledge();
        for (var empire : state.empires()) {
            var pending = new java.util.TreeMap<>(targets);
            pending.forEach((id, level) -> {
                var definition = DevelopmentKnowledge.definition(id);
                if (!empire.unlockedTechIds().contains(id) || level < 2 || definition == null
                        || definition.generation(level) == null)
                    throw new IllegalArgumentException("Invalid starting generation " + level + " for " + id);
            });
            while (!pending.isEmpty()) {
                boolean advanced = false;
                for (var entry : List.copyOf(pending.entrySet())) {
                    String id = entry.getKey();
                    int current = knowledge.level(state, empire.id(), id);
                    if (current >= entry.getValue()) {
                        pending.remove(id);
                        continue;
                    }
                    var next = DevelopmentKnowledge.definition(id).generation(current + 1);
                    if (next == null || !DevelopmentResearch.requirementsMet(
                            state.toBuilder().developmentKnowledge(knowledge).build(), empire.id(), next)) continue;
                    knowledge = knowledge.learn(empire.id(), id, current + 1);
                    advanced = true;
                    if (current + 1 == entry.getValue()) pending.remove(id);
                }
                if (!advanced && !pending.isEmpty())
                    throw new IllegalArgumentException("Unmet starting research prerequisites for " + pending);
            }
        }
        return state.toBuilder().developmentKnowledge(knowledge).build();
    }

    private static List<Technology> catalog() {
        try { return DataModelLoader.loadTechnologies(); }
        catch (IOException failure) { throw new UncheckedIOException(failure); }
    }
}
