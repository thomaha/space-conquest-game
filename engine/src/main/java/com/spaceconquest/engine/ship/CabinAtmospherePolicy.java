package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.RespirationPolicy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Reads cabin fill and leakage capabilities from the installed application-backed modules. */
public final class CabinAtmospherePolicy {
    public record GasReserve(String materialId, double cabinKg, double cargoKg, double dailyUseKg,
                             double minimumCabinKg, double daysUntilMinimum, double immediateShortfallKg,
                             double lifeSupportPowerFraction) {}

    private static final String FILL_PREFIX = "cabinAtmosphereFillKgPerResident.";
    private static final String LEAK_PREFIX = "cabinAtmosphereLeakageKgPerThousandResidentsPerDay.grade";
    private CabinAtmospherePolicy() {}

    public static Map<String, Double> targetGasKg(ShipDesign design, Race race, int occupants) {
        List<ShipModule> modules = modules(design);
        String profile = RespirationPolicy.load().profileIdForRace(race);
        var habitats = modules.stream().filter(module -> module.habitationCapacityResidents() > 0
                && profile.equals(module.habitationAtmosphereProfileId())).toList();
        double capacity = habitats.stream().mapToLong(ShipModule::habitationCapacityResidents).sum();
        if (capacity <= 0 || occupants <= 0) return Map.of();
        double occupied = Math.min(capacity, occupants);
        var target = new HashMap<String, Double>();
        for (ShipModule module : habitats) {
            double allocatedOccupants = occupied * module.habitationCapacityResidents() / capacity;
            module.operationalStats().forEach((key, amount) -> {
                if (key.startsWith(FILL_PREFIX) && Double.isFinite(amount) && amount > 0)
                    target.merge(key.substring(FILL_PREFIX.length()), amount * allocatedOccupants, Double::sum);
            });
        }
        return Map.copyOf(target);
    }

    public static Map<String, Double> dailyLeakageKg(ShipDesign design, Race race, int occupants) {
        List<ShipModule> modules = modules(design);
        String profile = RespirationPolicy.load().profileIdForRace(race);
        var lifeSupport = modules.stream().filter(module -> module.lifeSupportCapacityResidents() > 0
                && profile.equals(module.lifeSupportAtmosphereProfileId())).toList();
        double capacity = lifeSupport.stream().mapToLong(ShipModule::lifeSupportCapacityResidents).sum();
        if (capacity <= 0 || occupants <= 0) return Map.of();
        double supported = Math.min(capacity, occupants);
        var loss = new HashMap<String, Double>();
        for (ShipModule module : lifeSupport) {
            double allocatedOccupants = supported * module.lifeSupportCapacityResidents() / capacity;
            String gradePrefix = LEAK_PREFIX + Math.max(1, module.manufacturingGrade()) + ".";
            module.operationalStats().forEach((key, rate) -> {
                if (key.startsWith(gradePrefix) && Double.isFinite(rate) && rate > 0)
                    loss.merge(key.substring(gradePrefix.length()), rate * allocatedOccupants / 1000.0, Double::sum);
            });
        }
        return Map.copyOf(loss);
    }

    public static double minimumAtmosphereFraction(ShipDesign design, Race race) {
        String profile = RespirationPolicy.load().profileIdForRace(race);
        return modules(design).stream().filter(module -> module.habitationCapacityResidents() > 0
                        && profile.equals(module.habitationAtmosphereProfileId()))
                .mapToDouble(module -> module.operationalStats().getOrDefault("cabinAtmosphereMinimumFraction", 0.0))
                .max().orElse(0);
    }

    public static List<GasReserve> resupplyStatus(ShipDesign design, ShipInstance ship, Race race) {
        if (design == null || ship == null || race == null || ship.passengerCount() <= 0
                || !ShipInstance.MODE_CONSCIOUS.equals(ship.transitMode())) return List.of();
        Map<String, Double> target = targetGasKg(design, race, ship.passengerCount());
        if (target.isEmpty()) return List.of();
        var respiration = RespirationPolicy.load().forRace(race).requiredKg(ship.passengerCount());
        var leakage = dailyLeakageKg(design, race, ship.passengerCount());
        double minimumFraction = minimumAtmosphereFraction(design, race);
        double poweredFraction = lifeSupportPoweredFraction(ship, design);
        var reserves = new java.util.ArrayList<GasReserve>();
        target.keySet().stream().sorted().forEach(gas -> {
            double cabin = ship.supplyState().cabinAtmosphere().gasKg().getOrDefault(gas, 0.0);
            double cargo = ship.storedCargoKg().getOrDefault(gas, 0.0);
            double dailyUse = respiration.getOrDefault(gas, 0.0) + leakage.getOrDefault(gas, 0.0);
            if (dailyUse <= 1e-9) return;
            double minimum = target.getOrDefault(gas, 0.0) * minimumFraction;
            double accessibleCargo = poweredFraction > 1e-9 ? cargo : 0.0;
            double days = Math.max(0, cabin + accessibleCargo - minimum) / dailyUse;
            double shortfall = Math.max(0, minimum - cabin - cargo);
            reserves.add(new GasReserve(gas, cabin, cargo, dailyUse, minimum, days, shortfall, poweredFraction));
        });
        return List.copyOf(reserves);
    }

    public static double lifeSupportPoweredFraction(ShipInstance ship, ShipDesign design) {
        if (ship == null || ship.powerState() == null || ship.powerState().lastUnmetEssentialKwh() <= 1e-8) return 1;
        if (design == null) return 0;
        var powerProfile = design.powerProfile(ship);
        if (powerProfile == null) return 0;
        double requiredKwh = powerProfile.essentialKw(ship, design) * 24;
        if (requiredKwh <= 1e-8) return 0;
        return Math.clamp(1 - ship.powerState().lastUnmetEssentialKwh() / requiredKwh, 0, 1);
    }

    /** Returns the effective water recovery fraction for the installed race-compatible life-support equipment. */
    public static double waterRecoveryFraction(ShipDesign design, ShipInstance ship, Race race) {
        if (design == null || ship == null || race == null) return 0;
        String profile = RespirationPolicy.load().profileIdForRace(race);
        var lifeSupport = modules(design).stream().filter(module -> module.lifeSupportCapacityResidents() > 0
                && profile.equals(module.lifeSupportAtmosphereProfileId())).toList();
        if (lifeSupport.isEmpty()) return 0;
        double configured = lifeSupport.stream().mapToDouble(module ->
                module.operationalStats().getOrDefault("waterRecoveryFraction", 0.0)).max().orElse(0);
        if (!Double.isFinite(configured)) return 0;
        double effective = Math.clamp(configured, 0, 1) * lifeSupportPoweredFraction(ship, design);
        if (!Double.isFinite(effective)) return 0;
        boolean hasResidueRoute = lifeSupport.stream().flatMap(module -> module.operationalStats().keySet().stream())
                .anyMatch(key -> key.startsWith("waterRecoveryResidueMaterial."));
        return effective < 1 && !hasResidueRoute ? 0 : effective;
    }

    private static List<ShipModule> modules(ShipDesign design) {
        if (design == null) return List.of();
        return design.assembly() == null
                ? design.equippedModuleIds().stream().map(ShipComponentCatalog::module)
                .filter(java.util.Objects::nonNull).toList()
                : design.assembly().installations().stream().map(item -> item.hardware()).toList();
    }
}
