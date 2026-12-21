package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.GameState;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FacilityMaintenancePolicyTest {
    @Test
    void standaloneConstructionMaterialsUseTheConfiguredReplacementFraction() {
        var installed = Map.of("steel", 10_000.0, "refined_copper", 2_000.0,
                "photovoltaic_panel_stock", 100_000.0, "electronics", 35.0);

        var daily = ConstructionMaterialMaintenance.dailyReplacementRequirements(installed);

        assertEquals(installed.size(), daily.size());
        installed.forEach((material, massKg) -> assertEquals(massKg * ConstructionMaterialMaintenance.annualReplacementFraction() / ConstructionMaterialMaintenance.daysPerYear(),
                daily.get(material), 1e-9));
    }

    @Test
    void legacyFacilityMaintenanceUsesItsConstructionBillPerMaterial() {
        var facility = new IndustrialFacility("solar", "earth", "solar_power", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0);
        var construction = ConstructionMaterialCatalog.facility(GameState.builder().build(), facility, 1);

        var daily = FacilityMaintenancePolicy.dailyMaterialRequirements(GameState.builder().build(), facility);

        construction.forEach((material, massKg) -> assertEquals(massKg * ConstructionMaterialMaintenance.structuralAnnualReplacementFraction() / ConstructionMaterialMaintenance.daysPerYear(),
                daily.get(material), 1e-9));
        var equipment = com.spaceconquest.engine.technology.DevelopmentKnowledge
                .definition(facility.applicationId()).generation(1).size(1).equipment();
        assertTrue(!equipment.isEmpty(), "the solar plant generation defines its installed machinery");
        for (var required : equipment) {
            var material = MaterialGradePolicy.catalog().stream().filter(candidate -> candidate.equipment() != null
                            && required.type().equals(candidate.equipment().type())
                            && candidate.equipment().level() >= required.minimumLevel())
                    .min(java.util.Comparator.comparingInt(candidate -> candidate.equipment().level())).orElseThrow();
            double installedKg = required.quantityKg() * facility.tier()
                    * ConstructionMaterialCatalog.installedLines(facility);
            assertEquals(installedKg * ConstructionMaterialMaintenance.equipmentAnnualReplacementFraction()
                            / ConstructionMaterialMaintenance.daysPerYear(), daily.get(material.id()), 1e-9);
        }
        assertEquals(construction.size() + equipment.size(), daily.size());
    }

    @Test
    void legacyIndustryAlsoMaintainsItsApplicationDefinedInstalledMachineTools() {
        var state = GameState.builder().build();
        var facility = new IndustrialFacility("steelworks", "earth", "steel_casting_rolling", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 1_000, "industrial_worker", false, 0);
        var generation = com.spaceconquest.engine.technology.DevelopmentKnowledge
                .definition(facility.applicationId()).generation(1);
        var toolRequirement = generation.size(1).equipment().stream()
                .filter(need -> need.type().equals("metalworking")).findFirst().orElseThrow();
        var toolMaterial = MaterialGradePolicy.catalog().stream()
                .filter(material -> material.equipment() != null
                        && material.equipment().type().equals(toolRequirement.type())
                        && material.equipment().level() >= toolRequirement.minimumLevel())
                .min(java.util.Comparator.comparingInt(material -> material.equipment().level()))
                .orElseThrow();

        var daily = FacilityMaintenancePolicy.dailyMaterialRequirements(state, facility);

        assertEquals(toolRequirement.quantityKg() * ConstructionMaterialMaintenance.equipmentAnnualReplacementFraction()
                        / ConstructionMaterialMaintenance.daysPerYear(),
                daily.get(toolMaterial.id()), 1e-9);
    }

    @Test
    void developedFacilityIncludesConstructionMaterialsAndInstalledMachinery() {
        var installation = new FactoryInstallation(3, 2,
                java.util.List.of(new FactoryInstallation.Machine("machine_tools_l3", "MACHINING", 3, 600)),
                java.util.List.of(), Map.of("steel", 2_000.0, "refined_copper", 400.0),
                Map.of(), Map.of(), Map.of(), Map.of(), java.util.List.of());
        var equipment = new ProductionEquipment("developed", "PROCESSING", 100, 10,
                "industrial_worker", 0, 1, 1, installation);
        var facility = new IndustrialFacility("developed", "earth", "electronics", "owner",
                IndustrialFacility.PRIVATE_CORPORATE, 1, 10, "industrial_worker", false, 0, equipment);

        var daily = FacilityMaintenancePolicy.dailyMaterialRequirements(GameState.builder().build(), facility);

        assertEquals(2_000 * ConstructionMaterialMaintenance.structuralAnnualReplacementFraction() / ConstructionMaterialMaintenance.daysPerYear(), daily.get("steel"), 1e-9);
        assertEquals(400 * ConstructionMaterialMaintenance.structuralAnnualReplacementFraction() / ConstructionMaterialMaintenance.daysPerYear(), daily.get("refined_copper"), 1e-9);
        assertEquals(600 * ConstructionMaterialMaintenance.equipmentAnnualReplacementFraction()
                / ConstructionMaterialMaintenance.daysPerYear(), daily.get("machine_tools_l3"), 1e-9);
    }

    @Test
    void shellAndMachineryUseTheirSeparateAnnualReplacementRates() {
        double daysPerYear = ConstructionMaterialMaintenance.daysPerYear();
        var shell = ConstructionMaterialMaintenance.dailyStructuralReplacementRequirements(
                Map.of("refined_iron", 20_000_000.0));
        var machinery = ConstructionMaterialMaintenance.dailyEquipmentReplacementRequirements(
                Map.of("metalworking_tools", 15_000_000.0));

        assertEquals(200_000.0 / daysPerYear, shell.get("refined_iron"), 1e-9);
        assertEquals(750_000.0 / daysPerYear, machinery.get("metalworking_tools"), 1e-9);
    }

    @Test
    void operatingFacilityUsesTheActualConstructionBillOfItsPhysicalElevator() {
        var materials = Map.of("refined_iron", 8_000.0, "refined_copper", 1_500.0);
        var elevator = new com.spaceconquest.engine.macrostructure.SpaceElevator("elevator-earth", "earth",
                "owner", 20_000, 0.9, 100, true, materials);
        var facility = new IndustrialFacility(elevator.id(), elevator.planetId(), "SPACE_ELEVATOR", elevator.ownerEntityId(),
                IndustrialFacility.PUBLIC_STATE, 1, 10, "technician", false, 0);
        var state = GameState.builder().spaceElevators(java.util.List.of(elevator)).build();

        var daily = FacilityMaintenancePolicy.dailyMaterialRequirements(state, facility);

        assertEquals(materials.keySet(), daily.keySet());
        materials.forEach((material, massKg) -> assertEquals(massKg * ConstructionMaterialMaintenance.structuralAnnualReplacementFraction() / ConstructionMaterialMaintenance.daysPerYear(),
                daily.get(material), 1e-9));
    }
}
