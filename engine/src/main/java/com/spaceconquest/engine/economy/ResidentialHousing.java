package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.PhysicalUnitRounding;

import java.util.HashMap;
import java.util.Map;

/** Per-body residential capacity and the assayed material stock embodied in housing. */
public record ResidentialHousing(long lastProcessedTurn, long capacityResidents, long occupiedResidents,
                                 Map<String, Long> capacityByApplicationId,
                                 Map<String, ConstructionProject> projects, OreInventory designedMaterials,
                                 OreInventory installedMaterials, OreInventory recoveredMaterials,
                                 Map<String, Double> maintenanceWasteElementsKg) {
    public ResidentialHousing(long lastProcessedTurn, long capacityResidents, long occupiedResidents,
            Map<String, ConstructionProject> projects, OreInventory designedMaterials,
            OreInventory installedMaterials, OreInventory recoveredMaterials,
            Map<String, Double> maintenanceWasteElementsKg) {
        this(lastProcessedTurn, capacityResidents, occupiedResidents,
                defaultCapacityMap(capacityResidents), projects, designedMaterials, installedMaterials,
                recoveredMaterials, maintenanceWasteElementsKg);
    }
    public ResidentialHousing(long lastProcessedTurn, long capacityResidents, long occupiedResidents,
            Map<String, ConstructionProject> projects, OreInventory installedMaterials) {
        this(lastProcessedTurn, capacityResidents, occupiedResidents, defaultCapacityMap(capacityResidents),
                projects, installedMaterials,
                installedMaterials, OreInventory.empty(), Map.of());
    }
    public record ConstructionProject(String id, String applicationId, long capacityResidents,
                                      double requiredWork, double completedWork,
                                      OreInventory reservedMaterials, double reservedCredits,
                                      String materialOptionId, Map<String, Double> reservedMaterialSourcesKg) {
        public ConstructionProject(String id, String applicationId, long capacityResidents,
                double requiredWork, double completedWork, OreInventory reservedMaterials, double reservedCredits) {
            this(id, applicationId, capacityResidents, requiredWork, completedWork, reservedMaterials,
                    reservedCredits, null, Map.of());
        }
        public ConstructionProject(String id, String applicationId, long capacityResidents,
                double requiredWork, double completedWork, OreInventory reservedMaterials,
                double reservedCredits, String materialOptionId) {
            this(id, applicationId, capacityResidents, requiredWork, completedWork, reservedMaterials,
                    reservedCredits, materialOptionId, Map.of());
        }
        public ConstructionProject {
            if (id == null || id.isBlank() || applicationId == null || applicationId.isBlank()
                    || capacityResidents <= 0 || !Double.isFinite(requiredWork) || requiredWork <= 0
                    || !Double.isFinite(completedWork) || completedWork < 0 || completedWork > requiredWork
                    || !Double.isFinite(reservedCredits) || reservedCredits < 0)
                throw new IllegalArgumentException("Invalid residential construction project");
            reservedMaterials = reservedMaterials == null ? OreInventory.empty() : reservedMaterials;
            materialOptionId = materialOptionId == null || materialOptionId.isBlank() ? null : materialOptionId;
            reservedMaterialSourcesKg = PhysicalUnitRounding.kilograms(reservedMaterialSourcesKg);
            if (reservedMaterialSourcesKg.values().stream().anyMatch(amount -> amount == null
                    || !Double.isFinite(amount) || amount < 0))
                throw new IllegalArgumentException("Invalid residential construction material sources");
        }

        public ConstructionProject withCompletedWork(double work) {
            return new ConstructionProject(id, applicationId, capacityResidents, requiredWork, work,
                    reservedMaterials, reservedCredits, materialOptionId, reservedMaterialSourcesKg);
        }

        public ConstructionProject withProgress(double work, OreInventory materials,
                                                Map<String, Double> materialSourcesKg) {
            return new ConstructionProject(id, applicationId, capacityResidents, requiredWork, work,
                    materials, reservedCredits, materialOptionId, materialSourcesKg);
        }

        public ConstructionProject withProgress(double work, OreInventory materials) {
            return withProgress(work, materials, reservedMaterialSourcesKg);
        }
    }

    public ResidentialHousing {
        if (lastProcessedTurn < -1 || capacityResidents < 0 || occupiedResidents < 0
                || occupiedResidents > capacityResidents)
            throw new IllegalArgumentException("Invalid residential capacity or occupancy");
        projects = projects == null ? Map.of() : Map.copyOf(projects);
        capacityByApplicationId = capacityByApplicationId == null || capacityByApplicationId.isEmpty()
                ? defaultCapacityMap(capacityResidents) : Map.copyOf(capacityByApplicationId);
        if (capacityByApplicationId.values().stream().anyMatch(value -> value == null || value < 0)
                || capacityByApplicationId.values().stream().mapToLong(Long::longValue).sum() != capacityResidents)
            throw new IllegalArgumentException("Housing capacity by application must sum to total capacity");
        designedMaterials = designedMaterials == null ? OreInventory.empty() : designedMaterials;
        installedMaterials = installedMaterials == null ? OreInventory.empty() : installedMaterials;
        recoveredMaterials = recoveredMaterials == null ? OreInventory.empty() : recoveredMaterials;
        maintenanceWasteElementsKg = PhysicalUnitRounding.kilograms(maintenanceWasteElementsKg);
        if (maintenanceWasteElementsKg.values().stream().anyMatch(amount -> amount == null
                || !Double.isFinite(amount) || amount < 0))
            throw new IllegalArgumentException("Invalid residential maintenance waste");
        if (projects.entrySet().stream().anyMatch(entry -> !entry.getKey().equals(entry.getValue().id())))
            throw new IllegalArgumentException("Residential project keys must match project IDs");
    }

    public static ResidentialHousing empty() {
        return new ResidentialHousing(-1, 0, 0, Map.of(), Map.of(), OreInventory.empty(),
                OreInventory.empty(), OreInventory.empty(), Map.of());
    }

    public long unhousedResidents(long residents) {
        return Math.max(0, residents - occupiedResidents);
    }

    public ResidentialHousing withOccupancy(long residents) {
        if (residents < 0 || residents > capacityResidents)
            throw new IllegalArgumentException("Occupancy exceeds residential capacity");
        return new ResidentialHousing(lastProcessedTurn, capacityResidents, residents, capacityByApplicationId,
                projects, designedMaterials,
                installedMaterials, recoveredMaterials, maintenanceWasteElementsKg);
    }

    public ResidentialHousing withProject(ConstructionProject project) {
        var updated = new HashMap<>(projects);
        if (updated.putIfAbsent(project.id(), project) != null)
            throw new IllegalArgumentException("Duplicate residential project: " + project.id());
        return new ResidentialHousing(lastProcessedTurn, capacityResidents, occupiedResidents, capacityByApplicationId,
                updated, designedMaterials,
                installedMaterials, recoveredMaterials, maintenanceWasteElementsKg);
    }

    public ResidentialHousing updateProject(ConstructionProject project) {
        if (!projects.containsKey(project.id())) throw new IllegalArgumentException("Unknown residential project: " + project.id());
        var updated = new HashMap<>(projects);
        updated.put(project.id(), project);
        return new ResidentialHousing(lastProcessedTurn, capacityResidents, occupiedResidents, capacityByApplicationId,
                updated, designedMaterials,
                installedMaterials, recoveredMaterials, maintenanceWasteElementsKg);
    }

    public ResidentialHousing completeProject(String projectId) {
        var project = projects.get(projectId);
        if (project == null || project.completedWork() + 1e-9 < project.requiredWork())
            throw new IllegalStateException("Residential project is missing or incomplete: " + projectId);
        var updated = new HashMap<>(projects);
        updated.remove(projectId);
        var capacity = new HashMap<>(capacityByApplicationId);
        capacity.merge(project.applicationId(), project.capacityResidents(), Math::addExact);
        var installed = project.reservedMaterialSourcesKg().isEmpty()
                ? project.reservedMaterials() : inventory(project.reservedMaterialSourcesKg());
        return new ResidentialHousing(lastProcessedTurn, Math.addExact(capacityResidents, project.capacityResidents()),
                occupiedResidents, capacity, updated, designedMaterials.plus(installed),
                installedMaterials.plus(installed), recoveredMaterials, maintenanceWasteElementsKg);
    }

    private static OreInventory inventory(Map<String, Double> materials) {
        return new OreInventory(materials.entrySet().stream().filter(entry -> entry.getValue() != null
                        && Double.isFinite(entry.getValue()) && entry.getValue() > 1e-8)
                .map(entry -> new OreLot(entry.getKey(), "residential-construction:" + entry.getKey(),
                        entry.getValue(), OreAssay.standard(entry.getKey())))
                .toList());
    }

    public ResidentialHousing withMaintainedMaterials(OreInventory installed, OreInventory recovered,
                                                       Map<String, Double> wasteElementsKg) {
        return new ResidentialHousing(lastProcessedTurn, capacityResidents, occupiedResidents, capacityByApplicationId, projects,
                designedMaterials, installed, recovered, wasteElementsKg);
    }

    public ResidentialHousing withLastProcessedTurn(long turn) {
        if (turn < lastProcessedTurn) throw new IllegalArgumentException("Residential housing cannot move backwards in time");
        return new ResidentialHousing(turn, capacityResidents, occupiedResidents, capacityByApplicationId, projects, designedMaterials,
                installedMaterials, recoveredMaterials, maintenanceWasteElementsKg);
    }

    private static Map<String, Long> defaultCapacityMap(long capacityResidents) {
        return capacityResidents <= 0 ? Map.of() : Map.of("conventional_surface_housing", capacityResidents);
    }
}
