package com.spaceconquest.frontend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import javafx.scene.paint.Color;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/** Loads tunable map appearance values without mixing them into simulation data. */
final class CelestialAppearanceCatalog {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final JsonNode DATA = load();
    private static final Map<String, PlanetStyle> PLANET_STYLES = loadPlanetStyles();
    private static final Map<String, Color> ATMOSPHERE_COLORS = loadColors(DATA.path("atmospheres"));
    private static final Map<String, Color> SURFACE_COLORS = loadColors(DATA.path("surface"));
    private static final Map<String, Double> SURFACE_VALUES = loadNumbers(DATA.path("surface"));

    private CelestialAppearanceCatalog() {}

    static PlanetStyle planet(String type) {
        return PLANET_STYLES.getOrDefault(normalize(type), PLANET_STYLES.get("default"));
    }

    static Color atmosphere(String id) {
        if (id == null || id.isBlank() || "none".equalsIgnoreCase(id)) return Color.TRANSPARENT;
        return ATMOSPHERE_COLORS.getOrDefault(normalize(id), ATMOSPHERE_COLORS.get("default"));
    }

    static Color color(String id) { return SURFACE_COLORS.getOrDefault(id, Color.GRAY); }
    static double value(String id, double fallback) { return SURFACE_VALUES.getOrDefault(id, fallback); }

    private static JsonNode load() {
        try (InputStream input = CelestialAppearanceCatalog.class.getResourceAsStream("/celestial_appearance.json")) {
            if (input == null) throw new IllegalStateException("Missing celestial appearance data");
            return JSON.readTree(input);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to load celestial appearance data", exception);
        }
    }

    private static Map<String, PlanetStyle> loadPlanetStyles() {
        Map<String, PlanetStyle> result = new HashMap<>();
        DATA.path("planetTypes").fields().forEachRemaining(entry -> {
            JsonNode style = entry.getValue();
            result.put(normalize(entry.getKey()), new PlanetStyle(
                    Color.web(style.path("color").asText("#b3b3b3")),
                    style.path("surface").asText("CRATERS")));
        });
        return Map.copyOf(result);
    }

    private static Map<String, Color> loadColors(JsonNode node) {
        Map<String, Color> result = new HashMap<>();
        node.fields().forEachRemaining(entry -> {
            if (entry.getValue().isTextual()) result.put(entry.getKey(), Color.web(entry.getValue().asText()));
        });
        return Map.copyOf(result);
    }

    private static Map<String, Double> loadNumbers(JsonNode node) {
        Map<String, Double> result = new HashMap<>();
        Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
        fields.forEachRemaining(entry -> {
            if (entry.getValue().isNumber()) result.put(entry.getKey(), entry.getValue().asDouble());
        });
        return Map.copyOf(result);
    }

    private static String normalize(String id) {
        return id == null || id.isBlank() ? "unknown" : id.toLowerCase(Locale.ROOT);
    }

    record PlanetStyle(Color color, String surface) {}
}
