package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.GameState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/** Stable local settlement order; consumer production still draws only from its carried input stock. */
final class FacilityProductionOrder {
    private record LocalMaterial(String bodyId, String materialId) {}

    private FacilityProductionOrder() {}

    static List<IndustrialFacility> producersFirst(GameState state, List<IndustrialFacility> facilities) {
        if (facilities.size() < 2) return List.copyOf(facilities);
        var producers = producersByMaterial(state, facilities);
        var outgoing = new ArrayList<Set<Integer>>(facilities.size());
        var dependencies = new int[facilities.size()];
        for (int index = 0; index < facilities.size(); index++) outgoing.add(new HashSet<>());
        for (int consumer = 0; consumer < facilities.size(); consumer++) {
            var recipe = IndustryRecipeCatalog.planForFacility(state, facilities.get(consumer)).recipe();
            if (recipe == null) continue;
            for (String input : recipe.inputsKg().keySet()) {
                var sources = producers.getOrDefault(new LocalMaterial(facilities.get(consumer).planetId(), input), List.of());
                for (int producer : sources) if (producer != consumer && outgoing.get(producer).add(consumer))
                    dependencies[consumer]++;
            }
        }
        return topologicalOrder(facilities, outgoing, dependencies);
    }

    private static Map<LocalMaterial, List<Integer>> producersByMaterial(GameState state,
                                                                          List<IndustrialFacility> facilities) {
        var producers = new HashMap<LocalMaterial, List<Integer>>();
        for (int index = 0; index < facilities.size(); index++) {
            var recipe = IndustryRecipeCatalog.planForFacility(state, facilities.get(index)).recipe();
            if (recipe == null) continue;
            for (String output : recipe.outputsKg().keySet())
                producers.computeIfAbsent(new LocalMaterial(facilities.get(index).planetId(), output), ignored -> new ArrayList<>())
                        .add(index);
        }
        return producers;
    }

    private static List<IndustrialFacility> topologicalOrder(List<IndustrialFacility> facilities,
                                                              List<Set<Integer>> outgoing,
                                                              int[] dependencies) {
        var ready = new PriorityQueue<Integer>();
        for (int index = 0; index < dependencies.length; index++) if (dependencies[index] == 0) ready.add(index);
        var ordered = new ArrayList<IndustrialFacility>(facilities.size());
        var included = new boolean[facilities.size()];
        while (!ready.isEmpty()) {
            int producer = ready.remove();
            ordered.add(facilities.get(producer));
            included[producer] = true;
            for (int consumer : outgoing.get(producer)) if (--dependencies[consumer] == 0) ready.add(consumer);
        }
        for (int index = 0; index < facilities.size(); index++) if (!included[index]) ordered.add(facilities.get(index));
        return List.copyOf(ordered);
    }
}
