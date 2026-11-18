package com.spaceconquest.frontend;

import com.almasb.fxgl.entity.Entity;
import com.almasb.fxgl.entity.components.TypeComponent;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.combat.SpaceDebrisField;
import com.spaceconquest.engine.galaxy.SensorCoverage;
import com.spaceconquest.engine.ship.FleetLocation;
import javafx.scene.control.Tooltip;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.almasb.fxgl.dsl.FXGL.entityBuilder;

/** Shows known debris fields on the normal system map and registers their hazard details. */
final class SpaceDebrisMapMarkers {
    private final List<Entity> markers = new ArrayList<>();
    private final List<String> markerNames = new ArrayList<>();
    private final Map<String, Integer> siteMarkerCounts = new HashMap<>();
    private GalaxyRegistry registry;
    private String signature = "";

    void update(GameState state, String playerEmpireId, List<SolarSystem> systems, GalaxyRegistry targetRegistry) {
        registry = targetRegistry;
        List<SpaceDebrisField> visible = visibleFields(state, playerEmpireId);
        String next = signature(visible);
        if (next.equals(signature)) return;
        clear();
        signature = next;
        for (int index = 0; index < visible.size(); index++) render(state, systems, visible.get(index), index + 1);
    }

    void clear() {
        markers.forEach(Entity::removeFromWorld);
        markers.clear();
        if (registry != null) markerNames.forEach(registry::unregister);
        markerNames.clear();
        siteMarkerCounts.clear();
        signature = "";
    }

    static List<SpaceDebrisField> visibleFields(GameState state, String playerEmpireId) {
        if (state == null || playerEmpireId == null) return List.of();
        return state.fleetEngagements().stream().flatMap(record -> record.debrisFields().stream())
                .filter(field -> knownToPlayer(state, field, playerEmpireId))
                .collect(java.util.stream.Collectors.toMap(SpaceDebrisField::id, field -> field, (first, last) -> last))
                .values().stream().sorted(Comparator.comparing(SpaceDebrisField::systemId)
                        .thenComparing(SpaceDebrisField::id)).toList();
    }

    private static boolean knownToPlayer(GameState state, SpaceDebrisField field, String playerEmpireId) {
        if (playerEmpireId.equals(field.ownerEntityId()) || state.corporations().stream()
                .anyMatch(corporation -> corporation.id().equals(field.ownerEntityId())
                        && playerEmpireId.equals(corporation.empireId()))) return true;
        boolean witnessed = state.fleetEngagements().stream().filter(record -> record.debrisFields().stream()
                        .anyMatch(item -> item.id().equals(field.id())))
                .anyMatch(record -> playerEmpireId.equals(record.attackerEmpireId())
                        || playerEmpireId.equals(record.defenderEmpireId()));
        if (witnessed) return true;
        FleetLocation.Site site = site(field);
        return site != null && SensorCoverage.covers(state, playerEmpireId, field.systemId(), FleetLocation.at(site));
    }

    private static FleetLocation.Site site(SpaceDebrisField field) {
        try {
            return switch (FleetLocation.Kind.valueOf(field.siteKind())) {
                case SURFACE -> FleetLocation.Site.surface(field.siteEntityId());
                case ORBIT -> FleetLocation.Site.orbit(field.siteEntityId());
                case DOCKED -> FleetLocation.Site.docked(field.siteEntityId());
                case DEEP_SPACE -> FleetLocation.Site.deepSpace(field.siteEntityId());
            };
        } catch (IllegalArgumentException | NullPointerException invalidSite) {
            return null;
        }
    }

    private String signature(List<SpaceDebrisField> fields) {
        return fields.stream().map(field -> field.id() + ":" + field.systemId() + ":" + field.siteKind()
                        + ":" + field.siteEntityId() + ":" + field.origin() + ":" + field.debrisMassKg()
                        + ":" + field.hazardMassKg())
                .collect(java.util.stream.Collectors.joining("|"));
    }

    private void render(GameState state, List<SolarSystem> systems, SpaceDebrisField field, int number) {
        SolarSystem system = systems.stream().filter(item -> item.id().equals(field.systemId())).findFirst().orElse(null);
        FleetLocation.Site site = site(field);
        if (system == null || site == null) return;
        var physical = field.origin() == null
                ? CombatMapPosition.location(state, system.id(), FleetLocation.at(site)) : field.origin();
        if (physical == null) return;
        var point = SystemMapProjection.project(system, physical.xMeters(), physical.yMeters());
        String siteKey = field.systemId() + ":" + field.siteKind() + ":" + field.siteEntityId();
        String markerKey = field.origin() == null ? siteKey : siteKey + ":" + field.origin();
        int index = siteMarkerCounts.merge(markerKey, 1, Integer::sum) - 1;
        if (index > 0) {
            double angle = index * 2.399963229728653;
            double radius = 8 + 3 * Math.sqrt(index);
            point = point.add(Math.cos(angle) * radius, Math.sin(angle) * radius);
        }
        Circle shape = new Circle(5, 5, 5, Color.web("#d35400"));
        shape.setStroke(Color.web("#ffeaa7"));
        shape.setStrokeWidth(1.5);
        Entity marker = entityBuilder().at(point.getX() - 5, point.getY() - 5).viewWithBBox(shape)
                .scaleOrigin(new javafx.geometry.Point2D(5, 5)).buildAndAttach();
        marker.getComponent(TypeComponent.class).setValue("SPACE_DEBRIS");
        String name = LocalizationCatalog.format("ui.map.debris.name", number);
        String owner = ownerName(state, field.ownerEntityId());
        String location = FleetDisplayNames.site(state, site);
        String info = LocalizationCatalog.format("ui.map.debris.details", FleetDisplayNames.system(state, system.id()),
                location, owner, field.debrisMassKg(),
                field.recoverableMaterialsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                field.destructionSeverity() * 100);
        registry.register(name, marker, LocalizationCatalog.text("ui.map.debris.category"), info);
        markerNames.add(name);
        Tooltip tooltip = new Tooltip(LocalizationCatalog.format("ui.map.debris.tooltip", name, field.hazardMassKg()));
        tooltip.setShowDelay(Duration.millis(100));
        marker.getViewComponent().getChildren().forEach(node -> Tooltip.install(node, tooltip));
        markers.add(marker);
    }

    private static String ownerName(GameState state, String ownerId) {
        if (state == null || ownerId == null || ownerId.isBlank())
            return LocalizationCatalog.text("ui.map.debris.unknown_owner");
        return state.empires().stream().filter(empire -> empire.id().equals(ownerId)).map(com.spaceconquest.engine.Empire::name)
                .findFirst().orElseGet(() -> state.corporations().stream()
                        .filter(corporation -> corporation.id().equals(ownerId))
                        .map(com.spaceconquest.engine.Corporation::name).findFirst()
                        .orElse(LocalizationCatalog.text("ui.map.debris.unknown_owner")));
    }
}
