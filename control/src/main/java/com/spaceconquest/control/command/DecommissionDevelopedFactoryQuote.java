package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.DevelopedFactory;
import com.spaceconquest.engine.industry.FactoryInstallation;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.ship.ShipRetirementSalvage;
import java.util.*;

/** Read-only decommission estimate using the facility's captured construction and machinery recovery routes. */
public record DecommissionDevelopedFactoryQuote(String ownerId, String facilityId,
        ShipRetirementSalvage.Sale sale, Map<String, Double> residualMaterialsKg, List<String> blockers,
        List<BlockerData> blockerData) {
    public enum BlockerCode { OWNED_FACTORY_REQUIRED, FACTORY_INCOMPLETE_OR_PROJECT, CLEAR_FACTORY_INVENTORY,
        NO_CAPTURED_CONSTRUCTION_RECEIPT, NO_CAPTURED_CONSTRUCTION_RECOVERY_ROUTE, NO_CONSTRUCTION_RECOVERY_ROUTE,
        NO_MACHINERY_RECOVERY_ROUTE, LOCAL_MARKET_REQUIRED, STORAGE_CAPACITY, INVALID_TARIFF,
        INVALID_RECOVERY_PRICE, INSUFFICIENT_MARKET_FUNDS }
    public record BlockerData(BlockerCode code, String materialId) {}
    public DecommissionDevelopedFactoryQuote {
        residualMaterialsKg = Map.copyOf(residualMaterialsKg); blockers = List.copyOf(blockers); blockerData = List.copyOf(blockerData);
    }
    public DecommissionDevelopedFactoryQuote(String ownerId, String facilityId, ShipRetirementSalvage.Sale sale,
            Map<String, Double> residualMaterialsKg, List<String> blockers) {
        this(ownerId, facilityId, sale, residualMaterialsKg, blockers, List.of());
    }
    public boolean ready() { return sale != null && sale.ready() && blockers.isEmpty(); }

    public static DecommissionDevelopedFactoryQuote inspect(GameState state, String owner, String id) {
        var facility = state == null || id == null ? null : state.industrialFacilities().stream()
                .filter(item -> id.equals(item.id())).findFirst().orElse(null);
        if (facility == null || owner == null || !owner.equals(facility.ownerEntityId()))
            return blocked(owner, id, BlockerCode.OWNED_FACTORY_REQUIRED, null);
        var installation = DevelopedFactory.installation(facility);
        if (installation == null || facility.tier() < 1 || facility.isUndergoingExpansion()
                || state.expansionProjects().stream().anyMatch(project -> id.equals(project.facilityId())))
            return blocked(owner, id, BlockerCode.FACTORY_INCOMPLETE_OR_PROJECT, null);
        if (state.industryAccounts().stream().anyMatch(account -> id.equals(account.facilityId())
                && (account.unsoldStockKg().values().stream().anyMatch(kg -> kg > 1e-6)
                || account.farmingState().cultivatedBatches() > 0
                || account.refineryState().storedKg() > 1e-6
                || !account.oreInventory().lots().isEmpty()
                || !account.pendingProduction().isEmpty())))
            return blocked(owner, id, BlockerCode.CLEAR_FACTORY_INVENTORY, null);
        var outputs = new HashMap<String, Double>();
        var residuals = new HashMap<String, Double>();
        var reasons = new ArrayList<String>(); var blockerData = new ArrayList<BlockerData>();
        addEmbodied(installation, outputs, residuals, reasons, blockerData);
        addMachines(installation.machinery(), outputs, reasons, blockerData);
        addMachines(installation.retiredMachinery(), outputs, reasons, blockerData);
        if (!reasons.isEmpty()) return new DecommissionDevelopedFactoryQuote(owner, id, null, residuals, reasons, blockerData);
        var sale = ShipRetirementSalvage.quote(state, owner, facility.planetId(), outputs,
                com.spaceconquest.engine.industry.OreInventory.empty());
        reasons.addAll(sale.blockers());
        sale.blockerData().stream().map(DecommissionDevelopedFactoryQuote::saleBlocker).forEach(blockerData::add);
        return new DecommissionDevelopedFactoryQuote(owner, id, sale, residuals, reasons, blockerData);
    }

    private static void addEmbodied(FactoryInstallation installation, Map<String, Double> outputs,
                                    Map<String, Double> residuals, List<String> blockers, List<BlockerData> blockerData) {
        if (installation.embodiedMaterialsKg().isEmpty()) add(blockers, blockerData, BlockerCode.NO_CAPTURED_CONSTRUCTION_RECEIPT, null);
        if (!installation.constructionMaterialReceipts().isEmpty()) {
            for (var receipt : installation.constructionMaterialReceipts()) {
                if (receipt.recoveryOutputsKgPerInputKg().isEmpty()) {
                    add(blockers, blockerData, BlockerCode.NO_CAPTURED_CONSTRUCTION_RECOVERY_ROUTE, receipt.sourceMaterialId());
                    continue;
                }
                receipt.recoveryOutputsKgPerInputKg().forEach((material, ratio) ->
                        outputs.merge(material, receipt.quantityKg() * ratio, Double::sum));
                double residue = receipt.quantityKg() * receipt.residualKgPerInputKg();
                if (residue > 1e-9) residuals.merge(receipt.sourceMaterialId(), residue, Double::sum);
            }
            return;
        }
        var sourceMaterials = embodiedSources(installation);
        for (var source : sourceMaterials.entrySet()) {
            String requiredId = recoveryRequirement(installation, source.getKey());
            var route = requiredId == null ? null : installation.constructionRecoveryOutputsKgPerInputKg().get(requiredId);
            var residualRatio = requiredId == null ? null
                    : installation.constructionRecoveryResidualKgPerInputKg().get(requiredId);
            if (route == null || residualRatio == null) {
                add(blockers, blockerData, BlockerCode.NO_CONSTRUCTION_RECOVERY_ROUTE, source.getKey()); continue;
            }
            route.forEach((material, ratio) -> outputs.merge(material, source.getValue() * ratio, Double::sum));
            double residual = source.getValue() * residualRatio;
            if (residual > 1e-9) residuals.put(source.getKey(), residual);
        }
    }

    private static Map<String, Double> embodiedSources(FactoryInstallation installation) {
        if (installation.installedMaterialSourcesKg().isEmpty()) return installation.embodiedMaterialsKg();
        var remaining = new HashMap<>(installation.installedMaterialSourcesKg());
        var machines = new ArrayList<>(installation.machinery()); machines.addAll(installation.retiredMachinery());
        machines.forEach(machine -> remaining.computeIfPresent(machine.materialId(), (id, kg) -> {
            double amount = kg - machine.kg(); return amount <= 1e-6 ? null : amount;
        }));
        var catalog = com.spaceconquest.engine.industry.MaterialGradePolicy.catalog();
        var requirements = installation.embodiedMaterialsKg().entrySet().stream()
                .sorted(Comparator.<Map.Entry<String, Double>>comparingInt(entry ->
                        com.spaceconquest.engine.industry.MaterialGradePolicy.minimumGrade(entry.getKey(), catalog))
                        .reversed().thenComparing(Map.Entry::getKey)).toList();
        var recovered = new HashMap<String, Double>();
        for (var requirement : requirements) {
            double needed = requirement.getValue();
            for (String candidate : com.spaceconquest.engine.industry.MaterialGradePolicy
                    .qualifyingMaterialIds(requirement.getKey(), catalog)) {
                double amount = Math.min(needed, remaining.getOrDefault(candidate, 0.0));
                if (amount <= 0) continue;
                recovered.merge(candidate, amount, Double::sum);
                remaining.merge(candidate, -amount, Double::sum);
                needed -= amount;
                if (needed <= 1e-7) break;
            }
            if (needed > 1e-7) recovered.merge(requirement.getKey(), needed, Double::sum);
        }
        return Map.copyOf(recovered);
    }

    private static String recoveryRequirement(FactoryInstallation installation, String sourceId) {
        if (installation.constructionRecoveryOutputsKgPerInputKg().containsKey(sourceId)
                && installation.constructionRecoveryResidualKgPerInputKg().containsKey(sourceId)) return sourceId;
        var catalog = com.spaceconquest.engine.industry.MaterialGradePolicy.catalog();
        return installation.embodiedMaterialsKg().keySet().stream()
                .filter(required -> com.spaceconquest.engine.industry.MaterialGradePolicy
                        .qualifyingMaterialIds(required, catalog).contains(sourceId))
                .filter(required -> installation.constructionRecoveryOutputsKgPerInputKg().containsKey(required)
                        && installation.constructionRecoveryResidualKgPerInputKg().containsKey(required))
                .findFirst().orElse(null);
    }

    private static void addMachines(List<FactoryInstallation.Machine> machines, Map<String, Double> outputs,
                                    List<String> blockers, List<BlockerData> blockerData) {
        for (var machine : machines) {
            if (machine.recoveryOutputsKgPerInputKg().isEmpty()) {
                add(blockers, blockerData, BlockerCode.NO_MACHINERY_RECOVERY_ROUTE, machine.materialId()); continue;
            }
            machine.recoveryOutputsKgPerInputKg().forEach((material, ratio) -> outputs.merge(material, machine.kg() * ratio, Double::sum));
        }
    }

    private static void add(List<String> messages, List<BlockerData> data, BlockerCode code, String materialId) {
        var blocker = new BlockerData(code, materialId); data.add(blocker); messages.add(message(blocker));
    }
    private static DecommissionDevelopedFactoryQuote blocked(String owner, String id, BlockerCode code, String materialId) {
        var blocker = new BlockerData(code, materialId);
        return new DecommissionDevelopedFactoryQuote(owner, id, null, Map.of(), List.of(message(blocker)), List.of(blocker));
    }
    private static BlockerData saleBlocker(ShipRetirementSalvage.BlockerData blocker) {
        var code = switch (blocker.code()) {
            case LOCAL_MARKET_REQUIRED -> BlockerCode.LOCAL_MARKET_REQUIRED;
            case STORAGE_CAPACITY -> BlockerCode.STORAGE_CAPACITY;
            case INVALID_TARIFF -> BlockerCode.INVALID_TARIFF;
            case INVALID_RECOVERY_PRICE -> BlockerCode.INVALID_RECOVERY_PRICE;
            case INSUFFICIENT_MARKET_FUNDS -> BlockerCode.INSUFFICIENT_MARKET_FUNDS;
        };
        return new BlockerData(code, blocker.materialId());
    }
    private static String message(BlockerData blocker) {
        return switch (blocker.code()) {
            case OWNED_FACTORY_REQUIRED -> "An owned factory is required.";
            case FACTORY_INCOMPLETE_OR_PROJECT -> "The developed factory must be complete and have no pending project.";
            case CLEAR_FACTORY_INVENTORY -> "Clear stored output and residues, pending production and active crops first.";
            case NO_CAPTURED_CONSTRUCTION_RECEIPT -> "No captured construction-material receipt is available.";
            case NO_CAPTURED_CONSTRUCTION_RECOVERY_ROUTE -> "No captured construction recovery route for " + blocker.materialId() + ".";
            case NO_CONSTRUCTION_RECOVERY_ROUTE -> "No construction recovery route for " + blocker.materialId() + ".";
            case NO_MACHINERY_RECOVERY_ROUTE -> "No machinery recovery route for " + blocker.materialId() + ".";
            case LOCAL_MARKET_REQUIRED -> "A local market is required for recovered materials.";
            case STORAGE_CAPACITY -> "Market storage cannot accept all recovered materials.";
            case INVALID_TARIFF -> "Market tariff is invalid.";
            case INVALID_RECOVERY_PRICE -> "No valid recovery price for " + blocker.materialId() + ".";
            case INSUFFICIENT_MARKET_FUNDS -> "Market funds cannot buy the complete recovery.";
        };
    }
}
