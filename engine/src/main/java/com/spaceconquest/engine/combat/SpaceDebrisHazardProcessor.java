package com.spaceconquest.engine.combat;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.SensorModuleCatalog;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.galaxy.SensorPosition;
import com.spaceconquest.engine.ship.LocalSiteGeometry;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Applies debris damage when a vessel's movement crosses a wreck without avoiding or securing it. */
public final class SpaceDebrisHazardProcessor {
    private SpaceDebrisHazardProcessor() {}

    public static List<Fleet> applyCollisions(GameState beforeMovement, GameState afterMovement) {
        if (beforeMovement == null || afterMovement == null) return List.of();
        Map<String, Fleet> previous = beforeMovement.fleets().stream()
                .collect(Collectors.toMap(Fleet::id, fleet -> fleet, (first, ignored) -> first));
        Map<String, ShipDesign> designs = afterMovement.shipDesigns().stream()
                .collect(Collectors.toMap(ShipDesign::id, design -> design, (first, ignored) -> first));
        SpaceDebrisPolicy policy = policy();
        var result = new ArrayList<Fleet>();
        for (Fleet fleet : afterMovement.fleets()) {
            Fleet old = previous.get(fleet.id());
            result.add(old == null ? fleet : resolveMovement(beforeMovement, afterMovement, old, fleet, designs, policy));
        }
        return List.copyOf(result);
    }

    private static Fleet resolveMovement(GameState beforeState, GameState afterState, Fleet before, Fleet after,
                                         Map<String, ShipDesign> designs, SpaceDebrisPolicy policy) {
        if (!before.currentSystemId().equals(after.currentSystemId())) return after;
        var previousPosition = SensorPosition.at(beforeState, before.currentSystemId(), before.location());
        var nextPosition = SensorPosition.at(afterState, after.currentSystemId(), after.location());
        var fields = afterState.fleetEngagements().stream().flatMap(engagement -> engagement.debrisFields().stream())
                .filter(field -> field.systemId().equals(after.currentSystemId()) && field.hazardMassKg() > 0)
                .filter(field -> field.origin() == null
                        ? arrivedAtDebrisSite(before, after, field)
                        : previousPosition != null && nextPosition != null && !samePoint(previousPosition, nextPosition)
                            && crossedWreck(previousPosition, nextPosition, field.origin(), policy.collisionRadiusMeters()))
                .toList();
        if (fields.isEmpty()) return after;
        return applyDamage(afterState, after, fields, designs, policy);
    }

    private static boolean arrivedAtDebrisSite(Fleet before, Fleet after, SpaceDebrisField field) {
        return before.location().inTransit() && !after.location().inTransit()
                && before.location().destination().equals(after.location().current())
                && field.siteKind().equals(after.location().current().kind().name())
                && field.siteEntityId().equals(after.location().current().entityId());
    }

    private static Fleet applyDamage(GameState state, Fleet fleet, List<SpaceDebrisField> fields,
                                     Map<String, ShipDesign> designs, SpaceDebrisPolicy policy) {
        double hazardMass = fields.stream().mapToDouble(SpaceDebrisField::hazardMassKg).sum();
        var ships = new ArrayList<>(fleet.ships());
        for (int index = 0; index < ships.size(); index++) {
            var ship = ships.get(index);
            ShipDesign design = designs.get(ship.designId());
            if (design == null || ship.currentHullHealth() <= 0
                    || avoidsOrSecuresDebris(state, fields, design, ship)) continue;
            double exposure = hazardMass / Math.max(1.0, hazardMass + design.totalDryMassKg());
            double maximumDamage = policy.maximumHullFractionPerCollision();
            double damage = Math.max(1.0, design.calculatedStructuralIntegrity()) * maximumDamage * exposure;
            ships.set(index, ship.withHullHealth(ship.currentHullHealth() - damage));
        }
        return fleet.withShips(ships);
    }

    static boolean crossedWreck(LocalSiteGeometry.Point start, LocalSiteGeometry.Point end,
                                LocalSiteGeometry.Point origin, double radiusMeters) {
        if (origin == null || distance(start, origin) <= radiusMeters) return false;
        double dx = end.xMeters() - start.xMeters(), dy = end.yMeters() - start.yMeters();
        double dz = end.zMeters() - start.zMeters();
        double lengthSquared = dx * dx + dy * dy + dz * dz;
        if (lengthSquared == 0) return false;
        double fraction = Math.clamp(((origin.xMeters() - start.xMeters()) * dx
                + (origin.yMeters() - start.yMeters()) * dy + (origin.zMeters() - start.zMeters()) * dz)
                / lengthSquared, 0, 1);
        var closest = new LocalSiteGeometry.Point(start.xMeters() + fraction * dx,
                start.yMeters() + fraction * dy, start.zMeters() + fraction * dz);
        return distance(closest, origin) <= radiusMeters;
    }

    private static double distance(LocalSiteGeometry.Point first, LocalSiteGeometry.Point second) {
        return Math.hypot(Math.hypot(first.xMeters() - second.xMeters(), first.yMeters() - second.yMeters()),
                first.zMeters() - second.zMeters());
    }

    private static boolean samePoint(LocalSiteGeometry.Point first, LocalSiteGeometry.Point second) {
        return distance(first, second) < 1e-6;
    }

    private static boolean avoidsOrSecuresDebris(GameState state, List<SpaceDebrisField> fields,
                                                  ShipDesign design, ShipInstance ship) {
        double sensorRangeMeters = SensorModuleCatalog.profile(design, ship).rangeKm() * 1000;
        if (sensorRangeMeters > 0 && fields.stream().allMatch(field -> field.origin() == null)) return true;
        return fields.stream().anyMatch(field -> SpaceDebrisSalvageProcessor.hasSalvageCapability(
                state, ship.id(), field.id()));
    }

    private static SpaceDebrisPolicy policy() {
        try {
            return DataModelLoader.loadSpaceDebrisPolicy();
        } catch (java.io.IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }
}
