package com.spaceconquest.frontend;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.frontend.empire.EmpireView;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class AccessibleIndustryLayoutTest {
    @BeforeAll static void start() throws Exception {
        DataModelLoader.loadTechnologies(); DataModelLoader.loadMaterials();
        var ready = new CountDownLatch(1);
        try { Platform.startup(ready::countDown); } catch (IllegalStateException running) { ready.countDown(); }
        assertTrue(ready.await(5, TimeUnit.SECONDS));
    }
    private void fx(Runnable action) throws Exception {
        var done = new CompletableFuture<Void>(); Platform.runLater(() -> {
            try { action.run(); done.complete(null); } catch (Throwable failure) { done.completeExceptionally(failure); }
        }); done.get(10, TimeUnit.SECONDS);
    }
    @Test void applicationCapabilitiesProduceAllFiveOrderedGroupsAndTransportBuildChoices() throws Exception {
        assertEquals(FacilityListGroups.Type.FACTORY, FacilityListGroups.type("alloy_steel"));
        assertEquals(FacilityListGroups.Type.FARM, FacilityListGroups.type("industrial_soil_cultivation"));
        assertEquals(FacilityListGroups.Type.MINE, FacilityListGroups.type("mining_outpost"));
        assertEquals(FacilityListGroups.Type.POWER, FacilityListGroups.type("solar_power"));
        assertEquals(FacilityListGroups.Type.TRANSPORT, FacilityListGroups.type("cargo_terminal"));
        var choices = FactoryBuildBrowser.choices(world(), "owner", "earth");
        assertEquals(EnumSet.allOf(FacilityListGroups.Type.class), choices.stream().map(c -> FacilityListGroups.type(c.application()))
                .collect(java.util.stream.Collectors.toSet()));
        var types = choices.stream().map(c -> FacilityListGroups.type(c.application())).toList();
        assertEquals(types.stream().sorted().toList(), types);
        assertTrue(choices.stream().filter(c -> FacilityListGroups.type(c.application()) == FacilityListGroups.Type.TRANSPORT)
                .allMatch(c -> c.application().infrastructureService() != null || c.application().shipyardTechnology() != null));
        fx(() -> {
            var panel = PlanetIndustryPanel.create(worldUnchecked(), "owner", "earth", this::worldUnchecked, c -> fail(), f -> new VBox(new Label(f.id())), new PlanetIndustryPanel.Selection());
            new Scene(panel, 1000, 750); panel.applyCss(); panel.layout();
            @SuppressWarnings("unchecked") var filter = (ComboBox<String>) panel.lookup("#planet-factory-type"); filter.setValue("Mine");
            @SuppressWarnings("unchecked") var list = (ListView<IndustrialFacility>) panel.lookup("#planet-factory-list");
            assertEquals(1, list.getItems().size()); assertEquals("mining_outpost", list.getItems().getFirst().applicationId());
            assertTrue(panel.lookupAll(".facility-group-heading").stream().anyMatch(node -> node instanceof Label label && label.getText().startsWith("Mines")));
            filter.setValue("Farm"); panel.applyCss(); panel.layout();
            assertEquals(List.of("industrial_soil_cultivation"), list.getItems().stream().map(IndustrialFacility::applicationId).toList());
            assertTrue(panel.lookupAll(".facility-group-heading").stream().anyMatch(node -> node instanceof Label label && label.getText().startsWith("Farms (1)")));
        });
    }
    @Test void selectingFirstFacilityHighlightsOnlyTheItemAndLeavesItsHeadingUnchanged() throws Exception {
        fx(() -> {
            var panel = PlanetIndustryPanel.create(worldUnchecked(), "owner", "earth", this::worldUnchecked,
                    c -> fail(), f -> new VBox(new Label(f.id())), new PlanetIndustryPanel.Selection());
            new Scene(panel, 1000, 750); panel.applyCss(); panel.layout();
            var list = (ListView<?>) panel.lookup("#planet-factory-list");
            list.getSelectionModel().selectFirst(); panel.applyCss(); panel.layout();
            var cell = list.lookupAll(".list-cell").stream().map(ListCell.class::cast)
                    .filter(c -> c.getIndex() == 0).findFirst().orElseThrow();
            var heading = (Label) cell.lookup(".facility-group-heading");
            var item = (Label) cell.lookup(".facility-item");
            assertEquals(Color.web("#243b53"), surface(heading));
            assertEquals(Color.web("#15233b"), surface(cell));
            assertEquals(Color.web("#245a81"), surface(item));
            list.getSelectionModel().select(1); panel.applyCss(); panel.layout();
            assertEquals(Color.web("#243b53"), surface(heading));
            assertEquals(Color.TRANSPARENT, surface(item));
        });
    }
    @Test void computedControlAndCommodityHeaderColorsMeetNormalTextContrastEvenWithOldInlineStyles() throws Exception {
        fx(() -> {
            var label = new Label("Low contrast before theming"); label.setStyle("-fx-text-fill: white; -fx-background-color: lightgrey;");
            var button = new Button("Action"); button.setStyle("-fx-background-color: #3498db; -fx-text-fill: white;");
            var input = new TextField(); input.setPromptText("Find a commodity");
            var commodity = PlanetCommodityTable.create(worldUnchecked(), "earth");
            var root = new VBox(8, label, button, input, commodity); AccessibleUi.apply(root);
            new Scene(root, 1100, 800); root.applyCss(); root.layout();
            assertContrast((Color) label.getTextFill(), surface(label)); assertContrast((Color) button.getTextFill(), surface(button));
            button.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("hover"), true); root.applyCss();
            assertContrast((Color) button.getTextFill(), surface(button));
            button.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("current-page"), true); root.applyCss();
            assertContrast((Color) button.getTextFill(), surface(button));
            var header = (Label) root.lookup(".column-header .label"); assertNotNull(header);
            assertContrast((Color) header.getTextFill(), surface(header));
            assertTrue(root.lookupAll(".column-header .label").stream().allMatch(node -> {
                var heading = (Label) node; return contrast((Color) heading.getTextFill(), surface(heading)) >= 4.5;
            }));
            assertContrast(Color.web("#b9c8d9"), surface(input));
        });
    }
    @Test void planetIndustryViewportAndSidebarScaleWithAvailableResolution() throws Exception {
        var state = world();
        fx(() -> {
            var view = new EmpireView(null); view.initializeAfterConstruction(); view.setPlayerEmpireId("owner"); view.updateData(state);
            view.show(com.spaceconquest.frontend.empire.Tab.PLANETS);
            var root = view.getRoot(); new Scene(root, 1100, 780); root.resize(1100, 780); root.applyCss(); root.layout();
            var planetRows = (HBox) ((VBox) root.getChildren().get(2)).getChildren().getFirst();
            var scroll = (ScrollPane) ((VBox) planetRows.getChildren().get(1)).getChildren().getFirst();
            var content = (VBox) ((VBox) scroll.getContent()).getChildren().getFirst();
            ((Button) ((HBox) content.getChildren().get(1)).getChildren().get(2)).fire(); root.applyCss(); root.layout();
            var list = (ListView<?>) root.lookup("#planet-factory-list"); assertNotNull(list); double first = list.getHeight();
            root.resize(1600, 1100); root.applyCss(); root.layout();
            assertTrue(list.getHeight() > first * 1.25, "Industry list must grow with viewport height");
            assertTrue(list.getHeight() > 450, "The larger viewport should display more than six rows");
            planetRows = (HBox) ((VBox) root.getChildren().get(2)).getChildren().getFirst();
            assertEquals(sidebarWidth(planetRows.getWidth()), ((VBox) planetRows.getChildren().getFirst()).getWidth(), 3);
            var columns = (GridPane) list.getParent();
            assertEquals(30, columns.getColumnConstraints().getFirst().getPercentWidth());
            assertEquals(columns.getWidth() * .3, list.getWidth(), 4);
        });
    }
    @Test void overviewSidebarKeepsItsShareAndContainsControlsAtDifferentResolutions() throws Exception {
        var state = world();
        fx(() -> {
            var view = new EmpireView(null); view.initializeAfterConstruction(); view.setPlayerEmpireId("owner"); view.updateData(state);
            view.show(com.spaceconquest.frontend.empire.Tab.PLANETS);
            var root = view.getRoot(); new Scene(root, 1100, 780);
            for (double width : new double[]{800, 1100, 1600}) {
                root.resize(width, 800); root.applyCss(); root.layout(); root.layout();
                var planets = (HBox) ((VBox) root.getChildren().get(2)).getChildren().getFirst();
                var sidebar = (VBox) planets.getChildren().getFirst(); var detail = planets.getChildren().get(1);
                assertEquals(sidebarWidth(planets.getWidth()), sidebar.getWidth(), 2, "Overview sidebar must remain readable and bounded at each resolution");
                assertTrue(sidebar.getLayoutX() + sidebar.getWidth() <= detail.getLayoutX() + .5);
                for (var child : sidebar.getChildren()) assertTrue(child.getBoundsInParent().getMaxX() <= sidebar.getWidth() + .5,
                        "Sidebar controls must not overflow behind the detail pane: " + child.getClass().getSimpleName());
                var scroll = (ScrollPane) sidebar.getChildren().get(2); var bodies = (VBox) scroll.getContent();
                for (var button : bodies.getChildren()) assertTrue(button.getBoundsInParent().getMaxX() <= scroll.getViewportBounds().getWidth() + 1,
                        "Planet entries must fit the sidebar viewport");
            }
        });
    }
    private static Color surface(Region node) { return (Color) node.getBackground().getFills().getLast().getFill(); }
    private static double sidebarWidth(double availableWidth) { return Math.clamp(availableWidth * .25, 180, 280); }
    private static void assertContrast(Color text, Color background) { assertTrue(contrast(text, background) >= 4.5, text + " on " + background); }
    private static double contrast(Color a, Color b) { double x = luminance(a), y = luminance(b); return (Math.max(x, y) + .05) / (Math.min(x, y) + .05); }
    private static double luminance(Color c) { return .2126 * linear(c.getRed()) + .7152 * linear(c.getGreen()) + .0722 * linear(c.getBlue()); }
    private static double linear(double channel) { return channel <= .04045 ? channel / 12.92 : Math.pow((channel + .055) / 1.055, 2.4); }
    private GameState worldUnchecked() { try { return world(); } catch (Exception failure) { throw new RuntimeException(failure); } }
    private GameState world() throws Exception {
        var ids = new ArrayList<String>(); for (var tech : DataModelLoader.loadTechnologies()) { ids.add(tech.id()); tech.applications().forEach(a -> ids.add(a.id())); }
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0, List.of("sol"), List.of(), Map.of(), ids, List.of());
        var facilities = List.of(new IndustrialFacility("factory", "earth", "alloy_steel", "owner", IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0),
                new IndustrialFacility("farm", "earth", "industrial_soil_cultivation", "owner", IndustrialFacility.PUBLIC_STATE, 1, 100, "farmer", false, 0),
                new IndustrialFacility("mine", "earth", "mining_outpost", "owner", IndustrialFacility.PUBLIC_STATE, 1, 100, "miner", false, 0),
                new IndustrialFacility("power", "earth", "solar_power", "owner", IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0),
                new IndustrialFacility("transport", "earth", "cargo_terminal", "owner", IndustrialFacility.PUBLIC_STATE, 1, 50, "technician", false, 0));
        var orders = new HashMap<String, MarketOrder>(); for (var material : DataModelLoader.loadMaterials()) orders.put(material.id(), new MarketOrder(material.id(), 1e6, 0, 1, 0));
        return GameState.builder().empires(List.of(owner)).solarSystems(DataModelLoader.loadSolarSystems()).industrialFacilities(facilities)
                .commercialHubs(List.of(new CommercialHub("market", "earth", 0, 1e12, 1e6 * orders.size(), 10, orders))).build();
    }
}
