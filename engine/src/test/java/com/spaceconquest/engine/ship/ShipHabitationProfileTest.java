package com.spaceconquest.engine.ship;

import org.junit.jupiter.api.Test;
import com.spaceconquest.engine.DataModelLoader;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShipHabitationProfileTest {
    @Test
    void lifeSupportComputerRequirementStaysAtItsDeclaredBaselineAcrossGrades() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(application -> List.of("ship_life_support_oxygen_production",
                        "ship_life_support_nitrogen_production", "ship_life_support_vacuum_production")
                        .contains(application.id())).toList();

        assertEquals(3, applications.size());
        for (var application : applications) for (var generation : application.development().generations()) {
            assertEquals(1, generation.productRequirements().get("electronic_computers"), application.id());
            assertTrue(generation.recipe().inputsKg().containsKey("electronic_computers"), application.id());
            assertFalse(generation.researchRequirements().containsKey("electronic_computers"), application.id());
            assertFalse(generation.constructionRequirements().containsKey("electronic_computers"), application.id());
        }
    }

    @Test
    void crewedCommandCapsuleProvidesItsDeclaredSealedAtmosphereCapacity() {
        for (int grade = 1; grade <= 10; grade++) {
            String id = grade == 1 ? "mod_crewed_command_capsule"
                    : "mod_crewed_command_capsule_l" + grade;
            var module = ShipApplicationProduction.technologyModule(id);
            var ship = new ShipDesign("crew-capsule-l" + grade, "Crew capsule", "owner",
                    ShipRole.EXPLORER, "steel", List.of(module.id()), "steel", 0,
                    module.dryMassKg(), 0, 0, 0, 1, 0, 0, true, false);

            assertEquals("oxygen", module.habitationAtmosphereProfileId(), id);
            assertEquals(2, module.habitationCapacityResidents(), id);
            assertEquals("oxygen", module.lifeSupportAtmosphereProfileId(), id);
            assertEquals(2, module.lifeSupportCapacityResidents(), id);
            assertEquals(Map.of("oxygen", 2L), ship.habitationCapacityByAtmosphereProfile(), id);
            assertEquals(Map.of("oxygen", 2L), ship.lifeSupportCapacityByAtmosphereProfile(), id);
            assertEquals(module.dryMassKg(), module.materialCostsKg().values().stream()
                    .mapToDouble(Double::doubleValue).sum(), 1e-9, id);
        }
    }

    @Test
    void passengerAccommodationIsSeparateAndHasMassBalancedProductionData() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream()).toList();
        for (String profile : List.of("oxygen", "nitrogen", "vacuum")) {
            String habitatId = profile.equals("oxygen") ? "mod_pressurized_accommodation"
                    : "mod_pressurized_accommodation_" + profile;
            String lifeSupportId = "mod_ship_life_support_" + profile;
            var habitat = ShipApplicationProduction.technologyModule(habitatId);
            var lifeSupport = ShipApplicationProduction.technologyModule(lifeSupportId);
            var design = new ShipDesign("habitat-" + profile, "Habitat ship", "owner",
                    ShipRole.CARGO_TRANSPORT, "steel", List.of(habitatId, lifeSupportId),
                    "steel", 0, habitat.dryMassKg() + lifeSupport.dryMassKg(), 0, 0,
                    0, 1, 0, 0, true, false);
            var accommodationApplication = applications.stream()
                    .filter(item -> item.shipModule() != null && item.shipModule().id().equals(habitatId))
                    .findFirst().orElseThrow();
            var lifeSupportApplication = applications.stream()
                    .filter(item -> item.shipModule() != null && item.shipModule().id().equals(lifeSupportId))
                    .findFirst().orElseThrow();

            assertEquals(profile, habitat.habitationAtmosphereProfileId());
            assertEquals(4, habitat.habitationCapacityResidents());
            assertEquals(profile, lifeSupport.lifeSupportAtmosphereProfileId());
            assertEquals(4, lifeSupport.lifeSupportCapacityResidents());
            assertEquals(Map.of(profile, 4L), design.habitationCapacityByAtmosphereProfile());
            assertEquals(Map.of(profile, 4L), design.lifeSupportCapacityByAtmosphereProfile());
            assertEquals(habitat.dryMassKg(), accommodationApplication.productionRecipe()
                    .inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
            assertEquals(habitat.dryMassKg(), accommodationApplication.productionRecipe()
                    .outputsKg().get(habitatId), 1e-9);
            assertEquals(lifeSupport.dryMassKg(), lifeSupportApplication.productionRecipe()
                    .inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
            assertEquals(lifeSupport.dryMassKg(), lifeSupportApplication.productionRecipe()
                    .outputsKg().get(lifeSupportId), 1e-9);
        }
    }

    @Test
    void largeShipSectionsSupportHundredsPerAtmosphereProfile() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream()).toList();
        for (String profile : List.of("oxygen", "nitrogen", "vacuum")) {
            String suffix = profile.equals("oxygen") ? "" : "_" + profile;
            String habitatId = "mod_large_ship_accommodation" + suffix;
            String lifeSupportId = "mod_large_ship_life_support" + suffix;
            var habitat = ShipApplicationProduction.technologyModule(habitatId);
            var lifeSupport = ShipApplicationProduction.technologyModule(lifeSupportId);
            var design = new ShipDesign("large-habitat-" + profile, "Large habitat ship", "owner",
                    ShipRole.CARGO_TRANSPORT, "steel", List.of(habitatId, lifeSupportId),
                    "steel", 0, habitat.dryMassKg() + lifeSupport.dryMassKg(), 0, 0,
                    0, 1, 0, 0, true, false);
            var habitatApplication = applications.stream().filter(item -> item.shipModule() != null
                    && item.shipModule().id().equals(habitatId)).findFirst().orElseThrow();
            var supportApplication = applications.stream().filter(item -> item.shipModule() != null
                    && item.shipModule().id().equals(lifeSupportId)).findFirst().orElseThrow();

            assertEquals(250, habitat.habitationCapacityResidents());
            assertEquals(250, lifeSupport.lifeSupportCapacityResidents());
            assertEquals(Map.of(profile, 250L), design.habitationCapacityByAtmosphereProfile());
            assertEquals(Map.of(profile, 250L), design.lifeSupportCapacityByAtmosphereProfile());
            assertEquals(habitat.dryMassKg(), habitatApplication.productionRecipe().inputsKg().values()
                    .stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
            assertEquals(lifeSupport.dryMassKg(), supportApplication.productionRecipe().inputsKg().values()
                    .stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        }
    }
}
