package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.SaveGame;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class ResidentialHousingTest {
    @Test void constructionProgressOnlyAddsCapacityAfterAllWorkAndMaterialsAreCovered() {
        var capability = ResidentialBuildingCatalog.find("conventional_surface_housing");
        var timberBill = capability.materialOption("timber_frame").materialsKg();
        var lots = timberBill.entrySet().stream()
                .map(entry -> new OreLot(entry.getKey(), "preloaded:" + entry.getKey(), entry.getValue(),
                        OreAssay.standard(entry.getKey()))).toList();
        var stock = new OreInventory(lots);
        var incomplete = new ResidentialHousing.ConstructionProject("housing-2", "conventional_surface_housing",
                capability.capacityResidents(), capability.requiredWorkHours(), 0, stock, 0);
        var sheet = PlanetaryBalanceSheet.createEmpty("earth", "sol", "owner")
                .withResidentialHousing(ResidentialHousing.empty().withProject(incomplete));
        var state = GameState.builder().turn(1).planetaryBalanceSheets(List.of(sheet)).build();

        var progressed = new ResidentialConstructionProcessor().advance(state).planetaryBalanceSheets().getFirst().residentialHousing();

        assertEquals(0, progressed.capacityResidents());
        assertEquals(800, progressed.projects().get(incomplete.id()).completedWork());

        var almostDone = incomplete.withCompletedWork(capability.requiredWorkHours() - capability.constructionWorkHoursPerDay());
        var readySheet = sheet.withResidentialHousing(ResidentialHousing.empty().withProject(almostDone));
        var readyState = state.toBuilder().turn(2).planetaryBalanceSheets(List.of(readySheet)).build();
        var completed = new ResidentialConstructionProcessor().advance(readyState)
                .planetaryBalanceSheets().getFirst().residentialHousing();

        assertEquals(capability.capacityResidents(), completed.capacityResidents());
        assertTrue(completed.projects().isEmpty());
        for (var material : timberBill.entrySet())
            assertEquals(material.getValue(), completed.installedMaterials().massKg(material.getKey()));
    }

    @Test void completedProjectAddsCapacityAndAssayedMaterialsToHousingStock() {
        var materials = new OreInventory(List.of(new OreLot("sawn_timber", "local-sawmill", 500,
                new OreAssay(Map.of("C", 45.0, "H", 6.0, "O", 45.0, "N", 4.0)))));
        var project = new ResidentialHousing.ConstructionProject("housing-1", "surface_housing", 100,
                1000, 1000, materials, 2500);
        var housing = ResidentialHousing.empty().withProject(project).completeProject(project.id());

        assertEquals(100, housing.capacityResidents());
        assertEquals(0, housing.occupiedResidents());
        assertTrue(housing.projects().isEmpty());
        assertEquals(100, housing.capacityByApplicationId().get("surface_housing"));
        assertEquals(500, housing.installedMaterials().massKg("sawn_timber"));
        assertEquals(100, housing.unhousedResidents(100));
        assertEquals(60, housing.withOccupancy(60).occupiedResidents());
        assertThrows(IllegalArgumentException.class, () -> housing.withOccupancy(101));
    }

    @Test void completedProjectRetainsTheActualMaterialGradeUsed() {
        var required = new OreInventory(List.of(new OreLot("electronics", "bill", 500,
                OreAssay.standard("electronics"))));
        var project = new ResidentialHousing.ConstructionProject("housing-grade", "surface_housing", 100,
                1000, 1000, required, 0, "timber_frame", Map.of("electronics_l2", 500.0));

        var housing = ResidentialHousing.empty().withProject(project).completeProject(project.id());

        assertEquals(500, housing.designedMaterials().massKg("electronics_l2"));
        assertEquals(500, housing.installedMaterials().massKg("electronics_l2"));
        assertEquals(0, housing.installedMaterials().massKg("electronics"));
    }

    @Test void housingStockPersistsWithThePlanetBalanceSheet() throws Exception {
        var lot = new OreLot("sawn_timber", "opening-stock", 250,
                new OreAssay(Map.of("C", 45.0, "H", 6.0, "O", 45.0, "N", 4.0)));
        var project = new ResidentialHousing.ConstructionProject("housing-save", "conventional_surface_housing",
                100, 1000, 400, new OreInventory(List.of(lot)), 25, "timber_frame",
                Map.of("electronics_l2", 12.5));
        var housing = new ResidentialHousing(4, 500, 450, Map.of(), new OreInventory(List.of(lot)))
                .withProject(project);
        var sheet = PlanetaryBalanceSheet.createEmpty("earth", "sol", "owner").withResidentialHousing(housing);
        var state = GameState.builder().planetaryBalanceSheets(List.of(sheet)).build();
        var save = SaveGame.fromGameState(state, "now", 1, "2100-01-01T00:00:00");
        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var restored = mapper.readValue(mapper.writeValueAsBytes(save), SaveGame.class).toGameState(4, "RUNNING");

        assertEquals(housing, restored.planetaryBalanceSheets().getFirst().residentialHousing());
    }

    @Test void housingUpkeepUsesLocalReplacementStockAndRecoversRetiredTimber() {
        double designedTimberKg = 10_950;
        var timber = new OreInventory(List.of(new OreLot("sawn_timber", "opening-housing", designedTimberKg,
                OreAssay.standard("sawn_timber"))));
        var housing = new ResidentialHousing(-1, 100, 100, Map.of(), timber);
        var sheet = PlanetaryBalanceSheet.createEmpty("earth", "sol", "owner").withResidentialHousing(housing);
        var empire = new Empire("owner", "Owner", "human", "Individualist", 100_000, .25,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var orders = new HashMap<String, MarketOrder>();
        orders.put("sawn_timber", new MarketOrder("sawn_timber", 1, 0, 1, 0));
        orders.put("wood_chips", new MarketOrder("wood_chips", 0, 0, 1, 0));
        var hub = new CommercialHub("hub", "earth", 0, 100_000, 2, 10, orders);
        var state = GameState.builder().turn(1).empires(List.of(empire)).planetaryBalanceSheets(List.of(sheet))
                .commercialHubs(List.of(hub)).marketAccounts(List.of(new MarketAccount("hub", 100_000))).build();

        var maintained = new ResidentialConstructionProcessor().advance(state);
        var result = maintained.planetaryBalanceSheets().getFirst().residentialHousing();
        var updatedHub = maintained.commercialHubs().getFirst();

        assertEquals(designedTimberKg, result.installedMaterials().massKg("sawn_timber"), 1e-6);
        assertEquals(designedTimberKg * com.spaceconquest.engine.industry.ConstructionMaterialMaintenance.residentialHousingAnnualReplacementFraction() / com.spaceconquest.engine.industry.ConstructionMaterialMaintenance.daysPerYear() * 0.7,
                updatedHub.activeOrders().get("wood_chips").supplyKg(), 1e-6);
        assertTrue(updatedHub.activeOrders().get("sawn_timber").supplyKg() < 1);
        assertEquals(designedTimberKg * com.spaceconquest.engine.industry.ConstructionMaterialMaintenance.residentialHousingAnnualReplacementFraction() / com.spaceconquest.engine.industry.ConstructionMaterialMaintenance.daysPerYear() * 0.3,
                result.maintenanceWasteElementsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        assertTrue(maintained.empires().getFirst().treasuryCredits() < empire.treasuryCredits());
    }

    @Test void housingMaterialShortfallCanBeReplacedWhenLocalStockArrivesLater() {
        double designedTimberKg = 10_950;
        var timber = new OreInventory(List.of(new OreLot("sawn_timber", "opening-housing", designedTimberKg,
                OreAssay.standard("sawn_timber"))));
        var housing = new ResidentialHousing(-1, 100, 100, Map.of(), timber);
        var sheet = PlanetaryBalanceSheet.createEmpty("earth", "sol", "owner").withResidentialHousing(housing);
        var empire = new Empire("owner", "Owner", "human", "Individualist", 100_000, .25,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var emptyHub = new CommercialHub("hub", "earth", 0, 100_000, 0, 10, Map.of());
        var state = GameState.builder().turn(1).empires(List.of(empire)).planetaryBalanceSheets(List.of(sheet))
                .commercialHubs(List.of(emptyHub)).marketAccounts(List.of(new MarketAccount("hub", 0))).build();
        var firstDay = new ResidentialConstructionProcessor().advance(state);
        var housingAfterShortfall = firstDay.planetaryBalanceSheets().getFirst().residentialHousing();
        double afterShortfallKg = housingAfterShortfall.installedMaterials().massKg("sawn_timber");
        assertEquals(100, housingAfterShortfall.capacityResidents());

        var availableHub = new CommercialHub("hub", "earth", 0, 100_000, 2, 10,
                Map.of("sawn_timber", new MarketOrder("sawn_timber", 2, 0, 1, 0)));
        var secondDayState = firstDay.toBuilder().turn(2).commercialHubs(List.of(availableHub)).build();
        var secondDay = new ResidentialConstructionProcessor().advance(secondDayState);
        double replenishedKg = secondDay.planetaryBalanceSheets().getFirst().residentialHousing()
                .installedMaterials().massKg("sawn_timber");

        assertEquals(designedTimberKg - designedTimberKg * com.spaceconquest.engine.industry.ConstructionMaterialMaintenance.residentialHousingAnnualReplacementFraction() / com.spaceconquest.engine.industry.ConstructionMaterialMaintenance.daysPerYear(), afterShortfallKg, 1e-6);
        assertEquals(designedTimberKg, replenishedKg, 1e-5);
    }

    @Test void higherGradeReplacementCountsTowardHousingMaterialCoverage() {
        double installedKg = 1000;
        var designed = new OreInventory(List.of(new OreLot("electronics", "housing-bill", installedKg,
                OreAssay.standard("electronics"))));
        var installed = new OreInventory(List.of(new OreLot("electronics_l2", "construction-source", installedKg,
                OreAssay.standard("electronics_l2"))));
        var housing = new ResidentialHousing(-1, 100, 0, Map.of("surface_housing", 100L), Map.of(),
                designed, installed, OreInventory.empty(), Map.of());
        var sheet = PlanetaryBalanceSheet.createEmpty("earth", "sol", "owner").withResidentialHousing(housing);
        var empire = new Empire("owner", "Owner", "human", "Individualist", 100_000, .25,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var hub = new CommercialHub("hub", "earth", 0, 100_000, 2, 10,
                Map.of("electronics_l2", new MarketOrder("electronics_l2", 10, 0, 1, 0)));
        var state = GameState.builder().turn(1).empires(List.of(empire)).planetaryBalanceSheets(List.of(sheet))
                .commercialHubs(List.of(hub)).marketAccounts(List.of(new MarketAccount("hub", 100_000))).build();

        var firstDay = new ResidentialConstructionProcessor().advance(state);
        var afterFirst = firstDay.planetaryBalanceSheets().getFirst().residentialHousing();
        var secondDayState = firstDay.toBuilder().turn(2).build();
        var secondDay = new ResidentialConstructionProcessor().advance(secondDayState);
        var afterSecond = secondDay.planetaryBalanceSheets().getFirst().residentialHousing();

        assertEquals(installedKg, afterFirst.installedMaterials().massKg("electronics_l2"), 1e-6);
        assertEquals(installedKg, afterSecond.installedMaterials().massKg("electronics_l2"), 1e-6);
        assertEquals(0, afterSecond.installedMaterials().massKg("electronics"));
    }
}
