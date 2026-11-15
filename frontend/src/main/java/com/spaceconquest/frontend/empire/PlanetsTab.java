package com.spaceconquest.frontend.empire;

import com.spaceconquest.frontend.PlanetaryBodyEntry;
import com.spaceconquest.frontend.LocalizationCatalog;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

import java.util.List;

public class PlanetsTab {
    private final EmpireView parent;
    private Page currentPage = Page.OVERVIEW;

    private enum Page {
        OVERVIEW("ui.planet.page.overview.name"),
        PEOPLE("ui.planet.page.people.name"),
        INDUSTRIES("ui.planet.page.industries.name");

        private final String fieldId;

        Page(String fieldId) { this.fieldId = fieldId; }

        String displayName() { return LocalizationCatalog.text(fieldId); }
    }

    public PlanetsTab(EmpireView parent) {
        this.parent = parent;
    }

    public HBox buildPlanetsTabContent() {
        HBox container = new HBox(0);
        com.spaceconquest.frontend.AccessibleUi.apply(container);
        VBox.setVgrow(container, Priority.ALWAYS);

        VBox leftSidebar = new VBox(10);
        var sidebarWidth = javafx.beans.binding.Bindings.createDoubleBinding(
                () -> Math.clamp(container.getWidth() * 0.25, 180.0, 280.0), container.widthProperty());
        leftSidebar.prefWidthProperty().bind(sidebarWidth);
        leftSidebar.minWidthProperty().bind(sidebarWidth);
        leftSidebar.maxWidthProperty().bind(sidebarWidth);
        leftSidebar.setPadding(new Insets(6));
        leftSidebar.setStyle("-fx-background-color: rgba(15, 25, 45, 0.6); -fx-border-color: rgba(120, 170, 255, 0.2); -fx-border-width: 0 1 0 0;");

        ComboBox<FilterCategory> filterCombo = new ComboBox<>();
        filterCombo.getItems().addAll(FilterCategory.values());
        filterCombo.setValue(parent.getCurrentFilter());
        filterCombo.setMaxWidth(Double.MAX_VALUE);
        filterCombo.setMinWidth(0);
        filterCombo.setTooltip(new Tooltip(LocalizationCatalog.text("ui.planet.filter.accessible")));
        filterCombo.setAccessibleText(LocalizationCatalog.text("ui.planet.filter.accessible"));
        filterCombo.setOnAction(e -> {
            parent.setCurrentFilter(filterCombo.getValue());
        });

        ComboBox<SortOption> sortCombo = new ComboBox<>();
        sortCombo.getItems().addAll(SortOption.values());
        sortCombo.setValue(parent.getCurrentSort());
        sortCombo.setMaxWidth(Double.MAX_VALUE);
        sortCombo.setMinWidth(0);
        sortCombo.setTooltip(new Tooltip(LocalizationCatalog.text("ui.planet.sort.accessible")));
        sortCombo.setAccessibleText(LocalizationCatalog.text("ui.planet.sort.accessible"));
        sortCombo.setOnAction(e -> {
            parent.setCurrentSort(sortCombo.getValue());
        });

        leftSidebar.getChildren().addAll(filterCombo, sortCombo);

        List<PlanetaryBodyEntry> bodies = parent.getFilteredAndSortedPlanetaryBodies();

        var selected = parent.getSelectedBody();
        if (!bodies.isEmpty() && (selected == null || bodies.stream().noneMatch(b -> b.id().equals(selected.id())
                && b.systemId().equals(selected.systemId())))) parent.setSelectedBody(bodies.getFirst(), false);

        ListView<PlanetaryBodyEntry> bodyList = new ListView<>(javafx.collections.FXCollections.observableArrayList(bodies));
        bodyList.setMinWidth(0);
        bodyList.setAccessibleText(LocalizationCatalog.text("ui.planet.body.list.accessible"));
        Label emptyList = new Label(LocalizationCatalog.text("ui.planet.no_bodies_match"));
        emptyList.setTextFill(Color.WHITE);
        emptyList.setWrapText(true);
        bodyList.setPlaceholder(emptyList);
        bodyList.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(PlanetaryBodyEntry body, boolean empty) {
                super.updateItem(body, empty);
                setText(null);
                setGraphic(empty || body == null ? null : createBodyListEntry(body));
            }
        });
        var currentBody = parent.getSelectedBody();
        if (currentBody != null) {
            int selectedIndex = java.util.stream.IntStream.range(0, bodies.size())
                    .filter(index -> bodies.get(index).id().equals(currentBody.id())
                            && bodies.get(index).systemId().equals(currentBody.systemId()))
                    .findFirst().orElse(-1);
            if (selectedIndex >= 0) {
                bodyList.getSelectionModel().select(selectedIndex);
                bodyList.sceneProperty().addListener((observable, previousScene, scene) -> {
                    if (scene != null) bodyList.scrollTo(selectedIndex);
                });
            }
        }
        VBox.setVgrow(bodyList, Priority.ALWAYS);
        leftSidebar.getChildren().add(bodyList);

        VBox mainView = new VBox(12);
        HBox.setHgrow(mainView, Priority.ALWAYS);
        mainView.setMinWidth(0);
        mainView.setPadding(new Insets(10));

        if (!bodies.isEmpty() && parent.getSelectedBody() != null) {
            mainView.getChildren().add(createPlanetaryBodyDetailView(parent.getSelectedBody()));
        } else {
            VBox empty = new VBox();
            empty.setAlignment(Pos.CENTER);
            VBox.setVgrow(empty, Priority.ALWAYS);
            Text t = new Text(LocalizationCatalog.text("ui.planet.body.no_selection"));
            t.setFill(Color.LIGHTGRAY);
            t.setFont(Font.font("Verdana", 14));
            t.setWrappingWidth(400);
            empty.getChildren().add(t);
            mainView.getChildren().add(empty);
        }

        container.getChildren().addAll(leftSidebar, mainView);
        return container;
    }

    private Button createBodyListEntry(PlanetaryBodyEntry entry) {
        Button btn = new Button();
        btn.setMinWidth(0);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setMinHeight(Region.USE_PREF_SIZE);
        btn.setMaxHeight(Region.USE_PREF_SIZE);
        btn.setAlignment(Pos.CENTER_LEFT);
        btn.setPadding(new Insets(3, 8, 3, 8));

        boolean selected = parent.getSelectedBody() != null && parent.getSelectedBody().id().equals(entry.id())
                && parent.getSelectedBody().systemId().equals(entry.systemId());
        btn.setStyle(selected ?
                "-fx-background-color: rgba(52, 152, 219, 0.4); -fx-border-color: #3498db; -fx-border-width: 0 0 0 4;" :
                "-fx-background-color: rgba(40, 60, 95, 0.3); -fx-border-color: transparent;");

        VBox content = new VBox(1);
        content.setMinWidth(0);
        String bodyName = entry.localizedName();
        String systemName = entry.localizedSystemName();
        Label nameLbl = new Label(entry.isMoon()
                ? LocalizationCatalog.format("ui.planet.body.name_with_moon", bodyName) : bodyName);
        nameLbl.setTextFill(entry.isColonized() ? Color.GOLD : Color.WHITE);
        nameLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 12));
        nameLbl.setMaxWidth(Double.MAX_VALUE);

        Label systemLbl = new Label(LocalizationCatalog.format("ui.planet.body.system_label", systemName));
        systemLbl.setTextFill(Color.WHITE);
        systemLbl.setFont(Font.font("Verdana", 10));
        systemLbl.setMaxWidth(Double.MAX_VALUE);

        String population = String.format("%,d", entry.totalPopulation());
        Label populationLbl = new Label(LocalizationCatalog.format("ui.planet.body.population_label", population));
        populationLbl.setTextFill(Color.WHITE);
        populationLbl.setFont(Font.font("Verdana", 10));
        populationLbl.setMaxWidth(Double.MAX_VALUE);

        content.getChildren().addAll(nameLbl, systemLbl, populationLbl);
        btn.setGraphic(content);
        btn.setAccessibleText(LocalizationCatalog.format("ui.planet.body.accessible_description", bodyName,
                entry.isMoon() ? LocalizationCatalog.text("ui.planet.body.moon_suffix") : "", systemName, population));
        btn.setTooltip(new Tooltip(LocalizationCatalog.format("ui.planet.body.tooltip", bodyName, systemName, population)));
        btn.setOnAction(e -> {
            parent.setSelectedBody(entry);
        });
        return btn;
    }

    private ScrollPane createPlanetaryBodyDetailView(PlanetaryBodyEntry body) {
        ScrollPane scroll = new ScrollPane();
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(currentPage == Page.INDUSTRIES);
        scroll.setMinWidth(0);
        scroll.setStyle("-fx-background: transparent; -fx-background-color: transparent;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox content = new VBox(16);
        content.setMinWidth(0);
        content.setPadding(new Insets(0, 10, 0, 0));

        if (currentPage == Page.INDUSTRIES) {
            Label heading = new Label(body.localizedName() + " | " + body.localizedSystemName()); heading.setStyle("-fx-font-weight: bold; -fx-font-size: 16;");
            content.getChildren().add(heading);
        } else content.getChildren().add(parent.createBodyCard(body));
        HBox pages = new HBox(8);
        for (Page page : Page.values()) {
            Button button = new Button(page.displayName());
            button.setStyle(page == currentPage
                    ? "-fx-background-color: #3498db; -fx-text-fill: white;"
                    : "-fx-background-color: #283c5f; -fx-text-fill: white;");
            button.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("current-page"), page == currentPage);
            button.setOnAction(event -> {
                currentPage = page;
                parent.renderCurrentTab();
            });
            pages.getChildren().add(button);
        }
        content.getChildren().add(pages);

        if (currentPage == Page.PEOPLE) {
            content.getChildren().add(new PlanetPeoplePanel().build(body, parent.getLatestGameState()));
        } else if (currentPage == Page.INDUSTRIES) {
            var industry = parent.createIndustrySection(body);
            industry.prefHeightProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
                    () -> scroll.getViewportBounds().getHeight() * .85, scroll.viewportBoundsProperty()));
            VBox.setVgrow(industry, Priority.ALWAYS); content.getChildren().add(industry);
        } else {
            GridPane mainGrid = new GridPane();
            mainGrid.setMinWidth(0);
            mainGrid.setHgap(16);
            mainGrid.setVgap(16);
            ColumnConstraints col1 = new ColumnConstraints();
            col1.setPercentWidth(50);
            ColumnConstraints col2 = new ColumnConstraints();
            col2.setPercentWidth(50);
            mainGrid.getColumnConstraints().addAll(col1, col2);

            VBox powerAndDeposits = parent.createPowerAndDepositsSection(body);
            VBox localEconomy = parent.createTechnologyGatedOperationsSection(body);
            VBox surface = parent.createSurfaceBiomeSection(body);
            configureResponsiveOverview(mainGrid, powerAndDeposits, localEconomy, surface);
            content.getChildren().add(mainGrid);
            content.getChildren().add(createOrbitalStationsSection(body));
            VBox geoengineering = createGeoengineeringAction(body);
            if (geoengineering != null) content.getChildren().add(geoengineering);
        }

        VBox container = new VBox(content);
        if (currentPage == Page.INDUSTRIES) VBox.setVgrow(content, Priority.ALWAYS);
        container.setMinWidth(0);
        container.setPadding(new Insets(10));
        scroll.setContent(container);
        return scroll;
    }

    private VBox createOrbitalStationsSection(PlanetaryBodyEntry body) {
        VBox section = new VBox(6);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(20, 35, 60, 0.65); -fx-background-radius: 6;");
        Label title = new Label(LocalizationCatalog.text("ui.stations.planet_section"));
        title.setStyle("-fx-font-weight: bold; -fx-font-size: 14px;");
        section.getChildren().add(title);
        var state = parent.getLatestGameState();
        var stations = state == null ? List.<com.spaceconquest.engine.macrostructure.OrbitalStation>of()
                : state.orbitalStations().stream().filter(station -> body.id().equals(station.planetOrbitId())).toList();
        if (stations.isEmpty()) {
            section.getChildren().add(new Label(LocalizationCatalog.text("ui.stations.planet_empty")));
        } else {
            stations.forEach(station -> section.getChildren().add(new Label(
                    com.spaceconquest.frontend.OrbitalStationDisplayNames.summary(state, station))));
        }
        return section;
    }

    private VBox createGeoengineeringAction(PlanetaryBodyEntry body) {
        var state = parent.getLatestGameState();
        var empire = parent.getPlayerEmpire();
        if (state == null || empire == null
                || !empire.unlockedTechIds().contains(com.spaceconquest.engine.terraforming.TerraformingTechnology.TECHNOLOGY_ID)
                || !empire.controlledSystemIds().contains(body.systemId()) || parent.getMenubar() == null) return null;
        VBox section = new VBox(6);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(20, 45, 35, 0.65); -fx-background-radius: 6;");
        Label title = new Label(LocalizationCatalog.text("ui.terraforming.planet_action_title"));
        title.setStyle("-fx-font-weight: bold; -fx-font-size: 14px;");
        Button open = new Button(LocalizationCatalog.format("ui.terraforming.open_for_planet", body.localizedName()));
        open.setId("planet-geoengineering-action");
        open.setOnAction(event -> parent.getMenubar().getTerraformingView().showForPlanet(state, body.id()));
        section.getChildren().addAll(title, open);
        return section;
    }

    private void configureResponsiveOverview(GridPane grid, VBox power, VBox economy, VBox surface) {
        Runnable update = () -> arrangeOverviewGrid(grid, power, economy, surface, grid.getWidth());
        grid.widthProperty().addListener((observable, previous, current) -> update.run());
        update.run();
    }

    static void arrangeOverviewGrid(GridPane grid, VBox power, VBox economy, VBox surface, double width) {
        boolean stack = width < 760.0;
        boolean currentlyStacked = grid.getChildren().size() == 3
                && GridPane.getRowIndex(power) == 0 && GridPane.getRowIndex(economy) == 1;
        boolean currentlyWide = grid.getChildren().size() == 3
                && GridPane.getColumnIndex(power) == 0 && GridPane.getColumnIndex(economy) == 1;
        if (stack && currentlyStacked || !stack && currentlyWide) return;

        grid.getChildren().clear();
        grid.getColumnConstraints().clear();
        ColumnConstraints firstColumn = new ColumnConstraints();
        firstColumn.setPercentWidth(stack ? 100 : 50);
        grid.getColumnConstraints().add(firstColumn);
        if (!stack) {
            ColumnConstraints secondColumn = new ColumnConstraints();
            secondColumn.setPercentWidth(50);
            grid.getColumnConstraints().add(secondColumn);
        }
        if (stack) {
            grid.add(power, 0, 0);
            grid.add(economy, 0, 1);
            grid.add(surface, 0, 2);
        } else {
            grid.add(power, 0, 0);
            grid.add(economy, 1, 0);
            grid.add(surface, 0, 1, 2, 1);
        }
    }
}
