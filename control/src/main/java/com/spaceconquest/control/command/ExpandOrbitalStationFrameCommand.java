package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.ShipyardTechnology;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Queues a data-defined orbital station frame expansion for execution on simulation ticks. */
public record ExpandOrbitalStationFrameCommand(String stationId, int addedSlots, String blueprintId)
        implements GameCommand {
    public ExpandOrbitalStationFrameCommand(String stationId, int addedSlots) {
        this(stationId, addedSlots, "standard_orbital_station");
    }

    @Override
    public boolean validate(GameState state) {
        OrbitalStation station = station(state);
        var blueprint = ShipyardTechnology.stationBlueprint(blueprintId);
        return station != null && station.isOperational() && addedSlots > 0
                && addedSlots <= Integer.MAX_VALUE - station.totalSlots()
                && blueprint != null && hasConstructionResearch(state, station)
                && station.totalSlots() + addedSlots <= ShipyardTechnology.maximumStationFrameSlots(
                state, station.ownerEntityId(), blueprintId, station.structuralMaterialId())
                && com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveStationOrders(state, station)
                && state.constructionProjects().stream().noneMatch(project -> station.id().equals(project.targetStationId())
                && ConstructionDeploymentProject.TYPE_STATION_FRAME_EXPANSION.equalsIgnoreCase(
                project.targetStructureType()));
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        OrbitalStation station = station(state);
        var blueprint = ShipyardTechnology.stationBlueprint(blueprintId);
        int targetSlots = Math.addExact(station.totalSlots(), addedSlots);
        Map<String, Double> materials = expansionMaterials(state, station, blueprint);
        String armorMaterialId = station.armorMaterialId() == null || station.armorMaterialId().isBlank()
                ? "steel" : station.armorMaterialId();
        String structuralMaterialId = station.structuralMaterialId().isBlank()
                ? blueprint.defaultStructuralMaterialId() : station.structuralMaterialId();
        double work = blueprint.constructionWorkDays() * addedSlots / blueprint.occupiedSlots()
                + blueprint.armorMassKg(addedSlots, station.armorThicknessCm(), armorMaterialId)
                * blueprint.armorWorkDaysPerKg();
        ConstructionDeploymentProject project = new ConstructionDeploymentProject(
                "station-frame-" + UUID.randomUUID(), "", station.systemId(), station.planetOrbitId(),
                ConstructionDeploymentProject.TYPE_STATION_FRAME_EXPANSION, 0.0, work,
                station.ownerEntityId(), materials, Map.of(), station.name(), station.ownershipType(),
                station.id(), null, targetSlots, armorMaterialId, station.armorThicknessCm(),
                0.0, false, station.parkingAltitudeKm(), blueprintId, Map.of(), structuralMaterialId)
                .withOrbitalYardMethod(ShipyardTechnology.reusableConstructionModulePresentAtSite(state,
                        station.ownerEntityId(), station.systemId(), station.id())
                        ? ConstructionDeploymentProject.OrbitalYardMethod.REUSABLE
                        : ConstructionDeploymentProject.OrbitalYardMethod.ONE_SHOT);
        List<ConstructionDeploymentProject> projects = new ArrayList<>(state.constructionProjects());
        projects.add(project);
        return state.withConstructionProjects(projects);
    }

    private Map<String, Double> expansionMaterials(GameState state, OrbitalStation station,
            com.spaceconquest.engine.macrostructure.OrbitalStationBlueprint blueprint) {
        String structuralMaterial = station.structuralMaterialId().isBlank()
                ? blueprint.defaultStructuralMaterialId() : station.structuralMaterialId();
        String armorMaterialId = station.armorMaterialId() == null || station.armorMaterialId().isBlank()
                ? "steel" : station.armorMaterialId();
        Map<String, Double> materials = new HashMap<>(blueprint.frameAndArmorMaterialsKg(addedSlots,
                structuralMaterial, armorMaterialId, station.armorThicknessCm()));
        var assemblyYard = ShipyardTechnology.yard(ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
        boolean reusable = ShipyardTechnology.reusableConstructionModulePresentAtSite(state,
                station.ownerEntityId(), station.systemId(), station.id());
        if (!reusable && assemblyYard != null) assemblyYard.materialsKg()
                .forEach((material, kg) -> materials.merge(material, kg, Double::sum));
        return Map.copyOf(materials);
    }

    /** Returns the current data-backed expansion bill without changing game state. */
    public Map<String, Double> materialQuote(GameState state) {
        OrbitalStation station = station(state);
        var blueprint = ShipyardTechnology.stationBlueprint(blueprintId);
        return station == null || blueprint == null || addedSlots <= 0 ? Map.of()
                : expansionMaterials(state, station, blueprint);
    }

    private boolean hasConstructionResearch(GameState state, OrbitalStation station) {
        String application = ShipyardTechnology.stationBlueprintApplication(blueprintId);
        var empire = com.spaceconquest.engine.economy.EconomicOwnership.empireFor(state, station.ownerEntityId());
        boolean corporate = state.corporations().stream().anyMatch(corporation ->
                corporation.id().equals(station.ownerEntityId()));
        return empire != null
                && (!corporate || com.spaceconquest.engine.economy.EconomicOwnership.corporationsAllowed(empire))
                && com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.canConstruct(
                state, station.ownerEntityId(), station.systemId())
                && empire.unlockedTechIds().contains("space_stations")
                && (application == null || empire.unlockedTechIds().contains(application));
    }

    private OrbitalStation station(GameState state) {
        if (state == null || stationId == null || stationId.isBlank()) return null;
        return state.orbitalStations().stream().filter(item -> stationId.equals(item.id())).findFirst().orElse(null);
    }
}
