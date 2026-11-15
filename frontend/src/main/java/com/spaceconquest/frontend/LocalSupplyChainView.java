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
        var facilityNames = LocalSupplyChain.facilityNames(local);
        var choose = new ComboBox<IndustrialFacility>(); choose.setId("supply-chain-root");
        choose.setAccessibleText(LocalizationCatalog.text("ui.planet.supply_chain.facility.accessible")); choose.setMaxWidth(Double.MAX_VALUE);
        choose.setConverter(new StringConverter<>() {
            public String toString(IndustrialFacility f) { return f == null ? "" : facilityNames.get(f.id()); }
            public IndustrialFacility fromString(String value) { return null; }
        });
        choose.getItems().setAll(local);
        var summary = FactoryBuildBrowser.label(LocalizationCatalog.text("ui.planet.supply_chain.choose_facility")); summary.setId("supply-chain-summary");
        var stages = new ListView<LocalSupplyChain.Stage>(); stages.setId("supply-chain-stages"); stages.setMinHeight(0);
        stages.setCellFactory(list -> new ListCell<>() {
            { setWrapText(true); }
            @Override protected void updateItem(LocalSupplyChain.Stage stage, boolean empty) {
                super.updateItem(stage, empty); setText(empty || stage == null ? null : stage.name() + "\n" + stage.status()
                        + "\n" + capacityText(stage.capacity()));
            }
        });
        var detail = new VBox(8); detail.setId("supply-chain-detail"); detail.setMinSize(0, 0);
        stages.getSelectionModel().selectedItemProperty().addListener((o, old, stage) ->
                render(detail, stage, local, facilityNames, openFacility, openCommodity));
        var split = IndustryLayout.columns(stages, detail, 32);
        int[] request = {0};
        choose.valueProperty().addListener((o, old, facility) -> {
            int ticket = ++request[0]; selection.factory = facility == null ? "" : facility.id();
            stages.getItems().clear(); detail.getChildren().clear();
            if (facility == null) { summary.setText(LocalizationCatalog.text("ui.planet.supply_chain.no_facilities")); return; }
            summary.setText(LocalizationCatalog.text("ui.planet.supply_chain.loading"));
            FrontendWorkPool.supplyAsync(() -> {
                try { return LocalSupplyChain.build(state, body, facility.id()); }
                catch (Exception failure) { throw new java.util.concurrent.CompletionException(failure); }
            }).whenComplete((model, failure) -> Platform.runLater(() -> {
                if (request[0] != ticket) return;
                if (failure != null) { summary.setText(LocalizationCatalog.text("ui.planet.supply_chain.load_failed")); return; }
                stages.getItems().setAll(model.stages()); stages.getSelectionModel().selectFirst();
                summary.setText(LocalizationCatalog.format("ui.planet.supply_chain.summary", model.stages().size())
                        + (model.truncated() ? " " + LocalizationCatalog.text("ui.planet.supply_chain.truncated") : ""));
            }));
        });
        String target = selection.factory.isEmpty() ? initial : selection.factory;
        choose.setValue(local.stream().filter(f -> f.id().equals(target)).findFirst().orElse(local.isEmpty() ? null : local.getFirst()));
        if (local.isEmpty()) summary.setText(LocalizationCatalog.text("ui.planet.supply_chain.no_facilities"));
        root.getChildren().addAll(choose, summary, split); return root;
    }

    private static void render(VBox detail, LocalSupplyChain.Stage stage, List<IndustrialFacility> local,
                               Map<String, String> facilityNames,
                               Consumer<String> openFacility, BiConsumer<String, String> openCommodity) {
        detail.getChildren().clear(); if (stage == null) return;
        var heading = new Hyperlink(stage.name()); heading.setId("supply-chain-open-facility"); heading.setWrapText(true);
        heading.setOnAction(event -> openFacility.accept(stage.facility()));
        var status = FactoryBuildBrowser.label(LocalizationCatalog.format("ui.planet.supply_chain.recorded_status", stage.status())); status.setId("supply-chain-status");
        var capacity = FactoryBuildBrowser.label(LocalizationCatalog.format("ui.planet.supply_chain.capacity",
                capacityText(stage.capacity()), LocalSupplyChain.number(stage.energyKwh())));
        var report = FactoryBuildBrowser.label(reportText(stage.report()));
        var table = new TableView<LocalSupplyChain.Input>(); table.setId("supply-chain-inputs"); table.setMinHeight(0);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.getColumns().addAll(column("ui.planet.supply_chain.column.input_source", i -> i.name() + " | " + sourceName(i.source())),
                column("ui.planet.supply_chain.column.required", i -> LocalSupplyChain.number(i.requiredKg())),
                column("ui.planet.supply_chain.column.local_stock", i -> i.availableKg() == null
                        ? LocalizationCatalog.text("ui.planet.supply_chain.environmental") : LocalSupplyChain.number(i.availableKg())),
                column("ui.planet.supply_chain.column.rated_days", i -> i.days() == null
                        ? LocalizationCatalog.text("ui.planet.supply_chain.not_applicable") : LocalSupplyChain.number(i.days())),
                column("ui.planet.supply_chain.column.local_supply", i -> i.days() != null && i.days() < 1 ? (i.days() <= 0
                        ? LocalizationCatalog.text("ui.planet.supply_chain.no_stock")
                        : LocalizationCatalog.text("ui.planet.supply_chain.less_than_day"))
                        : i.localOutputKg() != null && i.localOutputKg() > 0 && i.localOutputKg() < i.localDemandKg()
                        ? LocalizationCatalog.text("ui.planet.supply_chain.below_demand") : availabilityText(i)));
        table.getItems().setAll(stage.inputs());
        table.setPlaceholder(FactoryBuildBrowser.label(LocalizationCatalog.text("ui.planet.supply_chain.no_inputs")));
        var suppliers = new VBox(6); suppliers.setId("supply-chain-suppliers");
        table.getSelectionModel().selectedItemProperty().addListener((o, old, input) -> {
            suppliers.getChildren().clear(); if (input == null) return;
            suppliers.getChildren().add(FactoryBuildBrowser.label(LocalizationCatalog.format(
                    "ui.planet.supply_chain.material_source", input.name(), sourceName(input.source()), availabilityText(input))));
            suppliers.getChildren().add(FactoryBuildBrowser.label(input.localOutputKg() == null
                    ? LocalizationCatalog.format("ui.planet.supply_chain.consumers",
                    LocalSupplyChain.number(input.localDemandKg()))
                    : LocalizationCatalog.format("ui.planet.supply_chain.consumers_and_production",
                    LocalSupplyChain.number(input.localDemandKg()), LocalSupplyChain.number(input.localOutputKg()))));
            if (input.availableKg() != null) {
                var stock = new Hyperlink(LocalizationCatalog.format("ui.planet.supply_chain.view_stock", input.name())); stock.setId("supply-chain-open-commodity"); stock.setWrapText(true);
                stock.setOnAction(event -> openCommodity.accept(stage.facility(), input.material())); suppliers.getChildren().add(stock);
            }
            for (String id : input.producers()) {
                var facility = local.stream().filter(f -> f.id().equals(id)).findFirst().orElse(null);
                if (facility == null) continue;
                var link = new Hyperlink(facilityNames.get(id)); link.setWrapText(true);
                link.setOnAction(event -> openFacility.accept(id)); suppliers.getChildren().add(link);
            }
        });
        table.getSelectionModel().selectFirst();
        var scroll = new ScrollPane(suppliers); scroll.setFitToWidth(true); scroll.setMinSize(0, 0);
        var content = new GridPane(); content.setMinSize(0, 0); content.setVgap(6);
        var width = new ColumnConstraints(); width.setPercentWidth(100); content.getColumnConstraints().add(width);
        for (double percent : new double[]{65, 35}) { var row = new RowConstraints(); row.setPercentHeight(percent); content.getRowConstraints().add(row); }
        content.add(table, 0, 0); content.add(scroll, 0, 1); VBox.setVgrow(content, Priority.ALWAYS);
        var note = FactoryBuildBrowser.label(LocalizationCatalog.text("ui.planet.supply_chain.note"));
        note.setId("supply-chain-note");
        detail.getChildren().setAll(heading, status, capacity, report, note, content);
    }

    private static TableColumn<LocalSupplyChain.Input, String> column(String fieldId, Function<LocalSupplyChain.Input, String> value) {
        var column = new TableColumn<LocalSupplyChain.Input, String>(LocalizationCatalog.text(fieldId)); column.setPrefWidth(145);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue()))); return column;
    }

    private static String sourceName(ProcessInput.Source source) {
        return LocalizationCatalog.text("ui.planet.supply_chain.source." + source.name().toLowerCase(Locale.ROOT));
    }

    private static String availabilityText(LocalSupplyChain.Input input) {
        return switch (input.availability()) {
            case ENVIRONMENT -> LocalizationCatalog.text("ui.planet.supply_chain.availability.environment");
            case DEPOSIT -> LocalizationCatalog.text("ui.planet.supply_chain.availability.deposit");
            case IMPORTS_OR_RECOVERY -> LocalizationCatalog.text("ui.planet.supply_chain.availability.imports_recovery");
            case LOCAL_PRODUCERS -> LocalizationCatalog.format("ui.planet.supply_chain.availability.producers", input.producerCount());
        };
    }

    private static String capacityText(LocalSupplyChain.Capacity capacity) {
        if (!capacity.declared()) return LocalizationCatalog.text("ui.planet.supply_chain.capacity.none");
        if (capacity.generationKw() != null) return LocalizationCatalog.format(
                "ui.planet.supply_chain.capacity.power", LocalSupplyChain.number(capacity.generationKw()));
        return capacity.outputs().stream().map(output -> LocalizationCatalog.format(
                "ui.planet.supply_chain.capacity.output", output.materialName(), LocalSupplyChain.number(output.kgPerDay())))
                .collect(java.util.stream.Collectors.joining(LocalizationCatalog.text(
                        "ui.planet.supply_chain.capacity.separator")));
    }

    private static String reportText(LocalSupplyChain.DecisionReport report) {
        if (report.reason().isEmpty()) return LocalizationCatalog.text("ui.planet.supply_chain.report.none");
        var shortages = report.shortages().stream().map(shortage -> LocalizationCatalog.format(
                "ui.planet.supply_chain.report.shortage", constraintName(shortage.kind()),
                MaterialDisplayNames.name(shortage.resource()))).distinct().toList();
        return LocalizationCatalog.format("ui.planet.supply_chain.report.reason", report.reason(),
                shortages.isEmpty() ? "" : LocalizationCatalog.format("ui.planet.supply_chain.report.shortages",
                        String.join(LocalizationCatalog.text("ui.planet.supply_chain.capacity.separator"), shortages)));
    }

    static String constraintName(String kind) {
        String key = kind == null ? "" : kind.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        return LocalizationCatalog.textOr("ui.industry.constraint." + key,
                LocalizationCatalog.text("ui.industry.constraint.other"));
    }
}
