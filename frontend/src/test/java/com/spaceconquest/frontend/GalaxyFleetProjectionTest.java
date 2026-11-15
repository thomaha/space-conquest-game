package com.spaceconquest.frontend;

import com.spaceconquest.engine.ship.Fleet;
import javafx.geometry.Point2D;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GalaxyFleetProjectionTest {
    @Test
    void projectionUsesCapturedViewportAndFleetCoordinates() {
        var fleet = new Fleet("fleet", "Fleet", "owner", "unknown-system", null,
                10, -4, 0, false, "PASSIVE", List.of());
        var viewport = new GalaxyFleetProjection.Viewport(100, 80, 5, -3, 2);

        var positions = GalaxyFleetProjection.project(List.of(), List.of(fleet), List.of(), List.of(), viewport);

        assertEquals(new Point2D(85, 25), positions.fleets().get("fleet"));
        assertEquals(viewport, positions.viewport());
    }
}
