package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.TechnicalApplication;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Data-driven audit of application-defined ship and combat component factory coverage. */
class ShipModuleProductionAuditTest {
    private record Component(String id, Map<String, Double> bill, ShipModule capability, String family) {}
    private record Finding(String applicationId, String moduleId, String family, double dryMassKg,
                           double billKg, boolean inventoryMaterial, String recipeStatus, String moduleGrade,
                           List<String> issues) {}

    @Test void applicationDefinedShipModulesResolveToTheirResearchApplications() throws Exception {
        var expected = new java.util.HashMap<String, String>();
        for (var application : DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream()).toList()) {
            application.shipComponentMaterialsKg().keySet().forEach(id -> expected.put(id, application.id()));
            if (application.shipModule() != null) expected.put(application.shipModule().id(), application.id());
            if (application.combatModule() != null) expected.put(application.combatModule().id(), application.id());
            if (application.miningModule() != null) expected.put(application.miningModule().id(), application.id());
            if (application.shipDriveCapability() != null)
                expected.put(application.shipDriveCapability().moduleId(), application.id());
        }
        var mismatches = expected.entrySet().stream().filter(entry ->
                !entry.getValue().equals(ShipApplicationProduction.applicationId(entry.getKey())))
                .map(entry -> entry.getKey() + " -> " + ShipApplicationProduction.applicationId(entry.getKey())
                        + " (expected " + entry.getValue() + ")").toList();

        assertTrue(mismatches.isEmpty(), "Application-defined ship modules have incomplete salvage provenance: " + mismatches);
    }

    @Test void supportModuleCapabilitiesBillsAndResearchGatesAreApplicationData() throws Exception {
        var moduleIds = List.of(ShipComponentCatalog.CHEMICAL_GENERATOR_ID, ShipComponentCatalog.GENERATOR_TANK_ID,
                ShipComponentCatalog.REACTOR_TANK_ID, ChemicalFreighterCatalog.MAIN_TANK, ShipRepairModuleCatalog.WORKSHOP);
        var materialIds = DataModelLoader.loadMaterials().stream().map(material -> material.id())
                .collect(java.util.stream.Collectors.toSet());
        for (String id : moduleIds) {
            var module = ShipComponentCatalog.module(id);
            assertNotNull(module, id);
            assertNotNull(ShipApplicationProduction.applicationId(id), id);
            assertEquals(module.dryMassKg(), module.materialCostsKg().values().stream()
                    .mapToDouble(Double::doubleValue).sum(), 1e-6, id);
            assertTrue(materialIds.containsAll(module.materialCostsKg().keySet()), id);
        }
        assertEquals(500, ShipComponentCatalog.module(ShipComponentCatalog.CHEMICAL_GENERATOR_ID).powerOutputKw(), 1e-6);
        assertEquals(15000, ShipComponentCatalog.module(ShipComponentCatalog.GENERATOR_TANK_ID)
                .operationalStats().get("generatorTankKg"), 1e-6);
        assertEquals(100, ShipComponentCatalog.module(ShipComponentCatalog.REACTOR_TANK_ID)
                .operationalStats().get("reactorTankKg"), 1e-6);
        assertEquals(120000, ChemicalFreighterCatalog.module(ChemicalFreighterCatalog.MAIN_TANK)
                .operationalStats().get("fuelCapacityKg"), 1e-6);
        assertEquals(List.of("electricity", "industrial_production", "robotics"),
                ShipApplicationProduction.moduleRequiredTechnologies(ShipRepairModuleCatalog.WORKSHOP));
    }

    @Test void supportModulesHaveMassBalancedGenericFactoryRecipes() throws Exception {
        var expectedApplications = Map.ofEntries(
                Map.entry("mod_bulk_liquid_supply_tank", "fleet_liquid_supply_storage"),
                Map.entry("mod_bulk_cryogenic_supply_tank", "fleet_cryogenic_supply_storage"),
                Map.entry("mod_supply_reactor_magazine", "fleet_reactor_fuel_storage"),
                Map.entry("mod_fleet_supply_pump", "fleet_supply_transfer_pump"),
                Map.entry("mod_supply_service_hold", "fleet_supply_service_hold"),
                Map.entry(ShipComponentCatalog.CHEMICAL_GENERATOR_ID, "ship_chemical_auxiliary_generator"),
                Map.entry(ShipComponentCatalog.GENERATOR_TANK_ID, "ship_generator_reserve_tank"),
                Map.entry(ShipComponentCatalog.REACTOR_TANK_ID, "ship_reactor_fuel_tank"),
                Map.entry(ChemicalFreighterCatalog.MAIN_TANK, "long_range_rocket_propellant_tank"),
                Map.entry(ShipRepairModuleCatalog.WORKSHOP, "ship_repair_workshop"),
                Map.entry("mod_debris_salvage", "space_debris_salvage_systems"));
        var applications = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .collect(java.util.stream.Collectors.toMap(TechnicalApplication::id, application -> application));
        var materials = DataModelLoader.loadMaterials().stream()
                .collect(java.util.stream.Collectors.toMap(com.spaceconquest.engine.Material::id, material -> material));
        assertEquals(expectedApplications.size(), expectedApplications.values().stream().distinct().count());
        for (var entry : expectedApplications.entrySet()) {
            var application = applications.get(entry.getValue());
            assertNotNull(application, entry.getValue());
            var module = application.shipModule();
            assertNotNull(module, entry.getKey());
            assertEquals(entry.getKey(), module.id());
            var material = materials.get(module.id());
            assertNotNull(material, "finished module must have a commodity assay: " + module.id());
            assertEquals(100, material.composition().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-7);
            var recipe = application.productionRecipe();
            assertNotNull(recipe, entry.getValue());
            assertEquals(module.materialCostsKg(), recipe.inputsKg(), entry.getValue());
            assertEquals(Map.of(module.id(), module.dryMassKg()), recipe.outputsKg(), entry.getValue());
            assertEquals("ship_component_fabrication_line_l0", recipe.work().equipment().id(), entry.getValue());
            assertEquals(recipe, IndustryRecipeCatalog.find(application.id()), entry.getValue());
        }
    }

    @Test void applicationShipComponentsHaveMassConsistentFactoryProductsOrReportedGaps() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(this::hasModuleProductionCandidate).toList();
        var materialIds = DataModelLoader.loadMaterials().stream().map(material -> material.id()).collect(java.util.stream.Collectors.toSet());
        var recipes = IndustryRecipeCatalog.allDefinedRecipes();
        var findings = new ArrayList<Finding>();
        for (var application : applications) {
            for (var component : components(application)) findings.add(audit(application, component, recipes, materialIds));
        }
        assertFalse(findings.isEmpty(), "No application-defined ship or combat components were discovered");
        var failures = findings.stream().filter(finding -> "defined".equals(finding.recipeStatus()))
                .flatMap(finding -> finding.issues().stream()
                .map(issue -> finding.applicationId() + "/" + finding.moduleId() + ": " + issue)).toList();
        assertTrue(failures.isEmpty(), String.join("\n", failures));
        writeReport(findings);
    }

    private List<Component> components(TechnicalApplication application) {
        var components = new java.util.LinkedHashMap<String, Component>();
        application.shipComponentMaterialsKg().forEach((id, bill) -> components.put(id,
                new Component(id, bill, capability(application, id), componentFamily(application, id))));
        if (application.shipModule() != null) {
            ShipModule module = application.shipModule();
            components.putIfAbsent(module.id(), new Component(module.id(), module.materialCostsKg(), module, "ship module"));
        }
        if (application.combatModule() != null) {
            ShipModule module = application.combatModule();
            components.putIfAbsent(module.id(), new Component(module.id(), module.materialCostsKg(), module, "combat module"));
        }
        return List.copyOf(components.values());
    }

    private boolean hasModuleProductionCandidate(TechnicalApplication application) {
        return !application.shipComponentMaterialsKg().isEmpty()
                || application.shipModule() != null || application.combatModule() != null;
    }

    private ShipModule capability(TechnicalApplication application, String id) {
        if (application.shipModule() != null && application.shipModule().id().equals(id)) return application.shipModule();
        if (application.combatModule() != null && application.combatModule().id().equals(id)) return application.combatModule();
        return ShipComponentCatalog.module(id);
    }

    private String componentFamily(TechnicalApplication application, String id) {
        if (application.combatModule() != null && application.combatModule().id().equals(id)) return "combat module";
        if (application.shipModule() != null && application.shipModule().id().equals(id)) return "ship module";
        return "ship component";
    }

    private Finding audit(TechnicalApplication application, Component component,
                          List<IndustryRecipeCatalog.Recipe> recipes, java.util.Set<String> materialIds) {
        String moduleId = component.id();
        var module = component.capability();
        var bill = component.bill();
        double billKg = bill.values().stream().mapToDouble(Double::doubleValue).sum();
        var issues = new ArrayList<String>();
        if (!materialIds.contains(moduleId)) issues.add("finished component lacks a market material definition and reference assay");
        if (module == null) issues.add("no ship module capability is discoverable");
        var matching = recipes.stream().filter(recipe -> recipe.applicationId().equals(application.id()))
                .filter(recipe -> recipe.outputsKg().containsKey(moduleId)).toList();
        String status = matching.isEmpty() ? "missing" : "defined";
        if (matching.isEmpty()) issues.add("no application recipe produces this module");
        for (var recipe : matching) {
            double outputKg = recipe.outputsKg().get(moduleId);
            double totalOutputKg = recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
            double inputKg = recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
            if (module != null && Math.abs(outputKg - module.dryMassKg()) > 1e-6)
                issues.add(recipeLabel(recipe) + " outputs " + outputKg + " kg rather than module dry mass");
            if (Math.abs(inputKg - totalOutputKg) > 1e-6)
                issues.add(recipeLabel(recipe) + " has " + inputKg + " kg input and " + totalOutputKg + " kg output");
            if (recipe.infrastructure() == null || recipe.work() == null
                    || recipe.work().equipment() == null
                    || recipe.work().equipment().id().isBlank())
                issues.add(recipeLabel(recipe) + " lacks generic factory or equipment requirements");
            else if (!recipe.work().equipment().id().startsWith("ship_component_fabrication_line_"))
                issues.add(recipeLabel(recipe) + " uses equipment outside the shared ship-component factory family");
        }
        if (!matching.isEmpty() && "combat module".equals(component.family()) && module != null
                && Math.abs(billKg - module.dryMassKg()) > 1e-6)
            issues.add("combat module material bill does not equal its dry mass");
        String moduleGrade = moduleGrade(module);
        return new Finding(application.id(), moduleId, component.family(), module == null ? 0 : module.dryMassKg(), billKg,
                materialIds.contains(moduleId), status, moduleGrade, List.copyOf(issues));
    }

    private String moduleGrade(ShipModule module) {
        return module == null ? "none declared" : Integer.toString(module.manufacturingGrade());
    }

    private String recipeLabel(IndustryRecipeCatalog.Recipe recipe) {
        return recipe.applicationId() + (recipe.minTier() > 1 ? " tier " + recipe.minTier() : "");
    }

    private void writeReport(List<Finding> findings) throws Exception {
        var report = new StringBuilder("# Ship module production audit\n\n")
                .append("The audit reads ship component bills, ship and combat module capabilities and production recipes from application data. Module grade is reported as declared and is not inferred from electronics or computer input grades. ")
                .append("A missing recipe is recorded as a production gap; any declared recipe must conserve mass, match module dry mass and use the shared ship-component factory.\n\n")
                .append("No standalone station-module capability field exists in the application model; station module definitions need a separate coverage pass. Finished ship components require materials.json entries so local market settlement can price them and retain their reference assay.\n\n")
                .append("| Application | Component family | Module | Dry mass (kg) | Bill (kg) | Material catalog entry | Factory recipe | Module grade | Status |\n")
                .append("|---|---|---|---:|---:|---|---|---:|---|\n");
        for (var finding : findings.stream().sorted(Comparator.comparing(Finding::applicationId)
                .thenComparing(Finding::moduleId)).toList()) {
            report.append("| ").append(finding.applicationId()).append(" | ").append(finding.family())
                    .append(" | ").append(finding.moduleId())
                    .append(" | ").append(finding.dryMassKg()).append(" | ").append(finding.billKg())
                    .append(" | ").append(finding.inventoryMaterial() ? "yes" : "no")
                    .append(" | ").append(finding.recipeStatus()).append(" | ").append(finding.moduleGrade())
                    .append(" | ").append(status(finding))
                    .append(" |\n");
        }
        Files.createDirectories(Path.of("target"));
        Files.writeString(Path.of("target/ship-module-production-audit.md"), report);
    }

    private String status(Finding finding) {
        if (!finding.inventoryMaterial() && "missing".equals(finding.recipeStatus())) return "recipe and catalog entry missing";
        if (!finding.inventoryMaterial()) return "material catalog entry missing";
        if ("missing".equals(finding.recipeStatus())) return "production recipe missing";
        return finding.issues().isEmpty() ? "covered" : String.join("; ", finding.issues());
    }
}
