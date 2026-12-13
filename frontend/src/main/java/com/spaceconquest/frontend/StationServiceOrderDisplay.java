package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.StationServiceOrder;

/** Renders queued station service without exposing internal IDs or stored English reason strings. */
final class StationServiceOrderDisplay {
    private StationServiceOrderDisplay() {}

    static String text(GameState state, StationServiceOrder order) {
        String service = order.serviceType() == StationServiceOrder.ServiceType.SUPPLY_RESTOCK
                ? LocalizationCatalog.text("ui.ship_supply_storage.service_restock")
                : LocalizationCatalog.text("ui.ship_supply_storage.service_refuel");
        String status = status(order);
        String progress = progress(order);
        return LocalizationCatalog.format("ui.ship_supply_storage.station_service_entry",
                service, sourceName(state, order), progress, status);
    }

    private static String status(StationServiceOrder order) {
        if (order.paused()) return LocalizationCatalog.text("ui.ship_supply_storage.service_paused");
        return LocalizationCatalog.text("ui.ship_supply_storage.service_phase." +
                order.phase().name().toLowerCase(java.util.Locale.ROOT));
    }

    private static String progress(StationServiceOrder order) {
        if (order.serviceType() != StationServiceOrder.ServiceType.SUPPLY_RESTOCK) {
            return LocalizationCatalog.format("ui.ship_supply_storage.service_fuel_progress",
                    quantity(order.transferredPropellantKg()), quantity(order.requestedPropellantKg()));
        }
        String transferred = order.transferredMaterialsKg().isEmpty() ? "—"
                : MaterialDisplayNames.quantitiesKg(order.transferredMaterialsKg());
        String remaining = order.remainingMaterialsKg().isEmpty() ? "—"
                : MaterialDisplayNames.quantitiesKg(order.remainingMaterialsKg());
        return LocalizationCatalog.format("ui.ship_supply_storage.service_cargo_progress", transferred, remaining);
    }

    private static String sourceName(GameState state, StationServiceOrder order) {
        var hub = state.commercialHubs().stream().filter(item -> order.sourceId().equals(item.id()))
                .findFirst().orElse(null);
        if (hub != null) {
            var hostStation = state.orbitalStations().stream()
                    .filter(item -> hub.entityId().equals(item.id())).findFirst().orElse(null);
            return hostStation == null ? FleetDisplayNames.body(state, hub.entityId()) : hostStation.name();
        }
        var station = state.orbitalStations().stream().filter(item -> order.sourceId().equals(item.id()))
                .findFirst().orElse(null);
        return station == null ? LocalizationCatalog.text("ui.ship_supply_storage.service_supplier")
                : station.name();
    }

    private static String quantity(double kg) {
        return String.format(java.util.Locale.ROOT, "%,.1f", kg);
    }
}
