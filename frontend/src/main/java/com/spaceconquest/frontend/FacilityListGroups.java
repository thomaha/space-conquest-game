package com.spaceconquest.frontend;

import com.spaceconquest.engine.TechnicalApplication;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.logistics.InfrastructureService;
import com.spaceconquest.engine.ship.ShipyardTechnology;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import java.util.Arrays;
import java.util.function.Function;
import java.util.function.Predicate;

/** Presentation categories follow application capabilities rather than named factory IDs. */
final class FacilityListGroups {
    enum Type {
        FACTORY("factory"), FARM("farm"), MINE("mine"), POWER("power"), TRANSPORT("transport");
        final String key;
        Type(String key) { this.key = key; }
        String label() { return LocalizationCatalog.text("ui.industry.facility_type." + key); }
        String heading() { return LocalizationCatalog.text("ui.industry.facility_type." + key + ".plural"); }
        @Override public String toString() { return label(); }
    }
    private FacilityListGroups() {}
    static Type type(String application) {
        if (PowerPlantCatalog.find(application) != null) return Type.POWER;
        if (InfrastructureService.find(application) != null || ShipyardTechnology.yard(application) != null) return Type.TRANSPORT;
        var recipe = IndustryRecipeCatalog.find(application);
        if (recipe != null && recipe.farming() != null) return Type.FARM;
        return recipe != null && recipe.extractsDeposit() ? Type.MINE : Type.FACTORY;
    }
    static Type type(TechnicalApplication application) {
        if (application.powerPlant() != null) return Type.POWER;
        if (application.infrastructureService() != null || application.shipyardTechnology() != null) return Type.TRANSPORT;
        if (application.productionRecipe() != null && application.productionRecipe().farming() != null) return Type.FARM;
        return application.productionRecipe() != null && application.productionRecipe().extractsDeposit() ? Type.MINE : Type.FACTORY;
    }
    static ComboBox<String> filter(String id, String selected) {
        var combo = new ComboBox<String>(); combo.setId(id); combo.getItems().add("all");
        for (var type : Type.values()) combo.getItems().add(type.key);
        combo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String key) {
                if (key == null) return "";
                return "all".equals(key) ? LocalizationCatalog.text("ui.industry.facility_type.all")
                        : Arrays.stream(Type.values()).filter(type -> type.key.equals(key)).findFirst().map(Type::label).orElse(key);
            }
            @Override public String fromString(String label) {
                return combo.getItems().stream().filter(key -> toString(key).equals(label)).findFirst().orElse(null);
            }
        });
        combo.setValue(combo.getItems().contains(selected) ? selected : "all"); return combo;
    }
    static boolean includes(String selected, Type type) { return "all".equals(selected) || type.key.equals(selected); }
    static <T> void configure(ListView<T> list, Function<T, Type> category, Function<T, String> description) {
        configure(list, category, description, null);
    }
    static <T> void configure(ListView<T> list, Function<T, Type> category, Function<T, String> description, Predicate<T> needsAttention) {
        list.setMinWidth(0); list.setPrefWidth(0);
        list.setCellFactory(view -> new ListCell<>() {
            private final Label heading = new Label(), text = new Label();
            private final VBox box = new VBox(5, heading, text);
            { getStyleClass().add("facility-group-cell");
                heading.getStyleClass().add("facility-group-heading"); heading.setMaxWidth(Double.MAX_VALUE); heading.setWrapText(true);
                heading.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, javafx.scene.input.MouseEvent::consume);
                heading.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_RELEASED, javafx.scene.input.MouseEvent::consume);
                heading.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_CLICKED, javafx.scene.input.MouseEvent::consume);
                text.getStyleClass().add("facility-item"); text.setMaxWidth(Double.MAX_VALUE);
                text.setWrapText(true); text.setMinWidth(0); box.setMinWidth(0); }
            @Override protected double computePrefHeight(double width) {
                // VirtualFlow measures cells before assigning their width. Use the viewport's
                // width rather than a binding to the still-zero cell width to avoid giant estimates.
                if (isEmpty() || getItem() == null) return super.computePrefHeight(width);
                double available = Math.max(1, list.getWidth() - 32);
                return snappedTopInset() + box.prefHeight(available) + snappedBottomInset();
            }
            @Override protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty); setText(null);
                if (empty || item == null) { setGraphic(null); return; }
                int index = getIndex(); var type = category.apply(item);
                boolean first = index <= 0 || index >= list.getItems().size() || category.apply(list.getItems().get(index - 1)) != type;
                long count = list.getItems().stream().filter(row -> category.apply(row) == type).count();
                heading.setText(LocalizationCatalog.format("ui.industry.facility_group.heading", type.heading(), count));
                if (needsAttention != null) heading.setText(heading.getText() + LocalizationCatalog.format(
                        "ui.industry.facility_group.attention", list.getItems().stream()
                                .filter(row -> category.apply(row) == type).filter(needsAttention).count()));
                heading.setVisible(first); heading.setManaged(first); text.setText(description.apply(item)); setGraphic(box);
            }
        });
    }
}
