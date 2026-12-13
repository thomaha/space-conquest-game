package com.spaceconquest.frontend;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.*;
import java.util.*;

/** Cosmetic specifications derived from application data; never purchases or installs anything. */
final class FactorySpecificationCard {
    private FactorySpecificationCard() {}
    static List<String> describe(GameState state, String owner, String site, TechnicalApplication app, int level, int size, String target) {
        var generation = app.development().generation(level);
        if (generation == null || generation.size(size) == null)
            return List.of(LocalizationCatalog.text("ui.industry.factory_spec.choose_generation_size"));
        var existing = state.industrialFacilities().stream().filter(f -> f.id().equals(target)).findFirst().orElse(null);
        var prior = existing == null ? null : DevelopedFactory.installation(existing);
        double pools = existing == null ? 1 : DevelopedFactory.equipmentPools(existing);
        var result = new ArrayList<String>(); double scale = FactorySizing.multiplier(size) * pools;
        var equipment = generation.equipmentTemplate(app.id());
        String applicationName = TechnologyDisplayNames.application(app.id(), app.name());
        result.add(LocalizationCatalog.format("ui.industry.factory_spec.summary", applicationName, level, size, number(scale)));
        result.add(LocalizationCatalog.format("ui.industry.factory_spec.reference_crew",
                (long) Math.ceil(equipment.referenceCrew() * scale), PeopleDisplayNames.profession(equipment.operatorProfession())));
        if (generation.construction() != null) {
            var construction = generation.construction(); var crew = construction.equipment();
            result.add(LocalizationCatalog.format("ui.industry.factory_spec.construction_crew", crew.referenceOperators(),
                    PeopleDisplayNames.profession(crew.operatorProfession()), number(crew.ratedWorkPerDay())));
            result.add(LocalizationCatalog.format("ui.industry.factory_spec.construction_equipment",
                    construction.equipmentMaterialsKg().isEmpty()
                            ? LocalizationCatalog.text("ui.industry.factory_spec.manual_bootstrap")
                            : quantities(construction.equipmentMaterialsKg())));
        }
        if (generation.recipe() != null) {
            var recipe = generation.recipe(); var work = recipe.work();
            double batches = equipment.ratedWorkPerDay() * scale / work.workPerBatch();
            if (work.minimumProcessingDays() > 0) batches = Math.min(batches, equipment.effectiveLines() * scale / work.minimumProcessingDays());
            if (recipe.farming() != null) batches = Math.min(batches, equipment.effectiveLines() * scale / recipe.farming().growingDays());
            if (work.residenceDays() > 0) {
                batches = Math.min(batches, equipment.effectiveLines() * scale / work.residenceDays());
                result.add(LocalizationCatalog.format("ui.industry.factory_spec.residence", work.residenceDays()));
            }
            result.add(LocalizationCatalog.format("ui.industry.factory_spec.rated_production", number(batches)));
            result.add(LocalizationCatalog.format("ui.industry.factory_spec.inputs_per_batch", quantities(recipe.inputsKg())));
            var sources = recipe.inputSources().stream().filter(input -> input.source() != ProcessInput.Source.MARKET)
                    .map(input -> LocalizationCatalog.format("ui.industry.factory_spec.local_source_item", number(input.kgPerBatch()),
                            MaterialDisplayNames.name(input.materialId()), IndustryProcessDisplayNames.source(input.source()))).toList();
            if (!sources.isEmpty()) result.add(LocalizationCatalog.format("ui.industry.factory_spec.local_sources", String.join(", ", sources)));
            result.add(LocalizationCatalog.format("ui.industry.factory_spec.outputs_per_batch", quantities(recipe.outputsKg())));
            result.add(LocalizationCatalog.format("ui.industry.factory_spec.process_electricity", number(work.energyKwhPerBatch()),
                    number(batches * work.energyKwhPerBatch())));
            result.add(LocalizationCatalog.format("ui.industry.factory_spec.site_requirement", environmentName(recipe.infrastructure().environment())));
        } else if (generation.powerPlant() != null) {
            var plant = generation.powerPlant(); result.add(LocalizationCatalog.format(
                    "ui.industry.factory_spec.rated_generation", number(plant.kwPerTier() * scale)));
            if (plant.fuelMaterialId() != null) result.add(LocalizationCatalog.format("ui.industry.factory_spec.fuel",
                    number(plant.fuelKgPerTierDay() * scale), MaterialDisplayNames.name(plant.fuelMaterialId())));
        }
        var previousSize = prior != null && prior.sophistication() == level ? generation.size(prior.size()) : null;
        String empire = state.corporations().stream().filter(c -> c.id().equals(owner)).map(Corporation::empireId).findFirst().orElse(owner);
        double cost = ApplicationProduction.modifiers(state, empire, app.id(), level).costMultiplier();
        var bill = generation.size(size); var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(site)).findFirst().orElse(null);
        result.add(LocalizationCatalog.text(previousSize == null ? "ui.industry.factory_spec.construction_requirements"
                : "ui.industry.factory_spec.expansion_requirements"));
        new TreeMap<>(bill.materialsKg()).forEach((id, kg) -> {
            double needed = Math.max(0, kg - (previousSize == null ? 0 : previousSize.materialsKg().getOrDefault(id, 0.0))) * pools * cost;
            result.add(stockLine(MaterialDisplayNames.name(id), needed, hub == null || !hub.activeOrders().containsKey(id) ? 0 : hub.activeOrders().get(id).supplyKg()));
        });
        try {
            var materials = DataModelLoader.loadMaterials();
            for (var need : bill.equipment()) {
                double retained = previousSize == null ? 0 : prior.machinery().stream().filter(m -> m.type().equals(need.type()) && m.level() >= need.minimumLevel()).mapToDouble(FactoryInstallation.Machine::kg).sum();
                double needed = Math.max(0, need.quantityKg() * pools - retained);
                double stock = hub == null ? 0 : materials.stream().filter(m -> m.equipment() != null && m.equipment().type().equals(need.type()) && m.equipment().level() >= need.minimumLevel())
                        .mapToDouble(m -> hub.activeOrders().containsKey(m.id()) ? hub.activeOrders().get(m.id()).supplyKg() : 0).sum();
                result.add(stockLine(LocalizationCatalog.format("ui.industry.factory_spec.equipment_level",
                        EquipmentTypeDisplayNames.name(need.type()), need.minimumLevel()), needed, stock));
            }
        } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
        result.add(LocalizationCatalog.format("ui.industry.factory_spec.construction_work",
                number((previousSize == null ? bill.constructionWork() : Math.max(0, bill.expansionWork() - previousSize.expansionWork())) * pools * cost)));
        result.add(level == 0 ? LocalizationCatalog.format("ui.industry.factory_spec.discovery_bootstrap", applicationName)
                : LocalizationCatalog.format("ui.industry.factory_spec.discovery_known", applicationName, level,
                state.developmentKnowledge().level(state, owner, app.id())));
        supporting(result, "research", generation.researchRequirements(), state, owner);
        supporting(result, "construction", generation.constructionRequirements(), state, owner);
        supporting(result, "production", generation.productRequirements(), state, owner);
        return List.copyOf(result);
    }
    private static void supporting(List<String> lines, String group, Map<String, Integer> requirements, GameState state, String owner) {
        if (requirements.isEmpty()) return;
        String groupName = LocalizationCatalog.text("ui.industry.factory_spec." + group + "_knowledge");
        String items = new TreeMap<>(requirements).entrySet().stream().map(e -> LocalizationCatalog.format(
                        "ui.industry.factory_spec.supporting_item", TechnologyDisplayNames.application(e.getKey()), e.getValue(),
                        LocalizationCatalog.text(state.developmentKnowledge().level(state, owner, e.getKey()) < e.getValue()
                                ? "ui.industry.factory_spec.missing" : "ui.industry.factory_spec.known")))
                .collect(java.util.stream.Collectors.joining(", "));
        lines.add(LocalizationCatalog.format("ui.industry.factory_spec.supporting_knowledge", groupName, items));
    }
    private static String stockLine(String material, double needed, double stock) {
        return LocalizationCatalog.format("ui.industry.factory_spec.stock_line", material, number(needed), number(stock),
                number(Math.max(0, needed - stock)));
    }
    private static String quantities(Map<String, Double> values) {
        return values.isEmpty() ? LocalizationCatalog.text("ui.industry.factory_spec.no_purchased_inputs") : new TreeMap<>(values).entrySet().stream()
                .map(e -> LocalizationCatalog.format("ui.industry.factory_spec.quantity", number(e.getValue()), MaterialDisplayNames.name(e.getKey())))
                .collect(java.util.stream.Collectors.joining(", "));
    }
    static String environmentName(String environment) {
        if (environment == null || environment.isBlank())
            return LocalizationCatalog.text("ui.industry.factory_spec.unknown_environment");
        return LocalizationCatalog.textOr("industry.environment." + environment.toLowerCase(Locale.ROOT),
                LocalizationCatalog.text("ui.industry.factory_spec.unknown_environment"));
    }
    private static String number(double value) { return String.format(Locale.getDefault(), value != 0 && Math.abs(value) < .01 ? "%.6g" : "%,.2f", value); }
}
