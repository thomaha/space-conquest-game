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
import javafx.scene.Group;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.almasb.fxgl.dsl.FXGL.*;

/**
 * Renders a {@link SolarSystem} (its sun, planets, moons and megastructures) as FXGL entities
 * and registers every searchable body in the {@link GalaxyRegistry}.
 */
public class SolarSystemRenderer {
    private final SolarSystem solarSystem;
    private final GalaxyRegistry registry;
    private final List<Megastructure> megastructures;
    private double campaignDays;
    private final Map<String, Entity> planetEntities = new HashMap<>();
    private final Map<String, Planet> planetsById = new HashMap<>();
    private final Map<String, Circle> planetGlobes = new HashMap<>();
    private final Map<String, Entity> moonEntities = new HashMap<>();
    private final Map<String, Circle> moonGlobes = new HashMap<>();
    private final Map<String, Entity> moonOrbitEntities = new HashMap<>();
    private final Map<String, Moon> moonsById = new HashMap<>();
    private final Map<String, Planet> moonParentsById = new HashMap<>();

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
        displayPlanetOrbits();
        displayPlanets();
        displayMegastructures();
    }

    public void updatePositions(double currentCampaignDay) {
        campaignDays = Math.max(0, currentCampaignDay);
        for (Map.Entry<String, Planet> entry : planetsById.entrySet()) {
            var orbit = CircularOrbitalEphemeris.at(solarSystem, entry.getValue(), campaignDays);
            javafx.geometry.Point2D point = SystemMapProjection.project(solarSystem, orbit.xMeters(), orbit.yMeters());
            double extent = planetExtent(entry.getValue());
            planetEntities.get(entry.getKey()).setPosition(point.getX() - extent, point.getY() - extent);
            planetGlobes.get(entry.getKey()).setFill(planetSurfaceFill(entry.getValue(), lightAngle(point.getX(), point.getY())));
        }
        for (Map.Entry<String, Moon> entry : moonsById.entrySet()) {
            Planet parent = moonParentsById.get(entry.getKey());
            var parentOrbit = CircularOrbitalEphemeris.at(solarSystem, parent, campaignDays);
            double phase = LunarTransferComparison.moonPhase(solarSystem, parent, entry.getValue(), campaignDays);
            double offset = entry.getValue().distance() * 1000.0;
            javafx.geometry.Point2D point = SystemMapProjection.project(solarSystem,
                    parentOrbit.xMeters() + offset * Math.cos(phase), parentOrbit.yMeters() + offset * Math.sin(phase));
            placeMoonOrbit(entry.getKey(), parentOrbit.xMeters(), parentOrbit.yMeters(), offset);
            double extent = moonExtent(entry.getValue());
            moonEntities.get(entry.getKey()).setPosition(point.getX() - extent, point.getY() - extent);
            moonGlobes.get(entry.getKey()).setFill(moonSurfaceFill(entry.getValue(), lightAngle(point.getX(), point.getY())));
        }
    }

    private void displayPlanetOrbits() {
        javafx.geometry.Point2D center = systemScreenCenter();
        for (Planet planet : solarSystem.planets()) {
            javafx.geometry.Point2D sample = SystemMapProjection.project(solarSystem, planet.distance() * 1000.0, 0);
            double radiusX = Math.max(1, Math.abs(sample.getX() - center.getX()));
            double radiusY = radiusX * 0.05;
            addOrbitEntity(center, radiusX, radiusY, "PLANET_ORBIT_PATH");
        }
    }

    private void displayMoonOrbits(Planet planet) {
        var parentOrbit = CircularOrbitalEphemeris.at(solarSystem, planet, campaignDays);
        for (Moon moon : planet.moons()) {
            double offset = moon.distance() * 1000.0;
            javafx.geometry.Point2D pathCenter = SystemMapProjection.project(solarSystem,
                    parentOrbit.xMeters(), parentOrbit.yMeters());
            placeMoonOrbit(moon.id(), parentOrbit.xMeters(), parentOrbit.yMeters(), offset, pathCenter);
        }
    }

    private void placeMoonOrbit(String moonId, double parentX, double parentY, double offset) {
        placeMoonOrbit(moonId, parentX, parentY, offset,
                SystemMapProjection.project(solarSystem, parentX, parentY));
    }

    private void placeMoonOrbit(String moonId, double parentX, double parentY, double offset,
                                javafx.geometry.Point2D center) {
        javafx.geometry.Point2D xSample = SystemMapProjection.project(solarSystem, parentX + offset, parentY);
        javafx.geometry.Point2D ySample = SystemMapProjection.project(solarSystem, parentX, parentY + offset);
        double radiusX = Math.max(0.18, Math.abs(xSample.getX() - center.getX()));
        double radiusY = Math.max(0.1, Math.abs(ySample.getY() - center.getY()));
        Entity orbit = moonOrbitEntities.get(moonId);
        if (orbit == null) {
            orbit = addOrbitEntity(center, radiusX, radiusY, "MOON_ORBIT_PATH");
            moonOrbitEntities.put(moonId, orbit);
        } else {
            orbit.setPosition(center.getX() - radiusX, center.getY() - radiusY);
            var ellipse = (Ellipse) orbit.getViewComponent().getChildren().getFirst();
            ellipse.setCenterX(radiusX);
            ellipse.setCenterY(radiusY);
            ellipse.setRadiusX(radiusX);
            ellipse.setRadiusY(radiusY);
        }
    }

    private Entity addOrbitEntity(javafx.geometry.Point2D center, double radiusX, double radiusY, String type) {
        Ellipse path = new Ellipse(radiusX, radiusY, radiusX, radiusY);
        path.setFill(Color.TRANSPARENT);
        path.setStroke(Color.web("#9fb3c8", 0.18));
        path.setStrokeWidth(0.75);
        Entity entity = entityBuilder().at(center.getX() - radiusX, center.getY() - radiusY)
                .viewWithBBox(path).buildAndAttach();
        entity.getComponent(TypeComponent.class).setValue(type);
        return entity;
    }

    private javafx.geometry.Point2D systemScreenCenter() {
        double scale = 2000.0;
        return new javafx.geometry.Point2D(getAppWidth() / 2.0 + solarSystem.x() * scale,
                getAppHeight() / 2.0 + solarSystem.y() * scale * 0.1 - solarSystem.z() * scale * 0.2);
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

        Entity sun;
        if (StellarAppearance.isBlackHole(solarSystem)) {
            sun = blackHole(x, y, sunRadius);
        } else {
            sun = luminousStar(x, y, sunRadius, starColor);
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

            displayMoonOrbits(planet);
            Group planetView = planetView(planet, planetRadius, lightAngle(x, y));
            double extent = planetExtent(planet);
            Entity planetEntity = entityBuilder()
                    .at(x - extent, y - extent)
                    .viewWithBBox(planetView)
                    .buildAndAttach();
            planetEntities.put(planet.id(), planetEntity);
            planetsById.put(planet.id(), planet);

            String planetTypeId = planet.type() != null ? planet.type() : "planet";
            String planetType = LocalizationCatalog.textOr("planet.type." + planetTypeId.toLowerCase(java.util.Locale.ROOT)
                    + ".name", LocalizationCatalog.text("ui.map.unknown_planet_type"));
            String planetName = LocalizationCatalog.textOr("body." + planet.id() + ".name", planet.name());
            String atmosphere = atmosphereName(planet.atmosphere());
            String info = LocalizationCatalog.format("ui.map.info.planet", planetType, planetName,
                    planet.mass(), planet.gravity(), planet.distance(), planet.diameter(), planet.inclination(),
                    atmosphere, LocalizationCatalog.text(planet.hasLiquidWater() ? "ui.map.water.yes" : "ui.map.water.no"),
                    resourceNames(planet.resources()), planet.moons().size(),
                    LocalizationCatalog.text(planet.activeVolcanism()
                            ? "ui.map.volcanism.present" : "ui.map.volcanism.absent"),
                    planet.geothermalPotentialIndex());
            registry.register(planetName, planetEntity, planetType, info);
            registerHover(planetEntity, planetName);

            displayMoons(planet);
        }
    }

    private Entity luminousStar(double x, double y, double radius, Color color) {
        double extent = Math.max(5, radius * 2.3);
        double center = extent;
        Group view = new Group();
        view.getChildren().add(new Circle(center, center, radius * 2.3,
                radial(color.deriveColor(0, 1, 1, 0.34), Color.TRANSPARENT, 0.5, 0.5, 0.5)));
        Circle photosphere = new Circle(center, center, radius,
                radial(color.brighter(), color, 0.32, 0.28, 0.92));
        photosphere.setStroke(color.brighter().deriveColor(0, 1, 1, 0.8));
        photosphere.setStrokeWidth(Math.max(0.7, radius * 0.08));
        view.getChildren().add(photosphere);
        return entityBuilder().at(x - extent, y - extent).viewWithBBox(view)
                .with(new TypeComponent("STAR")).buildAndAttach();
    }

    private Entity blackHole(double x, double y, double radius) {
        double extent = Math.max(8, radius * 2.1);
        double center = extent;
        Group view = new Group();
        Ellipse disk = new Ellipse(center, center, radius * 2.05, Math.max(2, radius * 0.38));
        disk.setFill(new javafx.scene.paint.LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.DARKVIOLET.deriveColor(0, 1, 1, 0.08)),
                new Stop(0.35, Color.ORANGERED.deriveColor(0, 1, 1, 0.84)),
                new Stop(0.62, Color.MEDIUMPURPLE.deriveColor(0, 1, 1, 0.78)),
                new Stop(1, Color.DARKVIOLET.deriveColor(0, 1, 1, 0.08))));
        view.getChildren().add(disk);
        Circle lensingGlow = new Circle(center, center, radius * 0.88,
                radial(Color.MEDIUMPURPLE.deriveColor(0, 1, 1, 0.24), Color.TRANSPARENT, 0.5, 0.5, 0.8));
        Circle horizon = new Circle(center, center, Math.max(2, radius * 0.52), Color.BLACK);
        horizon.setStroke(Color.web("#e8b7ff"));
        horizon.setStrokeWidth(Math.max(0.8, radius * 0.08));
        view.getChildren().addAll(lensingGlow, horizon);
        return entityBuilder().at(x - extent, y - extent).viewWithBBox(view)
                .with(new TypeComponent("STAR")).buildAndAttach();
    }

    private Group planetView(Planet planet, double radius, double lightAngle) {
        double atmosphereRadius = radius * (hasAtmosphere(planet) ? 1.42 : 1.04);
        double center = atmosphereRadius;
        Group view = new Group();
        Color atmosphere = getAtmosphereColor(planet.atmosphere());
        if (hasAtmosphere(planet)) {
            view.getChildren().add(new Circle(center, center, atmosphereRadius,
                    radial(atmosphere.deriveColor(0, 1, 1,
                            CelestialAppearanceCatalog.value("atmosphereGlowOpacity", 0.3)),
                            Color.TRANSPARENT, 0.5, 0.5, 0.82)));
        }

        Color base = getPlanetColor(planet);
        Circle globe = new Circle(center, center, radius, planetSurfaceFill(planet, lightAngle));
        planetGlobes.put(planet.id(), globe);
        globe.setStroke(base.brighter().deriveColor(0, 1, 1, 0.65));
        globe.setStrokeWidth(Math.max(0.45, radius * 0.05));
        Group surface = new Group();
        addSurfaceDetail(surface, planet, center, radius, base);
        if (planet.activeVolcanism()) addVolcanicHotspots(surface, planet.id(), center, radius);
        surface.setClip(new Circle(center, center, radius * 0.96));
        view.getChildren().addAll(globe, surface);

        if (hasAtmosphere(planet)) {
            Circle shell = new Circle(center, center, radius * 1.08, Color.TRANSPARENT);
            shell.setStroke(atmosphere.deriveColor(0, 1, 1,
                    CelestialAppearanceCatalog.value("atmosphereShellOpacity", 0.82)));
            shell.setStrokeWidth(Math.max(0.65, radius * 0.13));
            view.getChildren().add(shell);
        }
        return view;
    }

    private void addSurfaceDetail(Group surface, Planet planet, double center, double radius, Color base) {
        String style = CelestialAppearanceCatalog.planet(planet.type()).surface();
        if ("BANDS".equals(style)) {
            for (int band = -2; band <= 2; band++) {
                double y = center + band * radius * 0.31;
                Ellipse stripe = new Ellipse(center, y, radius * 0.96, Math.max(0.25, radius * 0.09));
                stripe.setFill((band % 2 == 0 ? base.darker() : base.brighter()).deriveColor(0, 1, 1,
                        CelestialAppearanceCatalog.value("gasBandOpacity", 0.35)));
                surface.getChildren().add(stripe);
            }
            return;
        }
        if ("CRATERS".equals(style)) {
            addCraters(surface, planet.id(), center, radius);
            return;
        }
        if (planet.waterLevel() <= 0) return;
        Color land = base.interpolate(CelestialAppearanceCatalog.color("landColor"),
                CelestialAppearanceCatalog.value("landBlend", 0.46))
                .deriveColor(0, 1, 0.92, CelestialAppearanceCatalog.value("landOpacity", 0.58));
        int seed = Math.abs(planet.id().hashCode());
        for (int patch = 0; patch < 4; patch++) {
            double angle = ((seed >>> (patch * 5)) & 0xff) / 255.0 * Math.PI * 2;
            double distance = radius * (0.16 + ((seed >>> (patch * 3 + 2)) & 0x0f) / 48.0);
            Ellipse continent = new Ellipse(center + Math.cos(angle) * distance,
                    center + Math.sin(angle) * distance, radius * (0.15 + patch * 0.025),
                    radius * (0.08 + patch * 0.012));
            continent.setRotate((seed >>> (patch * 4)) % 80);
            continent.setFill(land);
            surface.getChildren().add(continent);
        }
    }

    private void addVolcanicHotspots(Group surface, String bodyId, double center, double radius) {
        int seed = Math.abs(bodyId.hashCode());
        Color hotspot = CelestialAppearanceCatalog.color("volcanismHotspotColor")
                .deriveColor(0, 1, 1, CelestialAppearanceCatalog.value("volcanismHotspotOpacity", 0.7));
        double hotspotRadius = Math.max(0.24,
                radius * CelestialAppearanceCatalog.value("volcanismHotspotRadiusFactor", 0.14));
        for (int index = 0; index < 2; index++) {
            double angle = ((seed >>> (index * 7)) & 0xff) / 255.0 * Math.PI * 2;
            double distance = radius * (0.18 + index * 0.16);
            Circle glow = new Circle(center + Math.cos(angle) * distance,
                    center + Math.sin(angle) * distance, hotspotRadius,
                    radial(hotspot, Color.TRANSPARENT, 0.5, 0.5, 0.9));
            surface.getChildren().add(glow);
        }
    }

    private void addCraters(Group surface, String bodyId, double center, double radius) {
        int seed = Math.abs(bodyId.hashCode());
        Color craterFill = CelestialAppearanceCatalog.color("craterFill")
                .deriveColor(0, 1, 1, CelestialAppearanceCatalog.value("craterFillOpacity", 0.18));
        Color craterRim = CelestialAppearanceCatalog.color("craterRim")
                .deriveColor(0, 1, 1, CelestialAppearanceCatalog.value("craterRimOpacity", 0.18));
        for (int index = 0; index < 4; index++) {
            double angle = ((seed >>> (index * 6)) & 0xff) / 255.0 * Math.PI * 2;
            double offset = radius * (0.12 + index * 0.11);
            Circle crater = new Circle(center + Math.cos(angle) * offset,
                    center + Math.sin(angle) * offset, radius * (0.10 + index * 0.018), craterFill);
            crater.setStroke(craterRim);
            crater.setStrokeWidth(Math.max(0.12, radius * 0.025));
            surface.getChildren().add(crater);
        }
    }

    private boolean hasAtmosphere(Planet planet) {
        return planet.atmosphere() != null && !planet.atmosphere().isBlank()
                && !planet.atmosphere().equalsIgnoreCase("none");
    }

    private double planetExtent(Planet planet) {
        double radius = Math.max(2.0, (planet.diameter() / 2.0) / 10000.0);
        return radius * (hasAtmosphere(planet) ? 1.42 : 1.04);
    }

    private double moonExtent(Moon moon) {
        double radius = Math.max(1.0, (moon.diameter() / 2.0) / 2000.0);
        boolean atmosphere = moon.atmosphere() != null && !moon.atmosphere().isBlank()
                && !moon.atmosphere().equalsIgnoreCase("none");
        return radius * (atmosphere ? 1.42 : 1.04);
    }

    private double lightAngle(double bodyX, double bodyY) {
        javafx.geometry.Point2D star = systemScreenCenter();
        return Math.atan2(star.getY() - bodyY, star.getX() - bodyX);
    }

    private double focusX(double angle) { return 0.5 + Math.cos(angle) * 0.22; }
    private double focusY(double angle) { return 0.5 + Math.sin(angle) * 0.22; }

    private RadialGradient planetSurfaceFill(Planet planet, double angle) {
        Color base = getPlanetColor(planet);
        return radial(base.brighter(), base.darker(), focusX(angle), focusY(angle), 0.94);
    }

    private RadialGradient moonSurfaceFill(Moon moon, double angle) {
        Color surface = CelestialAppearanceCatalog.color(moon.hasLiquidWater() ? "moonWaterColor" : "moonRockColor");
        return radial(surface.brighter(), surface.darker(), focusX(angle), focusY(angle), 0.94);
    }

    private RadialGradient radial(Color center, Color edge, double x, double y, double radius) {
        return new RadialGradient(0, 0, x, y, radius, true, CycleMethod.NO_CYCLE,
                new Stop(0, center), new Stop(1, edge));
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

            double moonExtent = moonExtent(moon);
            Entity moonEntity = entityBuilder()
                    .at(mx - moonExtent, my - moonExtent)
                    .viewWithBBox(moonView(moon, moonRadius, lightAngle(mx, my)))
                    .buildAndAttach();
            moonEntities.put(moon.id(), moonEntity);
            moonsById.put(moon.id(), moon);
            moonParentsById.put(moon.id(), planet);

            String moonName = LocalizationCatalog.textOr("body." + moon.id() + ".name", moon.name());
            String planetName = LocalizationCatalog.textOr("body." + planet.id() + ".name", planet.name());
            String info = LocalizationCatalog.format("ui.map.info.moon", moonName, planetName, moon.mass(), moon.gravity(),
                    moon.distance(), moon.diameter(), atmosphereName(moon.atmosphere()),
                    LocalizationCatalog.text(moon.hasLiquidWater() ? "ui.map.water.yes" : "ui.map.water.no"),
                    resourceNames(moon.resources()),
                    LocalizationCatalog.text(moon.activeVolcanism()
                            ? "ui.map.volcanism.present" : "ui.map.volcanism.absent"),
                    moon.geothermalPotentialIndex());
            registry.register(moonName, moonEntity, LocalizationCatalog.text("ui.map.category.moon"), info);
            registerHover(moonEntity, moonName);
        }
    }

    private Group moonView(Moon moon, double radius, double lightAngle) {
        boolean hasAtmosphere = moon.atmosphere() != null && !moon.atmosphere().isBlank()
                && !moon.atmosphere().equalsIgnoreCase("none");
        double extent = radius * (hasAtmosphere ? 1.42 : 1.04);
        double center = extent;
        Group view = new Group();
        if (hasAtmosphere) {
            Color air = getAtmosphereColor(moon.atmosphere());
            view.getChildren().add(new Circle(center, center, extent,
                    radial(air.deriveColor(0, 1, 1,
                            CelestialAppearanceCatalog.value("atmosphereMoonGlowOpacity", 0.25)),
                            Color.TRANSPARENT, 0.5, 0.5, 0.82)));
        }
        Circle globe = new Circle(center, center, radius, moonSurfaceFill(moon, lightAngle));
        moonGlobes.put(moon.id(), globe);
        Group craters = new Group();
        int seed = Math.abs(moon.id().hashCode());
        for (int index = 0; index < 3; index++) {
            double angle = ((seed >>> (index * 6)) & 0xff) / 255.0 * Math.PI * 2;
            double offset = radius * (0.15 + index * 0.13);
            Circle crater = new Circle(center + Math.cos(angle) * offset,
                    center + Math.sin(angle) * offset, Math.max(0.15, radius * (0.10 + index * 0.025)),
                    CelestialAppearanceCatalog.color("craterFill").deriveColor(0, 1, 1,
                            CelestialAppearanceCatalog.value("craterFillOpacity", 0.18)));
            crater.setStroke(CelestialAppearanceCatalog.color("craterRim").deriveColor(0, 1, 1,
                    CelestialAppearanceCatalog.value("craterRimOpacity", 0.18)));
            crater.setStrokeWidth(Math.max(0.12, radius * 0.025));
            craters.getChildren().add(crater);
        }
        if (moon.activeVolcanism()) addVolcanicHotspots(craters, moon.id(), center, radius);
        craters.setClip(new Circle(center, center, radius * 0.96));
        view.getChildren().addAll(globe, craters);
        if (hasAtmosphere) {
            Circle shell = new Circle(center, center, radius * 1.08, Color.TRANSPARENT);
            shell.setStroke(getAtmosphereColor(moon.atmosphere()).deriveColor(0, 1, 1,
                    CelestialAppearanceCatalog.value("atmosphereShellOpacity", 0.82)));
            shell.setStrokeWidth(Math.max(0.45, radius * 0.12));
            view.getChildren().add(shell);
        }
        return view;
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
        return CelestialAppearanceCatalog.atmosphere(atmosphere);
    }

    private Color getPlanetColor(Planet p) {
        Color baseColor = getBaseColor(p);

        // Adjust for resources (e.g., iron makes it reddish)
        if (p.resources() != null) {
            if (p.resources().contains("iron_ore")) {
                baseColor = baseColor.interpolate(CelestialAppearanceCatalog.color("ironTint"),
                        CelestialAppearanceCatalog.value("ironBlend", 0.4));
            }
            if (p.resources().contains("sulfur") || p.resources().contains("refined_sulfur")) {
                baseColor = baseColor.interpolate(CelestialAppearanceCatalog.color("sulfurTint"),
                        CelestialAppearanceCatalog.value("sulfurBlend", 0.3));
            }
        }

        if (p.waterLevel() > 0) {
            // Blend with water color (Royal Blue) based on water level
            // We use a more subtle blend for Earth-like visuals
            return baseColor.interpolate(CelestialAppearanceCatalog.color("waterColor"), p.waterLevel()
                    * CelestialAppearanceCatalog.value("waterBlend", 0.8));
        }
        return baseColor;
    }

    private Color getBaseColor(Planet p) {
        return CelestialAppearanceCatalog.planet(p.type()).color();
    }
}
