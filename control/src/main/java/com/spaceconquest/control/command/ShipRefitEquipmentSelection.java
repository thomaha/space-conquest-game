package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.ship.*;
import java.util.ArrayList;
import java.util.List;

/** Chooses the newest researched refit equipment combination supplied by the ship's current dock. */
final class ShipRefitEquipmentSelection {
    record Selection(ShipDesign design, ShipModelComparison comparison, ConstructionMaterials.Purchase purchase) {}

    private ShipRefitEquipmentSelection() {}

    static Selection select(GameState state, Fleet fleet, String owner, String shipId,
                            ShipDesign source, ShipDesign blueprint) {
        return select(state, fleet, owner, shipId, source, blueprint, true);
    }

    static Selection select(GameState state, Fleet fleet, String owner, String shipId,
                            ShipDesign source, ShipDesign blueprint, boolean allowDowngrade) {
        var modules = blueprint.equippedModuleIds().stream()
                .map(id -> ShipApplicationProduction.highestResearchedVariant(state, owner, id))
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        Selection current = evaluate(state, fleet, owner, shipId, source, blueprint, modules);
        if (current == null) return null;
        if (!allowDowngrade) return current;
        for (int attempt = 0; attempt < modules.size(); attempt++) {
            if (current.purchase().covers(current.comparison().total().materialsKg())) return current;
            double currentShortage = shortage(current.comparison().total().materialsKg(), current.purchase());
            Selection best = null;
            int bestGradeScore = Integer.MIN_VALUE;
            for (int index = 0; index < modules.size(); index++) {
                String installed = modules.get(index);
                for (String variant : ShipApplicationProduction.researchedVariants(state, owner, installed)) {
                    if (grade(variant) >= grade(installed)) continue;
                    var candidateModules = new ArrayList<>(modules);
                    candidateModules.set(index, variant);
                    Selection candidate = evaluate(state, fleet, owner, shipId, source, blueprint, candidateModules);
                    if (candidate == null) continue;
                    double candidateShortage = shortage(candidate.comparison().total().materialsKg(), candidate.purchase());
                    int gradeScore = candidate.design().equippedModuleIds().stream().mapToInt(ShipRefitEquipmentSelection::grade).sum();
                    if (candidateShortage + 1e-6 < currentShortage
                            && (best == null || candidateShortage + 1e-6 < shortage(best.comparison().total().materialsKg(), best.purchase())
                            || Math.abs(candidateShortage - shortage(best.comparison().total().materialsKg(), best.purchase())) <= 1e-6
                            && gradeScore > bestGradeScore)) {
                        best = candidate;
                        bestGradeScore = gradeScore;
                    }
                }
            }
            if (best == null) return current;
            modules = new ArrayList<>(best.design().equippedModuleIds());
            current = best;
        }
        return current;
    }

    private static Selection evaluate(GameState state, Fleet fleet, String owner, String shipId,
                                      ShipDesign source, ShipDesign blueprint, List<String> modules) {
        var evaluation = ShipBlueprintFactory.resolveForRefit(state, blueprint, blueprint.id(), modules);
        if (!evaluation.valid()) return null;
        ShipDesign design = evaluation.design();
        ShipModelComparison comparison = ShipModelComparison.compare(source, design);
        var purchase = ShipRefitQuote.materialPreview(state, fleet, owner, shipId,
                comparison.total().materialsKg());
        return new Selection(design, comparison, purchase);
    }

    private static double shortage(java.util.Map<String, Double> bill, ConstructionMaterials.Purchase purchase) {
        return bill.entrySet().stream().mapToDouble(entry -> Math.max(0,
                entry.getValue() - purchase.acquiredKg().getOrDefault(entry.getKey(), 0.0))).sum();
    }

    private static int grade(String moduleId) {
        ShipModule module = ShipApplicationProduction.technologyModule(moduleId);
        return module == null ? 1 : Math.max(1, module.manufacturingGrade());
    }
}
