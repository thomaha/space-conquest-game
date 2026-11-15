package com.spaceconquest.frontend;

import com.spaceconquest.control.ai.SupplyInvestmentStatus;
import com.spaceconquest.engine.GameState;

/** Localized summary of AI supply-investment diagnostics, resolving saved entity IDs for display. */
final class SupplyInvestmentDisplayText {
    private SupplyInvestmentDisplayText() {}

    static String row(GameState state, SupplyInvestmentStatus.Row row) {
        String app = row.applicationId().isBlank() ? "" : LocalizationCatalog.format(
                "ui.supply_investment.application_suffix",
                TechnologyDisplayNames.application(row.applicationId()));
        return LocalizationCatalog.format("ui.supply_investment.row", location(state, row.bodyId()),
                action(row.action()), row.materialId().isBlank()
                        ? LocalizationCatalog.text("ui.supply_investment.launch_service")
                        : MaterialDisplayNames.name(row.materialId()),
                app, reason(row.action(), row.reason()));
    }

    private static String location(GameState state, String id) {
        if (id == null || id.isBlank()) return LocalizationCatalog.text("ui.supply_investment.unknown_location");
        if (state == null) return id;
        if (id.contains(" → ")) {
            String[] hubs = id.split(" → ", 2);
            return LocalizationCatalog.format("ui.supply_investment.hub_route", hub(state, hubs[0]), hub(state, hubs[1]));
        }
        var hub = state.commercialHubs().stream().filter(item -> item.id().equals(id)).findFirst().orElse(null);
        return hub == null ? FleetDisplayNames.body(state, id) : CorporateDisplayNames.headquarters(state, hub.entityId());
    }

    private static String hub(GameState state, String id) {
        var hub = state.commercialHubs().stream().filter(item -> item.id().equals(id)).findFirst().orElse(null);
        return hub == null ? LocalizationCatalog.text("ui.commercial_hubs.unknown_hub")
                : CorporateDisplayNames.headquarters(state, hub.entityId());
    }

    private static String action(String value) {
        String field = switch (value) {
            case "Standing survey" -> "standing_survey";
            case "Orbital survey" -> "orbital_survey";
            case "Develop remote source" -> "develop_remote_source";
            case "Existing service" -> "existing_service";
            case "Expand supplier" -> "expand_supplier";
            case "Build supplier" -> "build_supplier";
            case "Unserved demand" -> "unserved_demand";
            default -> "other";
        };
        return LocalizationCatalog.text("ui.supply_investment.action." + field);
    }

    private static String reason(String action, String source) {
        if (source == null || source.isBlank()) return LocalizationCatalog.text("ui.supply_investment.reason.other");
        if (source.equals("Restore paid staffing and launch resources"))
            return LocalizationCatalog.text("ui.supply_investment.reason.existing_service");
        if (source.equals("No funded marketplace buyer"))
            return LocalizationCatalog.text("ui.supply_investment.reason.no_funded_buyer");
        if (source.equals("No viable local production path; check sources, deposits and site conditions"))
            return LocalizationCatalog.text("ui.supply_investment.reason.no_local_path");
        if (source.equals("Need an available explorer with healthy sensors, electrical storage and equipment materials at its port"))
            return LocalizationCatalog.text("ui.supply_investment.reason.explorer_required");
        if (source.startsWith("Insufficient uncommitted generation"))
            return LocalizationCatalog.text("ui.supply_investment.reason.generation_limited");
        String field = switch (action) {
            case "Standing survey", "Orbital survey" -> "survey";
            case "Develop remote source" -> "remote_source";
            case "Existing service" -> "existing_service";
            case "Expand supplier" -> "expand_supplier";
            case "Build supplier" -> "build_supplier";
            case "Unserved demand" -> "unserved_demand";
            default -> "other";
        };
        if (source.startsWith("Survey ") || source.contains(" passes;"))
            return LocalizationCatalog.text("ui.supply_investment.reason.survey");
        if (source.startsWith("Waiting:")) return LocalizationCatalog.text("ui.supply_investment.reason.waiting");
        if (source.startsWith("No viable")) return LocalizationCatalog.text("ui.supply_investment.reason.no_local_path");
        return LocalizationCatalog.text("ui.supply_investment.reason." + field);
    }
}
