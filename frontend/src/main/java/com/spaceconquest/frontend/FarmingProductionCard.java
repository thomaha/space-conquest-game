package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.*;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** Read-only cultivation details from the injected tick snapshot and application catalog. */
public final class FarmingProductionCard extends VBox {
    public FarmingProductionCard(GameState snapshot, IndustrialFacility facility) {
        var recipe = IndustryRecipeCatalog.find(facility.applicationId());
        if (recipe == null || recipe.farming() == null) { setManaged(false); return; }
        var definition = recipe.farming();
        var growth = snapshot.industryAccounts().stream().filter(a -> a.facilityId().equals(facility.id()))
                .map(IndustryAccount::farmingState).findFirst().orElse(FarmingState.empty());
        long days = growth.cultivatedBatches() == 0 ? 0 : Math.min(definition.growingDays(), snapshot.turn() - growth.startedTurn() + 1);
        getChildren().addAll(new Label(LocalizationCatalog.format("ui.industry.farming.area_cycle",
                        number(definition.requiredHectares(facility), 1), definition.growingDays())),
                new Label(LocalizationCatalog.format("ui.industry.farming.progress", days, definition.growingDays(), number(growth.cultivatedBatches(), 3))),
                new Label(LocalizationCatalog.text(definition.permits(snapshot, facility)
                        ? "ui.industry.farming.market_ready" : "ui.industry.farming.paused")));
        getChildren().forEach(node -> node.setStyle("-fx-text-fill: #dfe6e9;"));
        if (definition.controlled() != null) {
            var enclosure = definition.controlled();
            double scale = CultivationSpace.scale(snapshot, facility);
            getChildren().addAll(new Label(LocalizationCatalog.format("ui.industry.farming.enclosure",
                            number(enclosure.enclosedVolumeM3PerLine() * scale, 0), number(enclosure.footprintHectaresPerLine() * 10000 * scale, 0),
                            number(definition.requiredHectares(facility) * 10000, 0))),
                    new Label(LocalizationCatalog.format("ui.industry.farming.water_recovery",
                            number(enclosure.waterRecoveryFraction() * 100, 1), number(enclosure.makeupWaterKgPerBatch(), 1))),
                    new Label(LocalizationCatalog.format("ui.industry.farming.energy_per_batch", enclosure.energyKwhPerBatch().entrySet()
                            .stream().sorted(java.util.Map.Entry.comparingByKey())
                            .map(e -> LocalizationCatalog.format("ui.industry.farming.energy_item",
                                    LocalizationCatalog.textOr("ui.industry.energy_carrier." + e.getKey(),
                                            LocalizationCatalog.text("ui.industry.energy_carrier.unknown")), number(e.getValue(), 0)))
                            .collect(java.util.stream.Collectors.joining("; ")))),
                    new Label(LocalizationCatalog.format("ui.industry.farming.losses_per_batch", enclosure.environmentalLossesKg().entrySet().stream()
                            .map(e -> LocalizationCatalog.format("ui.industry.farming.material_loss",
                                    number(e.getValue(), 1), MaterialDisplayNames.name(e.getKey())))
                            .collect(java.util.stream.Collectors.joining("; ")))));
            if (snapshot.orbitalStations().stream().anyMatch(s -> s.id().equals(facility.planetId())))
                getChildren().add(new Label(LocalizationCatalog.format("ui.industry.farming.reserved_station_slots",
                        CultivationSpace.requiredSlots(snapshot, facility))));
            getChildren().forEach(node -> { node.setStyle("-fx-text-fill: #dfe6e9;"); ((Label) node).setWrapText(true); });
        }
    }

    private static String number(double value, int decimals) {
        return String.format(java.util.Locale.getDefault(), "%." + decimals + "f", value);
    }
}
