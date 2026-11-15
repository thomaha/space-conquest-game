package com.spaceconquest.frontend;

import com.spaceconquest.engine.ship.CircularOrbitalEphemeris;
import com.spaceconquest.engine.ship.OrbitalFlight;
import com.spaceconquest.engine.ship.OrbitalJourneySnapshot;
import com.spaceconquest.engine.GameState;
import javafx.application.Platform;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** Canvas rendering of an immutable tick snapshot; all trajectory sampling runs on a worker. */
final class OrbitalJourneyDiagram {
    private OrbitalJourneyDiagram() {}

    static VBox create(OrbitalFlight flight) {
        return create(flight, null);
    }

    static VBox create(OrbitalFlight flight, GameState state) {
        var box = new VBox(4);
        box.setMinWidth(0);
        box.setId("orbital-journey-diagram");
        var description = new Label(LocalizationCatalog.text("ui.orbital_journey.loading"));
        description.setWrapText(true); description.setTextFill(Color.LIGHTCYAN);
        var canvas = new Canvas(520, 280);
        canvas.setId("orbital-journey-canvas");
        var maneuvers = new Label();
        maneuvers.setId("orbital-maneuver-timing");
        maneuvers.setWrapText(true); maneuvers.setTextFill(Color.LIGHTGRAY);
        String legendKey = flight.itinerary().docking() != null ? "ui.orbital_journey.legend.docking"
                : flight.itinerary().bodyCentered() ? flight.itinerary().lunarTransfer()
                ? "ui.orbital_journey.legend.lunar_transfer"
                : flight.itinerary().frame().kind() == OrbitalFlight.CenterKind.LUNAR
                ? "ui.orbital_journey.legend.lunar_parking" : "ui.orbital_journey.legend.planet_parking"
                : "ui.orbital_journey.legend.stellar";
        var legend = new Label(LocalizationCatalog.format("ui.orbital_journey.legend", LocalizationCatalog.text(legendKey)));
        legend.setWrapText(true); legend.setTextFill(Color.LIGHTGRAY);
        box.getChildren().addAll(description, canvas, maneuvers, legend);
        box.widthProperty().addListener((observable, oldWidth, width) -> {
            canvas.setWidth(Math.max(1, width.doubleValue()));
            if (canvas.getUserData() instanceof OrbitalJourneySnapshot snapshot) draw(canvas, snapshot, state);
        });
        FrontendWorkPool.supplyAsync(() -> OrbitalJourneySnapshot.from(flight)).whenComplete((snapshot, failure) -> Platform.runLater(() -> {
            if (failure != null) { description.setText(LocalizationCatalog.text("ui.orbital_journey.unavailable")); return; }
            canvas.setUserData(snapshot); draw(canvas, snapshot, state);
            description.setText(LocalizationCatalog.format("ui.orbital_journey.description",
                    bodyName(state, snapshot.sourceBodyId()), snapshot.sourceAltitudeKm(),
                    bodyName(state, snapshot.targetBodyId()), snapshot.targetAltitudeKm(), status(snapshot.status())));
            maneuvers.setText(snapshot.maneuvers().stream().map(event -> LocalizationCatalog.format(
                    "ui.orbital_journey.maneuver", maneuverName(event.name()), event.completed()
                            ? LocalizationCatalog.text("ui.orbital_journey.completed")
                            : event.abandoned() ? LocalizationCatalog.text("ui.orbital_journey.not_executed")
                            : countdown(event.daysUntil())))
                    .reduce((first, next) -> first + LocalizationCatalog.text("ui.orbital_journey.separator") + next).orElse(""));
            canvas.setAccessibleText(description.getText() + ". " + maneuvers.getText());
        }));
        return box;
    }

    private static String countdown(double days) {
        return LocalizationCatalog.format(days < 1 ? "ui.orbital_journey.in_hours" : "ui.orbital_journey.in_days",
                days < 1 ? Math.max(0, days * 24) : days);
    }

    private static String bodyName(GameState state, String bodyId) {
        if (bodyId == null || bodyId.isBlank()) return LocalizationCatalog.text("ui.orbital_journey.deep_space");
        String name = FleetDisplayNames.body(state, bodyId);
        return name.equals(LocalizationCatalog.text("ui.fleets.unknown_site"))
                ? LocalizationCatalog.text("ui.orbital_journey.unknown_body") : name;
    }

    private static String status(OrbitalFlight.Status status) {
        return LocalizationCatalog.text("ui.orbital_travel.status." + status.name().toLowerCase(Locale.ROOT));
    }

    private static String maneuverName(String name) {
        String key = switch (name) {
            case "Parent departure" -> "parent_departure";
            case "Lunar capture" -> "lunar_capture";
            case "Lunar escape" -> "lunar_escape";
            case "Parent circularization" -> "parent_circularization";
            case "Station rendezvous" -> "station_rendezvous";
            case "Docking or undocking approach" -> "docking_approach";
            case "Departure burn" -> "departure_burn";
            case "Circularization" -> "circularization";
            case "Escape" -> "escape";
            case "Capture" -> "capture";
            case "Arrival maneuver" -> "arrival";
            default -> "unknown";
        };
        return LocalizationCatalog.text("ui.orbital_journey.maneuver_name." + key);
    }

    private static void draw(Canvas canvas, OrbitalJourneySnapshot snapshot, GameState state) {
        var g = canvas.getGraphicsContext2D();
        double width = canvas.getWidth(), height = canvas.getHeight();
        g.setFill(Color.rgb(9, 19, 33)); g.fillRect(0, 0, width, height);
        double cx = width / 2, cy = height / 2;
        double scale = Math.max(1, Math.min(width - 36, height - 36)) / 2
                / (Math.max(snapshot.sourceRadiusMeters(), snapshot.targetRadiusMeters()) * 1.08);
        g.setStroke(Color.rgb(58, 76, 99)); g.setLineWidth(1);
        for (double radius : List.of(snapshot.sourceRadiusMeters(), snapshot.targetRadiusMeters()))
            g.strokeOval(cx - radius * scale, cy - radius * scale, radius * scale * 2, radius * scale * 2);
        path(g, snapshot.ballisticOrbit(), Color.rgb(88, 101, 116), cx, cy, scale);
        path(g, snapshot.transferArc(), Color.ORANGE, cx, cy, scale);
        g.setFill(snapshot.bodyCentered() ? Color.CORNFLOWERBLUE : Color.GOLD); g.fillOval(cx - 5, cy - 5, 10, 10);
        if (snapshot.bodyCentered()) g.fillText(bodyName(state, snapshot.frame().centerBodyId()), cx + 9, cy - 5);
        marker(g, snapshot.source(), LocalizationCatalog.text(snapshot.parkingTransfer()
                ? "ui.orbital_journey.departure_orbit" : "ui.orbital_journey.source_body"), Color.LIGHTBLUE, cx, cy, scale);
        marker(g, snapshot.target(), LocalizationCatalog.text(snapshot.parkingTransfer()
                ? "ui.orbital_journey.arrival_orbit" : "ui.orbital_journey.target_body"), Color.LIGHTGREEN, cx, cy, scale);
        double x = cx + snapshot.ship().xMeters() * scale, y = cy - snapshot.ship().yMeters() * scale;
        g.setStroke(snapshot.status() == OrbitalFlight.Status.MISSED || snapshot.status() == OrbitalFlight.Status.APPROACH_FAILED
                || snapshot.status() == OrbitalFlight.Status.WAITING_FAILED ? Color.SALMON : Color.WHITE);
        g.setLineWidth(2); g.strokeOval(x - 7, y - 7, 14, 14);
        double speed = snapshot.ship().speedMps();
        if (speed > 0) g.strokeLine(x, y, x + snapshot.ship().vxMps() / speed * 20, y - snapshot.ship().vyMps() / speed * 20);
    }

    private static void path(GraphicsContext g, List<OrbitalJourneySnapshot.Point> points, Color color,
                             double cx, double cy, double scale) {
        g.setStroke(color); g.setLineWidth(1); g.beginPath();
        var first = points.getFirst(); g.moveTo(cx + first.xMeters() * scale, cy - first.yMeters() * scale);
        for (var point : points) g.lineTo(cx + point.xMeters() * scale, cy - point.yMeters() * scale);
        g.stroke();
    }

    private static void marker(GraphicsContext g, CircularOrbitalEphemeris.State position, String name, Color color,
                               double cx, double cy, double scale) {
        double x = cx + position.xMeters() * scale, y = cy - position.yMeters() * scale;
        g.setFill(color); g.fillOval(x - 4, y - 4, 8, 8); g.fillText(name, x + 9, y - 5);
    }
}
