package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/** Immutable elemental mass assay plus optional hydrocarbon and distillation-volume assays. */
public record OreAssay(Map<String, Double> massPercent, Map<String, Double> hydrocarbonFamilyVolumePercent,
                       Map<Double, Double> distillationVolumePercentByBoilingPointC, Double densityKgPerL,
                       Map<Double, Map<String, Double>> distillationElementMassPercentByBoilingPointC,
                       Map<Double, Map<String, Double>> distillationFamilyVolumePercentByBoilingPointC) {
    private static final double ASSAY_SUM_ROUNDING_TOLERANCE_PERCENT = 1e-4;
    private static final Map<String, OreAssay> STANDARD_ASSAYS = new ConcurrentHashMap<>();
    public OreAssay(Map<String, Double> massPercent) { this(massPercent, Map.of(), Map.of(), null, Map.of(), Map.of()); }
    public OreAssay(Map<String, Double> massPercent, Map<String, Double> hydrocarbonFamilyVolumePercent) {
        this(massPercent, hydrocarbonFamilyVolumePercent, Map.of(), null, Map.of(), Map.of());
    }
    public OreAssay(Map<String, Double> massPercent, Map<String, Double> hydrocarbonFamilyVolumePercent,
                    Map<Double, Double> distillationVolumePercentByBoilingPointC) {
        this(massPercent, hydrocarbonFamilyVolumePercent, distillationVolumePercentByBoilingPointC, null, Map.of(), Map.of());
    }
    public OreAssay(Map<String, Double> massPercent, Map<String, Double> hydrocarbonFamilyVolumePercent,
                    Map<Double, Double> distillationVolumePercentByBoilingPointC, Double densityKgPerL) {
        this(massPercent, hydrocarbonFamilyVolumePercent, distillationVolumePercentByBoilingPointC, densityKgPerL, Map.of(), Map.of());
    }
    public OreAssay(Map<String, Double> massPercent, Map<String, Double> hydrocarbonFamilyVolumePercent,
                    Map<Double, Double> distillationVolumePercentByBoilingPointC, Double densityKgPerL,
                    Map<Double, Map<String, Double>> distillationElementMassPercentByBoilingPointC) {
        this(massPercent, hydrocarbonFamilyVolumePercent, distillationVolumePercentByBoilingPointC, densityKgPerL,
                distillationElementMassPercentByBoilingPointC, Map.of());
    }
    public OreAssay {
        if (massPercent == null || massPercent.isEmpty() || massPercent.entrySet().stream().anyMatch(e ->
                e.getKey() == null || e.getKey().isBlank() || e.getValue() == null
                        || !Double.isFinite(e.getValue()) || e.getValue() <= 0 || e.getValue() > 100))
            throw new IllegalArgumentException("Invalid ore assay");
        double total = massPercent.values().stream().mapToDouble(Double::doubleValue).sum();
        if (!Double.isFinite(total) || Math.abs(total - 100) > ASSAY_SUM_ROUNDING_TOLERANCE_PERCENT)
            throw new IllegalArgumentException("Ore assay must account for 100% of its mass");
        massPercent = normalizedPercentages(massPercent, total);
        hydrocarbonFamilyVolumePercent = validateHydrocarbonFamilies(hydrocarbonFamilyVolumePercent);
        distillationVolumePercentByBoilingPointC = validateDistillationCurve(distillationVolumePercentByBoilingPointC);
        if (densityKgPerL != null && (!Double.isFinite(densityKgPerL) || densityKgPerL <= 0))
            throw new IllegalArgumentException("Invalid material density");
        distillationElementMassPercentByBoilingPointC = validateDistillationElementCurve(
                distillationElementMassPercentByBoilingPointC, massPercent, distillationVolumePercentByBoilingPointC);
        distillationFamilyVolumePercentByBoilingPointC = validateDistillationFamilyCurve(
                distillationFamilyVolumePercentByBoilingPointC, hydrocarbonFamilyVolumePercent,
                distillationVolumePercentByBoilingPointC);
    }

    public static Map<String, Double> validateHydrocarbonFamilies(Map<String, Double> families) {
        if (families == null || families.isEmpty()) return Map.of();
        if (families.entrySet().stream().anyMatch(e -> e.getKey() == null || e.getKey().isBlank()
                || e.getValue() == null || !Double.isFinite(e.getValue()) || e.getValue() < 0 || e.getValue() > 100))
            throw new IllegalArgumentException("Invalid hydrocarbon-family assay");
        double total = families.values().stream().mapToDouble(Double::doubleValue).sum();
        if (!Double.isFinite(total) || Math.abs(total - 100) > ASSAY_SUM_ROUNDING_TOLERANCE_PERCENT)
            throw new IllegalArgumentException("Hydrocarbon-family assay must account for 100% of its volume");
        return normalizedPercentages(families, total);
    }

    private static Map<String, Double> normalizedPercentages(Map<String, Double> percentages, double total) {
        // A different iteration order on save/load can move a normalized sum by a few ulps.
        if (Math.abs(total - 100) <= 4 * Math.ulp(100.0)) return Map.copyOf(percentages);
        double scale = 100 / total;
        var normalized = new TreeMap<String, Double>();
        percentages.forEach((key, value) -> normalized.put(key, value * scale));
        return Map.copyOf(normalized);
    }

    public static Map<Double, Double> validateDistillationCurve(Map<Double, Double> curve) {
        if (curve == null || curve.isEmpty()) return Map.of();
        if (curve.entrySet().stream().anyMatch(e -> e.getKey() == null || !Double.isFinite(e.getKey())
                || e.getKey() < -273.15 || e.getValue() == null || !Double.isFinite(e.getValue())
                || e.getValue() < 0 || e.getValue() > 100))
            throw new IllegalArgumentException("Invalid hydrocarbon distillation curve");
        var sorted = new TreeMap<Double, Double>(curve);
        if (sorted.size() < 2)
            throw new IllegalArgumentException("Invalid hydrocarbon distillation curve");
        double previous = -1;
        for (double cumulative : sorted.values()) {
            if (cumulative < previous) throw new IllegalArgumentException("Distillation curve must be cumulative");
            previous = cumulative;
        }
        if (Math.abs(sorted.firstEntry().getValue()) > 1e-7 || Math.abs(sorted.lastEntry().getValue() - 100) > 1e-7)
            throw new IllegalArgumentException("Distillation curve must span zero to one hundred percent");
        return Map.copyOf(sorted);
    }

    public static Map<Double, Map<String, Double>> validateDistillationElementCurve(
            Map<Double, Map<String, Double>> curve, Map<String, Double> elements, Map<Double, Double> volumeCurve) {
        if (curve == null || curve.isEmpty()) return Map.of();
        if (volumeCurve == null || volumeCurve.isEmpty() || !curve.keySet().equals(volumeCurve.keySet()))
            throw new IllegalArgumentException("Element distillation curve must align with its volume curve");
        var sorted = new TreeMap<Double, Map<String, Double>>(curve);
        Map<String, Double> previous = null;
        for (var point : sorted.entrySet()) {
            var values = point.getValue();
            if (values == null || !values.keySet().equals(elements.keySet())
                    || values.values().stream().anyMatch(v -> v == null || !Double.isFinite(v) || v < 0 || v > 100))
                throw new IllegalArgumentException("Invalid element distillation assay");
            for (var element : elements.entrySet()) {
                double cumulative = values.get(element.getKey());
                if (cumulative > element.getValue() + 1e-7
                        || previous != null && cumulative + 1e-7 < previous.get(element.getKey()))
                    throw new IllegalArgumentException("Element distillation assay must be cumulative");
            }
            previous = values;
        }
        if (sorted.firstEntry().getValue().values().stream().anyMatch(value -> Math.abs(value) > 1e-7))
            throw new IllegalArgumentException("Element distillation assay must start at zero");
        var terminal = sorted.lastEntry().getValue();
        if (elements.entrySet().stream().anyMatch(e -> Math.abs(e.getValue() - terminal.get(e.getKey())) > 1e-7))
            throw new IllegalArgumentException("Element distillation assay must account for its full feed");
        var immutable = new TreeMap<Double, Map<String, Double>>();
        sorted.forEach((temperature, values) -> immutable.put(temperature, Map.copyOf(values)));
        return Map.copyOf(immutable);
    }

    public static Map<Double, Map<String, Double>> validateDistillationFamilyCurve(
            Map<Double, Map<String, Double>> curve, Map<String, Double> families, Map<Double, Double> volumeCurve) {
        if (curve == null || curve.isEmpty()) return Map.of();
        if (families.isEmpty() || volumeCurve == null || !curve.keySet().equals(volumeCurve.keySet()))
            throw new IllegalArgumentException("Family distillation curve must align with its volume curve");
        var sorted = new TreeMap<Double, Map<String, Double>>(curve);
        var previous = new TreeMap<String, Double>();
        families.keySet().forEach(family -> previous.put(family, 0.0));
        for (var point : sorted.entrySet()) {
            var values = point.getValue();
            if (values == null || !values.keySet().equals(families.keySet())
                    || values.values().stream().anyMatch(v -> v == null || !Double.isFinite(v) || v < 0 || v > 100)
                    || Math.abs(values.values().stream().mapToDouble(Double::doubleValue).sum()
                    - volumeCurve.get(point.getKey())) > 1e-6)
                throw new IllegalArgumentException("Invalid cumulative family distillation assay");
            for (var family : families.entrySet()) {
                double cumulative = values.get(family.getKey());
                if (cumulative > family.getValue() + 1e-7 || cumulative + 1e-7 < previous.get(family.getKey()))
                    throw new IllegalArgumentException("Family distillation assay must be cumulative");
                previous.put(family.getKey(), cumulative);
            }
        }
        if (sorted.firstEntry().getValue().values().stream().anyMatch(value -> Math.abs(value) > 1e-7)
                || families.entrySet().stream().anyMatch(e -> Math.abs(e.getValue()
                - sorted.lastEntry().getValue().get(e.getKey())) > 1e-7))
            throw new IllegalArgumentException("Family distillation assay must span zero to the whole feed");
        var immutable = new TreeMap<Double, Map<String, Double>>();
        sorted.forEach((temperature, values) -> immutable.put(temperature, Map.copyOf(values)));
        return Map.copyOf(immutable);
    }

    public static OreAssay standard(String materialId) {
        return STANDARD_ASSAYS.computeIfAbsent(materialId, OreAssay::loadStandard);
    }

    private static OreAssay loadStandard(String materialId) {
        try {
            var material = DataModelLoader.loadMaterials().stream().filter(m -> m.id().equals(materialId))
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown ore material: " + materialId));
            return new OreAssay(material.composition(), material.hydrocarbonFamilyVolumePercent(),
                    material.distillationVolumePercentByBoilingPointC(), material.weightPerUnit() > 0
                    ? material.weightPerUnit() : null, material.distillationElementMassPercentByBoilingPointC(),
                    material.distillationFamilyVolumePercentByBoilingPointC());
        } catch (IOException failure) { throw new UncheckedIOException(failure); }
    }

    public double fraction(String element) { return massPercent.getOrDefault(element, 0.0) / 100; }

    public double fractionInBoilingRangeC(double initialC, double finalC) {
        if (!Double.isFinite(initialC) || !Double.isFinite(finalC) || finalC <= initialC)
            throw new IllegalArgumentException("Invalid distillation cut points");
        if (distillationVolumePercentByBoilingPointC.isEmpty()) return Double.NaN;
        return Math.max(0, Math.min(1, (distilledAt(finalC) - distilledAt(initialC)) / 100));
    }

    public Map<Double, Double> distillationCurveForCutC(double initialC, double finalC) {
        double cutFraction = fractionInBoilingRangeC(initialC, finalC);
        if (Double.isNaN(cutFraction) || cutFraction <= 1e-12) return Map.of();
        var cut = new TreeMap<Double, Double>();
        cut.put(initialC, 0.0);
        distillationVolumePercentByBoilingPointC.keySet().stream()
                .filter(point -> point > initialC && point < finalC)
                .forEach(point -> cut.put(point, (distilledAt(point) - distilledAt(initialC)) / (cutFraction * 100) * 100));
        cut.put(finalC, 100.0);
        return Map.copyOf(cut);
    }

    public Map<String, Double> elementsKgInBoilingRangeC(double initialC, double finalC, double feedMassKg) {
        if (!Double.isFinite(feedMassKg) || feedMassKg < 0) throw new IllegalArgumentException("Invalid feed mass");
        if (distillationElementMassPercentByBoilingPointC.isEmpty()) return Map.of();
        var amounts = new TreeMap<String, Double>();
        massPercent.keySet().forEach(element -> amounts.put(element,
                Math.max(0, cumulativeElementAt(finalC, element) - cumulativeElementAt(initialC, element))
                        * feedMassKg / 100));
        return Map.copyOf(amounts);
    }

    public Map<String, Double> familyVolumesInBoilingRangeC(double initialC, double finalC) {
        if (distillationFamilyVolumePercentByBoilingPointC.isEmpty()) return Map.of();
        var volumes = new TreeMap<String, Double>();
        hydrocarbonFamilyVolumePercent.keySet().forEach(family -> volumes.put(family,
                Math.max(0, cumulativeFamilyAt(finalC, family) - cumulativeFamilyAt(initialC, family))));
        return Map.copyOf(volumes);
    }

    public Map<Double, Map<String, Double>> familyDistillationCurveForCutC(double initialC, double finalC,
                                                                            Map<String, Double> recoveries,
                                                                            Map<String, Double> productFamilies) {
        if (productFamilies.isEmpty() || distillationFamilyVolumePercentByBoilingPointC.isEmpty()) return Map.of();
        var points = new TreeSet<Double>(); points.add(initialC); points.add(finalC);
        distillationVolumePercentByBoilingPointC.keySet().stream()
                .filter(point -> point > initialC && point < finalC).forEach(points::add);
        var finalRecovered = new TreeMap<String, Double>();
        var cutFamilies = familyVolumesInBoilingRangeC(initialC, finalC);
        productFamilies.keySet().forEach(family -> finalRecovered.put(family,
                cutFamilies.getOrDefault(family, 0.0) * recoveries.getOrDefault(family, 1.0)));
        double recoveredTotal = finalRecovered.values().stream().mapToDouble(Double::doubleValue).sum();
        if (recoveredTotal <= 0) return Map.of();
        var volumeCut = distillationCurveForCutC(initialC, finalC);
        var result = new TreeMap<Double, Map<String, Double>>();
        for (double point : points) {
            var raw = new TreeMap<String, Double>();
            for (String family : productFamilies.keySet()) raw.put(family,
                    Math.max(0, cumulativeFamilyAt(point, family) - cumulativeFamilyAt(initialC, family))
                            * recoveries.getOrDefault(family, 1.0));
            double rawTotal = raw.values().stream().mapToDouble(Double::doubleValue).sum();
            double volumeCumulative = volumeCut.getOrDefault(point, 0.0);
            double denominator = rawTotal <= 0 ? 1 : rawTotal;
            raw.replaceAll((family, amount) -> volumeCumulative * amount / denominator);
            result.put(point, Map.copyOf(raw));
        }
        result.put(finalC, productFamilies);
        return Map.copyOf(result);
    }

    public Map<Double, Map<String, Double>> distillationElementCurveForCutC(double initialC, double finalC,
                                                                            Map<String, Double> productAssay) {
        if (distillationElementMassPercentByBoilingPointC.isEmpty()) return Map.of();
        var cutElements = elementsKgInBoilingRangeC(initialC, finalC, 100);
        if (productAssay.entrySet().stream().anyMatch(e -> cutElements.getOrDefault(e.getKey(), 0.0) <= 0 && e.getValue() > 0))
            return Map.of();
        var points = new TreeSet<Double>(); points.add(initialC); points.add(finalC);
        distillationElementMassPercentByBoilingPointC.keySet().stream()
                .filter(point -> point > initialC && point < finalC).forEach(points::add);
        var result = new TreeMap<Double, Map<String, Double>>();
        for (double point : points) {
            var cumulative = new TreeMap<String, Double>();
            for (var element : productAssay.entrySet()) {
                double available = cutElements.getOrDefault(element.getKey(), 0.0);
                double accumulated = Math.max(0, cumulativeElementAt(point, element.getKey())
                        - cumulativeElementAt(initialC, element.getKey()));
                cumulative.put(element.getKey(), element.getValue() * accumulated / available);
            }
            result.put(point, Map.copyOf(cumulative));
        }
        return Map.copyOf(result);
    }

    private double cumulativeElementAt(double temperatureC, String element) {
        var curve = new TreeMap<>(distillationElementMassPercentByBoilingPointC);
        if (temperatureC <= curve.firstKey()) return curve.firstEntry().getValue().get(element);
        if (temperatureC >= curve.lastKey()) return curve.lastEntry().getValue().get(element);
        var lower = curve.floorEntry(temperatureC); var upper = curve.ceilingEntry(temperatureC);
        double lowerValue = lower.getValue().get(element);
        if (Double.compare(lower.getKey(), temperatureC) == 0) return lowerValue;
        double upperValue = upper.getValue().get(element);
        double portion = (temperatureC - lower.getKey()) / (upper.getKey() - lower.getKey());
        return lowerValue + portion * (upperValue - lowerValue);
    }

    private double cumulativeFamilyAt(double temperatureC, String family) {
        var curve = new TreeMap<>(distillationFamilyVolumePercentByBoilingPointC);
        if (temperatureC <= curve.firstKey()) return curve.firstEntry().getValue().get(family);
        if (temperatureC >= curve.lastKey()) return curve.lastEntry().getValue().get(family);
        var lower = curve.floorEntry(temperatureC); var upper = curve.ceilingEntry(temperatureC);
        double lowerValue = lower.getValue().get(family);
        if (Double.compare(lower.getKey(), temperatureC) == 0) return lowerValue;
        double upperValue = upper.getValue().get(family);
        double portion = (temperatureC - lower.getKey()) / (upper.getKey() - lower.getKey());
        return lowerValue + portion * (upperValue - lowerValue);
    }

    private double distilledAt(double temperatureC) {
        var curve = new TreeMap<>(distillationVolumePercentByBoilingPointC);
        if (temperatureC <= curve.firstKey()) return curve.firstEntry().getValue();
        if (temperatureC >= curve.lastKey()) return curve.lastEntry().getValue();
        var lower = curve.floorEntry(temperatureC); var upper = curve.ceilingEntry(temperatureC);
        if (Double.compare(lower.getKey(), temperatureC) == 0) return lower.getValue();
        double portion = (temperatureC - lower.getKey()) / (upper.getKey() - lower.getKey());
        return lower.getValue() + portion * (upper.getValue() - lower.getValue());
    }

    public Map<String, Double> elementsKg(double massKg) {
        requireMass(massKg);
        var result = new TreeMap<String, Double>();
        massPercent.forEach((element, percent) -> result.put(element, massKg * (percent / 100)));
        return Map.copyOf(result);
    }

    /** Element grades mix by mass; family volume shares use mass as a same-material volume proxy. */
    public OreAssay blend(double ownKg, OreAssay other, double otherKg) {
        requireMass(ownKg); requireMass(otherKg);
        double total = ownKg + otherKg;
        if (other == null || !Double.isFinite(total) || total <= 0)
            throw new IllegalArgumentException("Cannot assay an empty or invalid blend");
        if (ownKg == 0) return other;
        if (otherKg == 0 || this == other) return this;
        var percentages = new TreeMap<String, Double>();
        massPercent.forEach((element, percent) -> { if (ownKg > 0) percentages.put(element, percent * (ownKg / total)); });
        other.massPercent.forEach((element, percent) -> {
            if (otherKg > 0) percentages.merge(element, percent * (otherKg / total), Double::sum);
        });
        // A convex blend cannot exceed 100%; roundoff can put a pure element just above that bound.
        percentages.replaceAll((element, percent) -> Math.min(100, percent));
        boolean densitiesKnown = densityKgPerL != null && other.densityKgPerL != null;
        double ownVolume = volumeProxy(ownKg, densityKgPerL, densitiesKnown);
        double otherVolume = volumeProxy(otherKg, other.densityKgPerL, densitiesKnown);
        double totalVolume = ownVolume + otherVolume;
        Map<String, Double> families = blendFamilies(ownVolume, other, otherVolume, totalVolume);
        Map<Double, Double> curve = blendDistillationCurves(ownVolume, other, otherVolume, totalVolume);
        Map<Double, Map<String, Double>> elementCurve = blendDistillationElementCurves(other, ownKg, otherKg, total);
        Map<Double, Map<String, Double>> familyCurve = blendDistillationFamilyCurves(other, families,
                ownVolume, otherVolume, totalVolume);
        Double density = blendedDensity(other, total, ownKg, ownVolume, otherKg, otherVolume);
        return new OreAssay(percentages, families, curve, density, elementCurve, familyCurve);
    }

    private Map<String, Double> blendFamilies(double ownVolume, OreAssay other, double otherVolume, double totalVolume) {
        if (ownVolume == 0) return other.hydrocarbonFamilyVolumePercent;
        if (otherVolume == 0) return hydrocarbonFamilyVolumePercent;
        if (hydrocarbonFamilyVolumePercent.isEmpty() || other.hydrocarbonFamilyVolumePercent.isEmpty()) return Map.of();
        var families = new TreeMap<String, Double>();
        hydrocarbonFamilyVolumePercent.forEach((family, percent) ->
                families.put(family, percent * ownVolume / totalVolume));
        other.hydrocarbonFamilyVolumePercent.forEach((family, percent) ->
                families.merge(family, percent * otherVolume / totalVolume, Double::sum));
        return families;
    }

    private Map<Double, Double> blendDistillationCurves(double ownVolume, OreAssay other, double otherVolume, double totalVolume) {
        if (ownVolume == 0) return other.distillationVolumePercentByBoilingPointC;
        if (otherVolume == 0) return distillationVolumePercentByBoilingPointC;
        if (distillationVolumePercentByBoilingPointC.isEmpty() || other.distillationVolumePercentByBoilingPointC.isEmpty()) return Map.of();
        var points = new TreeMap<Double, Double>();
        points.putAll(distillationVolumePercentByBoilingPointC);
        other.distillationVolumePercentByBoilingPointC.keySet().forEach(point -> points.put(point, 0.0));
        var blended = new TreeMap<Double, Double>();
        for (double point : points.keySet()) blended.put(point,
                (distilledAt(point) * ownVolume + other.distilledAt(point) * otherVolume) / totalVolume);
        blended.put(blended.firstKey(), 0.0);
        blended.put(blended.lastKey(), 100.0);
        return Map.copyOf(blended);
    }

    private Map<Double, Map<String, Double>> blendDistillationElementCurves(OreAssay other, double ownKg,
                                                                             double otherKg, double totalMass) {
        if (ownKg == 0) return other.distillationElementMassPercentByBoilingPointC;
        if (otherKg == 0) return distillationElementMassPercentByBoilingPointC;
        if (distillationElementMassPercentByBoilingPointC.isEmpty()
                || other.distillationElementMassPercentByBoilingPointC.isEmpty()
                || !massPercent.keySet().equals(other.massPercent.keySet())) return Map.of();
        var points = new TreeSet<Double>(); points.addAll(distillationElementMassPercentByBoilingPointC.keySet());
        points.addAll(other.distillationElementMassPercentByBoilingPointC.keySet());
        var blended = new TreeMap<Double, Map<String, Double>>();
        for (double temperature : points) {
            var values = new TreeMap<String, Double>();
            for (String element : massPercent.keySet()) values.put(element,
                    (cumulativeElementAt(temperature, element) * ownKg
                            + other.cumulativeElementAt(temperature, element) * otherKg) / totalMass);
            blended.put(temperature, Map.copyOf(values));
        }
        var first = new TreeMap<String, Double>(); massPercent.keySet().forEach(element -> first.put(element, 0.0));
        blended.put(blended.firstKey(), Map.copyOf(first));
        blended.put(blended.lastKey(), massPercent);
        return Map.copyOf(blended);
    }

    private Map<Double, Map<String, Double>> blendDistillationFamilyCurves(OreAssay other,
                                                                            Map<String, Double> blendedFamilies,
                                                                            double ownVolume, double otherVolume,
                                                                            double totalVolume) {
        if (ownVolume == 0) return other.distillationFamilyVolumePercentByBoilingPointC;
        if (otherVolume == 0) return distillationFamilyVolumePercentByBoilingPointC;
        if (distillationFamilyVolumePercentByBoilingPointC.isEmpty()
                || other.distillationFamilyVolumePercentByBoilingPointC.isEmpty()
                || !hydrocarbonFamilyVolumePercent.keySet().equals(other.hydrocarbonFamilyVolumePercent.keySet())) return Map.of();
        var points = new TreeSet<Double>(); points.addAll(distillationFamilyVolumePercentByBoilingPointC.keySet());
        points.addAll(other.distillationFamilyVolumePercentByBoilingPointC.keySet());
        var blended = new TreeMap<Double, Map<String, Double>>();
        for (double temperature : points) {
            var values = new TreeMap<String, Double>();
            for (String family : hydrocarbonFamilyVolumePercent.keySet()) values.put(family,
                    (cumulativeFamilyAt(temperature, family) * ownVolume
                            + other.cumulativeFamilyAt(temperature, family) * otherVolume) / totalVolume);
            blended.put(temperature, Map.copyOf(values));
        }
        var first = new TreeMap<String, Double>(); hydrocarbonFamilyVolumePercent.keySet().forEach(family -> first.put(family, 0.0));
        blended.put(blended.firstKey(), Map.copyOf(first));
        blended.put(blended.lastKey(), blendedFamilies);
        return Map.copyOf(blended);
    }

    private static double volumeProxy(double massKg, Double densityKgPerL, boolean densitiesKnown) {
        return densitiesKnown ? massKg / densityKgPerL : massKg;
    }

    private Double blendedDensity(OreAssay other, double totalMass, double ownKg, double ownVolume,
                                  double otherKg, double otherVolume) {
        if (ownKg == 0) return other.densityKgPerL;
        if (otherKg == 0) return densityKgPerL;
        return densityKgPerL == null || other.densityKgPerL == null || ownVolume + otherVolume <= 0
                ? null : totalMass / (ownVolume + otherVolume);
    }

    public boolean sameComposition(OreAssay other) {
        if (this == other) return true;
        if (other == null) return false;
        if (!sameElementalComposition(other)
                || !samePercentMap(hydrocarbonFamilyVolumePercent, other.hydrocarbonFamilyVolumePercent, 1e-7)
                || !samePercentMap(distillationVolumePercentByBoilingPointC,
                other.distillationVolumePercentByBoilingPointC, 1e-7)
                || !distillationElementMassPercentByBoilingPointC.equals(
                other.distillationElementMassPercentByBoilingPointC)
                || !distillationFamilyVolumePercentByBoilingPointC.equals(
                other.distillationFamilyVolumePercentByBoilingPointC)) return false;
        return densityKgPerL == null ? other.densityKgPerL == null : other.densityKgPerL != null
                && Math.abs(densityKgPerL - other.densityKgPerL) < 1e-9;
    }

    public boolean sameElementalComposition(OreAssay other) {
        return other != null && (this == other || samePercentMap(massPercent, other.massPercent, 1e-6));
    }

    private static boolean samePercentMap(Map<?, Double> first, Map<?, Double> second, double tolerance) {
        if (first == second) return true;
        if (!first.keySet().equals(second.keySet())) return false;
        for (var entry : first.entrySet())
            if (Math.abs(entry.getValue() - second.get(entry.getKey())) >= tolerance) return false;
        return true;
    }

    private static void requireMass(double kg) {
        if (!Double.isFinite(kg) || kg < 0) throw new IllegalArgumentException("Invalid ore mass");
    }
}
