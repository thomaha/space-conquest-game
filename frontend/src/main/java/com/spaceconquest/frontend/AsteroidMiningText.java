package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.AsteroidBeltFrontier;
import java.util.Map;

/** Locale-backed ship mining status and economic decision descriptions. */
final class AsteroidMiningText {
    private static final Map<String, String> STATUS = Map.ofEntries(
            Map.entry("Cancelled", "cancelled"), Map.entry("Extracting", "extracting"),
            Map.entry("Searching: target located", "target_located"), Map.entry("Target located", "target_located"),
            Map.entry("Searching: find has no profitable receiver", "no_profitable_receiver"),
            Map.entry("Previous deposit depleted", "deposit_depleted"), Map.entry("Deposit depleted", "deposit_depleted"),
            Map.entry("Mining ship unavailable", "ship_unavailable"), Map.entry("Waiting for electrical power", "electrical_wait"),
            Map.entry("No belt resources", "no_resources"), Map.entry("Cargo hold full", "cargo_full"),
            Map.entry("Travelling to preferred mining belt", "travel_belt"),
            Map.entry("Travelling to asteroid deposit", "travel_deposit"),
            Map.entry("Seeking fuel before mining", "seeking_fuel"), Map.entry("Waiting for travel fuel or propulsion", "travel_fuel"));
    private static final Map<String, String> DECISIONS = Map.ofEntries(
            Map.entry("Positive projected return", "positive_return"),
            Map.entry("Projected route costs exceed sale value", "route_costs"),
            Map.entry("Sale value does not cover miner delivery fuel", "sale_fuel"),
            Map.entry("No funded profitable buyer route", "no_buyer_route"),
            Map.entry("Mining equipment unavailable", "equipment_unavailable"),
            Map.entry("No cargo capacity for this find", "no_capacity"),
            Map.entry("Could not project a loaded ship", "projection_failed"),
            Map.entry("No reachable service point can receive the ore", "no_service"),
            Map.entry("Nearest mining base has no storage capacity", "base_full"),
            Map.entry("Delivery fuel cost could not be estimated", "fuel_unavailable"));

    private AsteroidMiningText() {}

    static String status(GameState state, String value) {
        if (value == null || value.isBlank()) return LocalizationCatalog.text("ui.asteroid_mining.status.unknown");
        if (value.startsWith("Extracting | planned service: "))
            return LocalizationCatalog.format("ui.asteroid_mining.status.planned_service",
                    serviceName(state, value.substring("Extracting | planned service: ".length())));
        if (value.startsWith("Extracting | "))
            return LocalizationCatalog.format("ui.asteroid_mining.status.extracting_waiting",
                    serviceStatus(state, value.substring("Extracting | ".length())));
        if (value.startsWith("Waiting: ")) return LocalizationCatalog.format(
                "ui.asteroid_mining.status.waiting", serviceStatus(state, value));
        if (value.equals("Corporate order: search belt"))
            return LocalizationCatalog.text("ui.asteroid_mining.status.corporate_search");
        if (value.equals("Searching: find has no profitable receiver"))
            return LocalizationCatalog.text("ui.asteroid_mining.status.no_profitable_receiver");
        if (value.startsWith("Searching: ")) return LocalizationCatalog.text("ui.asteroid_mining.status.searching");
        if (value.startsWith("Returning to mining service point: ")) return LocalizationCatalog.format(
                "ui.asteroid_mining.status.returning", serviceName(state,
                        value.substring("Returning to mining service point: ".length())));
        String plannedMarker = "Returning to mining service point | planned service: ";
        if (value.startsWith(plannedMarker)) return LocalizationCatalog.format(
                "ui.asteroid_mining.status.returning", serviceName(state,
                        value.substring(plannedMarker.length())));
        String key = STATUS.get(value);
        if (key != null) return LocalizationCatalog.text("ui.asteroid_mining.status." + key);
        return problem(state, value);
    }

    static String serviceStatus(GameState state, String value) {
        String detail = value.startsWith("Waiting: ") ? value.substring("Waiting: ".length()) : value;
        String key = switch (detail) {
            case "no owned base or commercial hub is available in this system" -> "no_service";
            case "no refueling service is available in this system" -> "no_fuel_service";
            case "protected fuel reserve cannot reach the nearest service point" -> "unreachable_service";
            case "nearest owned base storage is full" -> "base_full";
            case "base fuel stock is below the safe round-trip requirement" -> "base_fuel_low";
            case "nearest owned base has no compatible fuel stock" -> "base_no_fuel";
            case "nearest commercial hub has no funds for fuel" -> "hub_no_funds";
            case "available hub fuel is below the safe round-trip requirement" -> "hub_fuel_low";
            case "nearest commercial hub lacks compatible fuel stock" -> "hub_no_fuel";
            case "nearest commercial hub storage is full" -> "hub_full";
            case "nearest commercial hub buyer funds are exhausted" -> "buyer_no_funds";
            case "nearest commercial hub is outside the safe service range" -> "hub_out_of_range";
            case "nearest commercial hub has no payable offer for this ore" -> "hub_no_offer";
            default -> null;
        };
        return key == null ? LocalizationCatalog.text("ui.asteroid_mining.service.unknown")
                : LocalizationCatalog.text("ui.asteroid_mining.service.reason." + key);
    }

    static String decisionReason(String value) {
        return LocalizationCatalog.text("ui.asteroid_mining.decision.reason."
                + DECISIONS.getOrDefault(value, "unknown"));
    }

    private static String problem(GameState state, String value) {
        String key = switch (value) {
            case "Owner unavailable" -> "owner";
            case "Captured mining ship unavailable" -> "captured_ship";
            case "Deposit undiscovered or depleted" -> "deposit";
            case "Target does not match requested resource" -> "wrong_resource";
            case "Deposit access unavailable" -> "access";
            case "Travel to the deposit first" -> "travel_first";
            case "Release other ship commitments first" -> "commitments";
            case "Mining research unavailable" -> "research";
            case "No healthy mining equipment supports this body" -> "hardware";
            case "Cargo hold full" -> "cargo_full";
            default -> null;
        };
        return key == null ? LocalizationCatalog.text("ui.asteroid_mining.status.unknown")
                : LocalizationCatalog.text("ui.asteroid_mining.status.problem." + key);
    }

    static String serviceName(GameState state, String value) {
        if (value.startsWith("base ")) return LocalizationCatalog.format("ui.asteroid_mining.service.base",
                value.substring("base ".length()));
        if (value.startsWith("commercial hub ")) {
            String id = value.substring("commercial hub ".length());
            String location = state == null ? LocalizationCatalog.text("ui.asteroid_mining.unknown_site")
                    : state.commercialHubs().stream().filter(hub -> id.equals(hub.id()))
                    .map(hub -> hubLocation(state, hub.entityId())).findFirst()
                    .orElse(LocalizationCatalog.text("ui.asteroid_mining.unknown_site"));
            return LocalizationCatalog.format("ui.asteroid_mining.commercial_hub_at", location);
        }
        return LocalizationCatalog.text("ui.asteroid_mining.unknown_site");
    }

    private static String hubLocation(GameState state, String entityId) {
        var belt = AsteroidBeltFrontier.belt(state, entityId);
        return belt == null ? CorporateDisplayNames.headquarters(state, entityId) : AsteroidBeltDisplayNames.name(belt);
    }
}
