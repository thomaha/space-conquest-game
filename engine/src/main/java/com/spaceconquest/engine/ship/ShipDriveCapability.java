package com.spaceconquest.engine.ship;

import java.util.List;

/** Application-defined propellant and exhaust characteristics for a main drive. */
public record ShipDriveCapability(String moduleId, String technologyId, String propellantId, String oxidizerId,
                                  double fuelFraction, double exhaustVelocityMps,
                                  List<DriveFuelCapability> reactorFuels,
                                  ShipDriveModuleCapability module) {
    public ShipDriveCapability(String moduleId, String technologyId, String propellantId, String oxidizerId,
                               double fuelFraction, double exhaustVelocityMps) {
        this(moduleId, technologyId, propellantId, oxidizerId, fuelFraction, exhaustVelocityMps, List.of(), null);
    }

    public ShipDriveCapability(String moduleId, String technologyId, String propellantId, String oxidizerId,
                               double fuelFraction, double exhaustVelocityMps,
                               List<DriveFuelCapability> reactorFuels) {
        this(moduleId, technologyId, propellantId, oxidizerId, fuelFraction, exhaustVelocityMps, reactorFuels, null);
    }

    public ShipDriveCapability {
        if (moduleId == null || moduleId.isBlank() || technologyId == null || technologyId.isBlank()
                || propellantId == null || propellantId.isBlank()
                || !Double.isFinite(fuelFraction) || fuelFraction <= 0 || fuelFraction > 1
                || !Double.isFinite(exhaustVelocityMps) || exhaustVelocityMps <= 0
                || oxidizerId != null && oxidizerId.isBlank()
                || oxidizerId == null && fuelFraction != 1.0) {
            throw new IllegalArgumentException("Invalid ship drive capability: " + moduleId);
        }
        reactorFuels = reactorFuels == null ? List.of() : List.copyOf(reactorFuels);
        if (reactorFuels.stream().map(DriveFuelCapability::materialId).distinct().count() != reactorFuels.size())
            throw new IllegalArgumentException("Duplicate drive fuel material: " + moduleId);
    }
}
