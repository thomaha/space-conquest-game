package com.spaceconquest.frontend.empire;

import javafx.application.Platform;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlanetsTabLayoutTest {
    @BeforeAll
    static void initializeJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException alreadyInitialized) {
            // The JavaFX toolkit is already available to this test process.
        }
    }

    @Test
    void stacksPlanetOverviewCardsWhenTheDetailViewportIsNarrow() {
        GridPane grid = new GridPane();
        VBox power = new VBox();
        VBox economy = new VBox();
        VBox surface = new VBox();

        PlanetsTab.arrangeOverviewGrid(grid, power, economy, surface, 759);

        assertEquals(0, GridPane.getColumnIndex(power));
        assertEquals(0, GridPane.getColumnIndex(economy));
        assertEquals(1, GridPane.getRowIndex(economy));
        assertEquals(2, GridPane.getRowIndex(surface));

        PlanetsTab.arrangeOverviewGrid(grid, power, economy, surface, 760);

        assertEquals(0, GridPane.getRowIndex(power));
        assertEquals(0, GridPane.getRowIndex(economy));
        assertEquals(1, GridPane.getColumnIndex(economy));
        assertEquals(2, GridPane.getColumnSpan(surface));
    }
}
