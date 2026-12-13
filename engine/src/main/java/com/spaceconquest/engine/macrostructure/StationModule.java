package com.spaceconquest.engine.macrostructure;

import java.util.Map;

/**
 * Represents a specialized functional module installed on an orbital space station.
 *
 * @param id                    unique module identifier
 * @param name                  display name of the module
 * @param type                  module classification type
 * @param slotSize              internal starframe slots consumed
 * @param dryMassKg             structural dry mass in kilograms
 * @param powerDrawKw           turn-based electrical power draw in kW
 * @param powerOutputKw         turn-based electrical power generation in kW
 * @param materialInputs        turn-based resource consumption in kg
 * @param workforceProfessionId required workforce profession
 * @param requiredWorkers       number of personnel needed for full operation
 * @param isOnline              true if module is active and receiving power
 * @param productionApplicationId researched industrial recipe operated by this module, if any
 * @param constructionApplicationIds applications used to unlock or construct this module
 * @param powerStorageChargeKw  maximum electrical charging rate for storage, in kilowatts
 * @param powerStorageDischargeKw maximum electrical discharge rate for storage, in kilowatts
 */
public record StationModule(
        String id,
        String name,
        String type,
        int slotSize,
        double dryMassKg,
        double powerDrawKw,
        double powerOutputKw,
        double powerStorageCapacityKwh,
        Map<String, Double> materialInputs,
        String workforceProfessionId,
        int requiredWorkers,
        boolean isOnline,
        int paidWorkers,
        double dailyWageCostsCredits,
        double cargoCapacityKg,
        double fuelStorageCapacityKg,
        long habitationSupportCapacity,
        double foodProductionCapacityKgPerDay,
        int cultivationFacilityCapacitySlots,
        OrbitalResourceRecovery resourceRecovery,
        com.spaceconquest.engine.ship.ShipModule combatModule,
        com.spaceconquest.engine.ship.ShipModuleDamage combatDamage,
        String powerFuelMaterialId,
        double powerFuelKgPerDay,
        String productionApplicationId,
        double powerStorageChargeKw,
        double powerStorageDischargeKw,
        String powerOutputMaterialGradeFamilyId,
        Map<Integer, Double> powerOutputKwByMaterialGrade,
        Map<String, Map<Integer, Double>> installedMaterialGradeMassKg,
        Map<String, Double> installedMaterialSourcesKg,
        java.util.List<String> constructionApplicationIds,
        int productionSophistication,
        int productionSize,
        String habitationAtmosphereProfileId,
        long habitationCapacityResidents,
        int shipBerthCapacitySlots,
        StationServiceRates serviceRates
) {
    public static final String TYPE_CONTROL = "CONTROL";
    public static final String TYPE_HABITATION = "HABITATION";
    public static final String TYPE_LIFE_SUPPORT = "LIFE_SUPPORT";
    public static final String TYPE_POWER = "POWER";
    public static final String TYPE_SOLAR_ARRAY = "SOLAR_ARRAY";
    public static final String TYPE_STORAGE = "STORAGE";
    public static final String TYPE_FUEL_STORAGE = "FUEL_STORAGE";
    public static final String TYPE_COMMERCE = "COMMERCE";
    public static final String TYPE_LOGISTICS = "LOGISTICS";
    public static final String TYPE_DOCKING_PORT = "DOCKING_PORT";
    public static final String TYPE_CIVILIAN_HANGAR = "CIVILIAN_HANGAR";
    public static final String TYPE_MILITARY_HANGAR = "MILITARY_HANGAR";
    public static final String TYPE_REPAIR_WORKSHOP = "REPAIR_WORKSHOP";
    public static final String TYPE_RESUPPLY_DEPOT = "RESUPPLY_DEPOT";
    public static final String TYPE_STRIKE_WING = "STRIKE_WING";
    public static final String TYPE_HYDROPONIC_FOOD = "HYDROPONIC_FOOD";
    public static final String TYPE_LITHOTROPHIC_MINERAL = "LITHOTROPHIC_MINERAL";
    public static final String TYPE_GASEOUS_FEED = "GASEOUS_FEED";
    public static final String TYPE_BIOREACTOR_TISSUE = "BIOREACTOR_TISSUE";
    public static final String TYPE_METALLURGY_FOUNDRY = "METALLURGY_FOUNDRY";
    public static final String TYPE_CHEMICAL_GAS_PROCESSING = "CHEMICAL_GAS_PROCESSING";
    public static final String TYPE_CONSUMER_GOODS_FACTORY = "CONSUMER_GOODS_FACTORY";
    public static final String TYPE_COMPONENT_ASSEMBLY = "COMPONENT_ASSEMBLY";
    public static final String TYPE_ORBITAL_FACTORY = "ORBITAL_FACTORY";
    public static final String TYPE_ORBITAL_GAS_RECLAMATION = "ORBITAL_GAS_RECLAMATION";
    public static final String TYPE_WEAPON_FOUNDRY = "WEAPON_FOUNDRY";
    public static final String TYPE_ENERGY_WEAPON_LAB = "ENERGY_WEAPON_LAB";
    public static final String TYPE_SHIPYARD_GRID = "SHIPYARD_GRID";
    public static final String TYPE_CAPITAL_SLIPWAY = "CAPITAL_SLIPWAY";
    public static final String TYPE_THEORETICAL_PHYSICS_LAB = "THEORETICAL_PHYSICS_LAB";
    public static final String TYPE_MATERIAL_SCIENCE_LAB = "MATERIAL_SCIENCE_LAB";
    public static final String TYPE_XENOBIOLOGY_LAB = "XENOBIOLOGY_LAB";
    public static final String TYPE_SHIELD_GENERATOR = "SHIELD_GENERATOR";
    public static final String TYPE_DEFENSIVE_PLATFORM = "DEFENSIVE_PLATFORM";
    public static final String TYPE_HEAVY_ORBITAL_BATTERY = "HEAVY_ORBITAL_BATTERY";

    public StationModule(String id, String name, String type, int slotSize, double dryMassKg,
            double powerDrawKw, double powerOutputKw, double powerStorageCapacityKwh,
            Map<String, Double> materialInputs, String workforceProfessionId, int requiredWorkers,
            boolean isOnline, int paidWorkers, double dailyWageCostsCredits, double cargoCapacityKg,
            double fuelStorageCapacityKg, long habitationSupportCapacity,
            double foodProductionCapacityKgPerDay, int cultivationFacilityCapacitySlots,
            OrbitalResourceRecovery resourceRecovery, com.spaceconquest.engine.ship.ShipModule combatModule,
            com.spaceconquest.engine.ship.ShipModuleDamage combatDamage, String powerFuelMaterialId,
            double powerFuelKgPerDay, String productionApplicationId, double powerStorageChargeKw,
            double powerStorageDischargeKw, String powerOutputMaterialGradeFamilyId,
            Map<Integer, Double> powerOutputKwByMaterialGrade,
            Map<String, Map<Integer, Double>> installedMaterialGradeMassKg,
            Map<String, Double> installedMaterialSourcesKg, java.util.List<String> constructionApplicationIds,
            int productionSophistication, int productionSize, String habitationAtmosphereProfileId,
            long habitationCapacityResidents, int shipBerthCapacitySlots) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, powerStorageCapacityKwh,
                materialInputs, workforceProfessionId, requiredWorkers, isOnline, paidWorkers,
                dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg, habitationSupportCapacity,
                foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots, resourceRecovery, combatModule,
                combatDamage, powerFuelMaterialId, powerFuelKgPerDay, productionApplicationId,
                powerStorageChargeKw, powerStorageDischargeKw, powerOutputMaterialGradeFamilyId,
                powerOutputKwByMaterialGrade, installedMaterialGradeMassKg, installedMaterialSourcesKg,
                constructionApplicationIds, productionSophistication, productionSize,
                habitationAtmosphereProfileId, habitationCapacityResidents, shipBerthCapacitySlots,
                StationServiceRates.none());
    }

    public StationModule {
        dryMassKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(dryMassKg);
        powerDrawKw = com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(powerDrawKw);
        powerOutputKw = com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(powerOutputKw);
        cargoCapacityKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(cargoCapacityKg);
        fuelStorageCapacityKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(fuelStorageCapacityKg);
        foodProductionCapacityKgPerDay = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(foodProductionCapacityKgPerDay);
        powerFuelKgPerDay = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(powerFuelKgPerDay);
        powerStorageChargeKw = com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(powerStorageChargeKw);
        powerStorageDischargeKw = com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(powerStorageDischargeKw);
        serviceRates = serviceRates == null ? StationServiceRates.none() : serviceRates;
        if (shipBerthCapacitySlots < 0
                || shipBerthCapacitySlots > 0 && !TYPE_CIVILIAN_HANGAR.equalsIgnoreCase(type)
                && !TYPE_MILITARY_HANGAR.equalsIgnoreCase(type))
            throw new IllegalArgumentException("Invalid hangar ship-fit capacity");
        materialInputs = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(materialInputs);
        combatDamage = combatDamage == null ? com.spaceconquest.engine.ship.ShipModuleDamage.empty() : combatDamage;
        paidWorkers = Math.max(0, paidWorkers);
        dailyWageCostsCredits = Double.isFinite(dailyWageCostsCredits)
                ? Math.max(0.0, dailyWageCostsCredits) : 0.0;
        if (!Double.isFinite(cargoCapacityKg) || cargoCapacityKg < 0
                || !Double.isFinite(fuelStorageCapacityKg) || fuelStorageCapacityKg < 0
                || !Double.isFinite(powerStorageCapacityKwh) || powerStorageCapacityKwh < 0
                || !Double.isFinite(powerStorageChargeKw) || powerStorageChargeKw < 0
                || !Double.isFinite(powerStorageDischargeKw) || powerStorageDischargeKw < 0
                || !Double.isFinite(powerFuelKgPerDay) || powerFuelKgPerDay < 0
                || habitationSupportCapacity < 0
                || !Double.isFinite(foodProductionCapacityKgPerDay) || foodProductionCapacityKgPerDay < 0
                || cultivationFacilityCapacitySlots < 0)
            throw new IllegalArgumentException("Invalid station module capacity");
        if ((powerStorageChargeKw > 0 || powerStorageDischargeKw > 0) && powerStorageCapacityKwh <= 0)
            throw new IllegalArgumentException("Battery charge and discharge rates require storage capacity");
        powerFuelMaterialId = powerFuelMaterialId == null || powerFuelMaterialId.isBlank()
                ? null : powerFuelMaterialId;
        productionApplicationId = productionApplicationId == null || productionApplicationId.isBlank()
                ? null : productionApplicationId;
        productionSophistication = productionApplicationId == null ? 0 : Math.max(1, productionSophistication);
        productionSize = productionApplicationId == null ? 1 : Math.max(1, productionSize);
        if (productionSophistication > 10 || productionSize > 10)
            throw new IllegalArgumentException("Invalid orbital factory generation or size");
        powerOutputMaterialGradeFamilyId = powerOutputMaterialGradeFamilyId == null
                || powerOutputMaterialGradeFamilyId.isBlank() ? null : powerOutputMaterialGradeFamilyId;
        powerOutputKwByMaterialGrade = powerOutputKwByMaterialGrade == null ? Map.of()
                : powerOutputKwByMaterialGrade.entrySet().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                Map.Entry::getKey, entry -> com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(entry.getValue())));
        var gradeMasses = new java.util.HashMap<String, Map<Integer, Double>>();
        if (installedMaterialGradeMassKg != null) installedMaterialGradeMassKg.forEach((family, grades) ->
                gradeMasses.put(family, grades.entrySet().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                        Map.Entry::getKey, entry -> com.spaceconquest.engine.PhysicalUnitRounding
                                .kilograms(entry.getValue())))));
        installedMaterialGradeMassKg = Map.copyOf(gradeMasses);
        installedMaterialSourcesKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(installedMaterialSourcesKg);
        constructionApplicationIds = constructionApplicationIds == null ? java.util.List.of()
                : constructionApplicationIds.stream().filter(value -> value != null && !value.isBlank()).distinct().toList();
        habitationAtmosphereProfileId = habitationAtmosphereProfileId == null
                ? "" : habitationAtmosphereProfileId.trim();
        if (habitationCapacityResidents < 0 || habitationCapacityResidents > 0
                && (!TYPE_HABITATION.equalsIgnoreCase(type) || habitationAtmosphereProfileId.isBlank()))
            throw new IllegalArgumentException("Invalid station habitation capacity");
        if (!habitationAtmosphereProfileId.isBlank() && !TYPE_HABITATION.equalsIgnoreCase(type)
                && !TYPE_LIFE_SUPPORT.equalsIgnoreCase(type))
            throw new IllegalArgumentException("Atmosphere profiles require habitation or life-support modules");
        if ((powerFuelMaterialId == null) != (powerFuelKgPerDay == 0))
            throw new IllegalArgumentException("Power fuel material and consumption must be defined together");
        if (TYPE_MILITARY_HANGAR.equalsIgnoreCase(type) && cargoCapacityKg != 0)
            throw new IllegalArgumentException("Military hangars cannot provide civilian cargo capacity");
        if (TYPE_MILITARY_HANGAR.equalsIgnoreCase(type) && fuelStorageCapacityKg != 0)
            throw new IllegalArgumentException("Military hangars cannot provide civilian fuel storage");
        if (powerOutputKwByMaterialGrade.entrySet().stream().anyMatch(entry -> entry.getKey() < 1
                || !Double.isFinite(entry.getValue()) || entry.getValue() <= 0)
                || (powerOutputMaterialGradeFamilyId == null) != powerOutputKwByMaterialGrade.isEmpty()
                || installedMaterialGradeMassKg.entrySet().stream().anyMatch(entry -> entry.getKey().isBlank()
                || entry.getValue().entrySet().stream().anyMatch(grade -> grade.getKey() < 1
                || !Double.isFinite(grade.getValue()) || grade.getValue() <= 0))
                || installedMaterialSourcesKg.entrySet().stream().anyMatch(entry -> entry.getKey().isBlank()
                || !Double.isFinite(entry.getValue()) || entry.getValue() < 0))
            throw new IllegalArgumentException("Invalid material-grade power capability");
    }

    public StationModule(String id, String name, String type, int slotSize, double dryMassKg,
            double powerDrawKw, double powerOutputKw, double powerStorageCapacityKwh,
            Map<String, Double> materialInputs, String workforceProfessionId, int requiredWorkers,
            boolean isOnline, int paidWorkers, double dailyWageCostsCredits, double cargoCapacityKg,
            double fuelStorageCapacityKg, long habitationSupportCapacity, double foodProductionCapacityKgPerDay,
            int cultivationFacilityCapacitySlots, OrbitalResourceRecovery resourceRecovery,
            com.spaceconquest.engine.ship.ShipModule combatModule,
            com.spaceconquest.engine.ship.ShipModuleDamage combatDamage, String powerFuelMaterialId,
            double powerFuelKgPerDay, String productionApplicationId, double powerStorageChargeKw,
            double powerStorageDischargeKw, String powerOutputMaterialGradeFamilyId,
            Map<Integer, Double> powerOutputKwByMaterialGrade,
            Map<String, Map<Integer, Double>> installedMaterialGradeMassKg,
            Map<String, Double> installedMaterialSourcesKg, java.util.List<String> constructionApplicationIds,
            int productionSophistication, int productionSize, String habitationAtmosphereProfileId,
            long habitationCapacityResidents) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, powerStorageCapacityKwh,
                materialInputs, workforceProfessionId, requiredWorkers, isOnline, paidWorkers,
                dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg, habitationSupportCapacity,
                foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots, resourceRecovery, combatModule,
                combatDamage, powerFuelMaterialId, powerFuelKgPerDay, productionApplicationId,
                powerStorageChargeKw, powerStorageDischargeKw, powerOutputMaterialGradeFamilyId,
                powerOutputKwByMaterialGrade, installedMaterialGradeMassKg, installedMaterialSourcesKg,
                constructionApplicationIds, productionSophistication, productionSize,
                habitationAtmosphereProfileId, habitationCapacityResidents, 0);
    }

    public StationModule(String id, String name, String type, int slotSize, double dryMassKg,
            double powerDrawKw, double powerOutputKw, double powerStorageCapacityKwh,
            Map<String, Double> materialInputs, String workforceProfessionId, int requiredWorkers,
            boolean isOnline, int paidWorkers, double dailyWageCostsCredits, double cargoCapacityKg,
            double fuelStorageCapacityKg, long habitationSupportCapacity, double foodProductionCapacityKgPerDay,
            int cultivationFacilityCapacitySlots, OrbitalResourceRecovery resourceRecovery,
            com.spaceconquest.engine.ship.ShipModule combatModule,
            com.spaceconquest.engine.ship.ShipModuleDamage combatDamage, String powerFuelMaterialId,
            double powerFuelKgPerDay, String productionApplicationId, double powerStorageChargeKw,
            double powerStorageDischargeKw, String powerOutputMaterialGradeFamilyId,
            Map<Integer, Double> powerOutputKwByMaterialGrade,
            Map<String, Map<Integer, Double>> installedMaterialGradeMassKg,
            Map<String, Double> installedMaterialSourcesKg, java.util.List<String> constructionApplicationIds,
            int productionSophistication, int productionSize, String habitationAtmosphereProfileId) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, powerStorageCapacityKwh,
                materialInputs, workforceProfessionId, requiredWorkers, isOnline, paidWorkers,
                dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg, habitationSupportCapacity,
                foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots, resourceRecovery, combatModule,
                combatDamage, powerFuelMaterialId, powerFuelKgPerDay, productionApplicationId,
                powerStorageChargeKw, powerStorageDischargeKw, powerOutputMaterialGradeFamilyId,
                powerOutputKwByMaterialGrade, installedMaterialGradeMassKg, installedMaterialSourcesKg,
                constructionApplicationIds, productionSophistication, productionSize, habitationAtmosphereProfileId, 0);
    }

    public StationModule(String id, String name, String type, int slotSize, double dryMassKg, double powerDrawKw,
            double powerOutputKw, double powerStorageCapacityKwh, Map<String, Double> materialInputs,
            String workforceProfessionId, int requiredWorkers, boolean isOnline, int paidWorkers,
            double dailyWageCostsCredits, double cargoCapacityKg, double fuelStorageCapacityKg,
            long habitationSupportCapacity, double foodProductionCapacityKgPerDay, int cultivationFacilityCapacitySlots,
            OrbitalResourceRecovery resourceRecovery, com.spaceconquest.engine.ship.ShipModule combatModule,
            com.spaceconquest.engine.ship.ShipModuleDamage combatDamage, String powerFuelMaterialId,
            double powerFuelKgPerDay, String productionApplicationId, double powerStorageChargeKw,
            double powerStorageDischargeKw, String powerOutputMaterialGradeFamilyId,
            Map<Integer, Double> powerOutputKwByMaterialGrade,
            Map<String, Map<Integer, Double>> installedMaterialGradeMassKg,
            Map<String, Double> installedMaterialSourcesKg, java.util.List<String> constructionApplicationIds,
            int productionSophistication, int productionSize) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, powerStorageCapacityKwh,
                materialInputs, workforceProfessionId, requiredWorkers, isOnline, paidWorkers,
                dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg, habitationSupportCapacity,
                foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots, resourceRecovery, combatModule,
                combatDamage, powerFuelMaterialId, powerFuelKgPerDay, productionApplicationId,
                powerStorageChargeKw, powerStorageDischargeKw, powerOutputMaterialGradeFamilyId,
                powerOutputKwByMaterialGrade, installedMaterialGradeMassKg, installedMaterialSourcesKg,
                constructionApplicationIds, productionSophistication, productionSize, "");
    }

    public StationModule(String id, String name, String type, int slotSize, double dryMassKg, double powerDrawKw,
            double powerOutputKw, double powerStorageCapacityKwh, Map<String, Double> materialInputs,
            String workforceProfessionId, int requiredWorkers, boolean isOnline, int paidWorkers,
            double dailyWageCostsCredits, double cargoCapacityKg, double fuelStorageCapacityKg,
            long habitationSupportCapacity, double foodProductionCapacityKgPerDay, int cultivationFacilityCapacitySlots,
            OrbitalResourceRecovery resourceRecovery, com.spaceconquest.engine.ship.ShipModule combatModule,
            com.spaceconquest.engine.ship.ShipModuleDamage combatDamage, String powerFuelMaterialId,
            double powerFuelKgPerDay, String productionApplicationId, double powerStorageChargeKw,
            double powerStorageDischargeKw, String powerOutputMaterialGradeFamilyId,
            Map<Integer, Double> powerOutputKwByMaterialGrade,
            Map<String, Map<Integer, Double>> installedMaterialGradeMassKg,
            Map<String, Double> installedMaterialSourcesKg, java.util.List<String> constructionApplicationIds) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, powerStorageCapacityKwh,
                materialInputs, workforceProfessionId, requiredWorkers, isOnline, paidWorkers,
                dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg, habitationSupportCapacity,
                foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots, resourceRecovery, combatModule,
                combatDamage, powerFuelMaterialId, powerFuelKgPerDay, productionApplicationId,
                powerStorageChargeKw, powerStorageDischargeKw, powerOutputMaterialGradeFamilyId,
                powerOutputKwByMaterialGrade, installedMaterialGradeMassKg, installedMaterialSourcesKg,
                constructionApplicationIds, productionApplicationId == null ? 0 : 1, 1);
    }

    public StationModule(String id, String name, String type, int slotSize, double dryMassKg, double powerDrawKw,
            double powerOutputKw, double powerStorageCapacityKwh, Map<String, Double> materialInputs,
            String workforceProfessionId, int requiredWorkers, boolean isOnline, int paidWorkers,
            double dailyWageCostsCredits, double cargoCapacityKg, double fuelStorageCapacityKg,
            long habitationSupportCapacity, double foodProductionCapacityKgPerDay, int cultivationFacilityCapacitySlots,
            OrbitalResourceRecovery resourceRecovery, com.spaceconquest.engine.ship.ShipModule combatModule,
            com.spaceconquest.engine.ship.ShipModuleDamage combatDamage, String powerFuelMaterialId,
            double powerFuelKgPerDay, String productionApplicationId, double powerStorageChargeKw,
            double powerStorageDischargeKw, String powerOutputMaterialGradeFamilyId,
            Map<Integer, Double> powerOutputKwByMaterialGrade,
            Map<String, Map<Integer, Double>> installedMaterialGradeMassKg,
            Map<String, Double> installedMaterialSourcesKg) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, powerStorageCapacityKwh,
                materialInputs, workforceProfessionId, requiredWorkers, isOnline, paidWorkers,
                dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg, habitationSupportCapacity,
                foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots, resourceRecovery, combatModule,
                combatDamage, powerFuelMaterialId, powerFuelKgPerDay, productionApplicationId,
                powerStorageChargeKw, powerStorageDischargeKw, powerOutputMaterialGradeFamilyId,
                powerOutputKwByMaterialGrade, installedMaterialGradeMassKg, installedMaterialSourcesKg, java.util.List.of());
    }

    public StationModule(String id, String name, String type, int slotSize, double dryMassKg,
            double powerDrawKw, double powerOutputKw, double powerStorageCapacityKwh,
            Map<String, Double> materialInputs, String workforceProfessionId, int requiredWorkers,
            boolean isOnline, int paidWorkers, double dailyWageCostsCredits, double cargoCapacityKg,
            double fuelStorageCapacityKg, long habitationSupportCapacity, double foodProductionCapacityKgPerDay,
            int cultivationFacilityCapacitySlots, OrbitalResourceRecovery resourceRecovery,
            com.spaceconquest.engine.ship.ShipModule combatModule,
            com.spaceconquest.engine.ship.ShipModuleDamage combatDamage, String powerFuelMaterialId,
            double powerFuelKgPerDay, String productionApplicationId, double powerStorageChargeKw,
            double powerStorageDischargeKw, String powerOutputMaterialGradeFamilyId,
            Map<Integer, Double> powerOutputKwByMaterialGrade,
            Map<String, Map<Integer, Double>> installedMaterialGradeMassKg) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, powerStorageCapacityKwh,
                materialInputs, workforceProfessionId, requiredWorkers, isOnline, paidWorkers,
                dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg, habitationSupportCapacity,
                foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots, resourceRecovery, combatModule,
                combatDamage, powerFuelMaterialId, powerFuelKgPerDay, productionApplicationId,
                powerStorageChargeKw, powerStorageDischargeKw, powerOutputMaterialGradeFamilyId,
                powerOutputKwByMaterialGrade, installedMaterialGradeMassKg, Map.of());
    }

    public StationModule(String id, String name, String type, int slotSize, double dryMassKg,
                         double powerDrawKw, double powerOutputKw, double powerStorageCapacityKwh,
                         Map<String, Double> materialInputs, String workforceProfessionId, int requiredWorkers,
                         boolean isOnline, int paidWorkers, double dailyWageCostsCredits, double cargoCapacityKg,
                         double fuelStorageCapacityKg, long habitationSupportCapacity,
                         double foodProductionCapacityKgPerDay, int cultivationFacilityCapacitySlots,
                         OrbitalResourceRecovery resourceRecovery,
                         com.spaceconquest.engine.ship.ShipModule combatModule,
                         com.spaceconquest.engine.ship.ShipModuleDamage combatDamage,
                         String powerFuelMaterialId, double powerFuelKgPerDay, String productionApplicationId,
                         double powerStorageChargeKw, double powerStorageDischargeKw) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, powerStorageCapacityKwh,
                materialInputs, workforceProfessionId, requiredWorkers, isOnline, paidWorkers,
                dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg, habitationSupportCapacity,
                foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots, resourceRecovery, combatModule,
                combatDamage, powerFuelMaterialId, powerFuelKgPerDay, productionApplicationId,
                powerStorageChargeKw, powerStorageDischargeKw, null, Map.of(), Map.of());
    }

    public StationModule(String id, String name, String type, int slotSize, double dryMassKg,
                         double powerDrawKw, double powerOutputKw, double powerStorageCapacityKwh,
                         Map<String, Double> materialInputs, String workforceProfessionId,
                         int requiredWorkers, boolean isOnline, int paidWorkers,
                         double dailyWageCostsCredits, double cargoCapacityKg,
                         double fuelStorageCapacityKg, long habitationSupportCapacity,
                         double foodProductionCapacityKgPerDay, int cultivationFacilityCapacitySlots,
                         OrbitalResourceRecovery resourceRecovery,
                         com.spaceconquest.engine.ship.ShipModule combatModule,
                         com.spaceconquest.engine.ship.ShipModuleDamage combatDamage,
                         String powerFuelMaterialId, double powerFuelKgPerDay,
                         String productionApplicationId) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, powerStorageCapacityKwh,
                materialInputs, workforceProfessionId, requiredWorkers, isOnline, paidWorkers,
                dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg, habitationSupportCapacity,
                foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots, resourceRecovery,
                combatModule, combatDamage, powerFuelMaterialId, powerFuelKgPerDay, productionApplicationId,
                0, 0);
    }

    public StationModule(String id, String name, String type, int slotSize, double dryMassKg,
                         double powerDrawKw, double powerOutputKw, double powerStorageCapacityKwh,
                         Map<String, Double> materialInputs, String workforceProfessionId,
                         int requiredWorkers, boolean isOnline, int paidWorkers,
                         double dailyWageCostsCredits, double cargoCapacityKg,
                         double fuelStorageCapacityKg, long habitationSupportCapacity,
                         double foodProductionCapacityKgPerDay, int cultivationFacilityCapacitySlots,
                         OrbitalResourceRecovery resourceRecovery,
                         com.spaceconquest.engine.ship.ShipModule combatModule,
                         com.spaceconquest.engine.ship.ShipModuleDamage combatDamage,
                         String powerFuelMaterialId, double powerFuelKgPerDay) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, powerStorageCapacityKwh,
                materialInputs, workforceProfessionId, requiredWorkers, isOnline, paidWorkers,
                dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg, habitationSupportCapacity,
                foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots, resourceRecovery,
                combatModule, combatDamage, powerFuelMaterialId, powerFuelKgPerDay, null);
    }

    public StationModule(String id, String name, String type, int slotSize,
                         double dryMassKg, double powerDrawKw, double powerOutputKw,
                         Map<String, Double> materialInputs, String workforceProfessionId,
                         int requiredWorkers, boolean isOnline, int paidWorkers,
                         double dailyWageCostsCredits, double cargoCapacityKg,
                         double fuelStorageCapacityKg, long habitationSupportCapacity,
                         double foodProductionCapacityKgPerDay, int cultivationFacilityCapacitySlots,
                         OrbitalResourceRecovery resourceRecovery,
                         com.spaceconquest.engine.ship.ShipModule combatModule,
                         com.spaceconquest.engine.ship.ShipModuleDamage combatDamage) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, 0.0, materialInputs,
                workforceProfessionId, requiredWorkers, isOnline, paidWorkers, dailyWageCostsCredits,
                cargoCapacityKg, fuelStorageCapacityKg, habitationSupportCapacity,
                foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots,
                resourceRecovery, combatModule, combatDamage, null, 0.0);
    }

    public StationModule(String id, String name, String type, int slotSize,
                         double dryMassKg, double powerDrawKw, double powerOutputKw,
                         double powerStorageCapacityKwh, Map<String, Double> materialInputs,
                         String workforceProfessionId, int requiredWorkers, boolean isOnline,
                         int paidWorkers, double dailyWageCostsCredits, double cargoCapacityKg,
                         double fuelStorageCapacityKg, long habitationSupportCapacity,
                         double foodProductionCapacityKgPerDay, int cultivationFacilityCapacitySlots,
                         OrbitalResourceRecovery resourceRecovery,
                         com.spaceconquest.engine.ship.ShipModule combatModule,
                         com.spaceconquest.engine.ship.ShipModuleDamage combatDamage) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, powerStorageCapacityKwh,
                materialInputs, workforceProfessionId, requiredWorkers, isOnline, paidWorkers,
                dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg, habitationSupportCapacity,
                foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots, resourceRecovery,
                combatModule, combatDamage, null, 0.0);
    }

    public StationModule(String id, String name, String type, int slotSize,
                         double dryMassKg, double powerDrawKw, double powerOutputKw,
                         Map<String, Double> materialInputs, String workforceProfessionId,
                         int requiredWorkers, boolean isOnline, int paidWorkers,
                         double dailyWageCostsCredits, double cargoCapacityKg,
                         double fuelStorageCapacityKg, long habitationSupportCapacity,
                         double foodProductionCapacityKgPerDay, int cultivationFacilityCapacitySlots) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, materialInputs,
                workforceProfessionId, requiredWorkers, isOnline, paidWorkers, dailyWageCostsCredits,
                cargoCapacityKg, fuelStorageCapacityKg, habitationSupportCapacity,
                foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots, null, null, null);
    }

    public StationModule(String id, String name, String type, int slotSize,
                         double dryMassKg, double powerDrawKw, double powerOutputKw,
                         Map<String, Double> materialInputs, String workforceProfessionId,
                         int requiredWorkers, boolean isOnline, int paidWorkers,
                         double dailyWageCostsCredits, double cargoCapacityKg,
                         double fuelStorageCapacityKg, long habitationSupportCapacity,
                         double foodProductionCapacityKgPerDay, int cultivationFacilityCapacitySlots,
                         OrbitalResourceRecovery resourceRecovery) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, materialInputs,
                workforceProfessionId, requiredWorkers, isOnline, paidWorkers, dailyWageCostsCredits,
                cargoCapacityKg, fuelStorageCapacityKg, habitationSupportCapacity,
                foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots, resourceRecovery, null, null);
    }

    public StationModule(String id, String name, String type, int slotSize,
                         double dryMassKg, double powerDrawKw, double powerOutputKw,
                         Map<String, Double> materialInputs, String workforceProfessionId,
                         int requiredWorkers, boolean isOnline, int paidWorkers,
                         double dailyWageCostsCredits, double cargoCapacityKg,
                         double fuelStorageCapacityKg, long habitationSupportCapacity,
                         double foodProductionCapacityKgPerDay, int cultivationFacilityCapacitySlots,
                         OrbitalResourceRecovery resourceRecovery,
                         com.spaceconquest.engine.ship.ShipModule combatModule) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, materialInputs,
                workforceProfessionId, requiredWorkers, isOnline, paidWorkers, dailyWageCostsCredits,
                cargoCapacityKg, fuelStorageCapacityKg, habitationSupportCapacity,
                foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots,
                resourceRecovery, combatModule, null);
    }

    public StationModule(String id, String name, String type, int slotSize,
                         double dryMassKg, double powerDrawKw, double powerOutputKw,
                         Map<String, Double> materialInputs, String workforceProfessionId,
                         int requiredWorkers, boolean isOnline, int paidWorkers,
                         double dailyWageCostsCredits, double cargoCapacityKg,
                         double fuelStorageCapacityKg, long habitationSupportCapacity) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, materialInputs,
                workforceProfessionId, requiredWorkers, isOnline, paidWorkers, dailyWageCostsCredits,
                cargoCapacityKg, fuelStorageCapacityKg, habitationSupportCapacity, 0, 0);
    }

    public StationModule(String id, String name, String type, int slotSize,
                         double dryMassKg, double powerDrawKw, double powerOutputKw,
                         Map<String, Double> materialInputs, String workforceProfessionId,
                         int requiredWorkers, boolean isOnline, int paidWorkers,
                         double dailyWageCostsCredits, double cargoCapacityKg,
                         double fuelStorageCapacityKg) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, materialInputs,
                workforceProfessionId, requiredWorkers, isOnline, paidWorkers, dailyWageCostsCredits,
                cargoCapacityKg, fuelStorageCapacityKg, 0, 0, 0);
    }

    public StationModule(String id, String name, String type, int slotSize,
                         double dryMassKg, double powerDrawKw, double powerOutputKw,
                         Map<String, Double> materialInputs, String workforceProfessionId,
                         int requiredWorkers, boolean isOnline, int paidWorkers,
                         double dailyWageCostsCredits, double cargoCapacityKg) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, materialInputs,
                workforceProfessionId, requiredWorkers, isOnline, paidWorkers, dailyWageCostsCredits,
                cargoCapacityKg, 0);
    }

    public StationModule(String id, String name, String type, int slotSize,
                         double dryMassKg, double powerDrawKw, double powerOutputKw,
                         Map<String, Double> materialInputs, String workforceProfessionId,
                         int requiredWorkers, boolean isOnline, int paidWorkers,
                         double dailyWageCostsCredits) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, materialInputs,
                workforceProfessionId, requiredWorkers, isOnline, paidWorkers, dailyWageCostsCredits, 0, 0);
    }

    public StationModule(String id, String name, String type, int slotSize,
                         double dryMassKg, double powerDrawKw, double powerOutputKw,
                         Map<String, Double> materialInputs, String workforceProfessionId,
                         int requiredWorkers, boolean isOnline) {
        this(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw, materialInputs,
                workforceProfessionId, requiredWorkers, isOnline, 0, 0.0, 0, 0);
    }

    public StationModule withPayroll(int workers, double wageCostsCredits) {
        return new StationModule(id, name, type, slotSize, dryMassKg, powerDrawKw,
                powerOutputKw, powerStorageCapacityKwh, materialInputs, workforceProfessionId, requiredWorkers,
                isOnline, workers, wageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg,
                habitationSupportCapacity, foodProductionCapacityKgPerDay,
                cultivationFacilityCapacitySlots, resourceRecovery, combatModule, combatDamage,
                powerFuelMaterialId, powerFuelKgPerDay, productionApplicationId,
                powerStorageChargeKw, powerStorageDischargeKw, powerOutputMaterialGradeFamilyId,
                powerOutputKwByMaterialGrade, installedMaterialGradeMassKg, installedMaterialSourcesKg, constructionApplicationIds,
                productionSophistication, productionSize, habitationAtmosphereProfileId, habitationCapacityResidents,
                shipBerthCapacitySlots, serviceRates);
    }

    public StationModule withId(String value) {
        return new StationModule(value, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw,
                powerStorageCapacityKwh, materialInputs, workforceProfessionId, requiredWorkers, isOnline,
                paidWorkers, dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg,
                habitationSupportCapacity, foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots,
                resourceRecovery, combatModule, combatDamage, powerFuelMaterialId, powerFuelKgPerDay,
                productionApplicationId, powerStorageChargeKw, powerStorageDischargeKw,
                powerOutputMaterialGradeFamilyId, powerOutputKwByMaterialGrade, installedMaterialGradeMassKg,
                installedMaterialSourcesKg, constructionApplicationIds, productionSophistication,
                productionSize, habitationAtmosphereProfileId, habitationCapacityResidents, shipBerthCapacitySlots,
                serviceRates);
    }

    public StationModule withCombatModule(com.spaceconquest.engine.ship.ShipModule module) {
        return new StationModule(id, name, type, slotSize, dryMassKg, powerDrawKw,
                powerOutputKw, powerStorageCapacityKwh, materialInputs, workforceProfessionId, requiredWorkers,
                isOnline, paidWorkers, dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg,
                habitationSupportCapacity, foodProductionCapacityKgPerDay,
                cultivationFacilityCapacitySlots, resourceRecovery, module, combatDamage,
                powerFuelMaterialId, powerFuelKgPerDay, productionApplicationId,
                powerStorageChargeKw, powerStorageDischargeKw, powerOutputMaterialGradeFamilyId,
                powerOutputKwByMaterialGrade, installedMaterialGradeMassKg, installedMaterialSourcesKg, constructionApplicationIds,
                productionSophistication, productionSize, habitationAtmosphereProfileId, habitationCapacityResidents,
                shipBerthCapacitySlots, serviceRates);
    }

    public StationModule withCombatDamage(com.spaceconquest.engine.ship.ShipModuleDamage damage) {
        return new StationModule(id, name, type, slotSize, dryMassKg, powerDrawKw,
                powerOutputKw, powerStorageCapacityKwh, materialInputs, workforceProfessionId, requiredWorkers,
                isOnline, paidWorkers, dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg,
                habitationSupportCapacity, foodProductionCapacityKgPerDay,
                cultivationFacilityCapacitySlots, resourceRecovery, combatModule, damage,
                powerFuelMaterialId, powerFuelKgPerDay, productionApplicationId,
                powerStorageChargeKw, powerStorageDischargeKw, powerOutputMaterialGradeFamilyId,
                powerOutputKwByMaterialGrade, installedMaterialGradeMassKg, installedMaterialSourcesKg, constructionApplicationIds,
                productionSophistication, productionSize, habitationAtmosphereProfileId, habitationCapacityResidents,
                shipBerthCapacitySlots, serviceRates);
    }

    public double effectivePowerOutputKw() {
        if (powerOutputMaterialGradeFamilyId == null || powerOutputKwByMaterialGrade.isEmpty()) return powerOutputKw;
        var grades = installedMaterialGradeMassKg.getOrDefault(powerOutputMaterialGradeFamilyId, Map.of());
        double mass = grades.values().stream().mapToDouble(Double::doubleValue).sum();
        if (mass <= 0) return powerOutputKw;
        return grades.entrySet().stream().mapToDouble(entry -> entry.getValue()
                * powerOutputKwByMaterialGrade.getOrDefault(entry.getKey(), powerOutputKw)).sum() / mass;
    }

    public StationModule withInstalledMaterialSources(Map<String, Double> sourcesKg) {
        var updated = new java.util.HashMap<String, Map<Integer, Double>>(installedMaterialGradeMassKg);
        com.spaceconquest.engine.industry.MaterialGradeReceipt.byFamilyAndGrade(sourcesKg).forEach((family, amounts) -> {
            var familyAmounts = new java.util.HashMap<Integer, Double>(updated.getOrDefault(family, Map.of()));
            amounts.forEach((grade, kg) -> {
                if (grade >= 1) familyAmounts.merge(grade, kg, Double::sum);
            });
            if (!familyAmounts.isEmpty()) updated.put(family, Map.copyOf(familyAmounts));
        });
        return new StationModule(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw,
                powerStorageCapacityKwh, materialInputs, workforceProfessionId, requiredWorkers, isOnline,
                paidWorkers, dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg,
                habitationSupportCapacity, foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots,
                resourceRecovery, combatModule, combatDamage, powerFuelMaterialId, powerFuelKgPerDay,
                productionApplicationId, powerStorageChargeKw, powerStorageDischargeKw,
                powerOutputMaterialGradeFamilyId, powerOutputKwByMaterialGrade, updated,
                sourcesKg == null ? Map.of() : Map.copyOf(sourcesKg), constructionApplicationIds,
                productionSophistication, productionSize, habitationAtmosphereProfileId, habitationCapacityResidents,
                shipBerthCapacitySlots, serviceRates);
    }

    public StationModule withConstructionApplicationIds(java.util.List<String> applicationIds) {
        var combined = new java.util.ArrayList<>(constructionApplicationIds);
        if (applicationIds != null) combined.addAll(applicationIds);
        return new StationModule(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw,
                powerStorageCapacityKwh, materialInputs, workforceProfessionId, requiredWorkers, isOnline,
                paidWorkers, dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg,
                habitationSupportCapacity, foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots,
                resourceRecovery, combatModule, combatDamage, powerFuelMaterialId, powerFuelKgPerDay,
                productionApplicationId, powerStorageChargeKw, powerStorageDischargeKw,
                powerOutputMaterialGradeFamilyId, powerOutputKwByMaterialGrade,
                installedMaterialGradeMassKg, installedMaterialSourcesKg, combined,
                productionSophistication, productionSize, habitationAtmosphereProfileId, habitationCapacityResidents,
                shipBerthCapacitySlots, serviceRates);
    }

    public StationModule withHabitationAtmosphereProfile(String profileId) {
        return new StationModule(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw,
                powerStorageCapacityKwh, materialInputs, workforceProfessionId, requiredWorkers, isOnline,
                paidWorkers, dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg,
                habitationSupportCapacity, foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots,
                resourceRecovery, combatModule, combatDamage, powerFuelMaterialId, powerFuelKgPerDay,
                productionApplicationId, powerStorageChargeKw, powerStorageDischargeKw,
                powerOutputMaterialGradeFamilyId, powerOutputKwByMaterialGrade, installedMaterialGradeMassKg,
                installedMaterialSourcesKg, constructionApplicationIds, productionSophistication, productionSize,
                profileId, habitationCapacityResidents, shipBerthCapacitySlots, serviceRates);
    }

    public StationModule withHabitationCapacityResidents(long residents) {
        return new StationModule(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw,
                powerStorageCapacityKwh, materialInputs, workforceProfessionId, requiredWorkers, isOnline,
                paidWorkers, dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg,
                habitationSupportCapacity, foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots,
                resourceRecovery, combatModule, combatDamage, powerFuelMaterialId, powerFuelKgPerDay,
                productionApplicationId, powerStorageChargeKw, powerStorageDischargeKw,
                powerOutputMaterialGradeFamilyId, powerOutputKwByMaterialGrade, installedMaterialGradeMassKg,
                installedMaterialSourcesKg, constructionApplicationIds, productionSophistication,
                productionSize, habitationAtmosphereProfileId, residents, shipBerthCapacitySlots, serviceRates);
    }

    public StationModule withShipBerthCapacitySlots(int capacitySlots) {
        return new StationModule(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw,
                powerStorageCapacityKwh, materialInputs, workforceProfessionId, requiredWorkers, isOnline,
                paidWorkers, dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg,
                habitationSupportCapacity, foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots,
                resourceRecovery, combatModule, combatDamage, powerFuelMaterialId, powerFuelKgPerDay,
                productionApplicationId, powerStorageChargeKw, powerStorageDischargeKw,
                powerOutputMaterialGradeFamilyId, powerOutputKwByMaterialGrade, installedMaterialGradeMassKg,
                installedMaterialSourcesKg, constructionApplicationIds, productionSophistication, productionSize,
                habitationAtmosphereProfileId, habitationCapacityResidents, capacitySlots, serviceRates);
    }

    public StationModule withServiceRates(StationServiceRates rates) {
        return new StationModule(id, name, type, slotSize, dryMassKg, powerDrawKw, powerOutputKw,
                powerStorageCapacityKwh, materialInputs, workforceProfessionId, requiredWorkers, isOnline,
                paidWorkers, dailyWageCostsCredits, cargoCapacityKg, fuelStorageCapacityKg,
                habitationSupportCapacity, foodProductionCapacityKgPerDay, cultivationFacilityCapacitySlots,
                resourceRecovery, combatModule, combatDamage, powerFuelMaterialId, powerFuelKgPerDay,
                productionApplicationId, powerStorageChargeKw, powerStorageDischargeKw,
                powerOutputMaterialGradeFamilyId, powerOutputKwByMaterialGrade, installedMaterialGradeMassKg,
                installedMaterialSourcesKg, constructionApplicationIds, productionSophistication, productionSize,
                habitationAtmosphereProfileId, habitationCapacityResidents, shipBerthCapacitySlots,
                rates);
    }

}
