package com.spaceconquest.engine.industry;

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
    private record MaterialFlows(Set<String> inputs, Set<String> outputs) {}
    private FacilityProductionOrder() {}

    static List<IndustrialFacility> producersFirst(List<IndustrialFacility> facilities) {
        if (facilities.size() < 2) return List.copyOf(facilities);
        var flows = flowsByFacility(facilities);
        var producers = producersByMaterial(facilities, flows);
        var outgoing = new ArrayList<Set<Integer>>(facilities.size());
        var dependencies = new int[facilities.size()];
        for (int index = 0; index < facilities.size(); index++) outgoing.add(new HashSet<>());
        for (int consumer = 0; consumer < facilities.size(); consumer++) {
            for (String input : flows.get(consumer).inputs()) {
                var sources = producers.getOrDefault(new LocalMaterial(facilities.get(consumer).planetId(), input), List.of());
                for (int producer : sources) if (producer != consumer && outgoing.get(producer).add(consumer))
                    dependencies[consumer]++;
            }
        }
        return topologicalOrder(facilities, outgoing, dependencies);
    }

    private static List<MaterialFlows> flowsByFacility(List<IndustrialFacility> facilities) {
        var flows = new ArrayList<MaterialFlows>(facilities.size());
        for (var facility : facilities) {
            var recipe = DevelopedFactory.recipe(facility);
            if (recipe == null) {
                flows.add(new MaterialFlows(Set.of(), Set.of()));
                continue;
            }
            var inputs = new HashSet<>(recipe.inputsKg().keySet());
            recipe.inputOptions().forEach(option -> inputs.addAll(option.materialsKg().keySet()));
            var outputs = new HashSet<>(recipe.outputsKg().keySet());
            if (recipe.assayProcess() != null) outputs.add(recipe.assayProcess().residue());
            if (recipe.refineryProcess() != null) {
                var refinery = recipe.refineryProcess();
                inputs.addAll(refinery.feedstocks());
                refinery.profiles().forEach(profile -> inputs.addAll(profile.reagentsKg().keySet()));
                outputs.addAll(refinery.products());
            }
            flows.add(new MaterialFlows(Set.copyOf(inputs), Set.copyOf(outputs)));
        }
        return List.copyOf(flows);
    }

    private static Map<LocalMaterial, List<Integer>> producersByMaterial(List<IndustrialFacility> facilities,
            List<MaterialFlows> flows) {
        var producers = new HashMap<LocalMaterial, List<Integer>>();
        for (int index = 0; index < facilities.size(); index++) {
            for (String output : flows.get(index).outputs())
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
