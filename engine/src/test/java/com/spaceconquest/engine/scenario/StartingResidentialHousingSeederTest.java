package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarRadiation;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.economy.PlanetaryBalanceSheet;
import com.spaceconquest.engine.economy.ResidentialBuildingCatalog;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StartingResidentialHousingSeederTest {
    @Test
    void openingStockUsesAmbientHousingForMatchingResidentsAndStoresItsEmbodiedMaterials() {
        var planet = planet("earth", "nitrogen_oxygen");
        var state = state(planet);

        var seeded = new StartingResidentialHousingSeeder().seed(state, GameStartScenario.PRE_SPACE_FLIGHT);
        var housing = seeded.planetaryBalanceSheets().getFirst().residentialHousing();
        var capability = ResidentialBuildingCatalog.find("conventional_surface_housing");

        assertEquals(200, housing.capacityResidents());
        assertEquals(150, housing.occupiedResidents());
        assertEquals(200, housing.capacityByApplicationId().get("conventional_surface_housing"));
        assertEquals(2 * capability.defaultMaterialOption().materialsKg().get("steel"),
                housing.installedMaterials().massKg("steel"));
        assertEquals(housing.installedMaterials(), housing.designedMaterials());
    }

    @Test
    void openingStockUsesMatchingArtificialAtmosphereApplicationOnIncompatibleBodies() {
        var planet = planet("mars", "dense_co2");
        var state = state(planet);

        var seeded = new StartingResidentialHousingSeeder().seed(state, GameStartScenario.PRE_SPACE_FLIGHT);
        var housing = seeded.planetaryBalanceSheets().getFirst().residentialHousing();

        assertEquals(200, housing.capacityResidents());
        assertEquals(200, housing.capacityByApplicationId().get("oxygen_atmosphere_surface_housing"));
        assertEquals(0, housing.capacityByApplicationId().getOrDefault("conventional_surface_housing", 0L));
    }

    private static GameState state(Planet planet) {
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG,
                1_392_700, "yellow", List.of(planet), List.of());
        var sheet = PlanetaryBalanceSheet.createEmpty(planet.id(), "sol", "owner");
        return GameState.builder().solarSystems(List.of(system)).planetaryBalanceSheets(List.of(sheet)).build();
    }

    private static Planet planet(String id, String atmosphere) {
        return new Planet(id, id, "", 5.97e24, 9.81, SolarRadiation.AU_KM, 0, 12_742,
                "terrestrial", atmosphere, true, .3, List.of(), List.of(),
                List.of(new Population("human", Map.of(25, 150L))));
    }
}
