package com.spaceconquest.engine.combat;

import com.spaceconquest.engine.DiplomaticRelation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.galaxy.CommandLinkCoverage;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.IndependentShip;
import com.spaceconquest.engine.ship.SensorModuleCatalog;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IndependentShipCommandLinkCombatTest {
    @Test
    void independentAutonomousShipKeepsFightingAfterCommandLinkIsLost() {
        var shipDesign = autonomousCombatDesign("terran");
        var solo = new IndependentShip(new ShipInstance("solo", shipDesign.id(), "terran",
                100_000, 500, 100, Map.of("cannon_round", 1000.0)), "sol", 0, 0,
                FleetLocation.at(FleetLocation.Site.deepSpace()), TacticalCombatProcessor.TARGET_SUBSYSTEM_ALL);
        var opponent = new Fleet("opponent", "Opponent", "vulkan", "sol", "", 0, 0, 0,
                false, "AGGRESSIVE", List.of(new ShipInstance("opponent-ship", "vulkan-design", "vulkan",
                100_000, 500, 100, Map.of("cannon_round", 1000.0))),
                FleetLocation.at(FleetLocation.Site.deepSpace()));
        var relay = relay();
        String soloProxy = IndependentShip.FLEET_PROXY_PREFIX + solo.id();
        var projectile = new InFlightCombatProjectile("solo-shot", soloProxy, opponent.id(), solo.id(),
                com.spaceconquest.engine.ship.CombatModuleCatalog.module(
                        com.spaceconquest.engine.ship.CombatModuleCatalog.GUN),
                1, 100_000, 1_000, 120, 120, false);
        var activeBattle = new FleetEngagementRecord(18, "sol", "DEEP_SPACE", "system_space",
                soloProxy, "terran", opponent.id(), "vulkan", "", List.of(), 1, null,
                List.of(), List.of(), List.of(projectile), List.of());
        var state = GameState.builder().turn(18).solarSystems(List.of(system()))
                .shipDesigns(List.of(shipDesign, combatDesign("vulkan")))
                .empires(List.of(empire("terran"), empire("vulkan"))).fleets(List.of(opponent))
                .independentShips(List.of(solo)).orbitalStations(List.of(relay))
                .diplomaticRelations(List.of(new DiplomaticRelation("terran", "vulkan", "TOTAL_WAR", 0)))
                .fleetEngagements(List.of(activeBattle))
                .build();
        var resolver = resolver();

        assertTrue(CommandLinkCoverage.shipCanReceiveOrders(state, solo.id()));
        var disconnected = state.toBuilder().orbitalStations(List.of()).build();
        assertFalse(CommandLinkCoverage.shipCanReceiveOrders(disconnected, solo.id()));
        var continuedCombat = resolver.resolveEncounters(disconnected);

        assertTrue(continuedCombat.independentShips().stream().anyMatch(ship -> ship.id().equals(solo.id())));
        assertTrue(continuedCombat.fleetEngagements().size() > disconnected.fleetEngagements().size());
        assertTrue(continuedCombat.fleetEngagements().stream().anyMatch(this::includesSoloShip));
    }

    private boolean includesSoloShip(FleetEngagementRecord record) {
        String proxyId = IndependentShip.FLEET_PROXY_PREFIX + "solo";
        return proxyId.equals(record.attackerFleetId()) || proxyId.equals(record.defenderFleetId());
    }

    private TacticalFleetEncounterResolver resolver() {
        return new TacticalFleetEncounterResolver(new TacticalCombatProcessor(new Random(42)), List::of, 1);
    }

    private ShipDesign autonomousCombatDesign(String owner) {
        var base = combatDesign(owner);
        var modules = new java.util.ArrayList<>(base.equippedModuleIds());
        modules.add("mod_uncrewed_control_module");
        return new ShipDesign(base.id(), base.name(), base.ownerEntityId(), base.role(), base.hullMaterialId(),
                modules, base.armorMaterialId(), base.armorThicknessCm(), base.totalDryMassKg(),
                base.maxCargoMassKg(), base.fuelCapacityKg(), base.powerBalanceKw(),
                base.calculatedStructuralIntegrity(), base.minLaunchThrustRequiredN(), base.totalThrustN(),
                base.isValidForLaunch(), base.isProprietaryCorporateDesign(), base.manufacturingProfile(),
                base.powerProfile(), base.sensorProfile(), base.combatModules(), base.hullFrame(), null,
                base.missionProfile());
    }

    private ShipDesign combatDesign(String owner) {
        return new ShipDesign(owner + "-design", "Combat ship", owner, ShipRole.COMBAT_SHIP, "steel",
                List.of("mod_ship_gun", "mod_ship_shield", SensorModuleCatalog.BASIC), "steel", 2,
                20_000, 1_000, 200, 1.5, 100_000, 500_000, true, false);
    }

    private Empire empire(String id) {
        return new Empire(id, id, "human", "Individualist", 0, 0, List.of("sol"),
                List.of(), Map.of(), List.of(), List.of());
    }

    private OrbitalStation relay() {
        var control = new StationModule("control", "Command core", StationModule.TYPE_CONTROL,
                1, 100, 1, 0, Map.of(), "bureaucrat", 1, true, 1, 0);
        return new OrbitalStation("relay", "Manned relay", "sol", "", "terran",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 5,
                List.of(control, SensorModuleCatalog.stationModule(SensorModuleCatalog.BASIC)), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true,
                List.of(new Population("human", Map.of(20, 10L))));
    }

    private SolarSystem system() {
        return new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.989e30,
                1_392_700, "yellow", List.of(), List.of());
    }
}
