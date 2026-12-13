package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.OrbitalBody;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Queues an orbital station whose materials and work are consumed on daily ticks. */
public record BuildOrbitalStationCommand(
        String name, String systemId, String planetOrbitId, String ownerEntityId,
        String ownershipType, int totalSlots, String armorMaterialId,
        double armorThicknessCm, Double parkingAltitudeKm, String stationBlueprintId, String structuralMaterialId,
        String constructorShipId, ConstructionDeploymentProject.ConstructorDeliveryOrder constructorDeliveryOrder
) implements GameCommand {
    public BuildOrbitalStationCommand {
        constructorShipId = constructorShipId == null ? "" : constructorShipId.trim();
        constructorDeliveryOrder = constructorDeliveryOrder == null
                ? ConstructionDeploymentProject.ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY
                : constructorDeliveryOrder;
    }

    public BuildOrbitalStationCommand(String name, String systemId, String planetOrbitId, String ownerEntityId,
            String ownershipType, int totalSlots, String armorMaterialId, double armorThicknessCm,
            Double parkingAltitudeKm, String stationBlueprintId, String structuralMaterialId) {
        this(name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots, armorMaterialId,
                armorThicknessCm, parkingAltitudeKm, stationBlueprintId, structuralMaterialId, "",
                ConstructionDeploymentProject.ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY);
    }
    public static BuildOrbitalStationCommand forAutomatedProduction(GameState state, String name, String systemId,
            String planetOrbitId, String ownerEntityId, String ownershipType, int totalSlots,
            String armorMaterialId, double armorThicknessCm, Double parkingAltitudeKm, String blueprintId) {
        if (state == null || ownerEntityId == null) return null;
        var blueprint = com.spaceconquest.engine.ship.ShipyardTechnology.stationBlueprint(blueprintId);
        String application = com.spaceconquest.engine.ship.ShipyardTechnology.stationBlueprintApplication(blueprintId);
        if (application == null) return null;
        int level = state.developmentKnowledge().level(state, ownerEntityId, application);
        var material = com.spaceconquest.engine.ship.StationStructuralMaterial
                .chooseForProduction(blueprint, level, totalSlots);
        return material == null ? null : new BuildOrbitalStationCommand(name, systemId, planetOrbitId,
                ownerEntityId, ownershipType, totalSlots, armorMaterialId, armorThicknessCm,
                parkingAltitudeKm, blueprintId, material.id());
    }

    public BuildOrbitalStationCommand(String name, String systemId, String planetOrbitId, String ownerEntityId,
                                     String ownershipType, int totalSlots, String armorMaterialId,
                                     double armorThicknessCm, Double parkingAltitudeKm, String stationBlueprintId) {
        this(name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots, armorMaterialId,
                armorThicknessCm, parkingAltitudeKm, stationBlueprintId,
                com.spaceconquest.engine.ship.ShipyardTechnology.defaultStationStructuralMaterial(stationBlueprintId));
    }
    public BuildOrbitalStationCommand(String name, String systemId, String planetOrbitId, String ownerEntityId,
                                     String ownershipType, int totalSlots, String armorMaterialId,
                                     double armorThicknessCm, Double parkingAltitudeKm) {
        this(name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots,
                armorMaterialId, armorThicknessCm, parkingAltitudeKm, "standard_orbital_station",
                com.spaceconquest.engine.ship.ShipyardTechnology.defaultStationStructuralMaterial("standard_orbital_station"));
    }
    public BuildOrbitalStationCommand(String name, String systemId, String planetOrbitId, String ownerEntityId,
                                     String ownershipType, int totalSlots, String armorMaterialId, double armorThicknessCm) {
        this(name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots, armorMaterialId, armorThicknessCm, 500.0);
    }
    public BuildOrbitalStationCommand(String ownerEntityId, String systemId, String name) {
        this(name, systemId, "low_orbit", ownerEntityId,
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 40, "steel", 5.0);
    }

    @Override
    public boolean validate(GameState state) {
        if (state == null || systemId == null || ownerEntityId == null || totalSlots <= 0) return false;
        if (name == null || name.isBlank() || name.length() > 100) return false;
        if (!com.spaceconquest.engine.ArmorRating.hasPhysicalArmorProperties(armorMaterialId == null
                ? com.spaceconquest.engine.ArmorRating.defaultMaterialId() : armorMaterialId)
                || !Double.isFinite(armorThicknessCm) || armorThicknessCm < 0) return false;
        boolean siteAccess = com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy
                .canConstruct(state, ownerEntityId, systemId);
        boolean stateOwned = siteAccess && state.empires().stream().anyMatch(empire -> empire.id().equals(ownerEntityId)
                && empire.unlockedTechIds().contains("space_stations")
                && empire.unlockedTechIds().contains("rocketry")
                && empire.unlockedTechIds().contains("orbital_station_assembly"));
        boolean corporateOwned = state.corporations().stream().anyMatch(corporation ->
                ownerEntityId.equals(corporation.id()) && siteAccess
                        && com.spaceconquest.engine.economy.EconomicOwnership.corporationsAllowed(
                        com.spaceconquest.engine.economy.EconomicOwnership.empireFor(state, corporation.id()))
                        && state.empires().stream()
                        .anyMatch(empire -> empire.id().equals(corporation.empireId())
                                && empire.unlockedTechIds().contains("space_stations")
                                && empire.unlockedTechIds().contains("rocketry")
                                && empire.unlockedTechIds().contains("orbital_station_assembly")));
        boolean ownershipMatches = corporateOwned
                ? OrbitalStation.OWNERSHIP_PRIVATE_CORPORATE.equals(ownershipType)
                : ownershipType == null || OrbitalStation.OWNERSHIP_PUBLIC_STATE.equals(ownershipType)
                || OrbitalStation.OWNERSHIP_HIVE_GRID.equals(ownershipType);
        boolean constructorMatches = constructorShipId.isBlank()
                ? constructorDeliveryOrder == ConstructionDeploymentProject.ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY
                : constructorPresent(state);
        var blueprint = com.spaceconquest.engine.ship.ShipyardTechnology.stationBlueprint(stationBlueprintId);
        var structuralMaterial = com.spaceconquest.engine.ship.StationStructuralMaterial.material(structuralMaterialId);
        int blueprintLevel = com.spaceconquest.engine.ship.ShipyardTechnology.stationBlueprintApplication(stationBlueprintId) == null
                ? 0 : state.developmentKnowledge().level(state, ownerEntityId,
                com.spaceconquest.engine.ship.ShipyardTechnology.stationBlueprintApplication(stationBlueprintId));
        return (stateOwned || corporateOwned) && ownershipMatches && constructorMatches && blueprint != null
                && armorThicknessCm <= blueprint.maximumArmorThicknessCm(blueprintLevel)
                && structuralMaterial != null
                && totalSlots >= blueprint.occupiedSlots()
                && totalSlots <= com.spaceconquest.engine.ship.ShipyardTechnology.maximumStationFrameSlots(
                state, ownerEntityId, stationBlueprintId, structuralMaterialId)
                && resolvedOrbit(state) != null && validAltitude(state);
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var blueprint = com.spaceconquest.engine.ship.ShipyardTechnology.stationBlueprint(stationBlueprintId);
        String armor = armorMaterialId == null ? com.spaceconquest.engine.ArmorRating.defaultMaterialId() : armorMaterialId;
        String orbit = resolvedOrbit(state);
        String projectId = "station_" + UUID.randomUUID();
        ConstructionDeploymentProject project = new ConstructionDeploymentProject(projectId,
                constructorShipId, systemId, orbit,
                ConstructionDeploymentProject.TYPE_ORBITAL_STATION,
                0.0, blueprint.constructionWorkDays(totalSlots,
                armorThicknessCm > 0.0 ? armorThicknessCm : 5.0, armor), ownerEntityId,
                stationAndYardMaterials(state, armor, armorThicknessCm > 0.0 ? armorThicknessCm : 5.0, blueprint), Map.of(),
                name, ownershipType == null ? OrbitalStation.OWNERSHIP_PUBLIC_STATE : ownershipType,
                null, null, totalSlots, armor,
                armorThicknessCm > 0.0 ? armorThicknessCm : 5.0,
                0.0, false, parkingAltitudeKm, stationBlueprintId, Map.of(), structuralMaterialId)
                .withDeliveryOrder(constructorDeliveryOrder)
                .withOrbitalYardMethod(usesReusableYardAtSite(state, orbit)
                        ? ConstructionDeploymentProject.OrbitalYardMethod.REUSABLE
                        : ConstructionDeploymentProject.OrbitalYardMethod.ONE_SHOT);
        List<ConstructionDeploymentProject> projects = new ArrayList<>(state.constructionProjects());
        projects.add(project);
        return state.toBuilder().constructionProjects(projects).build();
    }

    private Map<String, Double> stationAndYardMaterials(GameState state, String armor, double thicknessCm,
                                                         com.spaceconquest.engine.macrostructure.OrbitalStationBlueprint blueprint) {
        var materials = new java.util.HashMap<String, Double>();
        materials.putAll(blueprint.frameAndArmorMaterialsKg(totalSlots, structuralMaterialId, armor, thicknessCm));
        boolean reusable = usesReusableYardAtSite(state, resolvedOrbit(state));
        var yard = com.spaceconquest.engine.ship.ShipyardTechnology.yard(
                com.spaceconquest.engine.ship.ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
        if (!reusable && yard != null)
            yard.materialsKg().forEach((material, kg) -> materials.merge(material, kg, Double::sum));
        return Map.copyOf(materials);
    }

    /** Returns the current data-backed bill preview without queuing or mutating game state. */
    public Map<String, Double> materialQuote(GameState state) {
        if (state == null) return Map.of();
        var blueprint = com.spaceconquest.engine.ship.ShipyardTechnology.stationBlueprint(stationBlueprintId);
        if (blueprint == null || totalSlots <= 0) return Map.of();
        return stationAndYardMaterials(state, armorMaterialId == null
                        ? com.spaceconquest.engine.ArmorRating.defaultMaterialId() : armorMaterialId,
                armorThicknessCm > 0 ? armorThicknessCm : 5.0, blueprint);
    }

    private boolean usesReusableYardAtSite(GameState state, String orbit) {
        return com.spaceconquest.engine.ship.ShipyardTechnology.reusableConstructionModulePresentAtSite(
                state, ownerEntityId, systemId, orbit);
    }

    private boolean constructorPresent(GameState state) {
        String orbit = resolvedOrbit(state);
        boolean inFleet = state.fleets().stream().filter(fleet -> ownerEntityId.equals(fleet.ownerEntityId())
                        && com.spaceconquest.engine.ship.FleetPositioning.atSpaceConstructionSite(state, fleet,
                        systemId, orbit))
                .flatMap(fleet -> fleet.ships().stream())
                .anyMatch(ship -> constructorShipId.equals(ship.id()) && ownerEntityId.equals(ship.ownerEntityId())
                        && ConstructionMaterials.isOrbitalTransport(state, ship));
        if (inFleet) return true;
        return state.independentShips().stream().filter(ship -> ownerEntityId.equals(ship.ownerEntityId())
                        && constructorShipId.equals(ship.id())
                        && com.spaceconquest.engine.ship.FleetPositioning.atSpaceConstructionSite(state,
                        ship.asFleetProxy(), systemId, orbit))
                .map(com.spaceconquest.engine.ship.IndependentShip::ship)
                .anyMatch(ship -> ConstructionMaterials.isOrbitalTransport(state, ship));
    }

    private String resolvedOrbit(GameState state) {
        var system = state.solarSystems().stream().filter(item -> systemId.equals(item.id()))
                .findFirst().orElse(null);
        if (system == null) return null;
        if (planetOrbitId == null || "low_orbit".equals(planetOrbitId))
            return system.planets().isEmpty() ? systemId : system.planets().getFirst().id();
        return systemId.equals(planetOrbitId)
                || ConstructionMaterials.systemForBody(state, planetOrbitId) != null
                && systemId.equals(ConstructionMaterials.systemForBody(state, planetOrbitId))
                ? planetOrbitId : null;
    }

    private boolean validAltitude(GameState state) {
        if (parkingAltitudeKm == null || !Double.isFinite(parkingAltitudeKm) || parkingAltitudeKm <= 0) return false;
        var system = state.solarSystems().stream().filter(item -> item.id().equals(systemId)).findFirst().orElse(null);
        if (system == null) return false;
        String bodyId = resolvedOrbit(state);
        var planet = OrbitalBody.find(state, systemId, bodyId);
        if (planet == null) return parkingAltitudeKm == 500;
        double sphereKm = planet.sphereKm(system);
        return Double.isFinite(sphereKm) && sphereKm > planet.diameter() / 2 + parkingAltitudeKm;
    }
}
