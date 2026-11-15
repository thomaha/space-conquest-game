package com.spaceconquest.engine;

import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PlanetaryGeologyPolicyTest {
    private final PlanetaryGeologyPolicy policy = PlanetaryGeologyPolicy.load();

    @Test
    void rockyWorldsReceiveCommonMajorResourcesAndSeededMinorVariation() {
        var first = policy.generateResources("terrestrial", new Random(91));
        var second = policy.generateResources("terrestrial", new Random(91));

        assertEquals(first, second);
        assertTrue(first.containsAll(Set.of("iron_ore", "silicates", "aluminum_ore", "copper_ore", "quartz_rock")));
        assertTrue(first.containsAll(Set.of("nitrates", "phosphates", "potash")));
    }

    @Test
    void giantWorldsGetVolatilesWithoutCrustalOreOrRareEarthTags() {
        var gasGiant = policy.generateResources("gas_giant", new Random(7));
        var iceGiant = policy.generateResources("ice_giant", new Random(7));

        assertTrue(gasGiant.containsAll(Set.of("hydrogen_gas", "helium_gas")));
        assertTrue(iceGiant.containsAll(Set.of("hydrogen_gas", "methane_ice", "water_ice")));
        assertFalse(gasGiant.contains("iron_ore"));
        assertFalse(gasGiant.contains("methane_ice"));
        assertFalse(iceGiant.contains("rare_earth_fluorides"));
    }

    @Test
    void hotAndColdRockyWorldsUseDifferentGeologicalResourceSets() {
        var lava = policy.generateResources("lava", new Random(2));
        var desert = policy.generateResources("desert", new Random(2));
        var ice = policy.generateResources("ice", new Random(2));

        assertTrue(lava.containsAll(Set.of("iron_ore", "titanium_ore", "sulfur")));
        assertFalse(lava.contains("limestone"));
        assertFalse(lava.contains("cement_clay"));
        assertTrue(desert.containsAll(Set.of("rock_salt", "magnesium_brine", "lithium_salar_brine")));
        assertTrue(ice.containsAll(Set.of("water_ice", "methane_ice", "ammonia_ice", "carbon_monoxide_ice")));
        assertFalse(ice.contains("rock_salt"));
    }

    @Test
    void rareEarthsRemainMinorAndDoNotAppearOnEveryRockyWorld() {
        long worldsWithRareEarths = java.util.stream.IntStream.range(0, 100)
                .filter(seed -> policy.generateResources("terrestrial", new Random(seed * 0x9E3779B97F4A7C15L))
                        .contains("rare_earth_fluorides"))
                .count();

        assertTrue(worldsWithRareEarths > 0);
        assertTrue(worldsWithRareEarths < 100);
    }

    @Test
    void cobaltDepositsUseTheCurrentCopperCobaltFeedstock() {
        long worldsWithCopperCobaltOre = java.util.stream.IntStream.range(0, 100)
                .filter(seed -> policy.generateResources("terrestrial", new Random(seed * 0x9E3779B97F4A7C15L))
                        .contains("copper_cobalt_ore"))
                .count();

        assertTrue(worldsWithCopperCobaltOre > 0);
        assertFalse(policy.generateResources("terrestrial", new Random(91)).contains("cobalt_ore"));
    }

    @Test
    void depositRichnessFollowsTheDataDefinedPlanetType() {
        assertTrue(policy.geologyFactor("protoplanet") > policy.geologyFactor("terrestrial"));
        assertTrue(policy.geologyFactor("terrestrial") > policy.geologyFactor("ice_giant"));
        assertTrue(policy.geologyFactor("ice_giant") > policy.geologyFactor("gas_giant"));
        assertTrue(policy.reserveMultiplier("iron_ore") > policy.reserveMultiplier("rare_earth_fluorides"));
        assertTrue(policy.reserveMultiplier("rare_earth_fluorides") > policy.reserveMultiplier("gold_ore"));
    }
}
