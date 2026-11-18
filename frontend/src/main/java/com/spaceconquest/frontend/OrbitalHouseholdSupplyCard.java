package com.spaceconquest.frontend;

import com.spaceconquest.engine.macrostructure.OrbitalHouseholdSupplyPolicy;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.economy.HouseholdAccount;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** Read-only outlook for the station's data-derived household supply needs. */
final class OrbitalHouseholdSupplyCard {
    private OrbitalHouseholdSupplyCard() {}

    static VBox create(OrbitalStation station) {
        return create(station, java.util.List.of());
    }

    static VBox create(OrbitalStation station, java.util.List<HouseholdAccount> householdAccounts) {
        if (station == null || station.populations().isEmpty()) return null;
        var reserves = OrbitalHouseholdSupplyPolicy.resupplyStatus(station, householdAccounts);
        if (reserves.isEmpty()) return null;
        var card = new VBox(4);
        card.setId("station-household-supply-" + station.id());
        AccessibleUi.apply(card);
        card.getChildren().add(new Label(LocalizationCatalog.text("ui.stations.provisions.heading")));
        card.getChildren().add(new Label(LocalizationCatalog.text("ui.stations.provisions.note")));
        String potableWaterId = com.spaceconquest.engine.economy.HouseholdWaterPolicy.load().potableMaterialId();
        reserves.forEach(reserve -> {
            if (potableWaterId.equals(reserve.materialId())) {
                String waterKey = reserve.recoveryMeetsDemand()
                        ? "ui.stations.provisions.waterSustainable" : "ui.stations.provisions.waterItem";
                if (reserve.recoveryMeetsDemand()) {
                    card.getChildren().add(new Label(LocalizationCatalog.format(waterKey,
                            MaterialDisplayNames.name(reserve.materialId()), reserve.stockKg(), reserve.dailyUseKg(),
                            reserve.recoveredDailyKg(), reserve.netDailyLossKg())));
                } else {
                    card.getChildren().add(new Label(LocalizationCatalog.format(waterKey,
                            MaterialDisplayNames.name(reserve.materialId()), reserve.stockKg(), reserve.dailyUseKg(),
                            reserve.recoveredDailyKg(), reserve.netDailyLossKg(), reserve.daysRemaining())));
                }
                if (reserve.wastewaterQueuedKg() > 0) {
                    card.getChildren().add(new Label(LocalizationCatalog.format(
                            "ui.stations.provisions.waterQueue", reserve.wastewaterQueuedKg(),
                            reserve.queuedRecoveryKg())));
                }
            } else {
                card.getChildren().add(new Label(LocalizationCatalog.format("ui.stations.provisions.item",
                        MaterialDisplayNames.name(reserve.materialId()), reserve.stockKg(),
                        reserve.dailyUseKg(), reserve.daysRemaining())));
            }
        });
        return card;
    }
}
