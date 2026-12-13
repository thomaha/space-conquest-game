package com.spaceconquest.control.command;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.combat.ColonizationProcessor;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Command to deploy a module-equipped ship to establish a new settlement on a virgin celestial world.
 */
public record ColonizePlanetCommand(
        String empireId,
        String targetSystemId,
        String targetPlanetId,
        String fleetId
) implements GameCommand {

    public ColonizePlanetCommand(String empireId, String targetPlanetId, String fleetId, int colonistCount, String raceId) {
        this(empireId, "sol", targetPlanetId, fleetId);
    }

    @Override
    public boolean validate(GameState state) {
        if (state == null || empireId == null || targetSystemId == null || targetPlanetId == null || fleetId == null) {
            return false;
        }
        if (!isUnsettledTarget(state)) return false;
        return state.fleets().stream().anyMatch(f -> f.id().equals(fleetId)
                && empireId.equals(f.ownerEntityId())
                && ColonizationProcessor.hasResearchedColonizationModule(state, empireId, f)
                && com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(state, f)
                && targetSystemId.equals(f.currentSystemId()) && !f.hasInterstellarOrder()
                && f.location().isAt(FleetLocation.Site.orbit(targetPlanetId)));
    }

    private boolean isUnsettledTarget(GameState state) {
        return state.solarSystems().stream().filter(system -> targetSystemId.equals(system.id()))
                .flatMap(system -> system.planets().stream())
                .filter(planet -> targetPlanetId.equals(planet.id()))
                .anyMatch(planet -> planet.populations().stream()
                        .mapToLong(com.spaceconquest.engine.Population::totalCount).sum() == 0);
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) {
            return state;
        }

        Empire empire = state.empires().stream().filter(e -> e.id().equals(empireId)).findFirst().orElse(null);
        Fleet fleet = state.fleets().stream().filter(f -> f.id().equals(fleetId)).findFirst().orElse(null);
        SolarSystem system = state.solarSystems().stream().filter(s -> s.id().equals(targetSystemId)).findFirst().orElse(null);
        if (empire == null || fleet == null || system == null) return state;

        Planet planet = system.planets().stream().filter(p -> p.id().equals(targetPlanetId)).findFirst().orElse(null);
        if (planet == null) return state;

        Race race = loadEmpireRace(empire.raceId());
        if (race == null) return state;

        ColonizationProcessor processor = new ColonizationProcessor();
        ColonizationProcessor.ColonizationResult res = processor.colonizeWorld(
                planet, fleet, race, empire, state.shipDesigns()
        );

        if (!res.isSuccessful()) {
            return state;
        }

        List<SolarSystem> updatedSystems = updateSystemsWithColonizedPlanet(state.solarSystems(), targetSystemId, targetPlanetId, res.colonizedPlanet());
        List<Fleet> updatedFleets = updateFleetsWithColonizer(state.fleets(), fleetId, res.updatedFleet());
        List<Empire> updatedEmpires = updateEmpireControlledSystems(state.empires(), empireId, targetSystemId);

        GameState colonized = state.toBuilder()
                .solarSystems(updatedSystems)
                .empires(updatedEmpires)
                .fleets(updatedFleets)
                .build();
        return com.spaceconquest.engine.ecology.WildResourceStockSeeder.seedBody(colonized, targetPlanetId);
    }

    private Race loadEmpireRace(String raceId) {
        try {
            List<Race> races = DataModelLoader.loadRaces();
            for (Race r : races) {
                if (r.id().equalsIgnoreCase(raceId)) {
                    return r;
                }
            }
        } catch (IOException ignored) {}
        return null;
    }

    private List<SolarSystem> updateSystemsWithColonizedPlanet(List<SolarSystem> systems, String sysId, String planetId, Planet colonizedPlanet) {
        List<SolarSystem> updatedSystems = new ArrayList<>();
        for (SolarSystem s : systems) {
            if (s.id().equals(sysId)) {
                List<Planet> updatedPlanets = new ArrayList<>();
                for (Planet p : s.planets()) {
                    updatedPlanets.add(p.id().equals(planetId) ? colonizedPlanet : p);
                }
                updatedSystems.add(new SolarSystem(
                        s.id(), s.name(), s.description(), s.x(), s.y(), s.z(),
                        s.sunMass(), s.sunDiameter(), s.sunColor(), updatedPlanets, s.asteroidBelts()
                ));
            } else {
                updatedSystems.add(s);
            }
        }
        return updatedSystems;
    }

    private List<Fleet> updateFleetsWithColonizer(List<Fleet> fleets, String targetFleetId, Fleet updatedFleet) {
        List<Fleet> updatedFleets = new ArrayList<>();
        for (Fleet f : fleets) {
            updatedFleets.add(f.id().equals(targetFleetId) ? updatedFleet : f);
        }
        return updatedFleets;
    }

    private List<Empire> updateEmpireControlledSystems(List<Empire> empires, String targetEmpireId, String newSystemId) {
        List<Empire> updatedEmpires = new ArrayList<>();
        for (Empire e : empires) {
            if (e.id().equals(targetEmpireId)) {
                List<String> sysList = new ArrayList<>(e.controlledSystemIds());
                if (!sysList.contains(newSystemId)) {
                    sysList.add(newSystemId);
                }
                updatedEmpires.add(new Empire(
                        e.id(), e.name(), e.raceId(), e.societyStructure(),
                        e.treasuryCredits(), e.corporateTaxRate(), sysList,
                        e.ministries(), e.systemGovernorAssignments(), e.unlockedTechIds(), e.activeShipDesignIds(), e.corporateInterestExpenseDeductibility()
                ));
            } else {
                updatedEmpires.add(e);
            }
        }
        return updatedEmpires;
    }
}
