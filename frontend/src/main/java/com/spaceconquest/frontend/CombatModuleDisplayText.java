package com.spaceconquest.frontend;

import com.spaceconquest.engine.ship.CombatModuleCatalog;
import com.spaceconquest.engine.ship.ShipMissileWeapons;
import com.spaceconquest.engine.ship.ShipModule;
import java.util.Map;
import java.util.stream.Collectors;

/** Localized, data-backed descriptions for installed combat modules. */
final class CombatModuleDisplayText {
    private CombatModuleDisplayText() {}

    static String description(ShipModule module) {
        if (module == null) return LocalizationCatalog.text("ui.ship_designer.unknown_module");
        var application = CombatModuleCatalog.application(module.id());
        if (application == null) return ShipModuleDisplayNames.name(module);
        var text = new StringBuilder(LocalizationCatalog.format("ui.combat_module.description.header",
                applicationName(application.id(), application.name()), applicationDescription(application.id(), application.description()),
                requiredApplications(application.requiredTechnologies()), module.powerDrawKw(), module.dryMassKg()));
        var generation = application.development() == null ? null
                : application.development().generation(Math.max(1, module.manufacturingGrade()));
        if (generation != null && !generation.productRequirements().isEmpty())
            append(text, "ui.combat_module.description.supporting_development",
                    generation.productRequirements().entrySet().stream().map(entry -> LocalizationCatalog.format(
                            "ui.combat_module.description.grade_requirement", requirementName(entry.getKey()), entry.getValue()))
                            .collect(Collectors.joining(LocalizationCatalog.text("ui.combat_module.description.list_separator"))));
        appendWeapon(text, module);
        appendDefense(text, module);
        append(text, "ui.combat_module.description.operational", new Object[0]);
        return text.toString();
    }

    private static void appendWeapon(StringBuilder text, ShipModule module) {
        Map<String, Double> stats = module.operationalStats();
        if (stats.containsKey("weaponDamage")) append(text, "ui.combat_module.description.weapon_damage",
                stats.get("weaponDamage"), ShipMissileWeapons.projectile(module)
                        ? LocalizationCatalog.text("ui.combat_module.description.launch")
                        : LocalizationCatalog.text("ui.combat_module.description.salvo"), stats.get("weaponSalvoKwh"),
                stats.get("weaponRangeMeters") / 1000);
        if (stats.containsKey("shotsPerRound")) append(text, "ui.combat_module.description.pulses", stats.get("shotsPerRound"));
        if (stats.containsKey("accuracy")) append(text, "ui.combat_module.description.accuracy", stats.get("accuracy") * 100);
        if (stats.containsKey("shieldBypassFraction")) append(text, "ui.combat_module.description.shield_bypass",
                stats.get("shieldBypassFraction") * 100);
        if (stats.getOrDefault("electronicDamageFraction", 0.0) > 0)
            append(text, "ui.combat_module.description.electronic_damage", stats.get("electronicDamageFraction") * 100);
        if (stats.containsKey("heavyArmorThresholdCm")) append(text, "ui.combat_module.description.heavy_armor",
                stats.get("heavyArmorThresholdCm"), stats.get("heavyArmorDamageMultiplier"));
        if (stats.getOrDefault("armorAbsorptionPerCm", 0.0) > 0)
            append(text, "ui.combat_module.description.armor_absorption", stats.get("armorAbsorptionPerCm"));
        if (stats.getOrDefault("rangeAccuracyFalloff", 0.0) > 0)
            append(text, "ui.combat_module.description.range_falloff", stats.get("rangeAccuracyFalloff") * 100);
    }

    private static void appendDefense(StringBuilder text, ShipModule module) {
        Map<String, Double> stats = module.operationalStats();
        if (stats.getOrDefault("pointDefenseRequiresTargetElectronics", 0.0) > 0)
            append(text, "ui.combat_module.description.electronic_targets_only", new Object[0]);
        if (stats.containsKey("pointDefenseCapacity")) append(text, "ui.combat_module.description.point_defense",
                stats.get("pointDefenseCapacity"), stats.get("pointDefenseRangeMeters") / 1000, stats.get("pointDefenseShotKwh"));
        if (stats.containsKey("shieldCapacity")) append(text, "ui.combat_module.description.shield",
                stats.get("shieldCapacity"), stats.get("shieldRechargePointsPerHour"), stats.get("shieldRechargeKwhPerPoint"));
        if (stats.containsKey("hangarCraftCapacity")) append(text, "ui.combat_module.description.hangar", stats.get("hangarCraftCapacity"));
        if (!module.ammunitionId().isBlank()) append(text, "ui.combat_module.description.ammunition",
                stats.get("ammunitionMassKg"), MaterialDisplayNames.name(module.ammunitionId()));
        if (ShipMissileWeapons.projectile(module)) append(text, "ui.combat_module.description.projectile",
                stats.get("launchesPerRound"), stats.get("projectileSpeedMetersPerSecond") / 1000);
        if (stats.getOrDefault("requiresLiveGuidance", 0.0) > 0)
            append(text, "ui.combat_module.description.live_guidance", new Object[0]);
    }

    private static String requiredApplications(java.util.List<String> ids) {
        if (ids.isEmpty()) return LocalizationCatalog.text("ui.combat_module.description.no_prerequisites");
        return ids.stream().map(CombatModuleDisplayText::applicationOrTechnologyName)
                .collect(Collectors.joining(LocalizationCatalog.text("ui.combat_module.description.list_separator")));
    }

    private static String applicationOrTechnologyName(String id) {
        String app = LocalizationCatalog.textOr("application." + id + ".name", null);
        if (!app.startsWith("⟦")) return app;
        return TechnologyDisplayNames.technology(id);
    }

    private static String applicationName(String id, String fallback) {
        return LocalizationCatalog.textOr("application." + id + ".name", fallback);
    }

    private static String applicationDescription(String id, String fallback) {
        return LocalizationCatalog.textOr("application." + id + ".description", fallback);
    }

    private static String requirementName(String id) {
        String application = LocalizationCatalog.textOr("application." + id + ".name", null);
        return application.startsWith("⟦") ? MaterialDisplayNames.name(id) : application;
    }

    private static void append(StringBuilder text, String fieldId, Object... values) {
        text.append(LocalizationCatalog.format(fieldId, values)).append(' ');
    }
}
