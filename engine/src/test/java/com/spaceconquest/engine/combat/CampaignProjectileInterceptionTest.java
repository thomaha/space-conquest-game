package com.spaceconquest.engine.combat;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.DiplomaticRelation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SaveGame;
import com.spaceconquest.engine.ship.CombatModuleCatalog;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.SensorModuleCatalog;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipPointDefense;
import com.spaceconquest.engine.ship.ShipManufacturingProfile;
import com.spaceconquest.engine.ship.ShipPowerProfile;
import com.spaceconquest.engine.ship.ShipPowerState;
import com.spaceconquest.engine.ship.ShipRole;
import com.spaceconquest.engine.ship.ShipComponentCatalog;
import com.spaceconquest.engine.ship.ShipMissileWeapons;
import com.spaceconquest.engine.ship.ShipModule;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CampaignProjectileInterceptionTest {
    @Test
    void minuteEncounterInterceptionEndsThePersistedProjectileByItsStableId() throws Exception {
        ShipModule missile = CombatModuleCatalog.module(CombatModuleCatalog.MISSILE);
        ShipDesign attackerDesign = design("attacker-design", "attacker",
                List.of(CombatModuleCatalog.MISSILE, SensorModuleCatalog.BASIC));
        ShipDesign defenderDesign = design("defender-design", "defender",
                List.of(CombatModuleCatalog.LASER_POINT_DEFENSE, SensorModuleCatalog.BASIC));
        Fleet attacker = fleet("attacker", "attacker", ship("attacker-ship", attackerDesign,
                Map.of(ShipMissileWeapons.AMMUNITION, ShipMissileWeapons.MASS_KG)));
        Fleet defender = fleet("defender", "defender", ship("defender-ship", defenderDesign));
        assertTrue(SensorModuleCatalog.profile(defenderDesign, defender.ships().getFirst()).rangeKm() > 0);
        assertTrue(ShipPointDefense.capacity(defenderDesign, defender.ships().getFirst()) > 0);

        var processor = new TacticalCombatProcessor(new Random(42));
        List<ShipDesign> designs = List.of(attackerDesign, defenderDesign);
        var launched = processor.resolveSurfaceEngagement(attacker, defender, designs, List.of(), List.of(), List.of(),
                "ALL", null, (first, second) -> true, (first, second) -> 1_100_000, 1);
        InFlightCombatProjectile launchedProjectile = launched.activeProjectiles().getFirst();
        String projectileId = launchedProjectile.id();
        assertEquals(CombatProjectileEvent.Status.LAUNCHED, launched.projectileEvents().getFirst().status());

        var advanced = processor.resolveSurfaceEngagement(launched.survivingAttackerFleet(), launched.survivingDefenderFleet(),
                designs, List.of(), List.of(), List.of(), "ALL", null, (first, second) -> true,
                (first, second) -> 1_100_000, 1, launched.activeProjectiles());
        assertEquals(projectileId, advanced.activeProjectiles().getFirst().id());
        assertEquals(50, advanced.activeProjectiles().getFirst().secondsRemaining());
        var previousTick = record(7, advanced);
        GameState state = GameState.builder().turn(7).shipDesigns(List.of(attackerDesign, defenderDesign))
                .empires(List.of(empire("attacker"), empire("defender")))
                .fleets(List.of(advanced.survivingAttackerFleet(), advanced.survivingDefenderFleet()))
                .diplomaticRelations(List.of(new DiplomaticRelation("attacker", "defender", "TOTAL_WAR", 0)))
                .fleetEngagements(List.of(previousTick)).build();

        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var save = SaveGame.fromGameState(state, "now", 1, "now");
        state = mapper.readValue(mapper.writeValueAsString(save), SaveGame.class).toGameState(7, "RUNNING");
        var restoredProjectile = state.fleetEngagements().getFirst().activeProjectiles().getFirst();
        assertEquals(projectileId, restoredProjectile.id());
        assertEquals(50, restoredProjectile.secondsRemaining());

        GameState resolved = new TacticalFleetEncounterResolver(processor, List::of, 1)
                .resolveEncounters(state);

        FleetEngagementRecord latest = resolved.fleetEngagements().getLast();
        assertTrue(latest.projectileEvents().stream().anyMatch(event -> event.projectileId().equals(projectileId)
                && event.status() == CombatProjectileEvent.Status.INTERCEPTED),
                () -> "events=" + latest.projectileEvents() + "; rounds=" + latest.combatEvents());
        assertFalse(latest.activeProjectiles().stream().anyMatch(projectile -> projectile.id().equals(projectileId)));
        assertTrue(latest.combatEvents().stream().anyMatch(event -> event.contains(projectileId) && event.contains("intercepted")));
        assertEquals(1, resolved.fleets().stream().filter(fleet -> fleet.id().equals("defender")).count());
    }

    private ShipDesign design(String id, String owner, List<String> modules) {
        double hotel = 2 + modules.stream().map(ShipComponentCatalog::module)
                .filter(java.util.Objects::nonNull).mapToDouble(ShipModule::powerDrawKw).sum();
        var power = new ShipPowerProfile(0, 0, 1000, 1000, 0, 0, 0, 10, hotel, 0, 0, .65,
                Map.of("uranium", new ShipPowerProfile.Fuel("refined_uranium", null, 1, 6000)));
        return new ShipDesign(id, id, owner, ShipRole.COMBAT_SHIP, "steel", modules, "steel", 0,
                1000, 1000, 1000, 100, 10, 0, 1000, false, false,
                ShipManufacturingProfile.baseline(), power);
    }

    private ShipInstance ship(String id, ShipDesign design) { return ship(id, design, Map.of()); }

    private ShipInstance ship(String id, ShipDesign design, Map<String, Double> cargo) {
        return new ShipInstance(id, design.id(), design.ownerEntityId(), 1000, 0, 0, cargo)
                .withPowerState(new ShipPowerState(Map.of("refined_uranium", 10.0), "rp1", "uranium",
                        0, false, 1, 1, 0, 0, 0, 0, 0));
    }

    private Fleet fleet(String id, String owner, ShipInstance ship) {
        return new Fleet(id, id, owner, "sol", "", 0, 0, 0, false, "PASSIVE", List.of(ship));
    }

    private Empire empire(String id) {
        return new Empire(id, id, "human", "Individualist", 0, 0, List.of(), List.of(), Map.of(), List.of(), List.of());
    }

    private FleetEngagementRecord record(long turn, TacticalCombatProcessor.CombatEngagementResult result) {
        return new FleetEngagementRecord(turn, "sol", "DEEP_SPACE", "system_space", "attacker", "attacker",
                "defender", "defender", "", List.of(), result.roundReports().size(), null,
                FleetEngagementRecord.targeting(result), FleetEngagementRecord.combatEvents(result),
                result.activeProjectiles(), result.projectileEvents());
    }
}
