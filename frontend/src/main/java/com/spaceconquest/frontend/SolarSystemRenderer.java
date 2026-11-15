package com.spaceconquest.frontend;

import com.almasb.fxgl.entity.Entity;
import com.almasb.fxgl.entity.components.TypeComponent;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.StellarAppearance;
import com.spaceconquest.engine.megastructure.Megastructure;
import com.spaceconquest.engine.ship.CircularOrbitalEphemeris;
import com.spaceconquest.engine.ship.LunarTransferComparison;
import javafx.scene.control.Tooltip;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static com.almasb.fxgl.dsl.FXGL.*;

/**
 * Renders a {@link SolarSystem} (its sun, planets, moons and megastructures) as FXGL entities
 * and registers every searchable body in the {@link GalaxyRegistry}.
 */
public class SolarSystemRenderer {
    private final SolarSystem solarSystem;
    private final GalaxyRegistry registry;
    private final List<Megastructure> megastructures;
    private final double campaignDays;

    public SolarSystemRenderer(SolarSystem solarSystem, GalaxyRegistry registry) {
        this(solarSystem, registry, List.of());
    }

    public SolarSystemRenderer(SolarSystem solarSystem, GalaxyRegistry registry, List<Megastructure> megastructures) {
        this(solarSystem, registry, megastructures, 0);
    }

    public SolarSystemRenderer(SolarSystem solarSystem, GalaxyRegistry registry, List<Megastructure> megastructures,
                              double campaignDays) {
        this.solarSystem = solarSystem;
        this.registry = registry;
        this.megastructures = megastructures != null ? megastructures : List.of();
        this.campaignDays = Math.max(0, campaignDays);
    }

    public void render() {
        displaySun();
        displayPlanets();
        displayMegastructures();
    }

    private void displaySun() {
        // Use a scale where 1,000,000 km = 15 pixels for the Sun's radius
        double sunRadius = (solarSystem.sunDiameter() / 2.0) / 1000000.0 * 15.0;

        // Position based on system coordinates in light-years.
        // Scale: 1 light-year = 2000 pixels for separation between systems.
        double lyScale = 2000.0;
        double offsetX = solarSystem.x() * lyScale;
        double offsetY = solarSystem.y() * lyScale;
        double offsetZ = solarSystem.z() * lyScale;

        // Apply a simple orthographic-ish projection for the 3D coordinates.
        // Y and Z contribute to the vertical position on screen.
        double x = (getAppWidth() / 2.0) + offsetX;
        double y = (getAppHeight() / 2.0) + (offsetY * 0.1) - (offsetZ * 0.2);

        Color starColor = Color.YELLOW;
        if (solarSystem.sunColor() != null) {
            try {
                starColor = Color.web(solarSystem.sunColor());
            } catch (IllegalArgumentException e) {
                // Keep default
            }
        }

        // Special rendering for black holes
        Entity sun;
        if (StellarAppearance.isBlackHole(solarSystem)) {
            // Draw an event horizon (black) with a small accretion disk hint (purple/dark blue border)
            Circle eventHorizon = new Circle(sunRadius, sunRadius, sunRadius, Color.BLACK);
            eventHorizon.setStroke(Color.DARKVIOLET);
            eventHorizon.setStrokeWidth(2.0);

            sun = entityBuilder()
                    .at(x - sunRadius, y - sunRadius)
                    .viewWithBBox(eventHorizon)
                    .with(new TypeComponent("STAR"))
                    .buildAndAttach();
        } else {
            sun = entityBuilder()
                    .at(x - sunRadius, y - sunRadius)
                    .viewWithBBox(new Circle(sunRadius, sunRadius, sunRadius, starColor))
                    .with(new TypeComponent("STAR"))
                    .buildAndAttach();
        }

        String systemName = systemName();
        // Label for zoom levels 7+
        entityBuilder()
                .at(x, y + sunRadius + 5)
                .view(getUIFactoryService().newText(systemName, Color.WHITE, 12.0))
                .with(new TypeComponent("SYSTEM_LABEL"))
                .scaleOrigin(new javafx.geometry.Point2D(0, 0))
                .buildAndAttach();

        String description = LocalizationCatalog.textOr("system." + solarSystem.id() + ".description",
                LocalizationCatalog.text("ui.map.system.description.generated"));
        String info = LocalizationCatalog.format("ui.map.info.star", systemName, description,
                solarSystem.sunMass(), solarSystem.sunDiameter(), solarSystem.planets().size());
        registry.register(systemName, sun, LocalizationCatalog.text("ui.map.category.star"), info);
        registerHover(sun, systemName);
    }

    private void displayPlanets() {
        List<Planet> planets = new ArrayList<>(solarSystem.planets());
        // Sort planets by distance for consistent rendering.
        planets.sort(Comparator.comparingDouble(Planet::distance));

        for (Planet planet : planets) {
            var orbit = CircularOrbitalEphemeris.at(solarSystem, planet, campaignDays);
            javafx.geometry.Point2D mapPosition = SystemMapProjection.project(solarSystem, orbit.xMeters(), orbit.yMeters());
            double x = mapPosition.getX();
            double y = mapPosition.getY();

            // Planet diameter scaling: 10,000 km = 1 pixel radius, minimum radius 2.
            double planetRadius = Math.max(2.0, (planet.diameter() / 2.0) / 10000.0);

            Circle planetCircle = new Circle(planetRadius, planetRadius, planetRadius, getPlanetColor(planet));
            if (planet.atmosphere() != null && !planet.atmosphere().equalsIgnoreCase("none")) {
                planetCircle.setStroke(getAtmosphereColor(planet.atmosphere()));
                planetCircle.setStrokeWidth(Math.max(1.0, planetRadius * 0.2));
            }

            Entity planetEntity = entityBuilder()
                    .at(x - planetRadius, y - planetRadius)
                    .viewWithBBox(planetCircle)
                    .buildAndAttach();

            String planetTypeId = planet.type() != null ? planet.type() : "planet";
            String planetType = LocalizationCatalog.textOr("planet.type." + planetTypeId.toLowerCase(java.util.Locale.ROOT)
                    + ".name", LocalizationCatalog.text("ui.map.unknown_planet_type"));
            String planetName = LocalizationCatalog.textOr("body." + planet.id() + ".name", planet.name());
            String atmosphere = atmosphereName(planet.atmosphere());
            String info = LocalizationCatalog.format("ui.map.info.planet", planetType, planetName,
                    planet.mass(), planet.gravity(), planet.distance(), planet.diameter(), planet.inclination(),
                    atmosphere, LocalizationCatalog.text(planet.hasLiquidWater() ? "ui.map.water.yes" : "ui.map.water.no"),
                    resourceNames(planet.resources()), planet.moons().size());
            registry.register(planetName, planetEntity, planetType, info);
            registerHover(planetEntity, planetName);

            displayMoons(planet);
        }
    }

    private void displayMegastructures() {
        if (megastructures == null || megastructures.isEmpty()) return;

        double lyScale = 2000.0;
        double centerX = (getAppWidth() / 2.0) + (solarSystem.x() * lyScale);
        double centerY = (getAppHeight() / 2.0) + (solarSystem.y() * lyScale * 0.1) - (solarSystem.z() * lyScale * 0.2);

        List<Megastructure> systemMegas = megastructures.stream()
                .filter(m -> m.systemId().equalsIgnoreCase(solarSystem.name()) ||
                        m.systemId().equalsIgnoreCase(solarSystem.name().toLowerCase().replace(" ", "_")))
                .toList();

        int index = 0;
        for (Megastructure mega : systemMegas) {
            double angle = (2 * Math.PI * index) / Math.max(1, systemMegas.size());
            double orbitRadius = 60.0 + (index * 25.0);
            double megaX = centerX + orbitRadius * Math.cos(angle);
            double megaY = centerY + (orbitRadius * 0.15) * Math.sin(angle);

            double visualSize = mega.isOperational() ? 14.0 : 10.0;
            Circle visualShape = new Circle(visualSize / 2.0);

            if (mega.isOperational()) {
                visualShape.setFill(Color.GOLD);
                visualShape.setStroke(Color.CYAN);
                visualShape.setStrokeWidth(2.0);
            } else {
                visualShape.setFill(Color.DARKORANGE);
                visualShape.setStroke(Color.WHITE);
                visualShape.setStrokeWidth(1.5);
                visualShape.getStrokeDashArray().addAll(3.0, 3.0);
            }

            Entity megaEntity = entityBuilder()
                    .at(megaX - visualSize / 2.0, megaY - visualSize / 2.0)
                    .viewWithBBox(visualShape)
                    .with(new TypeComponent("MEGASTRUCTURE"))
                    .buildAndAttach();

            String megaType = MegastructureDisplayNames.type(mega.type());
            String status = LocalizationCatalog.text(mega.isOperational()
                    ? "ui.map.megastructure.operational" : "ui.map.megastructure.under_construction");
            String info = LocalizationCatalog.format("ui.map.info.megastructure", mega.name(), megaType,
                    status, mega.currentStage(), mega.totalStages(), systemName(), mega.energyYieldKw(), mega.habitableCapacity());
            registry.register(mega.name(), megaEntity, LocalizationCatalog.text("ui.map.category.megastructure"), info);
            registerHover(megaEntity, LocalizationCatalog.format("ui.map.megastructure.hover", mega.name(), status));
            index++;
        }
    }

    private void displayMoons(Planet planet) {
        List<Moon> moons = planet.moons();
        if (moons == null || moons.isEmpty()) return;

        for (Moon moon : moons) {
            double phase = LunarTransferComparison.moonPhase(solarSystem, planet, moon, campaignDays);
            var parentOrbit = CircularOrbitalEphemeris.at(solarSystem, planet, campaignDays);
            double moonRadiusMeters = moon.distance() * 1000.0;
            javafx.geometry.Point2D mapPosition = SystemMapProjection.project(solarSystem,
                    parentOrbit.xMeters() + moonRadiusMeters * Math.cos(phase),
                    parentOrbit.yMeters() + moonRadiusMeters * Math.sin(phase));
            double mx = mapPosition.getX();
            double my = mapPosition.getY();

            // Moon diameter scaling: 2,000 km = 1 pixel radius, minimum 1.
            double moonRadius = Math.max(1.0, (moon.diameter() / 2.0) / 2000.0);

            Entity moonEntity = entityBuilder()
                    .at(mx - moonRadius, my - moonRadius)
                    .viewWithBBox(new Circle(moonRadius, moonRadius, moonRadius, Color.GRAY))
                    .buildAndAttach();

            String moonName = LocalizationCatalog.textOr("body." + moon.id() + ".name", moon.name());
            String planetName = LocalizationCatalog.textOr("body." + planet.id() + ".name", planet.name());
            String info = LocalizationCatalog.format("ui.map.info.moon", moonName, planetName, moon.mass(), moon.gravity(),
                    moon.distance(), moon.diameter(), atmosphereName(moon.atmosphere()),
                    LocalizationCatalog.text(moon.hasLiquidWater() ? "ui.map.water.yes" : "ui.map.water.no"),
                    resourceNames(moon.resources()));
            registry.register(moonName, moonEntity, LocalizationCatalog.text("ui.map.category.moon"), info);
            registerHover(moonEntity, moonName);
        }
    }

    /**
     * Installs a tooltip on the entity's view nodes so the body's name is shown
     * only when the mouse pointer hovers over it.
     */
    private void registerHover(Entity entity, String name) {
        Tooltip tooltip = new Tooltip(name);
        tooltip.setShowDelay(Duration.millis(100));
        entity.getViewComponent().getChildren().forEach(node ->
                Tooltip.install(node, tooltip));
    }

    private String systemName() {
        return LocalizationCatalog.textOr("system." + solarSystem.id() + ".name", solarSystem.name());
    }

    private static String atmosphereName(String atmosphere) {
        String id = atmosphere == null || atmosphere.isBlank() ? "none" : atmosphere.toLowerCase(java.util.Locale.ROOT);
        return LocalizationCatalog.textOr("atmosphere." + id + ".name", LocalizationCatalog.text("ui.map.unknown_atmosphere"));
    }

    private static String resourceNames(List<String> resourceIds) {
        if (resourceIds == null || resourceIds.isEmpty()) return LocalizationCatalog.text("ui.map.no_resources");
        return String.join(LocalizationCatalog.text("ui.map.list_separator"),
                resourceIds.stream().map(MaterialDisplayNames::name).toList());
    }

    private Color getAtmosphereColor(String atmosphere) {
        if (atmosphere == null) return Color.TRANSPARENT;
        String lower = atmosphere.toLowerCase();
        if (lower.contains("dense_co2")) return Color.LEMONCHIFFON;
        if (lower.contains("oxygen")) return Color.LIGHTBLUE;
        if (lower.contains("nitrogen")) return Color.POWDERBLUE;
        if (lower.contains("methane")) return Color.AQUAMARINE;
        if (lower.contains("hydrogen")) return Color.LIGHTSTEELBLUE;
        if (lower.contains("sulfur")) return Color.PALEGOLDENROD;
        return Color.LIGHTGRAY;
    }

    private Color getPlanetColor(Planet p) {
        Color baseColor = getBaseColor(p);

        // Adjust for resources (e.g., iron makes it reddish)
        if (p.resources() != null) {
            if (p.resources().contains("iron_ore")) {
                baseColor = baseColor.interpolate(Color.INDIANRED, 0.4);
            }
            if (p.resources().contains("sulfur") || p.resources().contains("refined_sulfur")) {
                baseColor = baseColor.interpolate(Color.GOLDENROD, 0.3);
            }
        }

        if (p.waterLevel() > 0) {
            // Blend with water color (Royal Blue) based on water level
            // We use a more subtle blend for Earth-like visuals
            return baseColor.interpolate(Color.ROYALBLUE, p.waterLevel() * 0.8);
        }
        return baseColor;
    }

    private Color getBaseColor(Planet p) {
        String type = p.type() != null ? p.type().toLowerCase() : "unknown";
        if (type.contains("gas")) return Color.ORANGERED;
        if (type.contains("ice")) return Color.LIGHTCYAN;
        if (type.contains("terrestrial")) return Color.FORESTGREEN;
        if (type.contains("desert")) return Color.SANDYBROWN;
        if (type.contains("ocean")) return Color.ROYALBLUE;
        if (type.contains("lava")) return Color.DARKRED;
        if (type.contains("barren")) return Color.SLATEGRAY;
        if (type.contains("toxic")) return Color.PALEGOLDENROD;
        if (type.contains("dwarf") || type.contains("protoplanet")) return Color.DARKGRAY;
        return Color.BEIGE;
    }
}
