package com.spaceconquest.frontend;

import com.spaceconquest.engine.industry.DevelopedFactory;
import java.util.Locale;
/** Localizes typed factory quote blockers while keeping the engine's legacy diagnostic for non-UI consumers. */
final class FactoryQuoteBlockerDisplay {
    private FactoryQuoteBlockerDisplay() {}

    static String text(DevelopedFactory.Quote quote) {
        var blocker = quote.blockerData();
        return switch (blocker.code()) {
            case NONE -> quote.blocker();
            case UNSUPPORTED_GENERATION -> text("unsupported_generation");
            case SITE_NOT_CONTROLLED -> text("site_not_controlled");
            case GENERATION_NOT_RESEARCHED -> text("generation_not_researched");
            case SUPPORTING_LEVELS_MISSING -> text("supporting_levels_missing");
            case SITE_UNAVAILABLE -> text("site_unavailable");
            case EXISTING_FACILITY_UNAVAILABLE -> text("existing_facility_unavailable");
            case INVALID_EXPANSION -> text("invalid_expansion");
            case SIZE_LEVEL_UNAVAILABLE -> text("size_level_unavailable");
            case ACTIVE_CROPS -> text("active_crops");
            case NO_CONSTRUCTION_INVENTORY -> text("no_construction_inventory");
            case EQUIPMENT_MISSING -> equipment(blocker);
            case EXPANSION_WORK_UNDEFINED -> text("expansion_work_undefined");
            case CULTIVATION_SPACE_UNAVAILABLE -> text("cultivation_space_unavailable");
        };
    }

    private static String equipment(DevelopedFactory.BlockerData blocker) {
        return LocalizationCatalog.format("ui.industry.build.blocker.equipment_missing", EquipmentTypeDisplayNames.name(blocker.equipmentType()),
                blocker.equipmentLevel(), String.format(Locale.getDefault(), "%,.2f", blocker.missingKg()));
    }

    private static String text(String code) {
        return LocalizationCatalog.text("ui.industry.build.blocker." + code);
    }
}
