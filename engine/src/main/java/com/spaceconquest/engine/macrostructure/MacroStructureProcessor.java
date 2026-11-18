package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SolarRadiation;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.industry.ConstructionProgress;
import com.spaceconquest.engine.market.MarketPurchaseQueue;
import com.spaceconquest.engine.ship.ShipyardTechnology;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Simulates micro-simulation cycles for orbital habitats, defense stations,
 * space elevators and macro-structure construction deployment projects.
 */
public class MacroStructureProcessor {

    public record StationTurnResult(
            OrbitalStation updatedStation,
            double collectedTariffCredits,
            double generatedResearchPoints,
            Map<String, Double> producedMaterialsKg
    ) {}

    public record ConstructionTurnResult(
            List<ConstructionDeploymentProject> remainingProjects,
            List<OrbitalStation> newlyCompletedStations,
            List<SpaceElevator> newlyCompletedElevators
    ) {}

    private record ModulePowerStateResult(List<StationModule> updatedModules, double activeGenKw, double activeDemandKw) {}
    private record YardSetup(GameState state, Map<String, Double> consumedKg, Map<String, Double> sourcesKg, boolean ready) {}
    private record ConstructorDisposition(GameState state, ConstructionDeploymentProject project, boolean complete) {}
    private record OreTransfer(com.spaceconquest.engine.industry.OreInventory delivered,
                               com.spaceconquest.engine.industry.OreInventory remaining) {}

    /**
     * Executes turn update calculations for an orbital space station.
     */
    public StationTurnResult processOrbitalStation(OrbitalStation station, double stateTariffRate) {
        return processOrbitalStation(station, stateTariffRate, List.of());
    }

    public StationTurnResult processOrbitalStation(OrbitalStation station, double stateTariffRate, List<SolarSystem> systems) {
        return processOrbitalStation(station, stateTariffRate, systems, 0.0);
    }

    public StationTurnResult processOrbitalStation(OrbitalStation station, double stateTariffRate,
                                                    List<SolarSystem> systems, double storedBatteryKwh) {
        return processOrbitalStation(station, stateTariffRate, systems, storedBatteryKwh, 0.0);
    }

    public StationTurnResult processOrbitalStation(OrbitalStation station, double stateTariffRate,
                                                    List<SolarSystem> systems, double storedBatteryKwh,
                                                    double externalBatteryCapacityKwh) {
        return processOrbitalStation(station, stateTariffRate, systems, storedBatteryKwh,
                externalBatteryCapacityKwh, true);
    }

    public StationTurnResult processOrbitalStation(OrbitalStation station, double stateTariffRate,
                                                    List<SolarSystem> systems, double storedBatteryKwh,
                                                    double externalBatteryCapacityKwh, boolean allowModuleResume) {
        return processOrbitalStation(station, stateTariffRate, systems, storedBatteryKwh,
                externalBatteryCapacityKwh, allowModuleResume, false);
    }

    public StationTurnResult processOrbitalStation(OrbitalStation station, double stateTariffRate,
                                                    List<SolarSystem> systems, double storedBatteryKwh,
                                                    double externalBatteryCapacityKwh, boolean allowModuleResume,
                                                    boolean preserveCombatModules) {
        if (station == null) {
            return new StationTurnResult(null, 0.0, 0.0, Map.of());
        }

        List<StationModule> modules = new ArrayList<>(station.modules());
        boolean hasControlOnline = modules.stream()
                .anyMatch(m -> StationModule.TYPE_CONTROL.equalsIgnoreCase(m.type()) && m.isOnline());
        double solarFactor = SolarRadiation.stationFactor(systems, station);
        StationGenerationResult generation = null;

        if (!hasControlOnline) {
            generation = stationGeneration(station, modules, solarFactor);
            double controlDemand = modules.stream()
                    .filter(module -> StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type()))
                    .mapToDouble(StationModule::powerDrawKw).sum();
            double batteryKw = modules.stream().filter(StationModule::isOnline)
                    .mapToDouble(StationModule::powerStorageDischargeKw).sum();
            double availableKw = generation.generationKw() + Math.min(batteryKw, storedBatteryKwh / 24);
            if (availableKw + 1e-9 >= controlDemand) {
                modules.replaceAll(module -> StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type())
                        ? withOnline(module, true) : module);
                station = copyStationPower(station, modules, generation.generationKw(), controlDemand,
                        generation.station().storedFuelKg(), true);
                hasControlOnline = true;
            } else {
            OrbitalStation unpowered = new OrbitalStation(
                    station.id(), station.name(), station.systemId(), station.planetOrbitId(),
                    station.ownerEntityId(), station.ownershipType(), station.totalSlots(),
                    modules, station.storedCargoKg(),
                    0.0, 0.0,
                    0.0, station.maxShieldHealth(),
                    station.currentHullHealth(), station.maxHullHealth(),
                station.armorMaterialId(), station.armorThicknessCm(),
                false, station.populations(), station.parkingAltitudeKm(), station.orbitalPhaseRadians(), station.storedOreInventory(), station.storedFuelKg(), station.fuelPreservation(), station.structuralMaterialId(), station.constructionMaterialSourcesKg(), station.cabinAtmosphereByProfile()
            );
            return new StationTurnResult(unpowered, 0.0, 0.0, Map.of());
            }
        }

        if (generation == null) generation = stationGeneration(station, modules, solarFactor);
        double totalGenKw = generation.generationKw();
        double totalDemandKw = modules.stream().filter(StationModule::isOnline).mapToDouble(StationModule::powerDrawKw).sum();
        double batteryCapacity = Math.max(externalBatteryCapacityKwh, modules.stream()
                .filter(StationModule::isOnline).mapToDouble(StationModule::powerStorageCapacityKwh).sum());
        double storedEnergy = Math.min(batteryCapacity, Math.max(0.0, storedBatteryKwh));
        double batteryDischargeRateKw = modules.stream().filter(StationModule::isOnline)
                .mapToDouble(StationModule::powerStorageDischargeKw).sum();
        double batterySupportKw = Math.min(batteryDischargeRateKw,
                storedEnergy / com.spaceconquest.engine.industry.PowerProcessor.HOURS_PER_DAY);
        boolean isPowerDeficit = totalGenKw + batterySupportKw < totalDemandKw;

        ModulePowerStateResult powerState = resolveModulePowerStates(modules, isPowerDeficit, totalGenKw,
                totalGenKw + batterySupportKw, allowModuleResume, preserveCombatModules);
        List<StationModule> updatedModules = powerState.updatedModules();

        double collectedTariffs = calculateCommerceTariffs(updatedModules, stateTariffRate);
        double researchPoints = calculateResearchPoints(updatedModules);
        double currentShield = calculateShieldHealth(station, updatedModules);

        OrbitalStation updatedStation = new OrbitalStation(
                station.id(), station.name(), station.systemId(), station.planetOrbitId(),
                station.ownerEntityId(), station.ownershipType(), station.totalSlots(),
                updatedModules, station.storedCargoKg(),
                powerState.activeGenKw(), powerState.activeDemandKw(),
                currentShield, station.maxShieldHealth(),
                station.currentHullHealth(), station.maxHullHealth(),
                station.armorMaterialId(), station.armorThicknessCm(),
                true, station.populations(), station.parkingAltitudeKm(), station.orbitalPhaseRadians(), station.storedOreInventory(), generation.station().storedFuelKg(), station.fuelPreservation(), station.structuralMaterialId(), station.constructionMaterialSourcesKg(), station.cabinAtmosphereByProfile()
        );

        return new StationTurnResult(updatedStation, collectedTariffs, researchPoints, Map.of());
    }

    private ModulePowerStateResult resolveModulePowerStates(List<StationModule> modules, boolean isPowerDeficit,
                                                              double actualGenerationKw, double availablePowerKw,
                                                              boolean allowModuleResume,
                                                              boolean preserveCombatModules) {
        List<StationModule> updatedModules = new ArrayList<>();
        double activeGenKw = actualGenerationKw;
        double activeDemandKw = 0.0;

        for (StationModule mod : modules) {
            boolean stayOnline = mod.isOnline();
            boolean preservedCombatLoad = preserveCombatModules && mod.isOnline()
                    && (mod.combatModule() != null
                    || com.spaceconquest.engine.ship.SensorModuleCatalog.module(mod.type()) != null);
            if (isPowerDeficit && isNonEssentialModule(mod) && !preservedCombatLoad) {
                stayOnline = false;
            } else if (allowModuleResume && !isPowerDeficit && !stayOnline && isNonEssentialModule(mod)
                    && activeDemandKw + mod.powerDrawKw() <= availablePowerKw) {
                stayOnline = true;
            }

            StationModule updatedMod = new StationModule(
                    mod.id(), mod.name(), mod.type(), mod.slotSize(),
                    mod.dryMassKg(), mod.powerDrawKw(), mod.powerOutputKw(), mod.powerStorageCapacityKwh(),
                    mod.materialInputs(), mod.workforceProfessionId(),
                    mod.requiredWorkers(), stayOnline, mod.paidWorkers(),
                    mod.dailyWageCostsCredits(), mod.cargoCapacityKg(), mod.fuelStorageCapacityKg(),
                    mod.habitationSupportCapacity(), mod.foodProductionCapacityKgPerDay(),
                    mod.cultivationFacilityCapacitySlots(), mod.resourceRecovery(), mod.combatModule(), mod.combatDamage(),
                    mod.powerFuelMaterialId(), mod.powerFuelKgPerDay(), mod.productionApplicationId(),
                    mod.powerStorageChargeKw(), mod.powerStorageDischargeKw(),
                    mod.powerOutputMaterialGradeFamilyId(), mod.powerOutputKwByMaterialGrade(),
                    mod.installedMaterialGradeMassKg(), mod.installedMaterialSourcesKg(), mod.constructionApplicationIds(),
                    mod.productionSophistication(), mod.productionSize(), mod.habitationAtmosphereProfileId()
            );
            updatedModules.add(updatedMod);

            if (stayOnline) {
                activeDemandKw += mod.powerDrawKw();
            }
        }
        return new ModulePowerStateResult(updatedModules, activeGenKw, activeDemandKw);
    }

    private boolean isNonEssentialModule(StationModule module) {
        if (module.productionApplicationId() != null) return true;
        String type = module.type();
        return StationModule.TYPE_METALLURGY_FOUNDRY.equalsIgnoreCase(type)
                || StationModule.TYPE_CONSUMER_GOODS_FACTORY.equalsIgnoreCase(type)
                || ShipyardTechnology.shedModuleDuringBrownout(module)
                || com.spaceconquest.engine.ship.SensorModuleCatalog.module(type) != null
                || StationModule.TYPE_COMMERCE.equalsIgnoreCase(type)
                || StationModule.TYPE_SHIPYARD_GRID.equalsIgnoreCase(type)
                || StationModule.TYPE_CAPITAL_SLIPWAY.equalsIgnoreCase(type);
    }

    private double calculateCommerceTariffs(List<StationModule> modules, double stateTariffRate) {
        boolean hasCommerce = modules.stream().anyMatch(m -> StationModule.TYPE_COMMERCE.equalsIgnoreCase(m.type()) && m.isOnline());
        boolean hasCivilianHangar = modules.stream().anyMatch(m -> StationModule.TYPE_CIVILIAN_HANGAR.equalsIgnoreCase(m.type()) && m.isOnline());
        if (hasCommerce && hasCivilianHangar) {
            double grossTransactionVolume = 5000.0;
            return grossTransactionVolume * Math.max(0.01, stateTariffRate);
        }
        return 0.0;
    }

    private double calculateResearchPoints(List<StationModule> modules) {
        double researchPoints = 0.0;
        for (StationModule mod : modules) {
            if (mod.isOnline()) {
                if (StationModule.TYPE_THEORETICAL_PHYSICS_LAB.equalsIgnoreCase(mod.type())
                        || StationModule.TYPE_MATERIAL_SCIENCE_LAB.equalsIgnoreCase(mod.type())
                        || StationModule.TYPE_XENOBIOLOGY_LAB.equalsIgnoreCase(mod.type())) {
                    researchPoints += 15.0;
                }
            }
        }
        return researchPoints;
    }

    private double calculateShieldHealth(OrbitalStation station, List<StationModule> modules) {
        double shieldGen = modules.stream()
                .anyMatch(m -> StationModule.TYPE_SHIELD_GENERATOR.equalsIgnoreCase(m.type()) && m.isOnline()) ? 100.0 : 0.0;
        return Math.min(station.maxShieldHealth(), station.currentShieldHealth() + shieldGen);
    }

    /**
     * Calculates surface-to-orbit material launch costs utilizing a Space Elevator.
     */
    public double calculateDiscountedLaunchCost(SpaceElevator elevator, double standardGravityCost) {
        if (elevator == null || !elevator.isOperational()) {
            return standardGravityCost;
        }
        return standardGravityCost * (1.0 - elevator.surfaceToOrbitCostDiscount());
    }

    /**
     * Advances construction deployment projects for orbital stations and space elevators.
     */
    public ConstructionTurnResult advanceConstructionProjects(
            List<ConstructionDeploymentProject> projects,
            String ownerEntityId
    ) {
        List<ConstructionDeploymentProject> owned = projects == null ? List.of()
                : projects.stream().map(project -> new ConstructionDeploymentProject(
                project.projectId(), project.constructionShipId(), project.targetSystemId(),
                project.targetCelestialId(), project.targetStructureType(),
                project.accumulatedProgressTurns(), project.requiredProgressTurns(),
                project.ownerEntityId() == null ? ownerEntityId : project.ownerEntityId(),
                project.requiredMaterialsKg(), project.consumedMaterialsKg(),
                project.structureName(), project.ownershipType(), project.targetStationId(),
                project.plannedModule(), project.totalSlots(),
                project.armorMaterialId(),
                project.armorThicknessCm(), project.throughputCapacityKgPerTurn(),
                project.isCompleted(), project.parkingAltitudeKm(), project.stationBlueprintId(),
                project.consumedMaterialSourcesKg(), project.structuralMaterialId(),
                project.constructorDeliveryOrder(), project.stagedMaterialsKg(),
                project.recyclableMaterialsKg(), project.recoveredOreInventory(), project.orbitalYardMethod())).toList();
        GameState updated = advanceConstructionProjects(GameState.builder()
                .constructionProjects(owned).build());
        return new ConstructionTurnResult(updated.constructionProjects(),
                updated.orbitalStations(), updated.spaceElevators());
    }

    public static double moduleOutputKw(StationModule module, double solarFactor) {
        return StationModule.TYPE_SOLAR_ARRAY.equalsIgnoreCase(module.type())
                ? SolarRadiation.outputKw(module.effectivePowerOutputKw(), solarFactor) : module.effectivePowerOutputKw();
    }

    private StationGenerationResult stationGeneration(OrbitalStation station, List<StationModule> modules,
                                                       double solarFactor) {
        var consumedFuel = new HashMap<String, Double>();
        double generationKw = 0.0;
        for (StationModule module : modules) {
            if (!module.isOnline()) continue;
            double output = moduleOutputKw(module, solarFactor);
            String fuelId = module.powerFuelMaterialId();
            double staffing = fuelId == null || module.requiredWorkers() <= 0 ? 1.0 : Math.clamp(
                    (double) module.paidWorkers() / module.requiredWorkers(), 0.0, 1.0);
            output *= staffing;
            if (fuelId != null && module.powerFuelKgPerDay() > 0) {
                double requiredFuel = module.powerFuelKgPerDay() * staffing;
                double available = Math.max(0.0, station.storedFuelKg().getOrDefault(fuelId, 0.0)
                        - consumedFuel.getOrDefault(fuelId, 0.0));
                double fuelFraction = requiredFuel <= 0 ? 0.0 : Math.clamp(available / requiredFuel, 0.0, 1.0);
                double burned = requiredFuel * fuelFraction;
                consumedFuel.merge(fuelId, burned, Double::sum);
                output *= fuelFraction;
            }
            generationKw += output;
        }
        OrbitalStation fuelAdjusted = consumedFuel.isEmpty() ? station : station.removeFuel(consumedFuel);
        return new StationGenerationResult(generationKw, fuelAdjusted);
    }

    private record StationGenerationResult(double generationKw, OrbitalStation station) {}

    private StationModule withOnline(StationModule module, boolean online) {
        return new StationModule(module.id(), module.name(), module.type(), module.slotSize(), module.dryMassKg(),
                module.powerDrawKw(), module.powerOutputKw(), module.powerStorageCapacityKwh(), module.materialInputs(),
                module.workforceProfessionId(), module.requiredWorkers(), online, module.paidWorkers(),
                module.dailyWageCostsCredits(), module.cargoCapacityKg(), module.fuelStorageCapacityKg(),
                module.habitationSupportCapacity(), module.foodProductionCapacityKgPerDay(),
                module.cultivationFacilityCapacitySlots(), module.resourceRecovery(), module.combatModule(),
                module.combatDamage(), module.powerFuelMaterialId(), module.powerFuelKgPerDay(),
                module.productionApplicationId(), module.powerStorageChargeKw(), module.powerStorageDischargeKw(),
                module.powerOutputMaterialGradeFamilyId(), module.powerOutputKwByMaterialGrade(),
                module.installedMaterialGradeMassKg(), module.installedMaterialSourcesKg(), module.constructionApplicationIds(),
                module.productionSophistication(), module.productionSize(), module.habitationAtmosphereProfileId());
    }

    private OrbitalStation copyStationPower(OrbitalStation station, List<StationModule> modules,
                                            double generationKw, double demandKw,
                                            Map<String, Double> fuel, boolean operational) {
        return new OrbitalStation(station.id(), station.name(), station.systemId(), station.planetOrbitId(),
                station.ownerEntityId(), station.ownershipType(), station.totalSlots(), modules,
                station.storedCargoKg(), generationKw, demandKw, station.currentShieldHealth(), station.maxShieldHealth(),
                station.currentHullHealth(), station.maxHullHealth(), station.armorMaterialId(), station.armorThicknessCm(),
                operational, station.populations(), station.parkingAltitudeKm(), station.orbitalPhaseRadians(),
                station.storedOreInventory(), fuel, station.fuelPreservation(), station.structuralMaterialId(), station.constructionMaterialSourcesKg(), station.cabinAtmosphereByProfile());
    }

    public GameState advanceConstructionProjects(GameState state) {
        return advanceConstructionProjects(state, null);
    }

    public GameState advanceConstructionProjects(GameState state, MarketPurchaseQueue sharedPurchases) {
        GameState current = state;
        List<ConstructionDeploymentProject> remaining = new ArrayList<>();
        List<OrbitalStation> stations = new ArrayList<>(state.orbitalStations());
        List<SpaceElevator> elevators = new ArrayList<>(state.spaceElevators());
        List<com.spaceconquest.engine.AsteroidMiningBase> miningBases = new ArrayList<>(state.asteroidMiningBases());
        for (ConstructionDeploymentProject project : state.constructionProjects()) {
            if (project.isCompleted()) {
                ConstructorDisposition disposition = storeCompletedConstructorMaterials(
                        current, project, stations, miningBases);
                current = disposition.state();
                if (!disposition.complete()) remaining.add(disposition.project());
                continue;
            }
            if (requiresConstructorDisposition(project) && !constructionShipPresentAtProjectSite(current, project)) {
                remaining.add(project);
                continue;
            }
            Map<String, Double> priorConsumed = project.consumedMaterialsKg();
            Map<String, Double> priorSources = project.consumedMaterialSourcesKg();
            if (requiresSpaceConstructionSupport(project)) {
                YardSetup yard = yardMethod(project) == ConstructionDeploymentProject.OrbitalYardMethod.ONE_SHOT
                        ? prepareOneShotOrbitalConstructionYard(current, project, sharedPurchases)
                        : reusableSpaceYardSetup(current, project);
                current = yard.state();
                priorConsumed = yard.consumedKg();
                priorSources = yard.sourcesKg();
                if (!yard.ready()) {
                    remaining.add(withConsumedMaterials(project, priorConsumed, priorSources));
                    continue;
                }
            }
            boolean ground = ConstructionDeploymentProject.TYPE_SPACE_ELEVATOR.equalsIgnoreCase(
                    project.targetStructureType());
            ConstructionProgress.Step step = ground
                    ? ConstructionProgress.advance(current, project.targetCelestialId(),
                    project.ownerEntityId(), project.requiredMaterialsKg(),
                    priorConsumed, project.accumulatedProgressTurns(),
                    project.requiredProgressTurns(), com.spaceconquest.engine.logistics.InfrastructureService
                            .find(ConstructionDeploymentProject.TYPE_SPACE_ELEVATOR).capability().infrastructure().constructionWorkPerDay(),
                    sharedPurchases)
                    : ConstructionProgress.advanceOrbital(current, project.targetSystemId(),
                    project.targetStationId() == null ? project.targetCelestialId()
                            : project.targetStationId(), project.ownerEntityId(),
                    project.requiredMaterialsKg(), priorConsumed, priorSources,
                    project.accumulatedProgressTurns(), project.requiredProgressTurns(),
                    orbitalConstructionWorkRate(current, project, priorConsumed), sharedPurchases);
            current = step.state();
            if (step.complete() && projectTargetAvailable(project, stations)) {
                ConstructionDeploymentProject completedProject = project.withConstructionProgress(
                        step.workHours(), step.consumedKg(), step.consumedSourcesKg(),
                        project.stagedMaterialsKg(), project.recyclableMaterialsKg());
                completedProject = recoverOneShotYardMaterials(completedProject);
                if (ConstructionDeploymentProject.TYPE_ORBITAL_STATION.equalsIgnoreCase(
                        project.targetStructureType())) {
                    if (findProjectStation(stations, project) == null)
                        stations.add(createCompletedStation(completedProject, project.ownerEntityId()));
                } else if (ConstructionDeploymentProject.TYPE_STATION_FRAME_EXPANSION.equalsIgnoreCase(
                        project.targetStructureType())) {
                    expandStationFrame(completedProject, stations);
                } else if (ConstructionDeploymentProject.TYPE_SPACE_ELEVATOR.equalsIgnoreCase(
                        project.targetStructureType())) {
                    elevators.add(new SpaceElevator("elevator_" + project.targetCelestialId(),
                            project.targetCelestialId(), project.ownerEntityId(),
                            project.throughputCapacityKgPerTurn(),
                            com.spaceconquest.engine.logistics.InfrastructureService.find(ConstructionDeploymentProject.TYPE_SPACE_ELEVATOR)
                                    .capability().liftDiscount(), 100.0, true));
                } else if (ConstructionDeploymentProject.TYPE_ASTEROID_MINING_BASE.equalsIgnoreCase(
                        project.targetStructureType())) {
                    var capability = com.spaceconquest.engine.technology.AsteroidMiningBaseCatalog.capability();
                    if (capability != null && miningBases.stream().noneMatch(base -> base.beltId().equals(project.targetCelestialId()))) {
                        miningBases.add(new com.spaceconquest.engine.AsteroidMiningBase(
                                "mining-base-" + project.projectId(), project.structureName(),
                                project.targetCelestialId(), project.targetSystemId(), project.ownerEntityId(),
                                capability.storageCapacityKg(), com.spaceconquest.engine.industry.OreInventory.empty()));
                    }
                } else if (ConstructionDeploymentProject.TYPE_STATION_MODULE.equalsIgnoreCase(
                        project.targetStructureType())) {
                    for (int index = 0; index < stations.size(); index++) {
                        OrbitalStation station = stations.get(index);
                        if (!station.id().equals(project.targetStationId())) continue;
                        StationModule installedModule = project.plannedModule()
                                .withInstalledMaterialSources(step.consumedSourcesKg());
                        List<StationModule> modules = new ArrayList<>(station.modules());
                        modules.add(installedModule);
                        OrbitalStation installedStation = new OrbitalStation(station.id(), station.name(),
                                station.systemId(), station.planetOrbitId(), station.ownerEntityId(),
                                station.ownershipType(), station.totalSlots(), modules,
                                station.storedCargoKg(), station.currentPowerGenerationKw()
                                + moduleOutputKw(installedModule, SolarRadiation.stationFactor(current.solarSystems(), station)),
                                station.currentPowerDemandKw() + installedModule.powerDrawKw(),
                                station.currentShieldHealth(), station.maxShieldHealth(),
                                station.currentHullHealth(), station.maxHullHealth(),
                                station.armorMaterialId(), station.armorThicknessCm(),
                                station.isOperational(), station.populations(), station.parkingAltitudeKm(), station.orbitalPhaseRadians(), station.storedOreInventory(), station.storedFuelKg(), station.fuelPreservation(), station.structuralMaterialId(), station.constructionMaterialSourcesKg(), station.cabinAtmosphereByProfile());
                        stations.set(index, installedStation);
                        boolean commerceModule = StationModule.TYPE_COMMERCE.equalsIgnoreCase(installedModule.type());
                        GameState hubCheckState = current;
                        boolean hasOrbitHub = hubCheckState.commercialHubs().stream()
                                .anyMatch(hub -> hubExistsInOrbit(hubCheckState, station, hub));
                        if (commerceModule && !hasOrbitHub) {
                            current = establishOrbitalHub(current, installedStation);
                        } else {
                            current = updateOrbitalHubStorage(current, installedStation);
                        }
                        break;
                    }
                }
                if (requiresConstructorDisposition(project)) {
                    ConstructorDisposition disposition = stageConstructorMaterials(
                            current, completedProject, stations, miningBases);
                    current = disposition.state();
                    if (!disposition.complete()) remaining.add(disposition.project());
                } else if (!completedProject.stagedMaterialsKg().isEmpty()
                        || !completedProject.recyclableMaterialsKg().isEmpty()) {
                    remaining.add(completedProject.withDeliveryState(true,
                            completedProject.stagedMaterialsKg(), completedProject.recyclableMaterialsKg()));
                }
            } else {
                remaining.add(new ConstructionDeploymentProject(project.projectId(),
                        project.constructionShipId(), project.targetSystemId(),
                        project.targetCelestialId(), project.targetStructureType(),
                        step.workHours(), project.requiredProgressTurns(),
                        project.ownerEntityId(), project.requiredMaterialsKg(),
                        step.consumedKg(), project.structureName(), project.ownershipType(),
                        project.targetStationId(), project.plannedModule(), project.totalSlots(),
                        project.armorMaterialId(), project.armorThicknessCm(),
                        project.throughputCapacityKgPerTurn(), false, project.parkingAltitudeKm(),
                        project.stationBlueprintId(), step.consumedSourcesKg(), project.structuralMaterialId(),
                        project.constructorDeliveryOrder(), project.stagedMaterialsKg(),
                        project.recyclableMaterialsKg(), project.recoveredOreInventory(), project.orbitalYardMethod()));
            }
        }
        current = current.toBuilder().constructionProjects(remaining).orbitalStations(stations).spaceElevators(elevators)
                .asteroidMiningBases(miningBases).build();
        for (var elevator : elevators) if (state.spaceElevators().stream().noneMatch(old -> old.id().equals(elevator.id())))
            current = com.spaceconquest.engine.logistics.LaunchServiceWork.commission(current, elevator);
        return current;
    }

    private boolean requiresConstructorDisposition(ConstructionDeploymentProject project) {
        return project.constructionShipId() != null && !project.constructionShipId().isBlank()
                && (ConstructionDeploymentProject.TYPE_ORBITAL_STATION.equalsIgnoreCase(project.targetStructureType())
                || ConstructionDeploymentProject.TYPE_ASTEROID_MINING_BASE.equalsIgnoreCase(project.targetStructureType()))
                && project.constructorDeliveryOrder()
                != ConstructionDeploymentProject.ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY;
    }

    private boolean constructionShipPresentAtProjectSite(GameState state,
            ConstructionDeploymentProject project) {
        if (project.constructionShipId() == null || project.constructionShipId().isBlank()) return true;
        boolean fleetPresent = state.fleets().stream().anyMatch(fleet ->
                com.spaceconquest.engine.ship.FleetPositioning.atSpaceConstructionSite(state, fleet,
                        project.targetSystemId(), project.targetCelestialId())
                        && fleet.ships().stream().anyMatch(ship -> project.constructionShipId().equals(ship.id())));
        if (fleetPresent) return true;
        return state.independentShips().stream().anyMatch(independent ->
                project.constructionShipId().equals(independent.id())
                        && com.spaceconquest.engine.ship.FleetPositioning.atSpaceConstructionSite(state,
                        independent.asFleetProxy(), project.targetSystemId(), project.targetCelestialId()));
    }

    private ConstructorDisposition stageConstructorMaterials(GameState state,
            ConstructionDeploymentProject project, List<OrbitalStation> stations,
            List<com.spaceconquest.engine.AsteroidMiningBase> miningBases) {
        var fleet = state.fleets().stream().filter(item -> item.ships().stream()
                .anyMatch(ship -> project.constructionShipId().equals(ship.id()))).findFirst().orElse(null);
        if (fleet == null) return stageIndependentConstructorMaterials(state, project, stations, miningBases);
        var ship = fleet.ships().stream().filter(item -> project.constructionShipId().equals(item.id()))
                .findFirst().orElseThrow();
        Map<String, Double> staged = new HashMap<>(project.stagedMaterialsKg());
        constructorCargoForDisposition(ship, project).forEach((material, kg) -> staged.merge(material, kg, Double::sum));
        Map<String, Double> recyclable = new HashMap<>(project.recyclableMaterialsKg());
        var recoveredOre = project.recoveredOreInventory();
        boolean consume = project.constructorDeliveryOrder()
                == ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_CONSUME;
        if (consume) recoveredOre = recoveredOre.plus(mergeConstructorRecovery(state, ship, project, staged, recyclable));
        else recoveredOre = recoveredOre.plus(ship.oreInventory());
        var fleets = new ArrayList<>(state.fleets());
        int fleetIndex = fleets.indexOf(fleet);
        if (consume) {
            List<com.spaceconquest.engine.ship.ShipInstance> survivors = fleet.ships().stream()
                    .filter(item -> !project.constructionShipId().equals(item.id())).toList();
            if (survivors.isEmpty()) fleets.remove(fleetIndex);
            else fleets.set(fleetIndex, fleet.withShips(survivors));
        } else {
            fleets.set(fleetIndex, fleet.withShips(fleet.ships().stream()
                    .map(item -> project.constructionShipId().equals(item.id())
                            ? item.withCargo(preservedConstructorModule(item)) : item).toList()));
        }
        GameState updated = state.withFleets(fleets);
        var completed = project.withDeliveryState(true, staged, recyclable, recoveredOre);
        return storeCompletedConstructorMaterials(updated, completed, stations, miningBases);
    }

    private ConstructorDisposition stageIndependentConstructorMaterials(GameState state,
            ConstructionDeploymentProject project, List<OrbitalStation> stations,
            List<com.spaceconquest.engine.AsteroidMiningBase> miningBases) {
        var independent = state.independentShips().stream()
                .filter(item -> project.constructionShipId().equals(item.id())).findFirst().orElse(null);
        if (independent == null) return new ConstructorDisposition(state,
                project.withDeliveryState(false, project.stagedMaterialsKg(), project.recyclableMaterialsKg()), false);
        var ship = independent.ship();
        Map<String, Double> staged = new HashMap<>(project.stagedMaterialsKg());
        constructorCargoForDisposition(ship, project).forEach((material, kg) -> staged.merge(material, kg, Double::sum));
        Map<String, Double> recyclable = new HashMap<>(project.recyclableMaterialsKg());
        boolean consume = project.constructorDeliveryOrder()
                == ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_CONSUME;
        var recoveredOre = consume
                ? project.recoveredOreInventory().plus(mergeConstructorRecovery(state, ship, project, staged, recyclable))
                : project.recoveredOreInventory().plus(ship.oreInventory());
        List<com.spaceconquest.engine.ship.IndependentShip> updatedShips = consume
                ? state.independentShips().stream().filter(item -> !project.constructionShipId().equals(item.id())).toList()
                : state.independentShips().stream().map(item -> project.constructionShipId().equals(item.id())
                ? item.withShip(item.ship().withCargo(preservedConstructorModule(item.ship()))) : item).toList();
        GameState updated = state.withIndependentShips(updatedShips);
        var completed = project.withDeliveryState(true, staged, recyclable, recoveredOre);
        return storeCompletedConstructorMaterials(updated, completed, stations, miningBases);
    }

    private Map<String, Double> constructorCargoForDisposition(
            com.spaceconquest.engine.ship.ShipInstance ship, ConstructionDeploymentProject project) {
        if (project.constructorDeliveryOrder()
                == ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_CONSUME)
            return ship.storedCargoKg();
        Map<String, Double> cargo = new HashMap<>(ship.storedCargoKg());
        cargo.remove(com.spaceconquest.engine.ship.ShipyardTechnology.reusableConstructionModuleId());
        return Map.copyOf(cargo);
    }

    private Map<String, Double> preservedConstructorModule(com.spaceconquest.engine.ship.ShipInstance ship) {
        String moduleId = com.spaceconquest.engine.ship.ShipyardTechnology.reusableConstructionModuleId();
        double mass = ship.storedCargoKg().getOrDefault(moduleId, 0.0);
        return mass <= 0.000001 ? Map.of() : Map.of(moduleId, mass);
    }

    private com.spaceconquest.engine.industry.OreInventory mergeConstructorRecovery(
            GameState state, com.spaceconquest.engine.ship.ShipInstance ship,
            ConstructionDeploymentProject project, Map<String, Double> staged,
            Map<String, Double> recyclable) {
        var design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId()))
                .findFirst().orElse(null);
        if (design == null) return ship.oreInventory();
        var recovery = com.spaceconquest.engine.combat.SpaceDebrisField.fromDestroyedShip(ship.withCargo(Map.of()),
                design, project.targetSystemId(), "CONSTRUCTION_SITE", project.targetCelestialId(), 0.0);
        if (recovery == null) return ship.oreInventory();
        Map<String, Double> directlyReusable = design.assembly() == null
                ? Map.of() : design.assembly().frame().materialsKg();
        recovery.recoverableMaterialsKg().forEach((material, kg) -> {
            double usable = Math.min(kg, directlyReusable.getOrDefault(material, 0.0));
            double recyclableKg = Math.max(0.0, kg - usable);
            if (usable > 0.000001) staged.merge(material, usable, Double::sum);
            if (recyclableKg > 0.000001) recyclable.merge(material, recyclableKg, Double::sum);
        });
        return ship.oreInventory();
    }

    private ConstructorDisposition storeCompletedConstructorMaterials(GameState state,
            ConstructionDeploymentProject project, List<OrbitalStation> stations,
            List<com.spaceconquest.engine.AsteroidMiningBase> miningBases) {
        OrbitalStation station = findProjectStation(stations, project);
        if (station == null) {
            var base = miningBases.stream().filter(item -> item.beltId().equals(project.targetCelestialId()))
                    .findFirst().orElse(null);
            if (base == null) return new ConstructorDisposition(state, project, false);
            double capacity = base.remainingCapacityKg();
            Map<String, Double> delivered = new HashMap<>();
            Map<String, Double> staged = transferMaterials(project.stagedMaterialsKg(), delivered, capacity);
            capacity -= mass(project.stagedMaterialsKg()) - mass(staged);
            Map<String, Double> recyclable = transferMaterials(project.recyclableMaterialsKg(), delivered,
                    Math.max(0.0, capacity));
            Map<String, Double> before = combinedStock(project.stagedMaterialsKg(), project.recyclableMaterialsKg());
            Map<String, Double> after = combinedStock(staged, recyclable);
            OreTransfer oreTransfer = transferAssayedOre(project.recoveredOreInventory(), before,
                    difference(before, after));
            subtractOreStock(delivered, oreTransfer.delivered());
            int baseIndex = miningBases.indexOf(base);
            var updatedBase = delivered.isEmpty() ? base : base.addStoredMaterials(delivered);
            if (!oreTransfer.delivered().lots().isEmpty()) updatedBase = updatedBase.add(oreTransfer.delivered());
            miningBases.set(baseIndex, updatedBase);
            ConstructionDeploymentProject pending = project.withDeliveryState(true, staged, recyclable,
                    oreTransfer.remaining());
            return new ConstructorDisposition(state, pending,
                    staged.isEmpty() && recyclable.isEmpty() && oreTransfer.remaining().lots().isEmpty());
        }
        double remainingCapacity = station.remainingCargoCapacityKg();
        Map<String, Double> cargo = new HashMap<>(station.storedCargoKg());
        Map<String, Double> staged = transferMaterials(project.stagedMaterialsKg(), cargo, remainingCapacity);
        remainingCapacity -= mass(project.stagedMaterialsKg()) - mass(staged);
        Map<String, Double> recyclable = transferMaterials(project.recyclableMaterialsKg(), cargo,
                Math.max(0.0, remainingCapacity));
        Map<String, Double> before = combinedStock(project.stagedMaterialsKg(), project.recyclableMaterialsKg());
        Map<String, Double> after = combinedStock(staged, recyclable);
        OreTransfer oreTransfer = transferAssayedOre(project.recoveredOreInventory(), before, difference(before, after));
        int index = stations.indexOf(station);
        stations.set(index, station.withCargoAndOre(cargo, oreTransfer.delivered()));
        ConstructionDeploymentProject pending = project.withDeliveryState(true, staged, recyclable,
                oreTransfer.remaining());
        boolean complete = staged.isEmpty() && recyclable.isEmpty() && oreTransfer.remaining().lots().isEmpty();
        return new ConstructorDisposition(state, pending, complete);
    }

    private Map<String, Double> combinedStock(Map<String, Double> first, Map<String, Double> second) {
        Map<String, Double> combined = new HashMap<>(first);
        second.forEach((material, kg) -> combined.merge(material, kg, Double::sum));
        return Map.copyOf(combined);
    }

    private Map<String, Double> difference(Map<String, Double> before, Map<String, Double> after) {
        Map<String, Double> moved = new HashMap<>();
        before.forEach((material, kg) -> {
            double quantity = kg - after.getOrDefault(material, 0.0);
            if (quantity > 0.000001) moved.put(material, quantity);
        });
        return Map.copyOf(moved);
    }

    private OreTransfer transferAssayedOre(com.spaceconquest.engine.industry.OreInventory available,
            Map<String, Double> bulkBefore, Map<String, Double> moved) {
        var delivered = new ArrayList<com.spaceconquest.engine.industry.OreLot>();
        var remaining = available;
        for (String material : moved.keySet().stream().sorted().toList()) {
            double bulk = bulkBefore.getOrDefault(material, 0.0);
            double quantity = Math.min(bulk, moved.get(material));
            if (quantity <= 0.000001 || bulk <= 0.000001 || available.massKg(material) <= 0.000001) continue;
            delivered.addAll(remaining.take(material, quantity, bulk).lots());
            remaining = remaining.remove(material, quantity, bulk);
        }
        return new OreTransfer(new com.spaceconquest.engine.industry.OreInventory(delivered), remaining);
    }

    private void subtractOreStock(Map<String, Double> materials,
            com.spaceconquest.engine.industry.OreInventory ore) {
        for (var entry : new HashMap<>(materials).entrySet()) {
            double remainder = entry.getValue() - ore.massKg(entry.getKey());
            if (remainder <= 0.000001) materials.remove(entry.getKey());
            else materials.put(entry.getKey(), remainder);
        }
    }

    private OrbitalStation findProjectStation(List<OrbitalStation> stations,
            ConstructionDeploymentProject project) {
        String id = "station_" + project.projectId();
        OrbitalStation created = stations.stream().filter(station -> station.id().equals(id)).findFirst().orElse(null);
        if (created != null || project.targetStationId() == null) return created;
        return stations.stream().filter(station -> station.id().equals(project.targetStationId()))
                .findFirst().orElse(null);
    }

    private ConstructionDeploymentProject recoverOneShotYardMaterials(
            ConstructionDeploymentProject project) {
        if (yardMethod(project) != ConstructionDeploymentProject.OrbitalYardMethod.ONE_SHOT) return project;
        var yard = com.spaceconquest.engine.ship.ShipyardTechnology.yard(
                com.spaceconquest.engine.ship.ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
        if (yard == null || yard.oneShotReusableMaterialFraction() + yard.oneShotRecyclableMaterialFraction() <= 0)
            return project;
        Map<String, Double> structureBill = new HashMap<>(project.requiredMaterialsKg());
        yard.materialsKg().forEach((material, kg) -> {
            double left = structureBill.getOrDefault(material, 0.0) - kg;
            if (left <= 0.000001) structureBill.remove(material); else structureBill.put(material, left);
        });
        Map<String, Double> structureSources = com.spaceconquest.engine.industry.MaterialGradePolicy.allocateSources(
                structureBill, project.consumedMaterialSourcesKg(),
                com.spaceconquest.engine.industry.MaterialGradePolicy.catalog());
        Map<String, Double> yardAvailable = subtractSources(project.consumedMaterialSourcesKg(), structureSources);
        Map<String, Double> yardSources = com.spaceconquest.engine.industry.MaterialGradePolicy.allocateSources(
                yard.materialsKg(), yardAvailable, com.spaceconquest.engine.industry.MaterialGradePolicy.catalog());
        if (yardSources.isEmpty()) return project;
        Map<String, Double> staged = new HashMap<>(project.stagedMaterialsKg());
        Map<String, Double> recyclable = new HashMap<>(project.recyclableMaterialsKg());
        yardSources.forEach((material, kg) -> {
            double usable = kg * yard.oneShotReusableMaterialFraction();
            double recycling = kg * yard.oneShotRecyclableMaterialFraction();
            if (usable > 0.000001) staged.merge(material, usable, Double::sum);
            if (recycling > 0.000001)
                recyclable.merge(yard.oneShotRecyclableMaterialId(), recycling, Double::sum);
        });
        return project.withDeliveryState(project.isCompleted(), staged, recyclable);
    }

    private Map<String, Double> subtractSources(Map<String, Double> sources, Map<String, Double> allocated) {
        Map<String, Double> remaining = new HashMap<>(sources);
        allocated.forEach((material, kg) -> {
            double left = remaining.getOrDefault(material, 0.0) - kg;
            if (left <= 0.000001) remaining.remove(material); else remaining.put(material, left);
        });
        return Map.copyOf(remaining);
    }

    private Map<String, Double> transferMaterials(Map<String, Double> available, Map<String, Double> cargo,
            double capacityKg) {
        Map<String, Double> remaining = new HashMap<>(available);
        double capacity = Math.max(0.0, capacityKg);
        for (String material : available.keySet().stream().sorted().toList()) {
            double moved = Math.min(capacity, available.get(material));
            if (moved <= 0.000001) continue;
            cargo.merge(material, moved, Double::sum);
            double left = available.get(material) - moved;
            if (left <= 0.000001) remaining.remove(material); else remaining.put(material, left);
            capacity -= moved;
        }
        return Map.copyOf(remaining);
    }

    private double mass(Map<String, Double> stock) {
        return stock.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    private double orbitalConstructionWorkRate(GameState state, ConstructionDeploymentProject project,
                                                Map<String, Double> consumedMaterials) {
        if (requiresSpaceConstructionSupport(project)) {
            if (yardMethod(project) == ConstructionDeploymentProject.OrbitalYardMethod.ONE_SHOT) {
                var yard = com.spaceconquest.engine.ship.ShipyardTechnology.yard(
                        com.spaceconquest.engine.ship.ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
                if (yard == null || !hasConsumedYard(yard.materialsKg(), consumedMaterials)) return 1.0;
                return 1.0 + yard.orbitalConstructionWorkMultiplier();
            }
            if (!hasReusableSpaceYard(state, project)) return 1.0;
            var yard = com.spaceconquest.engine.ship.ShipyardTechnology.yard(
                    com.spaceconquest.engine.ship.ShipyardTechnology.REUSABLE_ORBITAL_ASSEMBLY);
            return yard == null ? 1.0 : 1.0 + yard.orbitalConstructionWorkMultiplier();
        }
        if (project.targetStationId() == null) return 1.0;
        OrbitalStation station = state.orbitalStations().stream()
                .filter(item -> project.targetStationId().equals(item.id())
                        && project.ownerEntityId().equals(item.ownerEntityId()) && item.isOperational())
                .findFirst().orElse(null);
        if (station == null) return 1.0;
        double bonus = station.modules().stream()
                .mapToDouble(com.spaceconquest.engine.ship.ShipyardTechnology::orbitalConstructionWorkMultiplier)
                .sum();
        return 1.0 + bonus;
    }

    private YardSetup prepareOneShotOrbitalConstructionYard(GameState state,
            ConstructionDeploymentProject project, MarketPurchaseQueue sharedPurchases) {
        var yard = com.spaceconquest.engine.ship.ShipyardTechnology.yard(
                com.spaceconquest.engine.ship.ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
        if (yard == null || yard.materialsKg().isEmpty()) return new YardSetup(state, project.consumedMaterialsKg(), project.consumedMaterialSourcesKg(), false);
        Map<String, Double> consumed = new HashMap<>(project.consumedMaterialsKg());
        Map<String, Double> sources = new HashMap<>(project.consumedMaterialSourcesKg());
        Map<String, Double> missing = new HashMap<>();
        yard.materialsKg().forEach((material, amount) -> {
            double remaining = amount - consumed.getOrDefault(material, 0.0);
            if (remaining > 0.000001) missing.put(material, remaining);
        });
        if (missing.isEmpty()) return new YardSetup(state, Map.copyOf(consumed), Map.copyOf(sources), true);
        double neededKg = missing.values().stream().mapToDouble(Double::doubleValue).sum();
        var purchase = ConstructionMaterials.buyOrbitalUpTo(state, project.targetSystemId(),
                project.targetStationId() == null ? project.targetCelestialId() : project.targetStationId(),
                project.ownerEntityId(), missing, neededKg, sharedPurchases);
        purchase.acquiredKg().forEach((material, kg) -> consumed.merge(material, kg, Double::sum));
        purchase.acquiredSourcesKg().forEach((material, kg) -> sources.merge(material, kg, Double::sum));
        boolean ready = hasConsumedYard(yard.materialsKg(), consumed);
        return new YardSetup(purchase.state(), Map.copyOf(consumed), Map.copyOf(sources), ready);
    }

    private YardSetup reusableSpaceYardSetup(GameState state, ConstructionDeploymentProject project) {
        boolean ready = hasReusableSpaceYard(state, project);
        return new YardSetup(state, project.consumedMaterialsKg(), project.consumedMaterialSourcesKg(), ready);
    }

    private boolean hasReusableSpaceYard(GameState state, ConstructionDeploymentProject project) {
        String siteId = project.targetStationId() == null
                ? project.targetCelestialId() : project.targetStationId();
        return com.spaceconquest.engine.ship.ShipyardTechnology.reusableConstructionModulePresentAtSite(state,
                project.ownerEntityId(), project.targetSystemId(), siteId);
    }

    private ConstructionDeploymentProject.OrbitalYardMethod yardMethod(ConstructionDeploymentProject project) {
        if (project.orbitalYardMethod() != ConstructionDeploymentProject.OrbitalYardMethod.NONE)
            return project.orbitalYardMethod();
        var yard = com.spaceconquest.engine.ship.ShipyardTechnology.yard(
                com.spaceconquest.engine.ship.ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
        boolean oneShotBill = yard != null && yard.materialsKg().entrySet().stream()
                .allMatch(entry -> project.requiredMaterialsKg().getOrDefault(entry.getKey(), 0.0)
                        + 0.000001 >= entry.getValue());
        return oneShotBill ? ConstructionDeploymentProject.OrbitalYardMethod.ONE_SHOT
                : ConstructionDeploymentProject.OrbitalYardMethod.REUSABLE;
    }

    private boolean requiresSpaceConstructionSupport(ConstructionDeploymentProject project) {
        return !ConstructionDeploymentProject.TYPE_SPACE_ELEVATOR.equalsIgnoreCase(project.targetStructureType())
                && !ConstructionDeploymentProject.TYPE_STATION_MODULE.equalsIgnoreCase(project.targetStructureType());
    }

    private boolean projectTargetAvailable(ConstructionDeploymentProject project, List<OrbitalStation> stations) {
        if (project.targetStationId() == null) return true;
        OrbitalStation station = stations.stream().filter(item -> item.id().equals(project.targetStationId()))
                .findFirst().orElse(null);
        if (station == null) return false;
        if (ConstructionDeploymentProject.TYPE_STATION_MODULE.equalsIgnoreCase(project.targetStructureType()))
            return project.plannedModule() != null && station.hasAvailableSlots(project.plannedModule().slotSize());
        return ConstructionDeploymentProject.TYPE_STATION_FRAME_EXPANSION.equalsIgnoreCase(project.targetStructureType())
                && project.totalSlots() > station.totalSlots()
                && project.ownerEntityId().equals(station.ownerEntityId());
    }

    private void expandStationFrame(ConstructionDeploymentProject project, List<OrbitalStation> stations) {
        var blueprint = com.spaceconquest.engine.ship.ShipyardTechnology.stationBlueprint(project.stationBlueprintId());
        if (blueprint == null) throw new IllegalStateException("Missing frame expansion blueprint");
        for (int index = 0; index < stations.size(); index++) {
            OrbitalStation station = stations.get(index);
            if (!station.id().equals(project.targetStationId())) continue;
            int addedSlots = project.totalSlots() - station.totalSlots();
            double addedHull = blueprint.hullHealth() * addedSlots / blueprint.occupiedSlots();
            String structuralMaterial = project.structuralMaterialId().isBlank()
                    ? blueprint.defaultStructuralMaterialId() : project.structuralMaterialId();
            String armorMaterial = project.armorMaterialId() == null || project.armorMaterialId().isBlank()
                    ? com.spaceconquest.engine.ArmorRating.defaultMaterialId() : project.armorMaterialId();
            Map<String, Double> bill = blueprint.frameAndArmorMaterialsKg(addedSlots,
                    structuralMaterial, armorMaterial, project.armorThicknessCm());
            Map<String, Double> sources = com.spaceconquest.engine.industry.MaterialGradePolicy.allocateSources(
                    bill, project.consumedMaterialSourcesKg(),
                    com.spaceconquest.engine.industry.MaterialGradePolicy.catalog());
            stations.set(index, station.withExpandedFrame(project.totalSlots(), addedHull, sources));
            return;
        }
    }

    private boolean hasConsumedYard(Map<String, Double> yardBill, Map<String, Double> consumed) {
        return yardBill.entrySet().stream().allMatch(entry -> consumed.getOrDefault(entry.getKey(), 0.0)
                + 0.000001 >= entry.getValue());
    }

    private ConstructionDeploymentProject withConsumedMaterials(ConstructionDeploymentProject project,
                                                                  Map<String, Double> consumed, Map<String, Double> sources) {
        return new ConstructionDeploymentProject(project.projectId(), project.constructionShipId(),
                project.targetSystemId(), project.targetCelestialId(), project.targetStructureType(),
                project.accumulatedProgressTurns(), project.requiredProgressTurns(), project.ownerEntityId(),
                project.requiredMaterialsKg(), consumed, project.structureName(), project.ownershipType(),
                project.targetStationId(), project.plannedModule(), project.totalSlots(), project.armorMaterialId(),
                project.armorThicknessCm(), project.throughputCapacityKgPerTurn(), project.isCompleted(),
                project.parkingAltitudeKm(), project.stationBlueprintId(), sources,
                project.structuralMaterialId(), project.constructorDeliveryOrder(),
                project.stagedMaterialsKg(), project.recyclableMaterialsKg(), project.recoveredOreInventory(),
                project.orbitalYardMethod());
    }

    private boolean hubExistsInOrbit(GameState state, OrbitalStation station, CommercialHub hub) {
        return state.orbitalStations().stream().anyMatch(existing ->
                existing.id().equals(hub.entityId())
                        && station.systemId().equals(existing.systemId())
                        && station.planetOrbitId().equals(existing.planetOrbitId()));
    }

    private GameState establishOrbitalHub(GameState state, OrbitalStation station) {
        CommercialHub model = state.commercialHubs().stream()
                .filter(hub -> station.systemId().equals(com.spaceconquest.engine.industry
                        .ConstructionMaterials.systemForBody(state, hub.entityId())))
                .findFirst().orElse(null);
        CommercialHub hub = new CommercialHub("hub_" + station.id(), station.id(),
                model == null ? 0.05 : model.transactionTariffRate(),
                station.marketStorageCapacityKg() + station.fuelStorageCapacityKg(), 0.0, 10.0, Map.of());
        List<CommercialHub> hubs = new ArrayList<>(state.commercialHubs());
        hubs.add(hub);
        return state.withCommercialHubs(hubs);
    }

    private GameState updateOrbitalHubStorage(GameState state, OrbitalStation station) {
        List<CommercialHub> hubs = new ArrayList<>(state.commercialHubs());
        boolean changed = false;
        for (int index = 0; index < hubs.size(); index++) {
            CommercialHub hub = hubs.get(index);
            if (!station.id().equals(hub.entityId())) continue;
            hubs.set(index, hub.withStorageCapacity(station.marketStorageCapacityKg()
                    + station.fuelStorageCapacityKg()));
            changed = true;
        }
        return changed ? state.withCommercialHubs(hubs) : state;
    }

    private OrbitalStation createCompletedStation(ConstructionDeploymentProject proj, String ownerEntityId) {
        String blueprintId = proj.stationBlueprintId() == null
                ? "standard_orbital_station" : proj.stationBlueprintId();
        var blueprint = com.spaceconquest.engine.ship.ShipyardTechnology.stationBlueprint(blueprintId);
        if (blueprint == null) throw new IllegalStateException("Missing station blueprint: " + blueprintId);
        String blueprintApplication = com.spaceconquest.engine.ship.ShipyardTechnology.stationBlueprintApplication(blueprintId);
        List<StationModule> modules = new ArrayList<>();
        for (int index = 0; index < blueprint.modules().size(); index++) {
            StationModule module = blueprint.modules().get(index);
            modules.add(new StationModule("mod_" + proj.projectId() + "_" + index,
                    module.name(), module.type(), module.slotSize(), module.dryMassKg(),
                    module.powerDrawKw(), module.powerOutputKw(), module.powerStorageCapacityKwh(), module.materialInputs(),
                    module.workforceProfessionId(), module.requiredWorkers(), module.isOnline(),
                    module.paidWorkers(), module.dailyWageCostsCredits(), module.cargoCapacityKg(),
                    module.fuelStorageCapacityKg(), module.habitationSupportCapacity(),
                    module.foodProductionCapacityKgPerDay(), module.cultivationFacilityCapacitySlots(),
                    module.resourceRecovery(), module.combatModule(), module.combatDamage(),
                    module.powerFuelMaterialId(), module.powerFuelKgPerDay(), module.productionApplicationId(),
                    module.powerStorageChargeKw(), module.powerStorageDischargeKw(),
                    module.powerOutputMaterialGradeFamilyId(), module.powerOutputKwByMaterialGrade(),
                    module.installedMaterialGradeMassKg(), module.installedMaterialSourcesKg(),
                    module.constructionApplicationIds(), module.productionSophistication(), module.productionSize(),
                    module.habitationAtmosphereProfileId())
                    .withConstructionApplicationIds(blueprintApplication == null ? module.constructionApplicationIds()
                            : java.util.stream.Stream.concat(module.constructionApplicationIds().stream(),
                                    java.util.stream.Stream.of(blueprintApplication)).toList()));
        }
        double generation = modules.stream().filter(StationModule::isOnline)
                .mapToDouble(StationModule::effectivePowerOutputKw).sum();
        double demand = modules.stream().filter(StationModule::isOnline)
                .mapToDouble(StationModule::powerDrawKw).sum();
        String structuralMaterial = proj.structuralMaterialId().isBlank()
                ? blueprint.defaultStructuralMaterialId() : proj.structuralMaterialId();
        String armorMaterial = proj.armorMaterialId() == null || proj.armorMaterialId().isBlank()
                ? com.spaceconquest.engine.ArmorRating.defaultMaterialId() : proj.armorMaterialId();
        OrbitalStation station = new OrbitalStation(
                "station_" + proj.projectId(),
                proj.structureName() == null ? "Orbital Station " + proj.targetCelestialId() : proj.structureName(),
                proj.targetSystemId(),
                proj.targetCelestialId(),
                ownerEntityId,
                proj.ownershipType() == null ? OrbitalStation.OWNERSHIP_PUBLIC_STATE : proj.ownershipType(),
                proj.totalSlots(),
                modules,
                Map.of(),
                generation, demand,
                blueprint.shieldHealth(), blueprint.shieldHealth(),
                blueprint.hullHealth(), blueprint.hullHealth(),
                armorMaterial, proj.armorThicknessCm(),
                true, List.of(), proj.parkingAltitudeKm(), null,
                com.spaceconquest.engine.industry.OreInventory.empty(), Map.of(),
                com.spaceconquest.engine.ship.CargoPreservationState.empty(), structuralMaterial
        );
        Map<String, Double> bill = blueprint.frameAndArmorMaterialsKg(proj.totalSlots(),
                structuralMaterial, armorMaterial, proj.armorThicknessCm());
        Map<String, Double> sources = com.spaceconquest.engine.industry.MaterialGradePolicy.allocateSources(
                bill, proj.consumedMaterialSourcesKg(),
                com.spaceconquest.engine.industry.MaterialGradePolicy.catalog());
        return station.withConstructionMaterialSources(sources);
    }
}
