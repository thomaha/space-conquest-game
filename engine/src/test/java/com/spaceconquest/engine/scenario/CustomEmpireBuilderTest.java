package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.economy.SystemEconomy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CustomEmpireBuilderTest {

    private CustomEmpireBuilder builder;

    @BeforeEach
    void setUp() {
        builder = new CustomEmpireBuilder();
    }

    @Test
    void testValidateProfileWithinBudget() {
        CustomEmpireProfile validProfile = new CustomEmpireProfile(
                "sol_dominion",
                "Sol Dominion",
                "#3498db",
                "INSIGNIA_CREST",
                CustomEmpireProfile.GOV_DEMOCRACY,
                "species_stellaris",
                "Homo Stellaris",
                CustomEmpireProfile.BIO_CARBON_HUMANOID,
                290.0,
                1.0,
                1.0,
                List.of(SpeciesTrait.TRAIT_INTELLIGENT, SpeciesTrait.TRAIT_RESILIENT), // 2 + 1 = 3 pts <= 5
                new IdeologicalEthics(1, 1, 1, 0), // 3 pts <= 3
                25000.0
        );

        assertTrue(builder.validateProfile(validProfile));
    }

    @Test
    void testRejectProfileOverTraitOrEthicsBudget() {
        // Over trait budget: 2 + 2 + 2 = 6 pts > 5
        CustomEmpireProfile overTraitProfile = new CustomEmpireProfile(
                "sol_dominion",
                "Sol Dominion",
                "#3498db",
                "INSIGNIA_CREST",
                CustomEmpireProfile.GOV_DEMOCRACY,
                "species_stellaris",
                "Homo Stellaris",
                CustomEmpireProfile.BIO_CARBON_HUMANOID,
                290.0,
                1.0,
                1.0,
                List.of(SpeciesTrait.TRAIT_INTELLIGENT, SpeciesTrait.TRAIT_INDUSTRIOUS, SpeciesTrait.TRAIT_RAPID_BREEDERS),
                new IdeologicalEthics(1, 0, 0, 0),
                25000.0
        );

        assertFalse(builder.validateProfile(overTraitProfile));

        // Over ethics budget: 2 + 2 = 4 pts > 3
        CustomEmpireProfile overEthicsProfile = new CustomEmpireProfile(
                "sol_dominion",
                "Sol Dominion",
                "#3498db",
                "INSIGNIA_CREST",
                CustomEmpireProfile.GOV_DEMOCRACY,
                "species_stellaris",
                "Homo Stellaris",
                CustomEmpireProfile.BIO_CARBON_HUMANOID,
                290.0,
                1.0,
                1.0,
                List.of(SpeciesTrait.TRAIT_INTELLIGENT),
                new IdeologicalEthics(2, 2, 0, 0),
                25000.0
        );

        assertFalse(builder.validateProfile(overEthicsProfile));
    }

    @Test
    void testBuildRaceAndEmpireGeneration() {
        CustomEmpireProfile profile = new CustomEmpireProfile(
                "lithovore_collective",
                "Crystalline Conclave",
                "#9b59b6",
                "INSIGNIA_CRYSTAL",
                CustomEmpireProfile.GOV_HIVE_MIND,
                "species_litho",
                "Silica Lithovore",
                CustomEmpireProfile.BIO_SILICON_LITHOVORE,
                350.0,
                2.0,
                1.5,
                List.of(SpeciesTrait.TRAIT_INDUSTRIOUS),
                new IdeologicalEthics(0, 1, 1, -1),
                50000.0
        );

        Race race = builder.buildRace(profile);
        assertNotNull(race);
        assertEquals("species_litho", race.id());
        assertEquals("Rock", race.nutrientType());
        assertEquals("Silicon", race.chemicalComposition());
        assertEquals("Hive mind", race.societyStructure());
        assertTrue(race.intelligence() >= 1.1);

        Empire empire = builder.buildEmpire(profile);
        assertNotNull(empire);
        assertEquals("lithovore_collective", empire.id());
        assertEquals("Hive Mind", empire.societyStructure());
        assertEquals(100000.0, empire.treasuryCredits());

        GameState baseState = new GameState();
        GameState updatedState = builder.applyToGameState(baseState, profile);

        assertNotNull(updatedState);
        assertTrue(updatedState.empires().stream().anyMatch(e -> e.id().equals("lithovore_collective")));
    }

    @Test
    void customEmpireTakesOverGeneratedStartingEmpireAndEconomy() {
        CustomEmpireProfile profile = CustomEmpireProfile.createDefault();
        Empire starting = new Empire("terran_confederation", "Terran Confederation", "human",
                "Individualist", 123456.0, 0.1, List.of("sol"), List.of(), java.util.Map.of(),
                List.of("tech_fission"), List.of("design_pioneer_scout"));
        GameState base = GameState.builder().empires(List.of(starting))
                .systemEconomies(List.of(SystemEconomy.createDefault("sol", starting.id(), 1_000_000)))
                .build();

        GameState updated = builder.applyToGameState(base, profile);

        assertEquals(1, updated.empires().size());
        assertEquals(List.of("sol"), updated.empires().getFirst().controlledSystemIds());
        assertEquals(123456.0 + profile.startingTreasuryBonus(), updated.empires().getFirst().treasuryCredits());
        assertEquals(profile.empireId(), updated.systemEconomies().getFirst().empireId());
        assertEquals(0.60, updated.systemEconomies().getFirst().householdServiceRequirementShare());
        assertEquals(0.35, updated.systemEconomies().getFirst().educationAllocation());
        assertEquals(0.30, updated.systemEconomies().getFirst().healthAndWelfareAllocation());
        assertEquals(0.10, updated.systemEconomies().getFirst().welfareAllocation());
        assertTrue(updated.empires().getFirst().unlockedTechIds().contains("tech_fission"));
    }

    @Test
    void customPlayerSetupPreservesAiTerritoryAndHomeworldAssets() throws java.io.IOException {
        GameState generated = new com.spaceconquest.engine.GalaxyGenerator().generateGameState(5, 2,
                com.spaceconquest.engine.GameStartScenario.PRE_SPACE_FLIGHT);

        GameState updated = builder.applyToGameState(generated, CustomEmpireProfile.createDefault());

        var aiEmpires = updated.empires().stream().filter(empire -> empire.id().startsWith("ai_empire_")).toList();
        assertEquals(2, aiEmpires.size());
        for (Empire ai : aiEmpires) {
            assertFalse(ai.controlledSystemIds().isEmpty(), ai.id());
            String homeSystemId = ai.controlledSystemIds().getFirst();
            var home = updated.solarSystems().stream().filter(system -> system.id().equals(homeSystemId))
                    .findFirst().orElseThrow();
            assertTrue(home.planets().stream().flatMap(planet -> planet.populations().stream())
                    .anyMatch(population -> ai.raceId().equals(population.raceId())), ai.id());
            assertTrue(updated.systemEconomies().stream().anyMatch(economy ->
                    ai.id().equals(economy.empireId()) && homeSystemId.equals(economy.systemId())), ai.id());
            var aiCorporations = updated.corporations().stream()
                    .filter(corporation -> ai.id().equals(corporation.empireId()))
                    .map(com.spaceconquest.engine.Corporation::id).collect(java.util.stream.Collectors.toSet());
            assertTrue(updated.industrialFacilities().stream().anyMatch(facility ->
                    (ai.id().equals(facility.ownerEntityId()) || aiCorporations.contains(facility.ownerEntityId()))
                            && home.planets().stream()
                            .anyMatch(planet -> planet.id().equals(facility.planetId()))), ai.id());
        }
        var player = updated.empires().stream().filter(empire -> empire.id().equals("custom_solar_alliance"))
                .findFirst().orElseThrow();
        assertTrue(updated.systemEconomies().stream().filter(economy -> player.id().equals(economy.empireId()))
                .allMatch(economy -> Math.abs(economy.householdServiceRequirementShare() - 0.60) < 1e-9));
        assertTrue(updated.systemEconomies().stream().filter(economy -> player.id().equals(economy.empireId()))
                .allMatch(economy -> Math.abs(economy.educationAllocation() - 0.35) < 1e-9
                        && Math.abs(economy.healthAndWelfareAllocation() - 0.30) < 1e-9
                        && Math.abs(economy.welfareAllocation() - 0.10) < 1e-9));
        var playerCorporations = updated.corporations().stream()
                .filter(corporation -> player.id().equals(corporation.empireId()))
                .map(com.spaceconquest.engine.Corporation::id).collect(java.util.stream.Collectors.toSet());
        var playerFacilities = updated.industrialFacilities().stream()
                .filter(facility -> player.id().equals(facility.ownerEntityId())
                        || playerCorporations.contains(facility.ownerEntityId())).toList();
        assertTrue(playerFacilities.stream().anyMatch(facility ->
                com.spaceconquest.engine.industry.IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())));
        assertTrue(playerFacilities.stream().anyMatch(facility ->
                com.spaceconquest.engine.industry.IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())));
    }
}
