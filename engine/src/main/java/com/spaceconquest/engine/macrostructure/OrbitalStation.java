package com.spaceconquest.engine.macrostructure;

import java.util.List;
import java.util.Map;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.ship.CargoPreservationState;

/**
 * Represents a space station orbiting a celestial body or positioned at strategic space coordinates.
 *
 * @param id                        unique station identifier
 * @param name                      display name of the station
 * @param systemId                  host solar system identifier
 * @param planetOrbitId             orbital celestial body ID (or empty if deep space)
 * @param ownerEntityId             empire or corporate owner identifier
 * @param ownershipType             ownership model (PUBLIC_STATE, PRIVATE_CORPORATE, HIVE_GRID)
 * @param totalSlots                maximum module slots available on starframe
 * @param modules                   list of attached StationModules
 * @param storedCargoKg             physical cargo mass by material ID; assay/origin lots are metadata for this mass
 * @param currentPowerGenerationKw  total active power generation
 * @param currentPowerDemandKw      total active power demand
 * @param currentShieldHealth       current shield integrity
 * @param maxShieldHealth           maximum shield capacity
 * @param currentHullHealth         current structural hit points
 * @param maxHullHealth             maximum structural hit points
 * @param armorMaterialId           external armor plating material
 * @param armorThicknessCm          thickness of armor overlay
 * @param isOperational             true if control module is online and operational
 * @param orbitalPhaseRadians       saved circular orbit phase at campaign day zero
 * @param constructionMaterialSourcesKg actual frame and armor material sources retained for salvage
 */
public record OrbitalStation(
        String id,
        String name,
        String systemId,
        String planetOrbitId,
        String ownerEntityId,
        String ownershipType,
        int totalSlots,
        List<StationModule> modules,
        Map<String, Double> storedCargoKg,
        double currentPowerGenerationKw,
        double currentPowerDemandKw,
        double currentShieldHealth,
        double maxShieldHealth,
        double currentHullHealth,
        double maxHullHealth,
        String armorMaterialId,
        double armorThicknessCm,
        boolean isOperational,
        List<Population> populations,
        Double parkingAltitudeKm,
        Double orbitalPhaseRadians,
        OreInventory storedOreInventory,
        Map<String, Double> storedFuelKg,
        CargoPreservationState fuelPreservation,
        String structuralMaterialId,
        Map<String, Double> constructionMaterialSourcesKg,
        Map<String, com.spaceconquest.engine.ship.CabinAtmosphereState> cabinAtmosphereByProfile
) {
    public static final String OWNERSHIP_PUBLIC_STATE = "PUBLIC_STATE";
    public static final String OWNERSHIP_PRIVATE_CORPORATE = "PRIVATE_CORPORATE";
    public static final String OWNERSHIP_HIVE_GRID = "HIVE_GRID";

    public OrbitalStation {
        currentPowerGenerationKw = com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(currentPowerGenerationKw);
        currentPowerDemandKw = com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(currentPowerDemandKw);
        if (orbitalPhaseRadians == null) {
            long phaseHash = 0xcbf29ce484222325L;
            for (char value : (systemId + ":" + planetOrbitId + ":" + id).toCharArray()) phaseHash = (phaseHash ^ value) * 0x100000001b3L;
            phaseHash = (phaseHash ^ (phaseHash >>> 33)) * 0xff51afd7ed558ccdL;
            phaseHash = (phaseHash ^ (phaseHash >>> 33)) * 0xc4ceb9fe1a85ec53L;
            phaseHash ^= phaseHash >>> 33;
            orbitalPhaseRadians = (phaseHash >>> 11) * 0x1.0p-53 * 2 * Math.PI;
        }
        if (!Double.isFinite(orbitalPhaseRadians)) throw new IllegalArgumentException("Station orbital phase must be finite");
        if (parkingAltitudeKm != null && (!Double.isFinite(parkingAltitudeKm) || parkingAltitudeKm <= 0))
            throw new IllegalArgumentException("Parking altitude must be finite and above the surface");
        modules = modules == null ? List.of() : List.copyOf(modules);
        storedCargoKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(storedCargoKg);
        populations = populations == null ? List.of() : List.copyOf(populations);
        storedOreInventory = storedOreInventory == null ? OreInventory.empty() : storedOreInventory;
        storedFuelKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(storedFuelKg);
        fuelPreservation = fuelPreservation == null ? CargoPreservationState.empty() : fuelPreservation;
        structuralMaterialId = structuralMaterialId == null ? "" : structuralMaterialId.trim();
        constructionMaterialSourcesKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(constructionMaterialSourcesKg);
        cabinAtmosphereByProfile = cabinAtmosphereByProfile == null ? Map.of() : Map.copyOf(cabinAtmosphereByProfile);
        if (constructionMaterialSourcesKg.entrySet().stream().anyMatch(entry -> entry.getKey() == null
                || entry.getKey().isBlank() || entry.getValue() == null
                || !Double.isFinite(entry.getValue()) || entry.getValue() < 0))
            throw new IllegalArgumentException("Invalid station construction material receipt");
        if (cabinAtmosphereByProfile.entrySet().stream().anyMatch(entry -> entry.getKey() == null
                || entry.getKey().isBlank() || entry.getValue() == null))
            throw new IllegalArgumentException("Invalid station cabin atmosphere inventory");
        if (storedFuelKg.entrySet().stream().anyMatch(entry -> entry.getKey() == null || entry.getKey().isBlank()
                || entry.getValue() == null || !Double.isFinite(entry.getValue()) || entry.getValue() < 0)
                || storedFuelMassKg(storedFuelKg) > fuelStorageCapacityKg(modules) + 1e-6)
            throw new IllegalArgumentException("Station fuel storage exceeds its capacity");
        for (var lot : storedOreInventory.lots())
            if (lot.massKg() > storedCargoKg.getOrDefault(lot.materialId(), 0.0) + 1e-6)
                throw new IllegalArgumentException("Assayed station ore exceeds its stored cargo");
    }

    public OrbitalStation(String id, String name, String systemId, String planetOrbitId,
                          String ownerEntityId, String ownershipType, int totalSlots,
                          List<StationModule> modules, Map<String, Double> storedCargoKg,
                          double currentPowerGenerationKw, double currentPowerDemandKw,
                          double currentShieldHealth, double maxShieldHealth,
                          double currentHullHealth, double maxHullHealth,
                          String armorMaterialId, double armorThicknessCm, boolean isOperational,
                          List<Population> populations, Double parkingAltitudeKm, Double orbitalPhaseRadians,
                          OreInventory storedOreInventory, Map<String, Double> storedFuelKg,
                          CargoPreservationState fuelPreservation, String structuralMaterialId,
                          Map<String, Double> constructionMaterialSourcesKg) {
        this(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots, modules, storedCargoKg,
                currentPowerGenerationKw, currentPowerDemandKw, currentShieldHealth, maxShieldHealth,
                currentHullHealth, maxHullHealth, armorMaterialId, armorThicknessCm, isOperational, populations,
                parkingAltitudeKm, orbitalPhaseRadians, storedOreInventory, storedFuelKg, fuelPreservation,
                structuralMaterialId, constructionMaterialSourcesKg, Map.of());
    }

    public OrbitalStation(String id, String name, String systemId, String planetOrbitId,
                          String ownerEntityId, String ownershipType, int totalSlots,
                          List<StationModule> modules, Map<String, Double> storedCargoKg,
                          double currentPowerGenerationKw, double currentPowerDemandKw,
                          double currentShieldHealth, double maxShieldHealth,
                          double currentHullHealth, double maxHullHealth,
                          String armorMaterialId, double armorThicknessCm, boolean isOperational,
                          List<Population> populations, Double parkingAltitudeKm, Double orbitalPhaseRadians,
                          OreInventory storedOreInventory, Map<String, Double> storedFuelKg,
                          CargoPreservationState fuelPreservation, String structuralMaterialId) {
        this(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots, modules, storedCargoKg,
                currentPowerGenerationKw, currentPowerDemandKw, currentShieldHealth, maxShieldHealth,
                currentHullHealth, maxHullHealth, armorMaterialId, armorThicknessCm, isOperational, populations,
                parkingAltitudeKm, orbitalPhaseRadians, storedOreInventory, storedFuelKg, fuelPreservation,
                structuralMaterialId, Map.of());
    }

    public OrbitalStation(String id, String name, String systemId, String planetOrbitId,
                          String ownerEntityId, String ownershipType, int totalSlots,
                          List<StationModule> modules, Map<String, Double> storedCargoKg,
                          double currentPowerGenerationKw, double currentPowerDemandKw,
                          double currentShieldHealth, double maxShieldHealth,
                          double currentHullHealth, double maxHullHealth,
                          String armorMaterialId, double armorThicknessCm, boolean isOperational,
                          List<Population> populations, Double parkingAltitudeKm, Double orbitalPhaseRadians,
                          OreInventory storedOreInventory, Map<String, Double> storedFuelKg,
                          CargoPreservationState fuelPreservation) {
        this(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots, modules, storedCargoKg,
                currentPowerGenerationKw, currentPowerDemandKw, currentShieldHealth, maxShieldHealth,
                currentHullHealth, maxHullHealth, armorMaterialId, armorThicknessCm, isOperational, populations,
                parkingAltitudeKm, orbitalPhaseRadians, storedOreInventory, storedFuelKg, fuelPreservation,
                "");
    }

    public OrbitalStation(String id, String name, String systemId, String planetOrbitId,
                          String ownerEntityId, String ownershipType, int totalSlots,
                          List<StationModule> modules, Map<String, Double> storedCargoKg,
                          double currentPowerGenerationKw, double currentPowerDemandKw,
                          double currentShieldHealth, double maxShieldHealth,
                          double currentHullHealth, double maxHullHealth,
                          String armorMaterialId, double armorThicknessCm, boolean isOperational,
                          List<Population> populations, Double parkingAltitudeKm, Double orbitalPhaseRadians,
                          OreInventory storedOreInventory, Map<String, Double> storedFuelKg) {
        this(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots, modules, storedCargoKg,
                currentPowerGenerationKw, currentPowerDemandKw, currentShieldHealth, maxShieldHealth,
                currentHullHealth, maxHullHealth, armorMaterialId, armorThicknessCm, isOperational,
                populations, parkingAltitudeKm, orbitalPhaseRadians, storedOreInventory, storedFuelKg,
                CargoPreservationState.empty());
    }

    public OrbitalStation(String id, String name, String systemId, String planetOrbitId,
                          String ownerEntityId, String ownershipType, int totalSlots,
                          List<StationModule> modules, Map<String, Double> storedCargoKg,
                          double currentPowerGenerationKw, double currentPowerDemandKw,
                          double currentShieldHealth, double maxShieldHealth,
                          double currentHullHealth, double maxHullHealth,
                          String armorMaterialId, double armorThicknessCm, boolean isOperational,
                          List<Population> populations, Double parkingAltitudeKm, Double orbitalPhaseRadians,
                          OreInventory storedOreInventory) {
        this(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots, modules, storedCargoKg,
                currentPowerGenerationKw, currentPowerDemandKw, currentShieldHealth, maxShieldHealth,
                currentHullHealth, maxHullHealth, armorMaterialId, armorThicknessCm, isOperational,
                populations, parkingAltitudeKm, orbitalPhaseRadians, storedOreInventory, Map.of());
    }

    public OrbitalStation(String id, String name, String systemId, String planetOrbitId,
                          String ownerEntityId, String ownershipType, int totalSlots,
                          List<StationModule> modules, Map<String, Double> storedCargoKg,
                          double currentPowerGenerationKw, double currentPowerDemandKw,
                          double currentShieldHealth, double maxShieldHealth,
                          double currentHullHealth, double maxHullHealth,
                          String armorMaterialId, double armorThicknessCm, boolean isOperational,
                          List<Population> populations, Double parkingAltitudeKm, Double orbitalPhaseRadians) {
        this(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots,
                modules, storedCargoKg, currentPowerGenerationKw, currentPowerDemandKw,
                currentShieldHealth, maxShieldHealth, currentHullHealth, maxHullHealth,
                armorMaterialId, armorThicknessCm, isOperational, populations, parkingAltitudeKm,
                orbitalPhaseRadians, OreInventory.empty(), Map.of());
    }

    public OrbitalStation(String id, String name, String systemId, String planetOrbitId,
                          String ownerEntityId, String ownershipType, int totalSlots,
                          List<StationModule> modules, Map<String, Double> storedCargoKg,
                          double currentPowerGenerationKw, double currentPowerDemandKw,
                          double currentShieldHealth, double maxShieldHealth,
                          double currentHullHealth, double maxHullHealth,
                          String armorMaterialId, double armorThicknessCm, boolean isOperational) {
        this(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots,
                modules, storedCargoKg, currentPowerGenerationKw, currentPowerDemandKw,
                currentShieldHealth, maxShieldHealth, currentHullHealth, maxHullHealth,
                armorMaterialId, armorThicknessCm, isOperational, List.of(), null, null, OreInventory.empty(), Map.of());
    }

    public OrbitalStation(String id, String name, String systemId, String planetOrbitId, String ownerEntityId,
                         String ownershipType, int totalSlots, List<StationModule> modules, Map<String, Double> storedCargoKg,
                         double currentPowerGenerationKw, double currentPowerDemandKw, double currentShieldHealth,
                         double maxShieldHealth, double currentHullHealth, double maxHullHealth, String armorMaterialId,
                         double armorThicknessCm, boolean isOperational, List<Population> populations) {
        this(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots, modules, storedCargoKg,
                currentPowerGenerationKw, currentPowerDemandKw, currentShieldHealth, maxShieldHealth,
                currentHullHealth, maxHullHealth, armorMaterialId, armorThicknessCm, isOperational,
                populations, null, null, OreInventory.empty(), Map.of());
    }

    public double effectiveParkingAltitudeKm() { return parkingAltitudeKm == null ? 500 : parkingAltitudeKm; }

    public double armorRating() {
        return com.spaceconquest.engine.ArmorRating.calculate(armorMaterialId, armorThicknessCm);
    }

    public OrbitalStation(String id, String name, String systemId, String planetOrbitId, String ownerEntityId,
                         String ownershipType, int totalSlots, List<StationModule> modules, Map<String, Double> storedCargoKg,
                         double currentPowerGenerationKw, double currentPowerDemandKw, double currentShieldHealth,
                         double maxShieldHealth, double currentHullHealth, double maxHullHealth, String armorMaterialId,
                         double armorThicknessCm, boolean isOperational, List<Population> populations, Double parkingAltitudeKm) {
        this(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots, modules, storedCargoKg,
                currentPowerGenerationKw, currentPowerDemandKw, currentShieldHealth, maxShieldHealth,
                currentHullHealth, maxHullHealth, armorMaterialId, armorThicknessCm, isOperational,
                populations, parkingAltitudeKm, null, OreInventory.empty(), Map.of());
    }

    public OrbitalStation withOrbitalPhaseRadians(double phase) {
        return new OrbitalStation(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots,
                modules, storedCargoKg, currentPowerGenerationKw, currentPowerDemandKw, currentShieldHealth,
                maxShieldHealth, currentHullHealth, maxHullHealth, armorMaterialId, armorThicknessCm,
                isOperational, populations, parkingAltitudeKm, phase, storedOreInventory, storedFuelKg, fuelPreservation, structuralMaterialId, constructionMaterialSourcesKg, cabinAtmosphereByProfile);
    }

    public OrbitalStation withParkingAltitudeKm(Double altitude) {
        return new OrbitalStation(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots,
                modules, storedCargoKg, currentPowerGenerationKw, currentPowerDemandKw, currentShieldHealth,
                maxShieldHealth, currentHullHealth, maxHullHealth, armorMaterialId, armorThicknessCm,
                isOperational, populations, altitude, orbitalPhaseRadians, storedOreInventory, storedFuelKg, fuelPreservation, structuralMaterialId, constructionMaterialSourcesKg, cabinAtmosphereByProfile);
    }

    public OrbitalStation withPopulations(List<Population> value) {
        return new OrbitalStation(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType,
                totalSlots, modules, storedCargoKg, currentPowerGenerationKw, currentPowerDemandKw,
                currentShieldHealth, maxShieldHealth, currentHullHealth, maxHullHealth,
                armorMaterialId, armorThicknessCm, isOperational, value, parkingAltitudeKm, orbitalPhaseRadians,
                storedOreInventory, storedFuelKg, fuelPreservation, structuralMaterialId, constructionMaterialSourcesKg, cabinAtmosphereByProfile);
    }

    public OrbitalStation withCabinAtmosphereByProfile(
            Map<String, com.spaceconquest.engine.ship.CabinAtmosphereState> value) {
        return new OrbitalStation(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots,
                modules, storedCargoKg, currentPowerGenerationKw, currentPowerDemandKw, currentShieldHealth,
                maxShieldHealth, currentHullHealth, maxHullHealth, armorMaterialId, armorThicknessCm,
                isOperational, populations, parkingAltitudeKm, orbitalPhaseRadians, storedOreInventory,
                storedFuelKg, fuelPreservation, structuralMaterialId, constructionMaterialSourcesKg,
                value);
    }

    public OrbitalStation withCombatState(double hullHealth, double shieldHealth, Map<String, Double> cargo,
                                          List<StationModule> updatedModules) {
        double hull = Math.clamp(hullHealth, 0, maxHullHealth);
        double shields = Math.clamp(shieldHealth, 0, maxShieldHealth);
        return new OrbitalStation(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType,
                totalSlots, updatedModules, cargo, currentPowerGenerationKw, currentPowerDemandKw,
                shields, maxShieldHealth, hull, maxHullHealth, armorMaterialId, armorThicknessCm,
                isOperational && hull > 0, populations, parkingAltitudeKm, orbitalPhaseRadians,
                storedOreInventory.aligned(cargo), storedFuelKg, fuelPreservation, structuralMaterialId, constructionMaterialSourcesKg, cabinAtmosphereByProfile);
    }

    public double cargoCapacityKg() {
        return modules.stream().filter(StationModule::isOnline).mapToDouble(StationModule::cargoCapacityKg).sum();
    }

    public double marketStorageCapacityKg() {
        return modules.stream().filter(module -> module.isOnline()
                        && StationModule.TYPE_STORAGE.equalsIgnoreCase(module.type()))
                .mapToDouble(StationModule::cargoCapacityKg).sum();
    }

    public double fuelStorageCapacityKg() { return fuelStorageCapacityKg(modules); }

    public double storedFuelMassKg() { return storedFuelMassKg(storedFuelKg); }

    public double remainingFuelStorageKg() { return Math.max(0, fuelStorageCapacityKg() - storedFuelMassKg()); }

    public OrbitalStation addFuel(Map<String, Double> incoming) {
        var updated = new java.util.HashMap<>(storedFuelKg);
        incoming.forEach((material, amount) -> updated.merge(material, amount, Double::sum));
        return withFuelStorage(updated);
    }

    public OrbitalStation removeFuel(Map<String, Double> outgoing) {
        var updated = new java.util.HashMap<>(storedFuelKg);
        outgoing.forEach((material, amount) -> {
            double remaining = updated.getOrDefault(material, 0.0) - amount;
            if (remaining <= 1e-9) updated.remove(material); else updated.put(material, remaining);
        });
        return withFuelStorage(updated);
    }

    public double storedCargoMassKg() {
        return storedCargoKg.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    public double remainingCargoCapacityKg() { return Math.max(0, cargoCapacityKg() - storedCargoMassKg()); }

    public OrbitalStation withCargo(Map<String, Double> cargo) {
        return new OrbitalStation(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots,
                modules, cargo, currentPowerGenerationKw, currentPowerDemandKw, currentShieldHealth,
                maxShieldHealth, currentHullHealth, maxHullHealth, armorMaterialId, armorThicknessCm,
                isOperational, populations, parkingAltitudeKm, orbitalPhaseRadians,
                storedOreInventory.adjusted(storedCargoKg, cargo), storedFuelKg, fuelPreservation,
                structuralMaterialId, constructionMaterialSourcesKg, cabinAtmosphereByProfile);
    }

    public OrbitalStation withCargoAndOre(Map<String, Double> cargo, OreInventory incomingOre) {
        OreInventory ore = storedOreInventory.adjusted(storedCargoKg, cargo)
                .plus(incomingOre == null ? OreInventory.empty() : incomingOre)
                .aligned(cargo);
        return new OrbitalStation(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots,
                modules, cargo, currentPowerGenerationKw, currentPowerDemandKw, currentShieldHealth,
                maxShieldHealth, currentHullHealth, maxHullHealth, armorMaterialId, armorThicknessCm,
                isOperational, populations, parkingAltitudeKm, orbitalPhaseRadians, ore, storedFuelKg, fuelPreservation, structuralMaterialId, constructionMaterialSourcesKg, cabinAtmosphereByProfile);
    }

    public OrbitalStation addOre(OreInventory incoming) {
        var cargo = new java.util.HashMap<>(storedCargoKg);
        incoming.lots().forEach(lot -> cargo.merge(lot.materialId(), lot.massKg(), Double::sum));
        return withOreStorage(cargo, storedOreInventory.plus(incoming));
    }

    public OrbitalStation removeCargo(String materialId, double quantityKg) {
        if (materialId == null || materialId.isBlank())
            throw new IllegalArgumentException("Invalid station cargo withdrawal");
        double available = storedCargoKg.getOrDefault(materialId, 0.0);
        if (!Double.isFinite(quantityKg) || quantityKg <= 0
                || quantityKg > available + 1e-6)
            throw new IllegalArgumentException("Invalid station cargo withdrawal");
        var cargo = new java.util.HashMap<>(storedCargoKg);
        double remaining = Math.max(0, available - quantityKg);
        if (remaining <= 1e-6) cargo.remove(materialId); else cargo.put(materialId, remaining);
        var ore = storedOreInventory.remove(materialId, Math.min(quantityKg, available), available).aligned(cargo);
        return withOreStorage(cargo, ore);
    }

    public OrbitalStation removeOre(String materialId, double quantityKg) {
        double available = storedOreInventory.massKg(materialId);
        if (!Double.isFinite(quantityKg) || quantityKg <= 0 || quantityKg > available + 1e-6)
            throw new IllegalArgumentException("Invalid station ore withdrawal");
        var cargo = new java.util.HashMap<>(storedCargoKg);
        double remaining = cargo.getOrDefault(materialId, 0.0) - quantityKg;
        if (remaining <= 1e-6) cargo.remove(materialId); else cargo.put(materialId, remaining);
        return withOreStorage(cargo, storedOreInventory.remove(materialId, quantityKg, available));
    }

    private OrbitalStation withOreStorage(Map<String, Double> cargo, OreInventory ore) {
        return new OrbitalStation(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots,
                modules, cargo, currentPowerGenerationKw, currentPowerDemandKw, currentShieldHealth,
                maxShieldHealth, currentHullHealth, maxHullHealth, armorMaterialId, armorThicknessCm,
                isOperational, populations, parkingAltitudeKm, orbitalPhaseRadians, ore, storedFuelKg, fuelPreservation, structuralMaterialId, constructionMaterialSourcesKg, cabinAtmosphereByProfile);
    }

    private OrbitalStation withFuelStorage(Map<String, Double> fuel) {
        return new OrbitalStation(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots,
                modules, storedCargoKg, currentPowerGenerationKw, currentPowerDemandKw, currentShieldHealth,
                maxShieldHealth, currentHullHealth, maxHullHealth, armorMaterialId, armorThicknessCm,
                isOperational, populations, parkingAltitudeKm, orbitalPhaseRadians, storedOreInventory, fuel, fuelPreservation, structuralMaterialId, constructionMaterialSourcesKg, cabinAtmosphereByProfile);
    }

    public OrbitalStation withFuelPreservation(Map<String, Double> fuel, CargoPreservationState preservation) {
        return new OrbitalStation(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots,
                modules, storedCargoKg, currentPowerGenerationKw, currentPowerDemandKw, currentShieldHealth,
                maxShieldHealth, currentHullHealth, maxHullHealth, armorMaterialId, armorThicknessCm,
                isOperational, populations, parkingAltitudeKm, orbitalPhaseRadians, storedOreInventory, fuel,
                preservation, structuralMaterialId, constructionMaterialSourcesKg, cabinAtmosphereByProfile);
    }

    private static double fuelStorageCapacityKg(List<StationModule> modules) {
        return modules.stream().mapToDouble(StationModule::fuelStorageCapacityKg).sum();
    }

    private static double storedFuelMassKg(Map<String, Double> fuel) {
        return fuel.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    public int getAllocatedSlots() {
        return modules.stream().mapToInt(StationModule::slotSize).sum();
    }

    public boolean hasAvailableSlots(int requiredSlots) {
        return getAllocatedSlots() + requiredSlots <= totalSlots;
    }

    public OrbitalStation withExpandedFrame(int expandedSlots, double addedHullHealth) {
        return withExpandedFrame(expandedSlots, addedHullHealth, Map.of());
    }

    public OrbitalStation withExpandedFrame(int expandedSlots, double addedHullHealth,
            Map<String, Double> addedMaterialSourcesKg) {
        if (expandedSlots <= totalSlots || !Double.isFinite(addedHullHealth) || addedHullHealth <= 0)
            throw new IllegalArgumentException("Station frame expansion must add slots and hull capacity");
        double hullRatio = maxHullHealth <= 0 ? 1.0 : Math.clamp(currentHullHealth / maxHullHealth, 0.0, 1.0);
        double expandedMaxHull = maxHullHealth + addedHullHealth;
        double expandedCurrentHull = currentHullHealth + addedHullHealth * hullRatio;
        var sources = new java.util.HashMap<>(constructionMaterialSourcesKg);
        addedMaterialSourcesKg.forEach((material, kg) -> sources.merge(material, kg, Double::sum));
        return new OrbitalStation(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, expandedSlots,
                modules, storedCargoKg, currentPowerGenerationKw, currentPowerDemandKw, currentShieldHealth,
                maxShieldHealth, expandedCurrentHull, expandedMaxHull, armorMaterialId, armorThicknessCm,
                isOperational, populations, parkingAltitudeKm, orbitalPhaseRadians, storedOreInventory,
                storedFuelKg, fuelPreservation, structuralMaterialId, sources, cabinAtmosphereByProfile);
    }

    public OrbitalStation withConstructionMaterialSources(Map<String, Double> materialSourcesKg) {
        return new OrbitalStation(id, name, systemId, planetOrbitId, ownerEntityId, ownershipType, totalSlots,
                modules, storedCargoKg, currentPowerGenerationKw, currentPowerDemandKw, currentShieldHealth,
                maxShieldHealth, currentHullHealth, maxHullHealth, armorMaterialId, armorThicknessCm,
                isOperational, populations, parkingAltitudeKm, orbitalPhaseRadians, storedOreInventory,
                storedFuelKg, fuelPreservation, structuralMaterialId, materialSourcesKg, cabinAtmosphereByProfile);
    }

    public boolean hasModuleType(String type) {
        return modules.stream().anyMatch(m -> m.isOnline() && m.type().equalsIgnoreCase(type));
    }

    public long habitationCapacity() {
        return habitationCapacityByAtmosphereProfile().values().stream().mapToLong(Long::longValue).sum();
    }

    /** Resident capacity grouped by the atmospheric profile declared by habitation and life-support modules. */
    public Map<String, Long> habitationCapacityByAtmosphereProfile() {
        var habitat = new java.util.TreeMap<String, Long>();
        var lifeSupport = new java.util.HashMap<String, Long>();
        for (StationModule module : modules) {
            String profile = module.habitationAtmosphereProfileId();
            if (profile.isBlank()) continue;
            if (StationModule.TYPE_HABITATION.equalsIgnoreCase(module.type()))
                habitat.merge(profile, module.habitationCapacityResidents() > 0
                        ? module.habitationCapacityResidents() : Math.max(0, module.slotSize()) * 100L,
                        Math::addExact);
            if (module.isOnline() && StationModule.TYPE_LIFE_SUPPORT.equalsIgnoreCase(module.type()))
                lifeSupport.merge(profile, module.habitationSupportCapacity(), Math::addExact);
        }
        habitat.replaceAll((profile, capacity) -> Math.min(capacity, lifeSupport.getOrDefault(profile, 0L)));
        habitat.values().removeIf(capacity -> capacity <= 0);
        return Map.copyOf(habitat);
    }

    public double ratedFoodProductionCapacityKgPerDay() {
        return modules.stream().filter(module -> module.isOnline()
                && StationModule.TYPE_HYDROPONIC_FOOD.equalsIgnoreCase(module.type()))
                .mapToDouble(StationModule::foodProductionCapacityKgPerDay).sum();
    }

    public long residentCount() {
        return populations.stream().mapToLong(Population::totalCount).sum();
    }
}
