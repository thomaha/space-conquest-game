package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.technology.ApplicationProduction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ColonizationModuleDataTest {
    @Test
    void moduleIsAnApplicationProducedShipComponentWithMassBalancedRecipe() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(value -> value.id().equals("planetary_colonization_module_production"))
                .findFirst().orElseThrow();
        var module = application.shipModule();

        assertNotNull(module);
        assertEquals("mod_planetary_colonization", module.id());
        assertTrue(module.operationalStats().getOrDefault("colonizationCapacity", 0.0) > 0);
        assertEquals(module.dryMassKg(), application.productionRecipe().outputsKg().get(module.id()), 1e-6);
        assertEquals(module.dryMassKg(), application.productionRecipe().inputsKg().values().stream()
                .mapToDouble(Double::doubleValue).sum(), 1e-6);
        assertNotNull(ShipApplicationProduction.technologyModule(module.id()));
        assertEquals(application.id(), ShipApplicationProduction.applicationId(module.id()));

        var prerequisites = new Empire("owner", "Owner", "human", "", 0, 0,
                java.util.List.of(), java.util.List.of(), java.util.Map.of(),
                java.util.List.of("rocketry", "rocket_structural_materials"), java.util.List.of());
        assertFalse(ApplicationProduction.isAvailable(prerequisites, application.id()));
        var researched = new Empire(prerequisites.id(), prerequisites.name(), prerequisites.raceId(),
                prerequisites.societyStructure(), prerequisites.treasuryCredits(), prerequisites.corporateTaxRate(),
                prerequisites.controlledSystemIds(), prerequisites.ministries(), prerequisites.systemGovernorAssignments(),
                java.util.List.of("rocketry", "rocket_structural_materials", "planetary_colonization", application.id()),
                prerequisites.activeShipDesignIds());
        assertTrue(ApplicationProduction.isAvailable(researched, application.id()));
    }
}
