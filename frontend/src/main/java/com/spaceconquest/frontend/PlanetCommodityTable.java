package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.MarketHubPricing;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;
import java.util.function.ToDoubleFunction;
import java.util.function.Consumer;

/** Local stock and recorded daily flows; remote hubs and hypothetical transport are excluded. */
final class PlanetCommodityTable {
    static final class Selection { String search = "", material = "", selected = ""; }
    record Row(String material, double marketStock, double factoryStock, double produced, double sold, double captured, double demand,
               String assay, double price) {}
    private PlanetCommodityTable() {}
    static VBox create(GameState state, String body) {
        return create(state, body, new Selection(), null);
    }
    static VBox create(GameState state, String body, Selection selection, Runnable back) {
        return create(state, body, selection, back, null);
    }
    static VBox create(GameState state, String body, Selection selection, Runnable back, Consumer<String> openFacility) {
        var root = new VBox(8); root.setId("planet-local-commodities"); AccessibleUi.apply(root);
        if (back != null) {
            var button = new Hyperlink(LocalizationCatalog.text("ui.planet.commodities.back")); button.setId("planet-commodity-back");
            button.setOnAction(event -> back.run()); root.getChildren().add(button);
        }
        root.getChildren().add(FactoryBuildBrowser.label(LocalizationCatalog.text("ui.planet.commodities.summary")));
        var search = new TextField(selection.search); search.setId("planet-commodity-search");
        search.setPromptText(LocalizationCatalog.text("ui.planet.commodities.search.prompt"));
        search.setAccessibleText(LocalizationCatalog.text("ui.planet.commodities.search.accessible"));
        var table = new TableView<Row>(); table.setId("planet-commodity-table"); table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setStyle("-fx-control-inner-background: #15233b;");
        var name = new TableColumn<Row, String>(LocalizationCatalog.text("ui.planet.commodities.column.commodity")); name.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                MaterialDisplayNames.name(cell.getValue().material())));
        name.setPrefWidth(160); table.getColumns().add(name);
        var grade = new TableColumn<Row, String>(LocalizationCatalog.text("ui.planet.commodities.column.market_composition"));
        grade.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().assay()));
        grade.setPrefWidth(200); table.getColumns().add(grade);
        table.getColumns().addAll(column("ui.planet.commodities.column.market_stock", Row::marketStock),
                column("ui.planet.commodities.column.factory_stock", Row::factoryStock),
                column("ui.planet.commodities.column.produced_last_day", Row::produced),
                column("ui.planet.commodities.column.sold_last_day", Row::sold),
                column("ui.planet.commodities.column.captured_last_day", Row::captured),
                column("ui.planet.commodities.column.market_demand", Row::demand),
                column("ui.planet.commodities.column.price", Row::price));
        var rows = rows(state, body);
        var producers = new VBox(8); producers.setId("planet-commodity-producers"); producers.setMinWidth(0);
        table.getSelectionModel().selectedItemProperty().addListener((o, old, row) -> {
            if (row != null) selection.selected = row.material();
            CommodityProducers.render(producers, state, body, row == null ? null : row.material(), openFacility);
        });
        table.setPlaceholder(FactoryBuildBrowser.label(LocalizationCatalog.text("ui.planet.commodities.empty")));
        Runnable filter = () -> {
            String wanted = selection.material.isEmpty() ? selection.selected : selection.material;
            table.getItems().setAll(rows.stream().filter(row -> selection.material.isEmpty()
                ? matchesMaterialSearch(row.material(), selection.search)
                : row.material().equals(selection.material)).toList());
            table.getSelectionModel().select(table.getItems().stream().filter(row -> row.material().equals(wanted)).findFirst().orElse(null));
            if (table.getSelectionModel().getSelectedItem() == null && table.getItems().size() == 1) table.getSelectionModel().selectFirst();
            CommodityProducers.render(producers, state, body, table.getSelectionModel().getSelectedItem() == null
                    ? null : table.getSelectionModel().getSelectedItem().material(), openFacility);
        };
        search.textProperty().addListener((o, old, value) -> {
            selection.search = value; selection.material = ""; filter.run();
        });
        filter.run();
        var scroll = new ScrollPane(producers); scroll.setFitToWidth(true); scroll.setMinSize(0, 0);
        var content = new GridPane(); content.setMinSize(0, 0); content.setVgap(8);
        var column = new ColumnConstraints(); column.setPercentWidth(100); content.getColumnConstraints().add(column);
        for (double percent : new double[]{65, 35}) { var row = new RowConstraints(); row.setPercentHeight(percent); content.getRowConstraints().add(row); }
        table.setMinHeight(0); content.add(table, 0, 0); content.add(scroll, 0, 1);
        VBox.setVgrow(content, Priority.ALWAYS); root.getChildren().addAll(search, content); return root;
    }

    private static boolean matchesMaterialSearch(String materialId, String search) {
        String query = search.strip().toLowerCase(Locale.ROOT).replace('_', ' ');
        return materialId.toLowerCase(Locale.ROOT).contains(query)
                || MaterialDisplayNames.name(materialId).toLowerCase(Locale.ROOT).contains(query);
    }
    static List<Row> rows(GameState state, String body) {
        if (state == null) return List.of();
        var market = new HashMap<String, Double>(); var demand = new HashMap<String, Double>();
        var inventories = new HashMap<String, OreInventory>(); var prices = new HashMap<String, Double>();
        state.commercialHubs().stream().filter(h -> h.entityId().equals(body)).forEach(h -> h.activeOrders().forEach((id, order) -> {
            market.merge(id, order.supplyKg(), Double::sum); demand.merge(id, order.demandKg(), Double::sum);
            inventories.merge(id, order.oreInventory(), OreInventory::plus);
            prices.merge(id, MarketHubPricing.buyerPrice(h, order.pricePerKg()), Math::min);
        }));
        var localIds = new HashSet<String>(); var materials = new TreeSet<String>();
        for (var facility : state.industrialFacilities()) if (facility.planetId().equals(body)) {
            localIds.add(facility.id()); var recipe = DevelopedFactory.recipe(facility);
            if (recipe != null) { materials.addAll(recipe.inputsKg().keySet()); materials.addAll(recipe.outputsKg().keySet()); }
            if (recipe != null) recipe.inputSources().forEach(input -> materials.add(input.materialId()));
            var plant = PowerPlantCatalog.forFacility(facility);
            if (plant != null && plant.fuelMaterialId() != null) materials.add(plant.fuelMaterialId());
            var decision = state.businessLedger().operatingDecisions().get(facility.id());
            if (decision != null) decision.constraints().stream().filter(FacilityOperatingStatus::materialLimit)
                    .forEach(limit -> materials.add(limit.resource()));
        }
        var held = new HashMap<String, Double>(); var produced = new HashMap<String, Double>();
        var sold = new HashMap<String, Double>(); var captured = new HashMap<String, Double>();
        state.industryAccounts().stream().filter(a -> localIds.contains(a.facilityId())).forEach(a -> {
            a.unsoldStockKg().forEach((id, kg) -> held.merge(id, kg, Double::sum));
            a.producedKg().forEach((id, kg) -> produced.merge(id, kg, Double::sum));
            a.soldKg().forEach((id, kg) -> sold.merge(id, kg, Double::sum));
            a.capturedKg().forEach((id, kg) -> captured.merge(id, kg, Double::sum));
        });
        for (var amounts : List.of(market, demand, held, produced, sold, captured)) amounts.forEach((id, kg) -> { if (kg > 0) materials.add(id); });
        return materials.stream().map(id -> new Row(id, market.getOrDefault(id, 0.0), held.getOrDefault(id, 0.0), produced.getOrDefault(id, 0.0),
                sold.getOrDefault(id, 0.0), captured.getOrDefault(id, 0.0), demand.getOrDefault(id, 0.0),
                composition(inventories.get(id), id, market.getOrDefault(id, 0.0)), prices.getOrDefault(id, 0.0))).toList();
    }
    private static String composition(OreInventory inventory, String material, double kg) {
        if (inventory == null || inventory.lots().isEmpty() || kg <= 0) return "";
        return inventory.assay(material, kg).massPercent().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(e -> LocalizationCatalog.format("ui.planet.commodities.composition_percent", e.getKey(),
                        LocalizationCatalog.format("ui.unit.percent_value", String.format(Locale.getDefault(), "%.2f", e.getValue()))))
                .collect(java.util.stream.Collectors.joining(" · "));
    }
    private static TableColumn<Row, Double> column(String titleFieldId, ToDoubleFunction<Row> value) {
        var column = new TableColumn<Row, Double>(LocalizationCatalog.text(titleFieldId)); column.setPrefWidth(105);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.applyAsDouble(cell.getValue())));
        column.setCellFactory(view -> new TableCell<>() {
            @Override protected void updateItem(Double amount, boolean empty) {
                super.updateItem(amount, empty); setText(empty || amount == null ? null : String.format(Locale.getDefault(), "%,.2f", amount));
            }
        }); return column;
    }
}
