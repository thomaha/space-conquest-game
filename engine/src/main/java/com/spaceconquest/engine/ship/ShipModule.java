package com.spaceconquest.engine.ship;

import java.util.Map;

/**
 * Functional ship component equipped into a starframe slot.
 *
 * @param id                unique module identifier
 * @param name              display name
 * @param slotSize          size category (SMALL, MEDIUM, LARGE)
 * @param slotCost          number of internal slots consumed
 * @param dryMassKg         component mass in kilograms
 * @param powerDrawKw       continuous electrical demand in kilowatts
 * @param powerOutputKw     continuous electrical generation in kilowatts
 * @param thrustOutputN     propulsion thrust force in Newtons
 * @param complexityLevel   nanotechnology / production complexity rating
 * @param manufacturingGrade manufacturing generation, independent of complexity
 * @param materialCostsKg   manufacturing material receipt in kilograms
 * @param operationalStats  specific role attributes (e.g., cargoCapacity, troopCapacity, weaponDamage)
 * @param ammunitionId     optional resource consumed by each whole shot
 * @param habitationAtmosphereProfileId interior atmosphere profile provided by a habitat module
 * @param habitationCapacityResidents residents accommodated by that profile
 * @param lifeSupportAtmosphereProfileId atmosphere profile sustained by installed life-support equipment
 * @param lifeSupportCapacityResidents residents sustained by that profile
 */
public record ShipModule(
        String id,
        String name,
        String slotSize,
        int slotCost,
        double dryMassKg,
        double powerDrawKw,
        double powerOutputKw,
        double thrustOutputN,
        int complexityLevel,
        Map<String, Double> materialCostsKg,
        Map<String, Double> operationalStats,
        String ammunitionId,
        int manufacturingGrade,
        String retirementFeedstockId,
        String powerOutputMaterialGradeFamilyId,
        Map<Integer, Double> powerOutputKwByMaterialGrade,
        String habitationAtmosphereProfileId,
        long habitationCapacityResidents,
        String lifeSupportAtmosphereProfileId,
        long lifeSupportCapacityResidents
) {
    public ShipModule {
        dryMassKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(dryMassKg);
        powerDrawKw = com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(powerDrawKw);
        powerOutputKw = com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(powerOutputKw);
        materialCostsKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(materialCostsKg);
        operationalStats = operationalStats == null ? Map.of() : Map.copyOf(operationalStats);
        powerOutputMaterialGradeFamilyId = powerOutputMaterialGradeFamilyId == null
                || powerOutputMaterialGradeFamilyId.isBlank() ? null : powerOutputMaterialGradeFamilyId;
        powerOutputKwByMaterialGrade = powerOutputKwByMaterialGrade == null ? Map.of()
                : powerOutputKwByMaterialGrade.entrySet().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                Map.Entry::getKey, entry -> com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(entry.getValue())));
        ammunitionId = ammunitionId == null ? "" : ammunitionId;
        retirementFeedstockId = retirementFeedstockId == null ? "" : retirementFeedstockId;
        habitationAtmosphereProfileId = habitationAtmosphereProfileId == null
                ? "" : habitationAtmosphereProfileId.trim();
        lifeSupportAtmosphereProfileId = lifeSupportAtmosphereProfileId == null
                ? "" : lifeSupportAtmosphereProfileId.trim();
        if (habitationCapacityResidents < 0 || (habitationCapacityResidents == 0)
                != habitationAtmosphereProfileId.isBlank()
                || !habitationAtmosphereProfileId.isBlank()
                && !com.spaceconquest.engine.RespirationPolicy.load().profiles().containsKey(habitationAtmosphereProfileId))
            throw new IllegalArgumentException("Invalid ship habitation profile or capacity");
        if (lifeSupportCapacityResidents < 0 || (lifeSupportCapacityResidents == 0)
                != lifeSupportAtmosphereProfileId.isBlank()
                || !lifeSupportAtmosphereProfileId.isBlank()
                && !com.spaceconquest.engine.RespirationPolicy.load().profiles().containsKey(lifeSupportAtmosphereProfileId))
            throw new IllegalArgumentException("Invalid ship life-support profile or capacity");
        if (manufacturingGrade < 0 || powerOutputKwByMaterialGrade.entrySet().stream().anyMatch(entry ->
                entry.getKey() < 1 || !Double.isFinite(entry.getValue()) || entry.getValue() <= 0)
                || (powerOutputMaterialGradeFamilyId == null) != powerOutputKwByMaterialGrade.isEmpty()
                || powerOutputMaterialGradeFamilyId != null && (manufacturingGrade < 1
                || !powerOutputKwByMaterialGrade.containsKey(manufacturingGrade)))
            throw new IllegalArgumentException("Invalid ship module grade output");
    }
    public ShipModule(String id, String name, String slotSize, int slotCost, double dryMassKg,
                      double powerDrawKw, double powerOutputKw, double thrustOutputN, int complexityLevel,
                      Map<String, Double> materialCostsKg, Map<String, Double> operationalStats,
                      String ammunitionId, int manufacturingGrade, String retirementFeedstockId) {
        this(id, name, slotSize, slotCost, dryMassKg, powerDrawKw, powerOutputKw, thrustOutputN,
                complexityLevel, materialCostsKg, operationalStats, ammunitionId, manufacturingGrade,
                retirementFeedstockId, null, Map.of(), "", 0);
    }
    public ShipModule(String id, String name, String slotSize, int slotCost, double dryMassKg,
                      double powerDrawKw, double powerOutputKw, double thrustOutputN, int complexityLevel,
                      Map<String, Double> materialCostsKg, Map<String, Double> operationalStats,
                      String ammunitionId, int manufacturingGrade) {
        this(id, name, slotSize, slotCost, dryMassKg, powerDrawKw, powerOutputKw, thrustOutputN,
                complexityLevel, materialCostsKg, operationalStats, ammunitionId, manufacturingGrade, "", null, Map.of(), "", 0);
    }
    public ShipModule(String id, String name, String slotSize, int slotCost, double dryMassKg,
                      double powerDrawKw, double powerOutputKw, double thrustOutputN, int complexityLevel,
                      Map<String, Double> materialCostsKg, Map<String, Double> operationalStats, String ammunitionId) {
        this(id, name, slotSize, slotCost, dryMassKg, powerDrawKw, powerOutputKw, thrustOutputN,
                complexityLevel, materialCostsKg, operationalStats, ammunitionId, 0, "", null, Map.of(), "", 0);
    }
    public ShipModule(String id, String name, String slotSize, int slotCost, double dryMassKg,
                      double powerDrawKw, double powerOutputKw, double thrustOutputN, int complexityLevel,
                      Map<String, Double> materialCostsKg, Map<String, Double> operationalStats) {
        this(id, name, slotSize, slotCost, dryMassKg, powerDrawKw, powerOutputKw, thrustOutputN,
                complexityLevel, materialCostsKg, operationalStats, "", 0, "", null, Map.of(), "", 0);
    }

    public ShipModule(String id, String name, String slotSize, int slotCost, double dryMassKg,
                      double powerDrawKw, double powerOutputKw, double thrustOutputN, int complexityLevel,
                      Map<String, Double> materialCostsKg, Map<String, Double> operationalStats,
                      String ammunitionId, int manufacturingGrade, String retirementFeedstockId,
                      String powerOutputMaterialGradeFamilyId, Map<Integer, Double> powerOutputKwByMaterialGrade) {
        this(id, name, slotSize, slotCost, dryMassKg, powerDrawKw, powerOutputKw, thrustOutputN,
                complexityLevel, materialCostsKg, operationalStats, ammunitionId, manufacturingGrade,
                retirementFeedstockId, powerOutputMaterialGradeFamilyId, powerOutputKwByMaterialGrade, "", 0);
    }

    public ShipModule(String id, String name, String slotSize, int slotCost, double dryMassKg,
                      double powerDrawKw, double powerOutputKw, double thrustOutputN, int complexityLevel,
                      Map<String, Double> materialCostsKg, Map<String, Double> operationalStats,
                      String ammunitionId, int manufacturingGrade, String retirementFeedstockId,
                      String powerOutputMaterialGradeFamilyId, Map<Integer, Double> powerOutputKwByMaterialGrade,
                      String habitationAtmosphereProfileId, long habitationCapacityResidents) {
        this(id, name, slotSize, slotCost, dryMassKg, powerDrawKw, powerOutputKw, thrustOutputN,
                complexityLevel, materialCostsKg, operationalStats, ammunitionId, manufacturingGrade,
                retirementFeedstockId, powerOutputMaterialGradeFamilyId, powerOutputKwByMaterialGrade,
                habitationAtmosphereProfileId, habitationCapacityResidents, "", 0);
    }

    @Override
    public double powerOutputKw() {
        return powerOutputKwByMaterialGrade.getOrDefault(manufacturingGrade, powerOutputKw);
    }
}
