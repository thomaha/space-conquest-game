package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.PopulationProcessor;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.OrbitalStationBlueprint;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.ShipyardTechnology;
import com.spaceconquest.engine.ship.CargoPreservationState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Places scenario-provided orbital assets in the selected empire's home-planet orbit. */
public final class StartingOrbitalStationSeeder {
    public GameState seed(GameState state, GameStartScenario scenario, List<Race> races) {
        var definition = StartingOrbitalAssets.load().stations().get(scenario);
        if (definition == null) return state;
        var stations = new ArrayList<>(state.orbitalStations());
        for (Empire empire : state.empires()) {
            var homeSystem = homeSystem(state.solarSystems(), empire);
            if (homeSystem == null) continue;
            Planet home = homePlanet(homeSystem);
            if (home != null) {
                OrbitalStation station = createStation(state, empire, homeSystem, home, definition, races);
                stations.add(station);
            }
        }
        return state.withOrbitalStations(stations);
    }

    private SolarSystem homeSystem(List<SolarSystem> systems, Empire empire) {
        if (empire.controlledSystemIds().isEmpty()) return null;
        String homeSystemId = empire.controlledSystemIds().getFirst();
        return systems.stream().filter(system -> system.id().equals(homeSystemId)).findFirst().orElse(null);
    }

    private Planet homePlanet(SolarSystem system) {
        return system.planets().stream()
                .filter(planet -> !planet.populations().isEmpty())
                .max(Comparator.comparingLong(this::population)).orElse(null);
    }

    private long population(Planet planet) {
        return planet.populations().stream().mapToLong(Population::totalCount).sum();
    }

    private OrbitalStation createStation(GameState state, Empire empire, SolarSystem homeSystem, Planet home,
                                         StartingOrbitalAssets.Station definition, List<Race> races) {
        OrbitalStationBlueprint blueprint = requireBlueprint(definition.blueprintId());
        String blueprintApplication = ShipyardTechnology.stationBlueprintApplication(definition.blueprintId());
        if (blueprintApplication == null || !empire.unlockedTechIds().contains(blueprintApplication))
            throw new IllegalStateException("Starting empire lacks station blueprint technology: " + blueprintApplication);
        String id = "station_" + empire.id() + "_" + definition.idSuffix();
        List<StationModule> modules = new ArrayList<>(blueprint.modules());
        for (String templateId : definition.moduleTemplateIds()) {
            var template = ShipyardTechnology.stationModuleTemplate(templateId);
            if (template == null) throw new IllegalStateException("Unknown starting station module: " + templateId);
            validateModuleTechnology(state, empire, templateId, template);
            modules.add(template.module());
        }
        modules = new ArrayList<>(modules.stream()
                .map(module -> module.withServiceRates(ShipyardTechnology.captureStationServiceRates(module)))
                .map(module -> module.withId(id + "_" + module.id())).toList());
        int slots = modules.stream().mapToInt(StationModule::slotSize).sum();
        double generation = modules.stream().filter(StationModule::isOnline)
                .mapToDouble(StationModule::effectivePowerOutputKw).sum();
        double demand = modules.stream().filter(StationModule::isOnline)
                .mapToDouble(StationModule::powerDrawKw).sum();
        List<Population> residents = startingResidents(home, definition, races);
        Map<String, Double> provisions = provisions(residents, definition, races);
        double cargoCapacity = modules.stream().filter(StationModule::isOnline)
                .mapToDouble(StationModule::cargoCapacityKg).sum();
        if (provisions.values().stream().mapToDouble(Double::doubleValue).sum() > cargoCapacity + 1e-6)
            throw new IllegalStateException("Starting orbital provisions exceed its storage capacity");
        return new OrbitalStation(id, definition.name(), homeSystem.id(), home.id(), empire.id(),
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, slots, modules, provisions, generation, demand,
                blueprint.shieldHealth(), blueprint.shieldHealth(), blueprint.hullHealth(), blueprint.hullHealth(),
                "steel", 0, true, residents, definition.parkingAltitudeKm(), null, OreInventory.empty(),
                Map.of(), CargoPreservationState.empty(), blueprint.defaultStructuralMaterialId());
    }

    private List<Population> startingResidents(Planet home, StartingOrbitalAssets.Station definition,
                                                List<Race> races) {
        if (definition.crewCount() == 0) return List.of();
        String raceId = home.populations().stream().findFirst()
                .map(Population::raceId).orElseThrow(() -> new IllegalStateException("Home planet has no resident race"));
        if (races.stream().noneMatch(race -> race.id().equals(raceId)))
            throw new IllegalStateException("Starting orbital crew uses unknown race: " + raceId);
        return List.of(new Population(raceId, Map.of(25, (long) definition.crewCount())));
    }

    private Map<String, Double> provisions(List<Population> residents, StartingOrbitalAssets.Station definition,
                                           List<Race> races) {
        if (residents.isEmpty() || definition.provisionsDays() == 0) return Map.of();
        Population residentsGroup = residents.getFirst();
        Race race = races.stream().filter(item -> item.id().equals(residentsGroup.raceId())).findFirst().orElseThrow();
        Map<String, Double> daily = new PopulationProcessor().calculateDailyMarketRequirements(
                residentsGroup.totalCount(), race, "none", true);
        return daily.entrySet().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                Map.Entry::getKey, entry -> entry.getValue() * definition.provisionsDays()));
    }

    private void validateModuleTechnology(GameState state, Empire empire, String templateId,
                                          ShipyardTechnology.StationModuleTemplate template) {
        if (!empire.unlockedTechIds().containsAll(template.requiredTechnologies()))
            throw new IllegalStateException("Starting station module requires unavailable technology: " + templateId);
        String application = template.requiredApplicationId();
        if (!application.isBlank() && state.developmentKnowledge().level(state, empire.id(), application)
                < template.minimumApplicationGeneration())
            throw new IllegalStateException("Starting station module requires unavailable application generation: " + templateId);
    }

    private OrbitalStationBlueprint requireBlueprint(String blueprintId) {
        OrbitalStationBlueprint blueprint = ShipyardTechnology.stationBlueprint(blueprintId);
        if (blueprint == null) throw new IllegalStateException("Unknown starting station blueprint: " + blueprintId);
        return blueprint;
    }

}
