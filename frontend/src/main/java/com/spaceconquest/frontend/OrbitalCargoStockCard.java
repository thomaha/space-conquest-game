package com.spaceconquest.frontend;

import com.spaceconquest.engine.macrostructure.OrbitalStation;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** Read-only station cargo inventory and capacity from the current game snapshot. */
final class OrbitalCargoStockCard {
    private OrbitalCargoStockCard() {}

    static VBox create(OrbitalStation station) {
        if (station == null) return null;
        var card = new VBox(4);
        card.setId("station-cargo-stock-" + station.id());
        AccessibleUi.apply(card);
        card.getChildren().add(new Label(LocalizationCatalog.text("ui.stations.cargo.heading")));
        card.getChildren().add(new Label(LocalizationCatalog.format("ui.stations.cargo.capacity",
                station.storedCargoMassKg(), station.cargoCapacityKg(), station.remainingCargoCapacityKg())));
        if (station.storedCargoKg().isEmpty()) {
            card.getChildren().add(new Label(LocalizationCatalog.text("ui.stations.cargo.empty")));
            return card;
        }
        station.storedCargoKg().entrySet().stream().filter(entry -> entry.getValue() > 1e-9)
                .sorted(java.util.Map.Entry.comparingByKey())
                .forEach(entry -> card.getChildren().add(new Label(LocalizationCatalog.format(
                        "ui.stations.cargo.item", MaterialDisplayNames.name(entry.getKey()), entry.getValue()))));
        return card;
    }
}
