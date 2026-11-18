package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.*;
import java.util.*;

/** Rejects unreachable supporting levels and malformed generation-owned production definitions at catalog startup. */
public final class DevelopmentCatalogValidation {
    private DevelopmentCatalogValidation() {}
    public static void validate(List<Technology> technologies, List<Material> materials) {
        var definitions = new HashMap<String, DevelopmentDefinition>();
        var ids = new HashSet<String>(); var materialIds = new HashSet<String>();
        materials.forEach(m -> materialIds.add(m.id()));
        for (var technology : technologies) {
            ids.add(technology.id()); definitions.put(technology.id(), technology.development());
            for (var app : technology.applications()) {
                ids.add(app.id()); definitions.put(app.id(), app.development());
                if (app.productionRecipe() != null && app.productionRecipe().assayProcess() != null)
                    app.productionRecipe().assayProcess().outputs(app.productionRecipe(),
                            com.spaceconquest.engine.industry.OreAssay.standard(app.productionRecipe().assayProcess().feedstock()));
                validateInputOptions(app.productionRecipe(), materialIds, app.id());
                if (app.hullTechnology() != null && app.hullTechnology().retirementTechnology() != null)
                    app.hullTechnology().retirementTechnology().validateMaterials(materials);
            }
        }
        com.spaceconquest.engine.industry.EquipmentRecoveryCatalog.validate(technologies, materials);
        validateBaselineBundles(technologies);
        var manufacturedProducts = new HashSet<String>();
        for (var technology : technologies) for (var app : technology.applications()) {
            if (app.shipModule() != null) manufacturedProducts.add(app.shipModule().id());
            if (app.combatModule() != null) manufacturedProducts.add(app.combatModule().id());
            manufacturedProducts.addAll(app.shipComponentMaterialsKg().keySet());
        }
        validateFrameStockRoutes(technologies, materialIds);
        var processOutputs = new HashSet<>(materialIds);
        processOutputs.addAll(manufacturedProducts);
        definitions.forEach((id, definition) -> {
            if (definition == null) return;
            for (var generation : definition.generations()) {
                if (generation.level() > 1 && definition.generation(generation.level() - 1) == null)
                    throw new IllegalArgumentException("Missing preceding generation: " + id);
                for (var requirements : List.of(generation.researchRequirements(), generation.constructionRequirements(), generation.productRequirements()))
                    validateRequirements(requirements, ids, definitions);
                generation.alternativeResearchRequirements().forEach(requirements ->
                        validateRequirements(requirements, ids, definitions));
                var recipe = generation.recipe();
                if (recipe != null && recipe.assayProcess() != null)
                    recipe.assayProcess().outputs(recipe, com.spaceconquest.engine.industry.OreAssay.standard(recipe.assayProcess().feedstock()));
                if (recipe != null && recipe.outputsKg().isEmpty()) throw new IllegalArgumentException("Generation has no product: " + id);
                if (recipe != null && (!id.equals(recipe.applicationId()) || !id.equals(recipe.work().applicationId()) || !recipe.requiredTechnologies().isEmpty()))
                    throw new IllegalArgumentException("Generation recipes must own their process and use explicit supporting groups: " + id);
                double previousExpansionWork = 0;
                for (var size : new TreeMap<>(generation.sizes()).values()) {
                    if (!materialIds.containsAll(size.materialsKg().keySet()) || size.expansionWork() <= previousExpansionWork)
                        throw new IllegalArgumentException("Invalid size-specific construction bill or expansion work: " + id);
                    previousExpansionWork = size.expansionWork();
                }
                var plant = generation.powerPlant();
                if (plant != null && (!ids.contains(plant.requiredTechnology())
                        || plant.fuelMaterialId() != null && !materialIds.contains(plant.fuelMaterialId())))
                    throw new IllegalArgumentException("Undefined generator requirement or fuel: " + id);
                if (recipe == null) continue;
                validateInputOptions(recipe, materialIds, id);
                if (!materialIds.containsAll(recipe.inputsKg().keySet())
                        || !processOutputs.containsAll(recipe.outputsKg().keySet())
                        || !materialIds.containsAll(recipe.infrastructure().constructionMaterialsKg().keySet())
                        || List.of(recipe.inputsKg(), recipe.outputsKg(), recipe.infrastructure().constructionMaterialsKg())
                        .stream().flatMap(amounts -> amounts.values().stream()).anyMatch(v -> !Double.isFinite(v) || v <= 0))
                    throw new IllegalArgumentException("Undefined process material or invalid generation quantity: " + id);
            }
        });
    }

    private static void validateBaselineBundles(List<Technology> technologies) {
        var applications = new HashSet<String>();
        technologies.forEach(tech -> tech.applications().forEach(app -> applications.add(app.id())));
        var bundled = new HashSet<String>();
        for (var technology : technologies) for (String application : technology.baselineApplications()) {
            if (!applications.contains(application) || !bundled.add(application))
                throw new IllegalArgumentException("Unknown or multiply bundled application: " + application);
        }
    }

    private static void validateInputOptions(com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe recipe,
            Set<String> materialIds, String applicationId) {
        if (recipe != null && recipe.inputOptions().stream()
                .anyMatch(option -> !materialIds.containsAll(option.materialsKg().keySet())))
            throw new IllegalArgumentException("Input option references an undefined material: " + applicationId);
    }

    private static void validateRequirements(Map<String, Integer> requirements, Set<String> ids,
                                             Map<String, DevelopmentDefinition> definitions) {
        requirements.forEach((support, minimum) -> {
            var supporting = definitions.get(support);
            if (!ids.contains(support) || minimum > 1 && (supporting == null || supporting.generation(minimum) == null))
                throw new IllegalArgumentException("Unsupported generation prerequisite: " + support + " level " + minimum);
        });
    }

    private static void validateFrameStockRoutes(List<Technology> technologies, Set<String> materialIds) {
        var producedMaterials = new HashSet<String>();
        for (var technology : technologies) for (var app : technology.applications()) {
            if (app.productionRecipe() != null) producedMaterials.addAll(app.productionRecipe().outputsKg().keySet());
            if (app.development() != null) for (var generation : app.development().generations())
                if (generation.recipe() != null) producedMaterials.addAll(generation.recipe().outputsKg().keySet());
        }
        for (var technology : technologies) for (var app : technology.applications()) {
            var hull = app.hullTechnology();
            if (hull == null || hull.assemblyTechnology() == null) continue;
            var stocks = hull.assemblyTechnology().frameMaterialIds();
            if (!materialIds.containsAll(stocks) || !producedMaterials.containsAll(stocks))
                throw new IllegalArgumentException("Hull frame stock must be a known manufactured material: " + app.id());
        }
    }
}
