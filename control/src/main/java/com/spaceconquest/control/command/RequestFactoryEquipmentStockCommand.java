package com.spaceconquest.control.command;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.HubStockTarget;
import com.spaceconquest.engine.technology.*;
import java.util.*;

/** Requests a real buyer inventory target for declared machinery; creates neither goods nor funding. */
public record RequestFactoryEquipmentStockCommand(String empireId, String bodyId, String applicationId,
                                                  int sophistication, int size, String facilityId) implements GameCommand {
    private SetHubStockTargetsCommand request(GameState state) {
        var definition = DevelopmentKnowledge.definition(applicationId);
        var generation = definition == null ? null : definition.generation(sophistication);
        var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(bodyId)).findFirst().orElse(null);
        var target = generation == null ? null : generation.size(size);
        if (target == null || !generation.facility() || hub == null) return null;
        List<FactoryInstallation.Machine> retained = List.of();
        double pools = 1;
        if (facilityId != null) {
            var facility = state.industrialFacilities().stream().filter(f -> f.id().equals(facilityId)
                    && f.ownerEntityId().equals(empireId) && f.applicationId().equals(applicationId) && f.planetId().equals(bodyId)).findFirst().orElse(null);
            var installed = facility == null ? null : DevelopedFactory.installation(facility);
            if (installed == null || sophistication < installed.sophistication()) return null;
            pools = DevelopedFactory.equipmentPools(facility);
            if (sophistication == installed.sophistication()) {
                if (size <= installed.size()) return null;
                retained = installed.machinery();
            }
            else if (size != installed.size()) return null;
        }
        var targets = new HashMap<String, HubStockTarget>();
        try {
            var materials = DataModelLoader.loadMaterials();
            for (var need : target.equipment()) {
                var material = equipmentMaterial(state, hub, materials, need.type(), need.minimumLevel());
                if (material == null) return null;
                double required = Math.max(0, need.quantityKg() * pools - retained.stream().filter(m -> m.type().equals(need.type())
                        && m.level() >= need.minimumLevel()).mapToDouble(FactoryInstallation.Machine::kg).sum());
                if (required == 0) continue;
                double kg = Math.max(required, hub.stockTargets().getOrDefault(material.id(), new HubStockTarget(0, 0)).targetStockKg());
                targets.put(material.id(), new HubStockTarget(kg, kg));
            }
        } catch (java.io.IOException failure) { return null; }
        return targets.isEmpty() ? null : new SetHubStockTargetsCommand(empireId, hub.id(), targets);
    }

    private Material equipmentMaterial(GameState state, CommercialHub hub, List<Material> materials,
                                       String type, int minimumLevel) {
        return materials.stream().filter(material -> material.equipment() != null
                        && material.equipment().type().equals(type) && material.equipment().level() >= minimumLevel)
                .min(Comparator.comparingInt((Material material) -> sourceRank(state, hub, material))
                        .thenComparingDouble(material -> marketPrice(hub, material))
                        .thenComparingInt(material -> material.equipment().level())
                        .thenComparing(Material::id))
                .orElse(null);
    }

    private int sourceRank(GameState state, CommercialHub hub, Material material) {
        var order = hub.activeOrders().get(material.id());
        if (order != null && order.supplyKg() > 1e-9) return 0;
        boolean localProducer = state.industrialFacilities().stream()
                .filter(facility -> facility.planetId().equals(hub.entityId()))
                .map(facility -> IndustryRecipeCatalog.find(facility.applicationId()))
                .filter(Objects::nonNull).anyMatch(recipe -> recipe.outputsKg().containsKey(material.id()));
        return localProducer ? 1 : 2;
    }

    private double marketPrice(CommercialHub hub, Material material) {
        var order = hub.activeOrders().get(material.id());
        return order == null ? Double.POSITIVE_INFINITY : order.pricePerKg();
    }

    @Override public boolean validate(GameState state) {
        if (state == null || empireId == null || bodyId == null || applicationId == null) return false;
        var command = request(state); return command != null && command.validate(state);
    }
    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        return request(state).apply(state);
    }
}
