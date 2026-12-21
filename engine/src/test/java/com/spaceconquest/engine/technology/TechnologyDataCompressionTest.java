package com.spaceconquest.engine.technology;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TechnologyDataCompressionTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void compactGenerationsExpandToTheOriginalTechnologyDefinitions() throws IOException {
        List<JsonNode> expanded = loadDefinitions();
        TechnologyDataCompression.expand(expanded);
        List<JsonNode> original = expanded.stream().map(node -> (JsonNode) node.deepCopy()).toList();
        int expandedBytes = mapper.writeValueAsBytes(expanded).length;

        TechnologyDataCompression.compact(expanded);
        int compactBytes = mapper.writeValueAsBytes(expanded).length;
        TechnologyDataCompression.expand(expanded);

        assertTrue(compactBytes < expandedBytes * 0.9,
                "per-application generation deltas should substantially reduce repeated catalog data");
        assertTrue(original.equals(expanded), "generation compaction must preserve every application field");
    }

    @Test
    void inheritedGenerationsMergeObjectsAndReplaceArrays() throws IOException {
        JsonNode technology = mapper.readTree("""
                {"id":"sample","applications":[{"id":"sample_factory","development":{"generations":[
                  {"level":0,"researchPoints":0,"sizes":{"1":{"materialsKg":{"steel":50},"equipment":[]}},"recipe":{"outputsKg":{"alloy_l0":10}}},
                  {"level":1,"researchPoints":10,"sizes":{"1":{"materialsKg":{"steel":100},"equipment":[{"level":0}]}},"recipe":{"inputsKg":{"ore":8,"flux":2},"outputsKg":{"alloy":10}}},
                  {"level":2,"inheritsGeneration":1,"researchPoints":20,"sizes":{"1":{"equipment":[{"level":1}]}},"recipe":{"outputsKg":{"alloy_l2":10}}}
                ]}}]}""");
        var definitions = List.of(technology);

        TechnologyDataCompression.expand(definitions);

        JsonNode application = technology.path("applications").get(0);
        JsonNode levelTwo = application.path("development").path("generations").get(2);
        assertEquals(20, levelTwo.path("researchPoints").asInt());
        assertEquals(100, levelTwo.path("sizes").path("1").path("materialsKg").path("steel").asInt());
        assertEquals(1, levelTwo.path("sizes").path("1").path("equipment").get(0).path("level").asInt());
        assertEquals(8, levelTwo.path("recipe").path("inputsKg").path("ore").asInt());
        assertEquals(10, levelTwo.path("recipe").path("outputsKg").path("alloy_l2").asInt());
        assertTrue(application.path("productionRecipe").path("outputsKg").has("alloy"));
    }

    private List<JsonNode> loadDefinitions() throws IOException {
        try (var stream = getClass().getClassLoader().getResourceAsStream("technologies.json")) {
            if (stream == null) throw new IOException("Missing technologies.json");
            return mapper.readValue(stream, new TypeReference<>() {});
        }
    }
}
