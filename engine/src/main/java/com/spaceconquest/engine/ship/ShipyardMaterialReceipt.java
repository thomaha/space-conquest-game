package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.PhysicalUnitRounding;
import com.spaceconquest.engine.industry.MaterialGradePolicy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Actual graded stocks delivered into one completed ship's captured assembly bill. */
public record ShipyardMaterialReceipt(Map<String, Double> frameMaterialsKg,
        Map<String, Double> armorMaterialsKg, Map<String, Double> returnProtectionMaterialsKg,
        Map<String, Double> integrationMaterialsKg,
        Map<String, Map<String, Double>> componentMaterialsKg, Map<String, Double> allMaterialsKg) {
    public ShipyardMaterialReceipt(Map<String, Double> frameMaterialsKg, Map<String, Double> armorMaterialsKg,
            Map<String, Double> integrationMaterialsKg, Map<String, Map<String, Double>> componentMaterialsKg,
            Map<String, Double> allMaterialsKg) {
        this(frameMaterialsKg, armorMaterialsKg, Map.of(), integrationMaterialsKg, componentMaterialsKg, allMaterialsKg);
    }
    private record Demand(String category, String requiredMaterialId, double kilograms) {}

    public ShipyardMaterialReceipt {
        frameMaterialsKg = immutable(frameMaterialsKg);
        armorMaterialsKg = immutable(armorMaterialsKg);
        returnProtectionMaterialsKg = immutable(returnProtectionMaterialsKg);
        integrationMaterialsKg = immutable(integrationMaterialsKg);
        componentMaterialsKg = nestedImmutable(componentMaterialsKg);
        allMaterialsKg = immutable(allMaterialsKg);
    }

    public static ShipyardMaterialReceipt capture(ShipDesign design, Map<String, Double> deliveredSourcesKg) {
        var assembly = design.assembly();
        if (assembly == null) {
            var legacyMaterials = deliveredSourcesKg == null ? Map.<String, Double>of() : deliveredSourcesKg;
            return new ShipyardMaterialReceipt(legacyMaterials, Map.of(), Map.of(), Map.of(), Map.of(), legacyMaterials);
        }
        var demands = new ArrayList<Demand>();
        collect(demands, "frame", assembly.frame().materialsKg());
        collect(demands, "armor", assembly.armor().materialsKg());
        collect(demands, "returnProtection", assembly.returnProtection().materialsKg());
        collect(demands, "integration", assembly.integration().materialsKg());
        for (var installation : assembly.installations())
            collect(demands, installation.id(), installation.production().materialsKg());
        var categories = allocate(demands, deliveredSourcesKg);
        return new ShipyardMaterialReceipt(categories.getOrDefault("frame", Map.of()),
                categories.getOrDefault("armor", Map.of()), categories.getOrDefault("returnProtection", Map.of()),
                categories.getOrDefault("integration", Map.of()),
                componentReceipts(assembly, categories), flatten(categories));
    }

    public static ShipyardMaterialReceipt afterRefit(ShipyardMaterialReceipt previous, ShipDesign source,
            ShipDesign target, ShipModelComparison changes, Map<String, Double> deliveredSourcesKg) {
        var old = previous == null ? capture(source, Map.of()) : previous;
        var changedDemands = new ArrayList<Demand>();
        if (changes.structuralChange()) collect(changedDemands, "frame", target.assembly().frame().materialsKg());
        if (changes.armorChange()) collect(changedDemands, "armor", target.assembly().armor().materialsKg());
        if (changes.returnProtectionChange()) collect(changedDemands, "returnProtection", target.assembly().returnProtection().materialsKg());
        for (var change : changes.components())
            if (change.kind() == ShipModelComparison.Kind.ADDED || change.kind() == ShipModelComparison.Kind.REPLACED)
                collect(changedDemands, change.target().id(), change.target().production().materialsKg());
        var changed = allocate(changedDemands, deliveredSourcesKg);

        var frame = changes.structuralChange() ? changed.getOrDefault("frame", Map.of()) : old.frameMaterialsKg();
        var armor = changes.armorChange() ? changed.getOrDefault("armor", Map.of()) : old.armorMaterialsKg();
        var returnProtection = changes.returnProtectionChange()
                ? changed.getOrDefault("returnProtection", Map.of()) : old.returnProtectionMaterialsKg();
        var components = new HashMap<String, Map<String, Double>>();
        var sourceComponents = installationMap(source.assembly());
        for (var installation : target.assembly().installations()) {
            String previousId = changes.retainedIdentities().get(installation.id());
            Map<String, Double> materials = previousId == null
                    ? changed.getOrDefault(installation.id(), installation.production().materialsKg())
                    : old.componentMaterialsKg().getOrDefault(previousId,
                            sourceComponents.get(previousId).production().materialsKg());
            components.put(installation.id(), materials);
        }
        var integration = old.integrationMaterialsKg();
        var all = new HashMap<String, Double>();
        merge(all, frame); merge(all, armor); merge(all, returnProtection); merge(all, integration);
        components.values().forEach(materials -> merge(all, materials));
        return new ShipyardMaterialReceipt(frame, armor, returnProtection, integration, components, all);
    }

    private static Map<String, ShipComponentInstallation> installationMap(ShipBlueprintAssembly assembly) {
        var result = new HashMap<String, ShipComponentInstallation>();
        assembly.installations().forEach(item -> result.put(item.id(), item));
        return result;
    }

    private static Map<String, Map<String, Double>> allocate(List<Demand> demands, Map<String, Double> deliveredSourcesKg) {
        var sources = new HashMap<String, Double>();
        if (deliveredSourcesKg != null) sources.putAll(deliveredSourcesKg);
        var catalog = MaterialGradePolicy.catalog();
        demands.sort(Comparator.<Demand>comparingInt(demand ->
                MaterialGradePolicy.minimumGrade(demand.requiredMaterialId(), catalog)).reversed()
                .thenComparing(Demand::requiredMaterialId).thenComparing(Demand::category));
        var categories = new HashMap<String, Map<String, Double>>();
        for (var demand : demands) allocate(demand, sources, catalog, categories);
        return categories;
    }

    private static void collect(List<Demand> demands, String category, Map<String, Double> bill) {
        bill.forEach((material, kg) -> demands.add(new Demand(category, material, kg)));
    }

    private static void allocate(Demand demand, Map<String, Double> sources, List<com.spaceconquest.engine.Material> catalog,
                                 Map<String, Map<String, Double>> categories) {
        double needed = demand.kilograms();
        var receipt = categories.computeIfAbsent(demand.category(), ignored -> new HashMap<>());
        for (String candidate : MaterialGradePolicy.qualifyingMaterialIds(demand.requiredMaterialId(), catalog)) {
            double amount = Math.min(needed, Math.max(0, sources.getOrDefault(candidate, 0.0)));
            if (amount <= 0) continue;
            receipt.merge(candidate, amount, Double::sum);
            sources.merge(candidate, -amount, Double::sum);
            needed -= amount;
            if (needed <= 1e-7) break;
        }
        if (needed > 1e-7) receipt.merge(demand.requiredMaterialId(), needed, Double::sum);
    }

    private static Map<String, Map<String, Double>> componentReceipts(ShipBlueprintAssembly assembly,
            Map<String, Map<String, Double>> categories) {
        var result = new HashMap<String, Map<String, Double>>();
        for (var installation : assembly.installations())
            result.put(installation.id(), categories.getOrDefault(installation.id(), Map.of()));
        return result;
    }

    private static Map<String, Double> flatten(Map<String, Map<String, Double>> categories) {
        var result = new HashMap<String, Double>();
        categories.values().forEach(materials -> materials.forEach((id, kg) -> result.merge(id, kg, Double::sum)));
        return result;
    }

    private static void merge(Map<String, Double> target, Map<String, Double> source) {
        source.forEach((id, kg) -> target.merge(id, kg, Double::sum));
    }

    private static Map<String, Double> immutable(Map<String, Double> source) {
        return PhysicalUnitRounding.kilograms(source);
    }

    private static Map<String, Map<String, Double>> nestedImmutable(Map<String, Map<String, Double>> source) {
        if (source == null) return Map.of();
        var result = new HashMap<String, Map<String, Double>>();
        source.forEach((key, materials) -> result.put(key, immutable(materials)));
        return Map.copyOf(result);
    }
}
