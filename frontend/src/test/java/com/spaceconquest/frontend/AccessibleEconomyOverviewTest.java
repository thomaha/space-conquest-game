package com.spaceconquest.frontend;

import com.spaceconquest.frontend.empire.EconomyCards;
import com.spaceconquest.frontend.empire.EmpireView;
import com.spaceconquest.frontend.empire.SystemEconomyReport;
import com.spaceconquest.frontend.empire.Tab;
import com.spaceconquest.engine.SpaceConquestEngine;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertTrue;

class AccessibleEconomyOverviewTest {
    private static final Color APP_SURFACE = Color.web("#101b30");

    @BeforeAll
    static void initializeJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException alreadyInitialized) {
            // The JavaFX toolkit is already available to this test process.
        }
    }

    @Test
    void systemEconomyTextKeepsNormalTextContrastOnActualCardSurfaces() {
        SystemEconomyReport report = new SystemEconomyReport("sol", "Sol", "terran_confederation", "Terran Confederation",
                1000, 1, 1, 500, 50, 20, 5, 0, 0, 75,
                10, 5, 2, 17, 58, 0, 0, 0.1, null, true);
        VBox root = new VBox(8, EconomyCards.createSystemEconomyOverviewCard(report),
                EconomyCards.createSystemRevenuesCard(report), EconomyCards.createSystemExpensesCard(report));
        AccessibleUi.apply(root);
        new Scene(root, 900, 800, APP_SURFACE);
        root.applyCss();
        root.layout();

        assertTrue(root.lookupAll(".label").stream().map(Label.class::cast)
                .anyMatch(label -> label.getText().equals(LocalizationCatalog.format(
                        "ui.economy.system.local_reserves", "0"))));
        assertTreeContrast(root);
    }

    @Test
    void unpaidSystemDebtShowsAHighContrastFiscalWarning() {
        SystemEconomyReport report = new SystemEconomyReport("sol", "Sol", "terran_confederation", "Terran Confederation",
                1000, 1, 1, 500, 50, 20, 5, 0, 0, 75,
                10, 5, 2, 17, -17, 1_000, 0, 0.20, null, true);
        VBox root = new VBox(EconomyCards.createSystemEconomyOverviewCard(report));
        AccessibleUi.apply(root);
        new Scene(root, 900, 800, APP_SURFACE);
        root.applyCss();
        root.layout();

        assertTrue(root.lookupAll(".label").stream().map(Label.class::cast)
                .anyMatch(label -> label.getText().contains("Fiscal warning")));
        assertTreeContrast(root);
    }

    @Test
    void imperialEconomyViewTextKeepsNormalTextContrast() {
        SpaceConquestEngine engine = SpaceConquestEngine.fromSolScenario();
        engine.stepTurn();
        EmpireView view = new EmpireView(null);
        view.initializeAfterConstruction();
        view.setPlayerEmpireId("terran_confederation");
        view.updateData(engine.getGameState());
        view.show(Tab.ECONOMY);
        VBox root = view.getRoot();
        new Scene(root, 1200, 900, APP_SURFACE);
        root.applyCss();
        root.layout();

        assertTreeContrast(root);
    }

    @Test
    void planetOverviewAndPeopleTextKeepNormalTextContrast() {
        SpaceConquestEngine engine = SpaceConquestEngine.fromSolScenario();
        engine.stepTurn();
        EmpireView view = new EmpireView(null);
        view.initializeAfterConstruction();
        view.updateData(engine.getGameState());
        view.show(Tab.PLANETS);
        VBox root = view.getRoot();
        new Scene(root, 1100, 800, APP_SURFACE);
        root.applyCss();
        root.layout();
        assertTreeContrast(root);

        VBox tab = (VBox) root.getChildren().get(2);
        HBox planets = (HBox) tab.getChildren().getFirst();
        VBox main = (VBox) planets.getChildren().get(1);
        ScrollPane detail = (ScrollPane) main.getChildren().getFirst();
        VBox bodyContent = (VBox) ((VBox) detail.getContent()).getChildren().getFirst();
        HBox pages = (HBox) bodyContent.getChildren().get(1);
        ((Button) pages.getChildren().get(1)).fire();
        root.applyCss();
        root.layout();
        assertTreeContrast(root);
    }

    private static void assertTreeContrast(VBox root) {
        root.lookupAll(".label").stream().map(Label.class::cast)
                .filter(label -> !label.getText().isBlank())
                .forEach(label -> assertContrast(label.getTextFill(), compositeSurface(label), label.getText()));
        root.lookupAll("Text").stream().map(Text.class::cast)
                .filter(text -> !text.getText().isBlank())
                .forEach(text -> assertContrast(text.getFill(), compositeSurface(text), text.getText()));
    }

    private static void assertContrast(Paint foreground, Color background, String content) {
        Color text = (Color) foreground;
        assertTrue(contrast(text, background) >= 4.5,
                () -> "Text contrast " + contrast(text, background) + " for '" + content + "' " + text + " on " + background);
    }

    private static Color compositeSurface(Node node) {
        var layers = new ArrayList<Region>();
        for (Node current = node; current != null; current = current.getParent()) {
            if (current instanceof Region region && region.getBackground() != null) layers.add(region);
        }
        Color surface = APP_SURFACE;
        for (int index = layers.size() - 1; index >= 0; index--) {
            Region region = layers.get(index);
            for (BackgroundFill fill : region.getBackground().getFills()) {
                if (fill.getFill() instanceof Color color) surface = blend(color, surface);
            }
        }
        return surface;
    }

    private static Color blend(Color foreground, Color background) {
        double opacity = foreground.getOpacity();
        return new Color(foreground.getRed() * opacity + background.getRed() * (1 - opacity),
                foreground.getGreen() * opacity + background.getGreen() * (1 - opacity),
                foreground.getBlue() * opacity + background.getBlue() * (1 - opacity), 1);
    }

    private static double contrast(Color first, Color second) {
        double a = luminance(first);
        double b = luminance(second);
        return (Math.max(a, b) + .05) / (Math.min(a, b) + .05);
    }

    private static double luminance(Color color) {
        return .2126 * linear(color.getRed()) + .7152 * linear(color.getGreen()) + .0722 * linear(color.getBlue());
    }

    private static double linear(double channel) {
        return channel <= .04045 ? channel / 12.92 : Math.pow((channel + .055) / 1.055, 2.4);
    }
}
