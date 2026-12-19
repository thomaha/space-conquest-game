package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.industry.FactorySizing;
import com.spaceconquest.engine.industry.PowerPlantCatalog;
import com.spaceconquest.engine.industry.ProductionEquipment;
import java.util.*;

/** Application-owned engineering generations; no global maximum or inferred prerequisite thresholds. */
public record DevelopmentDefinition(List<Generation> generations) {
    public record EquipmentNeed(String type, int minimumLevel, double quantityKg) {
        public EquipmentNeed {
            quantityKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(quantityKg);
            if (type == null || type.isBlank() || minimumLevel < 0 || !Double.isFinite(quantityKg) || quantityKg <= 0)
                throw new IllegalArgumentException("Invalid installed equipment requirement");
        }
    }
    /** Complete cumulative bill, scaled from the application's size-one requirements. */
    public record SizeDefinition(Map<String, Double> materialsKg, List<EquipmentNeed> equipment,
                                 double constructionWork, double expansionWork) {
        public SizeDefinition {
            materialsKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(materialsKg);
            equipment = List.copyOf(equipment);
            if (materialsKg.isEmpty() || materialsKg.values().stream().anyMatch(v -> !Double.isFinite(v) || v <= 0)
                    || !Double.isFinite(constructionWork) || constructionWork <= 0 || !Double.isFinite(expansionWork) || expansionWork <= 0
                    || equipment.stream().map(EquipmentNeed::type).distinct().count() != equipment.size())
                throw new IllegalArgumentException("Invalid factory size bill");
        }
        public SizeDefinition scaled(double multiplier) {
            var materials = new HashMap<String, Double>();
            materialsKg.forEach((id, kg) -> materials.put(id, kg * multiplier));
            return new SizeDefinition(materials, equipment.stream().map(e -> new EquipmentNeed(e.type(), e.minimumLevel(),
                    e.quantityKg() * multiplier)).toList(), constructionWork * multiplier, expansionWork * multiplier);
        }
    }
    public record Generation(int level, double researchPoints, Map<String, Integer> researchRequirements,
                             Map<String, Integer> constructionRequirements, Map<String, Integer> productRequirements,
                             Map<Integer, SizeDefinition> sizes, IndustryRecipeCatalog.Recipe recipe, PowerPlantCatalog.Plant powerPlant,
                             com.spaceconquest.engine.industry.ConstructionCapability construction,
                             Map<String, EquipmentRecoveryProfile> equipmentRecoveryProfiles,
                             Map<String, EquipmentRecoveryProfile> constructionRecoveryProfiles,
                             List<Map<String, Integer>> alternativeResearchRequirements,
                             Double minimumStructuralMaterialIntegrity) {
        public Generation(int level, double researchPoints, Map<String, Integer> researchRequirements,
                          Map<String, Integer> constructionRequirements, Map<String, Integer> productRequirements,
                          Map<Integer, SizeDefinition> sizes, IndustryRecipeCatalog.Recipe recipe,
                          PowerPlantCatalog.Plant powerPlant,
                          com.spaceconquest.engine.industry.ConstructionCapability construction,
                          Map<String, EquipmentRecoveryProfile> equipmentRecoveryProfiles,
                          Map<String, EquipmentRecoveryProfile> constructionRecoveryProfiles,
                          List<Map<String, Integer>> alternativeResearchRequirements) {
            this(level, researchPoints, researchRequirements, constructionRequirements, productRequirements, sizes,
                    recipe, powerPlant, construction, equipmentRecoveryProfiles, constructionRecoveryProfiles,
                    alternativeResearchRequirements, null);
        }
        public Generation(int level, double researchPoints, Map<String, Integer> researchRequirements,
                          Map<String, Integer> constructionRequirements, Map<String, Integer> productRequirements,
                          Map<Integer, SizeDefinition> sizes, IndustryRecipeCatalog.Recipe recipe, PowerPlantCatalog.Plant powerPlant,
                          com.spaceconquest.engine.industry.ConstructionCapability construction,
                          Map<String, EquipmentRecoveryProfile> equipmentRecoveryProfiles,
                          Map<String, EquipmentRecoveryProfile> constructionRecoveryProfiles) {
            this(level, researchPoints, researchRequirements, constructionRequirements, productRequirements,
                    sizes, recipe, powerPlant, construction, equipmentRecoveryProfiles,
                    constructionRecoveryProfiles, List.of());
        }
        public Generation(int level, double researchPoints, Map<String, Integer> researchRequirements,
                          Map<String, Integer> constructionRequirements, Map<String, Integer> productRequirements,
                          Map<Integer, SizeDefinition> sizes, IndustryRecipeCatalog.Recipe recipe, PowerPlantCatalog.Plant powerPlant,
                          com.spaceconquest.engine.industry.ConstructionCapability construction,
                          Map<String, EquipmentRecoveryProfile> equipmentRecoveryProfiles) {
            this(level, researchPoints, researchRequirements, constructionRequirements, productRequirements, sizes,
                    recipe, powerPlant, construction, equipmentRecoveryProfiles, Map.of());
        }
        public Generation(int level, double researchPoints, Map<String, Integer> researchRequirements,
                          Map<String, Integer> constructionRequirements, Map<String, Integer> productRequirements,
                          Map<Integer, SizeDefinition> sizes, IndustryRecipeCatalog.Recipe recipe,
                          PowerPlantCatalog.Plant powerPlant,
                          com.spaceconquest.engine.industry.ConstructionCapability construction) {
            this(level, researchPoints, researchRequirements, constructionRequirements, productRequirements,
                    sizes, recipe, powerPlant, construction, Map.of());
        }
        public Generation(int level, double researchPoints, Map<String, Integer> researchRequirements,
                          Map<String, Integer> constructionRequirements, Map<String, Integer> productRequirements,
                          Map<Integer, SizeDefinition> sizes, IndustryRecipeCatalog.Recipe recipe, PowerPlantCatalog.Plant powerPlant) {
            this(level, researchPoints, researchRequirements, constructionRequirements, productRequirements, sizes, recipe, powerPlant, null);
        }
        public Generation(int level, double researchPoints, Map<String, Integer> researchRequirements,
                          Map<String, Integer> constructionRequirements, Map<String, Integer> productRequirements,
                          Map<Integer, SizeDefinition> sizes, IndustryRecipeCatalog.Recipe recipe) {
            this(level, researchPoints, researchRequirements, constructionRequirements, productRequirements, sizes, recipe, null);
        }
        public boolean facility() { return recipe != null || powerPlant != null; }
        public ProductionEquipment equipmentTemplate(String applicationId) {
            return recipe != null ? recipe.work().equipment() : powerPlant == null ? null
                    : new ProductionEquipment(applicationId + "_units", "GENERATION", powerPlant.kwPerTier() * 24,
                    powerPlant.requiredWorkers(), powerPlant.workerProfessionId(), 0, 1, 1);
        }
        public Generation(int level, double researchPoints, Map<String, Integer> researchRequirements,
                          Map<String, Integer> constructionRequirements, Map<String, Integer> productRequirements,
                          List<EquipmentNeed> equipment, IndustryRecipeCatalog.Recipe recipe) {
            this(level, researchPoints, researchRequirements, constructionRequirements, productRequirements,
                    recipe == null ? Map.of() : Map.of(1, new SizeDefinition(recipe.infrastructure().constructionMaterialsKg(), equipment,
                            recipe.infrastructure().constructionWorkPerTier(), recipe.infrastructure().expansionWorkPerTier())), recipe);
        }
        public Generation {
            researchRequirements = levels(researchRequirements);
            constructionRequirements = levels(constructionRequirements);
            productRequirements = levels(productRequirements);
            equipmentRecoveryProfiles = equipmentRecoveryProfiles == null ? Map.of() : Map.copyOf(equipmentRecoveryProfiles);
            constructionRecoveryProfiles = constructionRecoveryProfiles == null ? Map.of() : Map.copyOf(constructionRecoveryProfiles);
            alternativeResearchRequirements = alternativeResearchRequirements == null ? List.of()
                    : alternativeResearchRequirements.stream().map(DevelopmentDefinition::levels).toList();
            if (minimumStructuralMaterialIntegrity != null
                    && (!Double.isFinite(minimumStructuralMaterialIntegrity) || minimumStructuralMaterialIntegrity <= 0))
                throw new IllegalArgumentException("Invalid minimum structural material integrity requirement");
            if (alternativeResearchRequirements.stream().anyMatch(Map::isEmpty))
                throw new IllegalArgumentException("Alternative research requirement groups cannot be empty");
            sizes = sizes == null ? Map.of() : Map.copyOf(sizes);
            if (sizes.keySet().stream().anyMatch(size -> size < 1)) throw new IllegalArgumentException("Invalid factory size level");
            if (level < 0 || !Double.isFinite(researchPoints) || (level == 0 ? researchPoints != 0 : researchPoints <= 0))
                throw new IllegalArgumentException("Invalid development generation");
            if (recipe != null && (recipe.work() == null || recipe.infrastructure() == null || recipe.minTier() != 1))
                throw new IllegalArgumentException("Developed factories need work and infrastructure at capacity tier one");
            if (recipe != null && powerPlant != null) throw new IllegalArgumentException("A generation declares one facility capability");
            if ((recipe != null || powerPlant != null) && (!sizes.containsKey(1) || !sizes.get(1).materialsKg().equals(
                    recipe != null ? recipe.infrastructure().constructionMaterialsKg() : powerPlant.constructionMaterialsKg())))
                throw new IllegalArgumentException("Factory size one must declare the base construction bill");
            if (recipe != null || powerPlant != null) {
                var base = sizes.get(1); var scaled = new HashMap<Integer, SizeDefinition>();
                for (int size = 1; size <= FactorySizing.MAX_SIZE; size++) scaled.put(size, base.scaled(FactorySizing.multiplier(size)));
                if (sizes.entrySet().stream().anyMatch(entry -> !matchesRoundedSize(entry.getValue(),
                        scaled.get(entry.getKey()), FactorySizing.multiplier(entry.getKey()))))
                    throw new IllegalArgumentException("Size bills must follow the shared factory size policy");
                sizes = Map.copyOf(scaled);
            }
            if (level == 0 && (!researchRequirements.isEmpty() || !constructionRequirements.isEmpty() || !productRequirements.isEmpty()))
                throw new IllegalArgumentException("Bootstrap generation cannot require research");
            if ((recipe != null || powerPlant != null) && level > 0 && sizes.values().stream().anyMatch(size -> size.equipment().isEmpty()
                    || size.equipment().stream().anyMatch(e -> e.minimumLevel() < level - 1)))
                throw new IllegalArgumentException("Installed tool requirements must support target sophistication minus one");
        }
        public SizeDefinition size(int sizeLevel) { return sizes.get(sizeLevel); }
        public List<EquipmentNeed> equipment() { return size(1) == null ? List.of() : size(1).equipment(); }
    }

    private static boolean matchesRoundedSize(SizeDefinition actual, SizeDefinition expected, double multiplier) {
        if (actual == null || expected == null || !actual.materialsKg().keySet().equals(expected.materialsKg().keySet())
                || actual.equipment().size() != expected.equipment().size()) return false;
        double tolerance = (multiplier + 1) * 0.5 + 1e-6;
        for (String material : expected.materialsKg().keySet())
            if (Math.abs(actual.materialsKg().get(material) - expected.materialsKg().get(material)) > tolerance) return false;
        var expectedEquipment = expected.equipment().stream().collect(java.util.stream.Collectors.toMap(
                EquipmentNeed::type, need -> need));
        for (var need : actual.equipment()) {
            var reference = expectedEquipment.get(need.type());
            if (reference == null || need.minimumLevel() != reference.minimumLevel()
                    || Math.abs(need.quantityKg() - reference.quantityKg()) > tolerance) return false;
        }
        return close(actual.constructionWork(), expected.constructionWork())
                && close(actual.expansionWork(), expected.expansionWork());
    }

    private static boolean close(double actual, double expected) {
        return Math.abs(actual - expected) <= Math.max(1e-6, Math.abs(expected) * 1e-9);
    }

    public DevelopmentDefinition {
        generations = List.copyOf(generations);
        var seen = new HashSet<Integer>();
        if (generations.isEmpty() || generations.stream().anyMatch(g -> !seen.add(g.level())))
            throw new IllegalArgumentException("Missing or duplicate development generations");
    }
    public Generation generation(int level) {
        for (var generation : generations) if (generation.level() == level) return generation;
        return null;
    }
    private static Map<String, Integer> levels(Map<String, Integer> values) {
        var result = values == null ? Map.<String, Integer>of() : Map.copyOf(values);
        if (result.entrySet().stream().anyMatch(e -> e.getKey().isBlank() || e.getValue() <= 0))
            throw new IllegalArgumentException("Invalid supporting development level");
        return result;
    }
}
