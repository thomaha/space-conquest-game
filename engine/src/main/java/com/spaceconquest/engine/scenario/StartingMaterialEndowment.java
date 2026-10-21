package com.spaceconquest.engine.scenario;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.util.*;

/** Finite scenario stock choices; availability is separate from local ongoing production. */
public record StartingMaterialEndowment(double multiplier, List<String> requiredTechnologies) {
    public StartingMaterialEndowment {
        requiredTechnologies = List.copyOf(requiredTechnologies);
        if (!Double.isFinite(multiplier) || multiplier <= 0) throw new IllegalArgumentException("Invalid initial stock multiplier");
    }
    public static Map<String, Double> available(List<String> knowledge) {
        var result = new TreeMap<String, Double>();
        Loaded.ENTRIES.forEach((id, entry) -> {
            if (knowledge.containsAll(entry.requiredTechnologies())) result.put(id, entry.multiplier());
        });
        return Map.copyOf(result);
    }
    private static final class Loaded {
        static final Map<String, StartingMaterialEndowment> ENTRIES = read();
        private static Map<String, StartingMaterialEndowment> read() {
            try (var input = StartingMaterialEndowment.class.getResourceAsStream("/starting_material_endowments.json")) {
                if (input == null) throw new IOException("Missing starting material policy");
                return Map.copyOf(new ObjectMapper().readValue(input, new TypeReference<Map<String, StartingMaterialEndowment>>() {}));
            } catch (IOException failure) { throw new UncheckedIOException(failure); }
        }
    }
}
