package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.economy.HouseholdDemandPolicy;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Plans local startup production by following recipe outputs and material inputs. */
final class StartingWorkforcePlanner {
    record HouseholdProduction(Map<String, Double> outputs, Map<String, Double> inputs) {}

    static HouseholdProduction householdProduction(StartingEconomySetup setup, HouseholdDemandPolicy.Needs needs) {
        var outputs = new HashMap<String, Double>();
        var producers = new HashSet<String>();
        setup.householdAssemblies().forEach(a -> producers.add(a.outputMaterial()));
        for (var assembly : setup.householdAssemblies())
            outputs.merge(assembly.outputMaterial(), needsField(needs, assembly.needsField()), Double::sum);
        var inputs = new HashMap<String, Double>();
        for (var assembly : setup.householdAssemblies()) {
            var recipe = IndustryRecipeCatalog.find(assembly.application());
            double output = recipe.outputsKg().getOrDefault(assembly.outputMaterial(), 0.0);
            if (output <= 0) throw new IllegalArgumentException("Opening assembly does not produce " + assembly.outputMaterial());
            double batches = outputs.getOrDefault(assembly.outputMaterial(), 0.0) / output;
            recipe.inputsKg().forEach((material, kg) -> {
                if (producers.contains(material)) outputs.merge(material, kg * batches, Double::sum);
                else inputs.merge(material, kg * batches, Double::sum);
            });
        }
        return new HouseholdProduction(Map.copyOf(outputs), Map.copyOf(inputs));
    }

    static Map<String, Integer> plan(StartingEconomySetup setup, GameStartScenario scenario, int tier,
                                     Map<String, Double> basicNeeds, HouseholdProduction assembly,
                                     java.util.List<StartingEconomySetup.Facility> facilities) {
        var suppliers = new HashMap<String, StartingEconomySetup.Facility>();
        var recipes = new HashMap<String, IndustryRecipeCatalog.Recipe>();
        for (var facility : facilities) {
            if (facility.job() == null) continue;
            var recipe = DevelopmentKnowledge.definition(facility.application()).generation(1).recipe();
            if (recipe == null) continue;
            String output = setup.workforceOutputMaterials().get(facility.job());
            if (output == null || !recipe.outputsKg().containsKey(output))
                throw new IllegalArgumentException("No configured workforce output for " + facility.job()
                        + " in " + setup.workforceOutputMaterials());
            var previous = suppliers.putIfAbsent(output, facility);
            if (previous != null) throw new IllegalArgumentException("Ambiguous opening supplier for " + output);
            recipes.put(facility.job(), recipe);
        }
        var demand = new HashMap<String, Double>();
        basicNeeds.forEach((material, kg) -> {
            if (!setup.excludedBasicDemandMaterials().contains(material)) demand.merge(material, kg, Double::sum);
        });
        assembly.outputs().forEach((material, kg) -> demand.merge(material, kg, Double::sum));
        var outputDemand = new HashMap<String, Double>();
        demand.forEach((material, kg) -> require(material, kg, suppliers, recipes, outputDemand, new HashSet<>(),
                setup.maximumSupplierDepth()));
        double scenarioThroughput = setup.scenarioThroughputMultiplier().getOrDefault(scenario, 1.0);
        double tierThroughput = Math.pow(setup.tierThroughputMultiplier(), tier - 1);
        var result = new HashMap<String, Integer>();
        for (var entry : outputDemand.entrySet()) {
            var facility = suppliers.get(entry.getKey());
            var recipe = recipes.get(facility.job());
            double capacity = outputPerWorkerDay(recipe, entry.getKey());
            double applicationTierThroughput = recipe.infrastructure() == null ? tierThroughput
                    : Math.pow(recipe.infrastructure().tierCapacityMultiplier(), tier - 1);
            double throughput = recipe.farming() == null
                    ? tierThroughput * scenarioThroughput : applicationTierThroughput;
            double workers = entry.getValue() * setup.workforceSafetyMargin() / (capacity * throughput);
            if (!Double.isFinite(workers) || workers < 0 || workers > setup.maximumWorkersPerFacility())
                throw new IllegalArgumentException("Invalid planned startup workforce for " + facility.job()
                        + " (workers=" + workers + ", outputKgPerDay=" + entry.getValue()
                        + ", capacityKgPerWorkerDay=" + capacity + ", throughput=" + throughput + ")");
            result.put(facility.job(), (int) Math.ceil(workers));
        }
        return Map.copyOf(result);
    }

    private static void require(String material, double kg, Map<String, StartingEconomySetup.Facility> suppliers,
                                Map<String, IndustryRecipeCatalog.Recipe> recipes, Map<String, Double> outputDemand,
                                Set<String> path, int maximumDepth) {
        if (kg <= 0) return;
        if (!Double.isFinite(kg)) throw new IllegalArgumentException("Invalid opening material demand for " + material);
        var supplier = suppliers.get(material);
        if (supplier == null) return;
        if (path.size() >= maximumDepth) throw new IllegalArgumentException("Opening supplier chain exceeds depth limit: " + path);
        if (!path.add(material)) throw new IllegalArgumentException("Cyclic opening material plan: " + path + " -> " + material);
        var recipe = recipes.get(supplier.job());
        double output = recipe.outputsKg().getOrDefault(material, 0.0);
        if (output <= 0) throw new IllegalArgumentException("Opening supplier does not produce " + material);
        double plannedOutput = outputDemand.merge(material, kg, Double::sum);
        if (!Double.isFinite(plannedOutput)) throw new IllegalArgumentException("Opening material plan overflow: " + material);
        recipe.inputsKg().forEach((input, inputKg) -> require(input, kg * inputKg / output,
                suppliers, recipes, outputDemand, path, maximumDepth));
        path.remove(material);
    }

    private static double outputPerWorkerDay(IndustryRecipeCatalog.Recipe recipe, String material) {
        double output = recipe.outputsKg().getOrDefault(material, 0.0);
        var work = recipe.work();
        if (work == null || work.equipment() == null) {
            if (recipe.workersPerBatch() <= 0) throw new IllegalArgumentException("No work capacity for " + recipe.applicationId());
            return output / recipe.workersPerBatch();
        }
        double operators = work.equipment().referenceOperators();
        if (operators <= 0) {
            if (recipe.workersPerBatch() <= 0) throw new IllegalArgumentException("No reference crew for " + recipe.applicationId());
            operators = recipe.workersPerBatch();
        }
        double batchesPerDay;
        if (recipe.farming() != null && recipe.farming().growingDays() > 0) {
            return output / recipe.farming().growingDays() / operators;
        }
        if (work.workPerBatch() <= 0) throw new IllegalArgumentException("No batch work for " + recipe.applicationId());
        batchesPerDay = work.equipment().workUnitsPerDay() / work.workPerBatch();
        if (work.minimumProcessingDays() > 0)
            batchesPerDay = Math.min(batchesPerDay, work.equipment().effectiveLines() / work.minimumProcessingDays());
        return output * batchesPerDay / operators;
    }

    private static double needsField(HouseholdDemandPolicy.Needs needs, String field) {
        return switch (field) {
            case "consumerKg" -> needs.consumerKg();
            case "luxuryKg" -> needs.luxuryKg();
            default -> throw new IllegalArgumentException("Unknown household needs field: " + field);
        };
    }
}
