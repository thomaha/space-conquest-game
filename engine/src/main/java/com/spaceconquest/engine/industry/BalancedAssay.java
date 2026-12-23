package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.CommercialHub;
import java.util.*;

/** Application-defined multi-feed recovery with scaled consumables, unchanged feed returns and product grades. */
public record BalancedAssay(List<String> feedstocks, Map<String, ScaleRule> scaledInputs, List<String> standardProducts,
                            Map<String, Double> capturedInputFractions,
                            Map<String, FamilyYieldResponse> familyYieldResponses) {
    public BalancedAssay(List<String> feedstocks, Map<String, ScaleRule> scaledInputs, List<String> standardProducts) {
        this(feedstocks, scaledInputs, standardProducts, Map.of(), Map.of());
    }
    public BalancedAssay(List<String> feedstocks, Map<String, ScaleRule> scaledInputs, List<String> standardProducts,
                         Map<String, Double> capturedInputFractions) {
        this(feedstocks, scaledInputs, standardProducts, capturedInputFractions, Map.of());
    }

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
    public record YieldPoint(double signal, double yieldPercent) {
        public YieldPoint {
            if (!Double.isFinite(signal) || signal < 0 || !Double.isFinite(yieldPercent) || yieldPercent <= 0)
                throw new IllegalArgumentException("Invalid assay yield point");
        }
    }
    public record FamilyYieldResponse(String feedstock, double referenceSignal,
                                      Map<String, Double> familyWeights, List<YieldPoint> yieldCurve) {
        public FamilyYieldResponse {
            if (feedstock == null || feedstock.isBlank() || !Double.isFinite(referenceSignal) || referenceSignal < 0
                    || familyWeights == null || familyWeights.isEmpty()
                    || familyWeights.entrySet().stream().anyMatch(entry -> entry.getKey() == null || entry.getKey().isBlank()
                    || entry.getValue() == null || !Double.isFinite(entry.getValue()) || entry.getValue() < 0)
                    || yieldCurve == null || yieldCurve.size() < 2)
                throw new IllegalArgumentException("Invalid family yield response");
            familyWeights = Map.copyOf(familyWeights);
            yieldCurve = List.copyOf(yieldCurve);
            for (int i = 1; i < yieldCurve.size(); i++) if (yieldCurve.get(i).signal() <= yieldCurve.get(i - 1).signal())
                throw new IllegalArgumentException("Assay yield curve signals must increase");
            if (referenceSignal < yieldCurve.getFirst().signal() || referenceSignal > yieldCurve.getLast().signal())
                throw new IllegalArgumentException("Reference assay must lie within the yield curve");
        }

        double multiplier(OreAssay actual) {
            if (actual.hydrocarbonFamilyVolumePercent().isEmpty()) return 1;
            return evaluate(signal(actual)) / evaluate(referenceSignal);
        }

        boolean matchesReference(OreAssay reference) {
            return !reference.hydrocarbonFamilyVolumePercent().isEmpty()
                    && Math.abs(signal(reference) - referenceSignal) < 1e-7;
        }

        double maximumMultiplier() {
            return yieldCurve.stream().mapToDouble(YieldPoint::yieldPercent).max().orElseThrow()
                    / evaluate(referenceSignal);
        }

        private double signal(OreAssay assay) {
            return familyWeights.entrySet().stream().mapToDouble(entry ->
                    assay.hydrocarbonFamilyVolumePercent().getOrDefault(entry.getKey(), 0.0) * entry.getValue()).sum();
        }

        private double evaluate(double signal) {
            if (signal <= yieldCurve.getFirst().signal()) return yieldCurve.getFirst().yieldPercent();
            if (signal >= yieldCurve.getLast().signal()) return yieldCurve.getLast().yieldPercent();
            for (int i = 1; i < yieldCurve.size(); i++) {
                var upper = yieldCurve.get(i);
                if (signal <= upper.signal()) {
                    var lower = yieldCurve.get(i - 1);
                    double fraction = (signal - lower.signal()) / (upper.signal() - lower.signal());
                    return lower.yieldPercent() + fraction * (upper.yieldPercent() - lower.yieldPercent());
                }
            }
            throw new IllegalStateException("Assay yield interpolation failed");
        }
    }
    public BalancedAssay {
        feedstocks = List.copyOf(feedstocks);
        scaledInputs = Map.copyOf(scaledInputs);
        standardProducts = List.copyOf(standardProducts);
        capturedInputFractions = capturedInputFractions == null ? Map.of() : Map.copyOf(capturedInputFractions);
        familyYieldResponses = familyYieldResponses == null ? Map.of() : Map.copyOf(familyYieldResponses);
        if (feedstocks.isEmpty() || new HashSet<>(feedstocks).size() != feedstocks.size()
                || new HashSet<>(standardProducts).size() != standardProducts.size())
            throw new IllegalArgumentException("Invalid balanced assay process");
        if (capturedInputFractions.entrySet().stream().anyMatch(entry -> entry.getKey() == null
                || entry.getKey().isBlank() || entry.getValue() == null || !Double.isFinite(entry.getValue())
                || entry.getValue() <= 0 || entry.getValue() > 1))
            throw new IllegalArgumentException("Invalid captured input fraction");
    }

    public AssayProcess.Plan plan(IndustryRecipeCatalog.Recipe template, CommercialHub hub, AssayProcess process) {
        return plan(template, hub, OreInventory.empty(), Map.of(), process);
    }

    /** Uses buffered market-feed assays before consulting the current market offer. */
    public AssayProcess.Plan plan(IndustryRecipeCatalog.Recipe template, CommercialHub hub,
            OreInventory inputOreInventory, Map<String, Double> inputStockKg, AssayProcess process) {
        validate(template, process);
        var assays = assays(template, hub, inputOreInventory, inputStockKg);
        var sources = sources(template, assays);
        var recipe = template.withFlows(ProcessInput.purchased(sources), template.outputsKg(), sources);
        return AssayProcess.result(recipe, distribute(sources, assays, process));
    }

    Map<String, Map<String, Double>> referenceOutputs(IndustryRecipeCatalog.Recipe template, AssayProcess process, OreAssay actual) {
        validate(template, process);
        var assays = assays(template, null, OreInventory.empty(), Map.of()); assays.put(process.feedstock(), actual);
        return distribute(sources(template, assays), assays, process);
    }

    private Map<String, OreAssay> assays(IndustryRecipeCatalog.Recipe recipe, CommercialHub hub,
            OreInventory inputOreInventory, Map<String, Double> inputStockKg) {
        var result = new TreeMap<String, OreAssay>();
        for (var input : recipe.inputSources()) {
            var order = hub == null || input.source() != ProcessInput.Source.MARKET ? null : hub.activeOrders().get(input.materialId());
            double heldKg = inputStockKg == null ? 0 : inputStockKg.getOrDefault(input.materialId(), 0.0);
            OreAssay assay = input.source() == ProcessInput.Source.MARKET && heldKg > 0
                    && inputOreInventory != null
                    ? inputOreInventory.assay(input.materialId(), heldKg)
                    : order == null ? OreAssay.standard(input.materialId())
                    : order.oreInventory().assay(input.materialId(), order.supplyKg());
            result.put(input.materialId(), assay);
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
                    double kg = inputKg(recipe, basis);
                    actual += kg * assays.get(basis).fraction(rule.element());
                    reference += kg * OreAssay.standard(basis).fraction(rule.element());
                }
                factor = actual / reference;
            }
            double kg = input.kgPerBatch() * factor;
            if (!Double.isFinite(kg) || kg < 0) throw new IllegalArgumentException("Invalid scaled consumable");
            if (kg > 0) result.add(new ProcessInput(input.source(), input.materialId(), kg,
                    input.minimumPartialPressureAtm()));
        }
        return List.copyOf(result);
    }

    private Map<String, Map<String, Double>> distribute(List<ProcessInput> sources, Map<String, OreAssay> assays, AssayProcess process) {
        var result = new TreeMap<String, Map<String, Double>>();
        process.outputFractions().keySet().forEach(id -> result.put(id, new TreeMap<>()));
        result.computeIfAbsent(process.residue(), ignored -> new TreeMap<>());
        for (var input : sources) {
            double capturedFraction = capturedInputFractions.getOrDefault(input.materialId(), 0.0);
            double capturedKg = input.kgPerBatch() * capturedFraction;
            if (capturedKg > 0) {
                var capturedElements = result.computeIfAbsent(input.materialId(), ignored -> new TreeMap<>());
                assays.get(input.materialId()).elementsKg(capturedKg)
                        .forEach((element, amount) -> capturedElements.merge(element, amount, Double::sum));
            }
            double reactedInputKg = input.kgPerBatch() - capturedKg;
            var yieldMultipliers = new HashMap<String, Double>();
            familyYieldResponses.forEach((output, response) -> {
                if (response.feedstock().equals(input.materialId()))
                    yieldMultipliers.put(output, response.multiplier(assays.get(input.materialId())));
            });
            for (var element : assays.get(input.materialId()).elementsKg(reactedInputKg).entrySet()) {
                double routed = 0;
                for (var output : process.outputFractions().entrySet()) {
                    double fraction = output.getValue().getOrDefault(element.getKey(), 0.0)
                            * yieldMultipliers.getOrDefault(output.getKey(), 1.0);
                    routed += fraction;
                    if (fraction > 0) result.get(output.getKey()).merge(element.getKey(), element.getValue() * fraction, Double::sum);
                }
                if (routed > 1 + 1e-9) throw new IllegalArgumentException("Element recovery exceeds available mass");
                if (routed < 1) result.get(process.residue()).merge(element.getKey(), element.getValue() * (1 - routed), Double::sum);
            }
        }
        for (String product : standardProducts) {
            var elements = result.get(product); var fractions = OreAssay.standard(product).elementsKg(1);
            double kg = fractions.entrySet().stream()
                    .mapToDouble(e -> elements.getOrDefault(e.getKey(), 0.0) / e.getValue()).min().orElse(0);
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
        if (!feedstocks.contains(process.feedstock()) || !inputs.containsAll(feedstocks)
                || !inputs.containsAll(scaledInputs.keySet()) || !recipe.outputsKg().keySet().containsAll(standardProducts)
                || !feedstocks.containsAll(capturedInputFractions.keySet())
                || !standardProducts.containsAll(familyYieldResponses.keySet())
                || !process.outputFractions().keySet().containsAll(familyYieldResponses.keySet())
                || familyYieldResponses.values().stream().anyMatch(response -> !feedstocks.contains(response.feedstock()))
                || !standardProducts.containsAll(capturedInputFractions.keySet())
                || standardProducts.contains(process.residue()) || standardProducts.stream().anyMatch(product ->
                !process.outputFractions().containsKey(product) && !capturedInputFractions.containsKey(product)))
            throw new IllegalArgumentException("Balanced assay disagrees with recipe");
        OreAssay.standard(process.residue());
        for (var rule : scaledInputs.values()) {
            if (!feedstocks.containsAll(rule.basisMaterials()) || rule.basisMaterials().stream().anyMatch(scaledInputs::containsKey)
                    || rule.basisMaterials().stream().mapToDouble(id -> inputKg(recipe, id) * OreAssay.standard(id).fraction(rule.element())).sum() <= 0)
                throw new IllegalArgumentException("Invalid consumable scaling reference");
        }
        for (var response : familyYieldResponses.values())
            if (!response.matchesReference(OreAssay.standard(response.feedstock())))
                throw new IllegalArgumentException("Family yield response disagrees with the feedstock reference assay");
        validateResponseRouting(process);
    }

    private double inputKg(IndustryRecipeCatalog.Recipe recipe, String materialId) {
        return recipe.inputSources().stream().filter(input -> input.materialId().equals(materialId))
                .mapToDouble(ProcessInput::kgPerBatch).sum();
    }

    private void validateResponseRouting(AssayProcess process) {
        for (String feedstock : feedstocks) for (String element : process.outputFractions().values().stream()
                .flatMap(fractions -> fractions.keySet().stream()).distinct().toList()) {
            double total = 0;
            for (var output : process.outputFractions().entrySet()) {
                double multiplier = familyYieldResponses.containsKey(output.getKey())
                        && familyYieldResponses.get(output.getKey()).feedstock().equals(feedstock)
                        ? familyYieldResponses.get(output.getKey()).maximumMultiplier() : 1;
                total += output.getValue().getOrDefault(element, 0.0) * multiplier;
            }
            if (total > 1 + 1e-9) throw new IllegalArgumentException("Family yield response over-routes " + element);
        }
    }
}
