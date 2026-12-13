package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.market.MarketProcessor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Executes staffed life-support recovery using only materials physically present at the station. */
public final class OrbitalResourceRecoveryProcessor {
    private static final double EPSILON = 1e-8;
    private static final Map<String, OreAssay> ASSAYS = new ConcurrentHashMap<>();

    public GameState process(GameState state) {
        var hubs = new LinkedHashMap<String, CommercialHub>();
        state.commercialHubs().forEach(hub -> hubs.put(hub.id(), hub));
        var accounts = new LinkedHashMap<String, IndustryAccount>();
        state.industryAccounts().forEach(account -> accounts.put(account.facilityId(), account));
        for (OrbitalStation station : state.orbitalStations()) {
            var recoveryModule = recoveryModule(station);
            if (recoveryModule == null || !hasOnlineFarmModule(station)) continue;
            CommercialHub hub = hubs.values().stream().filter(item -> station.id().equals(item.entityId()))
                    .findFirst().orElse(null);
            if (hub == null) continue;
            double staffing = staffing(recoveryModule);
            if (staffing <= 0) continue;
            hub = recoverWastewater(state.turn(), hub, recoveryModule.resourceRecovery(), staffing);
            hub = recoverFarmResidues(state, station, hub, recoveryModule.resourceRecovery(), staffing, accounts);
            hubs.put(hub.id(), hub);
        }
        return state.toBuilder().commercialHubs(List.copyOf(hubs.values()))
                .industryAccounts(List.copyOf(accounts.values())).build();
    }

    private StationModule recoveryModule(OrbitalStation station) {
        if (!station.isOperational()) return null;
        return station.modules().stream().filter(StationModule::isOnline)
                .filter(module -> module.resourceRecovery() != null).findFirst().orElse(null);
    }

    private boolean hasOnlineFarmModule(OrbitalStation station) {
        return station.modules().stream().anyMatch(module -> module.isOnline()
                && StationModule.TYPE_HYDROPONIC_FOOD.equalsIgnoreCase(module.type())
                && module.cultivationFacilityCapacitySlots() > 0);
    }

    private double staffing(StationModule module) {
        if (module.requiredWorkers() <= 0) return 1;
        return Math.clamp((double) module.paidWorkers() / module.requiredWorkers(), 0, 1);
    }

    private CommercialHub recoverWastewater(long turn, CommercialHub hub,
                                             OrbitalResourceRecovery capability, double staffing) {
        MarketOrder wastewater = hub.activeOrders().get(capability.wastewaterMaterialId());
        if (wastewater == null || wastewater.supplyKg() <= EPSILON) return hub;
        double feedKg = Math.min(wastewater.supplyKg(), capability.wastewaterCapacityKgPerDay() * staffing);
        OreInventory feed = wastewater.oreInventory().take(capability.wastewaterMaterialId(), feedKg, wastewater.supplyKg());
        hub = removeFromHub(turn, hub, capability.wastewaterMaterialId(), feedKg);
        double recoveredKg = feedKg * capability.waterRecoveryFraction();
        double residueKg = feedKg - recoveredKg;
        hub = addToHub(turn, hub, capability.recoveredWaterMaterialId(), recoveredKg,
                relabel(feed, capability.recoveredWaterMaterialId(), recoveredKg));
        if (residueKg > EPSILON) hub = addToHub(turn, hub, capability.wastewaterResidueMaterialId(), residueKg,
                relabel(feed, capability.wastewaterResidueMaterialId(), residueKg));
        return hub;
    }

    private CommercialHub recoverFarmResidues(GameState state, OrbitalStation station, CommercialHub hub,
                                                OrbitalResourceRecovery capability, double staffing,
                                                Map<String, IndustryAccount> accounts) {
        double remainingKg = capability.organicResidueCapacityKgPerDay() * staffing;
        for (IndustrialFacility facility : state.industrialFacilities()) {
            if (remainingKg <= EPSILON || !station.id().equals(facility.planetId())
                    || !isControlledFarm(facility.applicationId())) continue;
            IndustryAccount account = accounts.get(facility.id());
            if (account == null) continue;
            var result = processFarmStock(account, capability, remainingKg,
                    Math.max(0, hub.storageCapacityKg() - hub.currentStoredWeightKg()));
            if (result.feedKg() <= EPSILON) continue;
            accounts.put(facility.id(), result.account());
            hub = addToHub(state.turn(), hub, result.nutrients().lots());
            remainingKg -= result.feedKg();
        }
        return hub;
    }

    private boolean isControlledFarm(String applicationId) {
        var recipe = IndustryRecipeCatalog.find(applicationId);
        return recipe != null && recipe.farming() != null && recipe.farming().controlled() != null;
    }

    private FarmResult processFarmStock(IndustryAccount account, OrbitalResourceRecovery capability,
                                        double capacityKg, double marketSpaceKg) {
        if (capability.organicInputsKgPerFarmBatch().isEmpty()
                || capability.recoveredNutrientsKgPerFarmBatch().isEmpty()) return FarmResult.empty(account);
        double inputMassPerBatch = capability.organicInputsKgPerFarmBatch().values()
                .stream().mapToDouble(Double::doubleValue).sum();
        double outputsPerBatch = capability.recoveredNutrientsKgPerFarmBatch().values()
                .stream().mapToDouble(Double::doubleValue).sum();
        double batches = Math.min(capacityKg / inputMassPerBatch, marketSpaceKg / outputsPerBatch);
        for (var input : capability.organicInputsKgPerFarmBatch().entrySet())
            batches = Math.min(batches, account.unsoldStockKg().getOrDefault(input.getKey(), 0.0) / input.getValue());
        if (batches <= EPSILON) return FarmResult.empty(account);
        return finishFarmBatch(account, capability, batches);
    }

    private FarmResult finishFarmBatch(IndustryAccount account, OrbitalResourceRecovery capability,
                                       double proposedBatches) {
        var stock = new HashMap<>(account.unsoldStockKg());
        OreInventory sourceLots = OreInventory.empty();
        double feedKg = 0;
        Map<String, Double> availableElements = new HashMap<>();
        for (var input : capability.organicInputsKgPerFarmBatch().entrySet()) {
            double amount = input.getValue() * proposedBatches;
            double before = stock.getOrDefault(input.getKey(), 0.0);
            OreInventory taken = account.oreInventory().take(input.getKey(), amount, before);
            feedKg += amount;
            sourceLots = sourceLots.plus(taken);
            taken.lots().forEach(lot -> lot.assay().elementsKg(lot.massKg())
                    .forEach((element, kg) -> availableElements.merge(element, kg, Double::sum)));
            stock.put(input.getKey(), Math.max(0, before - amount));
        }
        double feasible = nutrientFeasibleFraction(capability.recoveredNutrientsKgPerFarmBatch(), proposedBatches,
                availableElements);
        double batches = proposedBatches * feasible;
        if (batches < proposedBatches - EPSILON) return FarmResult.empty(account);
        return makeFarmOutputs(account, capability, stock, sourceLots, availableElements, batches, feedKg);
    }

    private double nutrientFeasibleFraction(Map<String, Double> targetKgPerBatch, double batches,
                                             Map<String, Double> availableElements) {
        Map<String, Double> required = new HashMap<>();
        targetKgPerBatch.forEach((material, kg) -> assay(material).elementsKg(kg * batches)
                .forEach((element, amount) -> required.merge(element, amount, Double::sum)));
        double fraction = 1;
        for (var entry : required.entrySet()) {
            if (entry.getValue() > EPSILON)
                fraction = Math.min(fraction, availableElements.getOrDefault(entry.getKey(), 0.0) / entry.getValue());
        }
        return Math.clamp(fraction, 0, 1);
    }

    private FarmResult makeFarmOutputs(IndustryAccount account, OrbitalResourceRecovery capability,
                                       Map<String, Double> stock, OreInventory sourceLots,
                                       Map<String, Double> availableElements, double batches, double feedKg) {
        OreInventory nutrients = OreInventory.empty();
        double nutrientKg = 0;
        for (var output : capability.recoveredNutrientsKgPerFarmBatch().entrySet()) {
            double amount = output.getValue() * batches;
            nutrientKg += amount;
            nutrients = nutrients.plus(new OreInventory(List.of(new OreLot(output.getKey(),
                    "orbital-life-support:" + account.facilityId(), amount, assay(output.getKey())))));
        }
        double residueKg = feedKg - nutrientKg;
        OreAssay residueAssay = residualAssay(availableElements, nutrients, residueKg);
        stock.merge(capability.organicResidueMaterialId(), residueKg, Double::sum);
        OreInventory updatedOre = account.oreInventory().adjusted(account.unsoldStockKg(), stock)
                .plus(new OreInventory(List.of(new OreLot(capability.organicResidueMaterialId(),
                        "orbital-life-support:" + account.facilityId(), residueKg, residueAssay))));
        var updated = copyAccount(account, stock, updatedOre);
        return new FarmResult(updated, nutrients, feedKg);
    }

    private OreAssay residualAssay(Map<String, Double> available, OreInventory nutrients, double residueKg) {
        Map<String, Double> elements = new HashMap<>(available);
        nutrients.lots().forEach(lot -> lot.assay().elementsKg(lot.massKg()).forEach((element, kg) ->
                elements.merge(element, -kg, Double::sum)));
        elements.entrySet().removeIf(entry -> entry.getValue() <= EPSILON);
        double elementMass = elements.values().stream().mapToDouble(Double::doubleValue).sum();
        if (!Double.isFinite(residueKg) || residueKg <= 0 || Math.abs(elementMass - residueKg) > 1e-5)
            throw new IllegalArgumentException("Organic recovery outputs do not conserve elemental mass");
        Map<String, Double> percentages = new HashMap<>();
        elements.forEach((element, kg) -> percentages.put(element, kg * 100 / elementMass));
        return new OreAssay(percentages);
    }

    private IndustryAccount copyAccount(IndustryAccount source, Map<String, Double> stock, OreInventory ore) {
        return new IndustryAccount(source.facilityId(), stock, source.producedKg(), source.soldKg(),
                source.inputCostsCredits(), source.wageCostsCredits(), source.salesCredits(),
                source.tariffCredits(), source.generatedKwh(), source.powerCostsCredits(),
                source.operatingCashCredits(), source.publicSubsidyEnabled(), source.subsidyCredits(),
                source.maintenanceCostsCredits(), source.paidWorkers(), source.refineryState(),
                source.farmingState(), ore, source.pendingProduction(), source.capturedKg())
                .withInputStockKg(source.inputStockKg())
                .withInputAssayInventory(source.inputOreInventory())
                .withHouseholdRetainedKg(source.householdRetainedKg())
                .withAssetConditionFraction(source.assetConditionFraction());
    }

    private CommercialHub removeFromHub(long turn, CommercialHub hub, String material, double amount) {
        MarketOrder old = hub.activeOrders().get(material);
        if (old == null) return hub;
        return updateHubOrder(turn, hub, material, old.withSupply(old.supplyKg() - amount), -amount);
    }

    private CommercialHub addToHub(long turn, CommercialHub hub, String material, double amount, OreInventory incoming) {
        if (amount <= EPSILON) return hub;
        MarketOrder old = hub.activeOrders().get(material);
        double supply = old == null ? 0 : old.supplyKg();
        double demand = old == null ? 0 : old.demandKg();
        double price = old == null ? MarketProcessor.basePricePerKg(material) : old.pricePerKg();
        double shortage = old == null ? 0 : old.shortcomingScore();
        var order = new MarketOrder(material, supply + amount, demand, price, shortage,
                (old == null ? OreInventory.empty() : old.oreInventory()).plus(incoming));
        return updateHubOrder(turn, hub, material, order, amount);
    }

    private CommercialHub addToHub(long turn, CommercialHub hub, List<OreLot> lots) {
        var updated = hub;
        Map<String, List<OreLot>> byMaterial = new HashMap<>();
        for (OreLot lot : lots) byMaterial.computeIfAbsent(lot.materialId(), ignored -> new ArrayList<>()).add(lot);
        for (var entry : byMaterial.entrySet()) {
            var inventory = new OreInventory(entry.getValue());
            updated = addToHub(turn, updated, entry.getKey(), inventory.massKg(entry.getKey()), inventory);
        }
        return updated;
    }

    private CommercialHub updateHubOrder(long turn, CommercialHub hub, String material,
                                         MarketOrder order, double weightDelta) {
        var orders = new HashMap<>(hub.activeOrders());
        orders.put(material, order);
        return hub.withInventory(turn, Math.max(0, hub.currentStoredWeightKg() + weightDelta), orders);
    }

    private OreInventory relabel(OreInventory source, String material, double targetKg) {
        var lots = new ArrayList<OreLot>();
        double sourceKg = source.lots().stream().mapToDouble(OreLot::massKg).sum();
        if (targetKg <= EPSILON || sourceKg <= EPSILON) return OreInventory.empty();
        double fraction = targetKg / sourceKg;
        for (OreLot lot : source.lots()) lots.add(new OreLot(material, lot.originId(),
                lot.massKg() * fraction, lot.assay()));
        return new OreInventory(lots);
    }

    private OreAssay assay(String material) {
        return ASSAYS.computeIfAbsent(material, OreAssay::standard);
    }

    private record FarmResult(IndustryAccount account, OreInventory nutrients, double feedKg) {
        static FarmResult empty(IndustryAccount account) {
            return new FarmResult(account, OreInventory.empty(), 0);
        }
    }
}
