package com.spaceconquest.frontend.empire;

import javafx.application.Platform;
import javafx.scene.layout.HBox;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.scene.control.ScrollPane;
import com.spaceconquest.engine.economy.SystemEconomy;
import com.spaceconquest.engine.SpaceConquestEngine;
import com.spaceconquest.frontend.empire.EconomySubView;
import com.spaceconquest.frontend.empire.EmpireView;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EconomyTabLayoutTest {
    @BeforeAll
    static void initializeJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException alreadyInitialized) {
            // The JavaFX toolkit is already available to this test process.
        }
    }

    @Test
    void smallPopulationBudgetsUseTwoDecimalsAndLocaleParsing() {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            String displayed = SystemEconomyWorkbenchCard.formatCredits(0.012);
            assertEquals("0,01", displayed);
            assertEquals(0.01, SystemEconomyWorkbenchCard.parseCredits(displayed), 1e-9);
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    void stacksAndRestoresFinancialCardsAtTheResponsiveBreakpoint() {
        VBox container = new VBox();
        HBox row = new HBox();
        VBox revenues = new VBox();
        VBox expenses = new VBox();

        EconomyTab.arrangeResponsivePair(container, row, revenues, expenses, 899);

        assertEquals(2, container.getChildren().size());
        assertEquals(revenues, container.getChildren().get(0));
        assertEquals(expenses, container.getChildren().get(1));

        EconomyTab.arrangeResponsivePair(container, row, revenues, expenses, 900);

        assertEquals(1, container.getChildren().size());
        assertEquals(row, container.getChildren().getFirst());
        assertEquals(2, row.getChildren().size());
        assertEquals(revenues, row.getChildren().get(0));
        assertEquals(expenses, row.getChildren().get(1));
    }

    @Test
    void fiscalWorkbenchUsesWrappingRowsAndProportionalSliderColumns() {
        SystemEconomy economy = SystemEconomy.createDefault("sol", "terran_confederation", 7_800_000_000L);
        SystemEconomyReport report = new SystemEconomyReport("sol", "Sol", "terran_confederation", "Terran Confederation",
                7_800_000_000L, 1, 1, 1000, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0.1, economy, true);
        VBox card = SystemEconomyWorkbenchCard.createCard(report, new VBox(), new VBox(), new VBox(),
                () -> {}, new com.spaceconquest.frontend.empire.EmpireView(null));

        FlowPane budgetControls = (FlowPane) card.getChildren().get(2);
        var budgetField = (javafx.scene.control.TextField) budgetControls.getChildren().stream()
                .filter(javafx.scene.control.TextField.class::isInstance).findFirst().orElseThrow();
        assertEquals(SystemEconomyWorkbenchCard.formatCredits(economy.budgetAtPopulation(report.systemPopulation())),
                budgetField.getText());
        assertTrue(card.getChildren().get(2) instanceof FlowPane);
        GridPane sliders = (GridPane) card.getChildren().get(3);
        assertEquals(3, sliders.getColumnConstraints().size());
        assertEquals(100.0, sliders.getColumnConstraints().stream()
                .mapToDouble(javafx.scene.layout.ColumnConstraints::getPercentWidth).sum(), 0.001);
        var staffing = (VBox) card.getChildren().stream()
                .filter(node -> "system-education-staffing".equals(node.getId()))
                .findFirst().orElseThrow();
        assertEquals("system-education-staffing", staffing.getId());
        var scientists = (javafx.scene.control.Label) staffing.getChildren().get(1);
        assertEquals(com.spaceconquest.frontend.LocalizationCatalog.format(
                "ui.economy.workbench.education_staffing_unrecorded",
                com.spaceconquest.frontend.LocalizationCatalog.text("ui.economy.workbench.scientists"),
                com.spaceconquest.engine.economy.EducationStaffing.fundedPositions(economy).scientists()), scientists.getText());
        assertEquals(4, card.getChildren().stream().filter(FlowPane.class::isInstance).count());
    }

    @Test
    void systemSelectorWrapsAndUsesClearPolicyDescription() {
        SpaceConquestEngine engine = SpaceConquestEngine.fromSolScenario();
        EmpireView view = new EmpireView(null);
        view.updateData(engine.getGameState());
        view.setEconomySubView(EconomySubView.SYSTEM);

        VBox tab = new EconomyTab(view).buildEconomyTabContent();
        VBox systemContainer = (VBox) tab.getChildren().get(1);
        ScrollPane scroll = (ScrollPane) systemContainer.getChildren().getFirst();
        VBox reportContent = (VBox) scroll.getContent();

        assertTrue(reportContent.getChildren().getFirst() instanceof FlowPane);
        FlowPane selector = (FlowPane) reportContent.getChildren().getFirst();
        assertTrue(selector.getChildren().stream().filter(javafx.scene.control.Label.class::isInstance)
                .map(javafx.scene.control.Label.class::cast)
                .anyMatch(label -> label.getText().contains("Set public budget and tax policy for this system")));
        @SuppressWarnings("unchecked")
        var systemCombo = (javafx.scene.control.ComboBox<String>) selector.getChildren().stream()
                .filter(javafx.scene.control.ComboBox.class::isInstance).findFirst().orElseThrow();
        assertEquals(List.of("sol"), systemCombo.getItems());
        assertEquals("Sol", systemCombo.getConverter().toString("sol"));
    }
}
