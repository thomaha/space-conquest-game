package com.spaceconquest.engine.market;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.scenario.OpeningIndustryDefinition;
import java.util.*;

/** Supplies local per-capita market floors for benchmarked material use while the opening district exists. */
final class OpeningIndustryMarketDemand {
    private record OwnerBody(String ownerId, String bodyId) {}
    private OpeningIndustryMarketDemand() {}

    static Map<String, Map<String, Double>> byBody(GameState state, Map<String, Long> populations) {
        var installed = new HashMap<OwnerBody, Set<String>>();
        for (IndustrialFacility facility : state.industrialFacilities()) {
            if (!facility.id().startsWith("opening:")) continue;
            installed.computeIfAbsent(new OwnerBody(facility.ownerEntityId(), facility.planetId()), ignored -> new HashSet<>())
                    .add(facility.applicationId());
        }
        var result = new TreeMap<String, Map<String, Double>>();
        for (var definition : OpeningIndustryDefinition.load()) for (var entry : populations.entrySet()) {
            if (!installed.getOrDefault(new OwnerBody(definition.empireId(), entry.getKey()), Set.of())
                    .containsAll(definition.roots().keySet())) continue;
            if (entry.getValue() <= 0) continue;
            var local = result.computeIfAbsent(entry.getKey(), ignored -> new TreeMap<>());
            definition.residentAnnualOutputKgPerResident().forEach((material, annualKgPerResident) ->
                    local.merge(material, annualKgPerResident * entry.getValue() / 365.0, Double::sum));
        }
        result.replaceAll((body, demand) -> Map.copyOf(demand));
        return Map.copyOf(result);
    }

    static Map<String, Double> withBenchmarkFloor(Map<String, Double> modeledUse,
                                                  Map<String, Double> benchmarkUse) {
        var result = new HashMap<>(modeledUse);
        benchmarkUse.forEach((material, kg) -> result.merge(material, kg, Math::max));
        return Map.copyOf(result);
    }

}
