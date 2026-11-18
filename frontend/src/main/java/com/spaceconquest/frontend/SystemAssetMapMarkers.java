package com.spaceconquest.frontend;

import com.almasb.fxgl.entity.Entity;
import com.almasb.fxgl.entity.components.TypeComponent;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.combat.SpaceDebrisField;
import com.spaceconquest.engine.galaxy.SensorCoverage;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.CircularOrbitalEphemeris;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.LunarTransferComparison;
import com.spaceconquest.engine.ship.OrbitalBody;
import com.spaceconquest.engine.ship.ShipInstance;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Point2D;
import javafx.scene.control.Tooltip;
import javafx.scene.Group;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import static com.almasb.fxgl.dsl.FXGL.entityBuilder;

/** Renders currently visible stations and individual spacecraft from immutable game snapshots. */
final class SystemAssetMapMarkers {
    private final Map<String, Marker> liveMarkers = new HashMap<>();
    private final Set<String> seenWrecks = new HashSet<>();
    private GalaxyRegistry registry;

    void update(GameState state, String playerId, List<SolarSystem> systems, GalaxyRegistry targetRegistry,
                double mapUnitsPerScreenPixel, Consumer<Entity> focusRefresh) {
        registry = targetRegistry;
        Map<String, Asset> current = visibleAssets(state, playerId);
        Set<String> removed = new HashSet<>(liveMarkers.keySet());
        removed.removeAll(current.keySet());
        Set<String> wreckIds = wreckIds(state, playerId);
        Set<String> newWrecks = new HashSet<>(wreckIds);
        newWrecks.removeAll(seenWrecks);
        seenWrecks.addAll(wreckIds);
        for (String id : removed) remove(id, newWrecks.contains(id));
        for (Asset asset : current.values()) {
            SolarSystem system = systems.stream().filter(item -> item.id().equals(asset.systemId())).findFirst().orElse(null);
            if (system == null) continue;
            var physical = asset.location() == null ? null
                    : CombatMapPosition.location(state, asset.systemId(), asset.location());
            if (physical == null) continue;
            Point2D point = markerPoint(state, system, asset, physical, mapUnitsPerScreenPixel);
            Marker marker = liveMarkers.get(asset.id());
            if (marker == null) {
                marker = create(state, asset, point);
                liveMarkers.put(asset.id(), marker);
            } else {
                if (!marker.name().equals(asset.label())) {
                    registry.unregister(marker.name());
                    marker.rename(asset.label());
                    register(state, asset, marker);
                }
                marker.updatePosition(point, asset.moving(), !asset.station(), focusRefresh);
            }
            register(state, asset, marker);
        }
    }

    void clear() {
        liveMarkers.values().forEach(marker -> {
            marker.stopAnimation();
            marker.entity().removeFromWorld();
            if (registry != null) registry.unregister(marker.name());
        });
        liveMarkers.clear();
        seenWrecks.clear();
    }

    private Map<String, Asset> visibleAssets(GameState state, String playerId) {
        Map<String, Asset> result = new HashMap<>();
        if (state == null || playerId == null) return result;
        for (OrbitalStation station : state.orbitalStations()) {
            FleetLocation location = FleetLocation.at(FleetLocation.Site.docked(station.id()));
            if (!playerId.equals(station.ownerEntityId())
                    && !SensorCoverage.covers(state, playerId, station.systemId(), location)) continue;
            result.put("station:" + station.id(), new Asset("station:" + station.id(),
                    assetLabel(state, station.name(), station.systemId()), station.systemId(), station.ownerEntityId(),
                    location, true, station.planetOrbitId(), false, true));
        }
        List<Fleet> fleets = new ArrayList<>(state.fleets());
        fleets.addAll(state.independentShips().stream().map(com.spaceconquest.engine.ship.IndependentShip::asFleetProxy).toList());
        for (Fleet fleet : fleets) {
            if (fleet.isInWarp() || fleet.isInterstellarTransit() || fleet.location() == null) continue;
            if (!playerId.equals(fleet.ownerEntityId()) && !SensorCoverage.detects(state, playerId, fleet)) continue;
            for (ShipInstance ship : fleet.ships()) {
                String label = assetLabel(state, FleetDisplayNames.ship(state, ship.id()), fleet.currentSystemId());
                var site = fleet.location().current();
                OrbitalStation dock = site.kind() == FleetLocation.Kind.DOCKED ? state.orbitalStations().stream()
                        .filter(item -> item.id().equals(site.entityId())).findFirst().orElse(null) : null;
                boolean dockedShip = dock != null && !fleet.location().inTransit();
                String orbitBodyId = fleet.location().inTransit() ? null : dock != null ? dock.planetOrbitId()
                        : site.kind() == FleetLocation.Kind.ORBIT ? site.entityId() : null;
                result.put("ship:" + ship.id(), new Asset("ship:" + ship.id(), label, fleet.currentSystemId(),
                        ship.ownerEntityId(), fleet.location(), false, orbitBodyId, dockedShip,
                        fleet.location().inTransit() || !dockedShip && site.kind() == FleetLocation.Kind.ORBIT));
            }
        }
        return result;
    }

    private Marker create(GameState state, Asset asset, Point2D point) {
        double size = asset.station() ? 7 : 5;
        Color fill = asset.station() ? Color.web("#56cfe1") : Color.web("#f4f1de");
        javafx.scene.Node shape = asset.station() ? stationGlyph(size, fill) : shipGlyph(size, fill);
        Entity entity = entityBuilder().at(point.getX() - size, point.getY() - size)
                .viewWithBBox(shape).scaleOrigin(new Point2D(size, size)).buildAndAttach();
        entity.getComponent(TypeComponent.class).setValue(asset.station() ? "ORBITAL_STATION" : "SPACECRAFT");
        Tooltip tooltip = new Tooltip(asset.label());
        tooltip.setShowDelay(Duration.millis(120));
        entity.getViewComponent().getChildren().forEach(node -> Tooltip.install(node, tooltip));
        Marker marker = new Marker(entity, shape, asset.label(), size, point);
        register(state, asset, marker);
        return marker;
    }

    private Group stationGlyph(double size, Color accent) {
        Group glyph = new Group();
        Color panel = Color.web("#2f80a6");
        Color frame = Color.web("#c9d5db");
        Rectangle leftArray = new Rectangle(0.15 * size, 0.55 * size, 0.65 * size, 0.9 * size);
        Rectangle rightArray = new Rectangle(1.2 * size, 0.55 * size, 0.65 * size, 0.9 * size);
        for (Rectangle array : List.of(leftArray, rightArray)) {
            array.setFill(panel);
            array.setStroke(frame);
            array.setStrokeWidth(Math.max(0.35, size * 0.055));
            glyph.getChildren().add(array);
            for (int column = 1; column <= 2; column++) {
                double x = array.getX() + array.getWidth() * column / 3.0;
                glyph.getChildren().add(new Line(x, array.getY(), x, array.getY() + array.getHeight()));
            }
            glyph.getChildren().add(new Line(array.getX(), size, array.getX() + array.getWidth(), size));
        }
        Rectangle truss = new Rectangle(0.78 * size, 0.94 * size, 0.44 * size, 0.12 * size);
        truss.setFill(frame);
        Rectangle module = new Rectangle(0.82 * size, 0.72 * size, 0.36 * size, 0.56 * size);
        module.setArcWidth(size * 0.12);
        module.setArcHeight(size * 0.12);
        module.setFill(accent);
        module.setStroke(Color.web("#102a43"));
        module.setStrokeWidth(Math.max(0.4, size * 0.06));
        glyph.getChildren().addAll(truss, module);
        return glyph;
    }

    private Group shipGlyph(double size, Color hull) {
        Group glyph = new Group();
        Polygon flame = new Polygon(0.1 * size, size, 0.43 * size, 0.78 * size,
                0.43 * size, 1.22 * size);
        flame.setFill(Color.web("#ff9f43", 0.9));
        Polygon body = new Polygon(0.22 * size, size, 1.67 * size, 0.82 * size,
                1.98 * size, size, 1.67 * size, 1.18 * size);
        body.setFill(hull);
        body.setStroke(Color.web("#102a43"));
        body.setStrokeWidth(Math.max(0.45, size * 0.08));
        Polygon canopy = new Polygon(1.23 * size, 0.92 * size, 1.53 * size, size,
                1.23 * size, 1.08 * size);
        canopy.setFill(Color.web("#7de3f4"));
        glyph.getChildren().addAll(flame, body, canopy);
        return glyph;
    }

    private Point2D markerPoint(GameState state, SolarSystem system, Asset asset,
                                com.spaceconquest.engine.ship.LocalSiteGeometry.Point physical,
                                double mapUnitsPerScreenPixel) {
        Point2D physicalPoint = SystemMapProjection.project(system, physical.xMeters(), physical.yMeters());
        if (asset.orbitBodyId() == null || asset.orbitBodyId().isBlank()) return physicalPoint;
        OrbitalBody body = OrbitalBody.find(state, system.id(), asset.orbitBodyId());
        if (body == null) return physicalPoint;
        LocalCenter center = bodyCenter(state, system, body);
        Point2D bodyPoint = SystemMapProjection.project(system, center.xMeters(), center.yMeters());
        double phase = Math.atan2(physical.yMeters() - center.yMeters(), physical.xMeters() - center.xMeters());
        double surfaceRadius = Math.max(2, body.diameter() / 2.0 / (body.moon() == null ? 10_000.0 : 2_000.0));
        double radialOffset = surfaceRadius + 8 * mapUnitsPerScreenPixel;
        Point2D stationPoint = bodyPoint.add(Math.cos(phase) * radialOffset, Math.sin(phase) * radialOffset);
        return asset.dockedShip() ? stationPoint.add(-Math.sin(phase) * 14 * mapUnitsPerScreenPixel,
                Math.cos(phase) * 14 * mapUnitsPerScreenPixel) : stationPoint;
    }

    private LocalCenter bodyCenter(GameState state, SolarSystem system, OrbitalBody body) {
        var planet = CircularOrbitalEphemeris.at(system, body.planet(), state.turn());
        if (body.moon() == null) return new LocalCenter(planet.xMeters(), planet.yMeters());
        double phase = LunarTransferComparison.moonPhase(system, body.planet(), body.moon(), state.turn());
        return new LocalCenter(planet.xMeters() + body.moon().distance() * 1000 * Math.cos(phase),
                planet.yMeters() + body.moon().distance() * 1000 * Math.sin(phase));
    }

    private void register(GameState state, Asset asset, Marker marker) {
        String category = LocalizationCatalog.text(asset.station()
                ? "ui.map.asset.station_category" : "ui.map.asset.ship_category");
        String details = LocalizationCatalog.format(asset.station()
                ? "ui.map.asset.station_details" : "ui.map.asset.ship_details",
                asset.label(), FleetDisplayNames.system(state, asset.systemId()), ownerName(state, asset.ownerId()));
        registry.register(asset.label(), marker.entity(), category, details);
    }

    private String assetLabel(GameState state, String name, String systemId) {
        return LocalizationCatalog.format("ui.map.asset.name", name, FleetDisplayNames.system(state, systemId));
    }

    private String ownerName(GameState state, String ownerId) {
        if (ownerId == null || ownerId.isBlank()) return LocalizationCatalog.text("ui.map.debris.unknown_owner");
        return state.empires().stream().filter(empire -> empire.id().equals(ownerId)).map(com.spaceconquest.engine.Empire::name)
                .findFirst().orElseGet(() -> state.corporations().stream()
                        .filter(corporation -> corporation.id().equals(ownerId)).map(com.spaceconquest.engine.Corporation::name)
                        .findFirst().orElse(LocalizationCatalog.text("ui.map.debris.unknown_owner")));
    }

    private void remove(String id, boolean destroyed) {
        Marker marker = liveMarkers.remove(id);
        if (marker == null) return;
        marker.stopAnimation();
        Point2D point = marker.position();
        registry.unregister(marker.name());
        marker.entity().removeFromWorld();
        if (destroyed && point != null) explosion(point);
    }

    private Set<String> wreckIds(GameState state, String playerId) {
        Set<String> ids = new HashSet<>();
        if (state == null || playerId == null) return ids;
        SpaceDebrisMapMarkers.visibleFields(state, playerId).stream()
                .map(SpaceDebrisField::id).forEach(id -> {
                    if (id.startsWith("wreck:station:")) ids.add("station:" + id.substring("wreck:station:".length()));
                    else if (id.startsWith("wreck:")) ids.add("ship:" + id.substring("wreck:".length()));
                });
        return ids;
    }

    private void explosion(Point2D point) {
        Circle flash = new Circle(13, 13, 13, Color.web("#ffb703", 0.9));
        flash.setStroke(Color.web("#fb5607"));
        flash.setStrokeWidth(3);
        Entity effect = entityBuilder().at(point.getX() - 13, point.getY() - 13)
                .view(flash).scaleOrigin(new Point2D(13, 13)).buildAndAttach();
        effect.getComponent(TypeComponent.class).setValue("ASSET_DESTRUCTION_EFFECT");
        FadeTransition fade = new FadeTransition(Duration.millis(850), flash);
        fade.setFromValue(1);
        fade.setToValue(0);
        fade.setOnFinished(event -> effect.removeFromWorld());
        fade.play();
    }

    private record Asset(String id, String label, String systemId, String ownerId,
                         FleetLocation location, boolean station, String orbitBodyId, boolean dockedShip,
                         boolean moving) {}
    private record LocalCenter(double xMeters, double yMeters) {}

    private static final class Marker {
        private final Entity entity;
        private final javafx.scene.Node shape;
        private final double size;
        private String name;
        private Point2D position;
        private Timeline animation;
        private long lastUpdateNanos = System.nanoTime();

        private Marker(Entity entity, javafx.scene.Node shape, String name, double size, Point2D position) {
            this.entity = entity;
            this.shape = shape;
            this.name = name;
            this.size = size;
            this.position = position;
        }

        private void updatePosition(Point2D target, boolean moving, boolean orientWithMovement,
                                    Consumer<Entity> focusRefresh) {
            long now = System.nanoTime();
            double animationMillis = Math.max(50, Math.min(360, (now - lastUpdateNanos) / 1_000_000.0 * 0.85));
            lastUpdateNanos = now;
            if (!moving || position.distance(target) < 0.15) {
                stopAnimation();
                position = target;
                entity.setPosition(target.getX() - size, target.getY() - size);
                if (orientWithMovement) shape.setRotate(0);
                return;
            }
            stopAnimation();
            Point2D start = position;
            double heading = Math.toDegrees(Math.atan2(target.getY() - start.getY(), target.getX() - start.getX()));
            if (orientWithMovement) shape.setRotate(heading);
            SimpleDoubleProperty progress = new SimpleDoubleProperty(0);
            progress.addListener((observable, previous, current) -> {
                position = start.interpolate(target, current.doubleValue());
                entity.setPosition(position.getX() - size, position.getY() - size);
                focusRefresh.accept(entity);
            });
            animation = new Timeline(new KeyFrame(Duration.millis(animationMillis),
                    new KeyValue(progress, 1.0, Interpolator.EASE_BOTH)));
            animation.setOnFinished(event -> {
                position = target;
                entity.setPosition(target.getX() - size, target.getY() - size);
                animation = null;
            });
            animation.play();
        }

        private void stopAnimation() {
            if (animation != null) animation.stop();
            animation = null;
        }

        private void rename(String value) { name = value; }
        private String name() { return name; }
        private double size() { return size; }
        private Entity entity() { return entity; }
        private Point2D position() { return position; }
    }
}
