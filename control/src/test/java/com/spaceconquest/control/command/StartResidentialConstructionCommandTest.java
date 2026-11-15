package com.spaceconquest.control.command;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.PlanetaryBalanceSheet;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class StartResidentialConstructionCommandTest {
    private static GameState world() {
        var empire = new Empire("own", "Own", "human", "Individualist", 1e9, 0, List.of("sol"),
                List.of(), Map.of(), Set.of("industrial_production", "surface_residential_construction",
                "conventional_surface_housing").stream().toList(), List.of());
        var earth = new Planet("earth", "Earth", "", 5.97e24, 9.81, 149600000, 0, 12742,
                "terrestrial", "breathable", true, 1, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.989e30, 1392700,
                "yellow", List.of(earth), List.of());
        var capability = com.spaceconquest.engine.economy.ResidentialBuildingCatalog.find("conventional_surface_housing");
        var bill = capability.constructionMaterialOptions().stream().flatMap(option -> option.materialsKg().entrySet().stream())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, Math::max));
        var orders = bill.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
                entry -> new MarketOrder(entry.getKey(), entry.getValue(), 0, 1, 0)));
        double stock = bill.values().stream().mapToDouble(Double::doubleValue).sum();
        var hub = new CommercialHub("hub", "earth", 0, stock * 2, stock, 10, orders);
        return GameState.builder().turn(1).empires(List.of(empire)).solarSystems(List.of(system))
                .commercialHubs(List.of(hub)).planetaryBalanceSheets(List.of(
                        PlanetaryBalanceSheet.createEmpty("earth", "sol", "own"))).build();
    }

    @Test void commandBuysAvailableInputsAtTheSelectedBodyAndStartsAnUnfinishedProject() {
        var command = new StartResidentialConstructionCommand("own", "earth", "conventional_surface_housing");
        var initial = world();
        assertTrue(command.validate(initial));

        var started = command.apply(initial);
        var housing = started.planetaryBalanceSheets().getFirst().residentialHousing();
        var project = housing.projects().values().iterator().next();

        assertEquals(0, housing.capacityResidents());
        assertEquals("timber_frame", project.materialOptionId());
        assertEquals(1_380_000, project.reservedMaterials().lots().stream().mapToDouble(lot -> lot.massKg()).sum());
        assertTrue(started.empires().getFirst().treasuryCredits() < initial.empires().getFirst().treasuryCredits());

        var progressed = new com.spaceconquest.engine.industry.IndustryProcessor()
                .processIndustrialProduction(started).planetaryBalanceSheets().getFirst().residentialHousing();
        assertEquals(800, progressed.projects().get(project.id()).completedWork());
        assertEquals(0, progressed.capacityResidents());
    }

    @Test void constructionCanSelectAnAlternativeBillWithoutWood() {
        var state = world();
        var command = new StartResidentialConstructionCommand("own", "earth", "conventional_surface_housing",
                "reinforced_concrete");
        assertTrue(command.validate(state));
        var project = command.apply(state).planetaryBalanceSheets().getFirst().residentialHousing()
                .projects().values().iterator().next();
        assertEquals("reinforced_concrete", project.materialOptionId());
        assertEquals(0, project.reservedMaterials().massKg("sawn_timber"));
        assertEquals(1_250_000, project.reservedMaterials().massKg("precast_concrete"));
    }

    @Test void commandRequiresResearchAndACompatibleSurfaceGravity() {
        var command = new StartResidentialConstructionCommand("own", "earth", "conventional_surface_housing");
        var state = world();
        var unresearched = new Empire("own", "Own", "human", "Individualist", 1e9, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        assertFalse(command.validate(state.withEmpires(List.of(unresearched))));

        var earth = state.solarSystems().getFirst().planets().getFirst();
        var lowGravity = new Planet(earth.id(), earth.name(), earth.description(), earth.mass(), .1,
                earth.distance(), earth.inclination(), earth.diameter(), earth.type(), earth.atmosphere(),
                earth.hasLiquidWater(), earth.waterLevel(), earth.resources(), earth.moons(), earth.populations());
        var system = state.solarSystems().getFirst();
        assertFalse(command.validate(state.withSolarSystems(List.of(new SolarSystem(system.id(), system.name(),
                system.description(), system.x(), system.y(), system.z(), system.sunMass(), system.sunDiameter(),
                system.sunColor(), List.of(lowGravity), system.asteroidBelts())))));
    }
}
