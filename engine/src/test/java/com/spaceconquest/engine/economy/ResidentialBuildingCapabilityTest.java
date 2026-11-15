package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.DataModelLoader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ResidentialBuildingCapabilityTest {
    @Test
    void conventionalHousingIsResearchableAndUsesTimberInItsDeclaredConstructionBill() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(candidate -> candidate.id().equals("conventional_surface_housing"))
                .findFirst().orElseThrow();
        var capability = application.residentialBuildingCapability();

        assertNotNull(capability);
        assertEquals(100, capability.capacityResidents());
        assertEquals(250000, capability.requiredWorkHours());
        assertEquals(800, capability.constructionWorkHoursPerDay());
        assertFalse(capability.providesArtificialAtmosphere());
        var timberOption = capability.materialOption("timber_frame");
        var concreteOption = capability.materialOption("reinforced_concrete");
        assertEquals(250000, timberOption.materialsKg().get("sawn_timber"));
        assertFalse(concreteOption.materialsKg().containsKey("sawn_timber"));
        assertTrue(capability.permitsGravity(9.81));
        assertFalse(capability.permitsGravity(0.1));
        var materialIds = DataModelLoader.loadMaterials().stream().map(material -> material.id()).collect(java.util.stream.Collectors.toSet());
        assertTrue(capability.constructionMaterialOptions().stream().flatMap(option -> option.materialsKg().keySet().stream())
                .allMatch(materialIds::contains));
    }

    @Test
    void capabilityRejectsEmptyBillsAndInvalidGravityRanges() {
        assertThrows(IllegalArgumentException.class,
                () -> new ResidentialBuildingCapability(100, 1000, 100, "timber",
                        java.util.List.of(), 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> new ResidentialBuildingCapability(100, 1000, 100, "timber",
                        java.util.List.of(new com.spaceconquest.engine.industry.MaterialBillOption("timber",
                                java.util.Map.of("sawn_timber", 1.0))), 10, 0));
    }

    @Test
    void atmosphericHousingApplicationsCoverEveryRaceProfileThatNeedsBreathingGas() throws Exception {
        var raceProfiles = DataModelLoader.loadRaces().stream()
                .map(com.spaceconquest.engine.RespirationPolicy.load()::profileIdForRace)
                .collect(java.util.stream.Collectors.toSet());
        var housingProfiles = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .map(application -> application.residentialBuildingCapability())
                .filter(java.util.Objects::nonNull)
                .map(ResidentialBuildingCapability::artificialAtmosphereProfileId)
                .filter(profileId -> !profileId.isBlank())
                .collect(java.util.stream.Collectors.toSet());

        assertEquals(raceProfiles, housingProfiles);
    }
}
