package com.spaceconquest.engine.combat;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.ship.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Adapts fixed surface batteries into participants in the shared map combat flow. */
final class GroundDefenseCombatParticipant {
    static final String PREFIX = "__ground_defense_combat__";
    private GroundDefenseCombatParticipant() {}

    private record Site(String owner, String body, String system) {
        String proxyId() { return PREFIX + owner + "::" + body; }
    }

    static boolean isProxy(String fleetId) { return fleetId != null && fleetId.startsWith(PREFIX); }
    static String participantId(String fleetId) { return "surface-defense-" + fleetId.substring(PREFIX.length()); }
    static String batteryId(String shipId) { return shipId.substring(PREFIX.length()); }
    static String bodyId(String fleetId) {
        String value = fleetId.substring(PREFIX.length());
        return value.substring(value.indexOf("::") + 2);
    }

    static List<ShipDesign> designs(GameState state) {
        return state.auxiliaryForces().batteries().stream().filter(owned -> operational(owned.battery()))
                .map(owned -> design(owned.battery(), owned.ownerEntityId())).toList();
    }

    static List<Fleet> fleets(GameState state) {
        var groups = new HashMap<Site, List<AuxiliaryForces.OwnedBattery>>();
        state.auxiliaryForces().batteries().stream().filter(owned -> operational(owned.battery()))
                .forEach(owned -> {
                    String system = ConstructionMaterials.systemForBody(state, owned.battery().planetId());
                    if (system != null) groups.computeIfAbsent(new Site(owned.ownerEntityId(), owned.battery().planetId(), system),
                            ignored -> new ArrayList<>()).add(owned);
                });
        return groups.entrySet().stream().sorted(Comparator.comparing(entry -> entry.getKey().proxyId()))
                .map(entry -> fleet(entry.getKey(), entry.getValue())).toList();
    }

    static GameState restore(GameState state, List<Fleet> participants) {
        var forces = state.auxiliaryForces();
        for (var owned : state.auxiliaryForces().batteries()) {
            var battery = owned.battery();
            if (!operational(battery)) continue;
            String system = ConstructionMaterials.systemForBody(state, battery.planetId());
            if (system == null) continue;
            var site = new Site(owned.ownerEntityId(), battery.planetId(), system);
            Fleet proxy = participants.stream().filter(item -> item.id().equals(site.proxyId())).findFirst().orElse(null);
            ShipInstance ship = proxy == null ? null : proxy.ships().stream()
                    .filter(item -> item.id().equals(PREFIX + battery.id())).findFirst().orElse(null);
            if (ship == null) {
                forces = forces.withBattery(battery.withDamage(0, battery.moduleDamage()));
                continue;
            }
            double points = ship.moduleDamage().damageByMount().getOrDefault(0, 0.0);
            var damage = new ShipModuleDamage(points > 0 ? Map.of(0, points) : Map.of());
            var stores = new AuxiliaryWeaponStores(ship.storedCargoKg(), ship.powerState().batteryChargeKwh());
            forces = forces.withBattery(battery.withDamage(ship.currentHullHealth(), damage).withStores(stores));
        }
        return state.toBuilder().auxiliaryForces(forces).build();
    }

    private static boolean operational(AuxiliaryForces.OwnedBattery owned) {
        return operational(owned.battery());
    }

    private static boolean operational(PlanetaryDefenseBattery battery) {
        return battery.isOperational() && battery.hullHealth() > 0;
    }

    private static ShipDesign design(PlanetaryDefenseBattery battery, String owner) {
        var weapon = battery.weapon();
        double mass = battery.hardware().materialCostsKg().values().stream().mapToDouble(Double::doubleValue).sum()
                + weapon.dryMassKg();
        double discharge = Math.max(1, weapon.powerDrawKw() + weapon.operationalStats().getOrDefault("weaponSalvoKwh", 0.0) * 60);
        var captured = ShipPowerProfile.capture(List.of(weapon));
        var power = new ShipPowerProfile(0, 0, 0, battery.hardware().value("energyCapacityKwh"), 0, discharge,
                0, 0, 0, 0, 0, .65, captured.fuels(), Map.of());
        return new ShipDesign(PREFIX + battery.id(), "Surface battery", owner, ShipRole.COMBAT_SHIP, "steel",
                List.of(weapon.id()), "steel", battery.hardware().value("armorThicknessCm"), mass,
                battery.stores().ammunitionKg().values().stream().mapToDouble(Double::doubleValue).sum(), 0, 0,
                battery.hardware().value("hullHealth") / 100, 0, 0, false, false,
                ShipManufacturingProfile.baseline(), power, ShipSensorProfile.capture(List.of()),
                Map.of(weapon.id(), weapon));
    }

    private static Fleet fleet(Site site, List<AuxiliaryForces.OwnedBattery> batteries) {
        batteries.sort(Comparator.comparing(owned -> owned.battery().id()));
        var ships = batteries.stream().map(owned -> {
            var battery = owned.battery();
            var design = design(battery, owned.ownerEntityId());
            double energy = Math.min(battery.stores().energyKwh(), battery.hardware().value("energyCapacityKwh"));
            var power = new ShipPowerState(Map.of(), "rp1", "uranium", energy, false, 1, 1,
                    0, 0, 0, 0, 0);
            return new ShipInstance(PREFIX + battery.id(), design.id(), owned.ownerEntityId(), battery.hullHealth(),
                    0, 0, battery.stores().ammunitionKg()).withPowerState(power)
                    .withModuleDamage(battery.moduleDamage());
        }).toList();
        return new Fleet(site.proxyId(), "Surface defenses", site.owner(), site.system(), "", 0, 0, 0,
                false, "AGGRESSIVE", ships, FleetLocation.at(FleetLocation.Site.surface(site.body())))
                .withShieldPolicy(FleetShieldPolicy.Mode.CONSERVE_ENERGY);
    }

}
