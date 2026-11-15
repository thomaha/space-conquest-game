package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.HouseholdDemandPolicy;
import com.spaceconquest.engine.economy.HouseholdWaterPolicy;
import com.spaceconquest.engine.economy.MunicipalMaterialPolicy;
import com.spaceconquest.engine.scenario.OpeningIndustryDefinition;
import com.spaceconquest.engine.technology.ApplicationIntegration;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Catalog coverage checks distinguish declared production from actual lifecycle evidence and future effects. */
class CatalogProductionCoverageTest {
    @Test void unreachableMaterialFindingsSeparateTerminalResiduesFromSupplyGaps() {
        assertEquals("Terminal process residue", unreachableMaterialFinding("steelmaking_residue", false, List.of(), Set.of()));
        assertEquals("Missing producer or source", unreachableMaterialFinding("contained_antimatter", false, List.of(), Set.of("antimatter_engine")));
        assertEquals("Disconnected production chain", unreachableMaterialFinding("recoverable_residue", false,
                List.of("residue_recovery"), Set.of("advanced_alloy")));
        assertEquals("Unused catalog material", unreachableMaterialFinding("obsolete_material", false, List.of(), Set.of()));
    }

    @Test void energyMaterialConversionMustFitTheRecipeOutputAndEnergyBudget() {
        var recipe = IndustryRecipeCatalog.find("synthesis_antimatter_cells");
        String output = recipe.outputsKg().keySet().iterator().next();
        assertDoesNotThrow(() -> recipe.withEnergyMaterialConversion(
                new EnergyMaterialConversion(Map.of(output, 1.0))));
        assertThrows(IllegalArgumentException.class, () -> recipe.withEnergyMaterialConversion(
                new EnergyMaterialConversion(Map.of(output, recipe.work().energyKwhPerBatch() * 2))));
        assertThrows(IllegalArgumentException.class, () -> recipe.withEnergyMaterialConversion(
                new EnergyMaterialConversion(Map.of("not_a_recipe_output", 1.0))));
    }

    @Test void everyProductionApplicationOwnsItsFactoryAndHasBalancedObtainableMaterialPaths() throws Exception {
        var technologies = DataModelLoader.loadTechnologies();
        var materials = new TreeMap<String, Material>(); DataModelLoader.loadMaterials().forEach(m -> materials.put(m.id(), m));
        var apps = new TreeMap<String, TechnicalApplication>(); technologies.forEach(t -> t.applications().forEach(a -> apps.put(a.id(), a)));
        var assembledModuleProducts = new HashSet<String>();
        apps.values().stream().filter(app -> app.shipModule() != null)
                .forEach(app -> assembledModuleProducts.add(app.shipModule().id()));
        assertTrue(apps.values().stream().anyMatch(app -> declaredMaterialUses(app).contains("contained_antimatter")),
                "The data-defined antimatter drive must be visible as a material consumer");
        var recipes = IndustryRecipeCatalog.allDefinedRecipes().stream().sorted(Comparator.comparing(IndustryRecipeCatalog.Recipe::applicationId)).toList();
        assertTrue(apps.containsKey("copper_anode_slime_leach_values_separation"));
        assertTrue(apps.containsKey("copper_telluride_oxidative_leaching"));
        assertTrue(recipes.stream().anyMatch(r -> r.applicationId().equals("copper_anode_slime_leach_values_separation")));
        assertTrue(recipes.stream().anyMatch(r -> r.applicationId().equals("copper_telluride_oxidative_leaching")));
        var reachable = new TreeSet<String>();
        OpeningIndustryDefinition.load().forEach(definition -> reachable.addAll(definition.externalReserveDays().keySet()));
        reachable.addAll(com.spaceconquest.engine.scenario.StartingEconomySetup.load().liveChainMaterials());
        var recovery = MunicipalMaterialPolicy.load().recovery();
        var durableDiscards = HouseholdDemandPolicy.load().durables();
        var waterPolicy = HouseholdWaterPolicy.load();
        var yardModuleInputs = new HashSet<String>();
        apps.values().stream().filter(app -> app.shipyardTechnology() != null)
                .flatMap(app -> app.shipyardTechnology().yards().values().stream())
                .forEach(yard -> yardModuleInputs.addAll(yard.materialsKg().keySet()));
        boolean changed;
        do {
            changed = false;
            for (var recipe : recipes) if (reachable.containsAll(recipe.inputsKg().keySet())) changed |= reachable.addAll(recipe.outputsKg().keySet());
            for (var entry : recovery.entrySet()) if (reachable.contains(entry.getKey()))
                changed |= reachable.add(entry.getValue().materialId());
            for (var entry : durableDiscards.entrySet()) if (reachable.contains(entry.getKey()))
                changed |= reachable.add(entry.getValue().discardedMaterialId());
            if (reachable.contains(waterPolicy.potableMaterialId())) changed |= reachable.add(waterPolicy.wastewaterMaterialId());
            for (var app : apps.values()) if (app.shipModule() != null) {
                var module = app.shipModule();
                if ((!module.retirementFeedstockId().isBlank() || yardModuleInputs.contains(module.id()))
                        && !module.materialCostsKg().isEmpty()
                        && reachable.containsAll(module.materialCostsKg().keySet()))
                    changed |= reachable.add(module.id());
                if (module.retirementFeedstockId() != null && reachable.contains(module.id()))
                    changed |= reachable.add(module.retirementFeedstockId());
            }
            for (var app : apps.values()) if (app.shipyardTechnology() != null) {
                for (var yard : app.shipyardTechnology().yards().values()) {
                    if (yard.oneShotRecyclableMaterialFraction() > 0
                            && !yard.oneShotRecyclableMaterialId().isBlank()
                            && reachable.containsAll(yard.materialsKg().keySet()))
                        changed |= reachable.add(yard.oneShotRecyclableMaterialId());
                }
            }
        } while (changed);
        assertTrue(reachable.contains("orbital_construction_scrap"),
                "One-shot orbital construction recovery must close the declared scrap sorting chain");
        var report = new StringBuilder("# Production coverage and remaining gaps\n\n")
                .append("All research, installed equipment, site access, discovered declared deposits, finite external reserves declared by starting scenarios, power, workers and cash are assumed for graph closure. Municipal recovery, household water use, durable discard, declared ship-module retirement outputs and one-shot yard recycling outputs are reachable only when their source products are reachable. ")
                .append("A graph path is not proof of funded construction, resource discovery or profitable campaign operation. ")
                .append("Every catalog recipe also runs through the physical market-settlement test in ProductionChainAuditTest. This bulk-composition check omits assay and refinery recipes because their elemental accounting uses declared recovery profiles. Forestry's water and ambient-atmosphere sources are counted as physical inputs even though they are not purchased. Assembled ship-module outputs are omitted because those product IDs have no elemental assay. The tolerance is 1e-7 of total output batch mass to absorb assay rounding. ")
                .append("Separate command lifecycle tests cover research, material-funded construction, reload and actual delivered products.\n\n")
                .append("| Application | Definition | Missing purchased inputs | Missing construction materials | Elemental check |\n")
                .append("|---|---|---|---|---|\n");
        var violations = new ArrayList<String>();
        for (var recipe : recipes) {
            var app = apps.get(recipe.applicationId()); assertNotNull(app, recipe.applicationId());
            assertTrue(app.productionRecipe().equals(recipe) || app.development() != null
                    && app.development().generations().stream().anyMatch(g -> recipe.equals(g.recipe())));
            recipe.inputOptions().forEach(option -> assertInputOptionConserves(recipe, option, materials));
            assertNotNull(recipe.infrastructure(), recipe.applicationId());
            assertNotNull(ProductionWork.definition(recipe.applicationId()), recipe.applicationId());
            var missing = new TreeSet<>(recipe.inputsKg().keySet()); missing.removeAll(reachable);
            var construction = new TreeSet<>(recipe.infrastructure().constructionMaterialsKg().keySet()); construction.removeAll(reachable);
            assertTrue(missing.isEmpty(), recipe.applicationId() + " missing inputs " + missing);
            assertTrue(construction.isEmpty(), recipe.applicationId() + " missing construction " + construction);
            var inputMass = new HashMap<String, Double>();
            var outputs = new HashMap<String, Double>();
            if (recipe.assayProcess() == null && recipe.refineryProcess() == null) {
                recipe.inputSources().forEach(source -> addElements(inputMass, materials, source.materialId(), source.kgPerBatch()));
                recipe.outputsKg().forEach((id, kg) -> {
                    if (recipe.energyMaterialConversion() == null
                            || !recipe.energyMaterialConversion().energyKwhPerOutputKg().containsKey(id)) {
                        if (assembledModuleProducts.contains(id)) return;
                        addElements(outputs, materials, id, kg);
                    }
                });
            }
            if (recipe.work() != null && "FORESTRY".equalsIgnoreCase(recipe.work().processType()))
                assertElementallyConserved(recipe, materials);
            var created = new TreeMap<String, Double>();
            double outputBatchMassKg = recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
            outputs.forEach((element, kg) -> { double excess = kg - inputMass.getOrDefault(element, 0.0);
                if (excess > Math.max(1e-6, outputBatchMassKg * 1e-7)) created.put(element, excess); });
            if (!created.isEmpty()) violations.add(recipe.applicationId() + " creates " + created);
            String label = recipe.applicationId();
            if (app.development() != null) label += " (generation " + app.development().generations().stream()
                    .filter(g -> recipe.equals(g.recipe())).findFirst().orElseThrow().level() + ")";
            report.append("| ").append(label).append(" | ").append(recipe.farming() == null ? "Factory" : "Cultivation")
                    .append(" | ").append(missing).append(" | ").append(construction).append(" | ").append(created.isEmpty() ? "Conserved" : created).append(" |\n");
        }
        report.append("\n## Catalog materials without a reachable source\n\n| Material | Finding | Natural source | Scenario reserve | Produced by | Consumed by |\n|---|---|---|---|---|---|---|\n");
        var scenarioSources = new TreeSet<String>();
        OpeningIndustryDefinition.load().forEach(definition -> scenarioSources.addAll(definition.externalReserveDays().keySet()));
        for (var material : materials.values()) if (!reachable.contains(material.id())) {
            var producers = recipes.stream().filter(r -> r.outputsKg().containsKey(material.id()))
                    .map(IndustryRecipeCatalog.Recipe::applicationId).distinct().toList();
            var consumers = new TreeSet<String>();
            recipes.stream().filter(r -> r.inputsKg().containsKey(material.id()))
                    .map(IndustryRecipeCatalog.Recipe::applicationId).forEach(consumers::add);
            apps.values().stream().filter(a -> a.requiredMaterials().contains(material.id()))
                    .map(TechnicalApplication::id).forEach(consumers::add);
            apps.values().stream().filter(a -> declaredMaterialUses(a).contains(material.id()))
                    .map(TechnicalApplication::id).forEach(consumers::add);
            String finding = unreachableMaterialFinding(material.id(), material.foundInNature(), producers, consumers);
            report.append("| ").append(material.id()).append(" | ").append(finding).append(" | ").append(material.foundInNature())
                    .append(" | ").append(scenarioSources.contains(material.id()))
                    .append(" | ").append(producers).append(" | ").append(consumers).append(" |\n");
        }
        report.append("\n## Declared hardware and construction requirements without industrial supply\n\n| Application | Missing materials |\n|---|---|\n");
        for (var app : apps.values()) {
            var needs = new TreeSet<>(app.requiredMaterials());
            if (app.combatModule() != null) needs.addAll(app.combatModule().materialCostsKg().keySet());
            if (app.miningModule() != null) needs.addAll(app.miningModule().materialCostsKg().keySet());
            if (app.auxiliaryHardware() != null) needs.addAll(app.auxiliaryHardware().materialCostsKg().keySet());
            if (app.powerPlant() != null) needs.addAll(app.powerPlant().constructionMaterialsKg().keySet());
            if (app.shipyardTechnology() != null) app.shipyardTechnology().yards().values().forEach(y -> needs.addAll(y.materialsKg().keySet()));
            if (app.shipyardTechnology() != null) app.shipyardTechnology().stationModuleTemplates().values()
                    .forEach(template -> needs.addAll(template.constructionMaterialsKg().keySet()));
            assertTrue(materials.keySet().containsAll(needs), app.id() + " references an undefined material");
            needs.removeAll(reachable);
            if (!needs.isEmpty()) report.append("| ").append(app.id()).append(" | ").append(needs).append(" |\n");
        }
        report.append("\n## Elemental ledger discrepancies for follow-up\n\n");
        if (violations.isEmpty()) report.append("No elemental creation detected in the bulk-composition checks.\n");
        else violations.forEach(violation -> report.append("- ").append(violation).append('\n'));
        report.append("\n## Applications with no operational consumer\n\n");
        apps.values().stream().filter(a -> ApplicationIntegration.describe(a).status() == ApplicationIntegration.Status.PLANNED)
                .forEach(a -> report.append("- ").append(a.id()).append('\n'));
        report.append("\nFluoride recovery produces fluoride-equivalent feed from rare-earth fluoride stock; this material is an elemental-accounting proxy, not elemental fluorine or a specified chemical. Unrecovered rare-earth and precious-metal content remains in refinery residue. The optional output currently has no downstream recipe consumer. ")
                .append("Hyperdense neutronium, tachyon condensate, polymorphic nanofluid and radioisotopic matrices still lack reachable industrial supply. Programmable matter has a data-defined fabrication process, but its advanced inputs still need an accessible production or source path. ")
                .append("An antimatter containment cell is empty hardware and does not create antimatter. ")
                .append("Generators and drives require separate contained_antimatter stock, which has no implemented acquisition or charging path. ")
                .append("Power, shipyards and launch services use separate application capabilities. The named opening scenario lineup remains a migration gap. ")
                .append("No profitability assertion is made.\n");
        Files.createDirectories(Path.of("target")); Files.writeString(Path.of("target/production-coverage.md"), report);
        assertTrue(violations.isEmpty(), "Elemental creation in bulk-composition recipes: " + violations);
    }

    static String unreachableMaterialFinding(String materialId, boolean natural, List<String> producers,
                                             Set<String> consumers) {
        if (materialId.endsWith("_residue") && consumers.isEmpty()) return "Terminal process residue";
        if (producers.isEmpty() && consumers.isEmpty()) return natural ? "Unconnected natural material" : "Unused catalog material";
        if (producers.isEmpty()) return "Missing producer or source";
        if (consumers.isEmpty()) return "Unconsumed output";
        return "Disconnected production chain";
    }

    static Set<String> declaredMaterialUses(TechnicalApplication app) {
        var uses = new TreeSet<String>();
        if (app.powerPlant() != null) addMaterial(uses, app.powerPlant().fuelMaterialId());
        if (app.shipFuelCapability() != null) {
            var fuel = app.shipFuelCapability();
            addMaterial(uses, fuel.powerFuelId());
            addMaterial(uses, fuel.electricalFuel().materialId());
            addMaterial(uses, fuel.electricalFuel().oxidizerId());
            fuel.driveFeeds().values().forEach(feed -> addMaterial(uses, feed.materialId()));
        }
        if (app.shipDriveCapability() != null) {
            var drive = app.shipDriveCapability();
            addMaterial(uses, drive.propellantId());
            addMaterial(uses, drive.oxidizerId());
            drive.reactorFuels().forEach(fuel -> addMaterial(uses, fuel.materialId()));
        }
        if (app.shipTankCapability() != null) uses.addAll(app.shipTankCapability().compatiblePropellantMaterialIds());
        return Set.copyOf(uses);
    }

    private static void addMaterial(Set<String> uses, String materialId) {
        if (materialId != null && !materialId.isBlank()) uses.add(materialId);
    }

    private void assertElementallyConserved(IndustryRecipeCatalog.Recipe recipe, Map<String, Material> materials) {
        var inputs = new HashMap<String, Double>();
        var outputs = new HashMap<String, Double>();
        recipe.inputSources().forEach(source -> addElements(inputs, materials, source.materialId(), source.kgPerBatch()));
        recipe.outputsKg().forEach((id, kg) -> addElements(outputs, materials, id, kg));
        var elements = new HashSet<>(inputs.keySet());
        elements.addAll(outputs.keySet());
        double toleranceKg = Math.max(1e-6,
                recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum() * 1e-7);
        for (String element : elements)
            assertEquals(inputs.getOrDefault(element, 0.0), outputs.getOrDefault(element, 0.0), toleranceKg,
                    recipe.applicationId() + " elemental balance for " + element);
    }

    private void assertInputOptionConserves(IndustryRecipeCatalog.Recipe recipe, MaterialBillOption option,
                                           Map<String, Material> materials) {
        var inputs = new HashMap<String, Double>();
        var outputs = new HashMap<String, Double>();
        option.materialsKg().forEach((id, kg) -> addElements(inputs, materials, id, kg));
        recipe.outputsKg().forEach((id, kg) -> {
            var material = materials.get(id);
            assertNotNull(material, "Missing option output material " + id);
            var assay = new OreAssay(option.outputAssays().getOrDefault(id, material.composition()));
            assay.elementsKg(kg).forEach((element, amount) -> outputs.merge(element.replaceAll("[0-9]+$", ""), amount, Double::sum));
        });
        var elements = new HashSet<>(inputs.keySet());
        elements.addAll(outputs.keySet());
        double outputMass = recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
        double toleranceKg = Math.max(1e-6, outputMass * 1e-7);
        for (String element : elements)
            assertEquals(inputs.getOrDefault(element, 0.0), outputs.getOrDefault(element, 0.0), toleranceKg,
                    recipe.applicationId() + "/" + option.id() + " elemental balance for " + element);
    }

    private void addElements(Map<String, Double> result, Map<String, Material> materials, String materialId, double kg) {
        var material = materials.get(materialId);
        assertNotNull(material, "Missing elemental composition for " + materialId);
        assertEquals(100, material.composition().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6, material.id());
        // The current bulk catalog represents hydrogen and helium isotopes as separate element keys.
        material.composition().forEach((element, percent) -> result.merge(element.replaceAll("[0-9]+$", ""), kg * percent / 100, Double::sum));
    }
}
