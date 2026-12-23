package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.CommercialHub;
import java.util.*;

/** Application-owned separation of feedstock elements into product streams.
 * Fixed reagent contributions are retained from the reference balanced recipe. */
public record AssayProcess(String feedstock, Map<String, Map<String, Double>> outputFractions, String residue,
                           BalancedAssay balanced) {
    public AssayProcess(String feedstock, Map<String, Map<String, Double>> outputFractions, String residue) {
        this(feedstock, outputFractions, residue, null);
    }
    public AssayProcess {
        if (feedstock == null || feedstock.isBlank() || residue == null || residue.isBlank() || outputFractions == null)
            throw new IllegalArgumentException("Invalid assay process");
        var copy = new TreeMap<String, Map<String, Double>>();
        outputFractions.forEach((output, fractions) -> {
            if (output == null || output.isBlank() || fractions == null || fractions.values().stream()
                    .anyMatch(v -> v == null || !Double.isFinite(v) || v < 0 || v > 1))
                throw new IllegalArgumentException("Invalid elemental recovery routing");
            copy.put(output, Map.copyOf(fractions));
        });
        outputFractions = Map.copyOf(copy);
    }
    public record Plan(IndustryRecipeCatalog.Recipe recipe, OreInventory outputsPerBatch) {}

    public Plan planFor(IndustryRecipeCatalog.Recipe template, CommercialHub hub) {
        return planFor(template, hub, OreInventory.empty(), Map.of());
    }

    public Plan planFor(IndustryRecipeCatalog.Recipe template, CommercialHub hub,
                        OreInventory inputOreInventory, Map<String, Double> inputStockKg) {
        if (balanced != null) return balanced.plan(template, hub, inputOreInventory, inputStockKg, this);
        var order = hub == null ? null : hub.activeOrders().get(feedstock);
        double localStock = inputStockKg == null ? 0 : inputStockKg.getOrDefault(feedstock, 0.0);
        var localAssays = inputOreInventory == null ? OreInventory.empty() : inputOreInventory;
        var assay = localStock > 0
                ? localAssays.assay(feedstock, localStock)
                : order == null ? OreAssay.standard(feedstock) : order.oreInventory().assay(feedstock, order.supplyKg());
        var outputElements = outputs(template, assay);
        return result(template, outputElements);
    }

    static Plan result(IndustryRecipeCatalog.Recipe template, Map<String, Map<String, Double>> outputElements) {
        var quantities = new TreeMap<String, Double>(); var lots = new ArrayList<OreLot>();
        outputElements.forEach((output, elements) -> {
            double kg = elements.values().stream().mapToDouble(Double::doubleValue).sum();
            if (kg <= 1e-9) return;
            quantities.put(output, kg);
            var percents = new TreeMap<String, Double>();
            elements.forEach((element, amount) -> { if (amount > 0) percents.put(element, amount / kg * 100); });
            lots.add(new OreLot(output, "process:" + template.applicationId(), kg, new OreAssay(percents)));
        });
        return new Plan(template.withOutputs(quantities), new OreInventory(lots));
    }

    public Map<String, Map<String, Double>> outputs(IndustryRecipeCatalog.Recipe template, OreAssay actual) {
        if (balanced != null) return balanced.referenceOutputs(template, this, actual);
        if (!template.inputsKg().containsKey(feedstock) || !template.outputsKg().containsKey(residue)
                || !template.outputsKg().keySet().containsAll(outputFractions.keySet()))
            throw new IllegalArgumentException("Assay process disagrees with its recipe");
        double mass = template.inputsKg().get(feedstock);
        var reference = OreAssay.standard(feedstock).elementsKg(mass);
        var actualElements = actual.elementsKg(mass);
        var elements = new TreeSet<>(reference.keySet()); elements.addAll(actualElements.keySet());
        var result = new TreeMap<String, Map<String, Double>>();
        template.outputsKg().forEach((id, kg) -> result.put(id, new TreeMap<>(OreAssay.standard(id).elementsKg(kg))));
        for (String element : elements) {
            double routed = outputFractions.values().stream().mapToDouble(f -> f.getOrDefault(element, 0.0)).sum();
            if (routed > 1 + 1e-9) throw new IllegalArgumentException("Element recovery exceeds input: " + element);
            for (String output : result.keySet()) {
                double fraction = outputFractions.getOrDefault(output, Map.of()).getOrDefault(element, 0.0);
                if (output.equals(residue)) fraction += Math.max(0, 1 - routed);
                double before = result.get(output).getOrDefault(element, 0.0);
                double background = before - reference.getOrDefault(element, 0.0) * fraction;
                double after = background + actualElements.getOrDefault(element, 0.0) * fraction;
                if (background < -1e-5)
                    throw new IllegalArgumentException("Recovery routing exceeds reference output: " + output + "/" + element);
                result.get(output).put(element, Math.max(0, background) + actualElements.getOrDefault(element, 0.0) * fraction);
            }
        }
        return Collections.unmodifiableMap(result);
    }

    public static Plan plan(IndustryRecipeCatalog.Recipe recipe, CommercialHub hub) {
        return recipe == null || recipe.assayProcess() == null ? null : recipe.assayProcess().planFor(recipe, hub);
    }

    public static Plan plan(IndustryRecipeCatalog.Recipe recipe, CommercialHub hub,
                            OreInventory inputOreInventory, Map<String, Double> inputStockKg) {
        return recipe == null || recipe.assayProcess() == null ? null
                : recipe.assayProcess().planFor(recipe, hub, inputOreInventory, inputStockKg);
    }

    /** Fixed recipes cannot silently manufacture reference-grade outputs from different chemistry. */
    public static boolean accepts(IndustryRecipeCatalog.Recipe recipe, CommercialHub hub) {
        if (hub == null) return false;
        for (String input : recipe.inputsKg().keySet()) {
            var order = hub.activeOrders().get(input);
            if (order == null || order.oreInventory().lots().isEmpty()) continue;
            if (recipe.refineryProcess() != null || recipe.assayProcess() != null
                    && (recipe.assayProcess().feedstock.equals(input) || recipe.assayProcess().balanced != null
                    && recipe.assayProcess().balanced.feedstocks().contains(input))) continue;
            if (!order.oreInventory().assay(input, order.supplyKg()).sameElementalComposition(OreAssay.standard(input))) return false;
        }
        return true;
    }
}
