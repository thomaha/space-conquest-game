package com.spaceconquest.frontend;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.ship.CabinAtmospherePolicy;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.util.Map;
import java.util.stream.Collectors;

/** Read-only ship cabin gas endurance from its current cargo, occupants and installed equipment. */
final class ShipAtmosphereSupplyCard {
    private static final Map<String, Race> RACES = loadRaces();

    private ShipAtmosphereSupplyCard() {}

    static VBox create(ShipInstance ship, ShipDesign design) {
        var card = new VBox(4);
        if (ship == null || design == null || ship.passengerCount() <= 0) return card;
        Race race = RACES.get(ship.passengerRaceId());
        if (race == null) return card;
        var reserves = CabinAtmospherePolicy.resupplyStatus(design, ship, race);
        if (reserves.isEmpty()) return card;
        card.setId("ship-atmosphere-supply-" + ship.id());
        AccessibleUi.apply(card);
        card.getChildren().add(new Label(LocalizationCatalog.text("ui.ship.atmosphere.heading")));
        reserves.forEach(reserve -> card.getChildren().add(reserveLabel(reserve)));
        return card;
    }

    private static Label reserveLabel(CabinAtmospherePolicy.GasReserve reserve) {
        String material = MaterialDisplayNames.name(reserve.materialId());
        String key;
        Object[] values;
        double poweredPercent = reserve.lifeSupportPowerFraction() * 100;
        if (reserve.lifeSupportPowerFraction() <= 1e-9) {
            key = "ui.ship.atmosphere.unpowered";
            values = new Object[]{material, reserve.cabinKg(), reserve.cargoKg(), reserve.dailyUseKg(),
                    reserve.daysUntilMinimum(), poweredPercent};
        } else if (reserve.immediateShortfallKg() > 1e-6) {
            key = "ui.ship.atmosphere.shortfall";
            values = new Object[]{material, reserve.cabinKg(), reserve.cargoKg(), reserve.dailyUseKg(),
                    reserve.immediateShortfallKg(), poweredPercent};
        } else {
            key = "ui.ship.atmosphere.reserve";
            values = new Object[]{material, reserve.cabinKg(), reserve.cargoKg(), reserve.dailyUseKg(),
                    reserve.daysUntilMinimum(), poweredPercent};
        }
        return new Label(LocalizationCatalog.format(key, values));
    }

    private static Map<String, Race> loadRaces() {
        try {
            return DataModelLoader.loadRaces().stream().collect(Collectors.toUnmodifiableMap(Race::id, race -> race));
        } catch (IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }
}
