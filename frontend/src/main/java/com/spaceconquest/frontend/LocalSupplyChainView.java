package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.*;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.*;

/** Snapshot-only navigation and diagnostics; background work never submits a game command. */
final class LocalSupplyChainView {
    static final class Selection { String factory = ""; }
    private LocalSupplyChainView() {}

    static VBox create(GameState state, String body, String initial, Selection selection,
                       Consumer<String> openFacility, BiConsumer<String, String> openCommodity) {
        var root = new VBox(8); root.setId("planet-supply-chain"); root.setMinSize(0, 0); AccessibleUi.apply(root);
        var local = state == null ? List.<IndustrialFacility>of() : state.industrialFacilities().stream()
                .filter(f -> f.planetId().equals(body)).sorted(Comparator.comparing(IndustrialFacility::applicationId).thenComparing(IndustrialFacility::id)).toList();
        var choose = new ComboBox<IndustrialFacility>(); choose.setId("supply-chain-root");
        choose.setAccessibleText("Facility whose local supply chain is shown"); choose.setMaxWidth(Double.MAX_VALUE);
        choose.setConverter(new StringConverter<>() {
            public String toString(IndustrialFacility f) { return f == null ? "" : IndustryRecipeCatalog.applicationName(f.applicationId()) + " | " + f.id(); }
            public IndustrialFacility fromString(String value) { return null; }
        });
        choose.getItems().setAll(local);
        var summary = FactoryBuildBrowser.label("Choose a facility to inspect its local suppliers."); summary.setId("supply-chain-summary");
        var stages = new ListView<LocalSupplyChain.Stage>(); stages.setId("supply-chain-stages"); stages.setMinHeight(0);
        stages.setCellFactory(list -> new ListCell<>() {
            { setWrapText(true); }
            @Override protected void updateItem(LocalSupplyChain.Stage stage, boolean empty) {
                super.updateItem(stage, empty); setText(empty || stage == null ? null : stage.name() + "\n" + stage.status() + "\n" + stage.capacity());
            }
        });
        var detail = new VBox(8); detail.setId("supply-chain-detail"); detail.setMinSize(0, 0);
        stages.getSelectionModel().selectedItemProperty().addListener((o, old, stage) -> render(detail, stage, local, openFacility, openCommodity));
        var split = IndustryLayout.columns(stages, detail, 32);
        int[] request = {0};
        choose.valueProperty().addListener((o, old, facility) -> {
            int ticket = ++request[0]; selection.factory = facility == null ? "" : facility.id();
            stages.getItems().clear(); detail.getChildren().clear();
            if (facility == null) { summary.setText("No facilities are installed on this body."); return; }
            summary.setText("Loading local supply chain...");
            CompletableFuture.supplyAsync(() -> {
                try { return LocalSupplyChain.build(state, body, facility.id()); }
                catch (Exception failure) { throw new java.util.concurrent.CompletionException(failure); }
            }).whenComplete((model, failure) -> Platform.runLater(() -> {
                if (request[0] != ticket) return;
                if (failure != null) { summary.setText("Local supply information could not be loaded."); return; }
                stages.getItems().setAll(model.stages()); stages.getSelectionModel().selectFirst();
                summary.setText(model.stages().size() + " local stages | Fully staffed baseline ratings, before research bonuses."
                        + (model.truncated() ? " More stages exist; choose an upstream facility to continue." : ""));
            }));
        });
        String target = selection.factory.isEmpty() ? initial : selection.factory;
        choose.setValue(local.stream().filter(f -> f.id().equals(target)).findFirst().orElse(local.isEmpty() ? null : local.getFirst()));
        if (local.isEmpty()) summary.setText("No facilities are installed on this body.");
        root.getChildren().addAll(choose, summary, split); return root;
    }

    private static void render(VBox detail, LocalSupplyChain.Stage stage, List<IndustrialFacility> local,
                               Consumer<String> openFacility, BiConsumer<String, String> openCommodity) {
        detail.getChildren().clear(); if (stage == null) return;
        var heading = new Hyperlink(stage.name() + " | " + stage.facility()); heading.setId("supply-chain-open-facility"); heading.setWrapText(true);
        heading.setOnAction(event -> openFacility.accept(stage.facility()));
        var status = FactoryBuildBrowser.label("Recorded status: " + stage.status()); status.setId("supply-chain-status");
        var capacity = FactoryBuildBrowser.label("Rated capacity: " + stage.capacity() + "; electricity use " + LocalSupplyChain.number(stage.energyKwh()) + " kWh/day");
        var report = FactoryBuildBrowser.label("Last reported decision: " + stage.report());
        var table = new TableView<LocalSupplyChain.Input>(); table.setId("supply-chain-inputs"); table.setMinHeight(0);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.getColumns().addAll(column("Input / source", i -> i.name() + " | " + i.source()),
                column("Required kg/day", i -> LocalSupplyChain.number(i.requiredKg())),
                column("Local stock kg", i -> i.availableKg() == null ? "Environmental" : LocalSupplyChain.number(i.availableKg())),
                column("Rated days", i -> i.days() == null ? "Not applicable" : LocalSupplyChain.number(i.days())),
                column("Local supply", i -> i.days() != null && i.days() < 1 ? (i.days() <= 0 ? "No stock" : "Less than one rated day")
                        : i.localOutputKg() != null && i.localOutputKg() > 0 && i.localOutputKg() < i.localDemandKg()
                        ? "Rated production below local demand" : i.supply()));
        table.getItems().setAll(stage.inputs());
        table.setPlaceholder(FactoryBuildBrowser.label("No material input is declared for this stage."));
        var suppliers = new VBox(6); suppliers.setId("supply-chain-suppliers");
        table.getSelectionModel().selectedItemProperty().addListener((o, old, input) -> {
            suppliers.getChildren().clear(); if (input == null) return;
            suppliers.getChildren().add(FactoryBuildBrowser.label(input.name() + ": " + input.supply()));
            suppliers.getChildren().add(FactoryBuildBrowser.label("All local consumers: " + LocalSupplyChain.number(input.localDemandKg())
                    + " kg/day" + (input.localOutputKg() == null ? "" : "; local rated production: " + LocalSupplyChain.number(input.localOutputKg()) + " kg/day")));
            if (input.availableKg() != null) {
                var stock = new Hyperlink("View local " + input.name() + " stock"); stock.setId("supply-chain-open-commodity"); stock.setWrapText(true);
                stock.setOnAction(event -> openCommodity.accept(stage.facility(), input.material())); suppliers.getChildren().add(stock);
            }
            for (String id : input.producers()) {
                var facility = local.stream().filter(f -> f.id().equals(id)).findFirst().orElse(null);
                if (facility == null) continue;
                var link = new Hyperlink(IndustryRecipeCatalog.applicationName(facility.applicationId()) + " | " + id); link.setWrapText(true);
                link.setOnAction(event -> openFacility.accept(id)); suppliers.getChildren().add(link);
            }
        });
        table.getSelectionModel().selectFirst();
        var scroll = new ScrollPane(suppliers); scroll.setFitToWidth(true); scroll.setMinSize(0, 0);
        var content = new GridPane(); content.setMinSize(0, 0); content.setVgap(6);
        var width = new ColumnConstraints(); width.setPercentWidth(100); content.getColumnConstraints().add(width);
        for (double percent : new double[]{65, 35}) { var row = new RowConstraints(); row.setPercentHeight(percent); content.getRowConstraints().add(row); }
        content.add(table, 0, 0); content.add(scroll, 0, 1); VBox.setVgrow(content, Priority.ALWAYS);
        var note = FactoryBuildBrowser.label("Rated days = current local market stock or discovered deposits divided by all local facilities' rated daily demand. Assumes no replenishment; this is not a shutdown forecast. Factory-held goods, other bodies and orbital stock are excluded. Cyclic suppliers are listed once.");
        detail.getChildren().setAll(heading, status, capacity, report, note, content);
    }

    private static TableColumn<LocalSupplyChain.Input, String> column(String name, Function<LocalSupplyChain.Input, String> value) {
        var column = new TableColumn<LocalSupplyChain.Input, String>(name); column.setPrefWidth(145);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue()))); return column;
    }
}
