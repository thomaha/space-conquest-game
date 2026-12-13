package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.FactoryDefinition;
import com.spaceconquest.engine.industry.FacilityManufacturingCapacity;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;

import java.util.ArrayList;
import java.util.List;

/** Projects data-linked station factory modules into the shared industrial production model. */
public final class OrbitalFactoryFacilityProcessor {
    private static final String FACILITY_PREFIX = "orbital_factory_";

    public GameState synchronize(GameState state) {
        List<IndustrialFacility> facilities = new ArrayList<>();
        for (var facility : state.industrialFacilities())
            if (!facility.id().startsWith(FACILITY_PREFIX)) facilities.add(facility);
        for (OrbitalStation station : state.orbitalStations()) {
            for (StationModule module : station.modules()) {
                String applicationId = module.productionApplicationId();
                if (applicationId == null) continue;
                validateApplication(applicationId);
                String id = facilityId(module.id());
                boolean operating = station.isOperational() && module.isOnline();
                int workers = operating ? module.requiredWorkers() : 0;
                var facility = new IndustrialFacility(id, station.id(), applicationId,
                        station.ownerEntityId(), station.ownershipType(), recipeTier(state, station, applicationId),
                        workers, module.workforceProfessionId(), false, 0);
                var design = OrbitalFactoryModuleDesign.create(applicationId,
                        module.productionSophistication(), module.productionSize());
                var commissioned = design == null ? ScenarioFactoryAssets.commission(facility)
                        : ScenarioFactoryAssets.commission(facility, module.installedMaterialSourcesKg(),
                                design.shellConstructionMaterialsKg(), module.productionSophistication(),
                                module.productionSize());
                facilities.add(new IndustrialFacility(commissioned.id(), commissioned.planetId(),
                        commissioned.applicationId(), commissioned.ownerEntityId(), commissioned.ownershipType(),
                        commissioned.tier(), workers, commissioned.workerProfessionId(),
                        commissioned.isUndergoingExpansion(), commissioned.expansionProgress(),
                        commissioned.productionEquipment()));
            }
        }
        if (facilities.equals(state.industrialFacilities())) return state;
        return state.toBuilder().industrialFacilities(List.copyOf(facilities)).build();
    }

    public static String facilityId(String moduleId) { return FACILITY_PREFIX + moduleId; }

    private void validateApplication(String applicationId) {
        var recipe = IndustryRecipeCatalog.find(applicationId);
        if (recipe == null || FactoryDefinition.find(applicationId) == null
                || recipe.work() != null && recipe.work().populationInitiated())
            throw new IllegalStateException("Orbital factory module references an application that cannot be commissioned as industrial production: "
                    + applicationId);
    }

    private int recipeTier(GameState state, OrbitalStation station, String applicationId) {
        return Math.max(IndustryRecipeCatalog.find(applicationId).minTier(),
                FacilityManufacturingCapacity.minimumTier(state, station.ownerEntityId(), applicationId));
    }
}
