package com.spaceconquest.engine.industry;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class OreAssayDeserializerTest {
    @Test void readsCompactRecipeAssaysAndExpandedSavedAssays() throws Exception {
        var mapper = new ObjectMapper().registerModule(
                new SimpleModule().addDeserializer(OreAssay.class, new OreAssayDeserializer()));
        var compact = mapper.readValue("{\"C\":45,\"H\":6,\"O\":45,\"N\":4}", OreAssay.class);
        var expanded = mapper.readValue(
                "{\"massPercent\":{\"C\":45,\"H\":6,\"O\":45,\"N\":4}}", OreAssay.class);

        assertEquals(compact.massPercent(), expanded.massPercent());
    }
}
