package com.spaceconquest.engine.industry;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.Map;

/** Reads both compact elemental assays and the expanded saved-assay representation. */
public final class OreAssayDeserializer extends JsonDeserializer<OreAssay> {
    private static final TypeReference<Map<String, Double>> ELEMENTS = new TypeReference<>() {};
    private static final TypeReference<Map<Double, Double>> VOLUME_CURVE = new TypeReference<>() {};
    private static final TypeReference<Map<Double, Map<String, Double>>> ELEMENT_CURVE = new TypeReference<>() {};
    private static final ObjectMapper CONVERTER = new ObjectMapper();

    @Override
    public OreAssay deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        JsonNode node = parser.getCodec().readTree(parser);
        if (!node.isObject()) return (OreAssay) context.handleUnexpectedToken(OreAssay.class, parser);
        JsonNode mass = node.has("massPercent") ? node.get("massPercent") : node;
        return new OreAssay(CONVERTER.convertValue(mass, ELEMENTS),
                convert(node, "hydrocarbonFamilyVolumePercent", ELEMENTS),
                convert(node, "distillationVolumePercentByBoilingPointC", VOLUME_CURVE),
                node.hasNonNull("densityKgPerL") ? node.get("densityKgPerL").asDouble() : null,
                convert(node, "distillationElementMassPercentByBoilingPointC", ELEMENT_CURVE),
                convert(node, "distillationFamilyVolumePercentByBoilingPointC", ELEMENT_CURVE));
    }

    private static <T> T convert(JsonNode node, String field, TypeReference<T> type) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : CONVERTER.convertValue(value, type);
    }
}
