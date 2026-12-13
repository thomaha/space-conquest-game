package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;

import java.util.List;
import java.util.Map;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;

/** Provisional drive characteristics for the propulsion modules in the technology tree. */
public final class PropulsionCatalog {
    public static final String FUEL_TANK_MODULE_ID = "mod_propellant_tank";
    public record Drive(String moduleId, String technologyId, String propellantId,
                        double exhaustVelocityMps, String oxidizerId, double fuelFraction) {
        public Drive(String moduleId, String technologyId, String propellantId,
                     double exhaustVelocityMps) {
            this(moduleId, technologyId, propellantId, exhaustVelocityMps, null, 1.0);
        }

        public Map<String, Double> propellantMaterials(double totalKg) {
            if (oxidizerId == null) return Map.of(propellantId, totalKg);
            return Map.of(propellantId, totalKg * fuelFraction,
                    oxidizerId, totalKg * (1.0 - fuelFraction));
        }

        public String propellantLabel() {
            return oxidizerId == null ? propellantId : propellantId + " + " + oxidizerId;
        }
    }
    public record ReactorFuel(String materialId, double exhaustMultiplier,
                              double kgPerPropellantKg) {}

    private static final Map<String, ShipDriveCapability> APPLICATION_DRIVES = loadApplicationDrives();

    private PropulsionCatalog() {}

    private static Map<String, ShipDriveCapability> loadApplicationDrives() {
        try {
            var drives = new java.util.HashMap<String, ShipDriveCapability>();
            for (var technology : DataModelLoader.loadTechnologies()) for (var application : technology.applications()) {
                var capability = application.shipDriveCapability();
                if (capability == null) continue;
                String moduleId = capability.moduleId();
                if (!application.shipComponentMaterialsKg().containsKey(moduleId)
                        && (application.shipModule() == null || !moduleId.equals(application.shipModule().id())))
                    throw new IllegalArgumentException("Drive capability has no application component: " + application.id());
                if (drives.putIfAbsent(moduleId, capability) != null)
                    throw new IllegalArgumentException("Duplicate application drive capability: " + moduleId);
            }
            return Map.copyOf(drives);
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("Unable to load application-defined ship drives", exception);
        }
    }

    public static List<String> availableMainDriveIds() {
        var moduleIds = new java.util.TreeSet<>(APPLICATION_DRIVES.keySet());
        for (String driveId : APPLICATION_DRIVES.keySet()) {
            String applicationId = ShipApplicationProduction.applicationId(driveId);
            if (applicationId != null) moduleIds.addAll(ShipApplicationProduction.moduleIdsForApplication(applicationId));
        }
        return moduleIds.stream().filter(moduleId -> drive(moduleId) != null).toList();
    }

    public static boolean isMainDrive(String moduleId) {
        return drive(moduleId) != null;
    }

    public static Drive drive(String moduleId) {
        if (moduleId == null) return null;
        boolean graded = moduleId.matches(".+_l(?:[2-9]|[1-9][0-9]+)");
        String baseId = graded ? moduleId.replaceFirst("_l(?:[2-9]|[1-9][0-9]+)$", "") : moduleId;
        ShipDriveCapability base = APPLICATION_DRIVES.get(baseId);
        if (base == null || graded && ShipApplicationProduction.technologyModule(moduleId) == null) return null;
        return new Drive(moduleId, base.technologyId(), base.propellantId(), base.exhaustVelocityMps(),
                base.oxidizerId(), base.fuelFraction());
    }

    public static List<ReactorFuel> reactorFuels(String moduleId) {
        Drive drive = drive(moduleId);
        if (drive == null) return List.of();
        ShipDriveCapability capability = APPLICATION_DRIVES.get(drive.moduleId());
        if (capability == null) return List.of();
        return capability.reactorFuels().stream()
                .map(fuel -> new ReactorFuel(fuel.materialId(), fuel.exhaustMultiplier(), fuel.kgPerPropellantKg()))
                .toList();
    }

    public static ReactorFuel reactorFuel(String moduleId, String materialId) {
        return reactorFuels(moduleId).stream()
                .filter(fuel -> fuel.materialId().equals(materialId))
                .findFirst().orElse(null);
    }

    public static List<ReactorFuel> reactorFuels(String moduleId, ShipDesign design) {
        var result = new java.util.ArrayList<>(reactorFuels(moduleId));
        if (design != null && design.powerProfile() != null) for (var capability : ShipFuelCapability.all()) {
            var captured = design.powerProfile().fuels().get(capability.powerFuelId());
            var feed = capability.driveFeeds().get(moduleId);
            if (feed != null && capability.electricalFuel().equals(captured)) result.add(feed);
        }
        return List.copyOf(result);
    }

    public static ReactorFuel reactorFuel(String moduleId, String materialId, ShipDesign design) {
        return reactorFuels(moduleId, design).stream().filter(f -> f.materialId().equals(materialId)).findFirst().orElse(null);
    }

    /** Keeps an existing reactor feed when replenishing, otherwise uses the default. */
    public static ReactorFuel preferredReactorFuel(Drive drive, ShipInstance ship) {
        return preferredReactorFuel(drive, ship, null);
    }
    public static ReactorFuel preferredReactorFuel(Drive drive, ShipInstance ship, ShipDesign design) {
        return preferredReactorFuel(drive, ship, design, ship.storedCargoKg());
    }
    public static ReactorFuel preferredReactorFuel(GameState state, Drive drive, ShipInstance ship, ShipDesign design) {
        return preferredReactorFuel(drive, ship, design, ShipCargoAvailability.ownerCargoKg(state, ship));
    }
    public static ReactorFuel preferredReactorFuel(Drive drive, ShipInstance ship, ShipDesign design,
                                                    java.util.Map<String, Double> usableCargoKg) {
        List<ReactorFuel> fuels = reactorFuels(drive.moduleId(), design);
        return fuels.stream().filter(fuel -> usableCargoKg
                        .getOrDefault(fuel.materialId(), 0.0) > 0.000001)
                .max(java.util.Comparator.comparingDouble(ReactorFuel::exhaustMultiplier))
                .orElse(fuels.isEmpty() ? null : fuels.getFirst());
    }

    /** Selects the most efficient carried reactor fuel that can support a full tank. */
    public static ReactorFuel availableReactorFuel(Drive drive, ShipInstance ship) {
        return availableReactorFuel(drive, ship, null);
    }
    public static ReactorFuel availableReactorFuel(Drive drive, ShipInstance ship, ShipDesign design) {
        return availableReactorFuel(drive, ship, design, ship.storedCargoKg());
    }
    public static ReactorFuel availableReactorFuel(GameState state, Drive drive, ShipInstance ship, ShipDesign design) {
        return availableReactorFuel(drive, ship, design, ShipCargoAvailability.ownerCargoKg(state, ship));
    }
    public static ReactorFuel availableReactorFuel(Drive drive, ShipInstance ship, ShipDesign design,
                                                    java.util.Map<String, Double> usableCargoKg) {
        return reactorFuels(drive.moduleId(), design).stream()
                .filter(fuel -> fuel.kgPerPropellantKg() == 0.0
                        || usableCargoKg.getOrDefault(fuel.materialId(), 0.0)
                        + 0.000001 >= ship.currentFuelKg() * fuel.kgPerPropellantKg())
                .max(java.util.Comparator.comparingDouble(ReactorFuel::exhaustMultiplier))
                .orElse(null);
    }

    public static boolean researched(List<String> moduleIds, List<String> technologies) {
        if (moduleIds == null || technologies == null) return false;
        for (String moduleId : moduleIds) {
            Drive drive = drive(moduleId);
            if (drive != null && !technologies.contains(drive.technologyId())) return false;
        }
        return true;
    }

    public static boolean validConfiguration(List<String> moduleIds, double tankCapacityKg) {
        if (moduleIds == null || !Double.isFinite(tankCapacityKg)
                || tankCapacityKg < 0.0) return false;
        long mainDrives = moduleIds.stream().filter(moduleId -> drive(moduleId) != null).count();
        if (mainDrives == 0) return true;
        if (mainDrives != 1 || tankCapacityKg <= 0.0) return false;
        long freighterTanks = moduleIds.stream().filter(ChemicalFreighterCatalog.MAIN_TANK::equals).count();
        if (freighterTanks > 0) return freighterTanks == 1 && ChemicalFreighterCatalog.compatible(moduleIds);
        Drive drive = mainDrive(moduleIds);
        var requiredPropellants = drive.propellantMaterials(1.0).keySet();
        boolean matchingClassExists = ShipApplicationProduction.tankCapabilities().stream()
                .anyMatch(capability -> capability.acceptsAll(requiredPropellants));
        if (!matchingClassExists) return true;
        return moduleIds.stream().map(ShipApplicationProduction::tankCapability)
                .filter(java.util.Objects::nonNull).anyMatch(capability -> capability.acceptsAll(requiredPropellants));
    }

    public static ShipModule module(String moduleId) {
        ShipModule applicationModule = ShipApplicationProduction.technologyModule(moduleId);
        if (applicationModule != null && drive(moduleId) != null) return applicationModule;
        Drive drive = drive(moduleId);
        ShipDriveCapability capability = drive == null ? null : APPLICATION_DRIVES.get(drive.moduleId());
        ShipDriveModuleCapability profile = capability == null ? null : capability.module();
        if (profile == null) return null;
        var stats = new java.util.HashMap<>(profile.operationalStats());
        stats.put("driveThrust", profile.thrustOutputN());
        return new ShipModule(moduleId, profile.name(), profile.slotSize(), profile.slotCost(), profile.dryMassKg(),
                profile.powerDrawKw(), profile.powerOutputKw(), profile.thrustOutputN(), profile.complexityLevel(),
                profile.materialCostsKg(), stats);
    }

    public static ShipModule fuelTankModule() {
        ShipModule module = ShipApplicationProduction.technologyModule(FUEL_TANK_MODULE_ID);
        if (module == null) throw new IllegalStateException("No researched application defines the propellant tank module");
        return module;
    }

    /** The highest-impulse recognized main drive determines the current single-tank fuel type. */
    public static Drive mainDrive(List<String> moduleIds) {
        if (moduleIds == null) return null;
        Drive best = null;
        for (String moduleId : moduleIds) {
            Drive drive = drive(moduleId);
            if (drive != null && (best == null
                    || drive.exhaustVelocityMps() > best.exhaustVelocityMps())) best = drive;
        }
        return best;
    }

    public static String tankModuleForDrive(String driveModuleId) {
        Drive drive = drive(driveModuleId);
        if (drive == null) return FUEL_TANK_MODULE_ID;
        String matching = ShipApplicationProduction.tankModuleForPropellants(
                drive.propellantMaterials(1.0).keySet());
        return matching == null ? FUEL_TANK_MODULE_ID : matching;
    }

    /** Selects the best researched tank grade compatible with the chosen drive. */
    public static String tankModuleForDrive(String driveModuleId, GameState state, String ownerId) {
        String baseId = tankModuleForDrive(driveModuleId);
        String applicationId = ShipApplicationProduction.applicationId(baseId);
        if (state == null || ownerId == null || applicationId == null) return baseId;
        String best = ShipApplicationProduction.highestResearchedModule(applicationId, state, ownerId);
        return best != null && ShipApplicationProduction.tankCapability(best) != null ? best : baseId;
    }
}
