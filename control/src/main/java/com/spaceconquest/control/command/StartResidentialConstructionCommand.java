package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.ResidentialBuildingCatalog;
import com.spaceconquest.engine.economy.ResidentialHousing;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.technology.ApplicationProduction;

import java.util.ArrayList;
import java.util.UUID;

/** Starts a surface housing project, purchasing available inputs only from the selected body's market. */
public record StartResidentialConstructionCommand(String empireId, String bodyId, String applicationId,
                                                  String materialOptionId)
        implements GameCommand {
    public StartResidentialConstructionCommand(String empireId, String bodyId, String applicationId) {
        this(empireId, bodyId, applicationId, null);
    }

    @Override
    public boolean validate(GameState state) {
        if (state == null || empireId == null || bodyId == null || applicationId == null) return false;
        var empire = state.empires().stream().filter(candidate -> candidate.id().equals(empireId)).findFirst().orElse(null);
        var capability = ResidentialBuildingCatalog.find(applicationId);
        var materialOption = capability == null ? null : capability.materialOption(materialOptionId);
        String systemId = ConstructionMaterials.systemForBody(state, bodyId);
        if (empire == null || capability == null || materialOption == null || systemId == null
                || !empire.controlledSystemIds().contains(systemId)
                || !ApplicationProduction.isAvailable(empire, applicationId)
                || !capability.permitsGravity(gravity(state, bodyId))) return false;
        return state.commercialHubs().stream().anyMatch(hub -> bodyId.equals(hub.entityId()))
                && state.planetaryBalanceSheets().stream().anyMatch(sheet -> bodyId.equals(sheet.planetId())
                && empireId.equals(sheet.empireId()));
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var capability = ResidentialBuildingCatalog.find(applicationId);
        var materialOption = capability.materialOption(materialOptionId);
        var purchase = ConstructionMaterials.buyUpTo(state, bodyId, empireId, materialOption.materialsKg());
        var reservedLots = new ArrayList<OreLot>();
        purchase.acquiredSourcesKg().forEach((material, kg) -> {
            if (kg > 0) reservedLots.add(new OreLot(material, "residential-construction:" + material,
                    kg, OreAssay.standard(material)));
        });
        var project = new ResidentialHousing.ConstructionProject("housing_" + UUID.randomUUID(), applicationId,
                capability.capacityResidents(), capability.requiredWorkHours(), 0,
                new OreInventory(reservedLots), 0, materialOption.id());
        var sheets = new ArrayList<>(purchase.state().planetaryBalanceSheets());
        for (int index = 0; index < sheets.size(); index++) {
            var sheet = sheets.get(index);
            if (bodyId.equals(sheet.planetId()) && empireId.equals(sheet.empireId()))
                sheets.set(index, sheet.withResidentialHousing(sheet.residentialHousing().withProject(project)));
        }
        return purchase.state().withPlanetaryBalanceSheets(sheets);
    }

    private static double gravity(GameState state, String bodyId) {
        for (var system : state.solarSystems()) for (var planet : system.planets()) {
            if (bodyId.equals(planet.id())) return planet.gravity();
            for (var moon : planet.moons()) if (bodyId.equals(moon.id())) return moon.gravity();
        }
        return Double.NaN;
    }
}
