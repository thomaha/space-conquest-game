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
                if (app.hullTechnology() != null && app.hullTechnology().retirementTechnology() != null)
                    app.hullTechnology().retirementTechnology().validateMaterials(materials);
            }
        }
        com.spaceconquest.engine.industry.EquipmentRecoveryCatalog.validate(technologies, materials);
        definitions.forEach((id, definition) -> {
            if (definition == null) return;
            for (var generation : definition.generations()) {
                if (generation.level() > 1 && definition.generation(generation.level() - 1) == null)
                    throw new IllegalArgumentException("Missing preceding generation: " + id);
                for (var requirements : List.of(generation.researchRequirements(), generation.constructionRequirements(), generation.productRequirements()))
                    requirements.forEach((support, minimum) -> {
                        var supporting = definitions.get(support);
                        if (!ids.contains(support) || minimum > 1 && (supporting == null || supporting.generation(minimum) == null))
                            throw new IllegalArgumentException("Unsupported generation prerequisite: " + support + " level " + minimum);
                    });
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
                for (var amounts : List.of(recipe.inputsKg(), recipe.outputsKg(), recipe.infrastructure().constructionMaterialsKg()))
                    if (!materialIds.containsAll(amounts.keySet()) || amounts.values().stream().anyMatch(v -> !Double.isFinite(v) || v <= 0))
                        throw new IllegalArgumentException("Undefined material or invalid generation quantity: " + id);
            }
        });
    }
}
