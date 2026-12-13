package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import java.util.*;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class GeologicalSurveySeederTest {
    @TempDir Path directory;
    @Test void minorDepositPolicyRejectsUnknownOrNonNaturalMaterials() {
        var invalid = new ArtisanalMinorDepositPolicy(1, Map.of("unknown_material", 100.0));

        var failure = assertThrows(IllegalStateException.class,
                () -> ArtisanalMinorDepositSeeder.validateMaterials(invalid, Map.of()));

        assertTrue(failure.getMessage().contains("unknown_material"));
    }

    @Test void geologyIsFiniteDeterministicAndSeededIdempotentlyFromNaturalResources() {
        var moon = new Moon("moon", "Moon", "", 1, 1, 10000, 1000, "none", false, 0, List.of("silicates"), List.of());
        var planet = new Planet("planet", "Planet", "", 1, 1, 1, 0, 10000, "rock", "none", false, 0,
                List.of("iron_ore", "gold", "silicon", "nonexistent"), List.of(moon), List.of());
        var state = GameState.builder().solarSystems(List.of(new SolarSystem("system", "System", "", 0, 0, 0, 1, 1,
                "yellow", List.of(planet), List.of()))).build();
        var seeded = GeologicalSurveySeeder.seed(state);
        assertFalse(seeded.geologicalDeposits().isEmpty());
        assertTrue(seeded.geologicalDeposits().stream().noneMatch(GeologicalDeposit::isDiscovered));
        assertTrue(seeded.geologicalDeposits().stream().anyMatch(d -> d.planetId().equals("moon")));
        assertTrue(seeded.geologicalDeposits().stream().noneMatch(d -> d.materialId().equals("nonexistent")));
        long ironVeins = seeded.geologicalDeposits().stream().filter(d -> d.planetId().equals("planet")
                && d.materialId().equals("iron_ore")).count();
        assertTrue(ironVeins >= 1 && ironVeins <= 5);
        assertEquals(seeded.geologicalDeposits(), GeologicalSurveySeeder.seed(state).geologicalDeposits());
        assertEquals(seeded.geologicalDeposits(), GeologicalSurveySeeder.seed(seeded).geologicalDeposits());
        var forced = new ProspectingProcessor(new Random() { @Override public double nextDouble() { return 0; } });
        var deposits = seeded.geologicalDeposits(); double volume = deposits.stream().mapToDouble(GeologicalDeposit::initialVolumeKg).sum();
        for (int pass = 0; pass < 100; pass++) deposits = forced.executeProspectingSurvey("planet", "owner", 1, 1, deposits);
        assertEquals(seeded.geologicalDeposits().size(), deposits.size());
        assertEquals(volume, deposits.stream().mapToDouble(GeologicalDeposit::initialVolumeKg).sum());
        assertTrue(deposits.stream().filter(d -> d.planetId().equals("planet")).allMatch(GeologicalDeposit::isDiscovered));
    }

    @Test void minorArtisanalOccurrencesAreSeededSeparatelyFromIndustrialVeins() {
        var planet = new Planet("artisan-body", "Artisan body", "", 1, 1, 1, 0, 10000,
                "terrestrial", "none", false, 0, List.of("gold_ore", "tin_ore"), List.of(), List.of());
        var system = new SolarSystem("artisan-system", "System", "", 0, 0, 0, 1, 1,
                "yellow", List.of(planet), List.of());
        var state = GameState.builder().solarSystems(List.of(system)).build();

        var seeded = GeologicalSurveySeeder.seed(state);
        var minor = seeded.geologicalDeposits().stream().filter(GeologicalDeposit::artisanalOccurrence).toList();

        assertEquals(2 * ArtisanalMinorDepositPolicy.load().occurrencesPerBody(), minor.size());
        assertTrue(minor.stream().allMatch(deposit -> !deposit.isDiscovered()
                && deposit.initialVolumeKg() < 2_000_000));
        assertTrue(seeded.geologicalDeposits().stream().anyMatch(deposit -> deposit.materialId().equals("gold_ore")
                && !deposit.artisanalOccurrence() && deposit.initialVolumeKg() > 2_000_000));
        assertEquals(seeded.geologicalDeposits(), GeologicalSurveySeeder.seed(seeded).geologicalDeposits());
    }

    @Test void contemporarySolEarthHasProspectableArtisanalMineralOccurrences() throws Exception {
        var sol = DataModelLoader.loadSolarSystems().stream()
                .filter(system -> system.id().equals("sol")).findFirst().orElseThrow();
        var earth = sol.planets().stream().filter(planet -> planet.id().equals("earth")).findFirst().orElseThrow();
        var seeded = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(List.of(sol)).build());
        var earthMinors = seeded.geologicalDeposits().stream()
                .filter(deposit -> deposit.planetId().equals("earth") && deposit.artisanalOccurrence()).toList();
        var minerals = earthMinors.stream().map(GeologicalDeposit::materialId).collect(java.util.stream.Collectors.toSet());

        assertTrue(earth.resources().containsAll(List.of("gold_ore", "copper_cobalt_ore", "aluminum_ore",
                "rock_salt", "bulk_chromite_ore", "iron_ore", "manganese_ore", "limestone", "gypsum",
                "cement_clay", "silver_ore", "thermal_coal", "metallurgical_coal", "tungsten_ore", "sand_gravel")));
        assertTrue(minerals.containsAll(List.of("gold_ore", "copper_cobalt_ore", "aluminum_ore",
                "rock_salt", "bulk_chromite_ore", "iron_ore", "manganese_ore", "limestone", "gypsum",
                "cement_clay", "silver_ore", "thermal_coal", "metallurgical_coal", "tungsten_ore", "sand_gravel")));
        assertTrue(earthMinors.stream().allMatch(deposit -> !deposit.isDiscovered()
                && (deposit.ownerEntityId() == null || deposit.ownerEntityId().isBlank())));
    }

    @Test void starterDepositCoexistsWithAdditionalFiniteVeins() {
        var planet = new Planet("earth", "Earth", "", 1, 1, 1, 0, 10000, "rock", "none", false, 0,
                List.of("hydrocarbons", "thermal_coal"), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "yellow", List.of(planet), List.of());
        var existing = new GeologicalDeposit("starter:earth:hydrocarbons", "earth", "hydrocarbons",
                1000, 1000, 1, true, "owner");
        var seeded = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(List.of(system))
                .geologicalDeposits(List.of(existing)).build());
        var hydrocarbons = seeded.geologicalDeposits().stream().filter(d -> d.planetId().equals("earth")
                && d.materialId().equals("hydrocarbons")).toList();
        assertTrue(hydrocarbons.size() >= 2);
        assertEquals(1, hydrocarbons.stream().filter(d -> d.id().equals("starter:earth:hydrocarbons")).count());
        assertEquals(hydrocarbons.size(), hydrocarbons.stream().map(GeologicalDeposit::id).distinct().count());
        assertEquals(seeded.geologicalDeposits(), GeologicalSurveySeeder.seed(seeded).geologicalDeposits());
        assertTrue(seeded.geologicalDeposits().stream().anyMatch(d -> d.planetId().equals("earth")
                && d.materialId().equals("thermal_coal")));
    }

    @Test void geologyTypeChangesTheFiniteResourceEndowmentDeterministically() {
        var richBody = seededPlanet("protoplanet");
        var poorBody = seededPlanet("gas_giant");
        assertEquals(richBody.geologicalDeposits(), GeologicalSurveySeeder.seed(richBody).geologicalDeposits());
        double richReserve = richBody.geologicalDeposits().stream().mapToDouble(GeologicalDeposit::initialVolumeKg).sum();
        double poorReserve = poorBody.geologicalDeposits().stream().mapToDouble(GeologicalDeposit::initialVolumeKg).sum();
        assertTrue(richReserve > poorReserve);
    }

    @Test void copperDepositsReceiveSourceSpecificAssaysDeterministically() {
        var planets = new ArrayList<Planet>();
        for (int index = 0; index < 100; index++) {
            planets.add(new Planet("copper-source-" + index, "Copper source " + index, "", 1, 1, 1, 0,
                    10000, "terrestrial", "none", false, 0, List.of("copper_ore"), List.of(), List.of()));
        }
        var system = new SolarSystem("copper-system", "Copper system", "", 0, 0, 0, 1, 1,
                "yellow", planets, List.of());
        var state = GameState.builder().solarSystems(List.of(system)).build();

        var first = GeologicalSurveySeeder.seed(state).geologicalDeposits().stream()
                .filter(deposit -> deposit.materialId().equals("copper_ore")).toList();
        var again = GeologicalSurveySeeder.seed(state).geologicalDeposits().stream()
                .filter(deposit -> deposit.materialId().equals("copper_ore")).toList();

        assertEquals(first, again);
        assertTrue(first.stream().map(deposit -> deposit.effectiveAssay().fraction("Cu")).distinct().count() > 1);
        assertTrue(first.stream().allMatch(deposit -> List.of(.005, .01, .05, .25)
                .contains(deposit.effectiveAssay().fraction("Cu"))));
    }

    @Test void minorOreDepositsHaveSmallerReservesThanCommonMinerals() {
        var planet = new Planet("deposit-scale", "Deposit scale", "", 1, 1, 1, 0, 10000,
                "terrestrial", "none", false, 0,
                List.of("iron_ore", "rare_earth_fluorides", "gold_ore"), List.of(), List.of());
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1, 1,
                "yellow", List.of(planet), List.of());
        var deposits = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(List.of(system)).build())
                .geologicalDeposits();

        double ironAverage = averageReserve(deposits, "iron_ore");
        double rareEarthAverage = averageReserve(deposits, "rare_earth_fluorides");
        double goldAverage = averageReserve(deposits, "gold_ore");
        assertTrue(ironAverage > rareEarthAverage * 4);
        assertTrue(rareEarthAverage > goldAverage * 2);
    }

    private double averageReserve(List<GeologicalDeposit> deposits, String material) {
        return deposits.stream().filter(item -> item.materialId().equals(material))
                .mapToDouble(GeologicalDeposit::initialVolumeKg).average().orElseThrow();
    }

    @Test void asteroidFrontierFindsRepeatableSmallLotsIncludingRareNativeMetals() throws Exception {
        var belt = new AsteroidBelt("main-belt", "Main belt", "", List.of("iron_ore", "gold_ore"), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of(belt));
        var base = GameState.builder().solarSystems(List.of(system)).build();
        var first = AsteroidBeltFrontier.nextLot(base, belt.id(), "empire");
        assertNotNull(first);
        assertTrue(first.initialVolumeKg() >= 100 && first.initialVolumeKg() <= 150_000);
        assertTrue(first.isDiscovered());
        assertTrue(first.isExploitable());
        assertFalse(first.withRemainingVolumeKg(0).isExploitable());
        assertEquals(first, AsteroidBeltFrontier.nextLot(base, belt.id(), "empire"));
        var targeted = AsteroidBeltFrontier.nextLot(base, belt.id(), "empire", "gold_ore");
        assertNotNull(targeted);
        assertEquals("gold_ore", targeted.materialId());
        assertNull(AsteroidBeltFrontier.nextLot(base, belt.id(), "empire", "unavailable_resource"));

        var order = new com.spaceconquest.engine.ship.ShipMiningOrder("empire", "miner", belt.id(), "gold_ore", 14, 2500, "Mining")
                .withEconomicDecisions(new com.spaceconquest.engine.ship.ShipMiningDecision("gold-lot", "gold_ore",
                                "market", 500, 20, 30, 450, true, "Positive projected return"),
                        new com.spaceconquest.engine.ship.ShipMiningDecision("iron-lot", "iron_ore",
                                "market", 0, 20, 0, -20, false, "Sale value does not cover delivery fuel"));
        var withLot = base.toBuilder().geologicalDeposits(List.of(first)).shipMiningState(
                new com.spaceconquest.engine.ship.ShipMiningState(Map.of("miner", order))).build();
        var saves = new SaveGameManager(directory);
        var loaded = saves.load(saves.save("belt-frontier", withLot, 1, GameClock.START_TIME.toString()).toFile())
                .toGameState(withLot.turn(), withLot.status());
        assertEquals(withLot.shipMiningState(), loaded.shipMiningState());
        assertEquals("gold_ore", loaded.shipMiningState().orders().get("miner").preferredMaterialId());
        assertEquals(order.selectedDecision(), loaded.shipMiningState().orders().get("miner").selectedDecision());
        assertEquals(order.skippedDecision(), loaded.shipMiningState().orders().get("miner").skippedDecision());
        assertEquals(withLot.geologicalDeposits(), loaded.geologicalDeposits());
        assertNotEquals(first.id(), AsteroidBeltFrontier.nextLot(loaded, belt.id(), "empire").id());

        var lots = new ArrayList<GeologicalDeposit>();
        for (int index = 0; index < 500; index++) {
            var state = base.toBuilder().geologicalDeposits(lots).build();
            var next = AsteroidBeltFrontier.nextLot(state, belt.id(), "empire");
            assertNotNull(next);
            assertTrue(next.initialVolumeKg() <= 150_000, "Belt discoveries remain small finite lots");
            lots.add(next);
        }
        assertTrue(lots.stream().anyMatch(item -> item.materialId().equals("palladium")),
                "Repeated frontier exploration can uncover native precious metal");
        assertEquals(500, lots.stream().map(GeologicalDeposit::id).distinct().count());
    }

    @Test void solScenarioNaturalTagsHaveBoundedFiniteDeposits() throws Exception {
        var systems = DataModelLoader.loadSolarSystems();
        var natural = DataModelLoader.loadMaterials().stream().filter(Material::foundInNature)
                .map(Material::id).collect(java.util.stream.Collectors.toSet());
        var seeded = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(systems).build());
        int entries = 0;
        int singleVeins = 0;
        int multipleVeins = 0;
        for (var system : systems) for (var planet : system.planets()) {
            int[] result = auditBody(planet.id(), planet.resources(), natural, seeded.geologicalDeposits());
            entries += result[0]; singleVeins += result[1]; multipleVeins += result[2];
            for (var moon : planet.moons()) {
                result = auditBody(moon.id(), moon.resources(), natural, seeded.geologicalDeposits());
                entries += result[0]; singleVeins += result[1]; multipleVeins += result[2];
            }
        }
        assertTrue(entries > 100, "The Sol scenario should exercise a broad range of natural resource tags");
        assertTrue(multipleVeins > singleVeins, "Most tagged resources should have overlapping veins");
        assertEquals(seeded.geologicalDeposits(), GeologicalSurveySeeder.seed(seeded).geologicalDeposits());
    }

    private int[] auditBody(String body, List<String> resources, Set<String> natural,
                            List<GeologicalDeposit> deposits) {
        int entries = 0;
        int singleVeins = 0;
        int multipleVeins = 0;
        for (String material : resources.stream().distinct().toList()) {
            assertTrue(natural.contains(material), body + " resource tag is not a natural material: " + material);
            var veins = deposits.stream().filter(d -> d.planetId().equals(body) && d.materialId().equals(material)
                    && !d.artisanalOccurrence()).toList();
            assertTrue(veins.size() >= 1 && veins.size() <= 5, body + "/" + material + " has an invalid vein count");
            assertTrue(veins.stream().allMatch(d -> !d.isDiscovered() && Double.isFinite(d.remainingVolumeKg())
                    && d.remainingVolumeKg() > 0), body + "/" + material + " must start as finite hidden geology");
            if (veins.size() == 1) singleVeins++; else multipleVeins++;
            entries++;
        }
        return new int[]{entries, singleVeins, multipleVeins};
    }

    private GameState seededPlanet(String type) {
        var planet = new Planet("same-body", "Body", "", 1, 1, 1, 0, 10000, type, "none", false, 0,
                List.of("iron_ore"), List.of(), List.of());
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1, 1, "yellow", List.of(planet), List.of());
        return GeologicalSurveySeeder.seed(GameState.builder().solarSystems(List.of(system)).build());
    }
}
