package com.spaceconquest.frontend;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.ship.*;
import com.spaceconquest.engine.technology.ApplicationIntegration;
import java.util.*;

/** Concrete player benefits from the same catalogs used by operational consumers. */
final class ResearchBenefitText {
    private ResearchBenefitText() {}
    static String describe(TechnicalApplication app) {
        var benefits = new ArrayList<String>();
        String appName = TechnologyDisplayNames.application(app.id(), app.name());
        if (PowerPlantCatalog.find(app.id()) != null)
            benefits.add(LocalizationCatalog.format("ui.technology.benefit.power_plant", appName));
        var recipe = IndustryRecipeCatalog.find(app.id());
        if (recipe != null) benefits.add(LocalizationCatalog.format("ui.technology.benefit.facility",
                appName, String.join(", ", recipe.outputsKg().keySet().stream().sorted().map(MaterialDisplayNames::name).toList())));
        if (app.combatModule() != null) benefits.add(LocalizationCatalog.format("ui.technology.benefit.ship_equipment",
                ShipModuleDisplayNames.name(app.combatModule().id())));
        if (app.auxiliaryHardware() != null) benefits.add(LocalizationCatalog.format("ui.technology.benefit.build", appName));
        var modules = ShipApplicationProduction.moduleIdsForApplication(app.id()).stream().map(ShipComponentCatalog::module)
                .filter(Objects::nonNull).map(module -> ShipModuleDisplayNames.name(module.id())).distinct().toList();
        if (!modules.isEmpty()) benefits.add(LocalizationCatalog.format("ui.technology.benefit.ship_components", String.join(", ", modules)));
        if (benefits.isEmpty()) benefits.add(ApplicationIntegration.describe(app).status() == ApplicationIntegration.Status.PLANNED
                ? LocalizationCatalog.text("ui.technology.benefit.none")
                : LocalizationCatalog.text("ui.technology.benefit.recorded_in_description"));
        return String.join("\n", benefits);
    }
}
