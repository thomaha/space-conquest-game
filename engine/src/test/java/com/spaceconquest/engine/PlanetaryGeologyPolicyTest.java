package com.spaceconquest.engine;

import org.junit.jupiter.api.Test;

import java.util.List;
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
    void coalAndNaturalGasArePotentialDepositsRatherThanGuaranteedWorldResources() {
        long worldsWithBothFuels = java.util.stream.IntStream.range(0, 100)
                .filter(seed -> {
                    var resources = policy.generateResources("terrestrial", new Random(seed));
                    return resources.contains("thermal_coal") && resources.contains("natural_gas");
                })
                .count();

        assertTrue(worldsWithBothFuels > 0);
        assertTrue(worldsWithBothFuels < 100);
    }

    @Test
    void depositRichnessFollowsTheDataDefinedPlanetType() {
        assertTrue(policy.geologyFactor("protoplanet") > policy.geologyFactor("terrestrial"));
        assertTrue(policy.geologyFactor("terrestrial") > policy.geologyFactor("ice_giant"));
        assertTrue(policy.geologyFactor("ice_giant") > policy.geologyFactor("gas_giant"));
        assertTrue(policy.reserveMultiplier("iron_ore") > policy.reserveMultiplier("rare_earth_fluorides"));
        assertTrue(policy.reserveMultiplier("rare_earth_fluorides") > policy.reserveMultiplier("gold_ore"));
    }

    @Test
    void geothermalSuitabilityVariesByPlanetTypeAndSeed() {
        double molten = policy.geothermalPotentialIndex("lava", new Random(2));
        var terrestrialValues = java.util.stream.IntStream.range(0, 1_000)
                .mapToDouble(seed -> policy.geothermalPotentialIndex("terrestrial",
                        new Random(seed * 1_000_003L))).toArray();

        assertTrue(molten > 1.0);
        assertTrue(java.util.Arrays.stream(terrestrialValues).allMatch(value -> value >= 0.25 && value <= 1.75),
                "terrestrial worlds receive a heat-resource index independent of volcanic activity");
        double cold = policy.geothermalPotentialIndex("ice", new Random(3));
        assertTrue(cold >= 0 && cold <= 0.75);
        assertEquals(0.0, policy.geothermalPotentialIndex("gas_giant", new Random(5)));
        assertEquals(0.0, policy.geothermalPotentialIndex("unknown", new Random(5)));
        assertEquals(molten, policy.geothermalPotentialIndex("lava", new Random(2)));
    }

    @Test
    void fixedPositiveGeothermalIndexStillRequiresActivityChance() {
        assertEquals(0.0, PlanetaryGeologyPolicy.samplePotential(1.0, 1.0, 0.0, new Random(3)));
        assertEquals(1.0, PlanetaryGeologyPolicy.samplePotential(1.0, 1.0, 1.0, new Random(3)));
    }

    @Test
    void geothermalSiteCanExistWithoutActiveVolcanism() {
        long nonVolcanicSeed = java.util.stream.LongStream.range(0, 10_000)
                .filter(seed -> new Random(seed).nextDouble() >= 0.75)
                .findFirst().orElseThrow();
        var profile = policy.geothermalProfile("terrestrial", 5.972e24, 4.5,
                new Random(nonVolcanicSeed));

        assertFalse(profile.activeVolcanism());
        assertTrue(profile.geothermalPotentialIndex() > 0);
    }

    @Test
    void activeVolcanismGuaranteesAUsableGeothermalHeatIndex() {
        var activeIcyWorld = java.util.stream.LongStream.range(0, 10_000)
                .mapToObj(seed -> policy.geothermalProfile("ice", 5.972e24, 0.5, new Random(seed)))
                .filter(PlanetaryGeologyPolicy.GeothermalProfile::activeVolcanism)
                .findFirst().orElseThrow();
        var activeMoon = java.util.stream.LongStream.range(0, 10_000)
                .mapToObj(seed -> policy.moonGeothermalProfile("gas_giant", 1.898e27, 139_820,
                        6 * 139_820, 4.5, new Random(seed)))
                .filter(PlanetaryGeologyPolicy.GeothermalProfile::activeVolcanism)
                .findFirst().orElseThrow();

        assertTrue(activeIcyWorld.geothermalPotentialIndex() >= 0.1125,
                "active cryovolcanism should meet the configured floor after age scaling");
        assertTrue(activeMoon.geothermalPotentialIndex() >= 0.2,
                "tidal volcanism should meet the configured floor after proximity and mass scaling");
    }

    @Test
    void planetaryBodiesRejectActiveVolcanismWithoutGeothermalPotential() {
        assertThrows(IllegalArgumentException.class, () -> new Planet("planet", "Planet", "",
                5.972e24, 9.81, 1, 0, 12_742, "terrestrial", "breathable", true, 1,
                List.of(), List.of(), List.of(), 0, true));
        assertThrows(IllegalArgumentException.class, () -> new Moon("moon", "Moon", "",
                7.3e22, 1.62, 384_400, 3_474, "none", false, 0,
                List.of(), List.of(), 0, true));
    }

    @Test
    void earthMassTerrestrialWorldsHaveAHighProvisionalVolcanismChance() {
        long activeWorlds = java.util.stream.IntStream.range(0, 1_000)
                .filter(seed -> policy.hasActiveVolcanism("terrestrial", 5.972e24, 4.5,
                        new Random(seed * 1_000_003L)))
                .count();

        double observedShare = activeWorlds / 1_000.0;
        assertTrue(observedShare > 0.68 && observedShare < 0.82,
                "terrestrial activity should reflect a high, provisional 75% Earth-mass chance");
    }

    @Test
    void largerRockyWorldsHaveMoreGeothermalPotential() {
        double earthMass = 5.972e24;
        double earthSizedIndex = policy.geothermalPotentialIndex("terrestrial", earthMass, 4.5, new Random(2));
        double fourEarthMassIndex = policy.geothermalPotentialIndex("terrestrial", earthMass * 4, 4.5, new Random(2));

        assertTrue(earthSizedIndex > 0);
        assertEquals(earthSizedIndex * Math.sqrt(2), fourEarthMassIndex, 1e-12,
                "the configured quarter-power mass scaling should affect site strength");
    }

    @Test
    void olderRockyWorldsCoolWhileTidalHeatingPersistsLonger() {
        double youngPlanetPotential = java.util.stream.IntStream.range(0, 500)
                .mapToDouble(seed -> policy.geothermalPotentialIndex("terrestrial", 5.972e24, 0.5,
                        new Random(seed * 1_000_003L))).average().orElse(0);
        double oldPlanetPotential = java.util.stream.IntStream.range(0, 500)
                .mapToDouble(seed -> policy.geothermalPotentialIndex("terrestrial", 5.972e24, 10.0,
                        new Random(seed * 1_000_003L))).average().orElse(0);
        long youngActive = java.util.stream.IntStream.range(0, 500)
                .filter(seed -> policy.hasActiveVolcanism("terrestrial", 5.972e24, 0.5,
                        new Random(seed * 1_000_003L)))
                .count();
        long oldActive = java.util.stream.IntStream.range(0, 500)
                .filter(seed -> policy.hasActiveVolcanism("terrestrial", 5.972e24, 10.0,
                        new Random(seed * 1_000_003L)))
                .count();
        double oldMoonPotential = java.util.stream.IntStream.range(0, 500)
                .mapToDouble(seed -> policy.moonGeothermalPotentialIndex("gas_giant", 1.898e27,
                        139_820, 4 * 139_820, 10.0, new Random(seed * 1_000_003L))).average().orElse(0);
        double middleAgeMoonPotential = java.util.stream.IntStream.range(0, 500)
                .mapToDouble(seed -> policy.moonGeothermalPotentialIndex("gas_giant", 1.898e27,
                        139_820, 4 * 139_820, 4.5, new Random(seed * 1_000_003L))).average().orElse(0);

        assertTrue(youngActive > oldActive, "residual interior heat should make young rocky worlds more active");
        assertTrue(youngPlanetPotential > oldPlanetPotential,
                "older rocky worlds should have lower average geothermal site strength as well as lower activity chance");
        assertTrue(oldMoonPotential > 0 && oldMoonPotential < middleAgeMoonPotential,
                "old moons retain some geothermal potential from sustained tidal heating");
    }

    @Test
    void closeMoonsOfGiantPlanetsCanDevelopTidalGeothermalPotential() {
        double closeActive = java.util.stream.IntStream.range(0, 1_000)
                .mapToDouble(seed -> policy.moonGeothermalPotentialIndex("gas_giant", 1.898e27,
                        139_820, 4 * 139_820, new Random(seed * 1_000_003L))).max().orElse(0);
        double distantActive = policy.moonGeothermalPotentialIndex("gas_giant", 1.898e27,
                139_820, 11 * 139_820, new Random(2));

        assertTrue(closeActive > 0, "some close moons should receive tidal geothermal potential");
        assertEquals(0.0, distantActive, "distant moons should not receive the close-orbit tidal bonus");
    }
}
