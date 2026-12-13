package com.spaceconquest.engine.habitation;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.PopulationProcessor;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.RespirationPolicy;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.DiplomaticRelation;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.HouseholdEmployment;
import com.spaceconquest.engine.economy.HouseholdProvisionPolicy;
import com.spaceconquest.engine.governance.DiplomacyProcessor;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipComponentCatalog;
import com.spaceconquest.engine.ship.ShipCapabilities;
import com.spaceconquest.engine.ship.ShipRole;
import com.spaceconquest.engine.ship.ShipCargoAvailability;
import com.spaceconquest.engine.ship.ShipPayloadCapacity;
import com.spaceconquest.engine.ship.StationDockingCapacity;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Moves only explicitly booked people from a source population through a ship to another body. */
public final class PassengerTransitProcessor {
    private record CabinDayResult(Map<String, Double> cargoKg,
                                  com.spaceconquest.engine.ship.ShipSupplyState supplyState,
                                  boolean atmosphereDeficit) {}

    private PassengerTransitProcessor() {}

    public static boolean canBoard(GameState state, String shipId, String raceId,
                                   int count, String destinationBodyId) {
        return canBoard(state, shipId, raceId, count, destinationBodyId, null);
    }

    public static boolean canAssignCrew(GameState state, String fleetId, String shipId,
                                        String raceId, int count) {
        if (state == null || fleetId == null || shipId == null || raceId == null || count <= 0
                || state.passengerManifests().stream().anyMatch(manifest -> shipId.equals(manifest.shipId()))) return false;
        Fleet fleet = state.fleets().stream().filter(item -> fleetId.equals(item.id())).findFirst().orElse(null);
        if (fleet == null || fleet.location().inTransit() || fleet.hasInterstellarOrder()
                || !isHabitablePopulationSite(state, fleet.location().current())) return false;
        ShipInstance ship = fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
        ShipDesign design = ship == null ? null : state.shipDesigns().stream()
                .filter(item -> ship.designId().equals(item.id())).findFirst().orElse(null);
        double crewMassKg = design == null ? 0 : crewMassKgPerResident(design) * count;
        if (ship == null || !hasStationBerthIfDocked(state, fleet, shipId) || design == null || ship.passengerCount() > 0
                || !Double.isFinite(crewMassKg)
                || crewMassKgPerResident(design) <= 0 || ShipPayloadCapacity.remainingKg(design, ship) + 1e-9 < crewMassKg
                || count > crewStationCapacity(design) || !hasHabitationCapacity(state, ship, raceId, count)
                || !hasAtmosphereFillCargo(state, ship, design, raceId, count)) return false;
        Population available = population(state, fleet.location().current().entityId(), raceId);
        return adultResidents(available) >= count;
    }

    public static GameState assignCrew(GameState state, String fleetId, String shipId,
                                       String raceId, int count) {
        if (!canAssignCrew(state, fleetId, shipId, raceId, count)) return state;
        Fleet fleet = state.fleets().stream().filter(item -> fleetId.equals(item.id())).findFirst().orElseThrow();
        String source = fleet.location().current().entityId();
        Population sourcePopulation = population(state, source, raceId);
        Map<Integer, Long> booked = selectAges(sourcePopulation, count);
        Map<Integer, Long> disabled = selectDisabledAges(sourcePopulation, booked);
        var manifests = new ArrayList<>(state.passengerManifests());
        manifests.add(new PassengerManifest(shipId, source, source, raceId, booked, false, true, disabled));
        var fleets = state.fleets().stream().map(item -> !item.id().equals(fleet.id()) ? item
                : item.withShips(item.ships().stream().map(ship -> !ship.id().equals(shipId) ? ship
                : boardShip(state, ship, raceId, count, ShipInstance.MODE_CONSCIOUS, false))
                .toList())).toList();
        return changePopulation(state, source, raceId, booked, disabled, -1).toBuilder()
                .fleets(fleets).passengerManifests(manifests).build();
    }

    public static boolean canDisembarkCrew(GameState state, String fleetId, String shipId) {
        if (state == null || fleetId == null || shipId == null) return false;
        Fleet fleet = state.fleets().stream().filter(item -> fleetId.equals(item.id())).findFirst().orElse(null);
        PassengerManifest crew = state.passengerManifests().stream().filter(item -> shipId.equals(item.shipId())
                && item.permanentCrew()).findFirst().orElse(null);
        ShipInstance ship = fleet == null ? null : fleet.ships().stream()
                .filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
        return fleet != null && crew != null && !fleet.location().inTransit() && !fleet.hasInterstellarOrder()
                && ship != null && fleet.ownerEntityId().equals(ship.ownerEntityId())
                && ship.passengerCount() == crew.headcount() && ship.passengerRaceId().equals(crew.raceId())
                && hasStationBerthIfDocked(state, fleet, shipId)
                && isHabitablePopulationSite(state, fleet.location().current());
    }

    public static GameState disembarkCrew(GameState state, String fleetId, String shipId) {
        if (!canDisembarkCrew(state, fleetId, shipId)) return state;
        Fleet fleet = state.fleets().stream().filter(item -> fleetId.equals(item.id())).findFirst().orElseThrow();
        PassengerManifest crew = state.passengerManifests().stream().filter(item -> shipId.equals(item.shipId())
                && item.permanentCrew()).findFirst().orElseThrow();
        String destination = fleet.location().current().entityId();
        var fleets = state.fleets().stream().map(item -> !item.id().equals(fleet.id()) ? item
                : item.withShips(item.ships().stream().map(ship -> !ship.id().equals(shipId) ? ship
                : new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), ship.currentHullHealth(),
                ship.currentShieldHealth(), ship.currentFuelKg(), ship.storedCargoKg(), 0, "",
                ShipInstance.MODE_CONSCIOUS, ship.powerState(), ship.supplyState(), ship.moduleDamage())
                .withOreInventory(ship.oreInventory().adjusted(ship.storedCargoKg(), ship.storedCargoKg())))
                .toList())).toList();
        var manifests = state.passengerManifests().stream().filter(item -> !shipId.equals(item.shipId())).toList();
        return changePopulation(state, destination, crew.raceId(), crew.ageGroups(),
                crew.disabledAgeGroups(), 1).toBuilder()
                .fleets(fleets).passengerManifests(manifests).build();
    }

    private static int crewStationCapacity(ShipDesign design) {
        return design.equippedModuleIds().stream().map(ShipComponentCatalog::module)
                .filter(java.util.Objects::nonNull)
                .filter(module -> module.operationalStats().getOrDefault("crewInterface", 0.0) > 0)
                .mapToInt(module -> (int) Math.floor(module.operationalStats()
                        .getOrDefault("crewControlStations", 1.0))).sum();
    }

    private static double crewMassKgPerResident(ShipDesign design) {
        return design.equippedModuleIds().stream().map(ShipComponentCatalog::module)
                .filter(java.util.Objects::nonNull)
                .filter(module -> module.operationalStats().getOrDefault("crewInterface", 0.0) > 0)
                .mapToDouble(module -> module.operationalStats().getOrDefault("crewMassKgPerResident", 0.0))
                .max().orElse(0);
    }

    public static boolean canBoard(GameState state, String shipId, String raceId,
                                   int count, String destinationBodyId, String requestedTransitMode) {
        if (state == null || shipId == null || raceId == null || count <= 0
                || destinationBodyId == null || !bodyExists(state, destinationBodyId)
                || !hasDestinationCapacity(state, destinationBodyId, count)
                || state.passengerManifests().stream().anyMatch(item -> shipId.equals(item.shipId())))
            return false;
        for (Fleet fleet : state.fleets()) {
            ShipInstance ship = fleet.ships().stream().filter(item -> shipId.equals(item.id()))
                    .findFirst().orElse(null);
            String mode = requestedTransitMode == null || requestedTransitMode.isBlank()
                    ? ship == null ? ShipInstance.MODE_CONSCIOUS : ship.transitMode()
                    : requestedTransitMode;
            if (ship == null || fleet.location().inTransit() || fleet.hasInterstellarOrder()
                    || !isHabitablePopulationSite(state, fleet.location().current())
                    || ship.passengerCount() != 0 || !hasStationBerthIfDocked(state, fleet, shipId)) continue;
            if (!ShipInstance.MODE_CRYOGENIC_STASIS.equalsIgnoreCase(mode)
                    && (!hasHabitationCapacity(state, ship, raceId, count)
                    || !hasAtmosphereFillCargo(state, ship, state.shipDesigns().stream()
                    .filter(item -> ship.designId().equals(item.id())).findFirst().orElse(null), raceId, count))) return false;
            String source = fleet.location().current().entityId();
            Population population = population(state, source, raceId);
            return !source.equals(destinationBodyId) && population != null
                    && population.totalCount() >= count;
        }
        return false;
    }

    private static boolean hasHabitationCapacity(GameState state, ShipInstance ship, String raceId, int count) {
        ShipDesign design = state.shipDesigns().stream()
                .filter(item -> ship.designId().equals(item.id())).findFirst().orElse(null);
        if (design == null) return false;
        Race race = race(raceId);
        if (race == null) return false;
        String atmosphereProfile = com.spaceconquest.engine.RespirationPolicy.load().profileIdForRace(race);
        long accommodation = design.habitationCapacityByAtmosphereProfile().getOrDefault(atmosphereProfile, 0L);
        long lifeSupport = design.lifeSupportCapacityByAtmosphereProfile().getOrDefault(atmosphereProfile, 0L);
        return Math.min(accommodation, lifeSupport) >= count;
    }

    private static Race race(String raceId) {
        try {
            return DataModelLoader.loadRaces().stream().filter(item -> raceId.equals(item.id()))
                    .findFirst().orElse(null);
        } catch (java.io.IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }

    private static boolean hasAtmosphereFillCargo(GameState state, ShipInstance ship, ShipDesign design,
                                                   String raceId, int count) {
        Race race = race(raceId);
        if (ship == null || design == null || race == null) return false;
        Map<String, Double> target = com.spaceconquest.engine.ship.CabinAtmospherePolicy
                .targetGasKg(design, race, count);
        return target.entrySet().stream().allMatch(entry -> ShipCargoAvailability
                .ownerCargoKg(state, ship, entry.getKey())
                + ship.supplyState().cabinAtmosphere().gasKg().getOrDefault(entry.getKey(), 0.0)
                >= entry.getValue() - 1e-8);
    }

    private static ShipInstance boardShip(GameState state, ShipInstance ship, String raceId,
                                          int count, String mode, boolean resetPowerOutage) {
        ShipDesign design = electricalDesign(state, ship);
        Race race = race(raceId);
        Map<String, Double> cargo = ship.storedCargoKg();
        var supplies = ship.supplyState();
        if (!ShipInstance.MODE_CRYOGENIC_STASIS.equalsIgnoreCase(mode) && design != null && race != null) {
            var target = com.spaceconquest.engine.ship.CabinAtmospherePolicy.targetGasKg(design, race, count);
            var protectedFreight = protectedFreight(cargo, ShipCargoAvailability.ownerCargoKg(state, ship));
            var fill = supplies.cabinAtmosphere().replenish(target,
                    ShipCargoAvailability.ownerCargoKg(state, ship));
            cargo = fill.remainingCargoKg();
            cargo = includeProtectedFreight(cargo, protectedFreight);
            supplies = supplies.withCabinAtmosphere(fill.atmosphere());
        }
        var power = resetPowerOutage && ship.powerState() != null
                ? ship.powerState().resetPassengerOutage() : ship.powerState();
        return new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), ship.currentHullHealth(),
                ship.currentShieldHealth(), ship.currentFuelKg(), cargo, count, raceId, mode, power,
                supplies, ship.moduleDamage()).withOreInventory(ship.oreInventory().adjusted(ship.storedCargoKg(), cargo));
    }

    public static GameState board(GameState state, String shipId, String raceId,
                                  int count, String destinationBodyId, String transitMode) {
        if (!canBoard(state, shipId, raceId, count, destinationBodyId, transitMode)) return state;
        Fleet fleet = state.fleets().stream().filter(item -> item.ships().stream()
                .anyMatch(ship -> shipId.equals(ship.id()))).findFirst().orElseThrow();
        String source = fleet.location().current().entityId();
        Population sourcePopulation = population(state, source, raceId);
        Map<Integer, Long> booked = selectAges(sourcePopulation, count);
        Map<Integer, Long> disabled = selectDisabledAges(sourcePopulation, booked);
        List<PassengerManifest> manifests = new ArrayList<>(state.passengerManifests());
        manifests.add(new PassengerManifest(shipId, source, destinationBodyId, raceId, booked,
                false, false, disabled));
        List<Fleet> fleets = state.fleets().stream().map(item -> !item.id().equals(fleet.id())
                ? item : item.withShips(item.ships().stream().map(ship ->
                !shipId.equals(ship.id()) ? ship : boardShip(state, ship, raceId, count, transitMode, true))
                .toList())).toList();
        GameState reduced = changePopulation(state, source, raceId, booked, disabled, -1);
        return reduced.toBuilder().fleets(fleets).passengerManifests(manifests).build();
    }

    public static boolean canBoardTroops(GameState state, String fleetId, String shipId,
                                         String raceId, int count, String destinationBodyId) {
        if (state == null || fleetId == null || shipId == null || raceId == null || count <= 0
                || destinationBodyId == null || !bodyExists(state, destinationBodyId)) return false;
        Fleet fleet = state.fleets().stream().filter(item -> fleetId.equals(item.id())).findFirst().orElse(null);
        if (fleet == null || fleet.location().inTransit() || fleet.hasInterstellarOrder()
                || fleet.location().current().kind() != FleetLocation.Kind.SURFACE) return false;
        ShipInstance ship = fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
        ShipDesign design = ship == null ? null : state.shipDesigns().stream()
                .filter(item -> ship.designId().equals(item.id())).findFirst().orElse(null);
        if (ship == null || !ShipCapabilities.troopTransport(design)
                || ship.passengerCount() != 0 || state.passengerManifests().stream()
                .anyMatch(manifest -> shipId.equals(manifest.shipId()))) return false;
        if (ShipInstance.MODE_CRYOGENIC_STASIS.equalsIgnoreCase(ship.transitMode())
                && !PassengerStasis.availableFor(state, ship, count)) return false;
        if (!ShipInstance.MODE_CRYOGENIC_STASIS.equalsIgnoreCase(ship.transitMode())
                && !hasHabitationCapacity(state, ship, raceId, count)) return false;
        String originBodyId = fleet.location().current().entityId();
        if (originBodyId.equals(destinationBodyId)) return false;
        HouseholdAccount soldiers = availableSoldierAccount(state, originBodyId, fleet.ownerEntityId(), raceId);
        if (soldiers == null || soldiers.employment().publicWorkers() < count
                || soldiers.headcount() < count || soldiers.employment().workingAge() < count
                || adultResidents(population(state, originBodyId, raceId)) < count) return false;
        if (ShipPayloadCapacity.remainingKg(design, ship) + 1e-9 < count * 80.0) return false;
        String sourceSystemId = systemOfBody(state, originBodyId);
        String destinationSystemId = systemOfBody(state, destinationBodyId);
        String destinationOwner = ownerOfSystem(state, destinationSystemId);
        return sourceSystemId != null && sourceSystemId.equals(fleet.currentSystemId())
                && destinationSystemId != null && destinationOwner != null
                && !destinationOwner.equals(fleet.ownerEntityId())
                && atWar(fleet.ownerEntityId(), destinationOwner, state.diplomaticRelations());
    }

    public static GameState boardTroops(GameState state, String fleetId, String shipId,
                                        String raceId, int count, String destinationBodyId) {
        if (!canBoardTroops(state, fleetId, shipId, raceId, count, destinationBodyId)) return state;
        Fleet fleet = state.fleets().stream().filter(item -> fleetId.equals(item.id())).findFirst().orElseThrow();
        String sourceBodyId = fleet.location().current().entityId();
        HouseholdAccount account = availableSoldierAccount(state, sourceBodyId, fleet.ownerEntityId(), raceId);
        Population sourcePopulation = population(state, sourceBodyId, raceId);
        Map<Integer, Long> ages = selectAges(sourcePopulation, count);
        Map<Integer, Long> disabled = selectDisabledAges(sourcePopulation, ages);
        List<PassengerManifest> manifests = new ArrayList<>(state.passengerManifests());
        manifests.add(new PassengerManifest(shipId, sourceBodyId, destinationBodyId, raceId,
                ages, true, false, disabled));
        List<Fleet> fleets = state.fleets().stream().map(item -> !fleetId.equals(item.id()) ? item
                : item.withShips(item.ships().stream().map(ship -> !shipId.equals(ship.id()) ? ship
                : new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), ship.currentHullHealth(),
                ship.currentShieldHealth(), ship.currentFuelKg(), ship.storedCargoKg(), count, raceId,
                ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage()).withOreInventory(ship.oreInventory().adjusted(ship.storedCargoKg(), ship.storedCargoKg()))).toList())).toList();
        List<HouseholdAccount> accounts = state.householdAccounts().stream().map(current -> {
            if (!current.key().equals(account.key())) return current;
            HouseholdEmployment employment = current.employment();
            return new HouseholdAccount(current.bodyId(), current.systemId(), current.empireId(),
                    current.raceId(), current.professionId(), current.headcount() - count,
                    current.savingsCredits(), current.wageIncomeCredits(), current.welfareIncomeCredits(),
                    current.incomeTaxPaidCredits(), current.marketSpendingCredits(), current.serviceSpendingCredits(), current.unmetBasicKg(),
                    current.secondaryNeedsMetFraction(), current.luxuryNeedsMetFraction(),
                    current.electricitySpendingCredits(), current.unmetBasicElectricityKwh(),
                    current.wellbeing(), new HouseholdEmployment(employment.workingAge() - count,
                    employment.publicWorkers() - count, employment.industryWorkers(), employment.serviceWorkers(),
                    employment.artisanWorkers(), employment.unemploymentPressure()),
                    current.durables(), current.water(), current.skills(),
                    current.welfareClaimCredits(), current.transportSpendingCredits(),
                    current.selfEmploymentIncomeCredits(), current.foodPantry(), current.artisanInventory(),
                    current.incomeStatus());
        }).toList();
        GameState reduced = changePopulation(state, sourceBodyId, raceId, ages, disabled, -1);
        return reduced.toBuilder().fleets(fleets).passengerManifests(manifests)
                .householdAccounts(accounts).build();
    }

    public static GameState disembarkArrivals(GameState state) {
        GameState current = state;
        List<PassengerManifest> remaining = new ArrayList<>();
        for (PassengerManifest manifest : state.passengerManifests()) {
            Fleet arrived = current.fleets().stream().filter(fleet -> fleet.ships().stream()
                    .anyMatch(ship -> manifest.shipId().equals(ship.id())))
                    .findFirst().orElse(null);
            if (arrived == null) continue;
            if (manifest.combatDeployment()) {
                remaining.add(manifest);
                continue;
            }
            if (manifest.permanentCrew()) {
                remaining.add(manifest);
                continue;
            }
            if (!arrivedAtDestination(current, arrived, manifest.destinationBodyId(), manifest.shipId())) {
                remaining.add(manifest);
                continue;
            }
            current = changePopulation(current, manifest.destinationBodyId(), manifest.raceId(),
                    manifest.ageGroups(), manifest.disabledAgeGroups(), 1);
            List<Fleet> fleets = current.fleets().stream().map(fleet ->
                    !fleet.id().equals(arrived.id()) ? fleet : fleet.withShips(
                            fleet.ships().stream().map(ship ->
                                    !ship.id().equals(manifest.shipId()) ? ship
                                            : new ShipInstance(ship.id(), ship.designId(),
                                            ship.ownerEntityId(), ship.currentHullHealth(),
                                            ship.currentShieldHealth(), ship.currentFuelKg(),
                                            ship.storedCargoKg(), 0, "", ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage()).withOreInventory(ship.oreInventory().adjusted(ship.storedCargoKg(), ship.storedCargoKg())))
                                    .toList())).toList();
            current = current.withFleets(fleets);
        }
        return current.toBuilder().passengerManifests(remaining).build();
    }

    /** Consumes one day of carried supplies before passengers can disembark. */
    public static GameState advanceDay(GameState state, List<Race> races) {
        return advanceDayWithLifeSupportRecoveryIncludingIndependentShips(state, races);
    }

    /** Applies daily passenger consumption to fleet members and ships operating independently. */
    public static GameState advanceDayWithLifeSupportRecoveryIncludingIndependentShips(
            GameState state, List<Race> races) {
        GameState projected = com.spaceconquest.engine.ship.IndependentFleetProjection.addProxies(state);
        GameState advanced = advanceDayWithLifeSupportRecovery(projected, races);
        return com.spaceconquest.engine.ship.IndependentFleetProjection.restore(advanced);
    }

    public static GameState advanceDayWithLifeSupportRecovery(GameState state, List<Race> races) {
        PopulationProcessor needs = new PopulationProcessor();
        Map<String, PassengerManifest> updatedManifests = new HashMap<>();
        List<Fleet> updatedFleets = new ArrayList<>();
        for (Fleet fleet : state.fleets()) {
            List<ShipInstance> updatedShips = new ArrayList<>();
            for (ShipInstance ship : fleet.ships()) {
                PassengerManifest manifest = state.passengerManifests().stream()
                        .filter(item -> ship.id().equals(item.shipId())).findFirst().orElse(null);
                if (manifest == null || manifest.headcount() == 0) {
                    updatedShips.add(ship);
                    continue;
                }
                Race race = races.stream().filter(item -> item.id().equals(manifest.raceId()))
                        .findFirst().orElse(null);
                if (race == null) {
                    updatedShips.add(ship);
                    updatedManifests.put(manifest.shipId(), manifest);
                    continue;
                }
                Map<String, Double> cargo = new HashMap<>(ShipCargoAvailability.ownerCargoKg(state, ship));
                Map<String, Double> protectedFreight = protectedFreight(ship.storedCargoKg(), cargo);
                PassengerLogisticsResult result = needs.processPassengerLifeSupport(ship, race, cargo);
                for (var consumed : result.consumedSupplies().entrySet())
                    cargo.computeIfPresent(consumed.getKey(), (key, available) ->
                            Math.max(0.0, available - consumed.getValue()));
                ShipDesign design = electricalDesign(state, ship);
                applyLifeSupportRecovery(ship, design, race, ship.passengerCount(),
                        result.consumedSupplies(), cargo);
                CabinDayResult cabin = advanceCabinAtmosphere(ship, design, race, ship.passengerCount(), cargo);
                cargo = new HashMap<>(cabin.cargoKg());
                cargo = includeProtectedFreight(cargo, protectedFreight);
                Map<Integer, Long> originalPassengers = new HashMap<>(manifest.ageGroups());
                Map<Integer, Long> survivors = new HashMap<>(manifest.ageGroups());
                int casualties = Math.min(ship.passengerCount(), result.casualtyCount()
                        + com.spaceconquest.engine.ship.ShipPowerSurvival.casualties(ship, design)
                        + atmosphereCasualties(ship.passengerCount(), cabin.atmosphereDeficit()));
                for (int age : manifest.ageGroups().keySet().stream().sorted().toList()) {
                    long lost = Math.min(casualties, survivors.getOrDefault(age, 0L));
                    survivors.computeIfPresent(age, (key, count) -> count - lost);
                    casualties -= (int) lost;
                    if (casualties == 0) break;
                }
                survivors.entrySet().removeIf(entry -> entry.getValue() <= 0);
                Map<Integer, Long> disabledSurvivors = new HashMap<>();
                manifest.disabledAgeGroups().forEach((age, disabled) -> {
                    long before = originalPassengers.getOrDefault(age, 0L);
                    long after = survivors.getOrDefault(age, 0L);
                    long remainingDisabled = before == 0 ? 0 : Math.min(after,
                            Math.round(disabled * (double) after / before));
                    if (remainingDisabled > 0) disabledSurvivors.put(age, remainingDisabled);
                });
                PassengerManifest remaining = new PassengerManifest(manifest.shipId(),
                        manifest.sourceBodyId(), manifest.destinationBodyId(), manifest.raceId(), survivors,
                        manifest.combatDeployment(), manifest.permanentCrew(), disabledSurvivors);
                if (remaining.headcount() > 0) updatedManifests.put(ship.id(), remaining);
                updatedShips.add(new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(),
                        ship.currentHullHealth(), ship.currentShieldHealth(), ship.currentFuelKg(),
                        Map.copyOf(cargo), (int) remaining.headcount(),
                        remaining.headcount() > 0 ? ship.passengerRaceId() : "", ship.transitMode(), ship.powerState(), cabin.supplyState(), ship.moduleDamage()).withOreInventory(ship.oreInventory().adjusted(ship.storedCargoKg(), Map.copyOf(cargo))));
            }
            updatedFleets.add(fleet.withShips(updatedShips));
        }
        GameState supplied = state.toBuilder().fleets(updatedFleets)
                .passengerManifests(List.copyOf(updatedManifests.values())).build();
        return disembarkArrivals(supplied);
    }

    private static ShipDesign electricalDesign(GameState state, ShipInstance ship) {
        return state.shipDesigns().stream().filter(item -> ship.designId().equals(item.id()))
                .findFirst().orElse(null);
    }

    private static CabinDayResult advanceCabinAtmosphere(ShipInstance ship, ShipDesign design, Race race,
                                                          int occupants, Map<String, Double> cargo) {
        Map<String, Double> target = com.spaceconquest.engine.ship.CabinAtmospherePolicy
                .targetGasKg(design, race, occupants);
        if (target.isEmpty()) return new CabinDayResult(Map.copyOf(cargo), ship.supplyState(), false);
        var cabin = ship.supplyState().cabinAtmosphere();
        if (cabin.gasKg().isEmpty()) {
            var initialFill = cabin.replenish(target, cargo);
            cabin = initialFill.atmosphere();
            cargo = new HashMap<>(initialFill.remainingCargoKg());
        }
        var leakage = cabin.leak(com.spaceconquest.engine.ship.CabinAtmospherePolicy
                .dailyLeakageKg(design, race, occupants));
        double poweredFraction = com.spaceconquest.engine.ship.CabinAtmospherePolicy
                .lifeSupportPoweredFraction(ship, design);
        var replenished = leakage.remainingAtmosphere().replenish(target, cargo, poweredFraction);
        double minimumFraction = com.spaceconquest.engine.ship.CabinAtmospherePolicy
                .minimumAtmosphereFraction(design, race);
        boolean deficit = minimumFraction > 0 && target.entrySet().stream().anyMatch(entry ->
                replenished.atmosphere().gasKg().getOrDefault(entry.getKey(), 0.0)
                        + 1e-8 < entry.getValue() * minimumFraction);
        return new CabinDayResult(replenished.remainingCargoKg(),
                ship.supplyState().withCabinAtmosphere(replenished.atmosphere()), deficit);
    }

    private static int atmosphereCasualties(int occupants, boolean deficit) {
        return deficit && occupants > 0 ? Math.max(1, (int) Math.ceil(occupants * 0.01)) : 0;
    }

    private static void applyLifeSupportRecovery(ShipInstance ship, ShipDesign design, Race race, int occupants,
                                                  Map<String, Double> consumed, Map<String, Double> cargo) {
        if (design == null || occupants <= 0 || consumed.isEmpty()) return;
        var modules = design.assembly() == null
                ? design.equippedModuleIds().stream().map(com.spaceconquest.engine.ship.ShipComponentCatalog::module)
                .filter(java.util.Objects::nonNull).toList()
                : design.assembly().installations().stream().map(item -> item.hardware()).toList();
        var lifeSupport = modules.stream().filter(module -> module.lifeSupportCapacityResidents() > 0
                && module.lifeSupportAtmosphereProfileId().equals(RespirationPolicy.load().profileIdForRace(race))).toList();
        if (lifeSupport.isEmpty()) return;
        double poweredFraction = com.spaceconquest.engine.ship.CabinAtmospherePolicy
                .lifeSupportPoweredFraction(ship, design);
        double waterFraction = com.spaceconquest.engine.ship.CabinAtmospherePolicy
                .waterRecoveryFraction(design, ship, race);
        recoverConsumedWater(lifeSupport, consumed, cargo, waterFraction);
        double oxygenFraction = lifeSupport.stream().mapToDouble(module ->
                module.operationalStats().getOrDefault("respirationOxygenRecoveryFraction", 0.0)).max().orElse(0) * poweredFraction;
        double gasCapacity = lifeSupport.stream().mapToDouble(module ->
                module.operationalStats().getOrDefault("respirationGasCaptureCapacityKgPerDay", 0.0)).sum() * poweredFraction;
        recoverRespirationOxygen(lifeSupport, race, occupants, consumed, cargo, oxygenFraction, gasCapacity);
    }

    private static void recoverConsumedWater(List<com.spaceconquest.engine.ship.ShipModule> lifeSupport,
                                              Map<String, Double> consumed, Map<String, Double> cargo,
                                              double recoveryFraction) {
        String waterId = com.spaceconquest.engine.economy.HouseholdWaterPolicy.load().potableMaterialId();
        double wastewater = consumed.getOrDefault(waterId, 0.0);
        double recovery = Math.clamp(recoveryFraction, 0, 1);
        if (wastewater <= 0 || recovery <= 0) return;
        String residueId = lifeSupport.stream().flatMap(module -> module.operationalStats().keySet().stream())
                .filter(key -> key.startsWith("waterRecoveryResidueMaterial."))
                .map(key -> key.substring("waterRecoveryResidueMaterial.".length())).findFirst().orElse("");
        if (recovery < 1 && residueId.isBlank()) return;
        cargo.merge(waterId, wastewater * recovery, Double::sum);
        double residue = wastewater * (1 - recovery);
        if (residue > 1e-8) cargo.merge(residueId, residue, Double::sum);
    }

    private static void recoverRespirationOxygen(List<com.spaceconquest.engine.ship.ShipModule> lifeSupport,
                                                  Race race, int occupants, Map<String, Double> consumed,
                                                  Map<String, Double> cargo, double recoveryFraction,
                                                  double captureCapacityKg) {
        var profile = RespirationPolicy.load().forRace(race);
        String oxygenId = profile.requiredKg(occupants).entrySet().stream()
                .filter(entry -> entry.getKey().contains("oxygen")).map(Map.Entry::getKey).findFirst().orElse("");
        String carbonDioxideId = profile.exhaustKg(occupants).entrySet().stream()
                .filter(entry -> entry.getKey().contains("carbon_dioxide")).map(Map.Entry::getKey).findFirst().orElse("");
        double oxygenConsumed = consumed.getOrDefault(oxygenId, 0.0);
        double expectedCo2 = profile.exhaustKg(occupants).getOrDefault(carbonDioxideId, 0.0);
        double co2 = Math.min(expectedCo2 * oxygenConsumed / Math.max(1e-9,
                profile.requiredKg(occupants).getOrDefault(oxygenId, 0.0)), captureCapacityKg);
        if (oxygenId.isBlank() || carbonDioxideId.isBlank() || recoveryFraction <= 0 || co2 <= 0) return;
        cargo.merge(carbonDioxideId, co2, Double::sum);
        String waterId = com.spaceconquest.engine.economy.HouseholdWaterPolicy.load().potableMaterialId();
        double oxygenProduced = Math.min(oxygenConsumed * Math.clamp(recoveryFraction, 0, 1),
                Math.min(co2 / (44.0 / 64.0), cargo.getOrDefault(waterId, 0.0) / (36.0 / 64.0)));
        if (oxygenProduced <= 1e-8) return;
        Map<String, Double> byproducts = new HashMap<>();
        lifeSupport.stream().flatMap(module -> module.operationalStats().entrySet().stream())
                .filter(entry -> entry.getKey().startsWith("respirationRecoveryByproduct."))
                .filter(entry -> Double.isFinite(entry.getValue()) && entry.getValue() > 0)
                .forEach(entry -> byproducts.merge(entry.getKey().substring("respirationRecoveryByproduct.".length()),
                        entry.getValue(), Math::max));
        double byproductMassRatio = byproducts.values().stream().mapToDouble(Double::doubleValue).sum();
        if (byproducts.isEmpty() || Math.abs(byproductMassRatio - 16.0 / 64.0) > 1e-8) return;
        consume(cargo, carbonDioxideId, oxygenProduced * 44.0 / 64.0);
        consume(cargo, waterId, oxygenProduced * 36.0 / 64.0);
        cargo.merge(oxygenId, oxygenProduced, Double::sum);
        byproducts.forEach((materialId, ratio) -> cargo.merge(materialId, oxygenProduced * ratio, Double::sum));
    }

    private static void consume(Map<String, Double> cargo, String materialId, double quantity) {
        double remaining = cargo.getOrDefault(materialId, 0.0) - quantity;
        if (remaining <= 1e-8) cargo.remove(materialId);
        else cargo.put(materialId, remaining);
    }

    private static Map<String, Double> protectedFreight(Map<String, Double> actualCargo,
                                                         Map<String, Double> ownerCargo) {
        Map<String, Double> protectedStock = new HashMap<>();
        actualCargo.forEach((material, kg) -> {
            double committed = kg - ownerCargo.getOrDefault(material, 0.0);
            if (committed > 1e-9) protectedStock.put(material, committed);
        });
        return Map.copyOf(protectedStock);
    }

    private static Map<String, Double> includeProtectedFreight(Map<String, Double> cargo,
                                                                Map<String, Double> protectedFreight) {
        Map<String, Double> combined = new HashMap<>(cargo);
        protectedFreight.forEach((material, kg) -> combined.merge(material, kg, Double::sum));
        return Map.copyOf(combined);
    }

    /** Checks booked passengers against actual scheduled days, without reserving or consuming supplies. */
    public static boolean canSustainJourney(GameState state, Fleet fleet, List<Race> races,
                                            double journeyDays) {
        if (state == null || fleet == null || races == null || !Double.isFinite(journeyDays) || journeyDays < 0)
            return false;
        for (PassengerManifest manifest : state.passengerManifests()) {
            ShipInstance ship = fleet.ships().stream()
                    .filter(item -> item.id().equals(manifest.shipId()))
                    .findFirst().orElse(null);
            if (ship == null) continue;
            if (manifest.headcount() != ship.passengerCount()
                    || !manifest.raceId().equals(ship.passengerRaceId())) return false;
            if (ShipInstance.MODE_CRYOGENIC_STASIS.equalsIgnoreCase(ship.transitMode())) {
                if (!PassengerStasis.availableFor(state, ship, (int) manifest.headcount()))
                    return false;
                continue;
            }
            Race race = races.stream().filter(item -> item.id().equals(manifest.raceId()))
                    .findFirst().orElse(null);
            if (race == null) return false;
            Map<String, Double> required = requiredJourneySupplies(state, ship, races, journeyDays);
            if (required == null || required.entrySet().stream().anyMatch(entry -> {
                double available = ShipCargoAvailability.ownerCargoKg(state, ship, entry.getKey());
                return !Double.isFinite(available) || available < 0 || available + 1e-9 < entry.getValue();
            })) return false;
        }
        return true;
    }

    /** Total owner cargo needed by one passenger manifest for the planned trip duration. */
    public static Map<String, Double> requiredJourneySupplies(GameState state, ShipInstance ship,
                                                               List<Race> races, double journeyDays) {
        if (state == null || ship == null || races == null || !Double.isFinite(journeyDays) || journeyDays < 0)
            return null;
        PassengerManifest manifest = state.passengerManifests().stream()
                .filter(item -> item.shipId().equals(ship.id())).findFirst().orElse(null);
        if (manifest == null || manifest.headcount() != ship.passengerCount()
                || !manifest.raceId().equals(ship.passengerRaceId())) return null;
        Race race = races.stream().filter(item -> item.id().equals(manifest.raceId())).findFirst().orElse(null);
        if (race == null) return null;
        if (ShipInstance.MODE_CRYOGENIC_STASIS.equalsIgnoreCase(ship.transitMode()))
            return PassengerStasis.availableFor(state, ship, (int) manifest.headcount()) ? Map.of() : null;
        double days = Math.ceil(journeyDays);
        var dailyNeeds = new HashMap<>(HouseholdProvisionPolicy.dailyRequirements(manifest.headcount(), race, true));
        RespirationPolicy.load().forRace(race).requiredKg(manifest.headcount())
                .forEach((material, amount) -> dailyNeeds.merge(material, amount, Double::sum));
        ShipDesign design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId()))
                .findFirst().orElse(null);
        double waterRecovery = com.spaceconquest.engine.ship.CabinAtmospherePolicy
                .waterRecoveryFraction(design, ship, race);
        if (!addCabinGasNeeds(ship, design, race, days, dailyNeeds)) return null;
        String waterId = com.spaceconquest.engine.economy.HouseholdWaterPolicy.load().potableMaterialId();
        var required = new HashMap<String, Double>();
        dailyNeeds.forEach((material, amount) -> required.put(material,
                waterId.equals(material) && days > 0
                        ? amount * (1 + (days - 1) * (1 - waterRecovery)) : amount * days));
        return Map.copyOf(required);
    }

    private static boolean addCabinGasNeeds(ShipInstance ship, ShipDesign design, Race race,
                                             double days, Map<String, Double> dailyNeeds) {
        Map<String, Double> target = com.spaceconquest.engine.ship.CabinAtmospherePolicy
                .targetGasKg(design, race, ship.passengerCount());
        if (target.isEmpty()) return true;
        Map<String, Double> leakage = com.spaceconquest.engine.ship.CabinAtmospherePolicy
                .dailyLeakageKg(design, race, ship.passengerCount());
        double minimumFraction = com.spaceconquest.engine.ship.CabinAtmospherePolicy
                .minimumAtmosphereFraction(design, race);
        boolean powered = com.spaceconquest.engine.ship.CabinAtmospherePolicy
                .lifeSupportPoweredFraction(ship, design) > 1e-9;
        for (var gas : target.entrySet()) {
            double cabinKg = ship.supplyState().cabinAtmosphere().gasKg().getOrDefault(gas.getKey(), 0.0);
            double leakKg = leakage.getOrDefault(gas.getKey(), 0.0) * days;
            double initialFill = cabinKg <= 1e-9 ? gas.getValue()
                    : powered ? Math.max(0, gas.getValue() - cabinKg) : 0;
            if (initialFill > 1e-9) dailyNeeds.merge(gas.getKey(), initialFill, Double::sum);
            if (powered) dailyNeeds.merge(gas.getKey(), leakKg, Double::sum);
            else if (cabinKg - leakKg < gas.getValue() * minimumFraction - 1e-9) return false;
        }
        return true;
    }

    private static Map<Integer, Long> selectAges(Population population, int count) {
        Map<Integer, Long> booked = new LinkedHashMap<>();
        long remaining = count;
        List<Integer> ages = population.ageGroups().keySet().stream()
                .sorted((left, right) -> Integer.compare(
                        left >= 18 && left < 65 ? 0 : 1,
                        right >= 18 && right < 65 ? 0 : 1)).toList();
        for (int age : ages) {
            long selected = Math.min(remaining, population.ageGroups().get(age));
            if (selected > 0) booked.put(age, selected);
            remaining -= selected;
            if (remaining == 0) break;
        }
        return Map.copyOf(booked);
    }

    private static Map<Integer, Long> selectDisabledAges(Population population,
                                                          Map<Integer, Long> selectedAges) {
        if (population == null || selectedAges.isEmpty()) return Map.of();
        Map<Integer, Long> selectedDisabled = new LinkedHashMap<>();
        selectedAges.forEach((age, selected) -> {
            long residents = population.ageGroups().getOrDefault(age, 0L);
            long disabled = population.disabledAgeGroups().getOrDefault(age, 0L);
            long moved = residents == 0 ? 0 : Math.min(selected,
                    Math.round(disabled * (double) selected / residents));
            if (moved > 0) selectedDisabled.put(age, moved);
        });
        return Map.copyOf(selectedDisabled);
    }

    private static boolean bodyExists(GameState state, String bodyId) {
        return state.orbitalStations().stream().anyMatch(station -> station.id().equals(bodyId))
                || state.solarSystems().stream().flatMap(system -> system.planets().stream())
                .anyMatch(planet -> bodyId.equals(planet.id()) || planet.moons().stream()
                        .anyMatch(moon -> bodyId.equals(moon.id())));
    }

    private static boolean hasDestinationCapacity(GameState state, String destination, int count) {
        OrbitalStation station = state.orbitalStations().stream()
                .filter(item -> destination.equals(item.id())).findFirst().orElse(null);
        if (station == null) return true;
        if (!station.hasModuleType(StationModule.TYPE_HABITATION)) return false;
        long capacity = station.habitationCapacity();
        long residents = station.populations().stream().mapToLong(Population::totalCount).sum();
        long booked = state.passengerManifests().stream()
                .filter(manifest -> destination.equals(manifest.destinationBodyId()))
                .mapToLong(PassengerManifest::headcount).sum();
        return capacity >= residents + booked + count;
    }

    private static boolean isHabitablePopulationSite(GameState state, FleetLocation.Site site) {
        if (site.kind() == FleetLocation.Kind.SURFACE) return bodyExists(state, site.entityId());
        if (site.kind() != FleetLocation.Kind.DOCKED) return false;
        return state.orbitalStations().stream().anyMatch(station -> station.id().equals(site.entityId())
                && station.habitationCapacity() > 0
                && com.spaceconquest.engine.ship.StationDockingCapacity.hasDockingService(station));
    }

    private static boolean arrivedAtDestination(GameState state, Fleet fleet, String destination, String shipId) {
        if (state.orbitalStations().stream().anyMatch(station -> station.id().equals(destination)))
            return state.orbitalStations().stream().filter(station -> station.id().equals(destination))
                    .anyMatch(com.spaceconquest.engine.ship.StationDockingCapacity::hasDockingService)
                    && StationDockingCapacity.shipHasStationBerth(state, fleet, shipId, destination)
                    && fleet.location().isAt(FleetLocation.Site.docked(destination));
        return fleet.location().isAt(FleetLocation.Site.surface(destination));
    }

    private static boolean hasStationBerthIfDocked(GameState state, Fleet fleet, String shipId) {
        var site = fleet.location().current();
        return site.kind() != FleetLocation.Kind.DOCKED
                || StationDockingCapacity.shipHasStationBerth(state, fleet, shipId, site.entityId());
    }

    private static Population population(GameState state, String bodyId, String raceId) {
        Population orbitalPopulation = state.orbitalStations().stream()
                .filter(station -> bodyId.equals(station.id()))
                .flatMap(station -> station.populations().stream())
                .filter(group -> raceId.equals(group.raceId())).findFirst().orElse(null);
        if (orbitalPopulation != null) return orbitalPopulation;
        return state.solarSystems().stream().flatMap(system -> system.planets().stream())
                .flatMap(planet -> {
                    List<Population> groups = new ArrayList<>();
                    if (bodyId.equals(planet.id())) groups.addAll(planet.populations());
                    planet.moons().stream().filter(moon -> bodyId.equals(moon.id()))
                            .forEach(moon -> groups.addAll(moon.populations()));
                    return groups.stream();
                }).filter(group -> raceId.equals(group.raceId())).findFirst().orElse(null);
    }

    private static GameState changePopulation(GameState state, String bodyId, String raceId,
                                              Map<Integer, Long> ages,
                                              Map<Integer, Long> disabledAges, int sign) {
        List<SolarSystem> systems = state.solarSystems().stream().map(system ->
                new SolarSystem(system.id(), system.name(), system.description(), system.x(),
                        system.y(), system.z(), system.sunMass(), system.sunDiameter(),
                        system.sunColor(), system.planets().stream().map(planet ->
                        changePlanet(planet, bodyId, raceId, ages, disabledAges, sign)).toList(),
                        system.asteroidBelts(), system.ageBillionsOfYears())).toList();
        List<OrbitalStation> stations = state.orbitalStations().stream().map(station ->
                bodyId.equals(station.id()) ? station.withPopulations(
                        changeGroups(station.populations(), raceId, ages, disabledAges, sign)) : station).toList();
        GameState updated = state.withSolarSystems(systems).withOrbitalStations(stations);
        return sign > 0 ? com.spaceconquest.engine.ecology.WildResourceStockSeeder
                .seedBody(updated, bodyId) : updated;
    }

    private static Planet changePlanet(Planet planet, String bodyId, String raceId,
                                       Map<Integer, Long> ages, Map<Integer, Long> disabledAges, int sign) {
        List<Population> people = bodyId.equals(planet.id())
                ? changeGroups(planet.populations(), raceId, ages, disabledAges, sign) : planet.populations();
        List<Moon> moons = planet.moons().stream().map(moon -> !bodyId.equals(moon.id())
                ? moon : new Moon(moon.id(), moon.name(), moon.description(), moon.mass(),
                moon.gravity(), moon.distance(), moon.diameter(), moon.atmosphere(),
                moon.hasLiquidWater(), moon.waterLevel(), moon.resources(),
                changeGroups(moon.populations(), raceId, ages, disabledAges, sign), moon.geothermalPotentialIndex(), moon.activeVolcanism())).toList();
        return new Planet(planet.id(), planet.name(), planet.description(), planet.mass(),
                planet.gravity(), planet.distance(), planet.inclination(), planet.diameter(),
                planet.type(), planet.atmosphere(), planet.hasLiquidWater(),
                planet.waterLevel(), planet.resources(), moons, people, planet.geothermalPotentialIndex(), planet.activeVolcanism());
    }

    private static List<Population> changeGroups(List<Population> previous, String raceId,
                                                 Map<Integer, Long> ages, Map<Integer, Long> disabledAges,
                                                 int sign) {
        List<Population> groups = new ArrayList<>();
        boolean found = false;
        for (Population group : previous) {
            if (!raceId.equals(group.raceId())) { groups.add(group); continue; }
            Map<Integer, Long> updated = new HashMap<>(group.ageGroups());
            ages.forEach((age, count) -> updated.merge(age, sign * count, Long::sum));
            updated.entrySet().removeIf(entry -> entry.getValue() <= 0);
            Map<Integer, Long> updatedDisabled = new HashMap<>(group.disabledAgeGroups());
            disabledAges.forEach((age, count) -> updatedDisabled.merge(age, sign * count, Long::sum));
            updatedDisabled.entrySet().removeIf(entry -> entry.getValue() <= 0);
            groups.add(new Population(raceId, Map.copyOf(updated), Map.copyOf(updatedDisabled)));
            found = true;
        }
        if (!found && sign > 0) groups.add(new Population(raceId, ages, disabledAges));
        return List.copyOf(groups);
    }

    private static HouseholdAccount availableSoldierAccount(GameState state, String bodyId,
                                                             String empireId, String raceId) {
        return state.householdAccounts().stream().filter(account -> bodyId.equals(account.bodyId())
                && empireId.equals(account.empireId()) && raceId.equals(account.raceId())
                && "soldier".equalsIgnoreCase(account.professionId())
                && account.employment().publicWorkers() > 0).findFirst().orElse(null);
    }

    private static long adultResidents(Population population) {
        if (population == null) return 0;
        return population.ageGroups().entrySet().stream().filter(entry -> entry.getKey() >= 18
                && entry.getKey() < 65).mapToLong(Map.Entry::getValue).sum();
    }

    private static String systemOfBody(GameState state, String bodyId) {
        String stationSystem = state.orbitalStations().stream()
                .filter(station -> bodyId.equals(station.id()))
                .map(OrbitalStation::systemId).findFirst().orElse(null);
        if (stationSystem != null) return stationSystem;
        return state.solarSystems().stream().filter(system -> system.planets().stream()
                .anyMatch(planet -> bodyId.equals(planet.id()) || planet.moons().stream()
                        .anyMatch(moon -> bodyId.equals(moon.id()))))
                .map(SolarSystem::id).findFirst().orElse(null);
    }

    private static String ownerOfSystem(GameState state, String systemId) {
        if (systemId == null) return null;
        return state.empires().stream().filter(empire -> empire.controlledSystemIds().contains(systemId))
                .map(com.spaceconquest.engine.Empire::id).findFirst().orElse(null);
    }

    private static boolean atWar(String first, String second, List<DiplomaticRelation> relations) {
        return first != null && second != null && DiplomacyProcessor.TOTAL_WAR.equalsIgnoreCase(
                new DiplomacyProcessor().getDiplomaticTier(first, second, relations));
    }
}
