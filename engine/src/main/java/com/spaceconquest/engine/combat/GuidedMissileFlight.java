package com.spaceconquest.engine.combat;

import com.spaceconquest.engine.ship.ShipCombatPower;
import com.spaceconquest.engine.ship.ShipMissileWeapons;
import com.spaceconquest.engine.ship.ShipPointDefense;
import com.spaceconquest.engine.ship.WeaponHit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Guided flight state for one side of an engagement. */
final class GuidedMissileFlight {
    private record Missile(String id, long targetingId, double secondsLeft, WeaponHit hit,
                           double speedMetersPerSecond, double initialFlightSeconds,
                           boolean requiresLiveGuidance, String sourceFleetId, String targetFleetId,
                           String sourceShipId) {}

    private final List<Missile> flying = new ArrayList<>();
    private final List<CombatProjectileEvent> events = new ArrayList<>();
    private final String sourceFleetId;
    private final String targetFleetId;

    GuidedMissileFlight() { this("test-source", "test-target", List.of()); }

    GuidedMissileFlight(String sourceFleetId, String targetFleetId, List<InFlightCombatProjectile> saved) {
        this.sourceFleetId = sourceFleetId;
        this.targetFleetId = targetFleetId;
        if (saved != null) for (var projectile : saved) {
            flying.add(new Missile(projectile.id(), targetingId(projectile.id()), projectile.secondsRemaining(),
                    new WeaponHit(projectile.weapon(), projectile.damage(), projectile.separationMeters()),
                    projectile.speedMetersPerSecond(), projectile.initialFlightSeconds(), projectile.requiresLiveGuidance(),
                    projectile.sourceFleetId(), projectile.targetFleetId(), projectile.sourceShipId()));
        }
    }

    private static long targetingId(String id) {
        return Long.parseLong(id.replace("-", "").substring(0, 15), 16);
    }

    private static boolean interceptable(Missile missile) { return missile.hit().stat("pointDefenseInterceptable", 1) > 0; }

    List<ProjectileTargetingContext.PendingImpact> pending(boolean guidanceContact) {
        return flying.stream().filter(missile -> guidanceContact || !missile.requiresLiveGuidance())
                .map(missile -> new ProjectileTargetingContext.PendingImpact(missile.hit(), missile.secondsLeft(), missile.requiresLiveGuidance())).toList();
    }

    List<Double> threats(double sensorRangeMeters, boolean guidanceContact) {
        return incomingThreats(sensorRangeMeters, guidanceContact).stream().map(ShipPointDefense.Threat::distanceMeters).toList();
    }

    List<ShipPointDefense.Threat> incomingThreats(double sensorRangeMeters, boolean guidanceContact) {
        if (sensorRangeMeters <= 0) return List.of();
        return flying.stream().filter(GuidedMissileFlight::interceptable).filter(missile -> guidanceContact || !missile.requiresLiveGuidance())
                .filter(missile -> nextDistance(missile) <= sensorRangeMeters)
                .sorted(java.util.Comparator.comparingDouble(GuidedMissileFlight::nextDistance))
                .map(missile -> new ShipPointDefense.Threat(missile.targetingId(), nextDistance(missile), missile.hit().stat("projectileHasElectronics", 1) > 0)).toList();
    }

    void intercept(List<ShipPointDefense.Shot> shots, String defendedFleet, List<String> logs,
                   List<TacticalCombatProcessor.CombatActionReport> actions) {
        flying.sort(java.util.Comparator.comparingDouble(GuidedMissileFlight::nextDistance));
        var destroyed = new java.util.LinkedHashMap<String, Integer>();
        for (var shot : shots) {
            var missile = flying.stream().filter(candidate -> interceptable(candidate) && nextDistance(candidate) <= shot.rangeMeters()
                    && (shot.targetId() < 0 || shot.targetId() == candidate.targetingId())
                    && (!shot.requiresTargetElectronics() || candidate.hit().stat("projectileHasElectronics", 1) > 0)).findFirst().orElse(null);
            if (missile != null) {
                flying.remove(missile);
                events.add(event(missile, CombatProjectileEvent.Status.INTERCEPTED, missile.secondsLeft()));
                destroyed.merge(shot.weaponId(), 1, Integer::sum);
                logs.add("Projectile " + missile.id() + " intercepted by " + defendedFleet + ".");
            }
        }
        destroyed.forEach((weapon, count) -> {
            logs.add(defendedFleet + ": " + weapon + " intercepted " + count + " incoming projectile(s) before impact.");
            actions.add(new TacticalCombatProcessor.CombatActionReport("POINT_DEFENSE", weapon + " destroyed " + count + " incoming projectile(s)", 0, defendedFleet));
        });
    }

    private static double nextDistance(Missile missile) {
        return Math.max(0, missile.secondsLeft() - TacticalCombatProcessor.SECONDS_PER_ROUND) * missile.speedMetersPerSecond();
    }

    double advance(boolean contact, String target, List<String> logs,
                   List<TacticalCombatProcessor.CombatActionReport> actions) {
        return advanceHits(contact, target, logs, actions).stream().mapToDouble(WeaponHit::damage).sum();
    }

    List<WeaponHit> advanceHits(boolean contact, String target, List<String> logs,
                                List<TacticalCombatProcessor.CombatActionReport> actions) {
        if (!contact) {
            var lost = flying.stream().filter(Missile::requiresLiveGuidance).toList();
            for (var missile : lost) {
                flying.remove(missile);
                events.add(event(missile, CombatProjectileEvent.Status.DISCARDED, missile.secondsLeft()));
            }
            if (!lost.isEmpty()) {
                logs.add("Guided missiles self-destruct: live guidance contact lost.");
                actions.add(new TacticalCombatProcessor.CombatActionReport("GUIDANCE_LOST",
                        "Guided projectiles self-destruct: live guidance contact lost; launch costs remain spent", 0, target));
            }
        }
        var hits = new ArrayList<WeaponHit>();
        var remaining = new ArrayList<Missile>();
        for (var missile : flying) {
            double seconds = missile.secondsLeft() - TacticalCombatProcessor.SECONDS_PER_ROUND;
            if (seconds <= 1e-9) {
                hits.add(missile.hit());
                events.add(event(missile, CombatProjectileEvent.Status.IMPACTED, 0));
                logs.add("Projectile " + missile.id() + " reached " + target + ".");
            } else {
                remaining.add(withSeconds(missile, seconds));
                events.add(event(missile, CombatProjectileEvent.Status.IN_FLIGHT, seconds));
            }
        }
        flying.clear(); flying.addAll(remaining);
        double damage = hits.stream().mapToDouble(WeaponHit::damage).sum();
        if (damage > 0) {
            logs.add("Projectiles reached " + target + "; accuracy and shield, armor and electronics effects resolve on impact.");
            actions.add(new TacticalCombatProcessor.CombatActionReport("MISSILE_IMPACT", "Launched projectiles reached their observed target fleet", damage, target));
        }
        return List.copyOf(hits);
    }

    void launch(List<ShipCombatPower.Result> ships, double meters, double stance, String target,
                List<String> logs, List<TacticalCombatProcessor.CombatActionReport> actions) {
        for (var ship : ships) for (var launch : ship.missileLaunches()) {
            double flight = Math.max(TacticalCombatProcessor.SECONDS_PER_ROUND, meters / launch.speedMetersPerSecond());
            add(UUID.randomUUID().toString(), ship.ship().id(), flight,
                    new WeaponHit(launch.weapon(), launch.damage() * stance, meters), launch.speedMetersPerSecond(), launch.requiresLiveGuidance());
            var missile = flying.getLast();
            events.add(event(missile, CombatProjectileEvent.Status.LAUNCHED, flight));
            logs.add(ship.ship().id() + ": " + launch.weaponId() + " projectile " + missile.id() + " launched; " + flight + " seconds to impact after this round.");
            actions.add(new TacticalCombatProcessor.CombatActionReport("MISSILE_LAUNCH", launch.weaponId() + " projectile launched", 0, target));
        }
    }

    /** Launch only hits already funded by finite auxiliary stores. */
    void launchHits(List<WeaponHit> hits, String target, List<String> logs,
                    List<TacticalCombatProcessor.CombatActionReport> actions) {
        for (var hit : hits) {
            var weapon = hit.weapon(); var stats = weapon.operationalStats();
            double speed = stats.get("projectileSpeedMetersPerSecond");
            double flight = Math.max(TacticalCombatProcessor.SECONDS_PER_ROUND, hit.separationMeters() / speed);
            add(UUID.randomUUID().toString(), "", flight, hit, speed, stats.getOrDefault("requiresLiveGuidance", 0.0) > 0);
            var missile = flying.getLast();
            events.add(event(missile, CombatProjectileEvent.Status.LAUNCHED, flight));
            logs.add(weapon.name() + " projectile " + missile.id() + " launched; " + flight + " seconds to impact after this round.");
            actions.add(new TacticalCombatProcessor.CombatActionReport("PROJECTILE_LAUNCH", weapon.name() + " fired", 0, target));
        }
    }

    private void add(String id, String shipId, double flight, WeaponHit hit, double speed, boolean guidance) {
        flying.add(new Missile(id, targetingId(id), flight, hit, speed, flight, guidance,
                sourceFleetId, targetFleetId, shipId));
    }

    List<InFlightCombatProjectile> snapshots() {
        return flying.stream().map(m -> new InFlightCombatProjectile(m.id(), m.sourceFleetId(), m.targetFleetId(),
                m.sourceShipId(), m.hit().weapon(), m.hit().damage(), m.hit().separationMeters(), m.speedMetersPerSecond(),
                m.initialFlightSeconds(), m.secondsLeft(), m.requiresLiveGuidance())).toList();
    }

    List<CombatProjectileEvent> events() { return List.copyOf(events); }

    boolean isEmpty() { return flying.isEmpty(); }

    void end(List<String> logs, String reason) {
        for (var missile : flying) events.add(event(missile, CombatProjectileEvent.Status.DISCARDED, missile.secondsLeft()));
        if (!flying.isEmpty()) logs.add(flying.size() + " projectile(s) discarded: " + reason + ".");
        flying.clear();
    }

    private CombatProjectileEvent event(Missile missile, CombatProjectileEvent.Status status, double seconds) {
        return new CombatProjectileEvent(missile.id(), status, missile.sourceFleetId(), missile.targetFleetId(),
                missile.hit().weapon().id(), seconds);
    }

    private static Missile withSeconds(Missile m, double seconds) {
        return new Missile(m.id(), m.targetingId(), seconds, m.hit(), m.speedMetersPerSecond(), m.initialFlightSeconds(),
                m.requiresLiveGuidance(), m.sourceFleetId(), m.targetFleetId(), m.sourceShipId());
    }
}
