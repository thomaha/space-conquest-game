package com.spaceconquest.frontend;

import com.almasb.fxgl.app.GameApplication;
import com.almasb.fxgl.app.GameSettings;
import com.almasb.fxgl.entity.Entity;
import com.almasb.fxgl.entity.components.TypeComponent;
import com.spaceconquest.engine.GalaxyGenerator;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.combat.FleetEngagementRecord;
import com.spaceconquest.engine.combat.CombatProjectileEvent;
import com.spaceconquest.engine.ship.FleetLocation;
import javafx.application.Platform;
import javafx.animation.FadeTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.Group;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Line;
import javafx.util.Duration;
import javafx.geometry.Point2D;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.paint.Color;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.almasb.fxgl.dsl.FXGL.*;

/**
 * FXGL entry point. Wires together the galaxy registry, renderer, camera
 * controller and HUD, delegating all behaviour to those collaborators.
 */
public class Main extends GameApplication {
    private static final Logger logger = LogManager.getLogger(Main.class);
    private static final Pattern PROJECTILE_FLIGHT_SECONDS = Pattern.compile("([0-9]+(?:\\.[0-9]+)?) seconds to impact");

    private final GalaxyRegistry registry = new GalaxyRegistry();
    private final SpaceDebrisMapMarkers debrisMarkers = new SpaceDebrisMapMarkers();
    private final SystemAssetMapMarkers systemAssetMarkers = new SystemAssetMapMarkers();
    private final CameraController camera = new CameraController(registry);
    private final com.spaceconquest.engine.SpaceConquestEngine engine = new com.spaceconquest.engine.SpaceConquestEngine();
    private GameHud hud;
    private GalaxyGenerator generator;
    private List<SolarSystem> currentSolarSystems = List.of();
    private final List<SolarSystemRenderer> systemRenderers = new ArrayList<>();
    private double displayedCelestialTurn = Double.NaN;
    private final Map<String, Entity> combatMarkers = new HashMap<>();
    private final Map<String, Entity> combatParticipantMarkers = new HashMap<>();
    private final Map<String, Point2D> combatParticipantPositions = new HashMap<>();
    private final Map<String, ProjectileAnimation> projectileAnimations = new HashMap<>();
    private final CombatPresentationTracker combatPresentationTracker = new CombatPresentationTracker();
    private final CombatFocusTracker combatFocusTracker = new CombatFocusTracker();
    private String lastCombatPresentationKey = "";
    private record ProjectileAnimation(Entity effect, TranslateTransition transition, Point2D target) {}
    private volatile boolean activeCampaign;
    private GameStartScenario currentScenario = GameStartScenario.PRE_SPACE_FLIGHT;

    public com.spaceconquest.engine.SpaceConquestEngine getEngine() {
        return engine;
    }

    public List<SolarSystem> getSolarSystems() {
        return currentSolarSystems;
    }

    public void focusCombat(FleetEngagementRecord encounter, GameState state) {
        if (encounter == null) return;
        combatFocusTracker.select(encounter);
        String playerId = hud == null ? null : hud.getMenubar().getPlayerEmpireId();
        String key = combatPresentationStateKey(state, playerId, latestPlayerEncounter(state, playerId));
        if (!key.equals(lastCombatPresentationKey)) showCombatPresentation(encounter, state, key);
        else updateCombatHudFocus(encounter, state);
        SolarSystem system = currentSolarSystems.stream().filter(item -> encounter.systemId().equals(item.id()))
                .findFirst().orElse(null);
        if (system != null) {
            camera.gotoEntity(system.name(), 5);
        }
    }

    public void updateCombatPresentation(GameState state, String playerEmpireId) {
        if (state == null || playerEmpireId == null) return;
        if (Double.compare(displayedCelestialTurn, state.turn()) != 0) {
            systemRenderers.forEach(renderer -> renderer.updatePositions(state.turn()));
            displayedCelestialTurn = state.turn();
        }
        systemAssetMarkers.update(state, playerEmpireId, currentSolarSystems, registry,
                camera.mapUnitsPerScreenPixel(), camera::refreshFocusedEntityPosition);
        debrisMarkers.update(state, playerEmpireId, currentSolarSystems, registry);
        camera.rescaleMapMarkers();
        camera.refreshFocusedEntityPosition();
        FleetEngagementRecord focus = combatFocusTracker.resolve(state, playerEmpireId);
        if (focus == null) return;
        String key = combatPresentationStateKey(state, playerEmpireId,
                latestPlayerEncounter(state, playerEmpireId));
        if (key.equals(lastCombatPresentationKey)) return;
        showCombatPresentation(focus, state, key);
    }

    private void showCombatPresentation(FleetEngagementRecord encounter, GameState state, String key) {
        lastCombatPresentationKey = key;
        String playerId = hud == null ? null : hud.getMenubar().getPlayerEmpireId();
        List<FleetEngagementRecord> updatedEncounters = updatedPlayerEncounters(state, playerId);
        List<FleetEngagementRecord> activeEncounters = CombatStartTracker.ongoingPlayerEncounters(state,
                playerId);
        displayCombatEncounters(activeEncounters, encounter, state);
        updateCombatHudFocus(encounter, state);
        for (FleetEngagementRecord updated : updatedEncounters) {
            if (activeEncounters.stream().noneMatch(active -> sameEncounter(active, updated))
                    && !sameEncounter(encounter, updated)) displayCombatParticipants(updated, state,
                    CombatStartTracker.latestPlayerEncounters(state, playerId));
            if (hasWeaponFire(updated) || !updated.projectileEvents().isEmpty()) showWeaponFireEffect(updated, state);
        }
    }

    private List<FleetEngagementRecord> updatedPlayerEncounters(GameState state, String playerId) {
        return combatPresentationTracker.update(state, playerId);
    }

    private void restoreActiveCombatPresentation(GameState state, List<FleetEngagementRecord> encounters) {
        if (encounters == null || encounters.isEmpty()) return;
        FleetEngagementRecord focusedEncounter = encounters.getLast();
        combatFocusTracker.select(focusedEncounter);
        String playerId = hud == null ? null : hud.getMenubar().getPlayerEmpireId();
        lastCombatPresentationKey = combatPresentationStateKey(state, playerId, latestPlayerEncounter(state, playerId));
        displayCombatEncounters(encounters, null, state);
        updateCombatHudFocus(focusedEncounter, state);
    }

    private void updateCombatHudFocus(FleetEngagementRecord encounter, GameState state) {
        if (hud == null || encounter == null) return;
        String playerId = hud.getMenubar().getPlayerEmpireId();
        List<FleetEngagementRecord> activeEncounters = CombatStartTracker.ongoingPlayerEncounters(state, playerId);
        hud.showCombatFocus(encounter, state, activeEncounters, selected -> focusCombat(selected, state));
    }

    private void displayCombatEncounters(List<FleetEngagementRecord> activeEncounters,
                                         FleetEngagementRecord focusedEncounter, GameState state) {
        String playerId = hud == null ? null : hud.getMenubar().getPlayerEmpireId();
        CombatStartTracker.latestPlayerEncounters(state, playerId).forEach(this::processResolvedProjectileEffects);
        combatMarkers.values().forEach(marker -> marker.setVisible(false));
        clearCombatParticipantMarkers();
        List<FleetEngagementRecord> layoutEncounters = new ArrayList<>(activeEncounters);
        if (focusedEncounter != null && activeEncounters.stream()
                .noneMatch(item -> sameEncounter(item, focusedEncounter))) layoutEncounters.add(focusedEncounter);
        for (FleetEngagementRecord active : activeEncounters) {
            displayCombatParticipants(active, state, layoutEncounters);
        }
        if (focusedEncounter != null && activeEncounters.stream().noneMatch(item -> sameEncounter(item, focusedEncounter))) {
            displayCombatParticipants(focusedEncounter, state, layoutEncounters);
        }
        if (focusedEncounter != null) displayCombatMarker(focusedEncounter);
        for (FleetEngagementRecord active : activeEncounters) displayCombatMarker(active);
        List<FleetEngagementRecord> projectileEncounters = focusedEncounter == null
                ? activeEncounters : activeEncounters.stream().filter(item -> !sameEncounter(item, focusedEncounter)).toList();
        for (FleetEngagementRecord active : projectileEncounters) showStableProjectiles(active);
        if (focusedEncounter != null) showStableProjectiles(focusedEncounter);
    }

    private void showStableProjectiles(FleetEngagementRecord encounter) {
        if (encounter.activeProjectiles().isEmpty()) return;
        Point2D attacker = combatParticipantPositions.get(combatParticipantKey(encounter, encounter.attackerFleetId()));
        Point2D defender = combatParticipantPositions.get(combatParticipantKey(encounter, encounter.defenderFleetId()));
        if (attacker != null && defender != null) showStableProjectileEffects(encounter, attacker, defender);
    }

    private void displayCombatMarker(FleetEngagementRecord encounter) {
        Entity marker = combatMarkers.get(encounter.systemId());
        if (marker != null) marker.setVisible(true);
    }

    private boolean sameEncounter(FleetEngagementRecord first, FleetEngagementRecord second) {
        return encounterPair(first).equals(encounterPair(second));
    }

    private String encounterPair(FleetEngagementRecord encounter) {
        return CombatPresentationTracker.encounterPair(encounter);
    }

    private String combatPresentationStateKey(GameState state, String playerId, FleetEngagementRecord latest) {
        List<FleetEngagementRecord> active = CombatStartTracker.ongoingPlayerEncounters(state, playerId);
        String activeKey = active.stream().map(this::combatPresentationKey)
                .collect(java.util.stream.Collectors.joining("|"));
        String latestKey = latest == null ? "" : combatPresentationKey(latest);
        return playerRecordCount(state, playerId) + ":active:" + activeKey + ":latest:" + latestKey;
    }

    private String combatPresentationKey(FleetEngagementRecord encounter) {
        return CombatPresentationTracker.presentationKey(encounter);
    }

    private String combatParticipantKey(FleetEngagementRecord encounter, String participantId) {
        return encounterPair(encounter) + ":" + participantId;
    }

    private void displayCombatParticipants(FleetEngagementRecord encounter, GameState state,
                                          List<FleetEngagementRecord> layoutEncounters) {
        displayCombatParticipant(encounter, state, encounter.attackerFleetId(), "#582323", layoutEncounters);
        displayCombatParticipant(encounter, state, encounter.defenderFleetId(), "#163d2b", layoutEncounters);
    }

    private void displayCombatParticipant(FleetEngagementRecord encounter, GameState state, String participantId,
                                          String fillColor, List<FleetEngagementRecord> layoutEncounters) {
        SolarSystem system = currentSolarSystems.stream().filter(item -> encounter.systemId().equals(item.id()))
                .findFirst().orElse(null);
        if (system == null) return;
        javafx.geometry.Point2D position = participantPosition(encounter, state, system, participantId);
        if (position == null) return;
        Label label = new Label(participantLabel(encounter, participantId, state));
        label.setTextFill(Color.WHITE);
        label.setPadding(new Insets(4, 6, 4, 6));
        label.setStyle("-fx-font-weight: bold; -fx-font-size: 12px; -fx-background-color: " + fillColor
                + "; -fx-border-color: white; -fx-border-width: 1; -fx-cursor: hand;");
        label.setOnMouseClicked(event -> {
            event.consume();
            focusCombat(encounter, state);
        });
        double horizontalOffset = CombatMarkerLayout.horizontalOffset(encounter, participantId);
        double verticalOffset = CombatMarkerLayout.verticalOffset(layoutEncounters, encounter, participantId);
        Entity marker = entityBuilder().at(position.getX() + 8 + horizontalOffset, position.getY() + 8 + verticalOffset)
                .view(label).with(new TypeComponent("COMBAT_PARTICIPANT")).buildAndAttach();
        String key = combatParticipantKey(encounter, participantId);
        combatParticipantMarkers.put(key, marker);
        combatParticipantPositions.put(key, position.add(8 + horizontalOffset, 8 + verticalOffset));
    }

    private javafx.geometry.Point2D participantPosition(FleetEngagementRecord encounter, GameState state,
                                                        SolarSystem system, String participantId) {
        var fleet = state == null ? null : state.fleets().stream().filter(item -> item.id().equals(participantId)
                && system.id().equals(item.currentSystemId())).findFirst().orElse(null);
        if (fleet != null) return projectLocation(state, system, fleet.location());
        var station = state == null ? null : state.orbitalStations().stream().filter(item -> item.id().equals(participantId)
                && system.id().equals(item.systemId())).findFirst().orElse(null);
        if (station != null) return projectLocation(state, system,
                FleetLocation.at(FleetLocation.Site.docked(station.id())));
        var independentPosition = CombatMapPosition.independentShip(state, system.id(), participantId);
        if (independentPosition != null) return SystemMapProjection.project(system,
                independentPosition.xMeters(), independentPosition.yMeters());
        if ("SURFACE_BATTERY".equals(encounter.siteKind()) && participantId.startsWith("surface-defense-")) {
            return projectLocation(state, system, FleetLocation.at(FleetLocation.Site.surface(encounter.siteEntityId())));
        }
        Entity star = registry.get(system.name());
        return star == null ? null : new javafx.geometry.Point2D(star.getCenter().getX(), star.getCenter().getY());
    }

    private javafx.geometry.Point2D projectLocation(GameState state, SolarSystem system, FleetLocation location) {
        var position = CombatMapPosition.location(state, system.id(), location);
        return position == null ? null : SystemMapProjection.project(system, position.xMeters(), position.yMeters());
    }

    private void clearCombatParticipantMarkers() {
        combatParticipantMarkers.values().forEach(Entity::removeFromWorld);
        combatParticipantMarkers.clear();
        combatParticipantPositions.clear();
    }

    private void clearProjectileAnimations() {
        projectileAnimations.values().forEach(animation -> {
            animation.transition().stop();
            animation.effect().removeFromWorld();
        });
        projectileAnimations.clear();
    }

    private String participantLabel(FleetEngagementRecord encounter, String participantId, GameState state) {
        String empireId = encounter.attackerFleetId().equals(participantId)
                ? encounter.attackerEmpireId() : encounter.defenderEmpireId();
        return CombatParticipantName.resolve(participantId, encounter.siteKind(), empireId, state);
    }

    private FleetEngagementRecord latestPlayerEncounter(GameState state, String playerEmpireId) {
        return state.fleetEngagements().stream().filter(record -> playerEmpireId.equals(record.attackerEmpireId())
                        || playerEmpireId.equals(record.defenderEmpireId()))
                .reduce((first, second) -> second).orElse(null);
    }

    private int playerRecordCount(GameState state, String playerEmpireId) {
        if (state == null || playerEmpireId == null) return 0;
        return (int) state.fleetEngagements().stream().filter(record -> playerEmpireId.equals(record.attackerEmpireId())
                || playerEmpireId.equals(record.defenderEmpireId())).count();
    }

    private boolean hasWeaponFire(FleetEngagementRecord encounter) {
        return encounter.combatEvents().stream().map(event -> event.toLowerCase(Locale.ROOT))
                .anyMatch(this::isWeaponFireEvent);
    }

    private void showWeaponFireEffect(FleetEngagementRecord encounter, GameState state) {
        Point2D attacker = combatParticipantPositions.get(combatParticipantKey(encounter, encounter.attackerFleetId()));
        Point2D defender = combatParticipantPositions.get(combatParticipantKey(encounter, encounter.defenderFleetId()));
        if (attacker == null || defender == null) return;
        List<String> fireEvents = encounter.combatEvents().stream()
                .filter(event -> isWeaponFireEvent(event.toLowerCase(Locale.ROOT)))
                .filter(event -> !event.toLowerCase(Locale.ROOT).contains("projectile launched")
                        || encounter.projectileEvents().isEmpty()).toList();
        int speedIndex = hud == null || hud.getMenubar() == null ? 1 : hud.getMenubar().getSpeedIndex();
        if (speedIndex == 0) {
            showIndividualFireCues(attacker, defender, fireEvents, encounter, state);
        } else {
            String event = fireEvents.isEmpty() ? "fire" : fireEvents.getLast().toLowerCase(Locale.ROOT);
            createWeaponFireCue(attacker, defender, event, false, 0, 750);
        }
        showStableProjectileEffects(encounter, attacker, defender);
    }

    private void showStableProjectileEffects(FleetEngagementRecord encounter, Point2D attacker, Point2D defender) {
        for (var event : encounter.projectileEvents()) {
            if (event.status() == CombatProjectileEvent.Status.LAUNCHED) {
                Point2D source = event.sourceFleetId().equals(encounter.defenderFleetId()) ? defender : attacker;
                Point2D target = source == attacker ? defender : attacker;
                var snapshot = encounter.activeProjectiles().stream().filter(item -> item.id().equals(event.projectileId())).findFirst().orElse(null);
                double total = snapshot == null ? Math.max(60, event.secondsRemaining()) : snapshot.initialFlightSeconds();
                createStableProjectileCue(event.projectileId(), source, target, event.secondsRemaining(), total, 0);
            }
        }
        for (var projectile : encounter.activeProjectiles()) {
            if (projectileAnimations.containsKey(projectile.id())) continue;
            Point2D source = projectile.sourceFleetId().equals(encounter.defenderFleetId()) ? defender : attacker;
            Point2D target = source == attacker ? defender : attacker;
            double progress = 1 - projectile.secondsRemaining() / projectile.initialFlightSeconds();
            createStableProjectileCue(projectile.id(), source, target, projectile.secondsRemaining(),
                    projectile.initialFlightSeconds(), progress);
        }
    }

    private void processResolvedProjectileEffects(FleetEngagementRecord encounter) {
        for (var event : encounter.projectileEvents()) {
            if (event.status() != CombatProjectileEvent.Status.IMPACTED
                    && event.status() != CombatProjectileEvent.Status.INTERCEPTED
                    && event.status() != CombatProjectileEvent.Status.DISCARDED) continue;
            ProjectileAnimation animation = projectileAnimations.remove(event.projectileId());
            if (animation == null) continue;
            animation.transition().stop();
            animation.effect().removeFromWorld();
            if (event.status() == CombatProjectileEvent.Status.IMPACTED) createProjectileImpactCue(animation.target(), 0);
        }
    }

    private void createStableProjectileCue(String id, Point2D source, Point2D target, double remainingSeconds,
                                          double totalSeconds, double progress) {
        if (id == null || source == null || target == null || projectileAnimations.containsKey(id)) return;
        double dx = target.getX() - source.getX(), dy = target.getY() - source.getY();
        if (Math.hypot(dx, dy) < 24) { dx = 24; dy = 12; }
        Line trajectory = new Line(0, 0, dx, dy);
        trajectory.setStroke(Color.CYAN.deriveColor(0, 1, 1, 0.35));
        trajectory.setStrokeWidth(1.5);
        trajectory.getStrokeDashArray().addAll(6.0, 5.0);
        javafx.scene.shape.Circle dot = new javafx.scene.shape.Circle(0, 0, 4, Color.CYAN);
        dot.setStroke(Color.WHITE);
        Entity effect = entityBuilder().at(source.getX(), source.getY()).view(new Group(trajectory, dot)).buildAndAttach();
        dot.setTranslateX(dx * Math.clamp(progress, 0, 1));
        dot.setTranslateY(dy * Math.clamp(progress, 0, 1));
        double rate = hud == null || hud.getMenubar() == null ? 3600.0
                : Math.max(1, MenubarClockController.speedForIndex(hud.getMenubar().getSpeedIndex()).getRateMultiplier() * 3600.0);
        TranslateTransition transition = new TranslateTransition(Duration.seconds(Math.max(.1, remainingSeconds / rate)), dot);
        transition.setToX(dx); transition.setToY(dy);
        var animation = new ProjectileAnimation(effect, transition, target);
        projectileAnimations.put(id, animation);
        transition.setOnFinished(done -> { projectileAnimations.remove(id); effect.removeFromWorld(); });
        transition.play();
    }

    private boolean isWeaponFireEvent(String event) {
        return event.contains(" hit:") || event.contains(" missed:") || event.contains("projectile launched")
                || event.contains(" fired") || event.contains("intercepted ") || event.contains("projectiles reached");
    }

    private void showIndividualFireCues(Point2D attacker, Point2D defender, List<String> events,
                                        FleetEngagementRecord encounter, GameState state) {
        List<String> cues = events.isEmpty() ? List.of("fire") : events.stream().limit(3).toList();
        for (int index = 0; index < cues.size(); index++) {
            String event = cues.get(index).toLowerCase(Locale.ROOT);
            boolean reverse = fireFromDefender(event, encounter, state, index % 2 == 1);
            createWeaponFireCue(attacker, defender, event, reverse, index * 500.0, 180);
        }
    }

    private boolean fireFromDefender(String event, FleetEngagementRecord encounter, GameState state,
                                     boolean fallback) {
        String prefix = event.contains(":") ? event.substring(0, event.indexOf(':')).trim() : "";
        if (event.contains("projectile launched")) {
            if (fleetContainsShip(state, encounter.defenderFleetId(), prefix)) return true;
            if (fleetContainsShip(state, encounter.attackerFleetId(), prefix)) return false;
        } else if (event.contains("hit:") || event.contains("missed:")) {
            if (fleetContainsShip(state, encounter.attackerFleetId(), prefix)) return true;
            if (fleetContainsShip(state, encounter.defenderFleetId(), prefix)) return false;
        } else if (event.contains("intercepted ")) {
            if (prefix.equalsIgnoreCase(encounter.defenderFleetId())) return true;
            if (prefix.equalsIgnoreCase(encounter.attackerFleetId())) return false;
        } else {
            if (event.contains(encounter.defenderFleetId().toLowerCase(Locale.ROOT))) return false;
            if (event.contains(encounter.attackerFleetId().toLowerCase(Locale.ROOT))) return true;
        }
        return fallback;
    }

    private boolean fleetContainsShip(GameState state, String fleetId, String shipId) {
        return state != null && state.fleets().stream()
                .filter(fleet -> fleet.id().equals(fleetId))
                .flatMap(fleet -> fleet.ships().stream()).anyMatch(ship -> ship.id().equals(shipId));
    }

    private void createWeaponFireCue(Point2D attacker, Point2D defender, String event, boolean reverse,
                                     double delayMillis, double pulseMillis) {
        Point2D source = reverse ? defender : attacker;
        Point2D target = reverse ? attacker : defender;
        double dx = target.getX() - source.getX();
        double dy = target.getY() - source.getY();
        if (event.contains("projectile launched")) {
            if (Math.hypot(dx, dy) < 24) {
                dx = reverse ? -24 : 24;
                dy = 12;
            }
            createProjectileFlightCue(source, dx, dy, event, delayMillis);
            return;
        }
        if (event.contains("projectiles reached")) {
            createProjectileImpactCue(target, delayMillis);
            return;
        }
        double distance = Math.hypot(dx, dy);
        if (distance < 24) {
            dx = dx < 0 ? -24 : 24;
            dy = dy < 0 ? -12 : 12;
            distance = Math.hypot(dx, dy);
        }
        double normalX = -dy / Math.max(1, distance) * 3;
        double normalY = dx / Math.max(1, distance) * 3;
        Line underlay = new Line(0, 0, dx, dy);
        Color shotColor = weaponFireColor(event);
        underlay.setStroke(shotColor.darker());
        underlay.setStrokeWidth(4);
        Line firstShot = new Line(normalX, normalY, dx + normalX, dy + normalY);
        firstShot.setStroke(shotColor);
        firstShot.setStrokeWidth(2);
        Line secondShot = new Line(-normalX, -normalY, dx - normalX, dy - normalY);
        secondShot.setStroke(shotColor.brighter());
        secondShot.setStrokeWidth(2);
        Group volley = new Group(underlay, firstShot, secondShot);
        if (event.contains(" hit:") || event.contains("intercepted ")) {
            Polygon impact = new Polygon(dx, dy - 5, dx + 5, dy, dx, dy + 5, dx - 5, dy);
            impact.setFill(Color.WHITE);
            volley.getChildren().add(impact);
        }
        volley.setOpacity(pulseMillis < 750 ? 0 : 1);
        Entity effect = entityBuilder().at(source.getX(), source.getY()).view(volley).buildAndAttach();
        FadeTransition fade = new FadeTransition(Duration.millis(pulseMillis), volley);
        fade.setDelay(Duration.millis(delayMillis));
        fade.setFromValue(delayMillis > 0 || pulseMillis < 750 ? 0 : 1);
        fade.setToValue(1);
        if (pulseMillis >= 750) fade.setToValue(0);
        else {
            fade.setAutoReverse(true);
            fade.setCycleCount(2);
        }
        fade.setOnFinished(finished -> effect.removeFromWorld());
        fade.play();
    }

    private void createProjectileFlightCue(Point2D source, double dx, double dy, String event, double delayMillis) {
        Line trajectory = new Line(0, 0, dx, dy);
        trajectory.setStroke(Color.CYAN.deriveColor(0, 1, 1, 0.35));
        trajectory.setStrokeWidth(1.5);
        trajectory.getStrokeDashArray().addAll(6.0, 5.0);
        javafx.scene.shape.Circle projectile = new javafx.scene.shape.Circle(0, 0, 4, Color.CYAN);
        projectile.setStroke(Color.WHITE);
        Group flight = new Group(trajectory, projectile);
        Entity effect = entityBuilder().at(source.getX(), source.getY()).view(flight).buildAndAttach();
        double flightSeconds = projectileFlightSeconds(event);
        double gameSecondsPerRealSecond = 60.0;
        if (hud != null && hud.getMenubar() != null) {
            gameSecondsPerRealSecond = Math.max(1.0, MenubarClockController
                    .speedForIndex(hud.getMenubar().getSpeedIndex()).getRateMultiplier() * 3600.0);
        }
        double durationSeconds = Math.max(0.1, flightSeconds / gameSecondsPerRealSecond);
        javafx.animation.TranslateTransition transition = new javafx.animation.TranslateTransition(
                Duration.seconds(durationSeconds), projectile);
        transition.setDelay(Duration.millis(delayMillis));
        transition.setToX(dx);
        transition.setToY(dy);
        transition.setOnFinished(finished -> effect.removeFromWorld());
        transition.play();
    }

    private void createProjectileImpactCue(Point2D target, double delayMillis) {
        javafx.scene.shape.Circle impact = new javafx.scene.shape.Circle(0, 0, 7, Color.ORANGE);
        impact.setStroke(Color.WHITE);
        Entity effect = entityBuilder().at(target.getX(), target.getY()).view(impact).buildAndAttach();
        FadeTransition fade = new FadeTransition(Duration.millis(260), impact);
        fade.setDelay(Duration.millis(delayMillis));
        fade.setFromValue(0);
        fade.setToValue(1);
        fade.setAutoReverse(true);
        fade.setCycleCount(2);
        fade.setOnFinished(finished -> effect.removeFromWorld());
        fade.play();
    }

    private double projectileFlightSeconds(String event) {
        Matcher matcher = PROJECTILE_FLIGHT_SECONDS.matcher(event);
        if (!matcher.find()) return 60.0;
        try {
            double seconds = Double.parseDouble(matcher.group(1));
            return Double.isFinite(seconds) && seconds > 0 ? seconds : 60.0;
        } catch (NumberFormatException ignored) {
            return 60.0;
        }
    }

    private Color weaponFireColor(String event) {
        if (event.contains("missed")) return Color.ORANGE;
        if (event.contains("projectile launched") || event.contains(" fired")) return Color.CYAN;
        if (event.contains("intercepted ")) return Color.MEDIUMPURPLE;
        return Color.GOLD;
    }

    private void createCombatMarkers() {
        combatMarkers.clear();
        combatFocusTracker.reset();
        for (SolarSystem system : currentSolarSystems) {
            Entity star = registry.get(system.name());
            if (star == null) continue;
            Label markerLabel = new Label(LocalizationCatalog.text("ui.combat.marker"));
            markerLabel.setTextFill(Color.WHITE);
            markerLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-background-color: #9f2020;"
                    + " -fx-border-color: white; -fx-border-width: 1; -fx-padding: 3 6 3 6;");
            Entity marker = entityBuilder().at(star.getCenter().getX() + 16, star.getCenter().getY() - 26)
                    .view(markerLabel).with(new TypeComponent("COMBAT_INDICATOR")).buildAndAttach();
            marker.setVisible(false);
            combatMarkers.put(system.id(), marker);
        }
    }

    public GameStartScenario getCurrentScenario() {
        return currentScenario;
    }

    public boolean hasActiveCampaign() {
        return activeCampaign;
    }

    @Override
    protected void initSettings(GameSettings settings) {
        ScreenSettings screenSettings = ScreenSettingsManager.getInstance().getSettings();
        settings.setWidth(screenSettings.getWidth());
        settings.setHeight(screenSettings.getHeight());
        if (screenSettings.isFullscreen()) {
            settings.setFullScreenAllowed(true);
            settings.setFullScreenFromStart(true);
        }
        settings.setTitle(LocalizationCatalog.text("ui.application.title"));
        settings.setVersion("0.1");
        settings.setGameMenuEnabled(false);
        settings.setMainMenuEnabled(false);
    }

    @Override
    protected void initGame() {
        getGameScene().setBackgroundColor(Color.BLACK);
    }

    public void createNewGalaxy(int numSystems) {
        createNewGalaxy(numSystems, 0, GameStartScenario.PRE_SPACE_FLIGHT);
    }

    public void createNewGalaxy(int numSystems, GameStartScenario scenario) {
        createNewGalaxy(numSystems, 0, scenario);
    }

    public void createNewGalaxy(int numSystems, int numAIEmpires, GameStartScenario scenario) {
        activeCampaign = false;
        engine.stop();
        this.currentScenario = scenario != null ? scenario : GameStartScenario.PRE_SPACE_FLIGHT;
        GameStartScenario selectedScenario = this.currentScenario;
        if (hud != null && hud.getMenubar() != null) hud.getMenubar().invalidateWorldRefreshes();
        runSimulationTask(() -> {
            GameState newGameState;
            try {
                if (generator == null) generator = new GalaxyGenerator();
                newGameState = generator.generateGameState(numSystems, numAIEmpires, selectedScenario);
            } catch (IOException e) {
                logger.error("Failed to generate a new galaxy", e);
                return;
            }
            GameState activeState;
            LocalDateTime time;
            synchronized (engine) {
                engine.getGameClock().startNewCampaign(selectedScenario.startTime());
                engine.applyGameState(newGameState);
                engine.getGameClock().alignTurn(newGameState.turn());
                // Process staged empire-creation commands against the new world.
                if (hud != null && hud.getMenubar() != null && hud.getMenubar().getHumanController() != null) {
                    hud.getMenubar().getHumanController().getCommandQueue().processCommands(engine);
                }
                activeState = engine.getGameState();
                time = engine.getGameClock().getGameTime();
            }
            Platform.runLater(() -> displayWorld(activeState, time, 1));
        });
    }

    public void loadGame(String saveName) {
        if (hud != null && hud.getMenubar() != null) hud.getMenubar().invalidateWorldRefreshes();
        runSimulationTask(() -> {
            try {
                com.spaceconquest.engine.SaveGameManager mgr = new com.spaceconquest.engine.SaveGameManager();
                java.io.File file = mgr.getSaveDirectory().resolve(saveName.endsWith(".scsave") ? saveName : saveName + ".scsave").toFile();
                if (file.exists()) {
                    com.spaceconquest.engine.SaveGame save = mgr.load(file);
                    LocalDateTime savedTime;
                    try {
                        savedTime = LocalDateTime.parse(save.gameTime());
                    } catch (DateTimeParseException | NullPointerException ignored) {
                        savedTime = save.resolvedCampaignStartTime();
                    }
                    if (savedTime.isBefore(save.resolvedCampaignStartTime())) {
                        savedTime = save.resolvedCampaignStartTime();
                    }
                    activeCampaign = false;
                    engine.stop();
                    GameState activeState;
                    synchronized (engine) {
                        engine.getGameClock().startNewCampaign(save.resolvedCampaignStartTime());
                        engine.getGameClock().restore(savedTime, MenubarClockController.speedForIndex(save.gameSpeed()));
                        engine.applyGameState(save.toGameState(engine.getGameClock().getCurrentTurn(), "RUNNING"));
                        activeState = engine.getGameState();
                    }
                    LocalDateTime restoredTime = savedTime;
                    Platform.runLater(() -> displayWorld(activeState, restoredTime, save.gameSpeed()));
                }
            } catch (IOException e) {
                logger.error("Failed to load save " + saveName, e);
            }
        });
    }

    public void saveGame(String saveName) {
        if (!activeCampaign) return;
        int speed = hud != null && hud.getMenubar() != null ? hud.getMenubar().getSpeedIndex() : 1;
        runSimulationTask(() -> {
            try {
                com.spaceconquest.engine.SaveGameManager mgr = new com.spaceconquest.engine.SaveGameManager();
                synchronized (engine) {
                    mgr.save(saveName, engine.getGameState(), speed,
                            engine.getGameClock().getGameTime().toString(),
                            engine.getGameClock().getCampaignStartTime().toString());
                }
                logger.info("Saved game successfully as: " + saveName);
            } catch (IOException e) {
                logger.error("Failed to save game as " + saveName, e);
            }
        });
    }

    public void quickSave() {
        if (!activeCampaign) return;
        int speed = hud != null && hud.getMenubar() != null ? hud.getMenubar().getSpeedIndex() : 1;
        runSimulationTask(() -> {
            try {
                com.spaceconquest.engine.SaveGameManager mgr = new com.spaceconquest.engine.SaveGameManager();
                synchronized (engine) {
                    mgr.quickSave(engine.getGameState(), speed,
                            engine.getGameClock().getGameTime().toString(),
                            engine.getGameClock().getCampaignStartTime().toString());
                }
                logger.info("Quick saved game successfully.");
            } catch (IOException e) {
                logger.error("Failed to quick save game", e);
            }
        });
    }

    private void runSimulationTask(Runnable task) {
        if (hud != null && hud.getMenubar() != null) {
            hud.getMenubar().submitSimulationTask(task);
        } else {
            task.run();
        }
    }

    private void displayWorld(GameState state, LocalDateTime time, int speed) {
        debrisMarkers.clear();
        systemAssetMarkers.clear();
        registry.clear();
        combatMarkers.clear();
        clearProjectileAnimations();
        clearCombatParticipantMarkers();
        systemRenderers.clear();
        getGameWorld().getEntitiesCopy().forEach(Entity::removeFromWorld);
        currentSolarSystems = state.solarSystems();
        displayedCelestialTurn = state.turn();
        for (SolarSystem system : currentSolarSystems) {
            SolarSystemRenderer renderer = new SolarSystemRenderer(system, registry, state.megastructures(), state.turn());
            renderer.render();
            systemRenderers.add(renderer);
        }
        String playerEmpire = hud == null ? null : hud.getMenubar().getPlayerEmpireId();
        systemAssetMarkers.update(state, playerEmpire, currentSolarSystems, registry,
                camera.mapUnitsPerScreenPixel(), camera::refreshFocusedEntityPosition);
        debrisMarkers.update(state, playerEmpire, currentSolarSystems, registry);
        createCombatMarkers();
        FleetEngagementRecord lastPlayerEncounter = latestPlayerEncounter(state, playerEmpire);
        lastCombatPresentationKey = combatPresentationStateKey(state, playerEmpire, lastPlayerEncounter);
        combatPresentationTracker.restore(state, playerEmpire);
        activeCampaign = true;
        engine.start();
        if (hud != null && hud.getMenubar() != null) {
            hud.getMenubar().setCampaignActive(true);
            hud.getMenubar().restoreTime(time, speed);
            hud.getMenubar().updateAllViews(state);
            hud.clearCombatFocus();
        }
        if (!currentSolarSystems.isEmpty()) {
            camera.gotoEntity(currentSolarSystems.getFirst().name(), 5);
        }
        List<FleetEngagementRecord> activeEncounters = hud != null && hud.getMenubar() != null
                ? hud.getMenubar().restoreCombatState(state) : null;
        restoreActiveCombatPresentation(state, activeEncounters);
        if (hud != null && hud.getMenubar() != null) hud.getMenubar().focusRestoredCombat(activeEncounters, state);
        camera.updateZoom();
    }

    @Override
    protected void initInput() {
        // Pressing Escape opens/closes the same Game Menu as the menubar button.
        onKeyDown(KeyCode.ESCAPE, () -> {
            if (hud != null && hud.getMenubar() != null) {
                hud.getMenubar().toggleGameMenu();
            }
        });

        // A single click on the map focuses on that point; a double-click on a
        // celestial body focuses on it (centered) at zoom level 1.
        getGameScene().getContentRoot().setOnMouseClicked(e -> {
            if (e.isConsumed() || e.getButton() != MouseButton.PRIMARY) {
                return;
            }
            if (hud != null && hud.getMenubar() != null && hud.getMenubar().isAnyOverlayVisible()) {
                return;
            }
            Point2D world = getInput().getMousePositionWorld();
            if (e.getClickCount() >= 2) {
                Entity hit = camera.findEntityAt(world);
                if (hit != null) {
                    camera.focusOnEntity(hit, 1);
                    return;
                }
            }
            camera.focusOnPoint(world);
        });

        getGameScene().getContentRoot().setOnScroll(e -> {
            if (e.isConsumed()) {
                return;
            }
            if (hud != null && hud.getMenubar() != null && hud.getMenubar().isAnyOverlayVisible()) {
                return;
            }
            if (e.getDeltaY() > 0) {
                camera.zoomIn();
            } else if (e.getDeltaY() < 0) {
                camera.zoomOut();
            }
        });
    }

    @Override
    protected void initUI() {
        hud = new GameHud(camera, registry);
        hud.build(this);
        hud.getMenubar().setCampaignActive(false);
        hud.getMenubar().toggleGameMenu();
    }

    @Override
    protected void initGameVars(Map<String, Object> vars) {
        vars.put("zoomLevel", camera.getZoomLevel());
    }

    public static void main(String[] args) {
        launch(args);
    }
}
