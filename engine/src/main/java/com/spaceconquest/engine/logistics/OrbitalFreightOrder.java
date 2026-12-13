package com.spaceconquest.engine.logistics;

import java.util.Map;
import com.spaceconquest.engine.PhysicalUnitRounding;

/** Persistent shuttle instruction for construction delivery or threshold-based station resupply. */
public record OrbitalFreightOrder(String ownerId, String shipId, String destinationStationId,
        String sourceHubId, boolean sourceSurfaceLaunch, Mission mission, String projectId, double triggerDays, double targetDays,
        Phase phase, Map<String, Double> cargoManifestKg, String status) {
    public enum Mission { CONSTRUCTION, STATION_RESUPPLY }
    public enum Phase { MONITORING, TO_SOURCE, LOADING, TO_DESTINATION, RETURNING }

    public OrbitalFreightOrder {
        if (blank(ownerId) || blank(shipId) || blank(destinationStationId) || blank(sourceHubId) || mission == null)
            throw new IllegalArgumentException("Orbital freight order requires owner, ship, station, source and mission");
        if (mission == Mission.CONSTRUCTION && blank(projectId))
            throw new IllegalArgumentException("Construction freight requires a project");
        if (mission == Mission.STATION_RESUPPLY && (projectId != null
                || !Double.isFinite(triggerDays) || triggerDays <= 0
                || !Double.isFinite(targetDays) || targetDays <= triggerDays))
            throw new IllegalArgumentException("Station resupply requires valid trigger and target days");
        if (phase == null) phase = Phase.TO_SOURCE;
        cargoManifestKg = PhysicalUnitRounding.kilograms(cargoManifestKg);
        if (cargoManifestKg.entrySet().stream().anyMatch(entry -> blank(entry.getKey())
                || entry.getValue() == null || !Double.isFinite(entry.getValue()) || entry.getValue() <= 0))
            throw new IllegalArgumentException("Invalid orbital freight manifest");
        if (status == null) status = "";
    }

    public static OrbitalFreightOrder construction(String owner, String ship, String station,
            String hub, boolean surfaceLaunch, String project, Phase phase) {
        return new OrbitalFreightOrder(owner, ship, station, hub, surfaceLaunch, Mission.CONSTRUCTION,
                project, 0, 0, phase, Map.of(), "");
    }

    public static OrbitalFreightOrder resupply(String owner, String ship, String station,
            String hub, boolean surfaceLaunch, double triggerDays, double targetDays, Phase phase) {
        return new OrbitalFreightOrder(owner, ship, station, hub, surfaceLaunch, Mission.STATION_RESUPPLY,
                null, triggerDays, targetDays, phase, Map.of(), "");
    }

    public OrbitalFreightOrder withPhase(Phase next, String message) {
        return new OrbitalFreightOrder(ownerId, shipId, destinationStationId, sourceHubId, sourceSurfaceLaunch,
                mission, projectId, triggerDays, targetDays, next, cargoManifestKg, message);
    }

    public OrbitalFreightOrder loaded(Map<String, Double> manifest) {
        return new OrbitalFreightOrder(ownerId, shipId, destinationStationId, sourceHubId, sourceSurfaceLaunch,
                mission, projectId, triggerDays, targetDays, Phase.TO_DESTINATION, manifest,
                "Mixed freight loaded; shuttle is travelling to the destination.");
    }

    public OrbitalFreightOrder withManifest(Map<String, Double> manifest, String message) {
        return new OrbitalFreightOrder(ownerId, shipId, destinationStationId, sourceHubId, sourceSurfaceLaunch,
                mission, projectId, triggerDays, targetDays, Phase.LOADING, manifest, message);
    }

    public OrbitalFreightOrder returned() {
        return new OrbitalFreightOrder(ownerId, shipId, destinationStationId, sourceHubId, sourceSurfaceLaunch,
                mission, projectId, triggerDays, targetDays, Phase.MONITORING, Map.of(),
                "Returned to the source; monitoring for the next delivery need.");
    }

    private static boolean blank(String value) { return value == null || value.isBlank(); }
}
