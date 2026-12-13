package com.spaceconquest.engine.technology;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AsteroidMiningBasePersistenceTest {
    @Test void researchCapabilityAndAssayedBaseInventorySurviveCurrentSaveRoundTrip() throws Exception {
        var capability = AsteroidMiningBaseCatalog.capability();
        assertNotNull(capability);
        assertEquals(1_000_000, capability.storageCapacityKg());
        assertTrue(capability.constructionMaterialsKg().containsKey("steel"));
        var application = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(item -> AsteroidMiningBaseCatalog.APPLICATION_ID.equals(item.id())).findFirst().orElseThrow();
        assertEquals(ApplicationIntegration.Status.AVAILABLE, ApplicationIntegration.describe(application).status());

        var assay = new OreAssay(Map.of("Fe", 52.0, "Ni", 18.0, "SiO2", 30.0));
        var inventory = new OreInventory(List.of(new OreLot("nickel_ore", "belt-lot:sol_belt:0", 12_500, assay)));
        var base = new AsteroidMiningBase("base-1", "Outer belt depot", "sol_belt", "sol", "earth_empire",
                capability.storageCapacityKg(), inventory, Map.of("rp1_kerosene", 600.0, "liquid_oxygen", 300.0),
                Map.of("steel", 250.0), Map.of("steel", 2_000.0, "refined_copper", 500.0));
        var state = GameState.builder().asteroidMiningBases(List.of(base)).build();

        var mapper = new ObjectMapper();
        var save = SaveGame.fromGameState(state, "test", 1, "test");
        var restored = mapper.readValue(mapper.writeValueAsString(save), SaveGame.class)
                .toGameState(state.turn(), state.status());

        assertEquals(13_650, restored.asteroidMiningBases().getFirst().storedKg());
        assertEquals(900, restored.asteroidMiningBases().getFirst().storedFuelKg());
        assertEquals(base.fuelInventoryKg(), restored.asteroidMiningBases().getFirst().fuelInventoryKg());
        assertEquals(base.constructionMaterialSourcesKg(),
                restored.asteroidMiningBases().getFirst().constructionMaterialSourcesKg());
        assertEquals(assay, restored.asteroidMiningBases().getFirst().oreInventory().lots().getFirst().assay());
    }

    @Test void storageCapacityRejectsAnOverfilledBase() {
        var lots = new OreInventory(List.of(new OreLot("iron_ore", "lot", 101, OreAssay.standard("iron_ore"))));
        assertThrows(IllegalArgumentException.class, () -> new AsteroidMiningBase(
                "base", "Depot", "belt", "system", "owner", 100, lots));
        assertThrows(IllegalArgumentException.class, () -> new AsteroidMiningBase(
                "base", "Depot", "belt", "system", "owner", 100, OreInventory.empty(), Map.of("fuel", 101.0)));
    }
}
