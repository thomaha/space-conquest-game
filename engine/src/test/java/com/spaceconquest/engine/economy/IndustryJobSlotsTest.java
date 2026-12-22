package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.industry.IndustrialFacility;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IndustryJobSlotsTest {
    @Test
    void criticalInfrastructureReceivesPayrollPriority() {
        var factory = new IndustrialFacility("factory", "earth", "machinery_manufacturing", "corp",
                IndustrialFacility.PRIVATE_CORPORATE, 1, 10, "technician", false, 0);
        var generator = new IndustrialFacility("generator", "earth", "hydropower", "corp",
                IndustrialFacility.PRIVATE_CORPORATE, 1, 10, "technician", false, 0);
        var water = new IndustrialFacility("water", "earth", "industrial_surface_water_treatment", "corp",
                IndustrialFacility.PRIVATE_CORPORATE, 1, 10, "technician", false, 0);

        var ordered = IndustryJobSlots.prioritizeCriticalInfrastructure(List.of(factory, water, generator));

        assertEquals(List.of("generator", "water", "factory"),
                ordered.stream().map(IndustrialFacility::id).toList());
    }

    @Test
    void generatorPayrollUsesDemandAndDispatchPriority() {
        var plants = List.of(
                new PowerPlantPayrollPlan.PlantCapacity("solar", com.spaceconquest.engine.industry.PowerPlantCatalog.DispatchMode.PRIORITY, 100, 100_000),
                new PowerPlantPayrollPlan.PlantCapacity("firm", com.spaceconquest.engine.industry.PowerPlantCatalog.DispatchMode.FIRM, 100, 100_000),
                new PowerPlantPayrollPlan.PlantCapacity("hydro", com.spaceconquest.engine.industry.PowerPlantCatalog.DispatchMode.BALANCING, 100, 100_000));

        var workers = PowerPlantPayrollPlan.allocate(plants, 120_000);

        assertEquals(100, workers.get("solar"));
        assertEquals(20, workers.get("firm"));
        assertEquals(0, workers.get("hydro"));
    }
}
