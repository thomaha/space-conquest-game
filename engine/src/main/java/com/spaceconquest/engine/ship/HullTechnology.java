package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.technology.ApplicationProduction;
import java.io.*;
import java.util.*;

/** Application-defined structural capacity, independent of ship roles and class names. */
public record HullTechnology(boolean baseline, int defaultCapacity, int maximumCapacity,
        double frameVolumeLitersPerCapacity, double baseStructuralStrength, double structuralStrengthMultiplier, ShipAssemblyTechnology assemblyTechnology,
        ShipRefitTechnology refitTechnology, ShipRetirementTechnology retirementTechnology,
        double maximumArmorThicknessCm) {
    public HullTechnology(boolean baseline, int defaultCapacity, int maximumCapacity, double frameVolumeLitersPerCapacity,
            double baseStructuralStrength, double structuralStrengthMultiplier, ShipAssemblyTechnology assemblyTechnology, ShipRefitTechnology refitTechnology) {
        this(baseline, defaultCapacity, maximumCapacity, frameVolumeLitersPerCapacity, baseStructuralStrength, structuralStrengthMultiplier,
                assemblyTechnology, refitTechnology, null, 10.0);
    }
    public HullTechnology(boolean baseline, int defaultCapacity, int maximumCapacity, double frameVolumeLitersPerCapacity,
            double baseStructuralStrength, double structuralStrengthMultiplier, ShipAssemblyTechnology assemblyTechnology,
            ShipRefitTechnology refitTechnology, ShipRetirementTechnology retirementTechnology) {
        this(baseline, defaultCapacity, maximumCapacity, frameVolumeLitersPerCapacity, baseStructuralStrength,
                structuralStrengthMultiplier, assemblyTechnology, refitTechnology, retirementTechnology, 10.0);
    }
    public HullTechnology {
        if (defaultCapacity < 1 || maximumCapacity < defaultCapacity || !Double.isFinite(frameVolumeLitersPerCapacity) || frameVolumeLitersPerCapacity <= 0
                || !Double.isFinite(baseStructuralStrength) || baseStructuralStrength <= 0
                || !Double.isFinite(structuralStrengthMultiplier) || structuralStrengthMultiplier <= 0
                || !Double.isFinite(maximumArmorThicknessCm) || maximumArmorThicknessCm <= 0)
            throw new IllegalArgumentException("Invalid hull engineering capability");
    }
    private record Entry(String foundation, TechnicalApplication application) {}
    private static final class Loaded {
        static final List<Entry> ENTRIES = read();
        static final Map<String, Material> MATERIALS = readMaterials();
        static List<Entry> read() {
            try {
                var result = new ArrayList<Entry>();
                for (var technology : DataModelLoader.loadTechnologies()) for (var app : technology.applications())
                    if (app.hullTechnology() != null) result.add(new Entry(technology.id(), app));
                if (result.stream().filter(entry -> entry.application().hullTechnology().baseline()).count() != 1)
                    throw new IllegalArgumentException("Exactly one baseline hull application is required");
                return List.copyOf(result);
            } catch (IOException failure) { throw new UncheckedIOException(failure); }
        }
        static Map<String, Material> readMaterials() {
            try { return DataModelLoader.loadMaterials().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(Material::id, material -> material)); }
            catch (IOException failure) { throw new UncheckedIOException(failure); }
        }
    }
    public static int initialCapacity() {
        return Loaded.ENTRIES.stream().filter(entry -> entry.application().hullTechnology().baseline()).findFirst().orElseThrow().application().hullTechnology().defaultCapacity();
    }
    public static String baselineStructuralMaterialId() {
        return baselineStructuralMaterialIds().getFirst();
    }
    public static List<String> baselineStructuralMaterialIds() {
        var baseline = Loaded.ENTRIES.stream().filter(entry -> entry.application().hullTechnology().baseline())
                .findFirst().orElseThrow().application().hullTechnology();
        return effectiveAssemblyTechnology(baseline).frameMaterialIds();
    }
    public static ShipAssemblyTechnology assemblyTechnology(ShipHullFrame frame) {
        var baseline = Loaded.ENTRIES.stream().filter(entry -> entry.application().hullTechnology().baseline()).findFirst().orElseThrow().application().hullTechnology().assemblyTechnology();
        var specific = Loaded.ENTRIES.stream().filter(entry -> entry.application().id().equals(frame.applicationId()))
                .map(entry -> entry.application().hullTechnology().assemblyTechnology()).filter(Objects::nonNull).findFirst().orElse(baseline);
        if (specific == null) throw new IllegalStateException("Missing application assembly rules");
        return withBaselineCapabilities(specific, baseline);
    }
    public static double maximumArmorThicknessCm(ShipHullFrame frame) {
        if (frame == null) return 0;
        return Loaded.ENTRIES.stream().filter(entry -> entry.application().id().equals(frame.applicationId()))
                .mapToDouble(entry -> entry.application().hullTechnology().maximumArmorThicknessCm())
                .findFirst().orElseGet(() -> Loaded.ENTRIES.stream()
                        .filter(entry -> entry.application().hullTechnology().baseline())
                        .mapToDouble(entry -> entry.application().hullTechnology().maximumArmorThicknessCm())
                        .findFirst().orElse(10.0));
    }
    public static double maximumArmorThicknessCm(GameState state, String ownerId, String materialId, int capacity) {
        ShipHullFrame frame = frame(state, ownerId, materialId, capacity);
        if (frame != null) return maximumArmorThicknessCm(frame);
        return Loaded.ENTRIES.stream().filter(entry -> entry.application().hullTechnology().baseline())
                .mapToDouble(entry -> entry.application().hullTechnology().maximumArmorThicknessCm())
                .findFirst().orElse(10.0);
    }
    private static ShipAssemblyTechnology withBaselineCapabilities(ShipAssemblyTechnology specific,
            ShipAssemblyTechnology baseline) {
        return new ShipAssemblyTechnology(specific.frameMaterialsPerKg(), specific.componentMaterialsPerKg(),
                specific.frameMaterialIds(), specific.frameWorkPerKg(), specific.armorWorkPerKg(),
                specific.componentWorkPerKg(), specific.installationWorkPerSlot(), specific.minimumFrameWork(),
                specific.armorKgPerCapacityCm(), positive(specific.internalVolumeM3PerCapacity(), baseline.internalVolumeM3PerCapacity()),
                positive(specific.defaultHullLengthToDiameterRatio(), baseline.defaultHullLengthToDiameterRatio()),
                specific.defaultHullNoseLengthToDiameterRatio() > 0 ? specific.defaultHullNoseLengthToDiameterRatio()
                        : baseline.defaultHullNoseLengthToDiameterRatio(),
                positive(specific.returnProtectionKgPerSquareMeter(), baseline.returnProtectionKgPerSquareMeter()),
                specific.returnProtectionMaterialFamily() == null ? baseline.returnProtectionMaterialFamily() : specific.returnProtectionMaterialFamily(),
                specific.returnProtectionApplicationId() == null ? baseline.returnProtectionApplicationId() : specific.returnProtectionApplicationId(),
                positive(specific.returnProtectionWorkPerKg(), baseline.returnProtectionWorkPerKg()),
                specific.returnProtectionAttachmentMaterialsKgPerSquareMeter().isEmpty()
                        ? baseline.returnProtectionAttachmentMaterialsKgPerSquareMeter()
                        : specific.returnProtectionAttachmentMaterialsKgPerSquareMeter(),
                specific.returnProtectionAttachmentApplicationIds().isEmpty()
                        ? baseline.returnProtectionAttachmentApplicationIds()
                        : specific.returnProtectionAttachmentApplicationIds(),
                specific.returnProtectionWearFractionPerEntry() > 0 ? specific.returnProtectionWearFractionPerEntry()
                        : baseline.returnProtectionWearFractionPerEntry());
    }
    private static double positive(double selected, double fallback) { return selected > 0 ? selected : fallback; }
    public static ShipHullGeometry defaultGeometry(ShipHullFrame frame) {
        var policy = assemblyTechnology(frame);
        return defaultGeometry(frame.totalSlots(), policy);
    }
    public static ShipHullGeometry defaultGeometryForCapacity(int capacity) {
        var baseline = Loaded.ENTRIES.stream().filter(entry -> entry.application().hullTechnology().baseline())
                .findFirst().orElseThrow().application().hullTechnology();
        return defaultGeometry(capacity, effectiveAssemblyTechnology(baseline));
    }
    private static ShipHullGeometry defaultGeometry(int capacity, ShipAssemblyTechnology policy) {
        if (capacity < 1 || policy.internalVolumeM3PerCapacity() <= 0 || policy.defaultHullLengthToDiameterRatio() <= 0) return null;
        double volume = capacity * policy.internalVolumeM3PerCapacity();
        double cylinderRatio = policy.defaultHullLengthToDiameterRatio();
        double noseRatio = policy.defaultHullNoseLengthToDiameterRatio();
        double radius = Math.cbrt(volume / (Math.PI * (2 * cylinderRatio + 2 * noseRatio / 3)));
        return new ShipHullGeometry(2 * cylinderRatio * radius, 2 * radius, 2 * noseRatio * radius);
    }
    public static boolean geometryFits(ShipHullFrame frame, ShipHullGeometry geometry) {
        if (frame == null || geometry == null) return false;
        double requiredVolume = frame.totalSlots() * assemblyTechnology(frame).internalVolumeM3PerCapacity();
        return requiredVolume > 0 && geometry.internalVolumeM3() + 1e-7 >= requiredVolume;
    }
    private static ShipAssemblyTechnology effectiveAssemblyTechnology(HullTechnology hull) {
        if (hull.assemblyTechnology() != null) return hull.assemblyTechnology();
        return Loaded.ENTRIES.stream().filter(entry -> entry.application().hullTechnology().baseline())
                .findFirst().orElseThrow().application().hullTechnology().assemblyTechnology();
    }
    public static ShipRefitTechnology refitTechnology(ShipHullFrame frame) {
        var baseline = Loaded.ENTRIES.stream().filter(entry -> entry.application().hullTechnology().baseline()).findFirst().orElseThrow().application().hullTechnology().refitTechnology();
        var specific = Loaded.ENTRIES.stream().filter(entry -> entry.application().id().equals(frame.applicationId()))
                .map(entry -> entry.application().hullTechnology().refitTechnology()).filter(Objects::nonNull).findFirst().orElse(baseline);
        if (specific == null) throw new IllegalStateException("Missing application refit rules");
        return specific;
    }
    public static ShipRetirementTechnology retirementTechnology(ShipHullFrame frame) {
        var baseline = Loaded.ENTRIES.stream().filter(entry -> entry.application().hullTechnology().baseline()).findFirst().orElseThrow().application().hullTechnology().retirementTechnology();
        var specific = Loaded.ENTRIES.stream().filter(entry -> entry.application().id().equals(frame.applicationId()))
                .map(entry -> entry.application().hullTechnology().retirementTechnology()).filter(Objects::nonNull).findFirst().orElse(baseline);
        if (specific == null) throw new IllegalStateException("Missing application retirement rules");
        return specific;
    }
    private static List<Entry> available(GameState state, String ownerId) {
        if (state == null || ownerId == null) return List.of();
        var known = state.developmentKnowledge().knownIds(state, ownerId);
        return Loaded.ENTRIES.stream().filter(entry -> entry.application().hullTechnology().baseline()
                || known.contains(entry.foundation()) && known.contains(entry.application().id())
                && known.containsAll(entry.application().requiredTechnologies()))
                .filter(entry -> ShipApplicationProduction.requirementsMet(state, ownerId, entry.application().id()))
                .toList();
    }
    private static int limit(GameState state, String ownerId, Entry entry) {
        double effect = ApplicationProduction.modifiersForOwner(state, ownerId, entry.application().id()).effectMultiplier();
        double limit = Math.floor(entry.application().hullTechnology().maximumCapacity() * effect);
        if (!Double.isFinite(limit) || limit < 1 || limit > Integer.MAX_VALUE) throw new IllegalArgumentException("Invalid researched hull capacity");
        return (int) limit;
    }
    public static int maximumCapacity(GameState state, String ownerId) {
        return available(state, ownerId).stream().mapToInt(entry -> limit(state, ownerId, entry)).max().orElse(0);
    }
    public static boolean canBuild(GameState state, String ownerId, ShipHullFrame frame) {
        return frame == null || available(state, ownerId).stream().anyMatch(entry -> entry.application().id().equals(frame.applicationId())
                && frame.totalSlots() <= limit(state, ownerId, entry));
    }
    public static boolean supportsStructuralMaterial(GameState state, String ownerId, String materialId, int capacity) {
        return available(state, ownerId).stream().anyMatch(entry -> capacity <= limit(state, ownerId, entry)
                && effectiveAssemblyTechnology(entry.application().hullTechnology()).frameMaterialIds().contains(materialId));
    }
    public static ShipHullFrame frame(GameState state, String ownerId, String material, int capacity) {
        if (capacity < 1) return null;
        var entry = available(state, ownerId).stream().filter(item -> capacity <= limit(state, ownerId, item))
                .filter(item -> effectiveAssemblyTechnology(item.application().hullTechnology()).frameMaterialIds().contains(material))
                .max(Comparator.comparingDouble(item -> item.application().hullTechnology().structuralStrengthMultiplier()
                        * ApplicationProduction.modifiersForOwner(state, ownerId, item.application().id()).effectMultiplier())).orElse(null);
        if (entry == null) return null;
        var data = entry.application().hullTechnology();
        var assembly = effectiveAssemblyTechnology(data);
        String structuralMaterial = assembly.frameMaterialIds().contains(material) ? material : null;
        if (structuralMaterial == null) return null;
        Material stock = Loaded.MATERIALS.get(structuralMaterial);
        if (stock == null || !Double.isFinite(stock.weightPerUnit()) || stock.weightPerUnit() <= 0) return null;
        double effect = ApplicationProduction.modifiersForOwner(state, ownerId, entry.application().id()).effectMultiplier();
        double frameMassKg = capacity * data.frameVolumeLitersPerCapacity() * stock.weightPerUnit();
        return new ShipHullFrame("hull_" + capacity, "Custom hull", capacity, structuralMaterial, frameMassKg,
                data.baseStructuralStrength(), entry.application().id(), limit(state, ownerId, entry), data.structuralStrengthMultiplier() * effect);
    }
}
