package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.SpaceDebrisField;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.ShipyardTechnology;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import java.util.List;

/** Read-only status for automatic station yard debris recovery. */
final class StationDebrisSalvageCard {
    private StationDebrisSalvageCard() {}

    static VBox create(GameState snapshot, OrbitalStation station) {
        if (snapshot == null || station == null || !hasSalvageYard(station)) return null;
        YardStatus yard = yardStatus(station);
        List<SpaceDebrisField> fields = nearbyFields(snapshot, station);
        double debrisMass = fields.stream().mapToDouble(SpaceDebrisField::debrisMassKg).sum();
        var card = new VBox(4);
        card.setId("station-debris-salvage-" + station.id());
        AccessibleUi.apply(card);
        card.getChildren().add(new Label(LocalizationCatalog.text("ui.station_salvage.title")));
        card.getChildren().add(new Label(LocalizationCatalog.format("ui.station_salvage.capacity",
                yard.installedCapacity(), yard.effectiveCapacity(), yard.recoveryFraction() * 100)));
        card.getChildren().add(new Label(LocalizationCatalog.format("ui.station_salvage.cargo",
                station.remainingCargoCapacityKg(), station.cargoCapacityKg())));
        card.getChildren().add(new Label(LocalizationCatalog.format("ui.station_salvage.insight", yard.effectiveInsightPoints())));
        card.getChildren().add(new Label(fields.isEmpty()
                ? LocalizationCatalog.text("ui.station_salvage.no_wrecks")
                : LocalizationCatalog.format("ui.station_salvage.nearby_wrecks", fields.size(), debrisMass)));
        Label status = new Label(status(station, yard));
        status.setId("station-debris-salvage-status-" + station.id());
        card.getChildren().add(status);
        return card;
    }

    private static String status(OrbitalStation station, YardStatus yard) {
        if (!station.isOperational()) return LocalizationCatalog.text("ui.station_salvage.status.station_offline");
        if (yard.effectiveCapacity() <= 0) return LocalizationCatalog.text("ui.station_salvage.status.no_online_yard");
        if (station.remainingCargoCapacityKg() <= 1e-6)
            return LocalizationCatalog.text("ui.station_salvage.status.cargo_full");
        return LocalizationCatalog.text("ui.station_salvage.status.automatic");
    }

    private static boolean hasSalvageYard(OrbitalStation station) {
        return station.modules().stream().map(module -> ShipyardTechnology.yard(module.type()))
                .anyMatch(yard -> yard != null && yard.debrisSalvageCapacityKgPerDay() > 0);
    }

    private static YardStatus yardStatus(OrbitalStation station) {
        double installed = 0, effective = 0, recovery = 0, insight = 0;
        for (StationModule module : station.modules()) {
            ShipyardTechnology.Yard yard = ShipyardTechnology.yard(module.type());
            if (yard == null || yard.debrisSalvageCapacityKgPerDay() <= 0) continue;
            installed += yard.debrisSalvageCapacityKgPerDay();
            recovery = Math.max(recovery, yard.debrisMaterialRecoveryFraction());
            if (!station.isOperational() || !module.isOnline() || module.requiredWorkers() <= 0) continue;
            double staffing = Math.clamp((double) module.paidWorkers() / module.requiredWorkers(), 0, 1);
            effective += yard.debrisSalvageCapacityKgPerDay() * staffing;
            insight += yard.debrisTechnologyProgressPointsPerApplication() * staffing;
        }
        return new YardStatus(installed, effective, recovery, insight);
    }

    private static List<SpaceDebrisField> nearbyFields(GameState state, OrbitalStation station) {
        String orbit = station.planetOrbitId();
        boolean systemSpace = orbit == null || orbit.isBlank() || orbit.equals(station.systemId());
        String kind = systemSpace ? "DEEP_SPACE" : "ORBIT";
        String site = systemSpace ? "system_space" : orbit;
        return state.fleetEngagements().stream().flatMap(battle -> battle.debrisFields().stream())
                .filter(field -> station.systemId().equals(field.systemId())
                        && kind.equals(field.siteKind()) && site.equals(field.siteEntityId())).toList();
    }

    private record YardStatus(double installedCapacity, double effectiveCapacity, double recoveryFraction,
                              double effectiveInsightPoints) {}
}
