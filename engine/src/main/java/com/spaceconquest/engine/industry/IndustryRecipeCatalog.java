package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.technology.ApplicationProduction;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import com.spaceconquest.engine.technology.ResearchOwnerType;

import java.util.HashMap;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Connects facility types to resource recipes and researched technology. */
public final class IndustryRecipeCatalog {
    private static final Map<String, Recipe> RECIPES = createRecipes();
    private static final List<Recipe> DEFINED_RECIPES = loadDefinedRecipes();

    private IndustryRecipeCatalog() {}

    public record Recipe(String applicationId, List<String> requiredTechnologies,
                         Map<String, Double> improvements, Map<String, Double> inputsKg,
                         Map<String, Double> outputsKg, int workersPerBatch, int minTier,
                         double powerDrawKw,
                         boolean extractsDeposit, RefineryProcess refineryProcess,
                         ProductionWork.Definition work, FactoryDefinition factory, List<ProcessInput> inputSources,
                         FarmingDefinition farming, AssayProcess assayProcess,
                         EnergyMaterialConversion energyMaterialConversion,
                         String defaultInputOptionId, List<MaterialBillOption> inputOptions,
                         Map<String, OreAssay> outputAssays) {
        public Recipe(String applicationId, List<String> requiredTechnologies, Map<String, Double> improvements,
                      Map<String, Double> inputsKg, Map<String, Double> outputsKg, int workersPerBatch,
                      int minTier, double powerDrawKw, boolean extractsDeposit, RefineryProcess refineryProcess,
                      ProductionWork.Definition work, FactoryDefinition factory, List<ProcessInput> inputSources,
                      FarmingDefinition farming, AssayProcess assayProcess,
                      EnergyMaterialConversion energyMaterialConversion, String defaultInputOptionId,
                      List<MaterialBillOption> inputOptions) {
            this(applicationId, requiredTechnologies, improvements, inputsKg, outputsKg, workersPerBatch, minTier,
                    powerDrawKw, extractsDeposit, refineryProcess, work, factory, inputSources, farming, assayProcess,
                    energyMaterialConversion, defaultInputOptionId, inputOptions, Map.of());
        }
        public Recipe(String applicationId, List<String> requiredTechnologies, Map<String, Double> improvements,
                      Map<String, Double> inputsKg, Map<String, Double> outputsKg, int workersPerBatch,
                      int minTier, double powerDrawKw, boolean extractsDeposit, RefineryProcess refineryProcess,
                      ProductionWork.Definition work, FactoryDefinition factory, List<ProcessInput> inputSources,
                      FarmingDefinition farming, AssayProcess assayProcess,
                      EnergyMaterialConversion energyMaterialConversion) {
            this(applicationId, requiredTechnologies, improvements, inputsKg, outputsKg, workersPerBatch,
                    minTier, powerDrawKw, extractsDeposit, refineryProcess, work, factory, inputSources, farming,
                    assayProcess, energyMaterialConversion, null, null);
        }
        public Recipe(String applicationId, List<String> requiredTechnologies, Map<String, Double> improvements,
                      Map<String, Double> inputsKg, Map<String, Double> outputsKg, int workersPerBatch,
                      int minTier, double powerDrawKw, boolean extractsDeposit, RefineryProcess refineryProcess,
                      ProductionWork.Definition work, FactoryDefinition factory, List<ProcessInput> inputSources,
                      FarmingDefinition farming, AssayProcess assayProcess) {
            this(applicationId, requiredTechnologies, improvements, inputsKg, outputsKg, workersPerBatch,
                    minTier, powerDrawKw, extractsDeposit, refineryProcess, work, factory, inputSources, farming,
                    assayProcess, null);
        }
        public Recipe(String applicationId, List<String> requiredTechnologies, Map<String, Double> improvements,
                      Map<String, Double> inputsKg, Map<String, Double> outputsKg, int workersPerBatch,
                      int minTier, double powerDrawKw, boolean extractsDeposit, RefineryProcess refineryProcess,
                      ProductionWork.Definition work, FactoryDefinition factory, List<ProcessInput> inputSources,
                      FarmingDefinition farming) {
            this(applicationId, requiredTechnologies, improvements, inputsKg, outputsKg, workersPerBatch,
                    minTier, powerDrawKw, extractsDeposit, refineryProcess, work, factory, inputSources, farming, null);
        }
        public Recipe(String applicationId, List<String> requiredTechnologies, Map<String, Double> improvements,
                      Map<String, Double> inputsKg, Map<String, Double> outputsKg, int workersPerBatch,
                      int minTier, double powerDrawKw, boolean extractsDeposit, RefineryProcess refineryProcess,
                      ProductionWork.Definition work, FactoryDefinition factory, List<ProcessInput> inputSources) {
            this(applicationId, requiredTechnologies, improvements, inputsKg, outputsKg, workersPerBatch,
                    minTier, powerDrawKw, extractsDeposit, refineryProcess, work, factory, inputSources, null);
        }
        public Recipe(String applicationId, List<String> requiredTechnologies, Map<String, Double> improvements,
                      Map<String, Double> inputsKg, Map<String, Double> outputsKg, int workersPerBatch,
                      int minTier, double powerDrawKw, boolean extractsDeposit, RefineryProcess refineryProcess,
                      ProductionWork.Definition work, FactoryDefinition factory) {
            this(applicationId, requiredTechnologies, improvements, inputsKg, outputsKg, workersPerBatch,
                    minTier, powerDrawKw, extractsDeposit, refineryProcess, work, factory, null);
        }
        public Recipe(String applicationId, List<String> requiredTechnologies, Map<String, Double> improvements,
                      Map<String, Double> inputsKg, Map<String, Double> outputsKg, int workersPerBatch,
                      int minTier, double powerDrawKw, boolean extractsDeposit, RefineryProcess refineryProcess) {
            this(applicationId, requiredTechnologies, improvements, inputsKg, outputsKg, workersPerBatch,
                    minTier, powerDrawKw, extractsDeposit, refineryProcess, null, null);
        }
        public Recipe(String applicationId, List<String> requiredTechnologies, Map<String, Double> improvements,
                      Map<String, Double> inputsKg, Map<String, Double> outputsKg, int workersPerBatch,
                      int minTier, double powerDrawKw, boolean extractsDeposit) {
            this(applicationId, requiredTechnologies, improvements, inputsKg, outputsKg, workersPerBatch,
                    minTier, powerDrawKw, extractsDeposit, null);
        }
        public Recipe {
            requiredTechnologies = List.copyOf(requiredTechnologies);
            improvements = Map.copyOf(improvements);
            inputsKg = Map.copyOf(inputsKg);
            outputsKg = Map.copyOf(outputsKg);
            if (farming != null && (factory != null || refineryProcess != null || work == null))
                throw new IllegalArgumentException("Cultivation requires farm infrastructure and work rather than a factory process");
            if (inputSources == null) {
                var sources = new java.util.ArrayList<ProcessInput>();
                inputsKg.forEach((id, kg) -> sources.add(new ProcessInput(ProcessInput.Source.MARKET, id, kg)));
                // Remaining legacy extraction definitions use their single output as the extracted resource.
                if (extractsDeposit) outputsKg.forEach((id, kg) -> sources.add(new ProcessInput(ProcessInput.Source.DEPOSIT, id, kg)));
                inputSources = sources;
            }
            inputSources = List.copyOf(inputSources);
            if (!ProcessInput.purchased(inputSources).equals(inputsKg)) throw new IllegalArgumentException("Market inputs disagree with source definitions");
            extractsDeposit = inputSources.stream().anyMatch(i -> i.source() == ProcessInput.Source.DEPOSIT);
            inputOptions = inputOptions == null ? List.of() : List.copyOf(inputOptions);
            outputAssays = outputAssays == null ? Map.of() : Map.copyOf(outputAssays);
            if (!outputsKg.keySet().containsAll(outputAssays.keySet()) || outputAssays.values().stream().anyMatch(java.util.Objects::isNull))
                throw new IllegalArgumentException("Output assay references an undeclared product: " + applicationId);
            defaultInputOptionId = defaultInputOptionId == null || defaultInputOptionId.isBlank()
                    ? null : defaultInputOptionId;
            String selectedDefault = defaultInputOptionId;
            if (inputOptions.isEmpty() != (defaultInputOptionId == null)
                    || inputOptions.stream().map(MaterialBillOption::id).distinct().count() != inputOptions.size()
                    || !inputOptions.isEmpty() && inputOptions.stream().noneMatch(option -> option.id().equals(selectedDefault))
                    || !inputOptions.isEmpty() && (refineryProcess != null || assayProcess != null
                    || inputSources.stream().anyMatch(input -> input.source() != ProcessInput.Source.MARKET))
                    || inputOptions.stream().anyMatch(option -> option.materialsKg().values().stream()
                    .anyMatch(amount -> !Double.isFinite(amount) || amount <= 0))
                    || !inputOptions.isEmpty() && !inputOptions.stream()
                    .filter(option -> option.id().equals(selectedDefault)).findFirst().orElseThrow()
                    .materialsKg().equals(inputsKg))
                throw new IllegalArgumentException("Invalid or inconsistent production input options: " + applicationId);
            if (energyMaterialConversion != null) {
                if (work == null) throw new IllegalArgumentException("Energy conversion requires a work definition");
                double requiredEnergyKwh = energyMaterialConversion.requiredEnergyKwh(outputsKg);
                if (requiredEnergyKwh > work.energyKwhPerBatch() + Math.max(1e-7, requiredEnergyKwh * 1e-9))
                    throw new IllegalArgumentException("Recipe energy does not cover its energy-converted outputs");
            }
        }

        /** Construction and equipment constraints shared by farms and material processors. */
        public FactoryDefinition infrastructure() { return farming == null ? factory : farming.infrastructure(); }

        public Map<String, Double> requiredInputsKg() {
            if (farming == null || farming.yieldInputWeights().isEmpty()) return inputsKg;
            var required = new HashMap<>(inputsKg);
            farming.yieldInputWeights().keySet().forEach(required::remove);
            return Map.copyOf(required);
        }

        /** Outputs whose market demand may trigger this process; byproducts do not drive throughput. */
        public Set<String> primaryOutputMaterials() {
            FactoryDefinition definition = infrastructure();
            if (definition == null) return outputsKg.keySet();
            return outputsKg.keySet().stream()
                    .filter(material -> !definition.byproductMaterialIds().contains(material))
                    .collect(java.util.stream.Collectors.toUnmodifiableSet());
        }

        public Recipe withOutputs(Map<String, Double> outputs) {
            return new Recipe(applicationId, requiredTechnologies, improvements, inputsKg, outputs, workersPerBatch,
                    minTier, powerDrawKw, extractsDeposit, refineryProcess, work, factory, inputSources, farming,
                    assayProcess, energyMaterialConversion, defaultInputOptionId, inputOptions, outputAssays);
        }
        public Recipe withFlows(Map<String, Double> inputs, Map<String, Double> outputs, List<ProcessInput> sources) {
            return new Recipe(applicationId, requiredTechnologies, improvements, inputs, outputs, workersPerBatch,
                    minTier, powerDrawKw, extractsDeposit, refineryProcess, work, factory, sources, farming,
                    assayProcess, energyMaterialConversion, defaultInputOptionId, inputOptions, outputAssays);
        }

        public Recipe withInputOption(MaterialBillOption option) {
            var sources = option.materialsKg().entrySet().stream().map(entry -> new ProcessInput(
                    ProcessInput.Source.MARKET, entry.getKey(), entry.getValue())).toList();
            var assays = new HashMap<String, OreAssay>();
            option.outputAssays().forEach((id, elements) -> assays.put(id, new OreAssay(elements)));
            return new Recipe(applicationId, requiredTechnologies, improvements, option.materialsKg(), outputsKg,
                    workersPerBatch, minTier, powerDrawKw, false, refineryProcess, work, factory,
                    sources, farming, assayProcess, energyMaterialConversion, null, List.of(), assays);
        }

        public Recipe withEnergyMaterialConversion(EnergyMaterialConversion conversion) {
            return new Recipe(applicationId, requiredTechnologies, improvements, inputsKg, outputsKg, workersPerBatch,
                    minTier, powerDrawKw, extractsDeposit, refineryProcess, work, factory, inputSources, farming,
                    assayProcess, conversion, defaultInputOptionId, inputOptions, outputAssays);
        }

        public double technologyMultiplier(Empire empire) {
            double multiplier = 1.0;
            for (var improvement : improvements.entrySet()) {
                if (empire.unlockedTechIds().contains(improvement.getKey())) {
                    multiplier += improvement.getValue();
                }
            }
            return multiplier;
        }

        public double technologyMultiplier(GameState state, String ownerId) {
            if (state == null || ownerId == null) return 1.0;
            double multiplier = 1.0;
            for (var improvement : improvements.entrySet()) {
                if (state.developmentKnowledge().level(state, ownerId, improvement.getKey()) > 0)
                    multiplier += improvement.getValue();
            }
            return multiplier;
        }
    }

    public static Recipe find(String applicationId) {
        return RECIPES.get(applicationId);
    }

    public static boolean isUnlocked(Recipe recipe, Empire empire) {
        return recipe != null && empire != null && empire.unlockedTechIds() != null
                && empire.unlockedTechIds().containsAll(recipe.requiredTechnologies())
                && com.spaceconquest.engine.technology.ApplicationProduction.isAvailable(empire, recipe.applicationId());
    }

    public static Collection<Recipe> all() {
        return RECIPES.values();
    }

    public static boolean isOrbitalProcessModuleType(String moduleType) {
        return moduleType != null && RECIPES.values().stream().anyMatch(recipe -> recipe.factory() != null
                && "MICROGRAVITY_NATIVE".equals(recipe.factory().environment())
                && moduleType.equals(recipe.factory().orbitalModuleType()));
    }
    /** Complete definition inventory for audits; legacy planners use one default recipe per application. */
    public static List<Recipe> allDefinedRecipes() {
        return DEFINED_RECIPES;
    }

    private static List<Recipe> loadDefinedRecipes() {
        var recipes = new java.util.LinkedHashSet<>(all());
        try {
            for (var technology : DataModelLoader.loadTechnologies()) for (var app : technology.applications())
                if (app.development() != null) for (var generation : app.development().generations())
                    if (generation.recipe() != null) recipes.add(generation.recipe());
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        return List.copyOf(recipes);
    }

    public static String applicationName(String id) {
        try {
            return DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream())
                    .filter(a -> a.id().equals(ApplicationProduction.capabilityApplication(id))).map(a -> a.name()).findFirst().orElse(id);
        } catch (java.io.IOException exception) { throw new java.io.UncheckedIOException(exception); }
    }
    public record FacilityPlan(Recipe recipe, RefineryProcess.Plan refining) {}

    public static Recipe forFacility(com.spaceconquest.engine.GameState state, IndustrialFacility facility) {
        return planForFacility(state, facility).recipe();
    }

    public static FacilityPlan planForFacility(com.spaceconquest.engine.GameState state,
                                               IndustrialFacility facility) {
        var account = state.industryAccounts().stream()
                .filter(value -> value.facilityId().equals(facility.id())).findFirst().orElse(null);
        return planForFacility(state, facility,
                account == null ? Map.of() : account.inputStockKg(),
                account == null ? OreInventory.empty() : account.inputOreInventory());
    }

    public static FacilityPlan planForFacility(com.spaceconquest.engine.GameState state,
                                               IndustrialFacility facility,
                                               Map<String, Double> stockedInputsKg) {
        var account = state.industryAccounts().stream()
                .filter(value -> value.facilityId().equals(facility.id())).findFirst().orElse(null);
        return planForFacility(state, facility, stockedInputsKg,
                account == null ? OreInventory.empty() : account.inputOreInventory());
    }

    private static FacilityPlan planForFacility(com.spaceconquest.engine.GameState state,
                                                IndustrialFacility facility,
                                                Map<String, Double> stockedInputsKg,
                                                OreInventory stockedInputAssays) {
        var recipe = DevelopedFactory.recipe(facility);
        RefineryProcess.Plan refining = null;
        if (recipe != null && recipe.refineryProcess() != null) {
            refining = RefineryProcess.plan(state, facility, RefineryProcess.inventory(state, facility.id()),
                    stockedInputsKg, stockedInputAssays);
            if (refining != null) recipe = refining.recipe();
        }
        var hub = FacilityMarketAccess.hub(state, facility);
        recipe = selectAvailableInputOption(recipe, hub, stockedInputsKg);
        var assayed = AssayProcess.plan(recipe, hub);
        if (assayed != null) recipe = assayed.recipe();
        return new FacilityPlan(recipe, refining);
    }

    static Recipe selectAvailableInputOption(Recipe recipe, com.spaceconquest.engine.CommercialHub hub) {
        return selectAvailableInputOption(recipe, hub, Map.of());
    }

    static Recipe selectAvailableInputOption(Recipe recipe, com.spaceconquest.engine.CommercialHub hub,
                                             Map<String, Double> stockedInputsKg) {
        if (recipe == null || recipe.inputOptions().isEmpty() || hub == null) return recipe;
        var marketStock = MaterialGradePolicy.marketStock(hub);
        var stock = new HashMap<>(marketStock);
        if (stockedInputsKg != null) stockedInputsKg.forEach((id, kg) -> {
            if (kg == null || kg <= 0) return;
            var market = stock.get(id);
            stock.put(id, new MaterialGradePolicy.MarketStock(kg
                    + (market == null ? 0 : market.availableKg()), market == null ? 0 : market.pricePerKg()));
        });
        var bufferedStock = new HashMap<String, MaterialGradePolicy.MarketStock>();
        if (stockedInputsKg != null) stockedInputsKg.forEach((id, kg) -> {
            if (kg != null && kg > 0) bufferedStock.put(id, new MaterialGradePolicy.MarketStock(kg, 0));
        });
        var selected = recipe.inputOptions().stream().map(option -> {
                    var plan = MaterialGradePolicy.planMarketInputs(option.materialsKg(), 1, stock,
                            MaterialGradePolicy.catalog());
                    var bufferedPlan = MaterialGradePolicy.planMarketInputs(option.materialsKg(), 1,
                            bufferedStock, MaterialGradePolicy.catalog());
                    return new OptionPlan(option, plan, bufferedPlan.batches());
                }).filter(candidate -> candidate.plan().batches() > 0)
                .sorted(java.util.Comparator.comparingDouble(OptionPlan::bufferedBatches).reversed()
                        .thenComparing(java.util.Comparator.comparingDouble(
                                (OptionPlan candidate) -> candidate.plan().batches()).reversed())
                        .thenComparingDouble(candidate -> candidate.plan().costCredits())
                        .thenComparing(candidate -> candidate.option().id()))
                .findFirst().orElse(null);
        if (selected == null) return recipe;
        return recipe.withInputOption(selected.option());
    }

    private record OptionPlan(MaterialBillOption option, MaterialGradePolicy.InputPlan plan,
                              double bufferedBatches) {}
    public static boolean isUnlocked(com.spaceconquest.engine.GameState state, IndustrialFacility facility, Empire empire) {
        return isUnlocked(state, facility);
    }

    public static boolean isUnlocked(GameState state, IndustrialFacility facility) {
        if (state == null || facility == null) return false;
        if (DevelopmentKnowledge.definition(facility.applicationId()) != null)
            return DevelopedFactory.canOperate(state, facility);
        return isUnlocked(state, find(facility.applicationId()), facility.ownerEntityId());
    }

    public static boolean isUnlocked(GameState state, Recipe recipe, String ownerId) {
        if (state == null || recipe == null || ownerId == null) return false;
        ResearchOwnerType ownerType = ApplicationProduction.researchOwnerType(state, ownerId);
        return recipe.requiredTechnologies().stream()
                .allMatch(id -> state.developmentKnowledge().level(state, ownerId, id) > 0)
                && ApplicationProduction.isAvailable(state, ownerId, ownerType, recipe.applicationId());
    }

    private static Map<String, Recipe> createRecipes() {
        Map<String, Recipe> recipes = new HashMap<>();
        addApplicationRecipes(recipes);
        return Map.copyOf(recipes);
    }

    private static void addApplicationRecipes(Map<String, Recipe> recipes) {
        try {
            com.spaceconquest.engine.technology.DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
            for (var technology : DataModelLoader.loadTechnologies()) for (var application : technology.applications()) {
                var recipe = application.productionRecipe();
                if (recipe == null) continue;
                if (!application.id().equals(recipe.applicationId()) || recipe.workersPerBatch() <= 0
                        || recipe.minTier() <= 0 || !Double.isFinite(recipe.powerDrawKw()) || recipe.powerDrawKw() < 0
                        || recipe.outputsKg().isEmpty()) throw new IllegalArgumentException("Invalid application recipe: " + application.id());
                if (recipe.refineryProcess() != null && !recipe.refineryProcess().profiles().getFirst().work().applicationId().equals(application.id()))
                    throw new IllegalArgumentException("Refinery work must belong to its application: " + application.id());
                if (recipe.work() != null && !recipe.work().applicationId().equals(application.id()))
                    throw new IllegalArgumentException("Process work must belong to its application: " + application.id());
                if (recipe.farming() != null && recipe.inputSources().stream().anyMatch(i -> i.source() == ProcessInput.Source.DEPOSIT))
                    throw new IllegalArgumentException("Cultivation cannot extract geological deposits: " + application.id());
                if (recipe.farming() != null && recipe.farming().controlled() != null) recipe.farming().controlled().validateRecipe(recipe);
                var outputIds = new java.util.HashSet<>(recipe.outputsKg().keySet());
                if (recipe.assayProcess() != null) outputIds.add(recipe.assayProcess().residue());
                if (recipe.infrastructure() != null && (recipe.work() == null && recipe.refineryProcess() == null
                        || !outputIds.containsAll(recipe.infrastructure().byproductMaterialIds())))
                    throw new IllegalArgumentException("Incomplete factory definition: " + application.id());
                for (var amounts : List.of(recipe.inputsKg(), recipe.outputsKg())) for (double amount : amounts.values())
                    if (!Double.isFinite(amount) || amount <= 0) throw new IllegalArgumentException("Invalid recipe mass: " + application.id());
                if (recipes.putIfAbsent(application.id(), recipe) != null)
                    throw new IllegalArgumentException("Duplicate application recipe: " + application.id());
            }
        } catch (java.io.IOException e) { throw new IllegalStateException("Cannot load application production recipes", e); }
    }

}
