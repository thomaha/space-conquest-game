package com.spaceconquest.control.command;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.habitation.PassengerStasis;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.ship.ShipConstructionOrder;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.PropulsionCatalog;
import com.spaceconquest.engine.ship.ShipConstructionRequirements;
import com.spaceconquest.engine.ship.ShipyardWorkCapacity;
import com.spaceconquest.engine.ship.ShipManufacturingCapacity;
import com.spaceconquest.engine.ship.ShipComponentCatalog;
import com.spaceconquest.engine.ship.ChemicalFreighterCatalog;
import com.spaceconquest.engine.macrostructure.StationModule;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.OptionalDouble;

/** Stages a ship build; daily work consumes local materials before commissioning a hull. */
public record QueueShipBuildCommand(String ownerEntityId, String designId,
                                    String systemId) implements GameCommand {
    @Override
    public boolean validate(GameState state) {
        if (state == null || ownerEntityId == null || designId == null || systemId == null) {
            return false;
        }
        Empire owner = com.spaceconquest.engine.economy.EconomicOwnership.empireFor(state, ownerEntityId);
        var corporation = state.corporations().stream()
                .filter(value -> ownerEntityId.equals(value.id())).findFirst().orElse(null);
        boolean independentNation = corporation != null && corporation.isIndependentNation();
        if (resolveYardEntity(state) == null || !independentNation && (owner == null
                || !ownerEntityId.equals(owner.id())
                && !com.spaceconquest.engine.economy.EconomicOwnership.corporationsAllowed(owner))) return false;
        List<String> known = knownTechnologies(state, owner, independentNation);
        var blueprint = state.shipDesigns().stream().filter(design -> design.id().equals(designId)
                && !design.isRealizedEquipmentSnapshot()).findFirst().orElse(null);
        if (blueprint == null) return false;
        var realized = com.spaceconquest.engine.ship.ShipBlueprintFactory.resolveForConstruction(state, blueprint, blueprint.id());
        return realized.valid() && state.shipDesigns().stream().anyMatch(design -> design.id().equals(designId)
                && ownerEntityId.equals(design.ownerEntityId())
                && com.spaceconquest.engine.ship.HullTechnology.canBuild(state, ownerEntityId, design.hullFrame())
                && (design.hullFrame() == null || design.hullFrame().applicationId().isBlank()
                || com.spaceconquest.engine.ship.ShipApplicationProduction.requirementsMet(state, ownerEntityId,
                design.hullFrame().applicationId()))
                && com.spaceconquest.engine.ship.CombatModuleCatalog.researched(design.equippedModuleIds(), known)
                && com.spaceconquest.engine.ship.ShipApplicationProduction.moduleRequirementsMet(state, ownerEntityId,
                design.equippedModuleIds())
                && (!design.equippedModuleIds().contains(PassengerStasis.MODULE_ID)
                || known.contains(PassengerStasis.TECHNOLOGY_ID))
                && PropulsionCatalog.researched(design.equippedModuleIds(),
                known)
                && ShipComponentCatalog.powerResearched(design.equippedModuleIds(), known)
                && com.spaceconquest.engine.ship.ShipMiningModuleCatalog.researched(design.equippedModuleIds(), known)
                && com.spaceconquest.engine.ship.SensorModuleCatalog.researched(design.equippedModuleIds(), known)
                && ChemicalFreighterCatalog.researched(design.equippedModuleIds(), known)
                && ChemicalFreighterCatalog.compatible(design.equippedModuleIds())
                && PropulsionCatalog.validConfiguration(design.equippedModuleIds(),
                design.fuelCapacityKg())
                && (!design.isProprietaryCorporateDesign() || independentNation || !ownerEntityId.equals(owner.id())));
    }

    private List<String> knownTechnologies(GameState state, Empire owner, boolean independentNation) {
        return independentNation ? state.developmentKnowledge().knownIds(state, ownerEntityId).stream().toList()
                : owner.unlockedTechIds();
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        ShipDesign blueprint = state.shipDesigns().stream()
                .filter(item -> designId.equals(item.id()) && !item.isRealizedEquipmentSnapshot()).findFirst().orElseThrow();
        String orderId = "ship_order_" + UUID.randomUUID();
        var evaluation = com.spaceconquest.engine.ship.ShipBlueprintFactory.resolveForConstruction(state, blueprint,
                "built_equipment_" + orderId);
        if (!evaluation.valid()) return state;
        ShipDesign design = evaluation.design();
        String bodyId = resolveYardEntity(state);
        ShipConstructionRequirements.Estimate estimate = ShipConstructionRequirements.estimate(design);
        List<ShipConstructionOrder> orders = new ArrayList<>(state.shipConstructionOrders());
        orders.add(new ShipConstructionOrder(orderId,
                ownerEntityId, design.id(), systemId, bodyId, 0.0, estimate.workUnits(),
                estimate.materialsKg(), Map.of(), resolveYard(state).contract(), null, null, null, null, null,
                Map.of(), blueprint.constructionType()));
        List<ShipDesign> designs = new ArrayList<>(state.shipDesigns());
        designs.add(design);
        return state.toBuilder().shipDesigns(designs).shipConstructionOrders(orders).build();
    }

    /** Exact full-bill estimate used only when a player explicitly requests ship financing. */
    OptionalDouble financingCost(GameState state) {
        if (state == null) return OptionalDouble.empty();
        String ownerType = InvestmentOrderPurchaseQuote.ownerType(state, ownerEntityId);
        GameState funded = InvestmentOrderPurchaseQuote.quoteFundedSnapshot(state, ownerType, ownerEntityId);
        if (funded == null || !validate(funded)) return OptionalDouble.empty();
        ShipDesign blueprint = funded.shipDesigns().stream().filter(item -> designId.equals(item.id())
                && ownerEntityId.equals(item.ownerEntityId()) && !item.isRealizedEquipmentSnapshot())
                .findFirst().orElse(null);
        var yard = resolveYard(funded);
        if (blueprint == null || yard == null) return OptionalDouble.empty();
        var evaluation = com.spaceconquest.engine.ship.ShipBlueprintFactory.resolveForConstruction(
                funded, blueprint, blueprint.id());
        if (!evaluation.valid()) return OptionalDouble.empty();
        var bill = ShipConstructionRequirements.estimate(evaluation.design()).materialsKg();
        double mass = bill.values().stream().mapToDouble(Double::doubleValue).sum();
        boolean orbital = funded.orbitalStations().stream().anyMatch(station -> yard.yardId().equals(station.id()));
        ConstructionMaterials.Purchase purchase = orbital
                ? ConstructionMaterials.buyOrbitalUpTo(funded, systemId, yard.yardId(), ownerEntityId, bill, mass)
                : ConstructionMaterials.buyUpTo(funded, yard.yardId(), ownerEntityId, bill, mass);
        if (!purchase.covers(bill)) return OptionalDouble.empty();
        double materialCost = com.spaceconquest.engine.economy.EconomicOwnership.cash(funded, ownerEntityId)
                - com.spaceconquest.engine.economy.EconomicOwnership.cash(purchase.state(), ownerEntityId);
        double serviceFee = yard.contract() == null ? 0.0
                : ShipConstructionRequirements.estimate(evaluation.design()).workUnits()
                * yard.contract().feeCreditsPerWorkUnit();
        double total = materialCost + serviceFee;
        return Double.isFinite(total) && total > 0 ? OptionalDouble.of(total) : OptionalDouble.empty();
    }

    /** Checks build eligibility with temporary cash for yard fees; used only to keep financing available in the UI. */
    public boolean validateForFinancing(GameState state) {
        if (state == null) return false;
        String ownerType = InvestmentOrderPurchaseQuote.ownerType(state, ownerEntityId);
        GameState funded = InvestmentOrderPurchaseQuote.quoteFundedSnapshot(state, ownerType, ownerEntityId);
        return funded != null && validate(funded);
    }

    /** Reserves a quoted full construction budget for the saved order. */
    GameState applyWithInvestmentEscrow(GameState state) {
        OptionalDouble quote = financingCost(state);
        if (quote.isEmpty() || com.spaceconquest.engine.economy.EconomicOwnership.cash(state, ownerEntityId)
                + 0.000001 < quote.getAsDouble()) return state;
        GameState queued = apply(state);
        if (queued == state) return state;
        var previous = state.shipConstructionOrders().stream().map(ShipConstructionOrder::id)
                .collect(java.util.stream.Collectors.toSet());
        var created = queued.shipConstructionOrders().stream().filter(order -> !previous.contains(order.id())
                && ownerEntityId.equals(order.ownerEntityId()))
                .reduce((first, second) -> second).orElse(null);
        if (created == null) return state;
        var reserved = new ShipConstructionOrder(created.id(), created.ownerEntityId(), created.designId(),
                created.systemId(), created.yardBodyId(), created.accumulatedWorkHours(),
                created.requiredWorkHours(), created.requiredMaterialsKg(), created.consumedMaterialsKg(),
                created.yardContract(), created.priority(), created.deployment(), created.refit(),
                created.replacement(), created.retirement(), created.consumedSourcesKg(),
                created.constructionType(), quote.getAsDouble());
        var orders = queued.shipConstructionOrders().stream().map(order -> order.id().equals(created.id())
                ? reserved : order).toList();
        var debited = com.spaceconquest.engine.ship.ShipyardPayments.change(queued, ownerEntityId,
                -quote.getAsDouble());
        return debited.withShipConstructionOrders(orders);
    }

    public com.spaceconquest.engine.ship.ShipyardAccess.Offer resolveYard(GameState state) {
        if (state == null || systemId == null || ownerEntityId == null || designId == null) return null;
        var design = state.shipDesigns().stream().filter(item -> designId.equals(item.id()) && ownerEntityId.equals(item.ownerEntityId())
                && !item.isRealizedEquipmentSnapshot()).findFirst().orElse(null);
        return com.spaceconquest.engine.ship.ShipyardAccess.select(state, ownerEntityId, systemId, design,
                design == null ? null : design.constructionType());
    }
    /** Compatibility constructor; the blueprint now exclusively owns construction authorization. */
    @Deprecated
    public QueueShipBuildCommand(String ownerEntityId, String designId, String systemId,
            com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType ignored) {
        this(ownerEntityId, designId, systemId);
    }
    public String resolveYardEntity(GameState state) {
        var offer = resolveYard(state); return offer == null ? null : offer.yardId();
    }
}
