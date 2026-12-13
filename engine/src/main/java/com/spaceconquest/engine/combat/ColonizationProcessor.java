package com.spaceconquest.engine.combat;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.technology.ApplicationProduction;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Deploys ships carrying researched colonization modules to initialize populations on virgin worlds.
 */
public class ColonizationProcessor {

    public static boolean hasColonizationModule(ShipDesign design) {
        return colonizationCapacity(design) > 0;
    }

    private static long colonizationCapacity(ShipDesign design) {
        if (design == null) return 0;
        return Math.round(design.equippedModuleIds().stream().map(com.spaceconquest.engine.ship.ShipComponentCatalog::module)
                .filter(java.util.Objects::nonNull)
                .mapToDouble(module -> module.operationalStats().getOrDefault("colonizationCapacity", 0.0))
                .sum());
    }

    public static boolean hasResearchedColonizationModule(GameState state, String ownerId, Fleet fleet) {
        if (state == null || ownerId == null || fleet == null) return false;
        return fleet.ships().stream().map(ship -> state.shipDesigns().stream()
                        .filter(design -> design.id().equals(ship.designId())).findFirst().orElse(null))
                .filter(java.util.Objects::nonNull)
                .filter(ColonizationProcessor::hasColonizationModule)
                .flatMap(design -> design.equippedModuleIds().stream())
                .filter(moduleId -> {
                    var module = com.spaceconquest.engine.ship.ShipComponentCatalog.module(moduleId);
                    return module != null && module.operationalStats().getOrDefault("colonizationCapacity", 0.0) > 0;
                })
                .map(com.spaceconquest.engine.ship.ShipApplicationProduction::applicationId)
                .filter(java.util.Objects::nonNull)
                .anyMatch(applicationId -> ApplicationProduction.isAvailable(
                        state.empires().stream().filter(empire -> ownerId.equals(empire.id())).findFirst().orElse(null), applicationId));
    }

    public record ColonizationResult(
            boolean isSuccessful,
            Planet colonizedPlanet,
            Fleet updatedFleet,
            String failureReason
    ) {}

    /**
     * Attempts to establish a new colonial settlement on a target celestial body.
     */
    public ColonizationResult colonizeWorld(
            Planet targetPlanet,
            Fleet colonyFleet,
            Race race,
            Empire empire,
            List<ShipDesign> designs
    ) {
        if (targetPlanet == null || colonyFleet == null || race == null || empire == null) {
            return new ColonizationResult(false, targetPlanet, colonyFleet, "Invalid parameters");
        }

        // 1. Locate and verify eligible Colony Ship in fleet
        ShipInstance colonyShip = null;
        long colonistCapacity = 0;
        for (ShipInstance ship : colonyFleet.ships()) {
            if (designs != null) {
                for (ShipDesign d : designs) {
                    if (d.id().equals(ship.designId()) && hasColonizationModule(d)) {
                        colonyShip = ship;
                        colonistCapacity = colonizationCapacity(d);
                        break;
                    }
                }
            }
            if (colonyShip != null) break;
        }

        if (colonyShip == null) {
            return new ColonizationResult(false, targetPlanet, colonyFleet, "No eligible Colony Ship in fleet");
        }

        // 2. Validate Environmental Habitability (Gravity tolerance in SI units m/s²)
        double gravDiff = Math.abs(race.preferredGravity() - targetPlanet.gravity());
        if (gravDiff > 20.0) {
            return new ColonizationResult(false, targetPlanet, colonyFleet,
                    String.format("Surface gravity (%.2f m/s²) exceeds species survival tolerance (%.2f m/s²)",
                            targetPlanet.gravity(), race.preferredGravity()));
        }

        // 3. Initialize a population cohort using the installed module's declared capacity.
        List<Population> updatedPops = new ArrayList<>(targetPlanet.populations());
        updatedPops.add(new Population(race.id(), Map.of(20, colonistCapacity)));

        Planet colonizedPlanet = new Planet(
                targetPlanet.id(), targetPlanet.name(), targetPlanet.description(),
                targetPlanet.mass(), targetPlanet.gravity(),
                targetPlanet.distance(), targetPlanet.inclination(),
                targetPlanet.diameter(), targetPlanet.type(),
                targetPlanet.atmosphere(), targetPlanet.hasLiquidWater(),
                targetPlanet.waterLevel(), targetPlanet.resources(),
                targetPlanet.moons(), updatedPops, targetPlanet.geothermalPotentialIndex(), targetPlanet.activeVolcanism()
        );

        // 4. Consume the host ship from the fleet
        List<ShipInstance> remainingShips = new ArrayList<>(colonyFleet.ships());
        remainingShips.remove(colonyShip);

        Fleet updatedFleet = colonyFleet.withShips(remainingShips);

        return new ColonizationResult(true, colonizedPlanet, updatedFleet, "Colony successfully established");
    }
}
