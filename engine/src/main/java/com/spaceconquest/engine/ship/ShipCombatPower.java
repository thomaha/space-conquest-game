package com.spaceconquest.engine.ship;

/** One simultaneous electrical interval: upkeep, funded salvos then optional shield recharge. */
public final class ShipCombatPower {
    public record Result(ShipInstance ship, double firepower, double requestedWeaponKwh, double paidWeaponKwh,
                         double directFirepower, java.util.List<ShipMissileWeapons.Launch> missileLaunches,
                         int pointDefenseInterceptions, double paidPointDefenseKwh, java.util.List<ShipPointDefense.Shot> pointDefenseShots,
                         java.util.List<WeaponHit> directHits) {
        public Result {
            requestedWeaponKwh = com.spaceconquest.engine.PhysicalUnitRounding.kilowattHours(requestedWeaponKwh);
            paidWeaponKwh = com.spaceconquest.engine.PhysicalUnitRounding.kilowattHours(paidWeaponKwh);
            paidPointDefenseKwh = com.spaceconquest.engine.PhysicalUnitRounding.kilowattHours(paidPointDefenseKwh);
            missileLaunches = java.util.List.copyOf(missileLaunches);
            pointDefenseShots = java.util.List.copyOf(pointDefenseShots);
            directHits = java.util.List.copyOf(directHits);
        }
        public Result(ShipInstance ship, double firepower, double requestedWeaponKwh, double paidWeaponKwh,
                      double directFirepower, java.util.List<ShipMissileWeapons.Launch> missileLaunches,
                      int pointDefenseInterceptions, double paidPointDefenseKwh, java.util.List<ShipPointDefense.Shot> pointDefenseShots) {
            this(ship, firepower, requestedWeaponKwh, paidWeaponKwh, directFirepower, missileLaunches,
                    pointDefenseInterceptions, paidPointDefenseKwh, pointDefenseShots, java.util.List.of());
        }
        public Result(ShipInstance ship, double firepower, double requestedWeaponKwh, double paidWeaponKwh) {
            this(ship, firepower, requestedWeaponKwh, paidWeaponKwh, firepower, java.util.List.of(), 0, 0, java.util.List.of());
        }
    }
    private ShipCombatPower() {}

    public static Result round(ShipInstance original, ShipDesign design, double hours, boolean firing) {
        return round(original, design, hours, firing, true);
    }

    /** Quotes the next salvo without optional recharge or any mutation of the supplied snapshot. */
    public static double fundedFirepower(ShipInstance ship, ShipDesign design, double hours, boolean firing) {
        return fundedFirepower(ship, design, hours, firing, 0);
    }

    public static double fundedFirepower(ShipInstance ship, ShipDesign design, double hours, boolean firing, double separationMeters) {
        return round(ship, design, hours, firing, false, separationMeters).firepower();
    }

    /** Quotes firepower while retaining full cargo mass for power demand and filtering only usable ammunition. */
    public static double fundedFirepower(ShipInstance ship, ShipDesign design, double hours, boolean firing,
                                         double separationMeters, java.util.Map<String, Double> usableCargoKg) {
        return roundThreats(ship, design, hours, firing, false, separationMeters, java.util.List.of(), 0,
                usableCargoKg).firepower();
    }

    /** Fleet policy can defer optional recharge without changing paid firing or emitter upkeep. */
    public static Result round(ShipInstance original, ShipDesign design, double hours, boolean firing, boolean recharge) {
        return round(original, design, hours, firing, recharge, 0);
    }
    public static Result round(ShipInstance original, ShipDesign design, double hours, boolean firing, boolean recharge, double separationMeters) {
        return round(original, design, hours, firing, recharge, separationMeters, 0);
    }
    public static Result round(ShipInstance original, ShipDesign design, double hours, boolean firing, boolean recharge,
                               double separationMeters, int incomingMissiles) {
        if (incomingMissiles < 0) throw new IllegalArgumentException("Invalid incoming missile count");
        return round(original, design, hours, firing, recharge, separationMeters, java.util.Collections.nCopies(incomingMissiles, 0.0));
    }
    public static Result round(ShipInstance original, ShipDesign design, double hours, boolean firing, boolean recharge,
                               double separationMeters, java.util.List<Double> incomingDistances) {
        return roundThreats(original, design, hours, firing, recharge, separationMeters,
                incomingDistances.stream().map(distance -> new ShipPointDefense.Threat(-1, distance, true)).toList());
    }
    public static Result roundThreats(ShipInstance original, ShipDesign design, double hours, boolean firing, boolean recharge,
                               double separationMeters, java.util.List<ShipPointDefense.Threat> incomingThreats) {
        return roundThreats(original, design, hours, firing, recharge, separationMeters, incomingThreats, 0);
    }
    public static Result roundThreats(ShipInstance original, ShipDesign design, double hours, boolean firing, boolean recharge,
                               double separationMeters, java.util.List<ShipPointDefense.Threat> incomingThreats,
                               double externalPowerKw) {
        return roundThreats(original, design, hours, firing, recharge, separationMeters, incomingThreats,
                externalPowerKw, original == null ? java.util.Map.of() : original.storedCargoKg());
    }

    /** Resolves combat using only the supplied cargo balance for ammunition while preserving the ship's full physical load. */
    public static Result roundThreats(ShipInstance original, ShipDesign design, double hours, boolean firing, boolean recharge,
                               double separationMeters, java.util.List<ShipPointDefense.Threat> incomingThreats,
                               double externalPowerKw, java.util.Map<String, Double> usableCargoKg) {
        if (!Double.isFinite(hours) || hours <= 0) throw new IllegalArgumentException("Invalid combat duration");
        if (!Double.isFinite(externalPowerKw) || externalPowerKw < 0) throw new IllegalArgumentException("Invalid external power");
        if (original == null || usableCargoKg == null) throw new IllegalArgumentException("Combat cargo balance is required");
        if (design == null || design.powerProfile() == null)
            return legacy(original, original.withCargo(usableCargoKg), design, firing, separationMeters);
        var p = design.powerProfile(original);
        var activity = firing || !incomingThreats.isEmpty() ? ShipServicePower.Activity.COMBAT : ShipServicePower.Activity.ESCAPE;
        var ship = original.withPowerState(OrbitalPowerAccounting.startDay(ShipPowerProcessor.reserves(original)));
        var ammunitionShip = ship.withCargo(usableCargoKg);
        double essential = p.essentialKw(ship, design), cargo = ShipPowerProcessor.cargoKw(p, ship, design);
        var upkeep = ShipPowerProcessor.allocate(p, ship.powerState(), hours, externalPowerKw, essential, cargo, 0, 0, ShipServicePower.SHIELDS, activity);
        var directQuote = firing && upkeep.interval().supplied() && capturedWeapons(design)
                ? ShipDirectWeapons.plan(design, ammunitionShip.withPowerState(upkeep.interval().state()), separationMeters, Double.POSITIVE_INFINITY)
                : ShipDirectWeapons.Plan.empty();
        var candidates = firing && upkeep.interval().supplied() && capturedWeapons(design)
                ? ShipMissileWeapons.candidates(design, ammunitionShip.withPowerState(upkeep.interval().state()), separationMeters) : java.util.List.<ShipMissileWeapons.Launch>of();
        double directCost = directQuote.energyKwh();
        var defenseShip = ammunitionShip.withPowerState(upkeep.interval().state());
        var defensePlan = upkeep.interval().supplied() && capturedWeapons(design)
                ? ShipPointDefense.planThreats(design, defenseShip, incomingThreats, Double.POSITIVE_INFINITY) : java.util.List.<ShipPointDefense.Shot>of();
        double requested = defensePlan.stream().mapToDouble(ShipPointDefense.Shot::energyKwh).sum() + directCost + candidates.stream().mapToDouble(ShipMissileWeapons.Launch::energyKwh).sum();
        double weaponKw = requested / hours;
        var selected = requested > 0 ? ShipPowerProcessor.allocate(p, ship.powerState(), hours, externalPowerKw, essential, cargo, 0, weaponKw, ShipServicePower.WEAPONS, activity) : upkeep;
        if (requested > 0 && !requiredSupplied(selected)) {
            selected = upkeep;
            double low = 0, high = weaponKw;
            // Protect upkeep for the entire round rather than exhausting fuel during an opening salvo.
            for (int attempt = 0; attempt < 32; attempt++) {
                double middle = (low + high) / 2;
                var partial = ShipPowerProcessor.allocate(p, ship.powerState(), hours, externalPowerKw, essential, cargo, 0, middle, ShipServicePower.WEAPONS, activity);
                if (requiredSupplied(partial)) { low = middle; selected = partial; }
                else high = middle;
            }
            weaponKw = low;
        }
        double available = Math.min(requested, selected.rechargeKwh());
        var defenseShots = defensePlan.isEmpty() ? defensePlan : ShipPointDefense.planThreats(design, defenseShip, incomingThreats, available);
        double defensePaid = defenseShots.stream().mapToDouble(ShipPointDefense.Shot::energyKwh).sum();
        var remainingDefenseStores = ShipPointDefense.consume(defenseShip, defenseShots);
        var directPlan = directQuote.hits().isEmpty() ? ShipDirectWeapons.Plan.empty()
                : ShipDirectWeapons.plan(design, remainingDefenseStores, separationMeters, Math.max(0, available - defensePaid));
        double directPaid = directPlan.energyKwh();
        var launches = new java.util.ArrayList<ShipMissileWeapons.Launch>();
        double launchPaid = 0;
        var fundedCandidates = candidates.isEmpty() ? candidates : ShipMissileWeapons.candidates(design, directPlan.consume(remainingDefenseStores), separationMeters);
        for (var candidate : fundedCandidates) {
            if (defensePaid + directPaid + launchPaid + candidate.energyKwh() <= available + 1e-9) {
                launches.add(candidate); launchPaid += candidate.energyKwh();
            }
        }
        double funded = defensePaid + directPaid + launchPaid;
        if (funded + 1e-9 < available) {
            weaponKw = funded / hours;
            selected = funded > 0 ? ShipPowerProcessor.allocate(p, ship.powerState(), hours, externalPowerKw, essential, cargo, 0, weaponKw, ShipServicePower.WEAPONS, activity) : upkeep;
        }
        double shieldKw = ShipServicePower.funded(ship.withPowerState(selected.interval().state()), ShipServicePower.SHIELDS)
                ? ShipShieldRecharge.requestedKw(design, ship, hours) : 0;
        if (recharge && shieldKw > 0 && selected.interval().supplied() && selected.rechargeKwh() + 1e-9 >= funded
                && reserve(design, ship.withPowerState(selected.interval().state()))) {
            String activeService = weaponKw > 0 ? ShipServicePower.WEAPONS : ShipServicePower.SHIELDS;
            var full = ShipPowerProcessor.allocate(p, ship.powerState(), hours, externalPowerKw, essential, cargo, 0, weaponKw + shieldKw, activeService, activity);
            if (reserve(design, ship.withPowerState(full.interval().state()))
                    && ShipServicePower.funded(ship.withPowerState(full.interval().state()), ShipServicePower.SHIELDS)) selected = full;
            else {
                double low = 0, high = shieldKw;
                for (int attempt = 0; attempt < 12; attempt++) {
                    double middle = (low + high) / 2;
                    var partial = ShipPowerProcessor.allocate(p, ship.powerState(), hours, externalPowerKw, essential, cargo, 0, weaponKw + middle, activeService, activity);
                    if (reserve(design, ship.withPowerState(partial.interval().state()))
                            && ShipServicePower.funded(ship.withPowerState(partial.interval().state()), ShipServicePower.SHIELDS)) { low = middle; selected = partial; }
                    else high = middle;
                }
            }
        }
        double paid = Math.min(funded, selected.rechargeKwh());
        double shields = Math.max(0, selected.rechargeKwh() - paid);
        var actual = ShipShieldRecharge.apply(ship.withPowerState(selected.interval().state()), design, shields);
        double direct = directPlan.damage();
        actual = directPlan.consume(actual);
        actual = ShipMissileWeapons.consume(actual, launches);
        actual = ShipPointDefense.consume(actual, defenseShots);
        return new Result(actual, direct + launches.stream().mapToDouble(ShipMissileWeapons.Launch::damage).sum(), requested, paid,
                direct, launches, defenseShots.size(), defensePaid, defenseShots,
                directPlan.hits());
    }

    private static Result legacy(ShipInstance original, ShipInstance ammunitionShip, ShipDesign design,
                                 boolean firing, double meters) {
        var plan = firing && ShipWeaponRange.directFirepower(design, ammunitionShip, meters) > 0
                ? ShipDirectWeapons.plan(design, ammunitionShip, meters, Double.POSITIVE_INFINITY)
                : ShipDirectWeapons.Plan.empty();
        return new Result(plan.consume(original), plan.damage(), 0, 0, plan.damage(), java.util.List.of(), 0, 0,
                java.util.List.of(), plan.hits());
    }

    private static boolean requiredSupplied(ShipPowerProcessor.Allocation allocation) {
        var interval = allocation.interval();
        return interval.unmetEssentialKwh() + interval.unmetCargoKwh() + interval.unmetDriveKwh() <= 1e-12;
    }

    private static boolean capturedWeapons(ShipDesign design) {
        double upkeep = design.equippedModuleIds().stream().map(id -> CombatModuleCatalog.module(design, id))
                .filter(module -> module != null && (module.operationalStats().containsKey("weaponDamage")
                        || module.operationalStats().containsKey("pointDefenseCapacity")))
                .mapToDouble(ShipModule::powerDrawKw).sum();
        return design.powerProfile().hotelKw() + 1e-9 >= upkeep
                || design.powerProfile().batteryKwh() > 0 && design.powerProfile().dischargeKw() > 0;
    }

    private static boolean reserve(ShipDesign design, ShipInstance ship) {
        var p = design.powerProfile(ship);
        return ship.powerState().lastUnmetEssentialKwh() <= 1e-6 && ship.powerState().unmetCargoKwh() <= 1e-6
                && ShipArrivalReserve.check(p, ship.powerState(), p.essentialKw(ship, design),
                ShipPowerProcessor.cargoKw(p, ship, design), ShipSolarEnvironment.DARK).ready();
    }
}
