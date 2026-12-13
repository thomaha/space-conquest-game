package com.spaceconquest.engine.ship;

import java.util.HashMap;
import java.util.Map;
import com.spaceconquest.engine.PhysicalUnitRounding;

/** Saved service intent and completed work for one ship at an orbital station. */
public record StationServiceOrder(
        String id,
        String ownerEntityId,
        String stationId,
        String berthModuleId,
        String sourceId,
        String shipId,
        ServiceType serviceType,
        String reactorFuelId,
        double requestedPropellantKg,
        double transferredPropellantKg,
        Map<String, Double> requestedMaterialsKg,
        Map<String, Double> transferredMaterialsKg,
        double dockingHoursCompleted,
        double transferHoursCompleted,
        double undockingHoursCompleted,
        Phase phase,
        boolean paused,
        String pauseReason,
        long createdTurn
) {
    public enum Phase { QUEUED, DOCKING, TRANSFERRING, UNDOCKING }
    public enum ServiceType { MARKET_REFUEL, STATION_FUEL, SUPPLY_RESTOCK }

    public StationServiceOrder {
        requireText(id, "id");
        requireText(ownerEntityId, "owner");
        requireText(stationId, "station");
        berthModuleId = berthModuleId == null || berthModuleId.isBlank() ? "" : berthModuleId.trim();
        requireText(sourceId, "service source");
        requireText(shipId, "ship");
        if (serviceType == null) throw new IllegalArgumentException("Station service order needs a service type");
        reactorFuelId = reactorFuelId == null || reactorFuelId.isBlank() ? null : reactorFuelId.trim();
        requestedPropellantKg = PhysicalUnitRounding.kilograms(requestedPropellantKg);
        transferredPropellantKg = PhysicalUnitRounding.kilograms(transferredPropellantKg);
        requestedMaterialsKg = normalized(requestedMaterialsKg);
        transferredMaterialsKg = normalized(transferredMaterialsKg);
        phase = phase == null ? Phase.QUEUED : phase;
        pauseReason = pauseReason == null ? "" : pauseReason.trim();
        if (!Double.isFinite(requestedPropellantKg) || requestedPropellantKg < 0
                || !Double.isFinite(transferredPropellantKg) || transferredPropellantKg < 0
                || transferredPropellantKg > requestedPropellantKg + 1e-7
                || !Double.isFinite(dockingHoursCompleted) || dockingHoursCompleted < 0
                || !Double.isFinite(transferHoursCompleted) || transferHoursCompleted < 0
                || !Double.isFinite(undockingHoursCompleted) || undockingHoursCompleted < 0
                || createdTurn < 0 || phase == Phase.QUEUED && hasProgress(dockingHoursCompleted,
                transferHoursCompleted, undockingHoursCompleted, transferredPropellantKg, transferredMaterialsKg))
            throw new IllegalArgumentException("Invalid station service order progress");
        if (phase == Phase.DOCKING && hasTransferProgress(transferHoursCompleted, undockingHoursCompleted,
                transferredPropellantKg, transferredMaterialsKg)
                || phase == Phase.TRANSFERRING && undockingHoursCompleted > 0)
            throw new IllegalArgumentException("Station service progress does not match its phase");
        for (var entry : transferredMaterialsKg.entrySet()) {
            if (entry.getValue() > requestedMaterialsKg.getOrDefault(entry.getKey(), 0.0) + 1e-7)
                throw new IllegalArgumentException("Station service transfer exceeds requested material: " + entry.getKey());
        }
        if (serviceType == ServiceType.SUPPLY_RESTOCK
                ? requestedPropellantKg > 1e-9 || requestedMaterialsKg.isEmpty()
                : requestedPropellantKg <= 0)
            throw new IllegalArgumentException("Station service quantities do not match the service type");
        if (!paused && !pauseReason.isBlank())
            throw new IllegalArgumentException("Active station service order cannot have a pause reason");
        if (paused && pauseReason.isBlank())
            throw new IllegalArgumentException("Paused station service order needs a pause reason");
    }

    public StationServiceOrder(String id, String ownerEntityId, String stationId, String sourceId,
            String shipId, ServiceType serviceType, String reactorFuelId, double requestedPropellantKg,
            double transferredPropellantKg, Map<String, Double> requestedMaterialsKg,
            Map<String, Double> transferredMaterialsKg, double dockingHoursCompleted,
            double transferHoursCompleted, double undockingHoursCompleted, Phase phase,
            boolean paused, String pauseReason, long createdTurn) {
        this(id, ownerEntityId, stationId, "", sourceId, shipId, serviceType, reactorFuelId,
                requestedPropellantKg, transferredPropellantKg, requestedMaterialsKg,
                transferredMaterialsKg, dockingHoursCompleted, transferHoursCompleted,
                undockingHoursCompleted, phase, paused, pauseReason, createdTurn);
    }

    public Map<String, Double> remainingMaterialsKg() {
        var remaining = new HashMap<String, Double>();
        requestedMaterialsKg.forEach((id, kg) -> {
            double amount = Math.max(0, kg - transferredMaterialsKg.getOrDefault(id, 0.0));
            if (amount > 1e-9) remaining.put(id, amount);
        });
        return Map.copyOf(remaining);
    }

    public double remainingPropellantKg() {
        return Math.max(0, requestedPropellantKg - transferredPropellantKg);
    }

    public StationServiceOrder withProgress(double propellantKg, Map<String, Double> materialsKg,
            double dockingHours, double transferHours, double undockingHours, Phase nextPhase) {
        if (paused) throw new IllegalStateException("Resume station service before advancing it");
        var nextMaterials = normalized(materialsKg);
        if (propellantKg + 1e-7 < transferredPropellantKg
                || dockingHours + 1e-7 < dockingHoursCompleted
                || transferHours + 1e-7 < transferHoursCompleted
                || undockingHours + 1e-7 < undockingHoursCompleted
                || nextPhase == null || nextPhase.ordinal() < phase.ordinal())
            throw new IllegalArgumentException("Station service progress cannot move backwards");
        for (var entry : transferredMaterialsKg.entrySet()) {
            if (nextMaterials.getOrDefault(entry.getKey(), 0.0) + 1e-7 < entry.getValue())
                throw new IllegalArgumentException("Transferred material progress cannot move backwards: "
                        + entry.getKey());
        }
        return new StationServiceOrder(id, ownerEntityId, stationId, berthModuleId, sourceId, shipId, serviceType, reactorFuelId, requestedPropellantKg,
                propellantKg, requestedMaterialsKg, nextMaterials, dockingHours, transferHours,
                undockingHours, nextPhase, false, "", createdTurn);
    }

    public StationServiceOrder paused(String reason) {
        return new StationServiceOrder(id, ownerEntityId, stationId, berthModuleId, sourceId, shipId, serviceType, reactorFuelId, requestedPropellantKg,
                transferredPropellantKg, requestedMaterialsKg, transferredMaterialsKg, dockingHoursCompleted,
                transferHoursCompleted, undockingHoursCompleted, phase, true, reason, createdTurn);
    }

    public StationServiceOrder resumed() {
        return new StationServiceOrder(id, ownerEntityId, stationId, berthModuleId, sourceId, shipId, serviceType, reactorFuelId, requestedPropellantKg,
                transferredPropellantKg, requestedMaterialsKg, transferredMaterialsKg, dockingHoursCompleted,
                transferHoursCompleted, undockingHoursCompleted, phase, false, "", createdTurn);
    }

    public StationServiceOrder assignedTo(String moduleId) {
        return new StationServiceOrder(id, ownerEntityId, stationId, moduleId, sourceId, shipId, serviceType,
                reactorFuelId, requestedPropellantKg, transferredPropellantKg, requestedMaterialsKg,
                transferredMaterialsKg, dockingHoursCompleted, transferHoursCompleted,
                undockingHoursCompleted, phase, paused, pauseReason, createdTurn);
    }

    public StationServiceOrder addRequestedMaterials(Map<String, Double> additionalMaterialsKg) {
        var updated = new HashMap<>(requestedMaterialsKg);
        normalized(additionalMaterialsKg).forEach((materialId, amount) ->
                updated.merge(materialId, amount, Double::sum));
        return new StationServiceOrder(id, ownerEntityId, stationId, berthModuleId, sourceId, shipId,
                serviceType, reactorFuelId, requestedPropellantKg, transferredPropellantKg, updated,
                transferredMaterialsKg, dockingHoursCompleted, transferHoursCompleted,
                undockingHoursCompleted, phase, paused, pauseReason, createdTurn);
    }

    private static Map<String, Double> normalized(Map<String, Double> values) {
        if (values == null || values.isEmpty()) return Map.of();
        var result = new HashMap<String, Double>();
        values.forEach((id, kg) -> {
            requireText(id, "material");
            if (kg == null || !Double.isFinite(kg) || kg <= 0)
                throw new IllegalArgumentException("Invalid station service material quantity");
            double rounded = PhysicalUnitRounding.kilograms(kg);
            if (rounded > 0) result.put(id, rounded);
        });
        return Map.copyOf(result);
    }

    private static boolean hasProgress(double docking, double transfer, double undocking, double propellant,
                                      Map<String, Double> materials) {
        return docking > 0 || transfer > 0 || undocking > 0 || propellant > 0 || !materials.isEmpty();
    }

    private static boolean hasTransferProgress(double transfer, double undocking, double propellant,
                                                Map<String, Double> materials) {
        return transfer > 0 || undocking > 0 || propellant > 0 || !materials.isEmpty();
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Station service order needs " + field);
    }
}
