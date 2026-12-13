package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.PhysicalUnitRounding;
import com.spaceconquest.engine.Material;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.industry.MaterialGradePolicy;
import com.spaceconquest.engine.industry.FactorySizing;
import com.spaceconquest.engine.ship.ShipyardTechnology;
import com.spaceconquest.engine.technology.DevelopmentDefinition;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;

import java.util.HashMap;
import java.util.Map;

/** Combines the generic orbital factory shell with an application's researched size-one plant bill. */
public record OrbitalFactoryModuleDesign(String applicationId, String templateId,
                                         ShipyardTechnology.StationModuleTemplate template,
                                         Map<String, Double> constructionMaterialsKg,
                                         Map<String, Double> shellConstructionMaterialsKg, double constructionWork,
                                         double dryMassKg, DevelopmentDefinition.Generation generation,
                                         int sophistication, int sizeLevel) {
    public OrbitalFactoryModuleDesign {
        constructionMaterialsKg = PhysicalUnitRounding.kilograms(constructionMaterialsKg);
        shellConstructionMaterialsKg = PhysicalUnitRounding.kilograms(shellConstructionMaterialsKg);
        dryMassKg = PhysicalUnitRounding.kilograms(dryMassKg);
    }

    public static OrbitalFactoryModuleDesign create(String applicationId) {
        return create(applicationId, 1, 1);
    }

    public static OrbitalFactoryModuleDesign create(String applicationId, int sophistication, int sizeLevel) {
        var recipe = IndustryRecipeCatalog.find(applicationId);
        if (recipe == null || recipe.factory() == null || recipe.work() == null || recipe.work().populationInitiated()
                || !"MICROGRAVITY_NATIVE".equals(recipe.factory().environment())) return null;
        String moduleType = recipe.factory().orbitalModuleType();
        var entry = ShipyardTechnology.allStationModuleTemplates().entrySet().stream()
                .filter(candidate -> moduleType.equals(candidate.getValue().module().type()))
                .findFirst().orElse(null);
        var template = entry == null ? null : entry.getValue();
        var definition = DevelopmentKnowledge.definition(applicationId);
        var generation = definition == null ? null : definition.generation(sophistication);
        var size = generation == null ? null : generation.size(sizeLevel);
        if (template == null || generation == null || !generation.facility() || size == null) return null;
        double scale = FactorySizing.multiplier(sizeLevel);
        var shellMaterials = new HashMap<String, Double>();
        template.constructionMaterialsKg().forEach((id, kg) -> shellMaterials.put(id, kg * scale));
        var materials = new HashMap<>(shellMaterials);
        size.materialsKg().forEach((id, kg) -> materials.merge(id, kg, Double::sum));
        for (var need : size.equipment()) {
            Material stock = qualifyingEquipment(need, MaterialGradePolicy.catalog());
            if (stock == null) return null;
            materials.merge(stock.id(), need.quantityKg(), Double::sum);
        }
        double moduleMass = template.module().dryMassKg() * scale + materials.values().stream().mapToDouble(Double::doubleValue).sum()
                - shellMaterials.values().stream().mapToDouble(Double::doubleValue).sum();
        return new OrbitalFactoryModuleDesign(applicationId, entry.getKey(), template, materials, shellMaterials,
                template.constructionWork() * scale + size.constructionWork(), moduleMass, generation, sophistication, sizeLevel);
    }

    public StationModule module(String id) {
        var shell = template.module();
        var recipe = generation.recipe();
        double scale = FactorySizing.multiplier(sizeLevel);
        return new StationModule(id, shell.name(), shell.type(),
                Math.max(1, (int) Math.ceil(shell.slotSize() * scale)), dryMassKg,
                shell.powerDrawKw(), shell.powerOutputKw(), shell.powerStorageCapacityKwh(), shell.materialInputs(),
                recipe.work().equipment().operatorProfession(), Math.max(1, (int) Math.ceil(recipe.workersPerBatch()
                        * (1 - recipe.work().equipment().autonomousFraction()) * scale)), shell.isOnline(),
                0, 0, shell.cargoCapacityKg(), shell.fuelStorageCapacityKg(), shell.habitationSupportCapacity(),
                shell.foodProductionCapacityKgPerDay(), shell.cultivationFacilityCapacitySlots(), shell.resourceRecovery(),
                shell.combatModule(), shell.combatDamage(), shell.powerFuelMaterialId(), shell.powerFuelKgPerDay(),
                applicationId, shell.powerStorageChargeKw(), shell.powerStorageDischargeKw(), null, Map.of(), Map.of(),
                Map.of(), java.util.List.of(), sophistication, sizeLevel);
    }

    private static Material qualifyingEquipment(DevelopmentDefinition.EquipmentNeed need, Iterable<Material> materials) {
        Material selected = null;
        for (Material material : materials) {
            if (material.equipment() == null || !need.type().equals(material.equipment().type())
                    || material.equipment().level() < need.minimumLevel()) continue;
            if (selected == null || material.equipment().level() < selected.equipment().level()
                    || material.equipment().level() == selected.equipment().level()
                    && material.id().compareTo(selected.id()) < 0) selected = material;
        }
        return selected;
    }

}
