package com.spaceconquest.frontend;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.economy.HouseholdWaterPolicy;
import com.spaceconquest.engine.economy.HouseholdProvisionPolicy;
import com.spaceconquest.engine.ship.CabinAtmospherePolicy;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.stream.Collectors;

/** Read-only daily household supplies and endurance for conscious passengers aboard a ship. */
final class ShipHouseholdSupplyCard {
    private static final Map<String, Race> RACES = loadRaces();

    private ShipHouseholdSupplyCard() {}

    static VBox create(ShipInstance ship, ShipDesign design) {
        var card = new VBox(4);
        if (ship == null || ship.passengerCount() <= 0
                || !ShipInstance.MODE_CONSCIOUS.equalsIgnoreCase(ship.transitMode())) return card;
        Race race = RACES.get(ship.passengerRaceId());
        if (race == null) return card;
        var reserves = HouseholdProvisionPolicy.resupplyStatus(ship.storedCargoKg(), ship.passengerCount(), race, true);
        if (reserves.isEmpty()) return card;
        String waterId = HouseholdWaterPolicy.load().potableMaterialId();
        double waterRecovery = CabinAtmospherePolicy.waterRecoveryFraction(design, ship, race);
        card.setId("ship-household-supply-" + ship.id());
        AccessibleUi.apply(card);
        card.getChildren().add(new Label(LocalizationCatalog.text("ui.ship.provisions.heading")));
        card.getChildren().add(new Label(LocalizationCatalog.text("ui.ship.provisions.note")));
        reserves.forEach(reserve -> card.getChildren().add(reserveLabel(reserve, waterId, waterRecovery)));
        return card;
    }

    private static Label reserveLabel(HouseholdProvisionPolicy.Reserve reserve, String waterId,
                                      double waterRecovery) {
        if (!waterId.equals(reserve.materialId()) || waterRecovery <= 1e-9)
            return new Label(LocalizationCatalog.format("ui.ship.provisions.item",
                    MaterialDisplayNames.name(reserve.materialId()), reserve.stockKg(),
                    reserve.dailyUseKg(), reserve.daysRemaining()));
        if (reserve.stockKg() + 1e-6 < reserve.dailyUseKg())
            return new Label(LocalizationCatalog.format("ui.ship.provisions.water_shortfall",
                    MaterialDisplayNames.name(reserve.materialId()), reserve.stockKg(),
                    reserve.dailyUseKg(), waterRecovery * 100));
        double netDailyLoss = reserve.dailyUseKg() * (1 - waterRecovery);
        if (netDailyLoss <= 1e-9)
            return new Label(LocalizationCatalog.format("ui.ship.provisions.water_closed_loop",
                    MaterialDisplayNames.name(reserve.materialId()), reserve.stockKg(),
                    reserve.dailyUseKg(), waterRecovery * 100));
        double days = 1 + (reserve.stockKg() - reserve.dailyUseKg()) / netDailyLoss;
        return new Label(LocalizationCatalog.format("ui.ship.provisions.water_recovery",
                MaterialDisplayNames.name(reserve.materialId()), reserve.stockKg(), reserve.dailyUseKg(),
                waterRecovery * 100, netDailyLoss, days));
    }

    private static Map<String, Race> loadRaces() {
        try {
            return DataModelLoader.loadRaces().stream().collect(Collectors.toUnmodifiableMap(Race::id, race -> race));
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
