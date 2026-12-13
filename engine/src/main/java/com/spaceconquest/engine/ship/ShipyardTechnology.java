package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.PhysicalUnitRounding;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.macrostructure.StationServiceRates;
import com.spaceconquest.engine.macrostructure.OrbitalStationBlueprint;
import java.util.*;

/** Application-defined yard work, construction and staffing capabilities. */
public record ShipyardTechnology(Map<String, Yard> yards, double workMultiplier, double workerMultiplier,
                                 Map<String, OrbitalStationBlueprint> stationBlueprints,
                                 Map<String, StationModuleTemplate> stationModuleTemplates,
                                 Map<String, String> yardUnlockApplications) {
    public static final String TEMPORARY_ORBITAL_ASSEMBLY = "TEMPORARY_COMPONENT_ASSEMBLY";
    public static final String REUSABLE_ORBITAL_ASSEMBLY = "REUSABLE_COMPONENT_ASSEMBLY";
    public static final String REUSABLE_ORBITAL_CONSTRUCTION_APPLICATION = "orbital_reusable_construction";
    public record StationModuleTemplate(StationModule module, Map<String, Double> constructionMaterialsKg,
                                        double constructionWork, String combatModuleId,
                                        List<String> requiredTechnologies,
                                        double industrialGasCaptureCapacityKgPerDay,
                                        boolean shedDuringBrownout, String requiredApplicationId,
                                        int minimumApplicationGeneration, double communicationsRangeKm,
                                        double shipRefitWorkPerSlotPerDay, StationServiceRates serviceRates) {
        public StationModuleTemplate {
            constructionMaterialsKg = PhysicalUnitRounding.kilograms(constructionMaterialsKg);
            industrialGasCaptureCapacityKgPerDay = PhysicalUnitRounding.kilograms(industrialGasCaptureCapacityKgPerDay);
            requiredTechnologies = requiredTechnologies == null ? List.of() : List.copyOf(requiredTechnologies);
            requiredApplicationId = requiredApplicationId == null ? "" : requiredApplicationId;
            serviceRates = serviceRates == null ? StationServiceRates.none() : serviceRates;
            if (module == null || constructionMaterialsKg.isEmpty()
                    || constructionMaterialsKg.values().stream().anyMatch(kg -> kg == null || !Double.isFinite(kg) || kg <= 0)
                    || !Double.isFinite(constructionWork) || constructionWork <= 0
                    || !Double.isFinite(industrialGasCaptureCapacityKgPerDay)
                    || industrialGasCaptureCapacityKgPerDay < 0 || minimumApplicationGeneration < 0
                    || !Double.isFinite(communicationsRangeKm) || communicationsRangeKm < 0
                    || !Double.isFinite(shipRefitWorkPerSlotPerDay) || shipRefitWorkPerSlotPerDay < 0
                    || (requiredApplicationId.isBlank() != (minimumApplicationGeneration == 0)))
                throw new IllegalArgumentException("Invalid station module template");
            boolean hangar = StationModule.TYPE_CIVILIAN_HANGAR.equalsIgnoreCase(module.type())
                    || StationModule.TYPE_MILITARY_HANGAR.equalsIgnoreCase(module.type());
            boolean dockingPort = StationModule.TYPE_DOCKING_PORT.equalsIgnoreCase(module.type());
            if (serviceRates.fuelTransferKgPerHour() > 0 && !hangar
                    || serviceRates.cargoTransferKgPerHour() > 0 && !hangar && !dockingPort
                    || serviceRates.dockingHoursPerShipSlot() > 0 && !hangar && !dockingPort)
                throw new IllegalArgumentException("Station service rate is incompatible with module type: " + module.id());
            module = module.withServiceRates(serviceRates);
            combatModuleId = combatModuleId == null ? "" : combatModuleId;
        }
        public StationModuleTemplate(StationModule module, Map<String, Double> constructionMaterialsKg,
                                     double constructionWork, String combatModuleId,
                                     List<String> requiredTechnologies,
                                     double industrialGasCaptureCapacityKgPerDay,
                                     boolean shedDuringBrownout, String requiredApplicationId,
                                     int minimumApplicationGeneration) {
            this(module, constructionMaterialsKg, constructionWork, combatModuleId, requiredTechnologies,
                    industrialGasCaptureCapacityKgPerDay, shedDuringBrownout, requiredApplicationId,
                    minimumApplicationGeneration, 0, 0, StationServiceRates.none());
        }
        public StationModuleTemplate(StationModule module, Map<String, Double> constructionMaterialsKg,
                                     double constructionWork, String combatModuleId,
                                     List<String> requiredTechnologies, double industrialGasCaptureCapacityKgPerDay,
                                     boolean shedDuringBrownout, String requiredApplicationId,
                                     int minimumApplicationGeneration, double communicationsRangeKm) {
            this(module, constructionMaterialsKg, constructionWork, combatModuleId, requiredTechnologies,
                    industrialGasCaptureCapacityKgPerDay, shedDuringBrownout, requiredApplicationId,
                    minimumApplicationGeneration, communicationsRangeKm, 0, StationServiceRates.none());
        }
        public StationModuleTemplate(StationModule module, Map<String, Double> constructionMaterialsKg,
                double constructionWork, String combatModuleId, List<String> requiredTechnologies,
                double industrialGasCaptureCapacityKgPerDay, boolean shedDuringBrownout,
                String requiredApplicationId, int minimumApplicationGeneration, double communicationsRangeKm,
                double shipRefitWorkPerSlotPerDay) {
            this(module, constructionMaterialsKg, constructionWork, combatModuleId, requiredTechnologies,
                    industrialGasCaptureCapacityKgPerDay, shedDuringBrownout, requiredApplicationId,
                    minimumApplicationGeneration, communicationsRangeKm, shipRefitWorkPerSlotPerDay,
                    StationServiceRates.none());
        }
        public StationModuleTemplate(StationModule module, Map<String, Double> constructionMaterialsKg,
                                     double constructionWork, String combatModuleId,
                                     List<String> requiredTechnologies, double industrialGasCaptureCapacityKgPerDay,
                                     boolean shedDuringBrownout) {
            this(module, constructionMaterialsKg, constructionWork, combatModuleId, requiredTechnologies,
                    industrialGasCaptureCapacityKgPerDay, shedDuringBrownout, "", 0);
        }
        public StationModuleTemplate(StationModule module, Map<String, Double> constructionMaterialsKg,
                                     double constructionWork) {
            this(module, constructionMaterialsKg, constructionWork, "", List.of(), 0, false);
        }
        public StationModuleTemplate(StationModule module, Map<String, Double> constructionMaterialsKg,
                                     double constructionWork, String combatModuleId) {
            this(module, constructionMaterialsKg, constructionWork, combatModuleId, List.of(), 0, false);
        }
        public StationModuleTemplate(StationModule module, Map<String, Double> constructionMaterialsKg,
                                     double constructionWork, String combatModuleId,
                                     List<String> requiredTechnologies) {
            this(module, constructionMaterialsKg, constructionWork, combatModuleId, requiredTechnologies, 0, false, "", 0);
        }
        public StationModuleTemplate(StationModule module, Map<String, Double> constructionMaterialsKg,
                                     double constructionWork, String combatModuleId,
                                     List<String> requiredTechnologies,
                                     double industrialGasCaptureCapacityKgPerDay) {
            this(module, constructionMaterialsKg, constructionWork, combatModuleId, requiredTechnologies,
                    industrialGasCaptureCapacityKgPerDay, false);
        }
        public com.spaceconquest.engine.ship.ShipModule combatModule() {
            return combatModuleId.isBlank() ? null : CombatModuleCatalog.module(combatModuleId);
        }
    }
    public record Yard(double workPerDay, int workers, String professionId, int slots,
                       double dryMassKg, double powerDrawKw, double constructionWork,
                       Map<String, Double> materialsKg, double tierMultiplier, double expansionMultiplier,
                       int baseComplexity, int complexityPerTier, boolean surface, boolean buildsShips,
                       String moduleName, double orbitalConstructionWorkMultiplier,
                       double debrisSalvageCapacityKgPerDay, double debrisMaterialRecoveryFraction,
                       double debrisTechnologyProgressPointsPerApplication,
                       double oneShotReusableMaterialFraction, double oneShotRecyclableMaterialFraction,
                       String oneShotRecyclableMaterialId) {
        public Yard(double workPerDay, int workers, String professionId, int slots,
                    double dryMassKg, double powerDrawKw, double constructionWork,
                    Map<String, Double> materialsKg, double tierMultiplier, double expansionMultiplier,
                    int baseComplexity, int complexityPerTier, boolean surface, boolean buildsShips,
                    String moduleName, double orbitalConstructionWorkMultiplier) {
            this(workPerDay, workers, professionId, slots, dryMassKg, powerDrawKw, constructionWork,
                    materialsKg, tierMultiplier, expansionMultiplier, baseComplexity, complexityPerTier,
                    surface, buildsShips, moduleName, orbitalConstructionWorkMultiplier, 0, 0, 0, 0, 0, "");
        }
        public Yard(double workPerDay, int workers, String professionId, int slots,
                    double dryMassKg, double powerDrawKw, double constructionWork,
                    Map<String, Double> materialsKg, double tierMultiplier, double expansionMultiplier,
                    int baseComplexity, int complexityPerTier, boolean surface, boolean buildsShips,
                    String moduleName, double orbitalConstructionWorkMultiplier,
                    double debrisSalvageCapacityKgPerDay, double debrisMaterialRecoveryFraction,
                    double debrisTechnologyProgressPointsPerApplication) {
            this(workPerDay, workers, professionId, slots, dryMassKg, powerDrawKw, constructionWork,
                    materialsKg, tierMultiplier, expansionMultiplier, baseComplexity, complexityPerTier,
                    surface, buildsShips, moduleName, orbitalConstructionWorkMultiplier,
                    debrisSalvageCapacityKgPerDay, debrisMaterialRecoveryFraction,
                    debrisTechnologyProgressPointsPerApplication, 0, 0, "");
        }
        public Yard(double workPerDay, int workers, String professionId, int slots,
                    double dryMassKg, double powerDrawKw, double constructionWork,
                    Map<String, Double> materialsKg, double tierMultiplier, double expansionMultiplier,
                    int baseComplexity, int complexityPerTier, boolean surface, boolean buildsShips,
                    String moduleName, double orbitalConstructionWorkMultiplier,
                    double debrisSalvageCapacityKgPerDay, double debrisMaterialRecoveryFraction,
                    double debrisTechnologyProgressPointsPerApplication,
                    double oneShotReusableMaterialFraction, double oneShotRecyclableMaterialFraction) {
            this(workPerDay, workers, professionId, slots, dryMassKg, powerDrawKw, constructionWork,
                    materialsKg, tierMultiplier, expansionMultiplier, baseComplexity, complexityPerTier,
                    surface, buildsShips, moduleName, orbitalConstructionWorkMultiplier,
                    debrisSalvageCapacityKgPerDay, debrisMaterialRecoveryFraction,
                    debrisTechnologyProgressPointsPerApplication, oneShotReusableMaterialFraction,
                    oneShotRecyclableMaterialFraction, "");
        }
        public Yard {
            dryMassKg = PhysicalUnitRounding.kilograms(dryMassKg);
            powerDrawKw = PhysicalUnitRounding.kilowatts(powerDrawKw);
            materialsKg = PhysicalUnitRounding.kilograms(materialsKg);
            debrisSalvageCapacityKgPerDay = PhysicalUnitRounding.kilograms(debrisSalvageCapacityKgPerDay);
            oneShotRecyclableMaterialId = oneShotRecyclableMaterialId == null
                    ? "" : oneShotRecyclableMaterialId.trim();
            for (double value : new double[]{workPerDay, dryMassKg, constructionWork, tierMultiplier, expansionMultiplier})
                if (!Double.isFinite(value) || value <= 0) throw new IllegalArgumentException("Invalid yard capability");
            if (baseComplexity < 0 || complexityPerTier < 0 || workers < 1 || slots < 1 || professionId == null || professionId.isBlank()
                    || !Double.isFinite(powerDrawKw) || powerDrawKw < 0 || materialsKg.isEmpty()
                    || materialsKg.values().stream().anyMatch(kg -> kg == null || !Double.isFinite(kg) || kg <= 0))
                throw new IllegalArgumentException("Invalid yard construction data");
            if (!Double.isFinite(orbitalConstructionWorkMultiplier) || orbitalConstructionWorkMultiplier < 0)
                throw new IllegalArgumentException("Invalid orbital construction work multiplier");
            if (!Double.isFinite(debrisSalvageCapacityKgPerDay) || debrisSalvageCapacityKgPerDay < 0
                    || !Double.isFinite(debrisMaterialRecoveryFraction) || debrisMaterialRecoveryFraction < 0
                    || debrisMaterialRecoveryFraction > 1
                    || !Double.isFinite(debrisTechnologyProgressPointsPerApplication)
                    || debrisTechnologyProgressPointsPerApplication < 0
                    || !fraction(oneShotReusableMaterialFraction)
                    || !fraction(oneShotRecyclableMaterialFraction)
                    || oneShotReusableMaterialFraction + oneShotRecyclableMaterialFraction > 1)
                throw new IllegalArgumentException("Invalid yard debris salvage capability");
            if (!buildsShips && (debrisSalvageCapacityKgPerDay > 0 || debrisMaterialRecoveryFraction > 0
                    || debrisTechnologyProgressPointsPerApplication > 0))
                throw new IllegalArgumentException("Debris salvage requires ship construction capability");
            if (oneShotReusableMaterialFraction > 0 || oneShotRecyclableMaterialFraction > 0) {
                if (!buildsShips || materialsKg.isEmpty())
                    throw new IllegalArgumentException("One-shot recovery requires a construction yard");
            }
            if (oneShotRecyclableMaterialFraction > 0 && oneShotRecyclableMaterialId.isBlank())
                throw new IllegalArgumentException("One-shot recyclable recovery requires an output material");
        }
        private static boolean fraction(double value) {
            return Double.isFinite(value) && value >= 0 && value <= 1;
        }
        public StationModule module(String type) {
            return new StationModule("mod_" + UUID.randomUUID(),
                    moduleName == null || moduleName.isBlank() ? type : moduleName, type, slots, dryMassKg,
                    powerDrawKw, 0, Map.of(), professionId, workers, true);
        }
    }
    public ShipyardTechnology {
        yards = yards == null ? Map.of() : Map.copyOf(yards);
        stationBlueprints = stationBlueprints == null ? Map.of() : Map.copyOf(stationBlueprints);
        stationModuleTemplates = stationModuleTemplates == null ? Map.of() : Map.copyOf(stationModuleTemplates);
        yardUnlockApplications = yardUnlockApplications == null ? Map.of() : Map.copyOf(yardUnlockApplications);
        if (!Double.isFinite(workMultiplier) || workMultiplier <= 0
                || !Double.isFinite(workerMultiplier) || workerMultiplier <= 0)
            throw new IllegalArgumentException("Invalid yard technology modifier");
    }
    public ShipyardTechnology(Map<String, Yard> yards, double workMultiplier, double workerMultiplier) {
        this(yards, workMultiplier, workerMultiplier, Map.of(), Map.of(), Map.of());
    }
    public ShipyardTechnology(Map<String, Yard> yards, double workMultiplier, double workerMultiplier,
                              Map<String, OrbitalStationBlueprint> stationBlueprints) {
        this(yards, workMultiplier, workerMultiplier, stationBlueprints, Map.of(), Map.of());
    }
    public ShipyardTechnology(Map<String, Yard> yards, double workMultiplier, double workerMultiplier,
                              Map<String, OrbitalStationBlueprint> stationBlueprints,
                              Map<String, StationModuleTemplate> stationModuleTemplates) {
        this(yards, workMultiplier, workerMultiplier, stationBlueprints, stationModuleTemplates, Map.of());
    }
    private record Entry(String application, ShipyardTechnology capabilities) {}
    private static final class Loaded {
        static final List<Entry> ENTRIES = load();
        static List<Entry> load() {
            var result = new ArrayList<Entry>();
            var combatModuleIds = new HashSet<String>();
            try {
                for (var tech : DataModelLoader.loadTechnologies()) for (var app : tech.applications()) {
                    if (app.combatModule() != null) combatModuleIds.add(app.combatModule().id());
                    if (app.shipyardTechnology() != null) result.add(new Entry(app.id(), app.shipyardTechnology()));
                }
            } catch (java.io.IOException exception) { throw new java.io.UncheckedIOException(exception); }
            var types = new HashSet<String>();
            for (var entry : result) for (var type : entry.capabilities().yards().keySet())
                if (!types.add(type)) throw new IllegalArgumentException("Duplicate yard capability: " + type);
            var yardTypes = result.stream().flatMap(entry -> entry.capabilities().yards().keySet().stream())
                    .collect(java.util.stream.Collectors.toSet());
            for (var entry : result) for (String type : entry.capabilities().yardUnlockApplications().keySet())
                if (!yardTypes.contains(type)) throw new IllegalArgumentException("Unknown yard unlock target: " + type);
            var blueprints = new HashSet<String>();
            for (var entry : result) for (var id : entry.capabilities().stationBlueprints().keySet())
                if (!blueprints.add(id)) throw new IllegalArgumentException("Duplicate orbital station blueprint: " + id);
            var modules = new HashSet<String>();
            for (var entry : result) for (var id : entry.capabilities().stationModuleTemplates().keySet())
                if (!modules.add(id)) throw new IllegalArgumentException("Duplicate station module template: " + id);
            for (var entry : result) for (var template : entry.capabilities().stationModuleTemplates().values())
                if (!template.combatModuleId().isBlank() && !combatModuleIds.contains(template.combatModuleId()))
                    throw new IllegalArgumentException("Unknown station combat module: " + template.combatModuleId());
            validateHabitationProfiles(result);
            return List.copyOf(result);
        }

        private static void validateHabitationProfiles(List<Entry> entries) {
            var profiles = com.spaceconquest.engine.RespirationPolicy.load().profiles().keySet();
            for (var entry : entries) for (var template : entry.capabilities().stationModuleTemplates().values()) {
                StationModule module = template.module();
                String profile = module.habitationAtmosphereProfileId();
                boolean capacityProvider = StationModule.TYPE_HABITATION.equalsIgnoreCase(module.type())
                        || StationModule.TYPE_LIFE_SUPPORT.equalsIgnoreCase(module.type())
                        && module.habitationSupportCapacity() > 0;
                if (capacityProvider && profile.isBlank())
                    throw new IllegalArgumentException("Station habitation capacity needs an atmosphere profile: " + module.id());
                if (!profile.isBlank() && !profiles.contains(profile))
                    throw new IllegalArgumentException("Unknown station habitation atmosphere profile: " + profile);
            }
        }
    }
    private static final Set<String> BROWNOUT_SHED_MODULE_TYPES = Loaded.ENTRIES.stream()
            .flatMap(entry -> entry.capabilities().stationModuleTemplates().values().stream())
            .filter(StationModuleTemplate::shedDuringBrownout)
            .map(template -> template.module().type().toUpperCase(Locale.ROOT))
            .collect(java.util.stream.Collectors.toUnmodifiableSet());
    public static Yard yard(String type) {
        return Loaded.ENTRIES.stream().map(entry -> entry.capabilities().yards().get(type)).filter(Objects::nonNull).findFirst().orElse(null);
    }
    /** Hangar refit throughput is declared per slot in the hangar's application data. */
    public static double shipRefitWorkPerDay(StationModule module) {
        if (module == null || !module.isOnline()) return 0;
        double perSlot = Loaded.ENTRIES.stream().flatMap(entry -> entry.capabilities().stationModuleTemplates().values().stream())
                .filter(template -> template.shipRefitWorkPerSlotPerDay() > 0
                        && template.module().type().equalsIgnoreCase(module.type()))
                .mapToDouble(StationModuleTemplate::shipRefitWorkPerSlotPerDay).max().orElse(0);
        return perSlot * module.slotSize();
    }

    public static StationServiceRates stationServiceRates(StationModule module) {
        return module == null || !module.isOnline() ? StationServiceRates.none() : module.serviceRates();
    }

    public static StationServiceRates captureStationServiceRates(StationModule module) {
        if (module == null) return StationServiceRates.none();
        if (module.serviceRates().fuelTransferKgPerHour() > 0 || module.serviceRates().cargoTransferKgPerHour() > 0
                || module.serviceRates().dockingHoursPerShipSlot() > 0) return module.serviceRates();
        return Loaded.ENTRIES.stream().flatMap(entry -> entry.capabilities().stationModuleTemplates().values().stream())
                .filter(template -> sameServiceProfile(module, template.module()))
                .map(StationModuleTemplate::serviceRates)
                .filter(rates -> rates.fuelTransferKgPerHour() > 0 || rates.cargoTransferKgPerHour() > 0
                        || rates.dockingHoursPerShipSlot() > 0)
                .findFirst().orElseGet(StationServiceRates::none);
    }

    private static boolean sameServiceProfile(StationModule left, StationModule right) {
        return left.type().equalsIgnoreCase(right.type()) && left.slotSize() == right.slotSize()
                && left.shipBerthCapacitySlots() == right.shipBerthCapacitySlots()
                && Math.abs(left.cargoCapacityKg() - right.cargoCapacityKg()) < 1e-6
                && Math.abs(left.fuelStorageCapacityKg() - right.fuelStorageCapacityKg()) < 1e-6;
    }
    public static boolean hasShipRefitHangar(com.spaceconquest.engine.GameState state, String systemId, String stationId) {
        return state != null && state.orbitalStations().stream().filter(station -> stationId.equals(station.id())
                && systemId.equals(station.systemId()) && station.isOperational())
                .flatMap(station -> station.modules().stream()).anyMatch(module -> shipRefitWorkPerDay(module) > 0);
    }
    public static String reusableConstructionModuleId() {
        Yard capability = yard(REUSABLE_ORBITAL_ASSEMBLY);
        return capability == null || capability.materialsKg().size() != 1
                ? null : capability.materialsKg().keySet().iterator().next();
    }
    public static double reusableConstructionModuleMassKg() {
        Yard capability = yard(REUSABLE_ORBITAL_ASSEMBLY);
        String moduleId = reusableConstructionModuleId();
        return capability == null || moduleId == null ? 0 : capability.materialsKg().get(moduleId);
    }
    public static boolean reusableConstructionResearched(com.spaceconquest.engine.GameState state, String ownerId) {
        return com.spaceconquest.engine.technology.ApplicationProduction.isAvailable(state, ownerId,
                com.spaceconquest.engine.technology.ApplicationProduction.researchOwnerType(state, ownerId),
                REUSABLE_ORBITAL_CONSTRUCTION_APPLICATION);
    }
    public static boolean reusableConstructionModulePresentAtSite(com.spaceconquest.engine.GameState state,
            String ownerId, String systemId, String siteId) {
        if (state == null || ownerId == null || systemId == null) return false;
        var station = state.orbitalStations().stream().filter(item ->
                (item.id().equals(siteId) || Objects.equals(item.planetOrbitId(), siteId))
                        && systemId.equals(item.systemId()) && ownerId.equals(item.ownerEntityId()))
                .findFirst().orElse(null);
        if (station != null && station.modules().stream().anyMatch(module ->
                StationModule.TYPE_COMPONENT_ASSEMBLY.equalsIgnoreCase(module.type()) && module.isOnline())) return true;
        String moduleId = reusableConstructionModuleId();
        double moduleMass = reusableConstructionModuleMassKg();
        if (moduleId == null || moduleMass <= 0) return false;
        return constructionPackagePresentAtSite(state, ownerId, systemId, siteId, Map.of(moduleId, moduleMass));
    }
    public static boolean oneShotConstructionPackagePresentAtSite(com.spaceconquest.engine.GameState state,
            String ownerId, String systemId, String siteId) {
        Yard capability = yard(TEMPORARY_ORBITAL_ASSEMBLY);
        return capability != null && constructionPackagePresentAtSite(state, ownerId, systemId, siteId,
                capability.materialsKg());
    }
    public static boolean orbitalConstructionYardPresentAtSite(com.spaceconquest.engine.GameState state,
            String ownerId, String systemId, String siteId) {
        return reusableConstructionModulePresentAtSite(state, ownerId, systemId, siteId)
                || oneShotConstructionPackagePresentAtSite(state, ownerId, systemId, siteId);
    }
    private static boolean constructionPackagePresentAtSite(com.spaceconquest.engine.GameState state,
            String ownerId, String systemId, String siteId, Map<String, Double> packageMaterials) {
        if (state == null || ownerId == null || systemId == null || siteId == null || packageMaterials == null
                || packageMaterials.isEmpty()) return false;
        boolean storedAtStation = state.orbitalStations().stream().filter(station ->
                        ownerId.equals(station.ownerEntityId()) && systemId.equals(station.systemId())
                        && siteId.equals(station.id()))
                .anyMatch(station -> carriesPackage(station.storedCargoKg(), packageMaterials));
        if (storedAtStation) return true;
        boolean inFleet = state.fleets().stream().filter(fleet -> ownerId.equals(fleet.ownerEntityId())
                        && FleetPositioning.atSpaceConstructionSite(state, fleet, systemId, siteId))
                .flatMap(fleet -> fleet.ships().stream())
                .filter(ship -> ownerId.equals(ship.ownerEntityId()) && cargoShip(state, ship))
                .anyMatch(ship -> carriesPackage(state, ship, packageMaterials));
        if (inFleet) return true;
        return state.independentShips().stream().filter(ship -> ownerId.equals(ship.ownerEntityId())
                        && FleetPositioning.atSpaceConstructionSite(state, ship.asFleetProxy(), systemId, siteId))
                .map(IndependentShip::ship).filter(ship -> ownerId.equals(ship.ownerEntityId()) && cargoShip(state, ship))
                .anyMatch(ship -> carriesPackage(state, ship, packageMaterials));
    }
    private static boolean cargoShip(com.spaceconquest.engine.GameState state, ShipInstance ship) {
        return state.shipDesigns().stream().filter(design -> design.id().equals(ship.designId()))
                .anyMatch(ShipCapabilities::cargo);
    }
    private static boolean carriesPackage(com.spaceconquest.engine.GameState state, ShipInstance ship,
                                          Map<String, Double> packageMaterials) {
        return carriesPackage(ShipCargoAvailability.ownerCargoKg(state, ship), packageMaterials);
    }
    private static boolean carriesPackage(Map<String, Double> cargo, Map<String, Double> packageMaterials) {
        return packageMaterials.entrySet().stream().allMatch(entry -> cargo
                .getOrDefault(entry.getKey(), 0.0) + 1e-6 >= entry.getValue());
    }
    public static OrbitalStationBlueprint stationBlueprint(String id) {
        return Loaded.ENTRIES.stream().map(entry -> entry.capabilities().stationBlueprints().get(id))
                .filter(Objects::nonNull).findFirst().orElse(null);
    }
    public static Map<String, OrbitalStationBlueprint> allStationBlueprints() {
        var result = new TreeMap<String, OrbitalStationBlueprint>();
        Loaded.ENTRIES.forEach(entry -> result.putAll(entry.capabilities().stationBlueprints()));
        return Collections.unmodifiableMap(result);
    }
    public static StationModuleTemplate stationModuleTemplate(String id) {
        return Loaded.ENTRIES.stream().map(entry -> entry.capabilities().stationModuleTemplates().get(id))
                .filter(Objects::nonNull).findFirst().orElse(null);
    }
    public static Map<String, StationModuleTemplate> allStationModuleTemplates() {
        var result = new TreeMap<String, StationModuleTemplate>();
        Loaded.ENTRIES.forEach(entry -> result.putAll(entry.capabilities().stationModuleTemplates()));
        return Collections.unmodifiableMap(result);
    }
    public static boolean shedModuleDuringBrownout(StationModule module) {
        return module != null && BROWNOUT_SHED_MODULE_TYPES.contains(module.type().toUpperCase(Locale.ROOT));
    }
    public static String stationModuleApplication(String id) {
        return Loaded.ENTRIES.stream().filter(entry -> entry.capabilities().stationModuleTemplates().containsKey(id))
                .map(Entry::application).findFirst().orElse(null);
    }
    public static String stationBlueprintApplication(String id) {
        return Loaded.ENTRIES.stream().filter(entry -> entry.capabilities().stationBlueprints().containsKey(id))
                .map(Entry::application).findFirst().orElse(null);
    }
    public static String defaultStationStructuralMaterial(String blueprintId) {
        OrbitalStationBlueprint blueprint = stationBlueprint(blueprintId);
        return blueprint == null ? null : blueprint.defaultStructuralMaterialId();
    }
    public static int maximumStationFrameSlots(com.spaceconquest.engine.GameState state,
                                               String ownerId, String blueprintId) {
        return maximumStationFrameSlots(state, ownerId, blueprintId, defaultStationStructuralMaterial(blueprintId));
    }
    public static int maximumStationFrameSlots(com.spaceconquest.engine.GameState state,
                                               String ownerId, String blueprintId, String structuralMaterialId) {
        if (state == null || ownerId == null) return 0;
        OrbitalStationBlueprint blueprint = stationBlueprint(blueprintId);
        String application = stationBlueprintApplication(blueprintId);
        String selectedMaterialId = structuralMaterialId == null || structuralMaterialId.isBlank()
                ? blueprint == null ? null : blueprint.defaultStructuralMaterialId() : structuralMaterialId;
        var material = StationStructuralMaterial.material(selectedMaterialId);
        if (blueprint == null || application == null || material == null) return 0;
        int level = state.developmentKnowledge().level(state, ownerId, application);
        return Math.min(blueprint.maximumFrameSlots(level),
                blueprint.maximumFrameSlotsForStructuralIntegrity(material.structuralIntegrity()));
    }
    public static boolean isSurface(String type) {
        var capability = yard(type);
        return capability != null && capability.surface();
    }
    public static String application(String type) {
        return Loaded.ENTRIES.stream().filter(entry -> entry.capabilities().yards().containsKey(type)).map(Entry::application).findFirst().orElse(null);
    }
    public static String yardUnlockApplication(String type) {
        return Loaded.ENTRIES.stream().map(entry -> entry.capabilities().yardUnlockApplications().get(type))
                .filter(Objects::nonNull).findFirst().orElse(null);
    }
    public static double orbitalConstructionWorkMultiplier(StationModule module) {
        if (module == null || !module.isOnline() || module.requiredWorkers() <= 0) return 0.0;
        var capability = yard(module.type());
        if (capability == null || module.paidWorkers() <= 0) return 0.0;
        double staffing = Math.clamp((double) module.paidWorkers() / module.requiredWorkers(), 0.0, 1.0);
        return capability.orbitalConstructionWorkMultiplier() * staffing;
    }
    public static Map<String, Yard> allYards() {
        var result = new TreeMap<String, Yard>();
        Loaded.ENTRIES.forEach(entry -> result.putAll(entry.capabilities().yards()));
        return Collections.unmodifiableMap(result);
    }
    public static double workMultiplier(List<String> researched) {
        return Loaded.ENTRIES.stream().filter(entry -> researched.contains(entry.application()))
                .mapToDouble(entry -> entry.capabilities().workMultiplier()).reduce(1, (a, b) -> a * b);
    }
    public static double workerMultiplier(List<String> researched) {
        return Loaded.ENTRIES.stream().filter(entry -> researched.contains(entry.application()))
                .mapToDouble(entry -> entry.capabilities().workerMultiplier()).reduce(1, (a, b) -> a * b);
    }
}
