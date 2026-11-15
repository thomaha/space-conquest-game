package com.spaceconquest.frontend;

import com.spaceconquest.control.command.BuildAuxiliaryWeaponCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.*;
import com.spaceconquest.engine.ship.*;
import java.util.*;

/** Background-only construction quotes for the surface yard at the fleet's actual site. */
final class AuxiliaryBuildRows {
    private AuxiliaryBuildRows() {}
    static List<AuxiliarySupplyCard.Row> inspect(GameState state, Fleet fleet, String owner) {
        if (fleet.location().inTransit() || fleet.hasInterstellarOrder()
                || fleet.location().current().kind() != FleetLocation.Kind.SURFACE) return List.of();
        return inspect(state, fleet.currentSystemId(), fleet.location().current().entityId(), owner,
                fleet.ships().stream().map(ShipInstance::id).toList(), true);
    }
    static List<AuxiliarySupplyCard.Row> inspectSurface(GameState state, String body, String owner) {
        String system = com.spaceconquest.engine.industry.ConstructionMaterials.systemForBody(state, body);
        return system == null ? List.of() : inspect(state, system, body, owner, List.of(), false);
    }
    private static List<AuxiliarySupplyCard.Row> inspect(GameState state, String system, String body, String owner,
            List<String> carriers, boolean includeWings) {
        var rows = new ArrayList<AuxiliarySupplyCard.Row>();
        for (var order : state.auxiliaryForces().orders()) if (owner.equals(order.ownerId()) && body.equals(order.bodyId())
                && (includeWings || order.hardware().kind().equals("BATTERY")))
            rows.add(new AuxiliarySupplyCard.Row(order.id(), LocalizationCatalog.format("ui.auxiliary_build.progress",
                    LocalizationCatalog.text(order.hardware().kind().equals("WING")
                            ? "ui.auxiliary_supply.wing" : "ui.auxiliary_supply.battery"),
                    String.format(Locale.getDefault(), "%.1f", order.completedHours()),
                    String.format(Locale.getDefault(), "%.1f", order.requiredHours())), null, false));
        for (var chassis : AuxiliaryApplicationCatalog.applications()) {
            if (!AuxiliaryApplicationCatalog.researched(state, owner, chassis.id())) continue;
            for (var weaponId : CombatModuleCatalog.IDS) {
                var weaponApp = CombatModuleCatalog.application(weaponId);
                if (!weaponApp.combatModule().operationalStats().containsKey("weaponDamage")) continue;
                var hosts = chassis.auxiliaryHardware().kind().equals("WING") ? carriers
                        : Collections.<String>singletonList(null);
                for (var host : hosts) {
                    var command = new BuildAuxiliaryWeaponCommand(owner, system, body, host, chassis.id(), weaponApp.id(), 1);
                    if (!command.validate(state)) continue;
                    var quote = AuxiliaryConstruction.order(state, owner, system, body, host, chassis.id(), weaponApp.id(), 1);
                    String key = "build-" + chassis.id() + "-" + weaponId + "-" + (host == null ? body : host);
                    String chassisName = TechnologyDisplayNames.application(chassis.id(), chassis.name());
                    String weaponName = TechnologyDisplayNames.application(weaponApp.id(), weaponApp.name());
                    String text = LocalizationCatalog.format(host == null ? "ui.auxiliary_build.queue" : "ui.auxiliary_build.queue_host",
                            chassisName, weaponName, host == null ? "" : FleetDisplayNames.ship(state, host),
                            String.format(Locale.getDefault(), "%.1f", quote.requiredHours()),
                            MaterialDisplayNames.quantitiesKg(quote.requiredKg()));
                    rows.add(new AuxiliarySupplyCard.Row(key, text, command, true));
                }
            }
        }
        return List.copyOf(rows);
    }
}
