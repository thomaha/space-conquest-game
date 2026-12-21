package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OrbitalIronSteelGenerationTest {
    private static final List<String> APPLICATIONS = List.of("orbital_coal_direct_reduced_iron",
            "orbital_electric_arc_steelmaking");

    @Test void orbitalIronAndSteelGenerationsTwoThroughTenBalanceAssaysAndPowerCapacity() throws Exception {
        for (String applicationId : APPLICATIONS) {
            for (int level = 2; level <= 10; level++) {
                var recipe = DevelopmentKnowledge.definition(applicationId).generation(level).recipe();
                var outputElements = recipe.assayProcess().outputs(recipe,
                        OreAssay.standard(recipe.assayProcess().feedstock()));
                double inputMass = recipe.inputSources().stream().mapToDouble(ProcessInput::kgPerBatch).sum();
                double outputMass = outputElements.values().stream().flatMap(elements -> elements.values().stream())
                        .mapToDouble(Double::doubleValue).sum();
                double workCapacity = recipe.work().equipment().workUnitsPerDay() / recipe.work().workPerBatch();
                double timeCapacity = 1 / recipe.work().minimumProcessingDays();
                double batchesPerDay = Math.min(workCapacity, timeCapacity);
                assertEquals(inputMass, outputMass, 1e-4, applicationId + " level " + level);
                assertTrue(batchesPerDay >= 1, applicationId + " level " + level);
                assertEquals(recipe.work().energyKwhPerBatch() * batchesPerDay / 24, recipe.powerDrawKw(), 1e-4,
                        applicationId + " level " + level);
            }
        }
    }

    @Test void orbitalIronAndSteelProductsRetainTheirFeedAssays() throws Exception {
        var dri = DevelopmentKnowledge.definition("orbital_coal_direct_reduced_iron").generation(10).recipe();
        var standardDri = dri.assayProcess().outputs(dri, OreAssay.standard("iron_ore"));
        var richOreDri = dri.assayProcess().outputs(dri, new OreAssay(Map.of("Fe", 80.0, "Si", 10.0, "O", 10.0)));
        assertTrue(richOreDri.get("direct_reduced_iron").get("Fe") > standardDri.get("direct_reduced_iron").get("Fe"));

        var eaf = DevelopmentKnowledge.definition("orbital_electric_arc_steelmaking").generation(10).recipe();
        var standardSteel = eaf.assayProcess().outputs(eaf, OreAssay.standard("direct_reduced_iron"));
        var richDriSteel = eaf.assayProcess().outputs(eaf, new OreAssay(Map.of("Fe", 99.0, "C", 1.0)));
        assertTrue(richDriSteel.get("crude_steel").get("Fe") > standardSteel.get("crude_steel").get("Fe"));
    }

    @Test void orbitalSteelAndArmorPlateKeepTheirAssaysAcrossGradedStock() throws Exception {
        var rolling = DevelopmentKnowledge.definition("orbital_steel_casting_rolling").generation(1).recipe();
        var richSteel = rolling.assayProcess().outputs(rolling, new OreAssay(Map.of("Fe", 96.0, "C", 4.0)));
        assertEquals(1_000_000.0, richSteel.get("steel").values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        assertEquals(35_000.0, richSteel.get("steel_scrap").values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        assertEquals(5_000.0, richSteel.get("iron_oxide_dust").values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        assertEquals(96.0, 100 * richSteel.get("steel").get("Fe")
                / richSteel.get("steel").values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);

        var forming = DevelopmentKnowledge.definition("steel_armor_plate_forming");
        for (int level = 1; level <= 10; level++) {
            var recipe = forming.generation(level).recipe();
            String plate = level == 1 ? "steel_armor_plate" : "steel_armor_plate_l" + level;
            var outputs = recipe.assayProcess().outputs(recipe, new OreAssay(Map.of("Fe", 96.0, "C", 4.0)));
            double plateMass = outputs.get(plate).values().stream().mapToDouble(Double::doubleValue).sum();
            assertEquals(1000.0, plateMass, 1e-6, "plate mass at grade " + level);
            assertEquals(96.0, 100 * outputs.get(plate).get("Fe") / plateMass, 1e-9,
                    "iron assay at grade " + level);
            assertEquals(50.0, outputs.get("steel_scrap").values().stream()
                    .mapToDouble(Double::doubleValue).sum(), 1e-6, "scrap mass at grade " + level);
        }
    }
}
