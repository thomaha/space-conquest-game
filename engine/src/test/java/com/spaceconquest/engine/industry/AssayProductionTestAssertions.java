package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import java.util.Map;
import java.util.TreeMap;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Assertions for assay-dependent output composition using the current local feed assay. */
final class AssayProductionTestAssertions {
    private AssayProductionTestAssertions() {}

    static double plannedElementKg(GameState state, IndustryRecipeCatalog.Recipe recipe,
                                   IndustryAccount account, String materialId, String elementId) {
        var baseRecipe = template(recipe);
        CommercialHub hub = state.commercialHubs().stream()
                .filter(candidate -> candidate.entityId().equals(accountFacilityBody(state, account.facilityId())))
                .findFirst().orElseGet(() -> state.commercialHubs().getFirst());
        var plan = AssayProcess.plan(IndustryRecipeCatalog.selectAvailableInputOption(baseRecipe, hub), hub);
        if (plan == null) return OreAssay.standard(materialId).elementsKg(
                account.producedKg().getOrDefault(materialId, 0.0)).getOrDefault(elementId, 0.0);
        double produced = account.producedKg().getOrDefault(materialId, 0.0);
        return plan.outputsPerBatch().assay(materialId, plan.recipe().outputsKg().getOrDefault(materialId, 0.0))
                .elementsKg(produced).getOrDefault(elementId, 0.0);
    }

    static OreAssay plannedOutputAssay(GameState state, String applicationId, String materialId) {
        var recipe = IndustryRecipeCatalog.find(applicationId);
        var facility = state.industrialFacilities().stream()
                .filter(candidate -> candidate.applicationId().equals(applicationId)).findFirst().orElse(null);
        var hub = facility == null ? state.commercialHubs().getFirst()
                : state.commercialHubs().stream().filter(candidate -> candidate.entityId().equals(facility.planetId()))
                .findFirst().orElse(state.commercialHubs().getFirst());
        var plan = AssayProcess.plan(IndustryRecipeCatalog.selectAvailableInputOption(recipe, hub), hub);
        if (plan == null) return OreAssay.standard(materialId);
        return plan.outputsPerBatch().assay(materialId, plan.recipe().outputsKg().getOrDefault(materialId, 0.0));
    }

    static void assertMatchesDeclaredPlan(GameState state, IndustryRecipeCatalog.Recipe recipe,
                                          IndustryAccount account) {
        var baseRecipe = template(recipe);
        CommercialHub hub = state.commercialHubs().stream()
                .filter(candidate -> candidate.entityId().equals(accountFacilityBody(state, account.facilityId())))
                .findFirst().orElseGet(() -> state.commercialHubs().getFirst());
        var selectedRecipe = IndustryRecipeCatalog.selectAvailableInputOption(baseRecipe, hub);
        var plan = AssayProcess.plan(selectedRecipe, hub);
        if (plan == null) throw new IllegalArgumentException("Recipe has no assay plan: " + recipe.applicationId());
        double batches = plan.recipe().outputsKg().entrySet().stream()
                .filter(entry -> entry.getValue() > 0)
                .mapToDouble(entry -> account.producedKg().getOrDefault(entry.getKey(), 0.0) / entry.getValue())
                .filter(value -> value > 0).findFirst().orElse(0.0);
        Map<String, Double> inputElements = new TreeMap<>();
        for (var input : plan.recipe().inputSources()) {
            var order = hub.activeOrders().get(input.materialId());
            var assay = input.source() == ProcessInput.Source.MARKET && order != null
                    ? order.oreInventory().assay(input.materialId(), order.supplyKg())
                    : OreAssay.standard(input.materialId());
            assay.elementsKg(input.kgPerBatch() * batches)
                    .forEach((element, kg) -> inputElements.merge(element, kg, Double::sum));
        }
        Map<String, Double> outputElements = new TreeMap<>();
        Map<String, Double> plannedElements = new TreeMap<>();
        Map<String, Double> plannedRetainedElements = new TreeMap<>();
        plan.outputsPerBatch().lots().forEach(lot -> {
            double produced = account.producedKg().getOrDefault(lot.materialId(), 0.0);
            lot.assay().elementsKg(lot.massKg() * batches)
                    .forEach((element, kg) -> plannedElements.merge(element, kg, Double::sum));
            double retained = account.unsoldStockKg().getOrDefault(lot.materialId(), 0.0);
            assertRoundedKg(retained, account.oreInventory().massKg(lot.materialId()),
                    baseRecipe.applicationId() + "/retained assay stock " + lot.materialId());
            if (retained <= 1e-9) return;
            lot.assay().elementsKg(retained)
                    .forEach((element, kg) -> plannedRetainedElements.merge(element, kg, Double::sum));
            account.oreInventory().assay(lot.materialId(), retained).elementsKg(retained)
                    .forEach((element, kg) -> outputElements.merge(element, kg, Double::sum));
            assertRoundedKg(lot.massKg() * batches, produced,
                    baseRecipe.applicationId() + "/" + lot.materialId() + " planned="
                            + plan.recipe().outputsKg() + " actual=" + account.producedKg());
        });
        if (account.refineryState().latestReceipt() != null)
            account.refineryState().latestReceipt().residue().elementsKg()
                    .forEach((element, kg) -> outputElements.merge(element, kg, Double::sum));
        var elements = new java.util.TreeSet<>(inputElements.keySet());
        elements.addAll(plannedElements.keySet());
        elements.forEach(element -> assertRoundedKg(inputElements.getOrDefault(element, 0.0),
                plannedElements.getOrDefault(element, 0.0),
                baseRecipe.applicationId() + "/planned " + element + " inputs=" + inputElements
                        + " planned=" + plannedElements));
        elements.clear();
        elements.addAll(plannedRetainedElements.keySet());
        elements.addAll(outputElements.keySet());
        elements.forEach(element -> assertRoundedKg(plannedRetainedElements.getOrDefault(element, 0.0),
                outputElements.getOrDefault(element, 0.0), baseRecipe.applicationId() + "/" + element
                        + " inputs=" + inputElements + " outputs=" + outputElements
                        + " plannedLots=" + plan.outputsPerBatch().lots()
                        + " actualLots=" + account.oreInventory().lots()));
    }

    private static void assertRoundedKg(double expected, double actual, String context) {
        assertTrue(Math.abs(Math.round(expected) - Math.round(actual)) <= 1,
                context + " expected=" + expected + " actual=" + actual);
    }

    private static String accountFacilityBody(GameState state, String facilityId) {
        return state.industrialFacilities().stream().filter(facility -> facility.id().equals(facilityId))
                .map(com.spaceconquest.engine.industry.IndustrialFacility::planetId).findFirst().orElse("");
    }

    private static IndustryRecipeCatalog.Recipe template(IndustryRecipeCatalog.Recipe recipe) {
        var template = IndustryRecipeCatalog.find(recipe.applicationId());
        return template == null ? recipe : template;
    }
}
