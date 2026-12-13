package com.spaceconquest.frontend;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Converts validator diagnostics into locale-backed presentation text. */
final class ShipDesignValidationText {
    private static final Pattern SLOTS = Pattern.compile("Total allocated module slots \\((\\d+)\\) exceeds hull frame limit \\((\\d+)\\)");
    private static final Pattern INTEGRITY = Pattern.compile("Calculated structural integrity \\(([^)]+)\\) fails minimum ceiling \\(([^)]+)\\)");
    private static final Pattern POWER = Pattern.compile("Power grid deficit: output \\(([^)]+)\\) is less than total draw \\(([^)]+)\\)");
    private static final Pattern COMPLEXITY = Pattern.compile("Equipped module complexity \\((\\d+)\\) exceeds available manufacturing complexity \\((\\d+)\\)");
    private static final Pattern UNKNOWN_COMPONENT = Pattern.compile("Unknown component: (.+)");
    private static final Pattern HULL_CAPACITY = Pattern.compile("Hull capacity exceeds researched structural engineering limit of (\\d+)");
    private static final Pattern ARMOR_THICKNESS = Pattern.compile("Armor thickness exceeds the selected hull technology limit of ([0-9.]+) cm");
    private static final Pattern CIVILIAN_WEAPON_LIMIT = Pattern.compile("Civilian designs may install at most (\\d+) weapon modules");
    private static final Map<String, String> FIELDS = Map.ofEntries(
            Map.entry("A blueprint and realized design ID are required", "ui.ship_designer.validation.design_id_required"),
            Map.entry("A game state and design specification are required", "ui.ship_designer.validation.design_input_required"),
            Map.entry("A blueprint ID, name and owner are required", "ui.ship_designer.validation.design_identity_required"),
            Map.entry("Component installation identities must be unique and match the module list", "ui.ship_designer.validation.installation_identity"),
            Map.entry("Blueprints require an empire or an affiliated corporation in a compatible society", "ui.ship_designer.validation.owner_required"),
            Map.entry("Armor thickness must be a nonnegative finite value", "ui.ship_designer.validation.armor_thickness_value"),
            Map.entry("A new blueprint requires exactly one recognized main drive", "ui.ship_designer.validation.one_main_drive"),
            Map.entry("The selected propulsion drive has not been researched", "ui.ship_designer.validation.drive_research"),
            Map.entry("The selected electrical source has not been researched", "ui.ship_designer.validation.power_research"),
            Map.entry("The selected sensor module has not been researched", "ui.ship_designer.validation.sensor_research"),
            Map.entry("The selected combat module has not been researched", "ui.ship_designer.validation.combat_research"),
            Map.entry("Ship repair workshops require electricity, industrial production and robotics research", "ui.ship_designer.validation.repair_research"),
            Map.entry("Mining equipment requires its technological application and prerequisites", "ui.ship_designer.validation.mining_research"),
            Map.entry("Selected ship equipment requires higher Electronics or Computer development", "ui.ship_designer.validation.equipment_grade"),
            Map.entry("Compact freighter equipment requires electricity and industrial production research", "ui.ship_designer.validation.freighter_research"),
            Map.entry("The conditioned long-range tank requires a supported chemical mixture within its volume limit", "ui.ship_designer.validation.tank_compatibility"),
            Map.entry("Dedicated supply storage and transfer equipment require electricity research", "ui.ship_designer.validation.supply_research"),
            Map.entry("Cryogenic stasis has not been researched", "ui.ship_designer.validation.stasis_research"),
            Map.entry("Cannot load structural materials", "ui.ship_designer.validation.materials_unavailable"),
            Map.entry("Hull and armor must use known structural materials", "ui.ship_designer.validation.unknown_hull_material"),
            Map.entry("The selected armor plate production application has not been researched", "ui.ship_designer.validation.armor_research"),
            Map.entry("Selected structural stock is not available for this hull design", "ui.ship_designer.validation.structural_stock"),
            Map.entry("The researched frame recipe references an unknown structural stock material", "ui.ship_designer.validation.unknown_frame_material"),
            Map.entry("Hull geometry does not provide the minimum interior volume for this frame capacity", "ui.ship_designer.validation.hull_geometry"),
            Map.entry("The selected hull frame requires higher Electronics or Computer development", "ui.ship_designer.validation.frame_grade"),
            Map.entry("The selected whole-vehicle return protection stock is not available for this hull design", "ui.ship_designer.validation.return_stock"),
            Map.entry("Whole-vehicle return protection production has not been researched", "ui.ship_designer.validation.return_research"),
            Map.entry("Whole-vehicle return protection application prerequisites are not met", "ui.ship_designer.validation.return_prerequisites"),
            Map.entry("This hull application does not define whole-vehicle return protection coverage", "ui.ship_designer.validation.return_coverage"),
            Map.entry("Whole-vehicle return-protection attachment production is unavailable", "ui.ship_designer.validation.return_attachment"),
            Map.entry("Orbital launcher and freight shuttle profiles require a payload or cargo hold", "ui.ship_designer.validation.profile_cargo"),
            Map.entry("Orbital launcher and freight shuttle profiles require propulsion fuel capacity", "ui.ship_designer.validation.profile_fuel"));

    private ShipDesignValidationText() {}

    static String join(List<String> errors, String separator) {
        return errors.stream().map(ShipDesignValidationText::translate).collect(java.util.stream.Collectors.joining(separator));
    }

    static String translate(String error) {
        String field = FIELDS.get(error);
        if (field != null) return LocalizationCatalog.text(field);
        if (error.equals("A recognized main drive needs one drive and a positive propellant tank capacity"))
            return LocalizationCatalog.text("ui.ship_designer.validation.main_drive");
        Matcher matcher = CIVILIAN_WEAPON_LIMIT.matcher(error);
        if (matcher.matches()) return LocalizationCatalog.format(
                "ui.ship_designer.validation.civilian_weapon_limit", matcher.group(1));
        matcher = UNKNOWN_COMPONENT.matcher(error);
        if (matcher.matches()) return LocalizationCatalog.format("ui.ship_designer.validation.unknown_component",
                ShipModuleDisplayNames.name(matcher.group(1)));
        matcher = HULL_CAPACITY.matcher(error);
        if (matcher.matches()) return LocalizationCatalog.format("ui.ship_designer.validation.hull_capacity", matcher.group(1));
        matcher = ARMOR_THICKNESS.matcher(error);
        if (matcher.matches()) return LocalizationCatalog.format("ui.ship_designer.validation.armor_thickness", matcher.group(1));
        matcher = SLOTS.matcher(error);
        if (matcher.matches()) return LocalizationCatalog.format("ui.ship_designer.validation.slots",
                matcher.group(1), matcher.group(2));
        matcher = INTEGRITY.matcher(error);
        if (matcher.matches()) return LocalizationCatalog.format("ui.ship_designer.validation.integrity",
                matcher.group(1), matcher.group(2));
        matcher = POWER.matcher(error);
        if (matcher.matches()) return LocalizationCatalog.format("ui.ship_designer.validation.power",
                matcher.group(1), matcher.group(2));
        matcher = COMPLEXITY.matcher(error);
        if (matcher.matches()) return LocalizationCatalog.format("ui.ship_designer.validation.complexity",
                matcher.group(1), matcher.group(2));
        return LocalizationCatalog.text("ui.ship_designer.validation.other");
    }
}
