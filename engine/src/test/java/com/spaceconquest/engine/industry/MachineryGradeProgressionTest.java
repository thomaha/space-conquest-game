package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.MarketOrder;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MachineryGradeProgressionTest {
    @Test
    void machineryHasTenMassBalancedGradesWithoutComputerInputs() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(candidate -> candidate.id().equals("machinery_manufacturing"))
                .findFirst().orElseThrow();
        var materials = DataModelLoader.loadMaterials();

        assertEquals(10, application.development().generations().size());
        assertMagnetOptions(application.productionRecipe());
        for (int grade = 1; grade <= 10; grade++) {
            String productId = grade == 1 ? "machinery" : "machinery_l" + grade;
            var generation = application.development().generation(grade);
            var recipe = generation.recipe();

            assertMagnetOptions(recipe);

            assertEquals(250000, recipe.outputsKg().get(productId), 1e-9);
            assertEquals(30000, recipe.outputsKg().get("machinery_scrap"), 1e-9);
            assertEquals(280000, recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
            assertEquals(650, recipe.workersPerBatch());
            assertEquals(450000, recipe.work().energyKwhPerBatch());
            assertFalse(recipe.inputsKg().keySet().stream().anyMatch(id -> id.startsWith("electronic_computers")));
            assertEquals(grade - 1, generation.equipment().getFirst().minimumLevel());
            assertEquals(grade, MaterialGradePolicy.minimumGrade(productId, materials));
            if (grade < 10) {
                var qualifying = MaterialGradePolicy.qualifyingMaterialIds(productId, materials);
                assertEquals(productId, qualifying.getFirst());
                assertEquals("machinery_l10", qualifying.getLast());
            }
        }
    }

    @Test
    void generalMachineryGradesHaveLowerMaterialAndEnergyCostPerKgThanMachineTools() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(candidate -> candidate.id().equals("machinery_manufacturing"))
                .findFirst().orElseThrow();
        var machineTools = IndustryRecipeCatalog.find("machine_tool_manufacturing");

        assertLowerCostAndEnergyPerKg(application.productionRecipe(), machineTools);
        for (int grade = 1; grade <= 10; grade++) {
            assertLowerCostAndEnergyPerKg(application.development().generation(grade).recipe(), machineTools);
        }
    }

    @Test
    void baselineMachineToolLaborMatchesGlobalOutputAndWorkforceReference() {
        var recipe = IndustryRecipeCatalog.find("machine_tool_manufacturing");
        double annualTonnesPerWorker = recipe.outputsKg().get("metalworking_tools_l1")
                * 365.0 / recipe.workersPerBatch() / 1000.0;

        assertEquals(2000, recipe.workersPerBatch());
        assertEquals(2000, recipe.work().equipment().referenceCrew());
        assertEquals(3.65, annualTonnesPerWorker, 1e-9);
    }

    private void assertLowerCostAndEnergyPerKg(IndustryRecipeCatalog.Recipe machinery,
                                                IndustryRecipeCatalog.Recipe machineTools) {
        assertTrue(referenceMaterialCostPerOutputKg(machinery)
                < referenceMaterialCostPerOutputKg(machineTools) * 0.75);
        assertTrue(machinery.work().energyKwhPerBatch() / outputMassKg(machinery)
                < machineTools.work().energyKwhPerBatch() / outputMassKg(machineTools));
    }

    private double referenceMaterialCostPerOutputKg(IndustryRecipeCatalog.Recipe recipe) {
        double inputCost = recipe.inputsKg().entrySet().stream()
                .mapToDouble(input -> input.getValue()
                        * com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(input.getKey()))
                .sum();
        return inputCost / outputMassKg(recipe);
    }

    private double outputMassKg(IndustryRecipeCatalog.Recipe recipe) {
        return recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
    }

    private void assertMagnetOptions(IndustryRecipeCatalog.Recipe recipe) {
        assertEquals("magnet_free", recipe.defaultInputOptionId());
        assertEquals(3, recipe.inputOptions().size());
        var ferrite = recipe.inputOptions().stream()
                .filter(option -> option.id().equals("ferrite_motor_drive")).findFirst().orElseThrow();
        var ndfeb = recipe.inputOptions().stream()
                .filter(option -> option.id().equals("ndfeb_motor_drive")).findFirst().orElseThrow();
        assertEquals(280000, ferrite.materialsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertEquals(280000, ndfeb.materialsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertEquals(1500, ferrite.materialsKg().get("ferrite_magnets"), 1e-9);
        assertEquals(250, ndfeb.materialsKg().get("ndfeb_magnets"), 1e-9);
        String outputId = recipe.outputsKg().keySet().stream().filter(id -> !id.equals("machinery_scrap")).findFirst().orElseThrow();
        var ferriteAssay = ferrite.outputAssays().get(outputId);
        var ndfebAssay = ndfeb.outputAssays().get(outputId);
        assertTrue(ferriteAssay.containsKey("Ba"));
        assertTrue(ndfebAssay.containsKey("Nd"));
        assertEquals(100, ferriteAssay.values().stream().mapToDouble(Double::doubleValue).sum(), 1e-8);
        assertEquals(100, ndfebAssay.values().stream().mapToDouble(Double::doubleValue).sum(), 1e-8);
    }

    @Test
    void localStockCanSelectFerriteDriveMachineryWithoutForcingMagnetsOnAllMachinery() {
        var recipe = IndustryRecipeCatalog.find("machinery_manufacturing");
        var ferrite = recipe.inputOptions().stream()
                .filter(option -> option.id().equals("ferrite_motor_drive")).findFirst().orElseThrow();
        var stock = new HashMap<String, MarketOrder>();
        ferrite.materialsKg().forEach((id, amount) ->
                stock.put(id, new MarketOrder(id, amount, 0, 1, 0)));
        var hub = new CommercialHub("local", "earth", 0, 1000, 1000, 10, stock);

        var selected = IndustryRecipeCatalog.selectAvailableInputOption(recipe, hub);

        assertEquals(ferrite.materialsKg(), selected.inputsKg());
        assertTrue(selected.outputAssays().get("machinery").massPercent().containsKey("Ba"));
        assertEquals("magnet_free", recipe.defaultInputOptionId());
    }
}
