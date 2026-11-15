package com.spaceconquest.frontend;

import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Localizes known shipyard quote blockers without exposing raw material IDs. */
final class ShipYardBlockerDisplay {
    private static final Map<String, String> FIELDS = Map.ofEntries(
            Map.entry("Choose an owned ship and target model.", "ui.shipyard.blocker.choose_ship_and_design"),
            Map.entry("Ship ownership or society does not permit this refit.", "ui.shipyard.blocker.refit_ownership"),
            Map.entry("Owned source and target models need captured assemblies and hulls.", "ui.shipyard.blocker.captured_models_required"),
            Map.entry("The target loadout is not buildable: ", "ui.shipyard.blocker.target_not_buildable"),
            Map.entry("Cancel the fleet's automatic salvage order before refitting a ship in it.", "ui.shipyard.blocker.cancel_salvage"),
            Map.entry("Destroyed ships cannot be refitted.", "ui.shipyard.blocker.destroyed_refit"),
            Map.entry("This ship already has a refit order.", "ui.shipyard.blocker.refit_reserved"),
            Map.entry("Release the fleet's guard, escort, interception or repair mission before refitting.", "ui.shipyard.blocker.release_mission_refit"),
            Map.entry("Cancel mining before refitting this ship.", "ui.shipyard.blocker.cancel_mining_refit"),
            Map.entry("The ship is outside controlled territory.", "ui.shipyard.blocker.outside_territory"),
            Map.entry("Finish current travel before refitting.", "ui.shipyard.blocker.finish_travel_refit"),
            Map.entry("Dock or land at an accessible shipyard first.", "ui.shipyard.blocker.dock_for_refit"),
            Map.entry("Finish the pending commissioning deployment before refitting.", "ui.shipyard.blocker.finish_deployment_refit"),
            Map.entry("Release the ship's committed supply or trade service before refitting.", "ui.shipyard.blocker.release_service_refit"),
            Map.entry("Target model requires unavailable research or engineering capability.", "ui.shipyard.blocker.missing_research"),
            Map.entry("No equipment or structural refit is required.", "ui.shipyard.blocker.no_change"),
            Map.entry("No operational accessible yard at this site supports the target complexity.", "ui.shipyard.blocker.no_refit_yard"),
            Map.entry("Yard work is unavailable because of staffing, power or operating state.", "ui.shipyard.blocker.yard_not_operational"),
            Map.entry("The service yard's admitted queue would be exceeded.", "ui.shipyard.blocker.queue_exceeded"),
            Map.entry("The quoted service fee is not funded.", "ui.shipyard.blocker.service_fee_unfunded"),
            Map.entry("The complete material bill is not funded from accessible stock.", "ui.shipyard.blocker.materials_unfunded"),
            Map.entry("Current funds do not cover materials, service and the estimated ongoing yard operating cost.", "ui.shipyard.blocker.total_cost_unfunded"),
            Map.entry("Transfer strike craft before reducing their hangar capacity.", "ui.shipyard.blocker.transfer_craft"),
            Map.entry("Finish pending strike craft construction before refitting their carrier.", "ui.shipyard.blocker.finish_craft_construction"),
            Map.entry("Disembark passengers before refit work.", "ui.shipyard.blocker.disembark_refit"),
            Map.entry("Drain existing main propellant before replacing its tank or changing to an incompatible drive mixture.", "ui.shipyard.blocker.drain_propellant"),
            Map.entry("Unload main propellant exceeding the target tank capacity.", "ui.shipyard.blocker.excess_propellant"),
            Map.entry("Unload incompatible or excess dedicated supply inventory.", "ui.shipyard.blocker.excess_supplies"),
            Map.entry("Target model lacks captured electrical equipment.", "ui.shipyard.blocker.missing_electrical_equipment"),
            Map.entry("Discharge or externally store battery charge before replacing charged battery hardware.", "ui.shipyard.blocker.battery_hardware_charged"),
            Map.entry("Discharge battery energy exceeding the target capacity.", "ui.shipyard.blocker.excess_battery_charge"),
            Map.entry("Unload working generator supplies before replacing their storage hardware.", "ui.shipyard.blocker.generator_storage_loaded"),
            Map.entry("Unload generator supplies exceeding target compartment capacity.", "ui.shipyard.blocker.excess_generator_supplies"),
            Map.entry("Reduce shield charge to the target model's retained capacity before refit.", "ui.shipyard.blocker.excess_shield_charge"),
            Map.entry("Owned ship and permitted society are required.", "ui.shipyard.blocker.owned_ship_required"),
            Map.entry("Owned captured hull and assembly are required.", "ui.shipyard.blocker.captured_hull_required"),
            Map.entry("The ship already has yard work.", "ui.shipyard.blocker.yard_work_reserved"),
            Map.entry("An accessible yard in controlled territory is required.", "ui.shipyard.blocker.controlled_yard_required"),
            Map.entry("Dock or land at the yard first.", "ui.shipyard.blocker.dock_for_retirement"),
            Map.entry("Unload unidentified main fuel first.", "ui.shipyard.blocker.unidentified_fuel"),
            Map.entry("No operational accessible yard supports this hardware.", "ui.shipyard.blocker.no_retirement_yard"),
            Map.entry("Funded yard capacity is unavailable.", "ui.shipyard.blocker.retirement_capacity"),
            Map.entry("Service queue is too long.", "ui.shipyard.blocker.retirement_queue"),
            Map.entry("Current funds cannot cover dismantling fees; future salvage proceeds are not advance funding.", "ui.shipyard.blocker.retirement_fees_unfunded"),
            Map.entry("Cancel mining before retiring this ship.", "ui.shipyard.blocker.cancel_mining_retirement"),
            Map.entry("Destroyed ships require wreck salvage rather than retirement.", "ui.shipyard.blocker.destroyed_retirement"),
            Map.entry("Finish travel and release the fleet mission first.", "ui.shipyard.blocker.finish_mission_retirement"),
            Map.entry("Disembark passengers first.", "ui.shipyard.blocker.disembark_retirement"),
            Map.entry("Finish committed trade or supply service first.", "ui.shipyard.blocker.finish_service_retirement"),
            Map.entry("Finish scheduled supply transfers first.", "ui.shipyard.blocker.finish_transfers_retirement"),
            Map.entry("Finish commissioning deployment first.", "ui.shipyard.blocker.finish_deployment_retirement"),
            Map.entry("Claim prepaid return fuel at its reserved port before retirement.", "ui.shipyard.blocker.claim_fuel_retirement"),
            Map.entry("Transfer or dismantle strike craft and finish their construction first.", "ui.shipyard.blocker.transfer_craft_retirement"),
            Map.entry("A local market is required for recovered materials.", "ui.shipyard.blocker.local_market_required"),
            Map.entry("Market storage cannot accept all recovered materials.", "ui.shipyard.blocker.market_storage_full"),
            Map.entry("Market tariff is invalid.", "ui.shipyard.blocker.invalid_tariff"),
            Map.entry("Market funds cannot buy the complete recovery.", "ui.shipyard.blocker.market_funds_insufficient"),
            Map.entry("Refit ship unavailable", "ui.shipyard.blocker.refit_unavailable"),
            Map.entry("Refit ship or reservation unavailable", "ui.shipyard.blocker.refit_reservation_unavailable"),
            Map.entry("Refit ship must remain at its yard", "ui.shipyard.blocker.refit_must_stay"),
            Map.entry("Source blueprint unavailable", "ui.shipyard.blocker.source_blueprint_unavailable"),
            Map.entry("Retirement ship or yard unavailable", "ui.shipyard.blocker.retirement_unavailable"),
            Map.entry("Retirement yard access unavailable", "ui.shipyard.blocker.retirement_access_unavailable"),
            Map.entry("Operational replacement unavailable", "ui.shipyard.blocker.replacement_unavailable"));
    private static final Pattern CARGO = Pattern.compile("Unload ([0-9.]+) kg of cargo to fit the target model\\.");
    private static final Pattern MATERIAL_PRICE = Pattern.compile("No valid recovery price for ([A-Za-z0-9_./-]+)\\.");
    private static final Pattern GENERATOR_MATERIAL = Pattern.compile("Unload generator material unsupported by the target model: ([A-Za-z0-9_./-]+)");

    private ShipYardBlockerDisplay() {}

    static Set<String> localizationFields() {
        var fields = new java.util.HashSet<>(FIELDS.values());
        fields.addAll(Set.of("ui.shipyard.blocker.unknown", "ui.shipyard.blocker.cargo_excess",
                "ui.shipyard.blocker.recovery_price", "ui.shipyard.blocker.generator_material"));
        return Set.copyOf(fields);
    }

    static String display(String reason) {
        if (reason == null || reason.isBlank()) return LocalizationCatalog.text("ui.shipyard.blocker.unknown");
        String field = FIELDS.get(reason);
        if (field != null) return LocalizationCatalog.text(field);
        if (reason.startsWith("The target loadout is not buildable: "))
            return LocalizationCatalog.text("ui.shipyard.blocker.target_not_buildable");
        Matcher cargo = CARGO.matcher(reason);
        if (cargo.matches()) return LocalizationCatalog.format("ui.shipyard.blocker.cargo_excess", cargo.group(1));
        Matcher price = MATERIAL_PRICE.matcher(reason);
        if (price.matches()) return LocalizationCatalog.format("ui.shipyard.blocker.recovery_price", MaterialDisplayNames.name(price.group(1)));
        Matcher generator = GENERATOR_MATERIAL.matcher(reason);
        if (generator.matches()) return LocalizationCatalog.format("ui.shipyard.blocker.generator_material", MaterialDisplayNames.name(generator.group(1)));
        return LocalizationCatalog.text("ui.shipyard.blocker.unknown");
    }
}
