package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.PhysicalUnitRounding;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.IndustryMarketProcessor;
import java.util.*;

/** Captured hardware recovery and a fully funded physical sale; no speculative salvage cash. */
public final class ShipRetirementSalvage {
    private ShipRetirementSalvage() {}
    public enum BlockerCode { LOCAL_MARKET_REQUIRED, STORAGE_CAPACITY, INVALID_TARIFF, INVALID_RECOVERY_PRICE, INSUFFICIENT_MARKET_FUNDS }
    public record BlockerData(BlockerCode code, String materialId) {}
    public record Sale(String hubId, Map<String, Double> materialsKg, double credits, List<String> blockers,
                       double buyerPaymentCredits, String tariffRecipient, double tariffCredits,
                       com.spaceconquest.engine.industry.OreInventory oreInventory, List<BlockerData> blockerData) {
        public Sale {
            materialsKg = PhysicalUnitRounding.kilograms(materialsKg); blockers = List.copyOf(blockers);
            oreInventory = oreInventory == null ? com.spaceconquest.engine.industry.OreInventory.empty() : oreInventory;
            blockerData = List.copyOf(blockerData);
        }
        public Sale(String hubId, Map<String, Double> materialsKg, double credits, List<String> blockers,
                    double buyerPaymentCredits, String tariffRecipient, double tariffCredits,
                    com.spaceconquest.engine.industry.OreInventory oreInventory) {
            this(hubId, materialsKg, credits, blockers, buyerPaymentCredits, tariffRecipient, tariffCredits, oreInventory, List.of());
        }
        public Sale(String hubId, Map<String, Double> materialsKg, double credits, List<String> blockers,
                    double buyerPaymentCredits, String tariffRecipient, double tariffCredits) {
            this(hubId, materialsKg, credits, blockers, buyerPaymentCredits, tariffRecipient, tariffCredits, null);
        }
        public Sale(String hubId, Map<String, Double> materialsKg, double credits, List<String> blockers) {
            this(hubId, materialsKg, credits, blockers, credits, null, 0);
        }
        public boolean ready() { return blockers.isEmpty(); }
    }
    public static Map<String, Double> materials(ShipDesign design, ShipInstance ship, ShipRetirementTechnology rules) {
        return materials(design, ship, rules, null);
    }
    public static Map<String, Double> materials(ShipDesign design, ShipInstance ship,
            ShipRetirementTechnology rules, ShipyardMaterialReceipt receipt) {
        var result = new HashMap<String, Double>(); var assembly = design.assembly();
        double hull = Math.clamp(ship.currentHullHealth() / ShipConstructionProcessor.COMMISSIONED_HULL_HEALTH, 0, 1);
        var frame = receipt == null || receipt.frameMaterialsKg().isEmpty()
                ? assembly.frame().materialsKg() : receipt.frameMaterialsKg();
        var armor = receipt == null || receipt.armorMaterialsKg().isEmpty()
                ? assembly.armor().materialsKg() : receipt.armorMaterialsKg();
        var returnProtection = receipt == null || receipt.returnProtectionMaterialsKg().isEmpty()
                ? assembly.returnProtection().materialsKg() : receipt.returnProtectionMaterialsKg();
        add(result, rules.recoveredHardware(frame), rules.frameRecoveryFraction() * hull);
        add(result, rules.recoveredHardware(armor), rules.armorRecoveryFraction() * hull);
        add(result, rules.recoveredHardware(returnProtection), rules.armorRecoveryFraction() * hull);
        for (int mount = 0; mount < assembly.installations().size(); mount++) {
            var installation = assembly.installations().get(mount);
            var component = installation.production();
            double recovery = rules.componentRecoveryFraction() * ship.moduleDamage().condition(mount);
            if (!installation.hardware().retirementFeedstockId().isBlank()) {
                double mass = component.materialsKg().values().stream().mapToDouble(Double::doubleValue).sum();
                result.merge(installation.hardware().retirementFeedstockId(), mass * recovery, Double::sum);
            } else {
                var actual = receipt == null ? Map.<String, Double>of()
                        : receipt.componentMaterialsKg().getOrDefault(installation.id(), Map.of());
                add(result, rules.recoveredHardware(actual.isEmpty() ? component.materialsKg() : actual), recovery);
            }
        }
        add(result, ship.storedCargoKg(), 1); add(result, ship.supplyState().materialsKg(), 1);
        add(result, ShipPowerProcessor.reserves(ship).generatorMaterialsKg(), 1);
        var drive = PropulsionCatalog.mainDrive(design.equippedModuleIds());
        if (drive != null) add(result, drive.propellantMaterials(ship.currentFuelKg()), 1);
        result.values().removeIf(kg -> kg <= 0); return Map.copyOf(result);
    }
    private static void add(Map<String, Double> target, Map<String, Double> source, double factor) {
        source.forEach((id, kg) -> target.merge(id, kg * factor, Double::sum));
    }
    public static Sale quote(GameState state, String yard, Map<String, Double> materials) {
        return quote(state, null, yard, materials, com.spaceconquest.engine.industry.OreInventory.empty());
    }
    public static Sale quote(GameState state, String yard, Map<String, Double> materials,
                             com.spaceconquest.engine.industry.OreInventory inventory) {
        return quote(state, null, yard, materials, inventory);
    }
    public static Sale quote(GameState state, String ownerId, String yard,
                             Map<String, Double> materials,
                             com.spaceconquest.engine.industry.OreInventory inventory) {
        var hub = state.commercialHubs().stream().filter(item -> yard.equals(item.entityId())).findFirst().orElse(null);
        var blockers = new ArrayList<String>(); var blockerData = new ArrayList<BlockerData>();
        double credits = 0, tariffBase = 0;
        if (hub == null) return new Sale("", materials, 0, List.of("A local market is required for recovered materials."),
                0, null, 0, null, List.of(new BlockerData(BlockerCode.LOCAL_MARKET_REQUIRED, null)));
        double mass = materials.values().stream().mapToDouble(Double::doubleValue).sum();
        double storageRoom = com.spaceconquest.engine.market.MarketStoragePolicy.availableKg(state, hub);
        if (!Double.isFinite(mass) || !Double.isFinite(storageRoom) || mass > storageRoom + 1e-6) {
            blockers.add("Market storage cannot accept all recovered materials."); blockerData.add(new BlockerData(BlockerCode.STORAGE_CAPACITY, null));
        }
        if (!Double.isFinite(hub.transactionTariffRate())) {
            blockers.add("Market tariff is invalid."); blockerData.add(new BlockerData(BlockerCode.INVALID_TARIFF, null));
        }
        for (var entry : materials.entrySet()) {
            var order = hub.activeOrders().get(entry.getKey());
            if (order == null || !Double.isFinite(order.pricePerKg()) || order.pricePerKg() < 0) {
                blockers.add("No valid recovery price for " + entry.getKey() + ".");
                blockerData.add(new BlockerData(BlockerCode.INVALID_RECOVERY_PRICE, entry.getKey()));
            }
            else {
                double bid = com.spaceconquest.engine.market.OrePricing.bidPrice(hub, entry.getKey(),
                        inventory.assay(entry.getKey(), entry.getValue()));
                credits += entry.getValue() * bid * IndustryMarketProcessor.WHOLESALE_SHARE;
                tariffBase += entry.getValue() * com.spaceconquest.engine.market.MarketHubPricing
                        .buyerPrice(hub, bid);
            }
        }
        double tariffRate = com.spaceconquest.engine.market.MarketTariffPolicy
                .tariffRate(state, hub, ownerId);
        double tariff = !Double.isFinite(hub.transactionTariffRate()) ? 0 : tariffBase * tariffRate;
        double buyerPayment = credits + tariff;
        double cash = state.marketAccounts().stream().filter(account -> hub.id().equals(account.hubId()))
                .mapToDouble(MarketAccount::unsettledSalesCredits).findFirst().orElse(0);
        if (!Double.isFinite(buyerPayment) || buyerPayment > cash + 1e-6) {
            blockers.add("Market funds cannot buy the complete recovery.");
            blockerData.add(new BlockerData(BlockerCode.INSUFFICIENT_MARKET_FUNDS, null));
        }
        String system = com.spaceconquest.engine.industry.ConstructionMaterials.systemForBody(state, yard);
        String controller = tariffRate <= 0.0 || system == null ? null : state.empires().stream()
                .filter(empire -> empire.controlledSystemIds().contains(system))
                .map(Empire::id).findFirst().orElse(null);
        return new Sale(hub.id(), materials, credits, blockers, buyerPayment, controller, tariff,
                inventory, blockerData);
    }
    public static GameState settle(GameState state, String owner, Sale sale) {
        return settle(state, owner, sale, "ship-retirement");
    }
    public static GameState settle(GameState state, String owner, Sale sale, String referenceId) {
        if (!sale.ready()) throw new IllegalArgumentException("Unfunded salvage sale");
        var hub = state.commercialHubs().stream().filter(item -> sale.hubId().equals(item.id())).findFirst().orElseThrow();
        var orders = new HashMap<>(hub.activeOrders());
        sale.materialsKg().forEach((id, kg) -> { var old = orders.get(id); orders.put(id, new MarketOrder(id, old.supplyKg() + kg, old.demandKg(), old.pricePerKg(), old.shortcomingScore(), old == null ? null : old.withSupply(old.supplyKg() + kg).oreInventory())); });
        var updated = hub.withInventory(state.turn(), hub.currentStoredWeightKg() + sale.materialsKg().values().stream().mapToDouble(Double::doubleValue).sum(), orders);
        var settled = ShipyardPayments.change(state.withCommercialHubs(state.commercialHubs().stream().map(item -> hub.id().equals(item.id()) ? updated : item).toList())
                .withMarketAccounts(state.marketAccounts().stream().map(account -> sale.hubId().equals(account.hubId())
                        ? account.spendCash(sale.buyerPaymentCredits()) : account).toList()), owner, sale.credits());
        settled = com.spaceconquest.engine.industry.OreTransfers.addToHub(settled, sale.hubId(), sale.oreInventory());
        if (sale.tariffRecipient() != null)
            settled = ShipyardPayments.change(settled, sale.tariffRecipient(), sale.tariffCredits());
        String ownerType = settled.corporations().stream().anyMatch(item -> owner.equals(item.id()))
                ? "CORPORATION" : "EMPIRE";
        var ledger = settled.financialDebtLedger().recordShipSalvageSale(ownerType, owner,
                sale.hubId(), sale.tariffRecipient(), sale.credits(), sale.buyerPaymentCredits(),
                sale.tariffCredits(), settled.turn(), referenceId);
        return settled.toBuilder().financialDebtLedger(ledger).build();
    }
}
