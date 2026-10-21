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
        if (generation == null || generation.size(size) == null) return List.of("Choose a defined generation and size.");
        var existing = state.industrialFacilities().stream().filter(f -> f.id().equals(target)).findFirst().orElse(null);
        var prior = existing == null ? null : DevelopedFactory.installation(existing);
        double pools = existing == null ? 1 : DevelopedFactory.equipmentPools(existing);
        var result = new ArrayList<String>(); double scale = FactorySizing.multiplier(size) * pools;
        var equipment = generation.equipmentTemplate(app.id());
        result.add(app.name() + " | Generation " + level + " | Size " + size + " | " + number(scale) + "× baseline capacity");
        result.add("Reference crew: " + (long) Math.ceil(equipment.referenceCrew() * scale) + " " + equipment.operatorProfession().replace('_', ' '));
        if (generation.construction() != null) {
            var construction = generation.construction(); var crew = construction.equipment();
            result.add("Shared local construction crew: " + crew.referenceOperators() + " " + crew.operatorProfession().replace('_', ' ')
                    + "; " + number(crew.ratedWorkPerDay()) + " work units/day shared between projects");
            result.add("Reusable construction-team equipment: " + (construction.equipmentMaterialsKg().isEmpty()
                    ? "Manual bootstrap construction" : quantities(construction.equipmentMaterialsKg())));
        }
        if (generation.recipe() != null) {
            var recipe = generation.recipe(); var work = recipe.work();
            double batches = equipment.ratedWorkPerDay() * scale / work.workPerBatch();
            if (work.minimumProcessingDays() > 0) batches = Math.min(batches, equipment.parallelLines() * scale / work.minimumProcessingDays());
            if (recipe.farming() != null) batches = Math.min(batches, equipment.parallelLines() * scale / recipe.farming().growingDays());
            if (work.residenceDays() > 0) {
                batches = Math.min(batches, equipment.parallelLines() * scale / work.residenceDays());
                result.add("Residence before delivery: " + work.residenceDays() + " days; each charge occupies its process line until ready");
            }
            result.add("Rated production: " + number(batches) + " batches/day before research effects and resource limits");
            result.add("Inputs per batch: " + quantities(recipe.inputsKg()));
            var sources = recipe.inputSources().stream().filter(input -> input.source() != ProcessInput.Source.MARKET)
                    .map(input -> number(input.kgPerBatch()) + " kg " + input.materialId().replace('_', ' ') + " from " + input.source().toString().replace('_', ' ').toLowerCase(Locale.ROOT)).toList();
            if (!sources.isEmpty()) result.add("Local sources per batch: " + String.join(", ", sources));
            result.add("Outputs per batch: " + quantities(recipe.outputsKg()));
            result.add("Process electricity: " + number(work.energyKwhPerBatch()) + " kWh/batch; " + number(batches * work.energyKwhPerBatch()) + " kWh/day at rated output");
            result.add("Site requirement: " + recipe.infrastructure().environment().replace('_', ' ').toLowerCase(Locale.ROOT));
        } else if (generation.powerPlant() != null) {
            var plant = generation.powerPlant(); result.add("Rated generation: " + number(plant.kwPerTier() * scale) + " kW before environment and fuel limits");
            if (plant.fuelMaterialId() != null) result.add("Fuel: " + number(plant.fuelKgPerTierDay() * scale) + " kg/day " + plant.fuelMaterialId().replace('_', ' '));
        }
        var previousSize = prior != null && prior.sophistication() == level ? generation.size(prior.size()) : null;
        String empire = state.corporations().stream().filter(c -> c.id().equals(owner)).map(Corporation::empireId).findFirst().orElse(owner);
        double cost = ApplicationProduction.modifiers(state, empire, app.id(), level).costMultiplier();
        var bill = generation.size(size); var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(site)).findFirst().orElse(null);
        result.add(previousSize == null ? "Construction requirements (required / at site / missing):" : "Additional expansion requirements (required / at site / missing):");
        new TreeMap<>(bill.materialsKg()).forEach((id, kg) -> {
            double needed = Math.max(0, kg - (previousSize == null ? 0 : previousSize.materialsKg().getOrDefault(id, 0.0))) * pools * cost;
            result.add(stockLine(id.replace('_', ' '), needed, hub == null || !hub.activeOrders().containsKey(id) ? 0 : hub.activeOrders().get(id).supplyKg()));
        });
        try {
            var materials = DataModelLoader.loadMaterials();
            for (var need : bill.equipment()) {
                double retained = previousSize == null ? 0 : prior.machinery().stream().filter(m -> m.type().equals(need.type()) && m.level() >= need.minimumLevel()).mapToDouble(FactoryInstallation.Machine::kg).sum();
                double needed = Math.max(0, need.quantityKg() * pools - retained);
                double stock = hub == null ? 0 : materials.stream().filter(m -> m.equipment() != null && m.equipment().type().equals(need.type()) && m.equipment().level() >= need.minimumLevel())
                        .mapToDouble(m -> hub.activeOrders().containsKey(m.id()) ? hub.activeOrders().get(m.id()).supplyKg() : 0).sum();
                result.add(stockLine(need.type() + " equipment, level " + need.minimumLevel() + "+", needed, stock));
            }
        } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
        result.add("Construction work: " + number((previousSize == null ? bill.constructionWork() : Math.max(0, bill.expansionWork() - previousSize.expansionWork())) * pools * cost) + " units");
        result.add("Required application discovery: " + (level == 0 ? "None (bootstrap)" : app.name() + " generation " + level
                + " | known " + state.developmentKnowledge().level(state, owner, app.id())));
        supporting(result, "Research", generation.researchRequirements(), state, owner);
        supporting(result, "Construction", generation.constructionRequirements(), state, owner);
        supporting(result, "Production", generation.productRequirements(), state, owner);
        return List.copyOf(result);
    }
    private static void supporting(List<String> lines, String group, Map<String, Integer> requirements, GameState state, String owner) {
        if (requirements.isEmpty()) return;
        lines.add(group + " knowledge: " + new TreeMap<>(requirements).entrySet().stream().map(e -> e.getKey().replace('_', ' ')
                + " " + e.getValue() + (state.developmentKnowledge().level(state, owner, e.getKey()) < e.getValue() ? " (missing)" : " (known)"))
                .collect(java.util.stream.Collectors.joining(", ")));
    }
    private static String stockLine(String material, double needed, double stock) {
        return material + ": " + number(needed) + " / " + number(stock) + " / " + number(Math.max(0, needed - stock)) + " kg";
    }
    private static String quantities(Map<String, Double> values) {
        return values.isEmpty() ? "No purchased inputs" : new TreeMap<>(values).entrySet().stream()
                .map(e -> number(e.getValue()) + " kg " + e.getKey().replace('_', ' ')).collect(java.util.stream.Collectors.joining(", "));
    }
    private static String number(double value) { return String.format(Locale.ROOT, value != 0 && Math.abs(value) < .01 ? "%.6g" : "%,.2f", value); }
}
