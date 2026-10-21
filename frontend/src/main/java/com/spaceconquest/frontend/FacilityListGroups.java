package com.spaceconquest.frontend;

import com.spaceconquest.engine.TechnicalApplication;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.logistics.InfrastructureService;
import com.spaceconquest.engine.ship.ShipyardTechnology;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import java.util.function.Function;
import java.util.function.Predicate;

/** Presentation categories follow application capabilities rather than named factory IDs. */
final class FacilityListGroups {
    enum Type {
        FACTORY("Factory", "Factories"), FARM("Farm", "Farms"), MINE("Mine", "Mines"),
        POWER("Power plant", "Power plants"), TRANSPORT("Transport", "Transport");
        final String label, heading;
        Type(String label, String heading) { this.label = label; this.heading = heading; }
        @Override public String toString() { return label; }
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
        var combo = new ComboBox<String>(); combo.setId(id); combo.getItems().add("All types");
        for (var type : Type.values()) combo.getItems().add(type.label);
        combo.setValue(selected); return combo;
    }
    static boolean includes(String selected, Type type) { return "All types".equals(selected) || type.label.equals(selected); }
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
                heading.setText(type.heading + " (" + list.getItems().stream().filter(row -> category.apply(row) == type).count() + ")");
                if (needsAttention != null) heading.setText(heading.getText() + " · attention: "
                        + list.getItems().stream().filter(row -> category.apply(row) == type).filter(needsAttention).count());
                heading.setVisible(first); heading.setManaged(first); text.setText(description.apply(item)); setGraphic(box);
            }
        });
    }
}
