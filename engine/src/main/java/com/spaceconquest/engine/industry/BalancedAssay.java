package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.CommercialHub;
import java.util.*;

/** Application-defined multi-feed recovery with scaled consumables and specified product grades. */
public record BalancedAssay(List<String> feedstocks, Map<String, ScaleRule> scaledInputs, List<String> standardProducts) {
    public record ScaleRule(String element, List<String> basisMaterials) {
        public ScaleRule {
            if (element == null || element.isBlank() || basisMaterials == null || basisMaterials.isEmpty())
                throw new IllegalArgumentException("Invalid consumable basis");
            basisMaterials = List.copyOf(basisMaterials);
            if (basisMaterials.stream().anyMatch(id -> id == null || id.isBlank())
                    || new HashSet<>(basisMaterials).size() != basisMaterials.size())
                throw new IllegalArgumentException("Invalid consumable feedstocks");
        }
    }
    public BalancedAssay {
        feedstocks = List.copyOf(feedstocks); scaledInputs = Map.copyOf(scaledInputs); standardProducts = List.copyOf(standardProducts);
        if (feedstocks.isEmpty() || new HashSet<>(feedstocks).size() != feedstocks.size()
                || new HashSet<>(standardProducts).size() != standardProducts.size())
            throw new IllegalArgumentException("Invalid balanced assay process");
    }

    public AssayProcess.Plan plan(IndustryRecipeCatalog.Recipe template, CommercialHub hub, AssayProcess process) {
        validate(template, process);
        var assays = assays(template, hub);
        var sources = sources(template, assays);
        var recipe = template.withFlows(ProcessInput.purchased(sources), template.outputsKg(), sources);
        return AssayProcess.result(recipe, distribute(sources, assays, process));
    }

    Map<String, Map<String, Double>> referenceOutputs(IndustryRecipeCatalog.Recipe template, AssayProcess process, OreAssay actual) {
        validate(template, process);
        var assays = assays(template, null); assays.put(process.feedstock(), actual);
        return distribute(sources(template, assays), assays, process);
    }

    private Map<String, OreAssay> assays(IndustryRecipeCatalog.Recipe recipe, CommercialHub hub) {
        var result = new TreeMap<String, OreAssay>();
        for (var input : recipe.inputSources()) {
            var order = hub == null || input.source() != ProcessInput.Source.MARKET ? null : hub.activeOrders().get(input.materialId());
            result.put(input.materialId(), order == null ? OreAssay.standard(input.materialId())
                    : order.oreInventory().assay(input.materialId(), order.supplyKg()));
        }
        return result;
    }

    private List<ProcessInput> sources(IndustryRecipeCatalog.Recipe recipe, Map<String, OreAssay> assays) {
        var result = new ArrayList<ProcessInput>();
        for (var input : recipe.inputSources()) {
            var rule = scaledInputs.get(input.materialId());
            double factor = 1;
            if (rule != null) {
                double actual = 0, reference = 0;
                for (String basis : rule.basisMaterials()) {
                    double kg = recipe.inputsKg().get(basis);
                    actual += kg * assays.get(basis).fraction(rule.element());
                    reference += kg * OreAssay.standard(basis).fraction(rule.element());
                }
                factor = actual / reference;
            }
            double kg = input.kgPerBatch() * factor;
            if (!Double.isFinite(kg) || kg < 0) throw new IllegalArgumentException("Invalid scaled consumable");
            if (kg > 0) result.add(new ProcessInput(input.source(), input.materialId(), kg));
        }
        return List.copyOf(result);
    }

    private Map<String, Map<String, Double>> distribute(List<ProcessInput> sources, Map<String, OreAssay> assays, AssayProcess process) {
        var result = new TreeMap<String, Map<String, Double>>();
        process.outputFractions().keySet().forEach(id -> result.put(id, new TreeMap<>()));
        result.computeIfAbsent(process.residue(), ignored -> new TreeMap<>());
        for (var input : sources) for (var element : assays.get(input.materialId()).elementsKg(input.kgPerBatch()).entrySet()) {
            double routed = 0;
            for (var output : process.outputFractions().entrySet()) {
                double fraction = output.getValue().getOrDefault(element.getKey(), 0.0);
                routed += fraction;
                if (fraction > 0) result.get(output.getKey()).merge(element.getKey(), element.getValue() * fraction, Double::sum);
            }
            if (routed > 1 + 1e-9) throw new IllegalArgumentException("Element recovery exceeds available mass");
            if (routed < 1) result.get(process.residue()).merge(element.getKey(), element.getValue() * (1 - routed), Double::sum);
        }
        for (String product : standardProducts) {
            var elements = result.get(product); var fractions = OreAssay.standard(product).elementsKg(1);
            double kg = fractions.entrySet().stream().mapToDouble(e -> elements.getOrDefault(e.getKey(), 0.0) / e.getValue()).min().orElse(0);
            var retained = result.get(process.residue());
            for (var element : new TreeMap<>(elements).entrySet()) {
                double kept = kg * fractions.getOrDefault(element.getKey(), 0.0);
                double extra = Math.max(0, element.getValue() - kept);
                if (extra > 0) retained.merge(element.getKey(), extra, Double::sum);
                elements.put(element.getKey(), kept);
            }
        }
        return result;
    }

    private void validate(IndustryRecipeCatalog.Recipe recipe, AssayProcess process) {
        var inputs = recipe.inputSources().stream().map(ProcessInput::materialId).collect(java.util.stream.Collectors.toSet());
        if (!feedstocks.contains(process.feedstock()) || !recipe.inputsKg().keySet().containsAll(feedstocks)
                || !inputs.containsAll(scaledInputs.keySet()) || !recipe.outputsKg().keySet().containsAll(standardProducts)
                || standardProducts.contains(process.residue()) || !process.outputFractions().keySet().containsAll(standardProducts))
            throw new IllegalArgumentException("Balanced assay disagrees with recipe");
        OreAssay.standard(process.residue());
        for (var rule : scaledInputs.values()) {
            if (!feedstocks.containsAll(rule.basisMaterials()) || rule.basisMaterials().stream().anyMatch(scaledInputs::containsKey)
                    || rule.basisMaterials().stream().mapToDouble(id -> recipe.inputsKg().get(id) * OreAssay.standard(id).fraction(rule.element())).sum() <= 0)
                throw new IllegalArgumentException("Invalid consumable scaling reference");
        }
    }
}
