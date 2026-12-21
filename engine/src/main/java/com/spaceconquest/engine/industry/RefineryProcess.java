package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.technology.ApplicationProduction;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.*;

/** Application-defined chemistry with bounded recovery, paid reagents and retained elemental residue. */
public record RefineryProcess(List<String> feedstocks, String defaultFeedstock, double feedstockKgPerBatch,
                             List<String> products, List<Profile> profiles, double tailingsCapacityKg) {
    private static final Map<String, Material> MATERIALS_BY_ID = loadMaterialIndex();
    private static final Map<String, Map<String, Double>> ELEMENT_COMPOSITIONS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final ReferenceQueue<List<IndustryAccount>> ACCOUNT_QUEUE = new ReferenceQueue<>();
    private static final Map<AccountListReference, Map<String, IndustryAccount>> ACCOUNT_INDEXES = new HashMap<>();

    private static final class AccountListReference extends WeakReference<List<IndustryAccount>> {
        private final int identityHash;

        private AccountListReference(List<IndustryAccount> accounts, ReferenceQueue<List<IndustryAccount>> queue) {
            super(accounts, queue);
            identityHash = System.identityHashCode(accounts);
        }

        @Override public int hashCode() { return identityHash; }

        @Override public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof AccountListReference reference)) return false;
            List<IndustryAccount> accounts = get();
            return accounts != null && accounts == reference.get();
        }
    }

    public record OperatingYieldResponse(String parameter, double referenceValue,
                                         List<BalancedAssay.YieldPoint> yieldCurve) {
        public OperatingYieldResponse {
            if (parameter == null || parameter.isBlank() || !Double.isFinite(referenceValue)
                    || yieldCurve == null || yieldCurve.size() < 2)
                throw new IllegalArgumentException("Invalid operating yield response");
            yieldCurve = List.copyOf(yieldCurve);
            for (int i = 1; i < yieldCurve.size(); i++) if (yieldCurve.get(i).signal() <= yieldCurve.get(i - 1).signal())
                throw new IllegalArgumentException("Operating yield response points must increase");
            if (referenceValue < yieldCurve.getFirst().signal() || referenceValue > yieldCurve.getLast().signal())
                throw new IllegalArgumentException("Operating reference must lie within the response curve");
        }
        double multiplier(double value) {
            return evaluate(value) / evaluate(referenceValue);
        }
        private double evaluate(double value) {
            if (value <= yieldCurve.getFirst().signal()) return yieldCurve.getFirst().yieldPercent();
            if (value >= yieldCurve.getLast().signal()) return yieldCurve.getLast().yieldPercent();
            for (int i = 1; i < yieldCurve.size(); i++) {
                var upper = yieldCurve.get(i);
                if (value <= upper.signal()) {
                    var lower = yieldCurve.get(i - 1);
                    double fraction = (value - lower.signal()) / (upper.signal() - lower.signal());
                    return lower.yieldPercent() + fraction * (upper.yieldPercent() - lower.yieldPercent());
                }
            }
            throw new IllegalStateException("Operating yield interpolation failed");
        }
    }
    public record Profile(String requiredApplicationId, Map<String, Double> recoveryFractions,
                          Map<String, Double> reagentsKg, ProductionWork.Definition work,
                          Map<String, Map<String, Double>> familyRecoveryFractions,
                          Map<String, DistillationCut> distillationCuts,
                          Map<String, BalancedAssay.FamilyYieldResponse> familyYieldResponses,
                          Map<String, Double> operatingConditions,
                          Map<String, OperatingYieldResponse> operatingYieldResponses) {
        public record DistillationCut(double initialBoilingPointC, double finalBoilingPointC,
                                      double recoveryEfficiency) {
            public DistillationCut(double initialBoilingPointC, double finalBoilingPointC) {
                this(initialBoilingPointC, finalBoilingPointC, 1.0);
            }
            public DistillationCut {
                if (!Double.isFinite(initialBoilingPointC) || !Double.isFinite(finalBoilingPointC)
                        || finalBoilingPointC <= initialBoilingPointC || !Double.isFinite(recoveryEfficiency)
                        || recoveryEfficiency < 0 || recoveryEfficiency > 1)
                    throw new IllegalArgumentException("Invalid refinery distillation cut");
            }
        }
        double operatingMultiplier(String product) {
            var response = operatingYieldResponses.get(product);
            return response == null ? 1 : response.multiplier(operatingConditions.get(response.parameter()));
        }
        double operatingMultiplier(String product, Map<String, Double> overrides) {
            var response = operatingYieldResponses.get(product);
            if (response == null) return 1;
            return response.multiplier(overrides.getOrDefault(response.parameter(),
                    operatingConditions.get(response.parameter())));
        }
        public Profile(String requiredApplicationId, Map<String, Double> recoveryFractions,
                       Map<String, Double> reagentsKg, ProductionWork.Definition work) {
            this(requiredApplicationId, recoveryFractions, reagentsKg, work, Map.of(), Map.of(), Map.of());
        }
        public Profile(String requiredApplicationId, Map<String, Double> recoveryFractions,
                       Map<String, Double> reagentsKg, ProductionWork.Definition work,
                       Map<String, Map<String, Double>> familyRecoveryFractions) {
            this(requiredApplicationId, recoveryFractions, reagentsKg, work, familyRecoveryFractions, Map.of(), Map.of());
        }
        public Profile(String requiredApplicationId, Map<String, Double> recoveryFractions,
                       Map<String, Double> reagentsKg, ProductionWork.Definition work,
                       Map<String, Map<String, Double>> familyRecoveryFractions,
                       Map<String, DistillationCut> distillationCuts) {
            this(requiredApplicationId, recoveryFractions, reagentsKg, work, familyRecoveryFractions,
                    distillationCuts, Map.of(), Map.of(), Map.of());
        }
        public Profile(String requiredApplicationId, Map<String, Double> recoveryFractions,
                       Map<String, Double> reagentsKg, ProductionWork.Definition work,
                       Map<String, Map<String, Double>> familyRecoveryFractions,
                       Map<String, DistillationCut> distillationCuts,
                       Map<String, BalancedAssay.FamilyYieldResponse> familyYieldResponses) {
            this(requiredApplicationId, recoveryFractions, reagentsKg, work, familyRecoveryFractions,
                    distillationCuts, familyYieldResponses, Map.of(), Map.of());
        }
        public Profile {
            recoveryFractions = Map.copyOf(recoveryFractions); reagentsKg = Map.copyOf(reagentsKg);
            var familyCopy = new TreeMap<String, Map<String, Double>>();
            if (familyRecoveryFractions != null) familyRecoveryFractions.forEach((product, families) -> {
                if (product == null || product.isBlank() || families == null || families.isEmpty()
                        || families.entrySet().stream().anyMatch(entry -> entry.getKey() == null || entry.getKey().isBlank()
                        || entry.getValue() == null || !Double.isFinite(entry.getValue()) || entry.getValue() < 0 || entry.getValue() > 1))
                    throw new IllegalArgumentException("Invalid refinery family recovery");
                familyCopy.put(product, Map.copyOf(families));
            });
            familyRecoveryFractions = Map.copyOf(familyCopy);
            distillationCuts = distillationCuts == null ? Map.of() : Map.copyOf(distillationCuts);
            familyYieldResponses = familyYieldResponses == null ? Map.of() : Map.copyOf(familyYieldResponses);
            operatingConditions = operatingConditions == null ? Map.of() : Map.copyOf(operatingConditions);
            operatingYieldResponses = operatingYieldResponses == null ? Map.of() : Map.copyOf(operatingYieldResponses);
            boolean invalidOperatingData = false;
            for (var entry : operatingConditions.entrySet())
                invalidOperatingData |= entry.getKey() == null || entry.getKey().isBlank()
                        || entry.getValue() == null || !Double.isFinite(entry.getValue());
            for (var response : operatingYieldResponses.values()) {
                Double condition = operatingConditions.get(response.parameter());
                invalidOperatingData |= condition == null || Math.abs(condition - response.referenceValue()) > 1e-7;
            }
            if (requiredApplicationId == null || work == null || recoveryFractions.isEmpty()
                    || recoveryFractions.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0 || v > 1)
                    || reagentsKg.values().stream().anyMatch(v -> !Double.isFinite(v) || v <= 0)
                    || !recoveryFractions.keySet().containsAll(familyYieldResponses.keySet())
                    || !recoveryFractions.keySet().containsAll(operatingYieldResponses.keySet())
                    || invalidOperatingData)
                throw new IllegalArgumentException("Invalid refinery recovery profile");
        }
    }
    public RefineryProcess {
        feedstocks = List.copyOf(feedstocks); products = List.copyOf(products); profiles = List.copyOf(profiles);
        if (!feedstocks.contains(defaultFeedstock) || products.isEmpty() || profiles.isEmpty()
                || feedstocks.stream().distinct().count() != feedstocks.size() || products.stream().distinct().count() != products.size()
                || profiles.stream().map(Profile::requiredApplicationId).distinct().count() != profiles.size()
                || !Double.isFinite(feedstockKgPerBatch) || feedstockKgPerBatch <= 0
                || !Double.isFinite(tailingsCapacityKg) || tailingsCapacityKg < feedstockKgPerBatch)
            throw new IllegalArgumentException("Invalid refinery process");
        for (var profile : profiles) if (!products.containsAll(profile.recoveryFractions().keySet())
                || !products.containsAll(profile.familyRecoveryFractions().keySet())
                || !products.containsAll(profile.distillationCuts().keySet())
                || !profile.work().applicationId().equals(profiles.getFirst().work().applicationId())
                || !profile.work().processType().equals(profiles.getFirst().work().processType())
                || !profile.work().equipment().equals(profiles.getFirst().work().equipment()))
            throw new IllegalArgumentException("Unknown refinery recovery product");
        for (var profile : profiles) for (var response : profile.familyYieldResponses().values()) {
            if (!feedstocks.contains(response.feedstock())) throw new IllegalArgumentException("Unknown refinery response feedstock");
            if (!response.matchesReference(OreAssay.standard(response.feedstock())))
                throw new IllegalArgumentException("Refinery family yield response disagrees with the feedstock reference assay");
        }
    }
    public Profile profile(GameState state, String owner) {
        String empireId = state.corporations().stream().filter(c -> c.id().equals(owner)).map(Corporation::empireId).findFirst().orElse(owner);
        var empire = state.empires().stream().filter(e -> e.id().equals(empireId)).findFirst().orElse(null);
        Profile selected = profiles.getFirst();
        for (var profile : profiles) if (empire != null && empire.unlockedTechIds().contains(profile.requiredApplicationId())
                && ApplicationProduction.isAvailable(empire, profile.requiredApplicationId())) selected = profile;
        return selected;
    }
    public double storageCapacityKg(IndustrialFacility facility) {
        return tailingsCapacityKg * facility.productionEquipment().effectiveLines();
    }
    public record Plan(IndustryRecipeCatalog.Recipe recipe, Profile profile, RefineryState before,
                       RefineryLot intakePerBatch, RefineryLot residuePerBatch, double maximumBatches, String blocker,
                       OreInventory outputAssaysPerBatch) {
        public RefineryState complete(double batches, long turn) {
            if (!Double.isFinite(batches) || batches <= 0 || batches > maximumBatches + 1e-8 || !blocker.isEmpty())
                throw new IllegalArgumentException("Invalid refinery execution");
            var lots = new ArrayList<RefineryLot>();
            for (var lot : before.tailings()) {
                if (!lot.id().equals(before.selectedTailingsId())) lots.add(lot);
                else {
                    double remaining = lot.massKg() - recipe.refineryProcess().feedstockKgPerBatch() * batches;
                    if (remaining > 1e-8) lots.add(lot.scale(remaining / lot.massKg()));
                }
            }
            String id = "refinery_" + UUID.randomUUID();
            var intake = new RefineryLot(id + "/intake", intakePerBatch.source(), intakePerBatch.scale(batches).elementsKg());
            var residue = new RefineryLot(id + "/tailings", id, residuePerBatch.scale(batches).elementsKg());
            if (residue.massKg() > 1e-8) lots.add(residue);
            var inputs = scaled(recipe.inputsKg(), batches); var outputs = scaled(recipe.outputsKg(), batches);
            return new RefineryState(null, null, lots,
                    new RefineryState.Receipt(turn, profile.requiredApplicationId(), intake, inputs, outputs, residue, batches),
                    before.operatingConditionOverrides());
        }
    }
    public static RefineryState inventory(GameState state, String facilityId) {
        var account = account(state, facilityId);
        return account == null ? RefineryState.empty() : account.refineryState();
    }

    static IndustryAccount account(GameState state, String facilityId) {
        return accountIndex(state.industryAccounts()).get(facilityId);
    }

    private static Map<String, IndustryAccount> accountIndex(List<IndustryAccount> accounts) {
        synchronized (ACCOUNT_INDEXES) {
            AccountListReference expired;
            while ((expired = (AccountListReference) ACCOUNT_QUEUE.poll()) != null) ACCOUNT_INDEXES.remove(expired);
            var lookup = new AccountListReference(accounts, null);
            Map<String, IndustryAccount> cached = ACCOUNT_INDEXES.get(lookup);
            if (cached != null) return cached;
            var indexed = new HashMap<String, IndustryAccount>();
            accounts.forEach(account -> indexed.putIfAbsent(account.facilityId(), account));
            Map<String, IndustryAccount> created = Map.copyOf(indexed);
            ACCOUNT_INDEXES.put(new AccountListReference(accounts, ACCOUNT_QUEUE), created);
            return created;
        }
    }
    public static Plan plan(GameState state, IndustrialFacility facility, RefineryState inventory) {
        var account = accountIndex(state.industryAccounts()).get(facility.id());
        return plan(state, facility, inventory,
                account == null ? Map.of() : account.inputStockKg(),
                account == null ? OreInventory.empty() : account.inputOreInventory());
    }

    public static Plan plan(GameState state, IndustrialFacility facility, RefineryState inventory,
                            Map<String, Double> stockedInputsKg, OreInventory stockedInputAssays) {
        return plan(state, facility, inventory, stockedInputsKg, stockedInputAssays,
                FacilityMarketAccess.hub(state, facility));
    }

    static Plan plan(GameState state, IndustrialFacility facility, RefineryState inventory,
                     Map<String, Double> stockedInputsKg, OreInventory stockedInputAssays,
                     CommercialHub hub) {
        var template = DevelopedFactory.recipe(facility);
        if (template == null || template.refineryProcess() == null) return null;
        var process = template.refineryProcess();
        var profile = process.profile(state, facility.ownerEntityId());
        var stock = availableStock(hub, stockedInputsKg);
        var catalog = MaterialGradePolicy.catalog();
        var preferred = planSource(state, template, profile, hub, facility, inventory,
                stockedInputsKg, stockedInputAssays);
        if (usable(preferred, hub, stock, catalog)) return preferred;
        for (var material : process.feedstocks()) {
            var candidate = planSource(state, template, profile, hub, facility, inventory.select(material, null),
                    stockedInputsKg, stockedInputAssays);
            if (usable(candidate, hub, stock, catalog)) return candidate;
        }
        for (var lot : inventory.tailings()) {
            var candidate = planSource(state, template, profile, hub, facility, inventory.select(null, lot.id()),
                    stockedInputsKg, stockedInputAssays);
            if (usable(candidate, hub, stock, catalog)) return candidate;
        }
        return preferred;
    }

    private static Map<String, MaterialGradePolicy.MarketStock> availableStock(CommercialHub hub,
                                                                                Map<String, Double> stockedInputsKg) {
        var market = hub == null ? Map.<String, MaterialGradePolicy.MarketStock>of()
                : MaterialGradePolicy.marketStock(hub);
        return MaterialGradePolicy.includeHeldStock(market, stockedInputsKg, (id, kg) -> 0);
    }
    private static boolean usable(Plan plan, CommercialHub hub,
                                  Map<String, MaterialGradePolicy.MarketStock> stock,
                                  Collection<Material> catalog) {
        if (hub == null || !plan.blocker().isEmpty() || plan.maximumBatches() <= 1e-9) return false;
        double batches = MaterialGradePolicy.planMarketInputs(plan.recipe().inputsKg(), plan.maximumBatches(),
                stock, catalog).batches();
        return batches > 1e-9 && plan.recipe().outputsKg().values().stream().mapToDouble(Double::doubleValue).sum()
                * Math.min(1, batches) > 1e-8;
    }
    private static Plan planSource(GameState state, IndustryRecipeCatalog.Recipe template, Profile profile,
                                   CommercialHub hub, IndustrialFacility facility,
                                   RefineryState inventory, Map<String, Double> stockedInputsKg,
                                   OreInventory stockedInputAssays) {
        var process = template.refineryProcess();
        var ambient = ambientInputs(template);
        var inputs = marketReagents(profile.reagentsKg(), ambient); var elements = new TreeMap<String, Double>();
        var source = inventory.selectedTailingsId() == null ? null : inventory.tailings().stream()
                .filter(lot -> lot.id().equals(inventory.selectedTailingsId())).findFirst().orElse(null);
        String material = inventory.feedstockMaterialId() == null ? process.defaultFeedstock() : inventory.feedstockMaterialId();
        String blocker = ""; double maximum = Double.MAX_VALUE;
        if (inventory.selectedTailingsId() != null) {
            if (source == null || source.massKg() <= 0) { blocker = "Selected tailings depleted or unavailable"; maximum = 0; }
            else { elements.putAll(source.scale(process.feedstockKgPerBatch() / source.massKg()).elementsKg()); maximum = source.massKg() / process.feedstockKgPerBatch(); }
        } else if (!process.feedstocks().contains(material)) { blocker = "Unsupported feedstock"; maximum = 0; }
        else { inputs.merge(material, process.feedstockKgPerBatch(), Double::sum); }
        OreAssay familyFeedAssay = source == null
                ? inputAssay(material, stockedInputsKg, stockedInputAssays, hub) : null;
        for (var input : inputs.entrySet()) {
            var amounts = inputAssay(input.getKey(), stockedInputsKg, stockedInputAssays, hub)
                    .elementsKg(input.getValue());
            amounts.forEach((e, kg) -> elements.merge(e, kg, Double::sum));
        }
        if (!addAmbientInputs(state, facility, ambient, elements)) {
            blocker = "Required ambient atmosphere is unavailable";
            maximum = 0;
        }
        var intake = new RefineryLot("preview", source == null ? material : source.id(), elements);
        var remaining = new TreeMap<>(elements); var outputs = new TreeMap<String, Double>();
        for (String product : process.products()) {
            var fractions = elemental(product, 1);
            double possible = fractions.entrySet().stream().mapToDouble(e -> remaining.getOrDefault(e.getKey(), 0.0) / e.getValue()).min().orElse(0);
            double recovery = possible * profile.recoveryFractions().getOrDefault(product, 0.0);
            var cut = profile.distillationCuts().get(product);
            if (cut != null && familyFeedAssay != null
                    && !familyFeedAssay.distillationVolumePercentByBoilingPointC().isEmpty()) {
                var cutElements = familyFeedAssay.elementsKgInBoilingRangeC(cut.initialBoilingPointC(),
                        cut.finalBoilingPointC(), process.feedstockKgPerBatch());
                double cutPossible = cutElements.isEmpty() ? possible : fractions.entrySet().stream()
                        .mapToDouble(e -> cutElements.getOrDefault(e.getKey(), 0.0) / e.getValue()).min().orElse(0);
                double cutVolume = process.feedstockKgPerBatch()
                        * familyFeedAssay.fractionInBoilingRangeC(cut.initialBoilingPointC(), cut.finalBoilingPointC());
                Double feedDensity = familyFeedAssay.densityKgPerL() == null
                        ? OreAssay.standard(material).densityKgPerL() : familyFeedAssay.densityKgPerL();
                Double productDensity = OreAssay.standard(product).densityKgPerL();
                if (feedDensity != null && productDensity != null)
                    recovery = Math.min(cutPossible,
                            cutVolume / feedDensity * productDensity * cut.recoveryEfficiency());
            }
            double recovered = Math.min(possible, recovery);
            var yieldResponse = profile.familyYieldResponses().get(product);
            if (yieldResponse != null && familyFeedAssay != null)
                recovered = Math.min(possible, recovered * yieldResponse.multiplier(familyFeedAssay));
            recovered = Math.min(possible, recovered * profile.operatingMultiplier(product,
                    inventory.operatingConditionOverrides()));
            if (recovered <= 0) continue;
            outputs.put(product, recovered);
            for (var fraction : fractions.entrySet()) remaining.put(fraction.getKey(),
                    Math.max(0, remaining.getOrDefault(fraction.getKey(), 0.0) - fraction.getValue() * recovered));
        }
        var residue = new RefineryLot("preview", "residue", remaining);
        double growth = residue.massKg() - (source == null ? 0 : process.feedstockKgPerBatch());
        if (growth > 0) maximum = Math.min(maximum, Math.max(0, process.storageCapacityKg(facility) - inventory.storedKg()) / growth);
        if (outputs.isEmpty()) { if (blocker.isEmpty()) blocker = "No recoverable products"; maximum = 0; }
        if (maximum <= 0 && blocker.isEmpty()) blocker = "Tailings storage full";
        var recipe = new IndustryRecipeCatalog.Recipe(template.applicationId(), template.requiredTechnologies(), template.improvements(),
                inputs, outputs, template.workersPerBatch(), template.minTier(),
                com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(profile.work().energyKwhPerBatch() / 24),
                false, process,
                profile.work(), template.factory(), plannedInputSources(inputs, ambient));
        return new Plan(recipe, profile, inventory, intake, residue, maximum, blocker,
                outputAssays(process, profile, familyFeedAssay, outputs, template.applicationId()));
    }

    private static OreAssay inputAssay(String material, Map<String, Double> stockedInputsKg,
                                       OreInventory stockedInputAssays, CommercialHub hub) {
        double bufferedKg = stockedInputsKg == null ? 0 : Math.max(0, stockedInputsKg.getOrDefault(material, 0.0));
        var order = hub == null ? null : hub.activeOrders().get(material);
        double marketKg = order == null ? 0 : Math.max(0, order.supplyKg());
        if (bufferedKg <= 0 && marketKg <= 0) return OreAssay.standard(material);
        if (bufferedKg > 0) return stockedInputAssays == null
                ? OreAssay.standard(material) : stockedInputAssays.assay(material, bufferedKg);
        return order.oreInventory().assay(material, marketKg);
    }

    private static List<ProcessInput> ambientInputs(IndustryRecipeCatalog.Recipe template) {
        return template.inputSources().stream()
                .filter(input -> input.source() == ProcessInput.Source.AMBIENT_ATMOSPHERE).toList();
    }

    private static List<ProcessInput> plannedInputSources(Map<String, Double> marketInputs,
                                                           List<ProcessInput> ambient) {
        var sources = new ArrayList<ProcessInput>();
        marketInputs.forEach((material, kg) -> sources.add(
                new ProcessInput(ProcessInput.Source.MARKET, material, kg)));
        sources.addAll(ambient);
        return List.copyOf(sources);
    }

    private static Map<String, Double> marketReagents(Map<String, Double> reagents,
                                                       List<ProcessInput> ambient) {
        var market = new TreeMap<>(reagents);
        for (var input : ambient) {
            double remaining = market.getOrDefault(input.materialId(), 0.0) - input.kgPerBatch();
            if (remaining <= 1e-9) market.remove(input.materialId());
            else market.put(input.materialId(), remaining);
        }
        return market;
    }

    private static boolean addAmbientInputs(GameState state, IndustrialFacility facility,
                                            List<ProcessInput> ambient,
                                            Map<String, Double> elements) {
        if (ambient.isEmpty()) return true;
        if (!ProcessInput.environmentAvailable(state, facility.planetId(), ambient)) return false;
        for (var input : ambient) {
            elemental(input.materialId(), input.kgPerBatch()).forEach((element, kg) ->
                    elements.merge(element, kg, Double::sum));
        }
        return true;
    }

    private static OreInventory outputAssays(RefineryProcess process, Profile profile, OreAssay feedAssay,
                                              Map<String, Double> outputs, String applicationId) {
        if (feedAssay == null || feedAssay.hydrocarbonFamilyVolumePercent().isEmpty()
                && feedAssay.distillationVolumePercentByBoilingPointC().isEmpty()) return OreInventory.empty();
        var lots = new ArrayList<OreLot>();
        for (var output : outputs.entrySet()) {
            var recovery = profile.familyRecoveryFractions().get(output.getKey());
            var cut = profile.distillationCuts().get(output.getKey());
            if (recovery == null && cut == null) continue;
            if (recovery != null && !recovery.keySet().containsAll(feedAssay.hydrocarbonFamilyVolumePercent().keySet()))
                throw new IllegalArgumentException("Refinery profile does not route every assayed hydrocarbon family");
            var recovered = recoveredFamilies(feedAssay, recovery, cut);
            Material material = requiredMaterial(output.getKey(), "Unknown refinery product: ");
            var outputCurve = outputCurve(feedAssay, cut, recovery);
            if (recovered.isEmpty()) recovered = material.hydrocarbonFamilyVolumePercent();
            if (recovered.isEmpty() && outputCurve.isEmpty()) continue;
            var outputElementCurve = cut == null ? Map.<Double, Map<String, Double>>of()
                    : feedAssay.distillationElementCurveForCutC(cut.initialBoilingPointC(),
                    cut.finalBoilingPointC(), material.composition());
            var outputFamilyCurve = cut == null ? Map.<Double, Map<String, Double>>of()
                    : feedAssay.familyDistillationCurveForCutC(cut.initialBoilingPointC(),
                    cut.finalBoilingPointC(), recovery == null ? Map.of() : recovery, recovered);
            lots.add(new OreLot(output.getKey(), "refinery:" + applicationId, output.getValue(),
                    new OreAssay(material.composition(), recovered, outputCurve, material.weightPerUnit() > 0
                            ? material.weightPerUnit() : null, outputElementCurve, outputFamilyCurve)));
        }
        return new OreInventory(lots);
    }
    private static Map<String, Double> recoveredFamilies(OreAssay feedAssay, Map<String, Double> recovery,
                                                          Profile.DistillationCut cut) {
        if (recovery == null || feedAssay.hydrocarbonFamilyVolumePercent().isEmpty()) return Map.of();
        Map<String, Double> sourceFamilies = cut != null
                ? feedAssay.familyVolumesInBoilingRangeC(cut.initialBoilingPointC(), cut.finalBoilingPointC())
                : Map.of();
        if (sourceFamilies.isEmpty()) sourceFamilies = feedAssay.hydrocarbonFamilyVolumePercent();
        var recovered = new TreeMap<String, Double>();
        sourceFamilies.forEach((family, volume) -> recovered.put(family, volume * recovery.get(family)));
        double total = recovered.values().stream().mapToDouble(Double::doubleValue).sum();
        if (total <= 0) return Map.of();
        recovered.replaceAll((family, volume) -> volume / total * 100);
        return Map.copyOf(recovered);
    }
    private static Map<Double, Double> outputCurve(OreAssay feedAssay, Profile.DistillationCut cut,
                                                    Map<String, Double> familyRecovery) {
        if (feedAssay.distillationVolumePercentByBoilingPointC().isEmpty()) return Map.of();
        if (cut != null) return feedAssay.distillationCurveForCutC(cut.initialBoilingPointC(), cut.finalBoilingPointC());
        return familyRecovery == null ? Map.of() : feedAssay.distillationVolumePercentByBoilingPointC();
    }
    private static Map<String, Double> elemental(String materialId, double mass) {
        var composition = ELEMENT_COMPOSITIONS.computeIfAbsent(materialId, RefineryProcess::elementComposition);
        var elements = new TreeMap<String, Double>();
        composition.forEach((element, fraction) -> elements.put(element, mass * fraction / 100));
        return elements;
    }

    private static Map<String, Double> elementComposition(String materialId) {
        var material = requiredMaterial(materialId, "Unknown refinery material: ");
        double total = material.composition().values().stream().mapToDouble(Double::doubleValue).sum();
        if (!Double.isFinite(total) || Math.abs(total - 100) > 1e-6
                || material.composition().values().stream().anyMatch(value -> !Double.isFinite(value) || value <= 0))
            throw new IllegalArgumentException("Refinery material needs mass-percent composition: " + materialId);
        return java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(material.composition()));
    }

    private static Material requiredMaterial(String materialId, String errorPrefix) {
        Material material = MATERIALS_BY_ID.get(materialId);
        if (material == null) throw new IllegalArgumentException(errorPrefix + materialId);
        return material;
    }

    private static Map<String, Material> loadMaterialIndex() {
        try {
            var materials = new HashMap<String, Material>();
            for (Material material : DataModelLoader.loadMaterials()) materials.putIfAbsent(material.id(), material);
            return Map.copyOf(materials);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
    private static Map<String, Double> scaled(Map<String, Double> amounts, double factor) {
        var result = new TreeMap<String, Double>(); amounts.forEach((id, kg) -> result.put(id, kg * factor)); return Map.copyOf(result);
    }
}
