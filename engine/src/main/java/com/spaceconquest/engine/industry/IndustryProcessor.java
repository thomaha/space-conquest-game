package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.CourierShip;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.market.MarketPurchaseQueue;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.economy.SystemEconomy;
import com.spaceconquest.engine.ship.ShipConstructionProcessor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Advances facility expansion projects. Material production and trade run in IndustryMarketProcessor.
 */
public class IndustryProcessor {

    public record IndustryTurnResult(
            List<IndustrialFacility> updatedFacilities,
            List<FacilityExpansionProject> remainingProjects,
            List<Empire> updatedEmpires,
            List<Corporation> updatedCorporations,
            Map<String, Double> materialYieldsKg,
            List<CourierShip> spawnedCouriers
    ) {}

    /**
     * Advances expansion work without estimating output or crediting unsold production.
     */
    public IndustryTurnResult processIndustrialProduction(
            List<IndustrialFacility> facilities,
            List<FacilityExpansionProject> expansionProjects,
            List<Empire> empires,
            List<Corporation> corporations,
            List<SystemEconomy> economies,
            List<SolarSystem> solarSystems,
            double stateTariffRate
    ) {
        if (facilities == null) facilities = List.of();
        if (expansionProjects == null) expansionProjects = List.of();
        if (empires == null) empires = List.of();
        if (corporations == null) corporations = List.of();

        GameState completed = processIndustrialProduction(GameState.builder()
                .industrialFacilities(facilities).expansionProjects(expansionProjects)
                .empires(empires).corporations(corporations).solarSystems(solarSystems)
                .systemEconomies(economies == null ? List.of() : economies).build());
        return new IndustryTurnResult(
                completed.industrialFacilities(),
                completed.expansionProjects(),
                completed.empires(),
                completed.corporations(),
                Map.of(),
                List.of()
        );
    }

    /** Advances only the work supported by materials actually bought this day. */
    public GameState processIndustrialProduction(GameState state) {
        return processIndustrialProduction(state, null);
    }

    /** Advances construction using workers actually hired and paid during the current payroll. */
    public GameState processIndustrialProduction(GameState state,
                                                 Map<String, Integer> paidWorkersByFacility) {
        return processIndustrialProduction(state, paidWorkersByFacility, null);
    }

    /** Advances construction, shipbuilding and housing purchases in the active turn queue. */
    public GameState processIndustrialProduction(GameState state,
                                                 Map<String, Integer> paidWorkersByFacility,
                                                 MarketPurchaseQueue sharedPurchases) {
        var construction = FactoryConstruction.allocate(state, paidWorkersByFacility == null ? Map.of() : paidWorkersByFacility);
        GameState current = construction.state();
        List<FacilityExpansionProject> remaining = new ArrayList<>();
        Map<String, FacilityExpansionProject> completedUpgrades = new HashMap<>();
        Map<String, IndustrialFacility> facilitiesById = new HashMap<>();
        for (IndustrialFacility facility : state.industrialFacilities())
            facilitiesById.putIfAbsent(facility.id(), facility);
        for (FacilityExpansionProject proj : state.expansionProjects()) {
            IndustrialFacility facility = facilitiesById.get(proj.facilityId());
            if (facility == null) continue;
            var definition = FactoryDefinition.find(facility.applicationId());
            if (proj.targetEquipment() != null) {
                var recipe = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(facility.applicationId())
                        .generation(proj.targetEquipment().installation().sophistication()).recipe();
                definition = recipe == null ? null : recipe.infrastructure();
            }
            var service = com.spaceconquest.engine.logistics.InfrastructureService.find(facility.applicationId());
            if (definition == null && service != null) definition = service.capability().infrastructure();
            ConstructionProgress.Step step = ConstructionProgress.advance(current,
                    facility.planetId(), facility.ownerEntityId(),
                    proj.requiredMaterialsKg(), proj.consumedMaterialsKg(), proj.consumedMaterialSourcesKg(),
                    proj.accumulatedWorkHours(), proj.requiredWorkHours(), FactoryConstruction.applies(state, facility)
                            ? construction.work().getOrDefault(proj.projectId(), 0.0) : definition == null ? 100.0 : definition.constructionWorkPerDay(),
                    sharedPurchases);
            current = step.state();
            if (step.complete()) {
                completedUpgrades.put(proj.facilityId(), new FacilityExpansionProject(
                        proj.projectId(), proj.facilityId(), proj.targetTier(), step.workHours(),
                        proj.requiredWorkHours(), proj.costCredits(), proj.requiredMaterialsKg(),
                        step.consumedKg(), proj.targetEquipment(), step.consumedSourcesKg()));
            } else {
                remaining.add(new FacilityExpansionProject(
                        proj.projectId(), proj.facilityId(), proj.targetTier(),
                        step.workHours(), proj.requiredWorkHours(), proj.costCredits(),
                        proj.requiredMaterialsKg(), step.consumedKg(), proj.targetEquipment(), step.consumedSourcesKg()
                ));
            }
        }
        GameState completed = current.toBuilder().expansionProjects(remaining)
                .industrialFacilities(applyCompletedUpgrades(current.industrialFacilities(),
                        completedUpgrades, remaining)).build();
        GameState ships = new ShipConstructionProcessor().process(completed, paidWorkersByFacility, sharedPurchases);
        GameState housing = new com.spaceconquest.engine.economy.ResidentialConstructionProcessor()
                .advance(ships, sharedPurchases);
        return FactoryEquipmentRecovery.settleRetiredMachinery(housing);
    }

    private List<IndustrialFacility> applyCompletedUpgrades(
            List<IndustrialFacility> facilities,
            Map<String, FacilityExpansionProject> completedUpgrades,
            List<FacilityExpansionProject> remainingProjects
    ) {
        if (completedUpgrades.isEmpty() && remainingProjects.isEmpty()) {
            return facilities;
        }
        Map<String, FacilityExpansionProject> pending = new HashMap<>();
        for (FacilityExpansionProject project : remainingProjects) {
            pending.put(project.facilityId(), project);
        }
        return facilities.stream().map(fac -> {
            if (completedUpgrades.containsKey(fac.id())) {
                var project = completedUpgrades.get(fac.id());
                int newTier = project.targetTier();
                var targetEquipment = project.targetEquipment();
                if (targetEquipment != null && targetEquipment.installation() != null) {
                    targetEquipment = targetEquipment.withInstallation(completedInstallation(fac, project));
                }
                return new IndustrialFacility(
                        fac.id(), fac.planetId(), fac.applicationId(), fac.ownerEntityId(),
                        fac.ownershipType(), newTier, project.targetEquipment() == null ? fac.allocatedWorkers()
                                : Math.toIntExact(project.targetEquipment().referenceCrew()),
                        fac.workerProfessionId(), false, 0.0, targetEquipment == null ? fac.productionEquipment() : targetEquipment
                );
            }
            FacilityExpansionProject project = pending.get(fac.id());
            if (project != null) {
                double progress = project.requiredWorkHours() <= 0.0 ? 1.0
                        : Math.clamp(project.accumulatedWorkHours() / project.requiredWorkHours(), 0.0, 1.0);
                return new IndustrialFacility(fac.id(), fac.planetId(), fac.applicationId(),
                        fac.ownerEntityId(), fac.ownershipType(), fac.tier(), fac.allocatedWorkers(),
                        fac.workerProfessionId(), true, progress, fac.productionEquipment());
            }
            return fac;
        }).toList();
    }

    private FactoryInstallation completedInstallation(IndustrialFacility facility, FacilityExpansionProject project) {
        var target = project.targetEquipment().installation();
        var prior = DevelopedFactory.installation(facility);
        var constructionSources = new HashMap<>(project.consumedMaterialSourcesKg());
        subtractNewMachinerySources(constructionSources, target, prior);
        var addedEmbodiedMaterials = new HashMap<>(target.embodiedMaterialsKg());
        if (prior != null) prior.embodiedMaterialsKg().forEach((id, kg) -> addedEmbodiedMaterials.computeIfPresent(id, (key, amount) -> {
            double remaining = amount - kg;
            return remaining <= 1e-6 ? null : remaining;
        }));
        var receipts = FactoryConstructionMaterialReceipt.allocate(addedEmbodiedMaterials, constructionSources,
                target.constructionRecoveryOutputsKgPerInputKg(), target.constructionRecoveryResidualKgPerInputKg());
        return target.withInstalledMaterialSources(project.consumedMaterialSourcesKg()).withConstructionMaterialReceipts(receipts);
    }

    private void subtractNewMachinerySources(Map<String, Double> sources, FactoryInstallation target, FactoryInstallation prior) {
        var oldMass = machineMassByMaterial(prior);
        var newMass = machineMassByMaterial(target);
        newMass.forEach((id, kg) -> {
            double added = Math.max(0, kg - oldMass.getOrDefault(id, 0.0));
            if (added <= 0) return;
            sources.computeIfPresent(id, (key, amount) -> {
                double remaining = amount - added;
                return remaining <= 1e-6 ? null : remaining;
            });
        });
    }

    private Map<String, Double> machineMassByMaterial(FactoryInstallation installation) {
        var amounts = new HashMap<String, Double>();
        if (installation == null) return amounts;
        var machines = new ArrayList<>(installation.machinery());
        machines.addAll(installation.retiredMachinery());
        machines.forEach(machine -> amounts.merge(machine.materialId(), machine.kg(), Double::sum));
        return amounts;
    }

    public record MassDriverLaunchResult(
            boolean isSuccessful,
            double launchedPayloadTons,
            double kineticEnergyMegaJoules,
            double transferDurationDays,
            double escapeVelocityKmPerSec,
            double atmosphereLossPercentage,
            double operationalCostCredits,
            String statusMessage
    ) {}

    /**
     * Resolves the mechanical trajectory of surface-to-orbit mass driver payload launches.
     */
    public MassDriverLaunchResult launchMassDriverPayload(
            double payloadMassTons,
            double targetOrbitalAltitudeKm,
            double planetGravityG,
            double atmosphereDensityBar
    ) {
        if (payloadMassTons <= 0.0 || targetOrbitalAltitudeKm <= 0.0 || planetGravityG <= 0.0) {
            return new MassDriverLaunchResult(false, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, "Invalid launch parameters");
        }

        double escapeVelocity = Math.sqrt(2.0 * 9.81 * planetGravityG * (targetOrbitalAltitudeKm * 1000.0)) / 1000.0;
        double kineticEnergy = 0.5 * (payloadMassTons * 1000.0) * Math.pow(escapeVelocity * 1000.0, 2) / 1_000_000.0;

        double atmoLoss = Math.min(0.50, atmosphereDensityBar * 0.15);
        double netDeliveredMass = payloadMassTons * (1.0 - atmoLoss);
        double transferDays = Math.max(0.05, (targetOrbitalAltitudeKm / (escapeVelocity * 3600.0 * 24.0)));

        return new MassDriverLaunchResult(
                true,
                netDeliveredMass,
                kineticEnergy,
                transferDays,
                escapeVelocity,
                atmoLoss * 100.0,
                0.0,
                "Launch successful"
        );
    }

    /**
     * Executes a surface-to-orbit mass driver freight launch, bypassing planetary gravity launch taxes.
     */
    public MassDriverLaunchResult processMassDriverLaunch(
            SurfaceMassDriver driver,
            double payloadTons,
            double availablePowerKw,
            double ownerAvailableCredits
    ) {
        if (driver == null || !driver.isActive()) {
            return new MassDriverLaunchResult(false, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, "Mass driver is inactive or null");
        }
        if (availablePowerKw < driver.powerDrawKw()) {
            return new MassDriverLaunchResult(false, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, "Insufficient electrical power for mass driver coils");
        }
        double actualPayload = Math.min(payloadTons, driver.maxPayloadTonsPerTurn());
        double cost = actualPayload * driver.launchCostPerTonCredits();
        if (ownerAvailableCredits < cost) {
            return new MassDriverLaunchResult(false, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, "Insufficient credits for mass driver launch");
        }
        // Simplified mechanical parameters for this high-level method
        return new MassDriverLaunchResult(true, actualPayload, driver.powerDrawKw(), 0.1, 11.2, 0.0, cost, "Launch sequence successful");
    }
}
