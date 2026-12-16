package com.spaceconquest.engine.industry;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FacilityMaintenanceRecoveryTest {
    @Test
    void recoversOnlyCoveredAndFundedReplacementMaterials() {
        var recovered = FacilityMaintenanceRecovery.recoveredKg(installation(),
                Map.of("steel", 10.0, "metalworking_tools_l0", 5.0, "refined_copper", 8.0),
                Map.of("steel", 0.5, "metalworking_tools_l0", 0.8, "refined_copper", 1.0), 0.5);

        assertEquals(4.0, recovered.get("steel_scrap"));
        assertEquals(0, recovered.getOrDefault("copper_scrap", 0.0));
    }

    @Test
    void producesNoRecoveryWhenReplacementIsNotFunded() {
        var recovered = FacilityMaintenanceRecovery.recoveredKg(installation(),
                Map.of("steel", 10.0, "metalworking_tools_l0", 5.0),
                Map.of("steel", 1.0, "metalworking_tools_l0", 1.0), 0.0);

        assertTrue(recovered.isEmpty());
    }

    @Test
    void producesNoRecoveryWhenMaterialCoverageIsZero() {
        var recovered = FacilityMaintenanceRecovery.recoveredKg(installation(),
                Map.of("steel", 10.0, "metalworking_tools_l0", 5.0),
                Map.of("steel", 0.0, "metalworking_tools_l0", 0.0), 1.0);

        assertTrue(recovered.isEmpty());
    }

    private FactoryInstallation installation() {
        return new FactoryInstallation(1, 1,
                List.of(new FactoryInstallation.Machine("metalworking_tools_l0", "metalworking", 0, 500,
                        Map.of("steel_scrap", 1.0))), List.of(),
                Map.of("steel", 1_000.0),
                Map.of("steel", Map.of("steel_scrap", 0.92)), Map.of(), Map.of(), Map.of(), List.of());
    }
}
