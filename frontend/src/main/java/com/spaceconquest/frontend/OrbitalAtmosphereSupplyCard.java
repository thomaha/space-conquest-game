package com.spaceconquest.frontend;

import com.spaceconquest.engine.macrostructure.OrbitalAtmospherePolicy;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** Read-only station gas stock and reserve endurance from the current game snapshot. */
final class OrbitalAtmosphereSupplyCard {
    private OrbitalAtmosphereSupplyCard() {}

    static VBox create(OrbitalStation station) {
        if (station == null || station.populations().isEmpty()) return null;
        var reserves = OrbitalAtmospherePolicy.resupplyStatus(station);
        if (reserves.isEmpty()) return null;
        var card = new VBox(4);
        card.setId("station-atmosphere-supply-" + station.id());
        AccessibleUi.apply(card);
        card.getChildren().add(new Label(LocalizationCatalog.text("ui.stations.atmosphere.heading")));
        reserves.forEach(reserve -> card.getChildren().add(reserveLabel(reserve)));
        return card;
    }

    private static Label reserveLabel(OrbitalAtmospherePolicy.GasReserve reserve) {
        String material = MaterialDisplayNames.name(reserve.materialId());
        String key;
        Object[] values;
        if (!reserve.lifeSupportOnline()) {
            key = "ui.stations.atmosphere.offline";
            values = new Object[]{material, reserve.cabinKg(), reserve.cargoKg(), reserve.dailyUseKg(),
                    reserve.daysUntilMinimum()};
        } else if (reserve.immediateShortfallKg() > 1e-6) {
            key = "ui.stations.atmosphere.shortfall";
            values = new Object[]{material, reserve.cabinKg(), reserve.cargoKg(), reserve.dailyUseKg(),
                    reserve.immediateShortfallKg()};
        } else {
            key = "ui.stations.atmosphere.reserve";
            values = new Object[]{material, reserve.cabinKg(), reserve.cargoKg(), reserve.dailyUseKg(),
                    reserve.daysUntilMinimum()};
        }
        return new Label(LocalizationCatalog.format(key, values));
    }

}
