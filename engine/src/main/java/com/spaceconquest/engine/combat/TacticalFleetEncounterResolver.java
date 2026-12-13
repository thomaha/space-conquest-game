package com.spaceconquest.engine.combat;

import com.spaceconquest.engine.DiplomaticRelation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.governance.DiplomacyProcessor;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipInstance;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import com.spaceconquest.engine.Race;

/**
 * Strategic encounter adapter using the current tactical processor provisionally.
 * Replace this implementation when tactical combat is overhauled.
 */
public final class TacticalFleetEncounterResolver implements FleetEncounterResolver {
    private static final int MAX_SAVED_ENGAGEMENTS = 1_000;
    private static final String INDEPENDENT_SHIP_PREFIX = com.spaceconquest.engine.ship.IndependentShip.FLEET_PROXY_PREFIX;
    private final TacticalCombatProcessor combatProcessor;
    private final Supplier<List<Race>> races;
    private final int maximumRounds;
    private final DiplomacyProcessor diplomacyProcessor = new DiplomacyProcessor();
    private Set<String> activeStationIds = Set.of();

    public TacticalFleetEncounterResolver(TacticalCombatProcessor combatProcessor) {
        this(combatProcessor, List::of, 10);
    }

    public TacticalFleetEncounterResolver(TacticalCombatProcessor combatProcessor, Supplier<List<Race>> races) {
        this(combatProcessor, races, 10);
    }

    public TacticalFleetEncounterResolver(TacticalCombatProcessor combatProcessor, Supplier<List<Race>> races, int maximumRounds) {
        this.combatProcessor = combatProcessor;
        this.races = races;
        this.maximumRounds = Math.clamp(maximumRounds, 1, 10);
    }

    @Override
    public GameState resolveEncounters(GameState state) {
        if (state == null) { activeStationIds = Set.of(); return null; }
        List<Fleet> fleets = new ArrayList<>(state.fleets().stream().map(fleet -> fleet.guardOrder() != null
                && !fleet.guardOrder().validTarget(state, fleet) ? fleet.withGuardOrder(null) : fleet).toList());
        state.independentShips().stream().map(this::combatFleet).forEach(fleets::add);
        fleets.addAll(StationCombatParticipant.fleets(state));
        fleets.addAll(GroundDefenseCombatParticipant.fleets(state));
        List<com.spaceconquest.engine.ship.ShipDesign> combatDesigns = new ArrayList<>(state.shipDesigns());
        combatDesigns.addAll(StationCombatParticipant.designs(state));
        combatDesigns.addAll(GroundDefenseCombatParticipant.designs(state));
        Set<String> stationIds = state.orbitalStations().stream().map(com.spaceconquest.engine.macrostructure.OrbitalStation::id)
                .collect(java.util.stream.Collectors.toSet());
        List<com.spaceconquest.engine.industry.PowerGridState> combatGrids = state.powerGrids().stream()
                .map(grid -> stationIds.contains(grid.entityId()) ? grid.withLastCombatBatteryDrawKwh(0) : grid).toList();
        GameState[] context = {state.toBuilder().shipDesigns(combatDesigns).powerGrids(combatGrids).build()};
        fleets.replaceAll(fleet -> fleet.interceptOrder() != null
                && fleet.interceptOrder().protection() == null
                && !com.spaceconquest.engine.ship.FleetInterceptProcessor.contact(state, fleet,
                com.spaceconquest.engine.ship.FleetOrganization.find(state, fleet.interceptOrder().targetFleetId()))
                ? fleet.withInterceptOrder(null) : fleet);
        List<FleetEngagementRecord> history = new ArrayList<>(state.fleetEngagements());
        Set<String> engagedFleetIds = new HashSet<>();
        Set<String> engagedStationIds = new HashSet<>();
        List<Fleet> ordered = fleets.stream().filter(this::canEngage)
                .sorted(Comparator.comparingInt((Fleet fleet) -> fleet.interceptOrder() != null ? 0 : fleet.guardOrder() != null ? 1 : 2)
                        .thenComparing(Fleet::id)).toList();

        for (int i = 0; i < ordered.size(); i++) {
            Fleet attacker = findFleet(fleets, ordered.get(i).id());
            boolean mapDefenseAttacker = mapDefenseParticipant(attacker);
            if (!canEngage(attacker) || !mapDefenseAttacker && engagedFleetIds.contains(attacker.id())) continue;
            int firstTargetIndex = attacker.interceptOrder() != null || mapDefenseAttacker ? 0 : i + 1;
            for (int j = firstTargetIndex; j < ordered.size(); j++) {
                attacker = findFleet(fleets, ordered.get(i).id());
                Fleet defender = findFleet(fleets, ordered.get(j).id());
                if (!canEngage(attacker) || !canEngage(defender) || attacker.id().equals(defender.id())
                        || !mapDefenseAttacker && engagedFleetIds.contains(defender.id())
                        || attacker.interceptOrder() != null && !attacker.interceptOrder().targetFleetId().equals(defender.id())
                        || !atWar(attacker.ownerEntityId(), defender.ownerEntityId(), state.diplomaticRelations())
                        || !(hasActiveProjectile(history, attacker, defender)
                                || contact(context[0], fleets, attacker, defender) && reaches(context[0], attacker, defender))
                        && !(hasActiveProjectile(history, defender, attacker)
                                || contact(context[0], fleets, defender, attacker) && reaches(context[0], defender, attacker))) {
                    continue;
                }
                attacker = prepareStationProxy(context, fleets, attacker);
                defender = prepareStationProxy(context, fleets, defender);
                if (attacker == null || defender == null) continue;
                Fleet attackerBeforeCombat = attacker;
                var pending = activeProjectiles(history, attacker, defender);
                TacticalCombatProcessor.CombatEngagementResult result = combatProcessor.forState(context[0]).resolveSurfaceEngagement(
                        attacker, defender, context[0].shipDesigns(), context[0].auxiliaryForces().wingsFor(attacker),
                        context[0].auxiliaryForces().wingsFor(defender), List.of(), attacker.combatTargetSubsystem(),
                        (first, second, batteries) -> withdraw(context, fleets, first, second),
                        (first, second) -> contact(context[0], fleets, first, second),
                        (first, second) -> com.spaceconquest.engine.ship.ShipWeaponRange.separation(context[0], first, second),
                        maximumRounds, pending);
                replaceFleet(fleets, result.survivingAttackerFleet());
                replaceFleet(fleets, result.survivingDefenderFleet());
                context[0] = context[0].toBuilder().auxiliaryForces(context[0].auxiliaryForces().afterCombat(result, fleets)).build();
                if (StationCombatParticipant.isProxy(attackerBeforeCombat.id()))
                    engagedStationIds.add(StationCombatParticipant.stationId(attackerBeforeCombat.id()));
                if (StationCombatParticipant.isProxy(defender.id()))
                    engagedStationIds.add(StationCombatParticipant.stationId(defender.id()));
                if (!mapDefenseParticipant(attackerBeforeCombat)) engagedFleetIds.add(attackerBeforeCombat.id());
                if (!mapDefenseParticipant(defender)) engagedFleetIds.add(defender.id());
                history.add(toRecord(context[0], attackerBeforeCombat, defender, result));
                context[0] = StationCombatParticipant.restore(context[0], fleets);
                if (!mapDefenseAttacker) break;
            }
        }
        fleets.removeIf(fleet -> fleet.ships().isEmpty());
        List<com.spaceconquest.engine.ship.IndependentShip> survivingIndependentShips = updateIndependentShips(state, fleets);
        fleets.removeIf(fleet -> isIndependentShip(fleet.id()));
        GameState stationState = StationCombatParticipant.restore(context[0], fleets);
        GameState mapDefenseState = GroundDefenseCombatParticipant.restore(stationState, fleets);
        GameState combatStateSnapshot = mapDefenseState;
        List<FleetEngagementRecord> combatHistorySnapshot = history;
        Set<String> ongoingStationIds = engagedStationIds.stream()
                .filter(id -> stationThreatRemains(combatStateSnapshot, fleets, id, combatHistorySnapshot))
                .collect(java.util.stream.Collectors.toSet());
        mapDefenseState = shutDownExhaustedStations(mapDefenseState, ongoingStationIds);
        for (var station : mapDefenseState.orbitalStations()) {
            boolean recovering = mapDefenseState.powerGrids().stream().anyMatch(grid ->
                    grid.entityId().equals(station.id())
                            && (grid.isDeficitBrownoutActive() || grid.combatIndustrySuspended()));
            if (recovering && !ongoingStationIds.contains(station.id()))
                mapDefenseState = StationCombatParticipant.resumeAfterCombat(mapDefenseState, station.id());
        }
        fleets.removeIf(fleet -> StationCombatParticipant.isProxy(fleet.id())
                || GroundDefenseCombatParticipant.isProxy(fleet.id()));
        GameState afterCombat = mapDefenseState.withFleets(fleets);
        fleets.replaceAll(fleet -> fleet.guardOrder() != null && !fleet.guardOrder().validTarget(afterCombat, fleet)
                ? fleet.withGuardOrder(null) : fleet);
        if (history.size() > MAX_SAVED_ENGAGEMENTS) {
            history = new ArrayList<>(history.subList(history.size() - MAX_SAVED_ENGAGEMENTS, history.size()));
        }
        GameState debrisState = mapDefenseState.toBuilder().shipDesigns(state.shipDesigns()).fleets(fleets)
                .independentShips(survivingIndependentShips).fleetEngagements(history).build();
        activeStationIds = Set.copyOf(ongoingStationIds);
        return com.spaceconquest.engine.ship.FleetInterceptProcessor.finishContacts(
                debrisState.toBuilder().fleets(fleets).independentShips(survivingIndependentShips)
                        .fleetEngagements(history).build());
    }

    private GameState shutDownExhaustedStations(GameState state, Set<String> stationIds) {
        for (String stationId : stationIds) {
            var station = state.orbitalStations().stream()
                    .filter(item -> item.id().equals(stationId)).findFirst().orElse(null);
            var grid = state.powerGrids().stream()
                    .filter(item -> item.entityId().equals(stationId)).findFirst().orElse(null);
            if (station != null && station.currentPowerGenerationKw() <= 1e-9
                    && (grid == null || grid.currentStoredKwh() <= 1e-9))
                state = StationCombatParticipant.prepareForCombat(state, stationId);
        }
        return state;
    }

    public boolean stationCombatActive(String stationId) {
        return activeStationIds.contains(stationId);
    }

    private boolean stationThreatRemains(GameState state, List<Fleet> fleets, String stationId,
                                         List<FleetEngagementRecord> history) {
        Fleet station = findFleet(fleets, StationCombatParticipant.PREFIX + stationId);
        if (!canEngage(station)) return false;
        for (Fleet other : fleets) {
            if (!canEngage(other) || other.id().equals(station.id())
                    || StationCombatParticipant.isProxy(other.id())
                    || GroundDefenseCombatParticipant.isProxy(other.id())
                    || !atWar(station.ownerEntityId(), other.ownerEntityId(), state.diplomaticRelations())) continue;
            if (hasActiveProjectile(history, station, other) || contact(state, fleets, station, other)
                    && reaches(state, station, other)
                    || hasActiveProjectile(history, other, station) || contact(state, fleets, other, station)
                    && reaches(state, other, station)) return true;
        }
        return false;
    }

    private List<com.spaceconquest.engine.ship.IndependentShip> updateIndependentShips(GameState state, List<Fleet> combatants) {
        List<com.spaceconquest.engine.ship.IndependentShip> updated = new ArrayList<>();
        for (var independent : state.independentShips()) {
            Fleet survivor = findFleet(combatants, INDEPENDENT_SHIP_PREFIX + independent.id());
            if (survivor == null || survivor.ships().isEmpty()) continue;
            updated.add(independent.withFleetProxyState(survivor));
        }
        return List.copyOf(updated);
    }

    private Fleet combatFleet(com.spaceconquest.engine.ship.IndependentShip ship) {
        return ship.asFleetProxy();
    }

    private boolean isIndependentShip(String fleetId) {
        return fleetId != null && fleetId.startsWith(INDEPENDENT_SHIP_PREFIX);
    }

    private TacticalCombatProcessor.Withdrawal withdraw(GameState[] context, List<Fleet> fleets, Fleet first, Fleet second) {
        replaceFleet(fleets, first);
        replaceFleet(fleets, second);
        var current = context[0].withFleets(List.copyOf(fleets));
        var escaped = com.spaceconquest.engine.ship.FleetProtectionProcessor.withdrawFromCombat(current, first, races.get());
        if (escaped == current)
            escaped = com.spaceconquest.engine.ship.FleetProtectionProcessor.withdrawFromCombat(current, second, races.get());
        if (escaped == current) return new TacticalCombatProcessor.Withdrawal(first, second, false);
        fleets.clear();
        fleets.addAll(escaped.fleets());
        context[0] = escaped;
        return new TacticalCombatProcessor.Withdrawal(findFleet(fleets, first.id()), findFleet(fleets, second.id()), true);
    }

    private boolean contact(GameState state, List<Fleet> fleets, Fleet observer, Fleet target) {
        var current = state.withFleets(fleets.stream().map(fleet -> fleet.id().equals(observer.id()) ? observer
                : fleet.id().equals(target.id()) ? target : fleet).toList());
        return com.spaceconquest.engine.galaxy.SensorCoverage.detects(current, observer.ownerEntityId(), target);
    }

    private boolean reaches(GameState state, Fleet fleet, Fleet target) {
        return com.spaceconquest.engine.ship.ShipWeaponRange.reaches(state, fleet, target)
                || state.auxiliaryForces().reaches(fleet, com.spaceconquest.engine.ship.ShipWeaponRange.separation(state, fleet, target));
    }

    private boolean canEngage(Fleet fleet) {
        return fleet != null && !fleet.ships().isEmpty() && !fleet.isInWarp()
                && !fleet.hasInterstellarOrder();
    }

    private boolean mapDefenseParticipant(Fleet fleet) {
        return fleet != null && (StationCombatParticipant.isProxy(fleet.id())
                || GroundDefenseCombatParticipant.isProxy(fleet.id()));
    }

    private boolean atWar(String firstEmpireId, String secondEmpireId, List<DiplomaticRelation> relations) {
        if (firstEmpireId == null || secondEmpireId == null || firstEmpireId.equals(secondEmpireId)) return false;
        return DiplomacyProcessor.TOTAL_WAR.equalsIgnoreCase(
                diplomacyProcessor.getDiplomaticTier(firstEmpireId, secondEmpireId, relations));
    }

    private Fleet findFleet(List<Fleet> fleets, String id) {
        return fleets.stream().filter(fleet -> fleet.id().equals(id)).findFirst().orElse(null);
    }

    private Fleet prepareStationProxy(GameState[] context, List<Fleet> fleets, Fleet participant) {
        if (participant == null || !StationCombatParticipant.isProxy(participant.id())) return participant;
        String stationId = StationCombatParticipant.stationId(participant.id());
        var prepared = StationCombatParticipant.prepareParticipant(context[0], stationId);
        context[0] = prepared.state();
        fleets.removeIf(fleet -> fleet.id().equals(participant.id()));
        if (prepared.fleet() == null) {
            context[0] = replaceStationCombatDesign(context[0], stationId, null);
            return null;
        }
        fleets.add(prepared.fleet());
        context[0] = replaceStationCombatDesign(context[0], stationId, prepared.design());
        return prepared.fleet();
    }

    private GameState replaceStationCombatDesign(GameState state, String stationId,
                                                   com.spaceconquest.engine.ship.ShipDesign replacement) {
        String designId = StationCombatParticipant.PREFIX + stationId;
        var designs = new ArrayList<>(state.shipDesigns().stream()
                .filter(design -> !design.id().equals(designId)).toList());
        if (replacement != null) designs.add(replacement);
        return state.toBuilder().shipDesigns(designs).build();
    }

    private void replaceFleet(List<Fleet> fleets, Fleet updated) {
        if (updated == null) return;
        for (int i = 0; i < fleets.size(); i++) {
            if (fleets.get(i).id().equals(updated.id())) {
                fleets.set(i, updated);
                return;
            }
        }
    }

    private FleetEngagementRecord toRecord(GameState state, Fleet attacker, Fleet defender,
            TacticalCombatProcessor.CombatEngagementResult result) {
        Set<String> survivorIds = new HashSet<>();
        if (result.survivingAttackerFleet() != null) {
            result.survivingAttackerFleet().ships().stream().map(ShipInstance::id).forEach(survivorIds::add);
        }
        if (result.survivingDefenderFleet() != null) {
            result.survivingDefenderFleet().ships().stream().map(ShipInstance::id).forEach(survivorIds::add);
        }
        List<String> destroyedShips = new ArrayList<>();
        attacker.ships().stream().map(ShipInstance::id).filter(id -> !survivorIds.contains(id))
                .map(this::recordCombatantShipId).forEach(destroyedShips::add);
        defender.ships().stream().map(ShipInstance::id).filter(id -> !survivorIds.contains(id))
                .map(this::recordCombatantShipId).forEach(destroyedShips::add);
        boolean surfaceDefense = GroundDefenseCombatParticipant.isProxy(attacker.id())
                || GroundDefenseCombatParticipant.isProxy(defender.id());
        FleetLocation.Site site = attacker.location().current();
        boolean ranged = attacker.location().inTransit() || defender.location().inTransit() || !site.equals(defender.location().current());
        boolean rendezvous = com.spaceconquest.engine.ship.MovingFleetRendezvous.matches(state, attacker, defender)
                || com.spaceconquest.engine.ship.MovingFleetRendezvous.matches(state, defender, attacker);
        String siteKind = surfaceDefense ? "SURFACE_BATTERY"
                : ranged ? rendezvous ? "RENDEZVOUS" : "WEAPON_RANGE" : site.kind().name();
        String siteEntityId = surfaceDefense ? GroundDefenseCombatParticipant.bodyId(
                GroundDefenseCombatParticipant.isProxy(attacker.id()) ? attacker.id() : defender.id())
                : ranged ? defender.id() : site.entityId();
        return new FleetEngagementRecord(state.turn(), attacker.currentSystemId(), siteKind, siteEntityId,
                recordParticipantId(attacker), attacker.ownerEntityId(), recordParticipantId(defender), defender.ownerEntityId(),
                result.winnerOwnerEntityId(), destroyedShips, result.roundReports().size(), null,
                FleetEngagementRecord.targeting(result), FleetEngagementRecord.combatEvents(result),
                result.activeProjectiles(), FleetEngagementRecord.projectileEvents(result),
                debrisFields(state, attacker, defender, survivorIds, siteKind, siteEntityId, result));
    }

    private List<SpaceDebrisField> debrisFields(GameState state, Fleet attacker, Fleet defender,
            Set<String> survivors, String siteKind, String siteEntityId,
            TacticalCombatProcessor.CombatEngagementResult result) {
        var fields = new ArrayList<SpaceDebrisField>();
        appendWrecks(fields, state, attacker, survivors, siteKind, siteEntityId, result);
        appendWrecks(fields, state, defender, survivors, siteKind, siteEntityId, result);
        return List.copyOf(fields);
    }

    private void appendWrecks(List<SpaceDebrisField> fields, GameState state, Fleet fleet,
            Set<String> survivors, String siteKind, String siteEntityId,
            TacticalCombatProcessor.CombatEngagementResult result) {
        var origin = debrisOrigin(state, fleet);
        for (ShipInstance ship : fleet.ships()) {
            if (survivors.contains(ship.id())) continue;
            if (StationCombatParticipant.isProxy(fleet.id())) {
                String stationId = StationCombatParticipant.stationId(fleet.id());
                var station = state.orbitalStations().stream().filter(item -> item.id().equals(stationId)).findFirst().orElse(null);
                var design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId())).findFirst().orElse(null);
                var field = SpaceDebrisField.fromDestroyedStation(station, fleet.currentSystemId(), siteKind,
                        siteEntityId, destructionSeverity(ship, design, result), origin);
                if (field != null) fields.add(field);
                continue;
            }
            var design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId())).findFirst().orElse(null);
            String wreckKind = fleet.location().current().kind().name();
            String wreckSite = fleet.location().current().entityId();
            var receipt = state.shipyardLedger().materialReceipts().get(ship.id());
            var field = SpaceDebrisField.fromDestroyedShip(ship, design, fleet.currentSystemId(), wreckKind,
                    wreckSite, destructionSeverity(ship, design, result), origin,
                    receipt == null ? Map.of() : receipt.allMaterialsKg(), receipt);
            if (field != null) fields.add(field);
        }
    }

    private com.spaceconquest.engine.ship.LocalSiteGeometry.Point debrisOrigin(GameState state, Fleet fleet) {
        var origin = com.spaceconquest.engine.galaxy.SensorPosition.at(state, fleet.currentSystemId(), fleet.location());
        var location = fleet.location();
        if (origin != null || !location.inTransit() || location.localFlight() != null || location.orbitalFlight() != null)
            return origin;
        var leg = com.spaceconquest.engine.ship.LocalSiteGeometry.resolve(state, fleet.currentSystemId(),
                location.current(), location.destination());
        if (leg == null) return null;
        var from = leg.origin();
        var to = leg.destination();
        double progress = location.progress();
        return new com.spaceconquest.engine.ship.LocalSiteGeometry.Point(
                from.xMeters() + (to.xMeters() - from.xMeters()) * progress,
                from.yMeters() + (to.yMeters() - from.yMeters()) * progress,
                from.zMeters() + (to.zMeters() - from.zMeters()) * progress);
    }

    private double destructionSeverity(ShipInstance ship, com.spaceconquest.engine.ship.ShipDesign design,
            TacticalCombatProcessor.CombatEngagementResult result) {
        if (design == null || ship == null) return 0;
        int moduleCount = Math.max(1, design.equippedModuleIds().size());
        long damagedModules = ship.moduleDamage().damageByMount().keySet().stream()
                .filter(mount -> mount >= 0 && mount < moduleCount).count();
        double priorDamage = (double) damagedModules / moduleCount;
        double battleDamage = result.roundReports().stream().flatMap(round -> round.detailedActions().stream())
                .filter(action -> "WEAPON_HIT".equals(action.phase()) && ship.id().equals(action.targetEntityId()))
                .mapToDouble(TacticalCombatProcessor.CombatActionReport::damageAmount).sum();
        double integrityAtStart = Math.max(1.0, ship.currentHullHealth() + battleDamage);
        return Math.clamp(Math.max(priorDamage, battleDamage / integrityAtStart), 0.0, 1.0);
    }

    private boolean hasActiveProjectile(List<FleetEngagementRecord> history, Fleet source, Fleet target) {
        return !activeProjectiles(history, source, target).isEmpty();
    }

    private List<InFlightCombatProjectile> activeProjectiles(List<FleetEngagementRecord> history, Fleet source, Fleet target) {
        String first = source.id(), second = target.id();
        String firstRecordId = recordParticipantId(source), secondRecordId = recordParticipantId(target);
        for (int i = history.size() - 1; i >= 0; i--) {
            var record = history.get(i);
            boolean pair = record.attackerFleetId().equals(firstRecordId) && record.defenderFleetId().equals(secondRecordId)
                    || record.attackerFleetId().equals(secondRecordId) && record.defenderFleetId().equals(firstRecordId);
            if (pair) return record.activeProjectiles().stream().filter(projectile ->
                    projectile.sourceFleetId().equals(first) && projectile.targetFleetId().equals(second)
                    || projectile.sourceFleetId().equals(second) && projectile.targetFleetId().equals(first)).toList();
        }
        return List.of();
    }

    private String recordParticipantId(Fleet fleet) {
        return StationCombatParticipant.isProxy(fleet.id()) ? StationCombatParticipant.stationId(fleet.id())
                : GroundDefenseCombatParticipant.isProxy(fleet.id()) ? GroundDefenseCombatParticipant.participantId(fleet.id())
                : isIndependentShip(fleet.id()) ? fleet.ships().stream().findFirst().map(ShipInstance::id)
                .orElse(fleet.id().substring(INDEPENDENT_SHIP_PREFIX.length())) : fleet.id();
    }

    private String recordCombatantShipId(String shipId) {
        if (StationCombatParticipant.isProxy(shipId)) return StationCombatParticipant.stationId(shipId);
        return GroundDefenseCombatParticipant.isProxy(shipId) ? GroundDefenseCombatParticipant.batteryId(shipId) : shipId;
    }
}
