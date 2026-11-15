package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.Race;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResidentialHousingCoverageTest {
    @Test
    void ordinaryHousingCountsAsBasicInCompatibleAtmosphereButNotAsRequiredShelterElsewhere() throws Exception {
        Race human = DataModelLoader.loadRaces().stream().filter(race -> race.id().equals("human")).findFirst().orElseThrow();
        var housing = new ResidentialHousing(0, 100, 100, Map.of(), com.spaceconquest.engine.industry.OreInventory.empty());
        var population = List.of(new Population("human", Map.of(25, 100L)));
        var races = Map.of(human.id(), human);

        var compatible = ResidentialHousingCoverage.evaluate(housing, "nitrogen_oxygen", population, races).get("human");
        var incompatible = ResidentialHousingCoverage.evaluate(housing, "none", population, races).get("human");

        assertEquals(1, compatible.basicGood());
        assertTrue(!compatible.artificialAtmosphereRequired());
        assertTrue(incompatible.artificialAtmosphereRequired());
        assertEquals(0, incompatible.requiredGood());
    }

    @Test
    void compatibleHousingShortageIsBasicCoverageAndDoesNotEraseCapacity() throws Exception {
        Race human = DataModelLoader.loadRaces().stream().filter(race -> race.id().equals("human")).findFirst().orElseThrow();
        var housing = new ResidentialHousing(0, 40, 40, Map.of(), com.spaceconquest.engine.industry.OreInventory.empty());
        var population = List.of(new Population("human", Map.of(25, 100L)));
        var coverage = ResidentialHousingCoverage.evaluate(housing, "nitrogen_oxygen", population,
                Map.of(human.id(), human)).get("human");

        assertEquals(0.4, coverage.basicGood(), 1e-9);
        assertEquals(40, housing.capacityResidents());
    }

    @Test
    void missingRequiredHousingLowersEssentialCoverageWithoutTreatingItAsFoodOrWaterMortality() {
        var needs = HouseholdSubsistence.healthy().assess(1, Map.of(), Map.of())
                .withRequiredHousingCoverage(0.25);

        assertEquals(0.25, needs.otherEssentialCoverage());
        assertEquals(1, needs.foodCoverage());
        assertEquals(1, needs.waterCoverage());
        assertEquals(0, needs.settleMortality(1, 100).deathsToday());
    }

    @Test
    void artificialHousingOnlyCoversItsDeclaredBreathingProfile() throws Exception {
        var races = DataModelLoader.loadRaces().stream().collect(java.util.stream.Collectors.toMap(Race::id, race -> race));
        var oxygenHousing = new ResidentialHousing(-1, 100, 0,
                Map.of("oxygen_atmosphere_surface_housing", 100L), Map.of(),
                com.spaceconquest.engine.industry.OreInventory.empty(),
                com.spaceconquest.engine.industry.OreInventory.empty(),
                com.spaceconquest.engine.industry.OreInventory.empty(), Map.of());
        var people = List.of(new Population("human", Map.of(25, 100L)));
        var oxygenCoverage = ResidentialHousingCoverage.evaluate(oxygenHousing, "none", people, races).get("human");
        var nitrogenCoverage = ResidentialHousingCoverage.evaluate(oxygenHousing, "none",
                List.of(new Population("ammonia_entity", Map.of(25, 100L))), races).get("ammonia_entity");
        var vacuumHousing = new ResidentialHousing(-1, 100, 0,
                Map.of("vacuum_profile_surface_housing", 100L), Map.of(),
                com.spaceconquest.engine.industry.OreInventory.empty(),
                com.spaceconquest.engine.industry.OreInventory.empty(),
                com.spaceconquest.engine.industry.OreInventory.empty(), Map.of());
        var vacuumCoverage = ResidentialHousingCoverage.evaluate(vacuumHousing, "nitrogen_oxygen",
                List.of(new Population("silicon_core", Map.of(25, 100L))), races).get("silicon_core");

        assertEquals(1, oxygenCoverage.requiredGood());
        assertEquals(0, nitrogenCoverage.requiredGood());
        assertEquals(1, vacuumCoverage.requiredGood());
    }

    @Test
    void orbitalResidentsAlwaysNeedTheirOwnSealedAtmosphereProfile() throws Exception {
        var races = DataModelLoader.loadRaces().stream().collect(java.util.stream.Collectors.toMap(Race::id, race -> race));
        var people = List.of(new Population("human", Map.of(25, 100L)),
                new Population("silicon_core", Map.of(25, 100L)));
        var coverage = ResidentialHousingCoverage.evaluateEnclosed(Map.of("oxygen", 80L, "vacuum", 100L),
                people, races);

        assertTrue(coverage.get("human").artificialAtmosphereRequired());
        assertEquals(0.8, coverage.get("human").requiredGood(), 1e-9);
        assertTrue(coverage.get("silicon_core").artificialAtmosphereRequired());
        assertEquals(1, coverage.get("silicon_core").requiredGood());
    }
}
